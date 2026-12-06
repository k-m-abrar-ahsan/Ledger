package com.smsledger.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.BankEntity
import com.smsledger.app.data.prefs.SettingsRepository
import com.smsledger.app.data.repo.Categorizer
import com.smsledger.app.data.sms.InboxSource
import com.smsledger.app.data.sms.RawSms
import com.smsledger.app.data.sms.SmsIngestor
import com.smsledger.app.data.sms.SmsSync
import com.smsledger.app.data.sms.SyncRunner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private class MemoryStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        transform(state.value).also { state.value = it }
}

/** Inbox whose read can be held open, to observe a check in progress. */
private class GatedInbox : InboxSource {
    val gate = CompletableDeferred<Unit>()
    val started = CompletableDeferred<Unit>()
    val messages = mutableListOf<RawSms>()
    override fun hasReadPermission() = true
    override suspend fun readFrom(sender: String, sinceMillis: Long, chunkSize: Int, onChunk: suspend (List<RawSms>) -> Unit) {
        started.complete(Unit)
        gate.await()
        onChunk(messages.filter { it.timestamp >= sinceMillis })
    }
}

@RunWith(RobolectricTestRunner::class)
class SyncRunnerTest {
    private lateinit var db: AppDatabase

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback)
            .allowMainThreadQueries()
            .build()
    }

    @After fun tearDown() = db.close()

    @Test fun `runs one check at a time, reports running, records status`() = runTest {
        val now = System.currentTimeMillis()
        db.bankDao().insert(BankEntity(senderId = "EBL", displayName = "EBL", colorArgb = 0, lastImportAt = now - 60_000))
        val inbox = GatedInbox().apply {
            messages += RawSms(
                "EBL",
                "Purchase txn BDT 240 from SAMPLE SHOP DHAKA .Card 123456**7890 on 10-Nov-26 07:47:10 PM BST.Your A/C 123**4567 Balance BDT 1000.00. EBL Helpline 16230",
                now - 1_000,
            )
        }
        val settings = SettingsRepository(MemoryStore())
        val runner = SyncRunner(SmsSync(db, inbox, SmsIngestor(db, Categorizer(db))), settings)

        val first = runner.requestSync()
        inbox.started.await()
        assertTrue(runner.running.value)
        // A second request while one is running is absorbed by the running check.
        assertEquals(0, runner.syncNow(skipIfRunning = true).added)

        inbox.gate.complete(Unit)
        first.join()
        assertFalse(runner.running.value)
        val status = settings.syncStatus.first()
        assertNotNull(status.lastSyncAt)
        assertEquals(1, status.lastAdded)
        assertEquals(1, db.transactionDao().count())
    }
}
