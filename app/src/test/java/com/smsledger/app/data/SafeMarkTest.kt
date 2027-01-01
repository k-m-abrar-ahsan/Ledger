package com.smsledger.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.BankEntity
import com.smsledger.app.data.db.TransactionEntity
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.repo.TransactionRepository
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.TransactionSource
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.parser.TxnKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SafeMarkTest {
    @get:Rule val migrations = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    private lateinit var db: AppDatabase
    private lateinit var repo: TransactionRepository
    private var bankId = 0L

    @Before fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = TransactionRepository(db)
        bankId = db.bankDao().insert(BankEntity(senderId = "EBL", displayName = "EBL", colorArgb = 0))
    }

    @After fun tearDown() = db.close()

    private suspend fun add(
        name: String,
        type: TransactionType = TransactionType.EXPENSE,
        kind: TxnKind? = TxnKind.ACCOUNT_DEBIT,
        manual: Boolean = false,
        at: Long = 1_000,
    ): Long = db.transactionDao().insert(
        TransactionEntity(
            bankId = bankId, type = type, amountMinor = 100, timestamp = at, merchantRaw = name, merchantClean = name,
            source = if (manual) TransactionSource.MANUAL else TransactionSource.SMS, smsHash = if (manual) null else "hash-$name", kind = kind,
        ),
    )

    private suspend fun unchecked() = repo.observeUncheckedDebits().first()
    private fun names(rows: List<TransactionListRow>) = rows.map { it.merchantClean }
    private suspend fun row(id: Long) = db.transactionDao().observeRow(id).first()!!

    @Test fun `only debits are listed, including ones filed as transfers`() = runTest {
        add("shop", at = 1)
        add("moved out", type = TransactionType.TRANSFER, at = 2)
        add("typed in", kind = null, manual = true, at = 3)
        add("salary", type = TransactionType.INCOME, kind = TxnKind.ACCOUNT_CREDIT)
        add("moved in", type = TransactionType.TRANSFER, kind = TxnKind.ACCOUNT_CREDIT)
        add("typed transfer", type = TransactionType.TRANSFER, kind = null, manual = true)
        assertEquals(listOf("typed in", "moved out", "shop"), names(unchecked()))
        // The screens decide whether to offer the tick from isDebit, so it must agree with the query.
        val all = repo.observeList(Period.AllTime).first()
        assertEquals(unchecked().map { it.id }.toSet(), all.filter { it.isDebit }.map { it.id }.toSet())
    }

    @Test fun `marking safe removes it from the list and unmarking brings it back`() = runTest {
        val sms = add("shop")
        val manual = add("rent", kind = null, manual = true)
        for (id in listOf(sms, manual)) {
            assertFalse(row(id).isSafe)
            repo.setSafe(id, true)
            repo.setSafe(id, true)
            assertTrue(row(id).isSafe)
            assertFalse(unchecked().any { it.id == id })
            repo.setSafe(id, false)
            assertFalse(row(id).isSafe)
            assertTrue(unchecked().any { it.id == id })
        }
    }

    @Test fun `safe marks survive an SMS rebuild that gives rows new ids`() = runTest {
        repo.setSafe(add("shop"), true)
        add("unknown")
        db.transactionDao().deleteAllFromSms()
        val again = add("shop")
        add("unknown")
        assertTrue(row(again).isSafe)
        assertEquals(listOf("unknown"), names(unchecked()))
    }

    @Test fun `mark all does not touch debits that arrived after the list was shown`() = runTest {
        add("a")
        add("b")
        val shown = unchecked()
        add("arrived later")
        repo.markAllSafe(shown)
        assertEquals(listOf("arrived later"), names(unchecked()))
        repo.markAllSafe(emptyList())
        assertEquals(1, unchecked().size)
    }

    @Test fun `migration 4 to 5 keeps transactions, all unchecked`() {
        val name = ApplicationProvider.getApplicationContext<Context>().getDatabasePath("migration-test-5").absolutePath
        migrations.createDatabase(name, 4).apply {
            execSQL("INSERT INTO banks (id, senderId, displayName, colorArgb, isTracked, backfillRange, createdAt) VALUES (1, 'EBL', 'EBL', 0, 1, 'ALL', 0)")
            execSQL(
                "INSERT INTO transactions (bankId, type, amountMinor, currency, timestamp, source, smsHash, isRecurring, isRefund, needsReview) " +
                    "VALUES (1, 'EXPENSE', 100, 'BDT', 1, 'SMS', 'h', 0, 0, 0)",
            )
            close()
        }
        val migrated = migrations.runMigrationsAndValidate(name, 5, true)
        migrated.query("SELECT (SELECT COUNT(*) FROM transactions), (SELECT COUNT(*) FROM safe_marks)").use { c ->
            c.moveToFirst()
            assertEquals(1 to 0, c.getInt(0) to c.getInt(1))
        }
    }
}
