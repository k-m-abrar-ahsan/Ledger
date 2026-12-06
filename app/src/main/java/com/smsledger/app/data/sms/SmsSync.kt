package com.smsledger.app.data.sms

import com.smsledger.app.data.db.AppDatabase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Incremental refresh from the SMS inbox. Re-reads each tracked bank's messages from shortly before its last
 * check, so anything the live receiver missed (app force-stopped, battery saver, OEM restrictions) is picked up.
 * Duplicates are impossible: every message's hash is computed from the same inbox fields as the backfill.
 */
@Singleton
class SmsSync @Inject constructor(
    private val db: AppDatabase,
    private val inbox: InboxSource,
    private val ingestor: SmsIngestor,
) {
    /**
     * Syncs all tracked banks that have had their first import. Banks never imported are left to the
     * backfill worker, which shows progress. Returns the combined stats.
     */
    suspend fun syncAll(now: Long = System.currentTimeMillis()): IngestStats {
        if (!inbox.hasReadPermission()) return IngestStats()
        var total = IngestStats()
        for (bank in db.bankDao().getTracked()) {
            val last = bank.lastImportAt ?: continue
            inbox.readFrom(bank.senderId, last - OVERLAP_MILLIS) { chunk -> total += ingestor.ingest(bank, chunk) }
            // Mark from when this check started, so messages arriving during it are re-read next time.
            db.bankDao().setLastImport(bank.id, now)
        }
        return total
    }

    companion object {
        /** How far before the last check to re-read. Generous, because re-reading is cheap and deduplicated. */
        const val OVERLAP_MILLIS = 3L * 24 * 60 * 60 * 1000
    }
}
