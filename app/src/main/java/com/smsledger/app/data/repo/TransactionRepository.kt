package com.smsledger.app.data.repo

import com.smsledger.app.data.db.AppDatabase
import com.smsledger.app.data.db.CategorySpendRow
import com.smsledger.app.data.db.MerchantSpendRow
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.db.UnparsedRow
import com.smsledger.app.domain.MonthTotals
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.UnparsedStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class PeriodTotals(val overall: MonthTotals, val byBank: Map<Long, MonthTotals>)

data class MonthPoint(val month: YearMonth, val incomeMinor: Long, val expenseMinor: Long)

/** Filters for transaction lists. [categoryId] = [UNCATEGORISED] selects expenses without a category. */
data class TxFilter(val bankId: Long? = null, val categoryId: Long? = null, val query: String? = null) {
    companion object {
        const val UNCATEGORISED = -1L
    }
}

@Singleton
class TransactionRepository @Inject constructor(
    db: AppDatabase,
) {
    private val dao = db.transactionDao()
    private val unparsed = db.unparsedDao()

    fun observeTotals(period: Period, zone: ZoneId = ZoneId.systemDefault()): Flow<PeriodTotals> {
        val (from, to) = period.bounds(zone)
        return dao.observeBankTotals(from, to).map { rows ->
            val byBank = rows.associate { it.bankId to MonthTotals(it.incomeMinor, it.expenseMinor, it.transferMinor) }
            val overall = byBank.values.fold(MonthTotals.ZERO) { acc, t ->
                MonthTotals(acc.incomeMinor + t.incomeMinor, acc.expenseMinor + t.expenseMinor, acc.transferMinor + t.transferMinor)
            }
            PeriodTotals(overall, byBank)
        }
    }

    fun observeList(
        period: Period,
        filter: TxFilter = TxFilter(),
        limit: Int = 1000,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Flow<List<TransactionListRow>> {
        val (from, to) = period.bounds(zone)
        val uncategorised = filter.categoryId == TxFilter.UNCATEGORISED
        return dao.observeList(
            from = from,
            to = to,
            bankId = filter.bankId,
            categoryId = filter.categoryId.takeUnless { uncategorised },
            uncategorised = uncategorised,
            query = filter.query?.trim()?.takeIf { it.isNotEmpty() },
            limit = limit,
        )
    }

    fun observeCategorySpend(period: Period, zone: ZoneId = ZoneId.systemDefault()): Flow<List<CategorySpendRow>> {
        val (from, to) = period.bounds(zone)
        return dao.observeCategorySpend(from, to)
    }

    /** The last [count] months ending at [end], with zero-filled gaps. */
    fun observeTrend(end: YearMonth, count: Int = 6, zone: ZoneId = ZoneId.systemDefault()): Flow<List<MonthPoint>> {
        val start = end.minusMonths((count - 1).toLong())
        val (from, _) = Period.Month(start).bounds(zone)
        return dao.observeMonthlySums(from).map { rows ->
            val byMonth = rows.associateBy { it.ym }
            (0 until count).map { i ->
                val m = start.plusMonths(i.toLong())
                val r = byMonth[m.toString()]
                MonthPoint(m, r?.incomeMinor ?: 0, r?.expenseMinor ?: 0)
            }
        }
    }

    fun observeNeedsReview(): Flow<List<TransactionListRow>> = dao.observeNeedsReview()

    /** Debits the user has not marked safe yet. */
    fun observeUncheckedDebits(): Flow<List<TransactionListRow>> = dao.observeUncheckedDebits()

    suspend fun setSafe(id: Long, safe: Boolean) = if (safe) dao.markSafe(id) else dao.unmarkSafe(id)

    /** Marks the debits in [shown] and any older ones safe, but not ones that arrived after the list was shown. */
    suspend fun markAllSafe(shown: List<TransactionListRow>) {
        shown.maxOfOrNull { it.id }?.let { dao.markDebitsSafeUpTo(it) }
    }

    fun observeUncategorisedMerchants(): Flow<List<MerchantSpendRow>> = dao.observeUncategorisedMerchants()

    fun observeReviewCount(): Flow<Int> = dao.observeReviewCount()

    fun observePendingUnparsed(): Flow<List<UnparsedRow>> = unparsed.observePending()

    suspend fun dismissUnparsed(id: Long) = unparsed.setStatus(id, UnparsedStatus.IGNORED)

}
