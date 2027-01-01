package com.smsledger.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.smsledger.app.domain.BackfillRange
import com.smsledger.app.domain.TransactionSource
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.domain.UnparsedStatus
import com.smsledger.app.parser.TxnKind
import kotlinx.coroutines.flow.Flow

@Dao
interface BankDao {
    @Query("SELECT * FROM banks WHERE isTracked = 1 ORDER BY displayName COLLATE NOCASE")
    fun observeTracked(): Flow<List<BankEntity>>

    @Query("SELECT * FROM banks ORDER BY displayName COLLATE NOCASE")
    fun observeAll(): Flow<List<BankEntity>>

    @Query("SELECT * FROM banks")
    suspend fun getAll(): List<BankEntity>

    @Query("SELECT * FROM banks WHERE senderId = :senderId COLLATE NOCASE LIMIT 1")
    suspend fun getBySender(senderId: String): BankEntity?

    @Query("SELECT * FROM banks WHERE id = :id")
    suspend fun getById(id: Long): BankEntity?

    @Query("SELECT * FROM banks WHERE isTracked = 1")
    suspend fun getTracked(): List<BankEntity>

    @Query("UPDATE banks SET lastImportAt = :at WHERE id = :id")
    suspend fun setLastImport(id: Long, at: Long)

    @Query("UPDATE banks SET backfillRange = :range WHERE isTracked = 1")
    suspend fun setRangeForTracked(range: BackfillRange)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(bank: BankEntity): Long

    @Update
    suspend fun update(bank: BankEntity)

    @Query("UPDATE banks SET isTracked = :tracked WHERE id = :id")
    suspend fun setTracked(id: Long, tracked: Boolean)

    /** Deleting a bank cascades to its transactions and unparsed messages. */
    @Query("DELETE FROM banks WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder, name COLLATE NOCASE")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder, name COLLATE NOCASE")
    suspend fun getAll(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Query("SELECT id FROM categories WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun idByName(name: String): Long?

    @Query("SELECT id FROM categories WHERE systemKey = :key LIMIT 1")
    suspend fun idByKey(key: String): Long?

    @Query("SELECT COUNT(*) FROM categories WHERE name = :name COLLATE NOCASE AND id != :excludeId")
    suspend fun countWithName(name: String, excludeId: Long = 0): Int

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM categories")
    suspend fun maxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity): Long

    @Query("UPDATE categories SET name = :name, colorArgb = :color, isLuxury = :luxury, isSavings = :savings WHERE id = :id")
    suspend fun update(id: Long, name: String, color: Int, luxury: Boolean, savings: Boolean)

    /** Transactions in this category become uncategorised; merchant rules pointing at it are removed (FK cascade). */
    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :id")
    suspend fun transactionCount(id: Long): Int

    @Query("UPDATE categories SET isLuxury = :luxury, isSavings = :savings WHERE id = :id")
    suspend fun setGroupFlags(id: Long, luxury: Boolean, savings: Boolean)
}

@Dao
interface RuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMerchantRule(rule: MerchantRuleEntity)

    @Query("SELECT * FROM merchant_rules")
    suspend fun merchantRules(): List<MerchantRuleEntity>

    @Query("DELETE FROM merchant_rules WHERE merchantClean = :merchant")
    suspend fun deleteMerchantRule(merchant: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransferRule(rule: TransferRuleEntity)

    @Query("SELECT * FROM transfer_rules")
    suspend fun transferRules(): List<TransferRuleEntity>
}

@Dao
interface UnparsedDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoringDuplicates(items: List<UnparsedSmsEntity>): List<Long>

    @Query(
        """
        SELECT u.id, u.bankId, u.body, u.timestamp, b.displayName AS bankName, b.colorArgb AS bankColor
        FROM unparsed_sms u JOIN banks b ON b.id = u.bankId
        WHERE u.status = 'PENDING' ORDER BY u.timestamp DESC
        """
    )
    fun observePending(): Flow<List<UnparsedRow>>

    @Query("SELECT COUNT(*) FROM unparsed_sms WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("UPDATE unparsed_sms SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: UnparsedStatus)

    /** Messages that a newer parser can now read are no longer "unparsed". */
    @Query("DELETE FROM unparsed_sms WHERE smsHash IN (:hashes)")
    suspend fun deleteByHashes(hashes: List<String>)

    @Query("DELETE FROM unparsed_sms")
    suspend fun deleteAll()
}

data class UnparsedRow(
    val id: Long,
    val bankId: Long,
    val body: String,
    val timestamp: Long,
    val bankName: String,
    val bankColor: Int,
)

/** A transaction joined with its bank and category, for lists. */
data class TransactionListRow(
    val id: Long,
    val bankId: Long,
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    val timestamp: Long,
    val merchantClean: String?,
    val merchantRaw: String?,
    val kind: TxnKind?,
    val needsReview: Boolean,
    val isRefund: Boolean,
    val accountSuffix: String?,
    val notes: String?,
    val bankName: String,
    val bankColor: Int,
    val categoryId: Long?,
    val categoryName: String?,
    val categoryColor: Int?,
    val source: TransactionSource = TransactionSource.SMS,
    /** The user has checked this transaction and marked it safe. */
    val isSafe: Boolean = false,
) {
    /** Money that left an account, including moves counted as own-account transfers. Keep in step with IS_DEBIT. */
    val isDebit: Boolean
        get() = type == TransactionType.EXPENSE ||
            (type == TransactionType.TRANSFER && kind != null && kind != TxnKind.ACCOUNT_CREDIT)
}

/** Per-bank totals for one period. Refunds reduce spending instead of counting as income. */
data class BankTotalsRow(
    val bankId: Long,
    val incomeMinor: Long,
    val expenseMinor: Long,
    val transferMinor: Long,
)

/** Spending for one category in a period. Null category = uncategorised. */
data class CategorySpendRow(
    val categoryId: Long?,
    val name: String?,
    val colorArgb: Int?,
    val isLuxury: Boolean?,
    val isSavings: Boolean?,
    val totalMinor: Long,
    val count: Int,
)

data class MonthSumRow(val ym: String, val incomeMinor: Long, val expenseMinor: Long)

data class MerchantSpendRow(val merchantClean: String, val merchantRaw: String?, val count: Int, val totalMinor: Long)

/** Identifies a transaction in safe_marks. Stable across SMS rebuilds, which give rows new ids. */
private const val SAFE_KEY = "COALESCE(t.smsHash, 'manual:' || t.id)"

private const val IS_SAFE = "EXISTS (SELECT 1 FROM safe_marks s WHERE s.txKey = $SAFE_KEY)"

/**
 * Transfers are included because remembered transfer answers are applied automatically by description
 * ("EBL Account Transfer"), so an unauthorised transfer could otherwise be filed away without being seen.
 */
private const val IS_DEBIT = "(t.type = 'EXPENSE' OR (t.type = 'TRANSFER' AND t.kind IS NOT NULL AND t.kind <> 'ACCOUNT_CREDIT'))"

private const val LIST_COLUMNS = """
    t.id, t.bankId, t.type, t.amountMinor, t.currency, t.timestamp, t.merchantClean, t.merchantRaw,
    t.kind, t.needsReview, t.isRefund, t.accountSuffix, t.notes, b.displayName AS bankName, b.colorArgb AS bankColor,
    t.categoryId, c.name AS categoryName, c.colorArgb AS categoryColor, t.source,
    $IS_SAFE AS isSafe
"""

@Dao
interface TransactionDao {
    /** Returns -1 for rows skipped because the smsHash already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoringDuplicates(transactions: List<TransactionEntity>): List<Long>

    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    /**
     * Transactions in [from, to), newest first. Filters are optional:
     * [bankId], [categoryId] (use [uncategorised] for expenses with no category) and a merchant [query].
     */
    @Query(
        """
        SELECT $LIST_COLUMNS
        FROM transactions t
        JOIN banks b ON b.id = t.bankId
        LEFT JOIN categories c ON c.id = t.categoryId
        WHERE t.timestamp >= :from AND t.timestamp < :to
          AND (:bankId IS NULL OR t.bankId = :bankId)
          AND (:categoryId IS NULL OR t.categoryId = :categoryId)
          AND (:uncategorised = 0 OR (t.categoryId IS NULL AND t.type = 'EXPENSE'))
          AND (:query IS NULL OR t.merchantRaw LIKE '%' || :query || '%' OR t.merchantClean LIKE '%' || :query || '%')
        ORDER BY t.timestamp DESC
        LIMIT :limit
        """
    )
    fun observeList(
        from: Long,
        to: Long,
        bankId: Long? = null,
        categoryId: Long? = null,
        uncategorised: Boolean = false,
        query: String? = null,
        limit: Int = 1000,
    ): Flow<List<TransactionListRow>>

    @Query("SELECT $LIST_COLUMNS FROM transactions t JOIN banks b ON b.id = t.bankId LEFT JOIN categories c ON c.id = t.categoryId WHERE t.id = :id")
    fun observeRow(id: Long): Flow<TransactionListRow?>

    /** Transfer-looking transactions waiting for the user to say what they are. */
    @Query(
        """
        SELECT $LIST_COLUMNS FROM transactions t JOIN banks b ON b.id = t.bankId LEFT JOIN categories c ON c.id = t.categoryId
        WHERE t.needsReview = 1 ORDER BY t.timestamp DESC
        """
    )
    fun observeNeedsReview(): Flow<List<TransactionListRow>>

    /** Every debit the user has not marked safe, newest first. */
    @Query(
        """
        SELECT $LIST_COLUMNS FROM transactions t JOIN banks b ON b.id = t.bankId LEFT JOIN categories c ON c.id = t.categoryId
        WHERE $IS_DEBIT AND NOT $IS_SAFE ORDER BY t.timestamp DESC, t.id DESC
        """
    )
    fun observeUncheckedDebits(): Flow<List<TransactionListRow>>

    @Query("INSERT OR IGNORE INTO safe_marks (txKey) SELECT $SAFE_KEY FROM transactions t WHERE t.id = :id")
    suspend fun markSafe(id: Long)

    /** Marks every debit up to [maxId]. Ids only grow, so debits that arrive later are not marked unseen. */
    @Query("INSERT OR IGNORE INTO safe_marks (txKey) SELECT $SAFE_KEY FROM transactions t WHERE $IS_DEBIT AND t.id <= :maxId")
    suspend fun markDebitsSafeUpTo(maxId: Long)

    @Query("DELETE FROM safe_marks WHERE txKey = (SELECT $SAFE_KEY FROM transactions t WHERE t.id = :id)")
    suspend fun unmarkSafe(id: Long)

    @Query(
        """
        SELECT merchantClean, MAX(merchantRaw) AS merchantRaw, COUNT(*) AS count, SUM(amountMinor) AS totalMinor
        FROM transactions
        WHERE type = 'EXPENSE' AND categoryId IS NULL AND merchantClean IS NOT NULL
        GROUP BY merchantClean ORDER BY totalMinor DESC
        """
    )
    fun observeUncategorisedMerchants(): Flow<List<MerchantSpendRow>>

    @Query(
        """
        SELECT (SELECT COUNT(*) FROM transactions WHERE needsReview = 1)
          + (SELECT COUNT(DISTINCT merchantClean) FROM transactions WHERE type = 'EXPENSE' AND categoryId IS NULL AND merchantClean IS NOT NULL)
          + (SELECT COUNT(*) FROM unparsed_sms WHERE status = 'PENDING')
        """
    )
    fun observeReviewCount(): Flow<Int>

    @Query("SELECT * FROM transactions WHERE categoryId IS NULL AND source = 'SMS'")
    suspend fun getUncategorised(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE merchantClean = :merchant")
    suspend fun getByMerchant(merchant: String): List<TransactionEntity>

    @Query("UPDATE transactions SET categoryId = :categoryId WHERE id = :id")
    suspend fun setCategory(id: Long, categoryId: Long?)

    @Query("UPDATE transactions SET categoryId = :categoryId WHERE merchantClean = :merchant")
    suspend fun setCategoryForMerchant(merchant: String, categoryId: Long?)

    @Query(
        """
        SELECT bankId,
          COALESCE(SUM(CASE WHEN type = 'INCOME' AND isRefund = 0 THEN amountMinor END), 0) AS incomeMinor,
          COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amountMinor END), 0)
            - COALESCE(SUM(CASE WHEN type = 'INCOME' AND isRefund = 1 THEN amountMinor END), 0) AS expenseMinor,
          COALESCE(SUM(CASE WHEN type = 'TRANSFER' THEN amountMinor END), 0) AS transferMinor
        FROM transactions
        WHERE timestamp >= :from AND timestamp < :to
        GROUP BY bankId
        """
    )
    fun observeBankTotals(from: Long, to: Long): Flow<List<BankTotalsRow>>

    @Query(
        """
        SELECT t.categoryId, c.name, c.colorArgb, c.isLuxury, c.isSavings, SUM(t.amountMinor) AS totalMinor, COUNT(*) AS count
        FROM transactions t LEFT JOIN categories c ON c.id = t.categoryId
        WHERE t.type = 'EXPENSE' AND t.timestamp >= :from AND t.timestamp < :to
        GROUP BY t.categoryId ORDER BY totalMinor DESC
        """
    )
    fun observeCategorySpend(from: Long, to: Long): Flow<List<CategorySpendRow>>

    /** Income and spending per calendar month (device time zone) from [from] onwards. */
    @Query(
        """
        SELECT strftime('%Y-%m', timestamp / 1000, 'unixepoch', 'localtime') AS ym,
          COALESCE(SUM(CASE WHEN type = 'INCOME' AND isRefund = 0 THEN amountMinor END), 0) AS incomeMinor,
          COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amountMinor END), 0) AS expenseMinor
        FROM transactions WHERE timestamp >= :from GROUP BY ym ORDER BY ym
        """
    )
    fun observeMonthlySums(from: Long): Flow<List<MonthSumRow>>

    @Query("DELETE FROM transactions WHERE source = 'SMS'")
    suspend fun deleteAllFromSms()

    /** Removes a hand-entered transaction. SMS ones are never deleted this way. */
    @Query("DELETE FROM transactions WHERE id = :id AND source = 'MANUAL'")
    suspend fun deleteManual(id: Long)

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int
}
