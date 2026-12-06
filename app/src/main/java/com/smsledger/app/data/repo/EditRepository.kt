package com.smsledger.app.data.repo

import androidx.room.withTransaction
import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.CategoryEntity
import com.smsledger.app.data.db.MerchantRuleEntity
import com.smsledger.app.data.db.TransactionEntity
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.db.TransferRuleEntity
import com.smsledger.app.domain.CategoryKeys
import com.smsledger.app.domain.SpendGroup
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.domain.TransferClass
import com.smsledger.app.parser.TxnKind
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

enum class CategoryError { BLANK, TOO_LONG, DUPLICATE }

sealed interface CategoryResult {
    data class Ok(val id: Long) : CategoryResult
    data class Error(val error: CategoryError) : CategoryResult
}

private const val MAX_NAME = 30

/** User corrections. Each one can become a remembered rule so the app does not ask again. */
@Singleton
class EditRepository @Inject constructor(private val db: AppDatabase) {
    private val tx = db.transactionDao()
    private val rules = db.ruleDao()

    fun observeCategories(): Flow<List<CategoryEntity>> = db.categoryDao().observeAll()

    fun observeRow(id: Long): Flow<TransactionListRow?> = tx.observeRow(id)

    /** Moves a category to Essentials, Luxury or Savings & investments. */
    suspend fun setGroup(categoryId: Long, group: SpendGroup) = db.categoryDao().setGroupFlags(categoryId, group.isLuxury, group.isSavings)

    /** Creates a user category. Returns its id, or a [CategoryError] for blank or duplicate names. */
    suspend fun createCategory(name: String, color: Int, group: SpendGroup): CategoryResult {
        val clean = name.trim().replace(Regex("\\s+"), " ")
        validate(clean, excludeId = 0)?.let { return it }
        val dao = db.categoryDao()
        val id = dao.insert(
            CategoryEntity(name = clean, isLuxury = group.isLuxury, isSavings = group.isSavings, colorArgb = color, iconKey = "category", sortOrder = dao.maxSortOrder() + 1),
        )
        return CategoryResult.Ok(id)
    }

    /** Renames/recolours any category, built-in ones included (logic refers to built-ins by key, not name). */
    suspend fun updateCategory(id: Long, name: String, color: Int, group: SpendGroup): CategoryResult {
        val clean = name.trim().replace(Regex("\\s+"), " ")
        validate(clean, excludeId = id)?.let { return it }
        db.categoryDao().update(id, clean, color, group.isLuxury, group.isSavings)
        return CategoryResult.Ok(id)
    }

    /** Deletes a category. Its transactions become uncategorised and merchant rules to it are dropped. */
    suspend fun deleteCategory(id: Long) = db.categoryDao().delete(id)

    suspend fun transactionCount(categoryId: Long): Int = db.categoryDao().transactionCount(categoryId)

    private suspend fun validate(name: String, excludeId: Long): CategoryResult? = when {
        name.isEmpty() -> CategoryResult.Error(CategoryError.BLANK)
        name.length > MAX_NAME -> CategoryResult.Error(CategoryError.TOO_LONG)
        db.categoryDao().countWithName(name, excludeId) > 0 -> CategoryResult.Error(CategoryError.DUPLICATE)
        else -> null
    }

    /**
     * Sets a category. With [applyToMerchant], every transaction from the same merchant (past and future)
     * gets it too, and the choice becomes a permanent rule.
     */
    suspend fun setCategory(transactionId: Long, categoryId: Long, applyToMerchant: Boolean) = db.withTransaction {
        val t = tx.getById(transactionId) ?: return@withTransaction
        val merchant = t.merchantClean
        if (applyToMerchant && merchant != null) {
            rules.upsertMerchantRule(MerchantRuleEntity(merchantClean = merchant, categoryId = categoryId))
            tx.setCategoryForMerchant(merchant, categoryId)
        } else {
            tx.setCategory(transactionId, categoryId)
        }
    }

    /** Assigns a category to every transaction of a merchant and remembers it (from the review queue). */
    suspend fun setMerchantCategory(merchantClean: String, categoryId: Long) = db.withTransaction {
        rules.upsertMerchantRule(MerchantRuleEntity(merchantClean = merchantClean, categoryId = categoryId))
        tx.setCategoryForMerchant(merchantClean, categoryId)
    }

    /**
     * Answers "what is this transfer?". The answer is remembered per destination (the clean merchant/description)
     * and applied to all its transactions. Own-account transfers become TRANSFER and leave income and spending totals.
     */
    suspend fun classifyTransfer(transactionId: Long, classification: TransferClass) = db.withTransaction {
        val t = tx.getById(transactionId) ?: return@withTransaction
        val transfersCategory = db.categoryDao().idByKey(CategoryKeys.TRANSFERS)
        val incomeCategory = db.categoryDao().idByKey(CategoryKeys.INCOME)
        val targets = t.merchantClean?.let { key ->
            rules.upsertTransferRule(TransferRuleEntity(counterpartyKey = key, classification = classification))
            tx.getByMerchant(key)
        } ?: listOf(t)
        targets.forEach { row -> tx.update(classified(row, classification, transfersCategory, incomeCategory)) }
    }

    private fun classified(t: TransactionEntity, c: TransferClass, transfersCategory: Long?, incomeCategory: Long?): TransactionEntity =
        when (c) {
            TransferClass.OWN_ACCOUNT -> t.copy(type = TransactionType.TRANSFER, needsReview = false, categoryId = transfersCategory)
            TransferClass.PERSON, TransferClass.OTHER -> {
                val type = originalType(t)
                // Money received from someone else is income; money sent stays in "Transfers" spending unless recategorised.
                val category = if (type == TransactionType.INCOME && t.categoryId == transfersCategory) incomeCategory else t.categoryId
                t.copy(type = type, needsReview = false, categoryId = category)
            }
        }

    /** The income/expense direction a transaction had before it was (possibly) marked as a transfer. */
    private fun originalType(t: TransactionEntity): TransactionType = when {
        t.type != TransactionType.TRANSFER -> t.type
        t.kind == TxnKind.ACCOUNT_CREDIT -> TransactionType.INCOME
        else -> TransactionType.EXPENSE
    }
}
