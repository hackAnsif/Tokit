package com.example.feature.zip

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.data.repository.SettingsRepository
import com.example.core.data.repository.ToolboxRepository
import com.example.core.model.ToolCategoryId
import com.example.core.storage.SavedOutput
import com.example.core.storage.StorageHelper
import com.example.core.ui.components.ProcessingErrorCard
import com.example.core.ui.components.ProcessingProgressCard
import com.example.core.ui.components.ProcessingSuccessCard
import com.example.core.ui.components.formatReadableBytes
import com.example.ui.theme.LocalOmniKitColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZipToolScreen(
    toolId: String,
    processor: ZipProcessor,
    storageHelper: StorageHelper,
    settingsRepository: SettingsRepository,
    toolboxRepository: ToolboxRepository,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    val extColors = LocalOmniKitColors.current

    var zipUri by remember { mutableStateOf<Uri?>(null) }
    var zipName by remember { mutableStateOf("") }
    var zipSize by remember { mutableStateOf(0L) }
    var entries by remember { mutableStateOf<List<ZipEntryInfo>>(emptyList()) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var extractAllMode by remember { mutableStateOf(true) }

    var createFiles by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var archiveNameInput by remember { mutableStateOf("omnikit_archive") }

    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var extractResult by remember { mutableStateOf<ZipExtractResult?>(null) }
    var createdZipFile by remember { mutableStateOf<File?>(null) }
    var savedOutput by remember { mutableStateOf<SavedOutput?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    val openZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val info = storageHelper.queryFileInfo(uri)
            zipUri = uri
            zipName = info.displayName
            zipSize = info.sizeBytes
            extractResult = null
            errorMsg = null
            activeJob?.cancel()
            activeJob = scope.launch {
                isProcessing = true
                progress = 0.3f
                runCatching { processor.inspectZip(uri) }
                    .onSuccess { list ->
                        entries = list
                        selectedPaths = list.filter { !it.isDirectory }.map { it.sanitizedPath }.toSet()
                        isProcessing = false
                    }
                    .onFailure { err ->
                        entries = emptyList()
                        errorMsg = err.message ?: "Unable to read ZIP archive"
                        isProcessing = false
                    }
            }
        }
    }

    val extractTargetTreeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        val src = zipUri ?: return@rememberLauncherForActivityResult
        if (treeUri != null) {
            activeJob?.cancel()
            activeJob = scope.launch {
                isProcessing = true
                progress = 0.05f
                errorMsg = null
                extractResult = null
                try {
                    val paths = if (extractAllMode) null else selectedPaths
                    val res = processor.extractZipToSafFolder(src, treeUri, paths) { p -> progress = p }
                    extractResult = res
                    isProcessing = false
                    toolboxRepository.recordOperation(
                        toolId = "zip_extract",
                        toolTitle = "Extract ZIP",
                        categoryId = ToolCategoryId.ZIP,
                        summary = "Extracted ${res.extractedCount} file(s) from $zipName",
                        outputName = "$zipName (${res.extractedCount} files)",
                        outputSizeBytes = res.totalExtractedBytes,
                    )
                } catch (_: CancellationException) {
                    isProcessing = false
                } catch (t: Throwable) {
                    isProcessing = false
                    errorMsg = t.message ?: "ZIP extraction failed"
                }
            }
        }
    }

    val multiFilesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            createFiles = createFiles + uris
            createdZipFile = null
            savedOutput = null
            errorMsg = null
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (toolId == "zip_create") "Create ZIP Archive" else "Extract ZIP Archive",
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
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (toolId == "zip_create") {
                Button(
                    onClick = { multiFilesLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.FileOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Select Files (${createFiles.size} selected)")
                }

                OutlinedTextField(
                    value = archiveNameInput,
                    onValueChange = { archiveNameInput = it },
                    label = { Text("Archive name (.zip)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                createFiles.forEachIndexed { idx, uri ->
                    val info = remember(uri) { storageHelper.queryFileInfo(uri) }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(info.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatReadableBytes(info.sizeBytes), style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { createFiles = createFiles.toMutableList().apply { removeAt(idx) } }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove file")
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        activeJob?.cancel()
                        activeJob = scope.launch {
                            isProcessing = true
                            progress = 0.1f
                            errorMsg = null
                            savedOutput = null
                            try {
                                val out = processor.createZip(createFiles) { p -> progress = p }
                                createdZipFile = out
                                isProcessing = false
                                val name = "${archiveNameInput.trim().ifBlank { "archive" }}.zip"
                                toolboxRepository.recordOperation(
                                    toolId = "zip_create",
                                    toolTitle = "Create ZIP",
                                    categoryId = ToolCategoryId.ZIP,
                                    summary = "Compressed ${createFiles.size} file(s)",
                                    outputName = name,
                                    outputSizeBytes = out.length(),
                                )
                            } catch (_: CancellationException) {
                                isProcessing = false
                            } catch (t: Throwable) {
                                isProcessing = false
                                errorMsg = t.message ?: "ZIP creation failed"
                            }
                        }
                    },
                    enabled = createFiles.isNotEmpty() && !isProcessing,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.Archive, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Create ZIP")
                }

                createdZipFile?.let { file ->
                    ProcessingSuccessCard(
                        title = "ZIP Archive Created",
                        details = listOf(
                            "Files Packed" to "${createFiles.size}",
                            "Archive Size" to formatReadableBytes(file.length()),
                        ),
                        savedLocation = savedOutput?.locationLabel,
                        onSave = {
                            scope.launch {
                                val folder = settingsRepository.outputFolder.first()
                                val name = "${archiveNameInput.trim().ifBlank { "archive" }.removeSuffix(".zip")}.zip"
                                savedOutput = storageHelper.saveFileToUserOutput(file, name, "application/zip", folder)
                            }
                        },
                        onShare = {
                            val u = savedOutput?.uri ?: storageHelper.getShareUriForTempFile(file)
                            storageHelper.shareUri(u, "application/zip")
                        },
                        saveLabel = if (savedOutput == null) "Save" else "Saved ✓",
                    )
                }
            } else {
                // Open & Extract ZIP
                Button(
                    onClick = { openZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed")) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.Archive, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (zipUri == null) "Open ZIP File" else "Choose Another ZIP")
                }

                if (zipUri != null) {
                    val fileEntries = entries.filter { !it.isDirectory }
                    val totalUncompressed = fileEntries.sumOf { it.uncompressedSize }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(zipName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Archive: ${formatReadableBytes(zipSize)} • ${fileEntries.size} file(s) • Uncompressed: ${formatReadableBytes(totalUncompressed)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (fileEntries.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = {
                                    extractAllMode = true
                                    extractTargetTreeLauncher.launch(null)
                                },
                                enabled = !isProcessing,
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Extract All")
                            }
                            OutlinedButton(
                                onClick = {
                                    extractAllMode = false
                                    extractTargetTreeLauncher.launch(null)
                                },
                                enabled = !isProcessing && selectedPaths.isNotEmpty(),
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Extract (${selectedPaths.size})")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Contents (${fileEntries.size})", style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = {
                                selectedPaths = if (selectedPaths.size == fileEntries.size) emptySet()
                                else fileEntries.map { it.sanitizedPath }.toSet()
                            }) {
                                Text(if (selectedPaths.size == fileEntries.size) "Deselect all" else "Select all")
                            }
                        }

                        fileEntries.take(200).forEach { entry ->
                            val checked = entry.sanitizedPath in selectedPaths
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedPaths = if (checked) selectedPaths - entry.sanitizedPath
                                        else selectedPaths + entry.sanitizedPath
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, extColors.cardBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { c ->
                                            selectedPaths = if (c) selectedPaths + entry.sanitizedPath
                                            else selectedPaths - entry.sanitizedPath
                                        },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.sanitizedPath, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(formatReadableBytes(entry.uncompressedSize), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                extractResult?.let { res ->
                    ProcessingSuccessCard(
                        title = "Extraction Complete",
                        details = buildList {
                            add("Extracted Files" to "${res.extractedCount}")
                            add("Extracted Size" to formatReadableBytes(res.totalExtractedBytes))
                            if (res.skippedUnsafeCount > 0) {
                                add("Security Filter" to "Skipped ${res.skippedUnsafeCount} unsafe path(s)")
                            }
                        },
                    )
                }
            }

            if (isProcessing) {
                ProcessingProgressCard(
                    message = "Processing ZIP archive…",
                    progress = progress,
                    onCancel = { activeJob?.cancel(); isProcessing = false },
                )
            }

            errorMsg?.let { err ->
                ProcessingErrorCard(errorMessage = err)
            }
        }
    }
}
