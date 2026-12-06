package com.smsledger.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.BankEntity
import com.smsledger.app.data.repo.Categorizer
import com.smsledger.app.data.repo.ManualEntry
import com.smsledger.app.data.repo.ManualEntryRepository
import com.smsledger.app.data.repo.TransactionRepository
import com.smsledger.app.data.sms.RawSms
import com.smsledger.app.data.sms.SmsIngestor
import com.smsledger.app.domain.CategoryKeys
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.TransactionSource
import com.smsledger.app.domain.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class ManualEntryTest {
    private lateinit var db: AppDatabase
    private lateinit var manual: ManualEntryRepository
    private lateinit var repo: TransactionRepository
    private lateinit var ingestor: SmsIngestor
    private val zone = ZoneId.of("Asia/Dhaka")
    private val nov = Period.Month(YearMonth.of(2026, 11))
    private val at = LocalDateTime.of(2026, 11, 12, 14, 0).atZone(zone).toInstant().toEpochMilli()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback)
            .allowMainThreadQueries()
            .build()
        manual = ManualEntryRepository(db, Categorizer(db))
        repo = TransactionRepository(db)
        ingestor = SmsIngestor(db, Categorizer(db))
    }

    @After fun tearDown() = db.close()

    private suspend fun bankId() = db.bankDao().insert(BankEntity(senderId = "EBL", displayName = "EBL", colorArgb = 0))

    @Test fun `manual entry is listed, auto-categorised and counted in totals`() = runTest {
        val bank = bankId()
        manual.save(ManualEntry(bankId = bank, type = TransactionType.EXPENSE, amountMinor = 45_000, timestamp = at, description = " Sample  Foods ", categoryId = null))
        manual.save(ManualEntry(bankId = bank, type = TransactionType.INCOME, amountMinor = 1_000_000, timestamp = at, description = "", categoryId = null))

        val rows = repo.observeList(nov, zone = zone).first()
        assertEquals(2, rows.size)
        val food = rows.single { it.type == TransactionType.EXPENSE }
        assertEquals(TransactionSource.MANUAL, food.source)
        assertEquals("Sample Foods", food.merchantRaw)
        assertEquals(db.categoryDao().idByKey(CategoryKeys.FOOD), food.categoryId)
        assertEquals(db.categoryDao().idByKey(CategoryKeys.INCOME), rows.single { it.type == TransactionType.INCOME }.categoryId)

        val totals = repo.observeTotals(nov, zone).first().byBank.getValue(bank)
        assertEquals(45_000L, totals.expenseMinor)
        assertEquals(1_000_000L, totals.incomeMinor)
    }

    @Test fun `edit keeps the id, delete removes only manual rows, and SMS rebuilds keep manual rows`() = runTest {
        val bank = bankId()
        val id = manual.save(ManualEntry(bankId = bank, type = TransactionType.EXPENSE, amountMinor = 100, timestamp = at, description = "Rent", categoryId = null))
        val rent = db.categoryDao().idByKey(CategoryKeys.RENT)
        manual.save(manual.get(id)!!.copy(amountMinor = 2_500_000, categoryId = rent))
        assertEquals(2_500_000L, manual.get(id)!!.amountMinor)
        assertEquals(rent, manual.get(id)!!.categoryId)

        ingestor.ingest(db.bankDao().getById(bank)!!, listOf(RawSms("EBL", "Purchase txn BDT 300 from SAMPLE FOODS DHAKA .Card 123456**7890 on 10-Nov-26 07:47:10 PM BST.Your A/C 123**4567 Balance BDT 1000.00. EBL Helpline 16230", 1)))
        val smsId = repo.observeList(nov, zone = zone).first().single { it.source == TransactionSource.SMS }.id
        manual.delete(smsId)
        assertEquals(2, repo.observeList(nov, zone = zone).first().size)
        assertNull(manual.get(smsId))

        db.transactionDao().deleteAllFromSms()
        assertEquals(listOf(id), repo.observeList(nov, zone = zone).first().map { it.id })

        manual.delete(id)
        assertEquals(0, repo.observeList(nov, zone = zone).first().size)
    }
}
