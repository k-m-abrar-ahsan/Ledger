package com.smsledger.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smsledger.app.R
import com.smsledger.app.domain.SpendGroup

/** Display order everywhere: Essentials, Luxury, Savings. */
val SpendGroupOrder = listOf(SpendGroup.ESSENTIAL, SpendGroup.LUXURY, SpendGroup.SAVINGS)

@Composable
fun groupLabel(group: SpendGroup): String = stringResource(
    when (group) {
        SpendGroup.ESSENTIAL -> R.string.dash_essentials
        SpendGroup.LUXURY -> R.string.dash_luxury
        SpendGroup.SAVINGS -> R.string.dash_savings
    },
)

/** Short label for tight spaces such as segmented buttons. */
@Composable
fun groupShortLabel(group: SpendGroup): String = stringResource(
    when (group) {
        SpendGroup.ESSENTIAL -> R.string.dash_essentials
        SpendGroup.LUXURY -> R.string.dash_luxury
        SpendGroup.SAVINGS -> R.string.dash_savings_short
    },
)

@Composable
fun groupColor(group: SpendGroup): Color = when (group) {
    SpendGroup.ESSENTIAL -> MaterialTheme.colorScheme.primary
    SpendGroup.LUXURY -> MaterialTheme.colorScheme.tertiary
    SpendGroup.SAVINGS -> Color(0xFF60A5FA)
}

/** Three-way picker: Essentials / Luxury / Savings. */
@Composable
fun SpendGroupSelector(selected: SpendGroup, onSelect: (SpendGroup) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        SpendGroupOrder.forEachIndexed { i, g ->
            SegmentedButton(
                selected = g == selected,
                onClick = { onSelect(g) },
                shape = SegmentedButtonDefaults.itemShape(i, SpendGroupOrder.size),
                icon = {},
            ) { Text(groupShortLabel(g), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** Chip showing a category's group; tap to choose another. */
@Composable
fun GroupMenuChip(current: SpendGroup, onSelect: (SpendGroup) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text(groupShortLabel(current), maxLines = 1) },
            leadingIcon = { ColorDot(groupColor(current), size = 8.dp) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SpendGroupOrder.forEach { g ->
                DropdownMenuItem(
                    text = { Text(groupLabel(g)) },
                    leadingIcon = { ColorDot(groupColor(g), size = 10.dp) },
                    trailingIcon = { if (g == current) Icon(Icons.Filled.Check, contentDescription = null) },
                    onClick = { open = false; if (g != current) onSelect(g) },
                )
            }
        }
    }
}

/** Small button that offers to move a category to one of the other two groups. */
@Composable
fun GroupMoveButton(categoryName: String, current: SpendGroup, onMove: (SpendGroup) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Filled.SwapVert,
                contentDescription = stringResource(R.string.dash_move_category, categoryName),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SpendGroupOrder.filter { it != current }.forEach { g ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.dash_move_to_group, groupLabel(g))) },
                    leadingIcon = { ColorDot(groupColor(g), size = 10.dp) },
                    onClick = { open = false; onMove(g) },
                )
            }
        }
    }
}
