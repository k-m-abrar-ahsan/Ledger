package com.smsledger.app.ui.banks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smsledger.app.R
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.prefs.SettingsRepository
import com.smsledger.app.data.repo.BankRepository
import com.smsledger.app.data.repo.PeriodRepository
import com.smsledger.app.data.repo.TransactionRepository
import com.smsledger.app.data.repo.TxFilter
import com.smsledger.app.domain.Bank
import com.smsledger.app.domain.Money
import com.smsledger.app.domain.MonthTotals
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.ui.components.FabClearance
import com.smsledger.app.ui.components.AppCard
import com.smsledger.app.ui.components.ColorDot
import com.smsledger.app.ui.components.DayGroupedTransactions
import com.smsledger.app.ui.components.HeroCard
import com.smsledger.app.ui.components.PeriodSelector
import com.smsledger.app.ui.components.RefreshBox
import com.smsledger.app.ui.components.spentLabel
import com.smsledger.app.ui.components.ScreenHeader
import com.smsledger.app.ui.home.BankMonth
import com.smsledger.app.ui.home.OverviewViewModel
import com.smsledger.app.ui.theme.AmountStyle
import com.smsledger.app.ui.theme.Brand
import com.smsledger.app.ui.theme.incomeColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth
import javax.inject.Inject

@Composable
fun BanksScreen(
    contentPadding: PaddingValues,
    onBank: (Long) -> Unit,
    onManage: () -> Unit,
    vm: OverviewViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    RefreshBox(Modifier.fillMaxSize().padding(contentPadding)) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = FabClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                ScreenHeader(stringResource(R.string.nav_banks)) {
                    TextButton(onClick = onManage) { Text(stringResource(R.string.banks_manage)) }
                }
            }
            item { PeriodSelector(state.period, vm::setPeriod) }
            if (!state.loading && state.banks.isEmpty()) {
                item { Text(stringResource(R.string.overview_no_banks), style = MaterialTheme.typography.bodyMedium) }
            }
            items(state.banks, key = { it.bank.id }) { bm -> BankRowCard(bm, state.currency) { onBank(bm.bank.id) } }
        }
    }
}

@Composable
private fun BankRowCard(bm: BankMonth, currency: String, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorDot(bm.bank.colorArgb, size = 12.dp)
                Spacer(Modifier.width(10.dp))
                Text(bm.bank.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.Gray)
            }
            Spacer(Modifier.height(16.dp))
            Row {
                Stat(stringResource(R.string.bank_spent), Money.formatCompact(bm.totals.expenseMinor, currency), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                Stat(stringResource(R.string.bank_received), Money.formatCompact(bm.totals.incomeMinor, currency), incomeColor(), Modifier.weight(1f))
                Stat(stringResource(R.string.totals_net), Money.formatCompact(bm.totals.netMinor, currency), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = AmountStyle, color = color, maxLines = 1)
    }
}

data class BankDetailUiState(
    val bank: Bank? = null,
    val period: Period = Period.Month(YearMonth.now()),
    val currency: String = SettingsRepository.DEFAULT_CURRENCY,
    val totals: MonthTotals = MonthTotals.ZERO,
    val transactions: List<TransactionListRow> = emptyList(),
    val loading: Boolean = true,
    val flow: FlowFilter = FlowFilter.ALL,
    /** Whether any own-account transfers exist in the period (the Transfers chip is shown only then). */
    val hasTransfers: Boolean = false,
)

/** Which way the money moved. Own-account transfers are neither in nor out. */
enum class FlowFilter {
    ALL, IN, OUT, TRANSFER;

    fun matches(type: TransactionType) = when (this) {
        ALL -> true
        IN -> type == TransactionType.INCOME
        OUT -> type == TransactionType.EXPENSE
        TRANSFER -> type == TransactionType.TRANSFER
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BankDetailViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    banks: BankRepository,
    transactions: TransactionRepository,
    settings: SettingsRepository,
    private val periods: PeriodRepository,
) : ViewModel() {
    private val bankId: Long = checkNotNull(savedStateHandle.get<Long>(ARG_BANK_ID))
    private val period = periods.period
    private val flowFilter = savedStateHandle.getStateFlow(ARG_FLOW, FlowFilter.ALL.name)

    val state: StateFlow<BankDetailUiState> = combine(
        period,
        period.flatMapLatest { p -> transactions.observeTotals(p).map { it.byBank[bankId] ?: MonthTotals.ZERO } },
        period.flatMapLatest { p -> transactions.observeList(p, TxFilter(bankId = bankId)) },
        banks.observeAll().map { list -> list.firstOrNull { it.id == bankId } },
        settings.settings,
    ) { m, totals, list, bank, s ->
        BankDetailUiState(bank, m, s.currency, totals, list, loading = false)
    }.combine(flowFilter) { st, name ->
        val flow = FlowFilter.valueOf(name)
        st.copy(
            transactions = st.transactions.filter { flow.matches(it.type) },
            flow = flow,
            hasTransfers = st.transactions.any { it.type == TransactionType.TRANSFER },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BankDetailUiState())

    fun setPeriod(value: Period) = periods.set(value)
    fun setFlow(value: FlowFilter) { savedStateHandle[ARG_FLOW] = value.name }

    companion object {
        const val ARG_BANK_ID = "bankId"
        private const val ARG_FLOW = "flow"
    }
}

@Composable
fun BankDetailScreen(contentPadding: PaddingValues, onTransaction: (TransactionListRow) -> Unit, vm: BankDetailViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val bankColor = Color(state.bank?.colorArgb ?: 0xFF047857.toInt())
    RefreshBox(Modifier.fillMaxSize().padding(contentPadding)) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = FabClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item { PeriodSelector(state.period, vm::setPeriod) }
            item {
                HeroCard(
                    label = spentLabel(state.period),
                    amountMinor = state.totals.expenseMinor,
                    currency = state.currency,
                    brush = Brand.bankGradient(bankColor),
                    stats = listOf(
                        stringResource(R.string.bank_received) to Money.formatCompact(state.totals.incomeMinor, state.currency),
                        stringResource(R.string.totals_net) to Money.formatCompact(state.totals.netMinor, state.currency),
                    ),
                )
            }
            item { FlowChips(state, vm::setFlow) }
            if (!state.loading && state.transactions.isEmpty()) {
                item {
                    Text(
                        stringResource(if (state.flow == FlowFilter.ALL) R.string.overview_empty else R.string.tx_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                if (state.flow != FlowFilter.ALL) item { FlowSummary(state) }
                item { DayGroupedTransactions(state.transactions, showBank = false, onClick = onTransaction) }
            }
        }
    }
}

/** All / Money in / Money out (and Transfers when there are any) for this bank's list. */
@Composable
private fun FlowChips(state: BankDetailUiState, onSelect: (FlowFilter) -> Unit) {
    val options = listOfNotNull(
        FlowFilter.ALL,
        FlowFilter.IN,
        FlowFilter.OUT,
        FlowFilter.TRANSFER.takeIf { state.hasTransfers || state.flow == FlowFilter.TRANSFER },
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { f ->
            FilterChip(
                selected = state.flow == f,
                onClick = { onSelect(f) },
                label = { Text(stringResource(flowLabel(f))) },
                leadingIcon = flowIcon(f)?.let { icon -> { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) } },
            )
        }
    }
}

/** "12 transactions · ৳45,000" for the filtered list. */
@Composable
private fun FlowSummary(state: BankDetailUiState) {
    val total = state.transactions.sumOf { it.amountMinor }
    val count = state.transactions.size
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            pluralStringResource(R.plurals.dash_tx_count, count, count),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            Money.formatCompact(total, state.currency),
            style = AmountStyle,
            color = if (state.flow == FlowFilter.IN) incomeColor() else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun flowLabel(f: FlowFilter): Int = when (f) {
    FlowFilter.ALL -> R.string.tx_all_categories
    FlowFilter.IN -> R.string.kind_credit
    FlowFilter.OUT -> R.string.kind_debit
    FlowFilter.TRANSFER -> R.string.manual_type_transfer
}

private fun flowIcon(f: FlowFilter): ImageVector? = when (f) {
    FlowFilter.ALL -> null
    FlowFilter.IN -> Icons.Outlined.ArrowDownward
    FlowFilter.OUT -> Icons.Outlined.ArrowUpward
    FlowFilter.TRANSFER -> Icons.Outlined.SwapHoriz
}
