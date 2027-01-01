package com.smsledger.app.ui.recent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smsledger.app.R
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.repo.TransactionRepository
import com.smsledger.app.ui.components.AppCard
import com.smsledger.app.ui.components.RefreshBox
import com.smsledger.app.ui.components.ScreenHeader
import com.smsledger.app.ui.components.TransactionRowItem
import com.smsledger.app.ui.components.dayLabel
import com.smsledger.app.ui.components.rowTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class RecentViewModel @Inject constructor(private val transactions: TransactionRepository) : ViewModel() {
    /** Null until the first load, so the "all checked" message doesn't flash. */
    val rows: StateFlow<List<TransactionListRow>?> =
        transactions.observeUncheckedDebits().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun markSafe(row: TransactionListRow) {
        viewModelScope.launch { transactions.setSafe(row.id, true) }
    }

    fun markAllSafe(shown: List<TransactionListRow>) {
        viewModelScope.launch { transactions.markAllSafe(shown) }
    }
}

/** Debits the user has not confirmed yet, so money taken without their knowledge stands out. */
@Composable
fun RecentScreen(contentPadding: PaddingValues, onTransaction: (TransactionListRow) -> Unit, vm: RecentViewModel = hiltViewModel()) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    RefreshBox(Modifier.fillMaxSize().padding(contentPadding)) {
        RecentContent(rows, vm::markSafe, vm::markAllSafe, onTransaction)
    }
}

@Composable
fun RecentContent(
    rows: List<TransactionListRow>?,
    onSafe: (TransactionListRow) -> Unit,
    onAllSafe: (List<TransactionListRow>) -> Unit,
    onTransaction: (TransactionListRow) -> Unit,
) {
    // The list as it was when the dialog opened, so debits that arrive meanwhile are not marked.
    var confirming by remember { mutableStateOf<List<TransactionListRow>?>(null) }
    val todayLabel = stringResource(R.string.day_today)
    val yesterdayLabel = stringResource(R.string.day_yesterday)
    val days = remember(rows) {
        rows.orEmpty().groupBy { Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).toLocalDate() }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            ScreenHeader(stringResource(R.string.nav_recent)) {
                if (!rows.isNullOrEmpty()) {
                    TextButton(onClick = { confirming = rows }) { Text(stringResource(R.string.recent_mark_all)) }
                }
            }
        }
        if (rows != null) {
            item {
                Text(
                    stringResource(if (rows.isEmpty()) R.string.recent_empty else R.string.recent_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        days.forEach { (day, dayRows) ->
            item(key = "day-$day") {
                Text(
                    dayLabel(dayRows.first().timestamp, todayLabel = todayLabel, yesterdayLabel = yesterdayLabel),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
            items(dayRows, key = { it.id }) { row ->
                AppCard(Modifier.fillMaxWidth().animateItem()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TransactionRowItem(row, showBank = true, modifier = Modifier.weight(1f), onClick = { onTransaction(row) })
                        val label = stringResource(R.string.recent_mark_one, rowTitle(row))
                        Checkbox(
                            checked = false,
                            onCheckedChange = { onSafe(row) },
                            modifier = Modifier.padding(end = 4.dp).semantics { contentDescription = label },
                        )
                    }
                }
            }
        }
    }

    confirming?.let { shown ->
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(stringResource(R.string.recent_mark_all_title)) },
            text = { Text(pluralStringResource(R.plurals.recent_mark_all_body, shown.size, shown.size)) },
            confirmButton = {
                TextButton(onClick = { onAllSafe(shown); confirming = null }) { Text(stringResource(R.string.recent_mark_all)) }
            },
            dismissButton = { TextButton(onClick = { confirming = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
