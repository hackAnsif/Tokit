package com.example.feature.organizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.local.TodoListEntity
import com.example.core.data.local.TodoTaskEntity
import com.example.ui.theme.LocalOmniKitColors
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoSection(
    viewModel: OrganizerViewModel,
    modifier: Modifier = Modifier,
) {
    val lists by viewModel.todoLists.collectAsStateWithLifecycle()
    val allTasks by viewModel.todoTasks.collectAsStateWithLifecycle()
    val extColors = LocalOmniKitColors.current

    var selectedListId by remember(lists) { mutableStateOf(lists.firstOrNull()?.id) }
    val activeList = lists.firstOrNull { it.id == selectedListId } ?: lists.firstOrNull()
    var sortMode by remember { mutableStateOf(TodoSortMode.MANUAL) }
    var showSortMenu by remember { mutableStateOf(false) }

    var showNewListDialog by remember { mutableStateOf(false) }
    var listNameDraft by remember { mutableStateOf("") }
    var renameListTarget by remember { mutableStateOf<TodoListEntity?>(null) }
    var deleteListTarget by remember { mutableStateOf<TodoListEntity?>(null) }

    var editingTask by remember { mutableStateOf<TodoTaskEntity?>(null) }
    var showTaskDialog by remember { mutableStateOf(false) }

    val tasksForList = remember(allTasks, activeList?.id, sortMode) {
        val raw = allTasks.filter { it.listId == activeList?.id }
        val comparator = when (sortMode) {
            TodoSortMode.MANUAL -> compareBy<TodoTaskEntity> { it.sortOrder }.thenByDescending { it.updatedAt }
            TodoSortMode.PRIORITY -> compareByDescending<TodoTaskEntity> { it.priority }.thenBy { it.dueDateMillis ?: Long.MAX_VALUE }
            TodoSortMode.DUE_DATE -> compareBy<TodoTaskEntity> { it.dueDateMillis ?: Long.MAX_VALUE }.thenByDescending { it.priority }
            TodoSortMode.TITLE -> compareBy<TodoTaskEntity> { it.title.lowercase() }
        }
        raw.sortedWith(comparator)
    }
    val pendingTasks = remember(tasksForList) { tasksForList.filter { !it.isCompleted } }
    val completedTasks = remember(tasksForList) { tasksForList.filter { it.isCompleted } }
    val totalCount = tasksForList.size
    val doneCount = completedTasks.size
    val progress = if (totalCount == 0) 0f else doneCount.toFloat() / totalCount.toFloat()

    if (showNewListDialog) {
        AlertDialog(
            onDismissRequest = { showNewListDialog = false },
            title = { Text("New To-Do List") },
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
                        viewModel.createTodoList(listNameDraft) { createdId ->
                            selectedListId = createdId
                        }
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
            title = { Text("Rename To-Do List") },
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
                        viewModel.renameTodoList(target, listNameDraft)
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
            text = { Text("This deletes the list and all tasks inside it.") },
            dismissButton = { TextButton(onClick = { deleteListTarget = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteTodoList(target.id)
                    deleteListTarget = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
        )
    }

    if (showTaskDialog && activeList != null) {
        TodoTaskDialog(
            existing = editingTask,
            onSave = { title, desc, priority, dueMillis ->
                val cur = editingTask
                if (cur == null) {
                    viewModel.addTodoTask(activeList.id, title, desc, priority, dueMillis)
                } else {
                    viewModel.updateTodoTask(
                        cur.copy(
                            title = title,
                            description = desc,
                            priority = priority,
                            dueDateMillis = dueMillis,
                        ),
                    )
                }
                showTaskDialog = false
                editingTask = null
            },
            onDismiss = {
                showTaskDialog = false
                editingTask = null
            },
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // List Chips & New List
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
            // Progress & List Header Card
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
                                text = "$doneCount of $totalCount completed • ${pendingTasks.size} pending",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                IconButton(
                                    onClick = { showSortMenu = true },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Filled.Sort, contentDescription = "Sort tasks")
                                }
                                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                    TodoSortMode.entries.forEach { mode ->
                                        DropdownMenuItem(
                                            text = { Text(mode.label) },
                                            onClick = {
                                                sortMode = mode
                                                showSortMenu = false
                                            },
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    listNameDraft = activeList.name
                                    renameListTarget = activeList
                                },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Rename list")
                            }
                            if (lists.size > 1) {
                                IconButton(
                                    onClick = { deleteListTarget = activeList },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete list", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Sort: ${sortMode.label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Button(
                            onClick = {
                                editingTask = null
                                showTaskDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("todo_add_task_btn"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Task")
                        }
                    }
                }
            }

            if (tasksForList.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extColors.cardBorder),
                ) {
                    Text(
                        "No tasks in \"${activeList.name}\" yet. Tap Add Task to get started.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                if (pendingTasks.isNotEmpty()) {
                    Text("Pending (${pendingTasks.size})", style = MaterialTheme.typography.titleSmall)
                    pendingTasks.forEachIndexed { idx, task ->
                        TodoTaskRow(
                            task = task,
                            canReorder = sortMode == TodoSortMode.MANUAL,
                            canMoveUp = idx > 0,
                            canMoveDown = idx < pendingTasks.lastIndex,
                            onToggle = { viewModel.toggleTodoTaskCompleted(task) },
                            onEdit = {
                                editingTask = task
                                showTaskDialog = true
                            },
                            onMoveUp = { viewModel.moveTodoTask(pendingTasks, idx, -1) },
                            onMoveDown = { viewModel.moveTodoTask(pendingTasks, idx, 1) },
                            onDelete = { viewModel.deleteTodoTask(task.id) },
                        )
                    }
                }

                if (completedTasks.isNotEmpty()) {
                    Text(
                        "Completed (${completedTasks.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    completedTasks.forEach { task ->
                        TodoTaskRow(
                            task = task,
                            canReorder = false,
                            canMoveUp = false,
                            canMoveDown = false,
                            onToggle = { viewModel.toggleTodoTaskCompleted(task) },
                            onEdit = {
                                editingTask = task
                                showTaskDialog = true
                            },
                            onMoveUp = {},
                            onMoveDown = {},
                            onDelete = { viewModel.deleteTodoTask(task.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TodoTaskRow(
    task: TodoTaskEntity,
    canReorder: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val extColors = LocalOmniKitColors.current
    val priorityLabel = when (task.priority) {
        2 -> "High"
        1 -> "Medium"
        else -> "Low"
    }
    val priorityColor = when (task.priority) {
        2 -> Color(0xFFDC2626)
        1 -> Color(0xFFD97706)
        else -> Color(0xFF059669)
    }
    val dueLabel = remember(task.dueDateMillis) {
        task.dueDateMillis?.let {
            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                .format(DateTimeFormatter.ofPattern("dd MMM yyyy"))
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onEdit),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extColors.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = task.isCompleted, onCheckedChange = { onToggle() })
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (task.description.isNotBlank()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = priorityColor.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = priorityLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = priorityColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (dueLabel != null) {
                        Text(
                            text = "Due $dueLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (canReorder) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete task", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodoTaskDialog(
    existing: TodoTaskEntity?,
    onSave: (title: String, desc: String, priority: Int, dueMillis: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var desc by remember(existing) { mutableStateOf(existing?.description.orEmpty()) }
    var priority by remember(existing) { mutableIntStateOf(existing?.priority ?: 1) }
    var dueMillis by remember(existing) { mutableStateOf(existing?.dueDateMillis) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = dueMillis ?: System.currentTimeMillis(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dueMillis = pickerState.selectedDateMillis
                    showDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = pickerState) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Task" else "Edit Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("todo_dialog_title"),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Priority", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Low", 1 to "Medium", 2 to "High").forEach { (p, label) ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val dueText = dueMillis?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                            .format(DateTimeFormatter.ofPattern("dd MMM yyyy"))
                    } ?: "No due date"
                    OutlinedButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(dueText)
                    }
                    if (dueMillis != null) {
                        TextButton(onClick = { dueMillis = null }) { Text("Clear") }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton(
                onClick = { onSave(title, desc, priority, dueMillis) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("todo_dialog_save"),
            ) { Text("Save") }
        },
    )
}
