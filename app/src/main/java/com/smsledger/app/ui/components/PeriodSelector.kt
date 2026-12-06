package com.smsledger.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smsledger.app.R
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.PeriodPreset
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy")
private val dayMonth = DateTimeFormatter.ofPattern("d MMM")
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy")

/** Short human label for a period: "November 2026", "Last 3 months", "1 Sep – 19 Nov 2026", "All time". */
@Composable
fun periodLabel(period: Period): String = when (period) {
    is Period.Month -> period.month.format(monthYear)
    is Period.AllTime -> stringResource(R.string.period_all_time)
    is Period.Range -> when (period.preset) {
        PeriodPreset.LAST_3_MONTHS -> stringResource(R.string.period_last_3)
        PeriodPreset.LAST_6_MONTHS -> stringResource(R.string.period_last_6)
        PeriodPreset.THIS_YEAR -> stringResource(R.string.period_this_year)
        else -> rangeText(period.start, period.endInclusive)
    }
}

private fun rangeText(start: LocalDate, end: LocalDate): String = when {
    start == end -> start.format(dayMonthYear)
    start.year == end.year -> "${start.format(dayMonth)} – ${end.format(dayMonthYear)}"
    else -> "${start.format(dayMonthYear)} – ${end.format(dayMonthYear)}"
}

/** Hero label: "Spent in November", "Spent · Last 3 months", "Spent in total". */
@Composable
fun spentLabel(period: Period): String = when (period) {
    is Period.Month -> stringResource(R.string.overview_spent_in, period.month.format(DateTimeFormatter.ofPattern("MMMM")))
    is Period.AllTime -> stringResource(R.string.period_spent_total)
    is Period.Range -> stringResource(R.string.period_spent_range, periodLabel(period))
}

/**
 * Period pill. For a month it shows previous/next arrows; tapping the label opens presets and a custom range.
 */
@Composable
fun PeriodSelector(period: Period, onChange: (Period) -> Unit, modifier: Modifier = Modifier) {
    var sheetOpen by remember { mutableStateOf(false) }
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val month = (period as? Period.Month)?.month
            if (month != null) {
                IconButton(onClick = { onChange(Period.Month(month.minusMonths(1))) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.month_prev))
                }
            }
            Row(
                Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.period_change)) { sheetOpen = true }
                    .padding(start = if (month == null) 14.dp else 4.dp, end = if (month == null) 8.dp else 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(periodLabel(period), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (month == null) Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            if (month != null) {
                IconButton(onClick = { onChange(Period.Month(month.plusMonths(1))) }, enabled = month < YearMonth.now(), modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.month_next))
                }
            }
        }
    }
    if (sheetOpen) {
        PeriodSheet(current = period, onPick = { onChange(it); sheetOpen = false }, onDismiss = { sheetOpen = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodSheet(current: Period, onPick: (Period) -> Unit, onDismiss: () -> Unit) {
    var customOpen by remember { mutableStateOf(false) }
    val presets = listOf(
        PeriodPreset.THIS_MONTH to R.string.period_this_month,
        PeriodPreset.LAST_MONTH to R.string.period_last_month,
        PeriodPreset.LAST_3_MONTHS to R.string.period_last_3,
        PeriodPreset.LAST_6_MONTHS to R.string.period_last_6,
        PeriodPreset.THIS_YEAR to R.string.period_this_year,
        PeriodPreset.ALL_TIME to R.string.period_all_time,
    )
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                stringResource(R.string.period_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            presets.forEach { (preset, label) ->
                val p = Period.of(preset)
                val selected = p == current
                ListItem(
                    headlineContent = { Text(stringResource(label)) },
                    trailingContent = { if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clickable { onPick(p) },
                )
            }
            val isCustom = current is Period.Range && current.preset == null
            ListItem(
                headlineContent = { Text(stringResource(R.string.period_custom)) },
                supportingContent = if (isCustom) ({ Text(periodLabel(current)) }) else null,
                leadingContent = { Icon(Icons.Outlined.DateRange, contentDescription = null) },
                trailingContent = { if (isCustom) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                modifier = Modifier.clickable { customOpen = true },
            )
        }
    }
    if (customOpen) {
        CustomRangeDialog(
            initial = current as? Period.Range,
            onConfirm = { start, end -> customOpen = false; onPick(Period.Range(start, end)) },
            onDismiss = { customOpen = false },
        )
    }
}

/** Material date range picker. Dates are handled in UTC as the picker requires, then turned into local dates. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomRangeDialog(initial: Period.Range?, onConfirm: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    fun LocalDate.utcMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    fun Long.utcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
    val todayMillis = LocalDate.now().utcMillis()
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial?.start?.utcMillis(),
        initialSelectedEndDateMillis = initial?.endInclusive?.utcMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            val start = state.selectedStartDateMillis
            TextButton(
                enabled = start != null,
                onClick = {
                    val s = start!!.utcDate()
                    // A single tapped day is a one-day range.
                    val e = state.selectedEndDateMillis?.utcDate() ?: s
                    onConfirm(s, e)
                },
            ) { Text(stringResource(R.string.action_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) {
        DateRangePicker(state = state, modifier = Modifier.weight(1f), title = {
            Text(stringResource(R.string.period_custom), modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        })
    }
}
