package com.smsledger.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.DefaultCategories
import com.smsledger.app.data.db.TransactionEntity
import com.smsledger.app.data.repo.BankRepository
import com.smsledger.app.data.repo.SenderSelection
import com.smsledger.app.data.repo.TransactionRepository
import com.smsledger.app.domain.BackfillRange
import com.smsledger.app.domain.MonthTotals
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.TransactionSource
import com.smsledger.app.domain.TransactionType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.YearMonth
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class DatabaseTest {
    private lateinit var db: AppDatabase
    private lateinit var banks: BankRepository
    private lateinit var transactions: TransactionRepository

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback)
            .allowMainThreadQueries()
            .build()
        banks = BankRepository(db)
        transactions = TransactionRepository(db)
    }

    @After fun tearDown() = db.close()

    @Test fun `default categories are seeded with luxury flags`() = runTest {
        val categories = db.categoryDao().getAll()
        assertEquals(DefaultCategories.all.size, categories.size)
        assertEquals(17, categories.size)
        val luxury = categories.filter { it.isLuxury }.map { it.name }.toSet()
        assertEquals(setOf("Food & Dining", "Entertainment", "Travel"), luxury)
        assertFalse(categories.first { it.name == "Groceries" }.isLuxury)
        assertFalse(categories.first { it.name == "Rent" }.isLuxury)
    }

    @Test fun `tracking inserts new banks and re-tracks known ones`() = runTest {
        val first = banks.track(listOf(SenderSelection("BANK A", "Bank A", 1), SenderSelection("BANK B", " ", 2)), BackfillRange.MONTHS_3)
        assertEquals(2, first.size)
        val all = banks.getAll().associateBy { it.senderId }
        assertEquals("BANK B", all.getValue("BANK B").displayName) // blank name falls back to sender id
        assertEquals(BackfillRange.MONTHS_3, all.getValue("BANK A").backfillRange)

        val idA = all.getValue("BANK A").id
        banks.untrack(idA, deleteData = false)
        assertFalse(banks.getAll().first { it.id == idA }.isTracked)

        // Re-ticking keeps the same row, renames it, and reports it as newly tracked.
        val again = banks.track(listOf(SenderSelection("BANK A", "Renamed", 3)), BackfillRange.ALL)
        assertEquals(listOf(idA), again)
        val a = banks.getAll().first { it.id == idA }
        assertTrue(a.isTracked)
        assertEquals("Renamed", a.displayName)
        assertEquals(3, a.colorArgb)
    }

    @Test fun `duplicate sms hashes are ignored`() = runTest {
        val bankId = banks.track(listOf(SenderSelection("BANK A", "A", 1)), BackfillRange.ALL).single()
        val tx = TransactionEntity(bankId = bankId, type = TransactionType.EXPENSE, amountMinor = 500, timestamp = 1, source = TransactionSource.SMS, smsHash = "h1")
        val ids1 = db.transactionDao().insertIgnoringDuplicates(listOf(tx))
        val ids2 = db.transactionDao().insertIgnoringDuplicates(listOf(tx, tx.copy(smsHash = "h2")))
        assertTrue(ids1.single() > 0)
        assertEquals(-1L, ids2[0])
        assertTrue(ids2[1] > 0)
        assertEquals(2, db.transactionDao().count())
    }

    @Test fun `month totals exclude transfers and net refunds against spending`() = runTest {
        val (a, b) = banks.track(listOf(SenderSelection("BANK A", "A", 1), SenderSelection("BANK B", "B", 2)), BackfillRange.ALL)
        val month = YearMonth.of(2026, 3)
        val (from, to) = Period.Month(month).bounds(ZoneOffset.UTC)
        fun tx(bank: Long, type: TransactionType, amount: Long, ts: Long = from + 1000, refund: Boolean = false) =
            TransactionEntity(bankId = bank, type = type, amountMinor = amount, timestamp = ts, source = TransactionSource.MANUAL, isRefund = refund)
        db.transactionDao().insertIgnoringDuplicates(
            listOf(
                tx(a, TransactionType.INCOME, 100_000),
                tx(a, TransactionType.EXPENSE, 30_000),
                tx(a, TransactionType.INCOME, 5_000, refund = true),
                tx(a, TransactionType.TRANSFER, 20_000),
                tx(b, TransactionType.TRANSFER, 20_000),
                tx(b, TransactionType.EXPENSE, 7_000),
                tx(b, TransactionType.EXPENSE, 99_999, ts = to), // next month: excluded
                tx(b, TransactionType.EXPENSE, 99_999, ts = from - 1), // previous month: excluded
            ),
        )

        transactions.observeTotals(Period.Month(month), ZoneOffset.UTC).test {
            val totals = awaitItem()
            assertEquals(MonthTotals(100_000, 25_000, 20_000), totals.byBank.getValue(a))
            assertEquals(MonthTotals(0, 7_000, 20_000), totals.byBank.getValue(b))
            assertEquals(MonthTotals(100_000, 32_000, 40_000), totals.overall)
            assertEquals(68_000, totals.overall.netMinor)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun `untracking with delete removes the bank and cascades its data`() = runTest {
        val (a, b) = banks.track(listOf(SenderSelection("BANK A", "A", 1), SenderSelection("BANK B", "B", 2)), BackfillRange.ALL)
        db.transactionDao().insert(TransactionEntity(bankId = a, type = TransactionType.EXPENSE, amountMinor = 1, timestamp = 1, source = TransactionSource.MANUAL))
        db.transactionDao().insert(TransactionEntity(bankId = b, type = TransactionType.EXPENSE, amountMinor = 1, timestamp = 1, source = TransactionSource.MANUAL))
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO unparsed_sms (bankId, body, timestamp, smsHash, status) VALUES (?, 'x', 1, 'u1', 'PENDING')",
            arrayOf<Any>(a),
        )

        banks.untrack(a, deleteData = true)

        assertEquals(listOf("BANK B"), banks.getAll().map { it.senderId })
        assertEquals(1, db.transactionDao().count())
        db.query("SELECT COUNT(*) FROM unparsed_sms", null).use { c ->
            c.moveToFirst()
            assertEquals(0, c.getInt(0))
        }
    }
}
