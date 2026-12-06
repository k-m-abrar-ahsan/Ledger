package com.smsledger.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.smsledger.app.data.db.CategorySpendRow
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.prefs.SettingsRepository
import com.smsledger.app.data.repo.BankRepository
import com.smsledger.app.data.repo.EditRepository
import com.smsledger.app.data.repo.MonthPoint
import com.smsledger.app.data.repo.PeriodRepository
import com.smsledger.app.data.repo.PeriodTotals
import com.smsledger.app.data.repo.TransactionRepository
import com.smsledger.app.domain.Bank
import com.smsledger.app.domain.MonthTotals
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.SpendGroup
import com.smsledger.app.worker.ImportProgress
import com.smsledger.app.worker.ImportScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

data class BankMonth(val bank: Bank, val totals: MonthTotals)

data class OverviewUiState(
    val loading: Boolean = true,
    val period: Period = Period.Month(YearMonth.now()),
    val currency: String = SettingsRepository.DEFAULT_CURRENCY,
    val overall: MonthTotals = MonthTotals.ZERO,
    val banks: List<BankMonth> = emptyList(),
    val recent: List<TransactionListRow> = emptyList(),
    val categories: List<CategorySpendRow> = emptyList(),
    val trend: List<MonthPoint> = emptyList(),
    val importProgress: ImportProgress? = null,
    val reviewCount: Int = 0,
) {
    /** Spending in categories of one group (uncategorised spending belongs to none). */
    fun groupMinor(group: SpendGroup): Long =
        categories.filter { it.categoryId != null && SpendGroup.of(it.isLuxury, it.isSavings) == group }.sumOf { it.totalMinor }
    val categorisedMinor: Long get() = categories.filter { it.categoryId != null }.sumOf { it.totalMinor }
    val uncategorisedMinor: Long get() = categories.filter { it.categoryId == null }.sumOf { it.totalMinor }
}

private data class PeriodData(
    val period: Period,
    val totals: PeriodTotals,
    val recent: List<TransactionListRow>,
    val categories: List<CategorySpendRow>,
    val trend: List<MonthPoint>,
)

/** Dashboard data for the selected period. Shared by the Overview and Banks tabs. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OverviewViewModel @Inject constructor(
    banks: BankRepository,
    transactions: TransactionRepository,
    settings: SettingsRepository,
    importScheduler: ImportScheduler,
    private val periods: PeriodRepository,
    private val edits: EditRepository,
) : ViewModel() {
    private val periodData = periods.period.flatMapLatest { p ->
        combine(
            transactions.observeTotals(p),
            transactions.observeList(p, limit = 8),
            transactions.observeCategorySpend(p),
            transactions.observeTrend(p.trendEnd()),
        ) { totals, recent, categories, trend -> PeriodData(p, totals, recent, categories, trend) }
    }

    val state: StateFlow<OverviewUiState> = combine(
        periodData,
        banks.observeTracked(),
        settings.settings,
        importScheduler.observeProgress(),
        transactions.observeReviewCount(),
    ) { data, tracked, s, progress, review ->
        OverviewUiState(
            loading = false,
            period = data.period,
            currency = s.currency,
            overall = data.totals.overall,
            banks = tracked.map { BankMonth(it, data.totals.byBank[it.id] ?: MonthTotals.ZERO) },
            recent = data.recent,
            categories = data.categories,
            trend = data.trend,
            importProgress = progress,
            reviewCount = review,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OverviewUiState())

    fun setPeriod(value: Period) = periods.set(value)

    /** Moves a category to Essentials, Luxury or Savings; the dashboard updates immediately. */
    fun setGroup(categoryId: Long, group: SpendGroup) {
        viewModelScope.launch { edits.setGroup(categoryId, group) }
    }
}
