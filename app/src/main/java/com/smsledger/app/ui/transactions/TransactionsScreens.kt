package com.smsledger.app.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smsledger.app.R
import com.smsledger.app.data.db.CategoryEntity
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.repo.CategoryError
import com.smsledger.app.data.repo.CategoryResult
import com.smsledger.app.data.repo.EditRepository
import com.smsledger.app.data.repo.PeriodRepository
import com.smsledger.app.data.repo.TransactionRepository
import com.smsledger.app.data.repo.TxFilter
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.SpendGroup
import com.smsledger.app.domain.TransactionSource
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.domain.TransferClass
import com.smsledger.app.ui.components.FabClearance
import com.smsledger.app.ui.components.CategoryEditDialog
import com.smsledger.app.ui.components.ColorDot
import com.smsledger.app.ui.components.DayGroupedTransactions
import com.smsledger.app.ui.components.PeriodSelector
import com.smsledger.app.ui.components.RefreshBox
import com.smsledger.app.ui.components.kindLabel
import com.smsledger.app.ui.components.rowTitle
import com.smsledger.app.ui.components.signedAmount
import com.smsledger.app.ui.theme.AmountStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class TransactionsUiState(
    val period: Period = Period.Month(YearMonth.now()),
    val query: String = "",
    val categoryId: Long? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val rows: List<TransactionListRow> = emptyList(),
    val loading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionsViewModel @Inject constructor(
    savedState: SavedStateHandle,
    transactions: TransactionRepository,
    edits: EditRepository,
    private val periods: PeriodRepository,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val categoryId = MutableStateFlow(savedState.get<Long>(ARG_CATEGORY)?.takeIf { it != NO_CATEGORY })

    val state: StateFlow<TransactionsUiState> = combine(periods.period, query, categoryId) { m, q, c -> Triple(m, q, c) }
        .flatMapLatest { (m, q, c) ->
            combine(transactions.observeList(m, TxFilter(categoryId = c, query = q)), edits.observeCategories()) { rows, cats ->
                TransactionsUiState(m, q, c, cats, rows, loading = false)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionsUiState())

    fun setPeriod(value: Period) = periods.set(value)
    fun setQuery(value: String) { query.value = value }
    fun setCategory(value: Long?) { categoryId.value = value }

    companion object {
        const val ARG_CATEGORY = "categoryId"
        /** Navigation can't pass null Longs; this stands for "no category filter". */
        const val NO_CATEGORY = -2L
    }
}

@Composable
fun TransactionsScreen(
    contentPadding: PaddingValues,
    onTransaction: (TransactionListRow) -> Unit,
    vm: TransactionsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    RefreshBox(Modifier.fillMaxSize().padding(contentPadding)) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = FabClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item { PeriodSelector(state.period, vm::setPeriod) }
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.tx_search)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected = state.categoryId == null, onClick = { vm.setCategory(null) }, label = { Text(stringResource(R.string.tx_all_categories)) })
                    }
                    item {
                        FilterChip(
                            selected = state.categoryId == TxFilter.UNCATEGORISED,
                            onClick = { vm.setCategory(TxFilter.UNCATEGORISED) },
                            label = { Text(stringResource(R.string.dash_uncategorised)) },
                        )
                    }
                    items(state.categories, key = { it.id }) { c ->
                        FilterChip(selected = state.categoryId == c.id, onClick = { vm.setCategory(c.id) }, label = { Text(c.name) })
                    }
                }
            }
            if (!state.loading && state.rows.isEmpty()) {
                item { Text(stringResource(R.string.tx_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                item { DayGroupedTransactions(state.rows, showBank = true, onClick = onTransaction) }
            }
        }
    }
}

// ---- Editor ----

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val edits: EditRepository,
    private val transactions: TransactionRepository,
) : ViewModel() {
    val categories: StateFlow<List<CategoryEntity>> =
        edits.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun row(id: Long) = edits.observeRow(id)

    fun setCategory(id: Long, categoryId: Long, applyToMerchant: Boolean) {
        viewModelScope.launch { edits.setCategory(id, categoryId, applyToMerchant) }
    }

    fun setSafe(id: Long, safe: Boolean) {
        viewModelScope.launch { transactions.setSafe(id, safe) }
    }

    fun classify(id: Long, c: TransferClass) {
        viewModelScope.launch { edits.classifyTransfer(id, c) }
    }

    private val _newCategoryError = MutableStateFlow<CategoryError?>(null)
    val newCategoryError: StateFlow<CategoryError?> = _newCategoryError

    /** Creates a category and assigns it to the transaction (and its merchant, if [applyToMerchant]). */
    fun createAndAssign(id: Long, name: String, color: Int, group: SpendGroup, applyToMerchant: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            when (val r = edits.createCategory(name, color, group)) {
                is CategoryResult.Ok -> {
                    edits.setCategory(id, r.id, applyToMerchant)
                    _newCategoryError.value = null
                    onDone()
                }
                is CategoryResult.Error -> _newCategoryError.value = r.error
            }
        }
    }

    fun clearNewCategoryError() { _newCategoryError.value = null }
}

private val detailFormat = DateTimeFormatter.ofPattern("EEE, d MMM yyyy · h:mm a")

/** Bottom sheet to recategorise a transaction or say what a transfer is. Changes save immediately. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(
    transactionId: Long,
    onDismiss: () -> Unit,
    onEditDetails: (Long) -> Unit = {},
    vm: EditorViewModel = hiltViewModel(),
) {
    val row by remember(transactionId) { vm.row(transactionId) }.collectAsStateWithLifecycle(null)
    val categories by vm.categories.collectAsStateWithLifecycle()
    var applyAll by remember { mutableStateOf(true) }
    var creating by remember { mutableStateOf(false) }
    val newCategoryError by vm.newCategoryError.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        val r = row ?: return@ModalBottomSheet
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(rowTitle(r), style = MaterialTheme.typography.titleLarge)
                    Text(
                        listOfNotNull(
                            kindLabel(r.kind),
                            r.bankName,
                            r.accountSuffix?.let { stringResource(R.string.edit_account, it) },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        Instant.ofEpochMilli(r.timestamp).atZone(ZoneId.systemDefault()).format(detailFormat),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val (text, color) = signedAmount(r.type, r.amountMinor, r.currency)
                Text(text, style = AmountStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize), color = color)
            }
            if (r.type == TransactionType.TRANSFER) {
                Text(stringResource(R.string.edit_counts_as_transfer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            if (r.source == TransactionSource.MANUAL) {
                OutlinedButton(onClick = { onEditDetails(r.id) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.manual_edit_details), modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (r.isDebit) SafeToggle(r.isSafe) { vm.setSafe(r.id, it) }
            HorizontalDivider()

            // Transfer question for account movements (money moving in or out of the account).
            if (r.needsReview || r.type == TransactionType.TRANSFER || r.kind?.name?.startsWith("ACCOUNT_") == true) {
                Text(stringResource(R.string.edit_what_is_this), style = MaterialTheme.typography.titleSmall)
                TransferChoices(current = r) { vm.classify(r.id, it) }
                HorizontalDivider()
            }

            Text(stringResource(R.string.edit_category), style = MaterialTheme.typography.titleSmall)
            if (r.merchantClean != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = applyAll, onCheckedChange = { applyAll = it })
                    Text(stringResource(R.string.edit_apply_all, rowTitle(r)), style = MaterialTheme.typography.bodyMedium)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                categories.forEach { c ->
                    FilterChip(
                        selected = r.categoryId == c.id,
                        onClick = { vm.setCategory(r.id, c.id, applyAll && r.merchantClean != null) },
                        label = { Text(c.name) },
                        leadingIcon = { ColorDot(Color(c.colorArgb), size = 10.dp) },
                    )
                }
                AssistChip(
                    onClick = { creating = true },
                    label = { Text(stringResource(R.string.category_new)) },
                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (creating) {
        val r = row
        CategoryEditDialog(
            initial = null,
            error = newCategoryError,
            onSave = { name, color, group ->
                if (r != null) vm.createAndAssign(r.id, name, color, group, applyAll && r.merchantClean != null) { creating = false }
            },
            onDismiss = { creating = false; vm.clearNewCategoryError() },
        )
    }
}

/** Lets the user mark a debit safe, or unsafe again, which returns it to the Recent tab. */
@Composable
fun SafeToggle(safe: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = safe, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = safe, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.safe_toggle), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(if (safe) R.string.safe_toggle_on else R.string.safe_toggle_off),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun TransferChoices(current: TransactionListRow?, onChoose: (TransferClass) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val own = current?.type == TransactionType.TRANSFER
        ChoiceButton(stringResource(R.string.edit_own), stringResource(R.string.edit_own_sub), selected = own) { onChoose(TransferClass.OWN_ACCOUNT) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onChoose(TransferClass.PERSON) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.edit_person), maxLines = 1)
            }
            OutlinedButton(onClick = { onChoose(TransferClass.OTHER) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.edit_other), maxLines = 1)
            }
        }
    }
}

@Composable
private fun ChoiceButton(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(title + if (selected) "  ✓" else "", style = MaterialTheme.typography.labelLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
