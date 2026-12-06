package com.smsledger.app.ui.review

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smsledger.app.R
import com.smsledger.app.data.db.CategoryEntity
import com.smsledger.app.data.db.MerchantSpendRow
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.db.UnparsedRow
import com.smsledger.app.data.repo.CategoryError
import com.smsledger.app.data.repo.CategoryResult
import com.smsledger.app.data.repo.EditRepository
import com.smsledger.app.data.repo.TransactionRepository
import com.smsledger.app.domain.Money
import com.smsledger.app.domain.SpendGroup
import com.smsledger.app.domain.TransferClass
import com.smsledger.app.ui.components.AppCard
import com.smsledger.app.ui.components.CategoryEditDialog
import com.smsledger.app.ui.components.ColorDot
import com.smsledger.app.ui.components.SectionTitle
import com.smsledger.app.ui.components.TransactionRowItem
import com.smsledger.app.ui.components.displayMerchant
import com.smsledger.app.ui.theme.AmountStyle
import com.smsledger.app.ui.transactions.TransferChoices
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class ReviewUiState(
    val transfers: List<TransactionListRow> = emptyList(),
    val merchants: List<MerchantSpendRow> = emptyList(),
    val unread: List<UnparsedRow> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val loading: Boolean = true,
) {
    val isEmpty: Boolean get() = transfers.isEmpty() && merchants.isEmpty() && unread.isEmpty()
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val transactions: TransactionRepository,
    private val edits: EditRepository,
) : ViewModel() {
    val state: StateFlow<ReviewUiState> = combine(
        transactions.observeNeedsReview(),
        transactions.observeUncategorisedMerchants(),
        transactions.observePendingUnparsed(),
        edits.observeCategories(),
    ) { t, m, u, c -> ReviewUiState(t, m, u, c, loading = false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewUiState())

    fun classify(id: Long, c: TransferClass) = viewModelScope.launch { edits.classifyTransfer(id, c) }

    fun assign(merchant: String, categoryId: Long) = viewModelScope.launch { edits.setMerchantCategory(merchant, categoryId) }

    fun dismiss(id: Long) = viewModelScope.launch { transactions.dismissUnparsed(id) }

    private val _newCategoryError = MutableStateFlow<CategoryError?>(null)
    val newCategoryError: StateFlow<CategoryError?> = _newCategoryError

    /** Creates a category and assigns every transaction from [merchant] to it. */
    fun createAndAssign(merchant: String, name: String, color: Int, group: SpendGroup, onDone: () -> Unit) = viewModelScope.launch {
        when (val r = edits.createCategory(name, color, group)) {
            is CategoryResult.Ok -> {
                edits.setMerchantCategory(merchant, r.id)
                _newCategoryError.value = null
                onDone()
            }
            is CategoryResult.Error -> _newCategoryError.value = r.error
        }
    }

    fun clearNewCategoryError() { _newCategoryError.value = null }
}

private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a")

/** Everything that needs a decision from the user: transfers, unknown merchants, unreadable messages. */
@Composable
fun ReviewScreen(contentPadding: PaddingValues, onTransaction: (TransactionListRow) -> Unit, vm: ReviewViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var assigning by remember { mutableStateOf<MerchantSpendRow?>(null) }
    var creatingFor by remember { mutableStateOf<MerchantSpendRow?>(null) }
    val newCategoryError by vm.newCategoryError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val copied = stringResource(R.string.review_copied)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(contentPadding),
    ) {
        if (!state.loading && state.isEmpty) item { Text(stringResource(R.string.review_empty), style = MaterialTheme.typography.bodyLarge) }

        if (state.transfers.isNotEmpty()) {
            item { SectionHeader(R.string.review_transfers, R.string.review_transfers_sub) }
            items(state.transfers, key = { "t${it.id}" }) { row ->
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(bottom = 12.dp)) {
                        TransactionRowItem(row, showBank = true, onClick = { onTransaction(row) })
                        Column(Modifier.padding(horizontal = 16.dp)) { TransferChoices(row) { vm.classify(row.id, it) } }
                    }
                }
            }
        }

        if (state.merchants.isNotEmpty()) {
            item { SectionHeader(R.string.review_uncategorised, R.string.review_uncategorised_sub) }
            items(state.merchants, key = { "m${it.merchantClean}" }) { m ->
                AppCard(Modifier.fillMaxWidth(), onClick = { assigning = m }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(displayMerchant(m.merchantClean).orEmpty(), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                pluralStringResource(R.plurals.dash_tx_count, m.count, m.count),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(Money.formatCompact(m.totalMinor), style = AmountStyle)
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { assigning = m }) { Text(stringResource(R.string.review_assign)) }
                    }
                }
            }
        }

        if (state.unread.isNotEmpty()) {
            item { SectionHeader(R.string.review_unread, R.string.review_intro) }
            items(state.unread, key = { "u${it.id}" }) { row ->
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ColorDot(row.bankColor, size = 10.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(row.bankName, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            Text(
                                Instant.ofEpochMilli(row.timestamp).atZone(ZoneId.systemDefault()).format(dateFormat),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(row.body, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("sms", row.body))
                                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                            }) { Text(stringResource(R.string.review_copy)) }
                            TextButton(onClick = { vm.dismiss(row.id) }) { Text(stringResource(R.string.review_dismiss)) }
                        }
                    }
                }
            }
        }
    }

    assigning?.let { m ->
        CategoryPickerDialog(
            title = displayMerchant(m.merchantClean).orEmpty(),
            categories = state.categories,
            onPick = { vm.assign(m.merchantClean, it); assigning = null },
            onNew = { creatingFor = m; assigning = null },
            onDismiss = { assigning = null },
        )
    }
    creatingFor?.let { m ->
        CategoryEditDialog(
            initial = null,
            error = newCategoryError,
            onSave = { name, color, group -> vm.createAndAssign(m.merchantClean, name, color, group) { creatingFor = null } },
            onDismiss = { creatingFor = null; vm.clearNewCategoryError() },
        )
    }
}

@Composable
private fun SectionHeader(title: Int, subtitle: Int) {
    Column(Modifier.padding(top = 8.dp)) {
        SectionTitle(stringResource(title))
        Text(stringResource(subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryPickerDialog(
    title: String,
    categories: List<CategoryEntity>,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
    onNew: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            FlowRow(
                Modifier.verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                categories.forEach { c ->
                    FilterChip(
                        selected = false,
                        onClick = { onPick(c.id) },
                        label = { Text(c.name) },
                        leadingIcon = { ColorDot(Color(c.colorArgb), size = 10.dp) },
                    )
                }
                if (onNew != null) {
                    AssistChip(
                        onClick = onNew,
                        label = { Text(stringResource(R.string.category_new)) },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_back)) } },
    )
}
