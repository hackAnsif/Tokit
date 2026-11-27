package com.example.feature.organizer

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.local.NoteAttachmentEntity
import com.example.core.ui.components.formatReadableBytes
import com.example.feature.organizer.richtext.RichTextEditorSurface
import com.example.feature.organizer.richtext.RichTextFormattingToolbar
import com.example.ui.theme.LocalOmniKitColors
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    viewModel: OrganizerViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.editorState.collectAsStateWithLifecycle()
    val attachments by viewModel.currentNoteAttachments.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val extColors = LocalOmniKitColors.current

    var showMoreMenu by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var folderDraft by remember(state.folderName) { mutableStateOf(state.folderName) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val safeBack: () -> Unit = {
        viewModel.flushAutoSave()
        onBack()
    }
    BackHandler(onBack = safeBack)

    val attachLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.attachDocumentsToCurrentNote(uris)
    }

    val baseFileName = remember(state.title) {
        state.title.trim().ifBlank { "omnikit_note" }.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }
    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri -> if (uri != null) viewModel.exportCurrentNoteTxt(uri) }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html"),
    ) { uri -> if (uri != null) viewModel.exportCurrentNoteHtml(uri) }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri -> if (uri != null) viewModel.exportCurrentNotePdf(uri) }

    LaunchedEffect(snackbarMsg) {
        val m = snackbarMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(m)
        viewModel.consumeSnackbar()
    }

    if (showFolderDialog) {
        val suggested = (listOf("General", "Work", "Personal", "Study") + folders).distinct()
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text("Note Folder / Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = folderDraft,
                        onValueChange = { folderDraft = it },
                        label = { Text("Folder name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Quick folders", style = MaterialTheme.typography.labelMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        suggested.take(6).forEach { f ->
                            FilterChip(
                                selected = folderDraft.equals(f, ignoreCase = true),
                                onClick = { folderDraft = f },
                                label = { Text(f) },
                            )
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showFolderDialog = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateNoteFolder(folderDraft)
                    showFolderDialog = false
                }) { Text("Apply") }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Note?") },
            text = { Text("This permanently deletes the note and its private attachments from OMNIKIT.") },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    state.noteId?.let { viewModel.deleteNoteById(it) }
                    showDeleteConfirm = false
                    onBack()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (state.noteId == null) "New Rich Note" else "Edit Rich Note",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "${state.saveStatus} • ${state.folderName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = safeBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::toggleCurrentNotePinned,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("note_pin_btn"),
                    ) {
                        Icon(
                            imageVector = if (state.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (state.isPinned) "Unpin note" else "Pin note",
                            tint = if (state.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = { attachLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("note_attach_btn"),
                    ) {
                        Icon(Icons.Filled.AttachFile, contentDescription = "Attach files")
                    }
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("note_more_menu"),
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Note options")
                        }
                        DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Set Folder") },
                                leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    folderDraft = state.folderName
                                    showFolderDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Share as Text") },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.shareCurrentNoteAsText()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Share as PDF") },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.shareCurrentNoteAsPdf()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Export TXT") },
                                leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    exportTxtLauncher.launch("$baseFileName.txt")
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Export HTML") },
                                leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    exportHtmlLauncher.launch("$baseFileName.html")
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Export PDF") },
                                leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    exportPdfLauncher.launch("$baseFileName.pdf")
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Duplicate Note") },
                                leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.duplicateCurrentNote()
                                },
                            )
                            if (state.noteId != null) {
                                DropdownMenuItem(
                                    text = { Text("Delete Note", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showMoreMenu = false
                                        showDeleteConfirm = true
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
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
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::updateNoteTitle,
                label = { Text("Note Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("note_title_input"),
            )

            RichTextFormattingToolbar(
                document = state.document,
                selectionStart = state.textFieldValue.selection.start,
                selectionEnd = state.textFieldValue.selection.end,
                typingFormat = state.typingFormat,
                canUndo = state.canUndo,
                canRedo = state.canRedo,
                onUndo = viewModel::undoEdit,
                onRedo = viewModel::redoEdit,
                onToggleBold = viewModel::toggleBold,
                onToggleItalic = viewModel::toggleItalic,
                onToggleUnderline = viewModel::toggleUnderline,
                onToggleStrikethrough = viewModel::toggleStrikethrough,
                onSetHeading = viewModel::setHeading,
                onSetAlignment = viewModel::setAlignment,
                onToggleBullets = viewModel::toggleBulletList,
                onToggleNumbered = viewModel::toggleNumberedList,
                onIndent = viewModel::adjustIndent,
                onSetFontSize = viewModel::setSelectionFontSize,
                onSetFontFamily = viewModel::setFontFamily,
                onSetLineSpacing = viewModel::setLineSpacing,
                onSetTextColor = viewModel::setTextColor,
                onSetHighlightColor = viewModel::setHighlightColor,
                onClearFormatting = viewModel::clearFormatting,
            )

            RichTextEditorSurface(
                document = state.document,
                fieldValue = state.textFieldValue,
                onValueChange = viewModel::onEditorValueChange,
            )

            // Dates metadata row
            val dateFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
            Text(
                text = "Created ${dateFmt.format(Date(state.createdAt))}  •  Modified ${dateFmt.format(Date(state.updatedAt))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Attachments Section
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extColors.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Attachments (${attachments.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        OutlinedButton(
                            onClick = { attachLauncher.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Attach Files")
                        }
                    }

                    if (attachments.isEmpty()) {
                        Text(
                            text = "Attach PDFs, photos, documents, or audio files. Files are copied into OMNIKIT private storage so they remain accessible offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        attachments.forEach { att ->
                            AttachmentItemRow(
                                attachment = att,
                                attachmentHelper = viewModel.repository.attachmentHelper,
                                onOpen = { viewModel.openAttachmentExternally(att) },
                                onShare = { viewModel.shareAttachment(att) },
                                onRemove = { viewModel.removeAttachment(att) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentItemRow(
    attachment: NoteAttachmentEntity,
    attachmentHelper: AttachmentHelper,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit,
) {
    val thumb by produceState<Bitmap?>(initialValue = null, attachment.id, attachment.internalPath) {
        value = attachmentHelper.loadImageThumbnail(attachment)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = attachment.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.displayName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatReadableBytes(attachment.sizeBytes)} • ${attachment.mimeType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(onClick = onOpen, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open attachment")
            }
            IconButton(onClick = onShare, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.Share, contentDescription = "Share attachment")
            }
            IconButton(onClick = onRemove, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.Delete, contentDescription = "Remove attachment", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
