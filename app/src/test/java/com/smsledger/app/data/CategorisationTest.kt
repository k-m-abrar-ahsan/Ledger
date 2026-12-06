package com.smsledger.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.BankEntity
import com.smsledger.app.data.repo.Categorizer
import com.smsledger.app.data.repo.EditRepository
import com.smsledger.app.data.repo.TransactionRepository
import com.smsledger.app.data.repo.TxFilter
import com.smsledger.app.data.sms.RawSms
import com.smsledger.app.data.sms.SmsIngestor
import com.smsledger.app.domain.MonthTotals
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.SpendGroup
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.domain.TransferClass
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.YearMonth
import java.time.ZoneId

/** End-to-end: SMS -> categories, user rules, transfer answers, and the dashboard queries. */
@RunWith(RobolectricTestRunner::class)
class CategorisationTest {
    private lateinit var db: AppDatabase
    private lateinit var ingestor: SmsIngestor
    private lateinit var edits: EditRepository
    private lateinit var repo: TransactionRepository
    private lateinit var bank: BankEntity
    private val zone = ZoneId.of("Asia/Dhaka")
    private val nov = YearMonth.of(2026, 11)

    @Before fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback)
            .allowMainThreadQueries()
            .build()
        ingestor = SmsIngestor(db, Categorizer(db))
        edits = EditRepository(db)
        repo = TransactionRepository(db)
        bank = db.bankDao().getById(db.bankDao().insert(BankEntity(senderId = "EBL", displayName = "EBL", colorArgb = 0)))!!
    }

    @After fun tearDown() = db.close()

    private var ts = 0L
    private fun purchase(merchant: String, amount: Int, day: Int) = RawSms(
        "EBL",
        "Purchase txn BDT $amount from $merchant .Card 123456**7890 on %02d-Nov-26 07:47:10 PM BST.Your A/C 123**4567 Balance BDT 1000.00. EBL Helpline 16230".format(day),
        ++ts,
    )
    private fun movement(dir: String, desc: String, amount: Int, day: Int) = RawSms(
        "EBL",
        "AC 123***456 is $dir with BDT $amount as $desc on %02d-NOV-26 06:13:18 PM Balance is BDT 1000.00 Thanks. EBL Helpline 16230".format(day),
        ++ts,
    )

    private suspend fun categoryId(name: String) = db.categoryDao().idByName(name)!!

    @Test fun `built-in table categorises, user rule overrides it for the merchant`() = runTest {
        ingestor.ingest(bank, listOf(purchase("SAMPLE FOODS DHAKA", 240, 1), purchase("SAMPLE FOODS >DHAKA", 195, 2), purchase("MYSTERY PLACE", 500, 3)))
        val rows = repo.observeList(Period.Month(nov), zone = zone).first()
        val foods = rows.filter { it.merchantClean == "SAMPLE FOODS" }
        assertEquals(2, foods.size)
        foods.forEach { assertEquals("Food & Dining", it.categoryName) }
        assertNull(rows.single { it.merchantClean == "MYSTERY PLACE" }.categoryId)

        // Recategorise one, applying to the merchant: both existing rows and future ones follow.
        edits.setCategory(foods.first().id, categoryId("Groceries"), applyToMerchant = true)
        ingestor.ingest(bank, listOf(purchase("SAMPLE FOODS DHA", 100, 4)))
        val after = repo.observeList(Period.Month(nov), TxFilter(categoryId = categoryId("Groceries")), zone = zone).first()
        assertEquals(3, after.size)

        // Uncategorised filter finds the unknown merchant.
        val uncategorised = repo.observeList(Period.Month(nov), TxFilter(categoryId = TxFilter.UNCATEGORISED), zone = zone).first()
        assertEquals(listOf("MYSTERY PLACE"), uncategorised.map { it.merchantClean })
    }

    @Test fun `own-account transfer leaves totals, answer is remembered for new messages`() = runTest {
        ingestor.ingest(
            bank,
            listOf(
                movement("credited", "VISA MONEY TRANSFER", 13_000, 5),
                movement("debited", "EBL Skybanking MFS Transfer-bKash", 150, 6),
                purchase("SAMPLE FOODS DHAKA", 240, 7),
            ),
        )
        repo.observeTotals(Period.Month(nov), zone).test {
            // Before answering, transfer-looking items still count.
            assertEquals(MonthTotals(1_300_000, 39_000, 0), awaitItem().overall)

            val visa = repo.observeNeedsReview().first().single { it.merchantClean == "VISA MONEY TRANSFER" }
            edits.classifyTransfer(visa.id, TransferClass.OWN_ACCOUNT)
            assertEquals(MonthTotals(0, 39_000, 1_300_000), awaitItem().overall)

            val bkash = repo.observeNeedsReview().first().single()
            edits.classifyTransfer(bkash.id, TransferClass.PERSON)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(0, repo.observeNeedsReview().first().size)

        // A new VISA transfer is classified automatically from the remembered answer.
        ingestor.ingest(bank, listOf(movement("credited", "VISA MONEY TRANSFER", 6_000, 8)))
        val rows = repo.observeList(Period.Month(nov), zone = zone).first().filter { it.merchantClean == "VISA MONEY TRANSFER" }
        assertEquals(2, rows.size)
        rows.forEach {
            assertEquals(TransactionType.TRANSFER, it.type)
            assertFalse(it.needsReview)
            assertEquals("Transfers", it.categoryName)
        }

        // Changing the answer back restores income.
        edits.classifyTransfer(rows.first().id, TransferClass.OTHER)
        val totals = repo.observeTotals(Period.Month(nov), zone).first().overall
        assertEquals(1_900_000, totals.incomeMinor)
        assertEquals(0, totals.transferMinor)
    }

    @Test fun `category spend and trend feed the dashboard`() = runTest {
        ingestor.ingest(
            bank,
            listOf(purchase("SAMPLE FOODS DHAKA", 300, 1), purchase("CITY PHARMACY", 100, 2), purchase("MYSTERY PLACE", 50, 3)),
        )
        val spend = repo.observeCategorySpend(Period.Month(nov), zone).first()
        assertEquals(listOf("Food & Dining", "Health", null), spend.map { it.name })
        assertEquals(listOf(30_000L, 10_000L, 5_000L), spend.map { it.totalMinor })
        assertEquals(true, spend[0].isLuxury)

        edits.setGroup(categoryId("Health"), SpendGroup.LUXURY)
        assertEquals(true, repo.observeCategorySpend(Period.Month(nov), zone).first()[1].isLuxury)

        val trend = repo.observeTrend(nov, count = 3, zone = zone).first()
        assertEquals(listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 10), nov), trend.map { it.month })
        assertEquals(45_000L, trend.last().expenseMinor)
        assertEquals(0L, trend.first().expenseMinor)
    }
}
