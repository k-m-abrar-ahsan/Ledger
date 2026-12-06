package com.smsledger.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.BankEntity
import com.smsledger.app.data.repo.CategoryError
import com.smsledger.app.data.repo.CategoryResult
import com.smsledger.app.data.repo.Categorizer
import com.smsledger.app.data.repo.EditRepository
import com.smsledger.app.data.repo.TransactionRepository
import com.smsledger.app.data.sms.RawSms
import com.smsledger.app.data.sms.SmsIngestor
import com.smsledger.app.domain.CategoryKeys
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.SpendGroup
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.domain.TransferClass
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class CategoryManagementTest {
    @get:Rule val migrations = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    private lateinit var db: AppDatabase
    private lateinit var edits: EditRepository
    private lateinit var ingestor: SmsIngestor
    private lateinit var repo: TransactionRepository
    private val nov = Period.Month(YearMonth.of(2026, 11))
    private val zone = ZoneId.of("Asia/Dhaka")
    private var ts = 0L

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback)
            .allowMainThreadQueries()
            .build()
        edits = EditRepository(db)
        ingestor = SmsIngestor(db, Categorizer(db))
        repo = TransactionRepository(db)
    }

    @After fun tearDown() = db.close()

    private suspend fun bank() = db.bankDao().getBySender("EBL")
        ?: db.bankDao().getById(db.bankDao().insert(BankEntity(senderId = "EBL", displayName = "EBL", colorArgb = 0)))!!

    private fun purchase(merchant: String, amount: Int) = RawSms(
        "EBL",
        "Purchase txn BDT $amount from $merchant .Card 123456**7890 on 10-Nov-26 07:47:10 PM BST.Your A/C 123**4567 Balance BDT 1000.00. EBL Helpline 16230",
        ++ts,
    )

    private fun ok(r: CategoryResult): Long = (r as CategoryResult.Ok).id

    @Test fun `create validates blank, length and duplicate names case-insensitively`() = runTest {
        val id = ok(edits.createCategory("  Gym   membership ", 1, SpendGroup.LUXURY))
        val created = db.categoryDao().getAll().single { it.id == id }
        assertEquals("Gym membership", created.name)
        assertTrue(created.isLuxury)
        assertNull(created.systemKey)

        assertEquals(CategoryResult.Error(CategoryError.BLANK), edits.createCategory("   ", 1, SpendGroup.ESSENTIAL))
        assertEquals(CategoryResult.Error(CategoryError.TOO_LONG), edits.createCategory("x".repeat(31), 1, SpendGroup.ESSENTIAL))
        assertEquals(CategoryResult.Error(CategoryError.DUPLICATE), edits.createCategory("gym MEMBERSHIP", 1, SpendGroup.ESSENTIAL))
        assertEquals(CategoryResult.Error(CategoryError.DUPLICATE), edits.createCategory("groceries", 1, SpendGroup.ESSENTIAL))
        // Renaming to its own name (different case) is fine; to another category's name is not.
        assertEquals(CategoryResult.Ok(id), edits.updateCategory(id, "GYM MEMBERSHIP", 2, SpendGroup.ESSENTIAL))
        assertEquals(CategoryResult.Error(CategoryError.DUPLICATE), edits.updateCategory(id, "Rent", 2, SpendGroup.ESSENTIAL))
    }

    @Test fun `renamed built-in categories keep catching their merchants`() = runTest {
        val foodId = db.categoryDao().idByKey(CategoryKeys.FOOD)!!
        ok(edits.updateCategory(foodId, "Eating out", 3, SpendGroup.LUXURY))

        ingestor.ingest(bank(), listOf(purchase("SAMPLE FOODS DHAKA", 300)))
        val row = repo.observeList(nov, zone = zone).first().single()
        assertEquals(foodId, row.categoryId)
        assertEquals("Eating out", row.categoryName)
    }

    @Test fun `custom category with merchant rule, then delete makes them uncategorised`() = runTest {
        ingestor.ingest(bank(), listOf(purchase("IRON PARADISE", 2500), purchase("IRON PARADISE", 2500)))
        val gym = ok(edits.createCategory("Gym", 4, SpendGroup.ESSENTIAL))
        val first = repo.observeList(nov, zone = zone).first().first()
        edits.setCategory(first.id, gym, applyToMerchant = true)
        assertEquals(2, edits.transactionCount(gym))

        // New messages from the same merchant follow the rule.
        ingestor.ingest(bank(), listOf(purchase("IRON PARADISE", 2500)))
        assertEquals(3, edits.transactionCount(gym))

        edits.deleteCategory(gym)
        repo.observeList(nov, zone = zone).first().forEach { assertNull(it.categoryId) }
        assertTrue(db.ruleDao().merchantRules().isEmpty())
    }

    @Test fun `transfers still work after the Transfers category is deleted`() = runTest {
        edits.deleteCategory(db.categoryDao().idByKey(CategoryKeys.TRANSFERS)!!)
        ingestor.ingest(
            bank(),
            listOf(RawSms("EBL", "AC 123***456 is credited with BDT 500 as EBL Account Transfer on 10-NOV-26 01:08:26 PM Balance is BDT 900.00 Thanks.", ++ts)),
        )
        val row = repo.observeNeedsReview().first().single()
        assertNull(row.categoryId)
        edits.classifyTransfer(row.id, TransferClass.OWN_ACCOUNT)
        assertEquals(TransactionType.TRANSFER, repo.observeList(nov, zone = zone).first().single().type)
    }

    @Test fun `migration 3 to 4 adds the savings category, adopting a same-named user category`() {
        val name = ApplicationProvider.getApplicationContext<Context>().getDatabasePath("migration-test-4").absolutePath
        migrations.createDatabase(name, 3).apply {
            execSQL("INSERT INTO categories (name, isLuxury, colorArgb, iconKey, sortOrder, systemKey) VALUES ('Food & Dining', 1, 1, 'restaurant', 0, 'FOOD')")
            execSQL("INSERT INTO categories (name, isLuxury, colorArgb, iconKey, sortOrder) VALUES ('savings & investments', 0, 2, 'category', 5)")
            close()
        }
        val migrated = migrations.runMigrationsAndValidate(name, 4, true)
        val rows = mutableListOf<Triple<String, String?, Int>>()
        migrated.query("SELECT name, systemKey, isSavings FROM categories ORDER BY sortOrder").use { c ->
            while (c.moveToNext()) rows += Triple(c.getString(0), c.getString(1), c.getInt(2))
        }
        // No duplicate: the user's own "savings & investments" became the built-in one.
        assertEquals(listOf(Triple("Food & Dining", "FOOD", 0), Triple("savings & investments", "SAVINGS", 1)), rows)
    }

    @Test fun `migration 2 to 3 tags existing built-in categories and keeps user data`() {
        // Room's helper expects the full path as the database name when tests run on the JVM.
        val name = ApplicationProvider.getApplicationContext<Context>().getDatabasePath("migration-test").absolutePath
        migrations.createDatabase(name, 2).apply {
            execSQL("INSERT INTO categories (name, isLuxury, colorArgb, iconKey, sortOrder) VALUES ('Food & Dining', 1, 1, 'restaurant', 0)")
            execSQL("INSERT INTO categories (name, isLuxury, colorArgb, iconKey, sortOrder) VALUES ('Transfers', 0, 1, 'swap_horiz', 1)")
            execSQL("INSERT INTO categories (name, isLuxury, colorArgb, iconKey, sortOrder) VALUES ('My own', 0, 1, 'category', 2)")
            close()
        }
        val migrated = migrations.runMigrationsAndValidate(name, 3, true)
        val keys = mutableMapOf<String, String?>()
        migrated.query("SELECT name, systemKey FROM categories").use { c ->
            while (c.moveToNext()) keys[c.getString(0)] = c.getString(1)
        }
        assertEquals(mapOf("Food & Dining" to "FOOD", "Transfers" to "TRANSFERS", "My own" to null), keys)
    }
}
