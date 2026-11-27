package com.example.feature.organizer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.local.NoteEntity
import com.example.ui.theme.LocalOmniKitColors
import java.text.DateFormat
import java.util.Date

private enum class OrganizerTab(val label: String) {
    NOTES("Rich Notes"),
    TODO("To-Do"),
    SHOPPING("Shopping"),
    REMINDERS("Reminders"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizerHubScreen(
    toolId: String,
    viewModel: OrganizerViewModel,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenNoteEditor: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val initialTab = when (toolId) {
        "todo_lists" -> OrganizerTab.TODO
        "shopping_lists" -> OrganizerTab.SHOPPING
        "offline_reminders" -> OrganizerTab.REMINDERS
        else -> OrganizerTab.NOTES
    }
    var activeTab by remember(toolId) { mutableStateOf(initialTab) }
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMsg) {
        val m = snackbarMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(m)
        viewModel.consumeSnackbar()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (activeTab) {
                            OrganizerTab.NOTES -> "Rich Notes"
                            OrganizerTab.TODO -> "To-Do Lists"
                            OrganizerTab.SHOPPING -> "Shopping Lists"
                            OrganizerTab.REMINDERS -> "Offline Reminders"
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = "Toggle favorite",
                            tint = if (isFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            if (activeTab == OrganizerTab.NOTES) {
                FloatingActionButton(
                    onClick = {
                        viewModel.openNewNote()
                        onOpenNoteEditor()
                    },
                    modifier = Modifier.testTag("notes_new_fab"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Create Rich Note")
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OrganizerTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("organizer_tab_${tab.name.lowercase()}"),
                    )
                }
            }

            when (activeTab) {
                OrganizerTab.NOTES -> NotesListSection(
                    viewModel = viewModel,
                    onEditNote = { note ->
                        viewModel.openExistingNote(note)
                        onOpenNoteEditor()
                    },
                )
                OrganizerTab.TODO -> TodoSection(viewModel = viewModel)
                OrganizerTab.SHOPPING -> ShoppingSection(viewModel = viewModel)
                OrganizerTab.REMINDERS -> RemindersSection(viewModel = viewModel)
            }

            Spacer(Modifier.height(72.dp))
        }
    }
}

@Composable
private fun NotesListSection(
    viewModel: OrganizerViewModel,
    onEditNote: (NoteEntity) -> Unit,
) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val extColors = LocalOmniKitColors.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var deleteConfirmNote by remember { mutableStateOf<NoteEntity?>(null) }

    val filteredNotes = remember(notes, searchQuery, selectedFolder) {
        val q = searchQuery.trim().lowercase()
        notes.filter { n ->
            val folderMatches = selectedFolder == null || n.folderName.equals(selectedFolder, ignoreCase = true)
            val searchMatches = q.isEmpty() ||
                n.title.lowercase().contains(q) ||
                n.plainText.lowercase().contains(q) ||
                n.folderName.lowercase().contains(q)
            folderMatches && searchMatches
        }
    }

    deleteConfirmNote?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmNote = null },
            title = { Text("Delete Note?") },
            text = {
                Text("Delete \"${target.title.ifBlank { "Untitled Note" }}\" and its attachments?")
            },
            dismissButton = { TextButton(onClick = { deleteConfirmNote = null }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteNoteById(target.id)
                    deleteConfirmNote = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
        )
    }

    OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("Search notes (title, text, folder)…") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("notes_search_input"),
    )

    if (folders.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedFolder == null,
                onClick = { selectedFolder = null },
                label = { Text("All Folders (${notes.size})") },
            )
            folders.forEach { folder ->
                FilterChip(
                    selected = selectedFolder == folder,
                    onClick = { selectedFolder = if (selectedFolder == folder) null else folder },
                    label = { Text(folder) },
                )
            }
        }
    }

    if (filteredNotes.isEmpty()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, extColors.cardBorder),
        ) {
            Text(
                text = if (notes.isEmpty()) {
                    "No notes yet. Tap the + button below to create a rich-formatted offline note."
                } else {
                    "No notes match \"$searchQuery\"."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    } else {
        filteredNotes.forEach { note ->
            NoteSummaryCard(
                note = note,
                onClick = { onEditNote(note) },
                onTogglePin = { viewModel.togglePinFromList(note) },
                onDuplicate = { viewModel.duplicateNoteFromList(note) },
                onDelete = { deleteConfirmNote = note },
            )
        }
    }
}

@Composable
private fun NoteSummaryCard(
    note: NoteEntity,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val extColors = LocalOmniKitColors.current
    val dateFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (note.isPinned) 1.5.dp else 1.dp,
            color = if (note.isPinned) MaterialTheme.colorScheme.primary else extColors.cardBorder,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (note.isPinned) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = note.title.ifBlank { "Untitled Note" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                ) {
                    Text(
                        text = note.folderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            if (note.plainText.isNotBlank()) {
                Text(
                    text = note.plainText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Modified ${dateFmt.format(Date(note.updatedAt))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row {
                    IconButton(onClick = onTogglePin, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(
                            imageVector = if (note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (note.isPinned) "Unpin note" else "Pin note",
                        )
                    }
                    IconButton(onClick = onDuplicate, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate note")
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete note", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
