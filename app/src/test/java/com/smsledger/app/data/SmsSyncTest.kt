package com.smsledger.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.BankEntity
import com.smsledger.app.data.repo.Categorizer
import com.smsledger.app.data.sms.InboxSource
import com.smsledger.app.data.sms.RawSms
import com.smsledger.app.data.sms.SmsIngestor
import com.smsledger.app.data.sms.SmsSync
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** In-memory inbox: honours the sender and "since" filter like the real content provider query. */
private class FakeInbox(var permission: Boolean = true) : InboxSource {
    val messages = mutableListOf<RawSms>()
    var lastSince: Long? = null

    override fun hasReadPermission() = permission

    override suspend fun readFrom(sender: String, sinceMillis: Long, chunkSize: Int, onChunk: suspend (List<RawSms>) -> Unit) {
        lastSince = sinceMillis
        messages.filter { it.sender == sender && it.timestamp >= sinceMillis }.sortedBy { it.timestamp }.chunked(chunkSize).forEach { onChunk(it) }
    }
}

@RunWith(RobolectricTestRunner::class)
class SmsSyncTest {
    private lateinit var db: AppDatabase
    private lateinit var inbox: FakeInbox
    private lateinit var ingestor: SmsIngestor
    private lateinit var sync: SmsSync

    private val hour = 60L * 60 * 1000
    private val day = 24 * hour
    private val t0 = 1_800_000_000_000L

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback)
            .allowMainThreadQueries()
            .build()
        inbox = FakeInbox()
        ingestor = SmsIngestor(db, Categorizer(db))
        sync = SmsSync(db, inbox, ingestor)
    }

    @After fun tearDown() = db.close()

    private fun purchase(amount: Int, receivedAt: Long) = RawSms(
        "EBL",
        "Purchase txn BDT $amount from SAMPLE SHOP DHAKA .Card 123456**7890 on 10-Nov-26 07:47:10 PM BST.Your A/C 123**4567 Balance BDT 1000.00. EBL Helpline 16230",
        receivedAt,
    )

    private suspend fun trackedBank(lastImportAt: Long?) =
        db.bankDao().insert(BankEntity(senderId = "EBL", displayName = "EBL", colorArgb = 0, lastImportAt = lastImportAt))

    @Test fun `picks up messages the live receiver missed, without duplicates`() = runTest {
        val bankId = trackedBank(lastImportAt = t0)
        // Already imported by the backfill.
        val old = purchase(100, t0 - hour)
        inbox.messages += old
        ingestor.ingest(db.bankDao().getById(bankId)!!, listOf(old))

        // Two arrive later while the app was force-stopped: no broadcast reached the app.
        inbox.messages += purchase(240, t0 + hour)
        inbox.messages += purchase(195, t0 + 2 * hour)

        val stats = sync.syncAll(now = t0 + 3 * hour)
        assertEquals(2, stats.added)
        assertEquals(1, stats.duplicates)
        assertEquals(3, db.transactionDao().count())
        assertEquals(t0 + 3 * hour, db.bankDao().getById(bankId)!!.lastImportAt)

        // Running again (app reopened, hourly check, pull-to-refresh) adds nothing.
        assertEquals(0, sync.syncAll(now = t0 + 4 * hour).added)
        assertEquals(3, db.transactionDao().count())
    }

    @Test fun `re-reads a 3-day overlap before the last check`() = runTest {
        trackedBank(lastImportAt = t0)
        inbox.messages += purchase(50, t0 - 2 * day) // inside the overlap: caught
        inbox.messages += purchase(60, t0 - 4 * day) // older: not re-read by an incremental check
        val stats = sync.syncAll(now = t0)
        assertEquals(t0 - SmsSync.OVERLAP_MILLIS, inbox.lastSince)
        assertEquals(1, stats.added)
    }

    @Test fun `leaves never-imported banks to the backfill, and does nothing without permission`() = runTest {
        val bankId = trackedBank(lastImportAt = null)
        inbox.messages += purchase(240, t0)
        assertEquals(0, sync.syncAll(now = t0).added)
        assertNull(db.bankDao().getById(bankId)!!.lastImportAt)

        db.bankDao().setLastImport(bankId, t0 - hour)
        inbox.permission = false
        assertEquals(0, sync.syncAll(now = t0).added)
        assertEquals(t0 - hour, db.bankDao().getById(bankId)!!.lastImportAt)
    }
}
