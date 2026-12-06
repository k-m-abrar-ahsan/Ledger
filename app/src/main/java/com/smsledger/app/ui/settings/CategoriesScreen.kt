package com.smsledger.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smsledger.app.R
import com.smsledger.app.data.db.CategoryEntity
import com.smsledger.app.data.repo.CategoryError
import com.smsledger.app.data.repo.CategoryResult
import com.smsledger.app.data.repo.EditRepository
import com.smsledger.app.ui.components.AppCard
import com.smsledger.app.ui.components.CategoryEditDialog
import com.smsledger.app.ui.components.CategoryPalette
import com.smsledger.app.ui.components.ColorDot
import com.smsledger.app.ui.components.GroupMenuChip
import com.smsledger.app.domain.SpendGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Which dialog is open: creating a new category, or editing an existing one. */
data class CategoryDialogState(val editing: CategoryEntity?, val error: CategoryError? = null)

@HiltViewModel
class CategoriesViewModel @Inject constructor(private val edits: EditRepository) : ViewModel() {
    val categories: StateFlow<List<CategoryEntity>> =
        edits.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _dialog = MutableStateFlow<CategoryDialogState?>(null)
    val dialog: StateFlow<CategoryDialogState?> = _dialog.asStateFlow()

    fun setGroup(id: Long, group: SpendGroup) = viewModelScope.launch { edits.setGroup(id, group) }

    fun openNew() { _dialog.value = CategoryDialogState(editing = null) }
    fun openEdit(c: CategoryEntity) { _dialog.value = CategoryDialogState(editing = c) }
    fun closeDialog() { _dialog.value = null }

    fun save(name: String, color: Int, group: SpendGroup) = viewModelScope.launch {
        val editing = _dialog.value?.editing
        val result = if (editing == null) edits.createCategory(name, color, group) else edits.updateCategory(editing.id, name, color, group)
        when (result) {
            is CategoryResult.Ok -> _dialog.value = null
            is CategoryResult.Error -> _dialog.update { it?.copy(error = result.error) }
        }
    }

    fun delete() = viewModelScope.launch {
        _dialog.value?.editing?.let { edits.deleteCategory(it.id) }
        _dialog.value = null
    }
}

/** Settings > Categories: add your own, rename or recolour any, delete, and choose each one's group. */
@Composable
fun CategoriesScreen(contentPadding: PaddingValues, vm: CategoriesViewModel = hiltViewModel()) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val dialog by vm.dialog.collectAsStateWithLifecycle()
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(contentPadding),
    ) {
        item {
            FilledTonalButton(onClick = vm::openNew, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(stringResource(R.string.category_new), modifier = Modifier.padding(start = 8.dp))
            }
        }
        item { Text(stringResource(R.string.categories_edit_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Column {
                    categories.forEach { c ->
                        ListItem(
                            headlineContent = { Text(c.name) },
                            leadingContent = { ColorDot(c.colorArgb, size = 14.dp) },
                            trailingContent = { GroupMenuChip(SpendGroup.of(c.isLuxury, c.isSavings)) { vm.setGroup(c.id, it) } },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            modifier = Modifier.clickable(onClickLabel = stringResource(R.string.category_edit)) { vm.openEdit(c) },
                        )
                    }
                }
            }
        }
    }

    dialog?.let { d ->
        CategoryEditDialog(
            initial = d.editing,
            error = d.error,
            onSave = vm::save,
            onDismiss = vm::closeDialog,
            onDelete = if (d.editing != null) ({ vm.delete() }) else null,
            suggestedColor = CategoryPalette[categories.size % CategoryPalette.size],
        )
    }
}
