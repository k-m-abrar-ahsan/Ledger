package com.smsledger.app.data.repo

import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.TransactionEntity
import com.smsledger.app.domain.MerchantNormalizer
import com.smsledger.app.domain.TransactionSource
import com.smsledger.app.domain.TransactionType
import javax.inject.Inject
import javax.inject.Singleton

/** A transaction typed in by the user. [categoryId] null means "pick one automatically". */
data class ManualEntry(
    val id: Long = 0,
    val bankId: Long,
    val type: TransactionType,
    val amountMinor: Long,
    val timestamp: Long,
    val description: String,
    val categoryId: Long?,
    val notes: String? = null,
)

/**
 * Hand-entered transactions. They live next to SMS ones and count in every total, but SMS rebuilds
 * never touch them (those only delete source = SMS).
 */
@Singleton
class ManualEntryRepository @Inject constructor(
    private val db: AppDatabase,
    private val categorizer: Categorizer,
) {
    private val dao = db.transactionDao()

    suspend fun get(id: Long): ManualEntry? = dao.getById(id)?.takeIf { it.source == TransactionSource.MANUAL }?.let {
        ManualEntry(it.id, it.bankId, it.type, it.amountMinor, it.timestamp, it.merchantRaw.orEmpty(), it.categoryId, it.notes)
    }

    /** Inserts ([ManualEntry.id] = 0) or updates a manual entry. Returns its id. */
    suspend fun save(entry: ManualEntry): Long {
        require(entry.amountMinor > 0) { "Amount must be positive" }
        val description = entry.description.trim().replace(Regex("\\s+"), " ").ifEmpty { null }
        val base = TransactionEntity(
            id = entry.id,
            bankId = entry.bankId,
            type = entry.type,
            amountMinor = entry.amountMinor,
            timestamp = entry.timestamp,
            merchantRaw = description,
            merchantClean = MerchantNormalizer.normalize(description),
            categoryId = entry.categoryId,
            source = TransactionSource.MANUAL,
            notes = entry.notes?.trim()?.ifEmpty { null },
        )
        // "Automatic" uses the same rules as SMS: your merchant rules first, then the built-in table.
        val row = if (base.categoryId != null) base else base.copy(categoryId = categorizer.context().categoryFor(base))
        return if (entry.id == 0L) {
            dao.insert(row)
        } else {
            dao.update(row)
            entry.id
        }
    }

    suspend fun delete(id: Long) = dao.deleteManual(id)
}
