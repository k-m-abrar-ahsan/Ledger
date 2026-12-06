package com.smsledger.app.data.repo

import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.TransactionEntity
import com.smsledger.app.domain.CategoryKeys
import com.smsledger.app.domain.MerchantCatalog
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.domain.TransferClass
import com.smsledger.app.parser.TxnKind
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Snapshot of everything the categorisation pipeline needs, loaded once per batch.
 * Order (spec 5.6): user rule -> message kind -> built-in merchant table -> leave for the user.
 * Online lookup slots in after the built-in table in M5.
 */
class CategorizationContext(
    /** Built-in category key -> id. Built-ins can be renamed or deleted by the user. */
    private val categoryIds: Map<String, Long>,
    private val merchantRules: Map<String, Long>,
    private val transferRules: Map<String, TransferClass>,
) {
    fun idOf(key: String): Long? = categoryIds[key]

    /** Applies remembered transfer answers and categories to a freshly parsed transaction. */
    fun apply(tx: TransactionEntity): TransactionEntity {
        var t = tx
        val merchant = t.merchantClean
        // A remembered answer for this transfer destination settles it without asking again.
        val transferClass = merchant?.let { transferRules[it] }
        if (t.needsReview && transferClass != null) {
            t = when (transferClass) {
                TransferClass.OWN_ACCOUNT -> t.copy(type = TransactionType.TRANSFER, needsReview = false)
                TransferClass.PERSON, TransferClass.OTHER -> t.copy(needsReview = false)
            }
        }
        return if (t.categoryId != null) t else t.copy(categoryId = categoryFor(t))
    }

    fun categoryFor(t: TransactionEntity): Long? {
        t.merchantClean?.let { m -> merchantRules[m]?.let { return it } }
        val byKind = when {
            t.type == TransactionType.TRANSFER -> CategoryKeys.TRANSFERS
            t.kind == TxnKind.CASH_WITHDRAWAL -> CategoryKeys.CASH
            t.needsReview -> CategoryKeys.TRANSFERS
            t.type == TransactionType.INCOME -> CategoryKeys.INCOME
            else -> null
        }
        byKind?.let { return idOf(it) }
        return MerchantCatalog.categoryFor(t.merchantClean)?.let { idOf(it) }
    }
}

@Singleton
class Categorizer @Inject constructor(private val db: AppDatabase) {
    suspend fun context(): CategorizationContext {
        val rules = db.ruleDao()
        return CategorizationContext(
            categoryIds = db.categoryDao().getAll().mapNotNull { c -> c.systemKey?.let { it to c.id } }.toMap(),
            merchantRules = rules.merchantRules().associate { it.merchantClean to it.categoryId },
            transferRules = rules.transferRules().associate { it.counterpartyKey to it.classification },
        )
    }

    /** Fills in categories for SMS transactions that have none (e.g. after the built-in table grows). */
    suspend fun categoriseMissing() {
        val ctx = context()
        db.transactionDao().getUncategorised().forEach { t ->
            ctx.categoryFor(t)?.let { db.transactionDao().setCategory(t.id, it) }
        }
    }
}
