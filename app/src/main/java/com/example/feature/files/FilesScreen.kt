package com.example.feature.files

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.storage.StorageHelper
import com.example.core.ui.components.EmptyStateCard
import com.example.core.ui.components.SectionHeader
import com.example.core.ui.components.formatReadableBytes
import com.example.ui.theme.LocalOmniKitColors
import java.text.DateFormat
import java.util.Date

@Composable
fun FilesScreen(
    viewModel: FilesViewModel,
    storageHelper: StorageHelper,
    snackbarHostState: SnackbarHostState,
    onOpenViewer: (Uri, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extColors = LocalOmniKitColors.current

    var renameTarget by remember { mutableStateOf<ManagedFileItem?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<ManagedFileItem?>(null) }
    var detailsTarget by remember { mutableStateOf<ManagedFileItem?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }

    BackHandler(enabled = state.breadcrumbs.size > 1) {
        viewModel.navigateUp()
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeStatusMessage()
    }

    val openTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) viewModel.onTreePicked(uri)
    }

    val openSingleDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val item = viewModel.queryPickedSingleFile(uri)
            viewModel.recordOpenedFile(item.uri, item.name, item.mimeType, item.sizeBytes)
            onOpenViewer(item.uri, item.name, item.mimeType)
        }
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename file") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    label = { Text("New name") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameFile(renameTarget!!, renameInput)
                    renameTarget = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            },
        )
    }

    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete file?") },
            text = { Text("Permanently delete \"${deleteTarget!!.name}\" from this folder? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteFile(deleteTarget!!)
                    deleteTarget = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            },
        )
    }

    if (detailsTarget != null) {
        val d = detailsTarget!!
        AlertDialog(
            onDismissRequest = { detailsTarget = null },
            title = { Text("File Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Name: ${d.name}", style = MaterialTheme.typography.bodyMedium)
                    Text("Type: ${d.mimeType}", style = MaterialTheme.typography.bodySmall)
                    if (!d.isDirectory) {
                        Text("Size: ${formatReadableBytes(d.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (d.lastModified > 0) {
                        Text(
                            "Modified: ${DateFormat.getDateTimeInstance().format(Date(d.lastModified))}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailsTarget = null }) { Text("Close") }
            },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("files_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "files_header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "File Manager & Viewers",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            viewModel.prepareBrowseRoot()
                            openTreeLauncher.launch(null)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("files_pick_folder"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Browse Folder", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { openSingleDocLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("files_open_file"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open File", maxLines = 1)
                    }
                }
            }
        }

        if (state.isLoading) {
            item(key = "files_loading") {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        if (state.breadcrumbs.isNotEmpty()) {
            item(key = "breadcrumbs") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(state.breadcrumbs) { index, crumb ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (index == state.breadcrumbs.lastIndex) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier.clickable { viewModel.navigateToBreadcrumb(index) },
                        ) {
                            Text(
                                text = crumb.title,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            item(key = "search_sort") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = viewModel::onSearchQueryChange,
                            placeholder = { Text("Search in folder…") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (state.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.Sort, contentDescription = "Sort files")
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Sort by Name") },
                                    onClick = { viewModel.onSortChange(FileSortField.NAME); showSortMenu = false },
                                )
                                DropdownMenuItem(
                                    text = { Text("Sort by Date") },
                                    onClick = { viewModel.onSortChange(FileSortField.DATE); showSortMenu = false },
                                )
                                DropdownMenuItem(
                                    text = { Text("Sort by Size") },
                                    onClick = { viewModel.onSortChange(FileSortField.SIZE); showSortMenu = false },
                                )
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(FileTypeFilter.entries) { filter ->
                            FilterChip(
                                selected = state.typeFilter == filter,
                                onClick = { viewModel.onFilterChange(filter) },
                                label = { Text(filter.label) },
                            )
                        }
                    }
                }
            }

            if (state.items.isEmpty() && !state.isLoading) {
                item(key = "folder_empty") {
                    EmptyStateCard(
                        icon = Icons.Filled.FolderOpen,
                        title = "No matching files in this folder",
                        subtitle = "Change filter/search or choose another folder using Browse Folder.",
                    )
                }
            } else {
                items(
                    items = state.items,
                    key = { it.uri.toString() },
                ) { item ->
                    ManagedFileRow(
                        item = item,
                        borderColor = extColors.cardBorder,
                        onOpen = {
                            if (item.isDirectory) {
                                viewModel.openSubfolder(item)
                            } else {
                                viewModel.recordOpenedFile(item.uri, item.name, item.mimeType, item.sizeBytes)
                                onOpenViewer(item.uri, item.name, item.mimeType)
                            }
                        },
                        onDetails = { detailsTarget = item },
                        onRename = {
                            renameInput = item.name
                            renameTarget = item
                        },
                        onCopy = {
                            viewModel.prepareCopy(item)
                            openTreeLauncher.launch(null)
                        },
                        onMove = {
                            viewModel.prepareMove(item)
                            openTreeLauncher.launch(null)
                        },
                        onShare = { storageHelper.shareUri(item.uri, item.mimeType, "Share ${item.name}") },
                        onDelete = { deleteTarget = item },
                    )
                }
            }
        } else {
            item(key = "no_folder_selected") {
                EmptyStateCard(
                    icon = Icons.Filled.FolderOpen,
                    title = "Select a folder or file via Android SAF",
                    subtitle = "Browse folders without broad storage permissions, and open PDF, JPG, PNG, WebP, TXT, CSV, MP4, and audio files offline.",
                )
            }
        }

        if (state.recentFiles.isNotEmpty()) {
            item(key = "recent_header") {
                SectionHeader(title = "Recent Files")
            }
            items(
                items = state.recentFiles,
                key = { "recent_${it.id}" },
            ) { recent ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onOpenViewer(Uri.parse(recent.uriString), recent.displayName, recent.mimeType)
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extColors.cardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = iconForFile(recent.displayName, recent.mimeType, false),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = recent.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatReadableBytes(recent.sizeBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManagedFileRow(
    item: ManagedFileItem,
    borderColor: androidx.compose.ui.graphics.Color,
    onOpen: () -> Unit,
    onDetails: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = iconForFile(item.name, item.mimeType, item.isDirectory),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (item.isDirectory) "Folder" else formatReadableBytes(item.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!item.isDirectory) {
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "File options")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(text = { Text("Details") }, onClick = { menuExpanded = false; onDetails() })
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; onRename() })
                        DropdownMenuItem(text = { Text("Copy to folder…") }, onClick = { menuExpanded = false; onCopy() })
                        DropdownMenuItem(text = { Text("Move to folder…") }, onClick = { menuExpanded = false; onMove() })
                        DropdownMenuItem(text = { Text("Share") }, onClick = { menuExpanded = false; onShare() })
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            onClick = { menuExpanded = false; onDelete() },
                        )
                    }
                }
            }
        }
    }
}

private fun iconForFile(name: String, mime: String, isDir: Boolean): ImageVector {
    if (isDir) return Icons.Filled.Folder
    val lower = name.lowercase()
    return when {
        mime.contains("pdf") || lower.endsWith(".pdf") -> Icons.Filled.PictureAsPdf
        mime.startsWith("image/") || lower.endsWith(".jpg") || lower.endsWith(".png") || lower.endsWith(".webp") -> Icons.Filled.Image
        mime.contains("zip") || lower.endsWith(".zip") -> Icons.Filled.FolderZip
        mime.startsWith("video/") || lower.endsWith(".mp4") -> Icons.Filled.VideoFile
        mime.startsWith("audio/") || lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".m4a") -> Icons.Filled.AudioFile
        mime.startsWith("text/") || lower.endsWith(".txt") || lower.endsWith(".csv") -> Icons.Filled.Description
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }
}
