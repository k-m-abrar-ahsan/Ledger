package com.smsledger.app.ui.home

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smsledger.app.R
import com.smsledger.app.data.db.CategorySpendRow
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.repo.TxFilter
import com.smsledger.app.domain.Money
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.SpendGroup
import com.smsledger.app.ui.components.FabClearance
import com.smsledger.app.ui.components.GroupMoveButton
import com.smsledger.app.ui.components.SpendGroupOrder
import com.smsledger.app.ui.components.groupColor
import com.smsledger.app.ui.components.groupLabel
import com.smsledger.app.ui.components.AppCard
import com.smsledger.app.ui.components.AppLogo
import com.smsledger.app.ui.components.ColorDot
import com.smsledger.app.ui.components.DayGroupedTransactions
import com.smsledger.app.ui.components.DonutChart
import com.smsledger.app.ui.components.HeroCard
import com.smsledger.app.ui.components.PeriodSelector
import com.smsledger.app.ui.components.spentLabel
import com.smsledger.app.ui.components.ProportionBar
import com.smsledger.app.ui.components.RefreshBox
import com.smsledger.app.ui.components.SectionTitle
import com.smsledger.app.ui.components.Slice
import com.smsledger.app.ui.components.SplitBar
import com.smsledger.app.ui.components.SyncStatusLine
import com.smsledger.app.ui.components.TrendBars
import com.smsledger.app.ui.theme.AmountStyle
import com.smsledger.app.ui.theme.Brand
import com.smsledger.app.ui.theme.incomeColor
import com.smsledger.app.worker.ImportProgress
private val UncategorisedColor = Color(0xFF94A3B8)

@Composable
fun OverviewScreen(
    contentPadding: PaddingValues,
    onBank: (Long) -> Unit,
    onAllBanks: () -> Unit,
    onReview: () -> Unit,
    onTransactions: (categoryId: Long?) -> Unit,
    onTransaction: (TransactionListRow) -> Unit,
    onEditCategories: () -> Unit,
    vm: OverviewViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    RefreshBox(Modifier.fillMaxSize().padding(contentPadding)) {
        OverviewContent(
            state, PaddingValues(), vm::setPeriod, onBank, onAllBanks, onReview, onTransactions, onTransaction,
            statusLine = { SyncStatusLine() },
            onSetGroup = vm::setGroup,
            onEditCategories = onEditCategories,
        )
    }
}

/** Stateless dashboard, so it can be previewed and tested with sample data. */
@Composable
fun OverviewContent(
    state: OverviewUiState,
    contentPadding: PaddingValues,
    onPeriod: (Period) -> Unit,
    onBank: (Long) -> Unit,
    onAllBanks: () -> Unit,
    onReview: () -> Unit,
    onTransactions: (categoryId: Long?) -> Unit,
    onTransaction: (TransactionListRow) -> Unit,
    statusLine: @Composable () -> Unit = {},
    onSetGroup: (categoryId: Long, group: SpendGroup) -> Unit = { _, _ -> },
    onEditCategories: () -> Unit = {},
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = FabClearance),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(contentPadding),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                AppLogo(32.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                PeriodSelector(state.period, onPeriod)
            }
        }
        item { statusLine() }
        item {
            HeroCard(
                label = spentLabel(state.period),
                amountMinor = state.overall.expenseMinor,
                currency = state.currency,
                brush = Brand.heroGradient,
                stats = listOf(
                    stringResource(R.string.totals_income) to Money.formatCompact(state.overall.incomeMinor, state.currency),
                    stringResource(R.string.totals_net) to Money.formatCompact(state.overall.netMinor, state.currency),
                ),
            )
        }
        state.importProgress?.let { item { ImportBanner(it) } }
        if (state.reviewCount > 0) item { ReviewBanner(state.reviewCount, onReview) }

        item { CategoryCard(state) { onTransactions(it) } }
        if (state.categorisedMinor > 0) {
            item { GroupsCard(state, onCategory = { onTransactions(it) }, onSetGroup = onSetGroup, onEditCategories = onEditCategories) }
        }
        if (state.trend.any { it.expenseMinor > 0 }) {
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text(stringResource(R.string.dash_trend), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        TrendBars(state.trend, state.period::overlaps, state.currency, onSelect = { onPeriod(Period.Month(it)) })
                    }
                }
            }
        }

        item {
            SectionTitle(stringResource(R.string.nav_banks)) {
                TextButton(onClick = onAllBanks) { Text(stringResource(R.string.overview_see_banks)) }
            }
        }
        if (!state.loading && state.banks.isEmpty()) {
            item { Text(stringResource(R.string.overview_no_banks), style = MaterialTheme.typography.bodyMedium) }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.banks, key = { it.bank.id }) { bm -> BankChipCard(bm, state.currency) { onBank(bm.bank.id) } }
                }
            }
        }

        item {
            SectionTitle(stringResource(R.string.overview_recent)) {
                TextButton(onClick = { onTransactions(null) }) { Text(stringResource(R.string.dash_see_all)) }
            }
        }
        if (!state.loading && state.recent.isEmpty()) {
            item {
                Text(stringResource(R.string.overview_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            item { DayGroupedTransactions(state.recent, showBank = state.banks.size > 1, onClick = onTransaction) }
        }
    }
}

@Composable
private fun CategoryCard(state: OverviewUiState, onCategory: (Long?) -> Unit) {
    val total = state.categories.sumOf { it.totalMinor }
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.dash_where), style = MaterialTheme.typography.titleMedium)
            if (total == 0L) {
                Text(stringResource(R.string.dash_no_spend), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                DonutChart(
                    slices = state.categories.map { Slice(it.totalMinor, it.color()) },
                    size = 168.dp,
                    thickness = 22.dp,
                    description = stringResource(R.string.dash_chart_cd),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.dash_spent_total), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Money.formatCompact(total, state.currency), style = AmountStyle)
                    }
                }
            }
            state.categories.forEach { c -> CategoryRow(c, total, state.currency) { onCategory(c.categoryId ?: TxFilter.UNCATEGORISED) } }
        }
    }
}

@Composable
private fun CategorySpendRow.color(): Color = colorArgb?.let { Color(it) } ?: UncategorisedColor

@Composable
private fun CategoryRow(c: CategorySpendRow, total: Long, currency: String, onClick: () -> Unit) {
    val share = c.totalMinor.toFloat() / total
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ColorDot(c.color(), size = 10.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(c.name ?: stringResource(R.string.dash_uncategorised), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                Text(
                    pluralStringResource(R.plurals.dash_tx_count, c.count, c.count) + " · " + "%.0f%%".format(share * 100),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(Money.formatCompact(c.totalMinor, currency), style = AmountStyle)
        }
        ProportionBar(share, c.color())
    }
}

/**
 * Essentials, luxury and savings. Tap to expand into the categories behind each group;
 * tap a category for its transactions, or use its move button to put it in another group.
 */
@Composable
private fun GroupsCard(
    state: OverviewUiState,
    onCategory: (Long?) -> Unit,
    onSetGroup: (Long, SpendGroup) -> Unit,
    onEditCategories: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val toggleLabel = stringResource(if (expanded) R.string.dash_hide_breakdown else R.string.dash_show_breakdown)
    AppCard(Modifier.fillMaxWidth(), onClick = { expanded = !expanded }) {
        Column(
            Modifier
                .padding(20.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.dash_groups_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = toggleLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(rotation),
                )
            }
            SplitBar(SpendGroupOrder.map { Slice(state.groupMinor(it), groupColor(it)) } + Slice(state.uncategorisedMinor, UncategorisedColor))
            // Two columns so four labels fit on narrow phones.
            val legend = SpendGroupOrder.map { Triple(groupLabel(it), state.groupMinor(it), groupColor(it)) } +
                listOfNotNull(
                    if (state.uncategorisedMinor > 0) Triple(stringResource(R.string.dash_uncategorised), state.uncategorisedMinor, UncategorisedColor) else null,
                )
            legend.chunked(2).forEach { pair ->
                Row {
                    pair.forEach { (label, amount, color) ->
                        LegendStat(label, Money.formatCompact(amount, state.currency), color, Modifier.weight(1f))
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (expanded) {
                SpendGroupOrder.forEach { g ->
                    GroupBreakdown(
                        title = groupLabel(g),
                        group = g,
                        rows = state.categories.filter { it.categoryId != null && SpendGroup.of(it.isLuxury, it.isSavings) == g },
                        groupTotal = state.groupMinor(g),
                        currency = state.currency,
                        onCategory = onCategory,
                        onMove = onSetGroup,
                    )
                }
                if (state.uncategorisedMinor > 0) {
                    Text(
                        stringResource(R.string.dash_uncategorised_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onEditCategories, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.dash_edit_categories))
                }
            }
        }
    }
}

/** One group's categories with amount and share of that group. */
@Composable
private fun GroupBreakdown(
    title: String,
    group: SpendGroup,
    rows: List<CategorySpendRow>,
    groupTotal: Long,
    currency: String,
    onCategory: (Long?) -> Unit,
    onMove: (categoryId: Long, SpendGroup) -> Unit,
) {
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider()
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        rows.forEach { c ->
            val share = if (groupTotal > 0) c.totalMinor.toFloat() / groupTotal else 0f
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { onCategory(c.categoryId) },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorDot(c.color(), size = 8.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(c.name.orEmpty(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("%.0f%%".format(share * 100), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text(Money.formatCompact(c.totalMinor, currency), style = AmountStyle)
                    c.categoryId?.let { id -> GroupMoveButton(c.name.orEmpty(), group) { onMove(id, it) } }
                }
                ProportionBar(share, c.color())
            }
        }
    }
}

@Composable
private fun LegendStat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ColorDot(color, size = 10.dp)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Text(value, style = AmountStyle, maxLines = 1)
    }
}

@Composable
private fun BankChipCard(bm: BankMonth, currency: String, onClick: () -> Unit) {
    AppCard(onClick = onClick, modifier = Modifier.width(168.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorDot(bm.bank.colorArgb, size = 10.dp)
                Spacer(Modifier.width(8.dp))
                Text(bm.bank.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.bank_spent), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Money.formatCompact(bm.totals.expenseMinor, currency), style = AmountStyle)
            Spacer(Modifier.height(4.dp))
            Text("+" + Money.formatCompact(bm.totals.incomeMinor, currency), style = MaterialTheme.typography.labelMedium, color = incomeColor())
        }
    }
}

@Composable
private fun ImportBanner(p: ImportProgress) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                if (p.total > 0) stringResource(R.string.import_running, p.bankName, p.done, p.total) else stringResource(R.string.import_queued),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (p.total > 0) {
                LinearProgressIndicator(progress = { p.done.toFloat() / p.total }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ReviewBanner(count: Int, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.width(12.dp))
            Text(pluralStringResource(R.plurals.review_banner, count, count), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.Gray)
        }
    }
}
