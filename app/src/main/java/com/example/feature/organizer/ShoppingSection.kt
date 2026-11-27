package com.example.feature.organizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.local.ShoppingItemEntity
import com.example.core.data.local.ShoppingListEntity
import com.example.ui.theme.LocalOmniKitColors

@Composable
fun ShoppingSection(
    viewModel: OrganizerViewModel,
    modifier: Modifier = Modifier,
) {
    val lists by viewModel.shoppingLists.collectAsStateWithLifecycle()
    val allItems by viewModel.shoppingItems.collectAsStateWithLifecycle()
    val extColors = LocalOmniKitColors.current

    var selectedListId by remember(lists) { mutableStateOf(lists.firstOrNull()?.id) }
    val activeList = lists.firstOrNull { it.id == selectedListId } ?: lists.firstOrNull()

    var showNewListDialog by remember { mutableStateOf(false) }
    var listNameDraft by remember { mutableStateOf("") }
    var renameListTarget by remember { mutableStateOf<ShoppingListEntity?>(null) }
    var deleteListTarget by remember { mutableStateOf<ShoppingListEntity?>(null) }

    var editingItem by remember { mutableStateOf<ShoppingItemEntity?>(null) }
    var showItemDialog by remember { mutableStateOf(false) }

    val itemsForList = remember(allItems, activeList?.id) {
        allItems.filter { it.listId == activeList?.id }
    }
    val pendingItems = remember(itemsForList) { itemsForList.filter { !it.isPurchased } }
    val purchasedItems = remember(itemsForList) { itemsForList.filter { it.isPurchased } }

    if (showNewListDialog) {
        AlertDialog(
            onDismissRequest = { showNewListDialog = false },
            title = { Text("New Shopping List") },
            text = {
                OutlinedTextField(
                    value = listNameDraft,
                    onValueChange = { listNameDraft = it },
                    label = { Text("List Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = { TextButton(onClick = { showNewListDialog = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.createShoppingList(listNameDraft) { id -> selectedListId = id }
                        showNewListDialog = false
                    },
                    enabled = listNameDraft.isNotBlank(),
                ) { Text("Create") }
            },
        )
    }

    renameListTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameListTarget = null },
            title = { Text("Rename Shopping List") },
            text = {
                OutlinedTextField(
                    value = listNameDraft,
                    onValueChange = { listNameDraft = it },
                    label = { Text("List Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = { TextButton(onClick = { renameListTarget = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameShoppingList(target, listNameDraft)
                        renameListTarget = null
                    },
                    enabled = listNameDraft.isNotBlank(),
                ) { Text("Save") }
            },
        )
    }

    deleteListTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteListTarget = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = { Text("Deletes this shopping list and all its items.") },
            dismissButton = { TextButton(onClick = { deleteListTarget = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteShoppingList(target.id)
                    deleteListTarget = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
        )
    }

    if (showItemDialog && activeList != null) {
        ShoppingItemDialog(
            existing = editingItem,
            onSave = { name, qty, unit ->
                val cur = editingItem
                if (cur == null) {
                    viewModel.addShoppingItem(activeList.id, name, qty, unit)
                } else {
                    viewModel.updateShoppingItem(cur.copy(name = name, quantity = qty, unit = unit))
                }
                showItemDialog = false
                editingItem = null
            },
            onDismiss = {
                showItemDialog = false
                editingItem = null
            },
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            lists.forEach { list ->
                FilterChip(
                    selected = activeList?.id == list.id,
                    onClick = { selectedListId = list.id },
                    label = { Text(list.name) },
                )
            }
            OutlinedButton(
                onClick = {
                    listNameDraft = ""
                    showNewListDialog = true
                },
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New List")
            }
        }

        if (activeList != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extColors.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(activeList.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Total ${itemsForList.size} • Pending ${pendingItems.size} • Purchased ${purchasedItems.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    listNameDraft = activeList.name
                                    renameListTarget = activeList
                                },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Rename shopping list")
                            }
                            if (lists.size > 1) {
                                IconButton(
                                    onClick = { deleteListTarget = activeList },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete shopping list", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                editingItem = null
                                showItemDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("shopping_add_item_btn"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Item")
                        }
                        if (purchasedItems.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { viewModel.clearPurchasedItems(activeList.id) },
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear Purchased")
                            }
                        }
                    }
                }
            }

            if (itemsForList.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extColors.cardBorder),
                ) {
                    Text(
                        "No items in \"${activeList.name}\" yet. Tap Add Item to build your shopping list.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                if (pendingItems.isNotEmpty()) {
                    Text("To Buy (${pendingItems.size})", style = MaterialTheme.typography.titleSmall)
                    pendingItems.forEach { item ->
                        ShoppingItemRow(
                            item = item,
                            onToggle = { viewModel.toggleShoppingItemPurchased(item) },
                            onEdit = {
                                editingItem = item
                                showItemDialog = true
                            },
                            onDelete = { viewModel.deleteShoppingItem(item.id) },
                        )
                    }
                }

                if (purchasedItems.isNotEmpty()) {
                    Text(
                        "Purchased (${purchasedItems.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    purchasedItems.forEach { item ->
                        ShoppingItemRow(
                            item = item,
                            onToggle = { viewModel.toggleShoppingItemPurchased(item) },
                            onEdit = {
                                editingItem = item
                                showItemDialog = true
                            },
                            onDelete = { viewModel.deleteShoppingItem(item.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShoppingItemRow(
    item: ShoppingItemEntity,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val extColors = LocalOmniKitColors.current
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onEdit),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extColors.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = item.isPurchased, onCheckedChange = { onToggle() })
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        textDecoration = if (item.isPurchased) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    color = if (item.isPurchased) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${item.quantity} ${item.unit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit item")
            }
            IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete item", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShoppingItemDialog(
    existing: ShoppingItemEntity?,
    onSave: (name: String, qty: String, unit: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var quantity by remember(existing) { mutableStateOf(existing?.quantity ?: "1") }
    var unit by remember(existing) { mutableStateOf(existing?.unit ?: "pcs") }
    val unitPresets = listOf("pcs", "kg", "g", "L", "ml", "pack", "box", "dozen")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Shopping Item" else "Edit Shopping Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Item / Product Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("shopping_dialog_name"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = it },
                        label = { Text("Qty") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    unitPresets.forEach { u ->
                        FilterChip(
                            selected = unit.equals(u, ignoreCase = true),
                            onClick = { unit = u },
                            label = { Text(u) },
                        )
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, quantity, unit) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("shopping_dialog_save"),
            ) { Text("Save") }
        },
    )
}
