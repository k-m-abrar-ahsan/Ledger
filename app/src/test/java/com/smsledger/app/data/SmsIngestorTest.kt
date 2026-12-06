package com.smsledger.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.sms.RawSms
import com.smsledger.app.data.sms.SmsIngestor
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.parser.TxnKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SmsIngestorTest {
    private lateinit var db: AppDatabase
    private lateinit var ingestor: SmsIngestor

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback)
            .allowMainThreadQueries()
            .build()
        ingestor = SmsIngestor(db, com.smsledger.app.data.repo.Categorizer(db))
    }

    @After fun tearDown() = db.close()

    private val purchase = RawSms(
        "EBL",
        "Purchase txn BDT 240 from SAMPLE CAFE DHAKA .Card 123456**7890 on 17-Nov-26 07:47:10 PM BST.Your A/C 123**4567 Balance BDT 1234.56. EBL Helpline 16230",
        1_000,
    )
    private val cash = RawSms(
        "EBL",
        "Cash WD BDT1500 from EBL SAMPLE BR. . Card 123456**7890 on 10-Oct-26 09:11:53 AM BST.Your A/C 123**4567 Balance BDT 1360.02. EBL Helpline 16230",
        2_000,
    )
    private val walletTransfer = RawSms(
        "EBL",
        "AC 123***456 is debited with BDT 150 as EBL Skybanking MFS Transfer-bKash on 17-OCT-26 06:21:54 PM Balance is BDT 1952.02 Thanks. EBL Helpline 16230",
        3_000,
    )
    private val otp = RawSms("EBL", "Your OTP for EBL Skybanking is 482913. Do not share it.", 4_000)
    private val unknown = RawSms("EBL", "Your card refund of BDT 450.00 from SAMPLE STORE has been processed.", 5_000)

    @Test fun `parses, categorises, flags and stores only what it should`() = runTest {
        val bankId = db.bankDao().insert(com.smsledger.app.data.db.BankEntity(senderId = "EBL", displayName = "EBL", colorArgb = 0))
        val bank = db.bankDao().getById(bankId)!!

        val stats = ingestor.ingest(bank, listOf(purchase, cash, walletTransfer, otp, unknown))
        assertEquals(3, stats.added)
        assertEquals(1, stats.unparsed)
        assertEquals(1, stats.ignored)

        val rows = db.transactionDao().observeList(from = 0, to = Long.MAX_VALUE, bankId = bankId).first()
        val byKind = rows.associateBy { it.kind }
        assertEquals("Cash Withdrawal", byKind.getValue(TxnKind.CASH_WITHDRAWAL).categoryName)
        assertTrue(byKind.getValue(TxnKind.ACCOUNT_DEBIT).needsReview)
        assertFalse(byKind.getValue(TxnKind.CARD_PURCHASE).needsReview)
        assertTrue(rows.all { it.type == TransactionType.EXPENSE })

        val pending = db.unparsedDao().observePending().first()
        assertEquals(listOf(unknown.body), pending.map { it.body })
        assertFalse("OTP must never be stored", pending.any { it.body.contains("OTP") })

        // Re-importing the same messages adds nothing.
        val again = ingestor.ingest(bank, listOf(purchase, cash, walletTransfer, otp, unknown))
        assertEquals(0, again.added)
        assertEquals(0, again.unparsed)
        assertEquals(4, again.duplicates)
        assertEquals(3, db.transactionDao().count())
    }
}
