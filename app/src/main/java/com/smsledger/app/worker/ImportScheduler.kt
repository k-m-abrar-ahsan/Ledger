package com.smsledger.app.worker

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import androidx.room.withTransaction
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.prefs.SettingsRepository
import com.smsledger.app.domain.BackfillRange
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Progress of a running history import, for the UI. */
data class ImportProgress(val bankName: String, val done: Int, val total: Int)

@Singleton
class ImportScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
) {
    private val workManager get() = WorkManager.getInstance(context)

    fun enqueueBackfill(bankId: Long, replace: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<BackfillWorker>()
            .setInputData(workDataOf(BackfillWorker.KEY_BANK_ID to bankId))
            .addTag(TAG_BACKFILL)
            .build()
        workManager.enqueueUniqueWork(
            "backfill-$bankId",
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    /** Imports history for tracked banks that have never been imported (e.g. tracked before SMS access). */
    suspend fun enqueueMissingBackfills() {
        db.bankDao().getTracked().filter { it.lastImportAt == null }.forEach { enqueueBackfill(it.id) }
    }

    /**
     * Called on app start. When parsers or categorisation improve ([IMPORT_VERSION] goes up), rebuilds all
     * SMS-derived data from the full inbox history so totals reflect every message. Otherwise only
     * imports banks that were never imported.
     *
     * Rebuilding drops SMS transactions and recreates them, so per-transaction edits would be lost; merchant
     * rules and transfer answers are kept and re-applied. Before shipping a bump to users with edits,
     * switch this to an in-place reparse.
     */
    suspend fun onAppStart() {
        if (settings.importVersion() >= IMPORT_VERSION) {
            enqueueMissingBackfills()
            return
        }
        val tracked = db.bankDao().getTracked()
        db.withTransaction {
            db.transactionDao().deleteAllFromSms()
            db.unparsedDao().deleteAll()
            db.bankDao().setRangeForTracked(BackfillRange.ALL)
        }
        tracked.forEach { enqueueBackfill(it.id, replace = true) }
        settings.setImportVersion(IMPORT_VERSION)
    }

    /**
     * Checks the inbox soon. [delaySeconds] lets the default SMS app write a just-arrived message first.
     * APPEND_OR_REPLACE queues a follow-up run if one is already going, so no trigger is lost.
     */
    fun enqueueSync(delaySeconds: Long = 0) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .addTag(TAG_SYNC)
            .build()
        workManager.enqueueUniqueWork(SYNC_NOW, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Hourly safety net for phones that block the live SMS broadcast in the background. */
    fun schedulePeriodicSync() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS).addTag(TAG_SYNC).build()
        workManager.enqueueUniquePeriodicWork(SYNC_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** True while a manual or triggered check is running. */
    fun observeSyncing(): Flow<Boolean> =
        workManager.getWorkInfosForUniqueWorkFlow(SYNC_NOW).map { infos -> infos.any { it.state == WorkInfo.State.RUNNING } }

    fun observeProgress(): Flow<ImportProgress?> =
        workManager.getWorkInfosByTagFlow(TAG_BACKFILL).map { infos ->
            infos.firstOrNull { it.state == WorkInfo.State.RUNNING }?.progress?.let { p ->
                ImportProgress(
                    bankName = p.getString(BackfillWorker.KEY_BANK_NAME).orEmpty(),
                    done = p.getInt(BackfillWorker.KEY_DONE, 0),
                    total = p.getInt(BackfillWorker.KEY_TOTAL, 0),
                )
            } ?: infos.firstOrNull { it.state == WorkInfo.State.ENQUEUED }?.let { ImportProgress("", 0, 0) }
        }

    companion object {
        const val TAG_BACKFILL = "backfill"
        const val TAG_SYNC = "sync"
        private const val SYNC_NOW = "sms-sync"
        private const val SYNC_PERIODIC = "sms-sync-periodic"

        /**
         * Bump when stored SMS data should be rebuilt from the inbox. v2: full history and categories.
         * v3: live messages are now read from the inbox, so their duplicate-check hash matches imports.
         * v4: Pubali Bank parser; sender ids matched case-insensitively.
         * v5: Agrani Bank and IFIC Bank parsers.
         */
        const val IMPORT_VERSION = 7
    }
}
