package com.smsledger.app.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smsledger.app.R
import com.smsledger.app.data.db.CategoryEntity
import com.smsledger.app.data.repo.BankRepository
import com.smsledger.app.data.repo.EditRepository
import com.smsledger.app.data.repo.ManualEntry
import com.smsledger.app.data.repo.ManualEntryRepository
import com.smsledger.app.domain.Bank
import com.smsledger.app.domain.Money
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.ui.components.ColorDot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject

enum class ManualFormError { NO_BANK, BAD_AMOUNT }

data class ManualForm(
    val editingId: Long = 0,
    val loaded: Boolean = false,
    val type: TransactionType = TransactionType.EXPENSE,
    val amountText: String = "",
    val description: String = "",
    val bankId: Long? = null,
    val date: LocalDate = LocalDate.now(),
    /** Time of day is kept from the original entry, or "now" for new ones; only the date is picked. */
    val time: LocalTime = LocalTime.now().withSecond(0).withNano(0),
    val categoryId: Long? = null,
    val notes: String = "",
    val error: ManualFormError? = null,
)

@HiltViewModel
class ManualEntryViewModel @Inject constructor(
    private val manual: ManualEntryRepository,
    banks: BankRepository,
    edits: EditRepository,
) : ViewModel() {
    val banks: StateFlow<List<Bank>> = banks.observeTracked().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val categories: StateFlow<List<CategoryEntity>> =
        edits.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _form = MutableStateFlow(ManualForm())
    val form: StateFlow<ManualForm> = _form.asStateFlow()

    /** Resets the form for a new entry (optionally for [bankId]) or loads [editId] for editing. */
    fun start(editId: Long?, bankId: Long?) {
        if (editId == null) {
            _form.value = ManualForm(bankId = bankId, loaded = true)
            return
        }
        _form.value = ManualForm(editingId = editId)
        viewModelScope.launch {
            val e = manual.get(editId) ?: return@launch
            val at = Instant.ofEpochMilli(e.timestamp).atZone(ZoneId.systemDefault())
            _form.value = ManualForm(
                editingId = e.id, loaded = true, type = e.type,
                amountText = (e.amountMinor / 100).toString() + if (e.amountMinor % 100 != 0L) ".%02d".format(e.amountMinor % 100) else "",
                description = e.description, bankId = e.bankId, date = at.toLocalDate(), time = at.toLocalTime(),
                categoryId = e.categoryId, notes = e.notes.orEmpty(),
            )
        }
    }

    fun edit(change: (ManualForm) -> ManualForm) = _form.update { change(it).copy(error = null) }

    fun save(onDone: () -> Unit) {
        val f = _form.value
        val amount = Money.parse(f.amountText)?.takeIf { it > 0 }
        val bank = f.bankId?.takeIf { id -> banks.value.any { it.id == id } }
        val error = when {
            bank == null -> ManualFormError.NO_BANK
            amount == null -> ManualFormError.BAD_AMOUNT
            else -> null
        }
        if (error != null) {
            _form.update { it.copy(error = error) }
            return
        }
        viewModelScope.launch {
            manual.save(
                ManualEntry(
                    id = f.editingId, bankId = bank!!, type = f.type, amountMinor = amount!!,
                    timestamp = f.date.atTime(f.time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                    description = f.description, categoryId = f.categoryId, notes = f.notes,
                ),
            )
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = _form.value.editingId.takeIf { it != 0L } ?: return
        viewModelScope.launch {
            manual.delete(id)
            onDone()
        }
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
private val typeOrder = listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)

/** Add a transaction by hand ([editId] = null), or edit/delete one added earlier. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManualEntrySheet(editId: Long?, presetBankId: Long?, onDismiss: () -> Unit, vm: ManualEntryViewModel = hiltViewModel()) {
    LaunchedEffect(editId, presetBankId) { vm.start(editId, presetBankId) }
    val form by vm.form.collectAsStateWithLifecycle()
    val banks by vm.banks.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    var pickingDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // With a single bank there is nothing to choose.
    LaunchedEffect(banks, form.loaded) {
        if (form.loaded && form.bankId == null && banks.size == 1) vm.edit { it.copy(bankId = banks.first().id) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        if (!form.loaded) return@ModalBottomSheet
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(if (form.editingId == 0L) R.string.manual_add else R.string.manual_edit), style = MaterialTheme.typography.titleLarge)

            if (banks.isEmpty()) {
                Text(stringResource(R.string.manual_no_banks), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                typeOrder.forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = form.type == t,
                        onClick = { vm.edit { it.copy(type = t) } },
                        shape = SegmentedButtonDefaults.itemShape(i, typeOrder.size),
                        icon = {},
                    ) {
                        Text(
                            stringResource(
                                when (t) {
                                    TransactionType.EXPENSE -> R.string.kind_debit
                                    TransactionType.INCOME -> R.string.kind_credit
                                    TransactionType.TRANSFER -> R.string.manual_type_transfer
                                },
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (form.type == TransactionType.TRANSFER) {
                Text(stringResource(R.string.edit_own_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            OutlinedTextField(
                value = form.amountText,
                onValueChange = { v -> vm.edit { it.copy(amountText = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(16)) } },
                label = { Text(stringResource(R.string.manual_amount)) },
                prefix = { Text("৳ ") },
                singleLine = true,
                isError = form.error == ManualFormError.BAD_AMOUNT,
                supportingText = if (form.error == ManualFormError.BAD_AMOUNT) ({ Text(stringResource(R.string.manual_error_amount)) }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.description,
                onValueChange = { v -> vm.edit { it.copy(description = v.take(60)) } },
                label = { Text(stringResource(R.string.manual_description)) },
                placeholder = { Text(stringResource(R.string.manual_description_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )

            Text(stringResource(R.string.manual_bank), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                banks.forEach { b ->
                    FilterChip(
                        selected = form.bankId == b.id,
                        onClick = { vm.edit { it.copy(bankId = b.id) } },
                        label = { Text(b.displayName) },
                        leadingIcon = { ColorDot(Color(b.colorArgb), size = 10.dp) },
                    )
                }
            }
            if (form.error == ManualFormError.NO_BANK) {
                Text(stringResource(R.string.manual_error_bank), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Text(stringResource(R.string.manual_date), style = MaterialTheme.typography.titleSmall)
            AssistChip(
                onClick = { pickingDate = true },
                label = { Text(if (form.date == LocalDate.now()) stringResource(R.string.day_today) else form.date.format(dateFormat)) },
                leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )

            Text(stringResource(R.string.edit_category), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = form.categoryId == null,
                    onClick = { vm.edit { it.copy(categoryId = null) } },
                    label = { Text(stringResource(R.string.manual_category_auto)) },
                )
                categories.forEach { c ->
                    FilterChip(
                        selected = form.categoryId == c.id,
                        onClick = { vm.edit { it.copy(categoryId = c.id) } },
                        label = { Text(c.name) },
                        leadingIcon = { ColorDot(Color(c.colorArgb), size = 10.dp) },
                    )
                }
            }

            OutlinedTextField(
                value = form.notes,
                onValueChange = { v -> vm.edit { it.copy(notes = v.take(200)) } },
                label = { Text(stringResource(R.string.manual_notes)) },
                modifier = Modifier.fillMaxWidth(),
            )

            Button(onClick = { vm.save(onDismiss) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_save)) }
            if (form.editingId != 0L) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.manual_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (pickingDate) {
        val today = LocalDate.now()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = form.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(today)
                override fun isSelectableYear(year: Int) = year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        vm.edit { it.copy(date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()) }
                    }
                    pickingDate = false
                }) { Text(stringResource(R.string.action_apply)) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.manual_delete_title)) },
            text = { Text(stringResource(R.string.manual_delete_body)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(onDismiss) }) {
                    Text(stringResource(R.string.manual_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
