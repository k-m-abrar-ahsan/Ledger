package com.smsledger.app.data.repo

import androidx.room.withTransaction
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.BankEntity
import com.smsledger.app.domain.BackfillRange
import com.smsledger.app.domain.Bank
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** A sender the user ticked, with the name and colour they chose. */
data class SenderSelection(val senderId: String, val displayName: String, val colorArgb: Int)

@Singleton
class BankRepository @Inject constructor(
    private val db: AppDatabase,
) {
    private val dao = db.bankDao()

    fun observeTracked(): Flow<List<Bank>> = dao.observeTracked().map { list -> list.map { it.toDomain() } }

    fun observeAll(): Flow<List<Bank>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAll(): List<Bank> = dao.getAll().map { it.toDomain() }

    /**
     * Tracks every selected sender: new senders are inserted, known ones are re-enabled and renamed.
     * Returns the ids of banks that were newly tracked (they need a history import).
     */
    suspend fun track(selections: List<SenderSelection>, backfill: BackfillRange): List<Long> =
        db.withTransaction {
            val newlyTracked = mutableListOf<Long>()
            for (s in selections) {
                val existing = dao.getBySender(s.senderId)
                val name = s.displayName.trim().ifEmpty { s.senderId }
                if (existing == null) {
                    newlyTracked += dao.insert(
                        BankEntity(senderId = s.senderId, displayName = name, colorArgb = s.colorArgb, backfillRange = backfill),
                    )
                } else {
                    if (!existing.isTracked) newlyTracked += existing.id
                    dao.update(existing.copy(displayName = name, colorArgb = s.colorArgb, isTracked = true))
                }
            }
            newlyTracked
        }

    /** Stops tracking a bank. With [deleteData], its transactions and unparsed messages are removed too. */
    suspend fun untrack(bankId: Long, deleteData: Boolean) {
        if (deleteData) dao.delete(bankId) else dao.setTracked(bankId, false)
    }

    private fun BankEntity.toDomain() = Bank(id, senderId, displayName, colorArgb, isTracked, backfillRange)

    companion object {
        /** Sender id prefix for banks added by hand when SMS access is not granted. */
        const val MANUAL_PREFIX = "manual:"
    }
}
