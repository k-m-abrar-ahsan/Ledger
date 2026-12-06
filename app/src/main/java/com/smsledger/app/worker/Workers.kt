package com.smsledger.app.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.sms.IngestStats
import com.smsledger.app.data.sms.SmsInboxScanner
import com.smsledger.app.data.sms.SmsIngestor
import com.smsledger.app.data.sms.SyncRunner
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.ZonedDateTime

/** Imports a bank's SMS history for its chosen range, reporting progress as it goes. */
@HiltWorker
class BackfillWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val scanner: SmsInboxScanner,
    private val ingestor: SmsIngestor,
    private val db: AppDatabase,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val bankId = inputData.getLong(KEY_BANK_ID, -1)
        val bank = db.bankDao().getById(bankId) ?: return Result.success()
        // Without SMS access there is nothing to import; leave lastImportAt unset so it runs once access is granted.
        if (!bank.isTracked || !scanner.hasReadPermission()) return Result.success()

        val since = bank.backfillRange.months?.let { ZonedDateTime.now().minusMonths(it.toLong()).toInstant().toEpochMilli() } ?: 0L
        val total = scanner.countFrom(bank.senderId, since)
        var done = 0
        var stats = IngestStats()
        setProgress(progress(bank.displayName, done, total))

        scanner.readFrom(bank.senderId, since) { chunk ->
            stats += ingestor.ingest(bank, chunk)
            done += chunk.size
            setProgress(progress(bank.displayName, done, total))
        }
        db.bankDao().setLastImport(bank.id, System.currentTimeMillis())
        return Result.success(workDataOf(KEY_ADDED to stats.added, KEY_UNPARSED to stats.unparsed))
    }

    private fun progress(name: String, done: Int, total: Int) =
        workDataOf(KEY_BANK_NAME to name, KEY_DONE to done, KEY_TOTAL to total)

    companion object {
        const val KEY_BANK_ID = "bankId"
        const val KEY_BANK_NAME = "bankName"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_ADDED = "added"
        const val KEY_UNPARSED = "unparsed"
    }
}

/**
 * Checks the inbox for new messages from tracked banks. Triggered by incoming SMS, app open, pull-to-refresh
 * and an hourly safety net. Only reads the inbox; no message text passes through WorkManager.
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val runner: SyncRunner,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val stats = runner.syncNow()
        return Result.success(workDataOf(BackfillWorker.KEY_ADDED to stats.added))
    }
}
