package com.smsledger.app.ui.onboarding

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smsledger.app.R
import com.smsledger.app.domain.BackfillRange
import com.smsledger.app.ui.components.ColorDot
import com.smsledger.app.ui.theme.BankPalette

interface PickerActions {
    fun toggle(senderId: String)
    fun rename(senderId: String, name: String)
    fun setColor(senderId: String, argb: Int)
    fun setShowPhoneNumbers(show: Boolean)
    fun setBackfill(range: BackfillRange)
    fun addManual(name: String)
}

fun SenderPickerViewModel.asActions() = object : PickerActions {
    override fun toggle(senderId: String) = this@asActions.toggle(senderId)
    override fun rename(senderId: String, name: String) = this@asActions.rename(senderId, name)
    override fun setColor(senderId: String, argb: Int) = this@asActions.setColor(senderId, argb)
    override fun setShowPhoneNumbers(show: Boolean) = this@asActions.setShowPhoneNumbers(show)
    override fun setBackfill(range: BackfillRange) = this@asActions.setBackfill(range)
    override fun addManual(name: String) = this@asActions.addManual(name)
}

@Composable
fun SenderPickerContent(
    state: PickerUiState,
    actions: PickerActions,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
) {
    if (state.loading) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text(stringResource(R.string.picker_scanning))
            }
        }
        return
    }
    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.picker_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Text(
                    stringResource(if (state.hasSmsPermission) R.string.picker_subtitle else R.string.picker_no_permission),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item { BackfillSelector(state.backfill, actions::setBackfill) }
        item { ManualBankField(actions::addManual) }
        if (state.hasSmsPermission) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(pluralStringResource(R.plurals.picker_selected, state.selectedCount, state.selectedCount), style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.picker_show_numbers), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.showPhoneNumbers, onCheckedChange = actions::setShowPhoneNumbers)
                    }
                }
            }
            if (state.rows.isEmpty()) {
                item { Text(stringResource(R.string.picker_empty), style = MaterialTheme.typography.bodyMedium) }
            }
        }
        items(state.visibleRows, key = { it.senderId }) { row -> SenderRowItem(row, actions) }
    }
}

@Composable
private fun BackfillSelector(selected: BackfillRange, onSelect: (BackfillRange) -> Unit) {
    val labels = mapOf(
        BackfillRange.MONTHS_3 to R.string.backfill_3,
        BackfillRange.MONTHS_6 to R.string.backfill_6,
        BackfillRange.MONTHS_12 to R.string.backfill_12,
        BackfillRange.ALL to R.string.backfill_all,
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.picker_backfill_title), style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            BackfillRange.entries.forEachIndexed { i, range ->
                SegmentedButton(
                    selected = range == selected,
                    onClick = { onSelect(range) },
                    shape = SegmentedButtonDefaults.itemShape(i, BackfillRange.entries.size),
                ) { Text(stringResource(labels.getValue(range)), maxLines = 1) }
            }
        }
    }
}

@Composable
private fun ManualBankField(onAdd: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val submit = { onAdd(name); name = "" }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.picker_manual_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = submit, enabled = name.isNotBlank()) { Text(stringResource(R.string.picker_add_manual)) }
    }
}

@Composable
private fun SenderRowItem(row: SenderRow, actions: PickerActions) {
    val colors = if (row.checked) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else CardDefaults.cardColors()
    Card(Modifier.fillMaxWidth(), colors = colors) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Checkbox) { actions.toggle(row.senderId) }
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = row.checked, onCheckedChange = null)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(
                    if (row.isManual) row.displayName else row.senderId,
                    style = MaterialTheme.typography.titleMedium,
                )
                val meta = when {
                    row.isManual -> stringResource(R.string.picker_manual_entry)
                    row.messageCount == null -> stringResource(R.string.picker_not_in_inbox)
                    else -> pluralStringResource(R.plurals.picker_message_count, row.messageCount, row.messageCount)
                }
                Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                row.sampleLine?.takeIf { it.isNotEmpty() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            ColorDot(row.colorArgb, size = 20.dp)
        }
        if (row.checked) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = row.displayName,
                    onValueChange = { actions.rename(row.senderId, it) },
                    label = { Text(stringResource(R.string.picker_display_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ColorChooser(row.colorArgb) { actions.setColor(row.senderId, it) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorChooser(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BankPalette.forEachIndexed { i, argb ->
            val isSelected = argb == selected
            val label = stringResource(R.string.picker_color_cd, i + 1)
            Box(
                Modifier
                    .size(36.dp)
                    .then(if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                    .clickable(role = Role.RadioButton) { onSelect(argb) }
                    .semantics {
                        contentDescription = label
                        this.selected = isSelected
                    },
                contentAlignment = Alignment.Center,
            ) { ColorDot(argb, size = 28.dp) }
        }
    }
}

@Composable
fun UntrackDialog(rows: List<SenderRow>, onKeep: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val names = rows.joinToString(", ") { it.displayName }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.untrack_title)) },
        text = { Text(stringResource(R.string.untrack_body, names)) },
        confirmButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.untrack_keep)) } },
        dismissButton = {
            TextButton(onClick = onDelete) { Text(stringResource(R.string.untrack_delete), color = MaterialTheme.colorScheme.error) }
        },
    )
}
