package com.smsledger.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.smsledger.app.R
import com.smsledger.app.data.db.CategoryEntity
import com.smsledger.app.data.repo.CategoryError
import com.smsledger.app.domain.SpendGroup

/** Colours offered for categories. */
val CategoryPalette: List<Int> = listOf(
    0xFFE57373, 0xFFF06292, 0xFFBA68C8, 0xFF9575CD, 0xFF7986CB, 0xFF64B5F6,
    0xFF4FC3F7, 0xFF4DB6AC, 0xFF81C784, 0xFFAED581, 0xFFFFD54F, 0xFFFFB74D,
    0xFFFF8A65, 0xFFA1887F, 0xFF90A4AE, 0xFFBDBDBD,
).map { it.toInt() }

/**
 * Create ([initial] = null) or edit a category: name, colour and group (Essentials, Luxury or Savings).
 * [onDelete] is shown only when editing; it asks for confirmation first.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryEditDialog(
    initial: CategoryEntity?,
    error: CategoryError?,
    onSave: (name: String, color: Int, group: SpendGroup) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    suggestedColor: Int = CategoryPalette.first(),
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var color by rememberSaveable { mutableIntStateOf(initial?.colorArgb ?: suggestedColor) }
    var group by rememberSaveable { mutableStateOf(initial?.let { SpendGroup.of(it.isLuxury, it.isSavings) } ?: SpendGroup.ESSENTIAL) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete && initial != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.category_delete_title, initial.name)) },
            text = { Text(stringResource(R.string.category_delete_body)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.category_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.category_new else R.string.category_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text(stringResource(R.string.category_name)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { e ->
                        {
                            Text(
                                stringResource(
                                    when (e) {
                                        CategoryError.BLANK -> R.string.category_error_blank
                                        CategoryError.TOO_LONG -> R.string.category_error_long
                                        CategoryError.DUPLICATE -> R.string.category_error_duplicate
                                    },
                                ),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CategoryPalette.forEachIndexed { i, argb ->
                        val isSel = argb == color
                        val cd = stringResource(R.string.picker_color_cd, i + 1)
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .then(if (isSel) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .clickable(role = Role.RadioButton) { color = argb }
                                .semantics {
                                    contentDescription = cd
                                    selected = isSel
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            ColorDot(Color(argb), size = 28.dp)
                            if (isSel) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Column {
                    Text(stringResource(R.string.category_group), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.categories_luxury_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SpendGroupSelector(group, { group = it })
                if (initial != null && onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.category_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, color, group) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
