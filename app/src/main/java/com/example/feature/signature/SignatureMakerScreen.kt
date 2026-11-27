package com.example.feature.signature

import android.graphics.BitmapFactory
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.local.SavedSignatureEntity
import com.example.ui.theme.LocalOmniKitColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignatureMakerScreen(
    viewModel: SignatureViewModel,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedList by viewModel.savedSignatures.collectAsStateWithLifecycle()
    val padController = rememberSignaturePadController()
    val extColors = LocalOmniKitColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingExportItem by remember { mutableStateOf<SavedSignatureEntity?>(null) }
    var renameTarget by remember { mutableStateOf<SavedSignatureEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<SavedSignatureEntity?>(null) }

    val exportPngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png"),
    ) { uri ->
        val item = pendingExportItem
        pendingExportItem = null
        if (uri != null) {
            if (item != null) {
                viewModel.exportSavedPngToUri(item, uri)
            } else {
                viewModel.exportTransparentPngToUri(padController.strokes.toList(), uri)
            }
        }
    }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeMessages()
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Signature") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Signature Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameSignature(target, renameText)
                        renameTarget = null
                    },
                    enabled = renameText.isNotBlank(),
                ) { Text("Save") }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Signature?") },
            text = { Text("Delete \"${target.name}\" from local storage? This cannot be undone.") },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSignature(target)
                    deleteTarget = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Signature Maker", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            padController.clear()
                            viewModel.startNewSignature()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "New signature")
                    }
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
            // Honest visual-only disclaimer
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        "Creates reusable visual PNG signatures with true alpha transparency — not a cryptographic PKI certificate.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            OutlinedTextField(
                value = state.signatureName,
                onValueChange = viewModel::setSignatureName,
                label = { Text("Signature Name (optional)") },
                placeholder = { Text("e.g. Official Blue Ink") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("signature_name_input"),
            )

            SignatureDrawingPad(
                controller = padController,
                padHeight = 220.dp,
                showBackgroundToggle = true,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        viewModel.saveSignature(
                            strokes = padController.strokes.toList(),
                            hasTransparentBg = padController.transparentPreview,
                            saveAsNew = false,
                        )
                    },
                    enabled = padController.hasContent && !state.isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("signature_save_btn"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.editingSignatureId != null) "Update" else "Save")
                }

                if (state.editingSignatureId != null) {
                    OutlinedButton(
                        onClick = {
                            viewModel.saveSignature(
                                strokes = padController.strokes.toList(),
                                hasTransparentBg = padController.transparentPreview,
                                saveAsNew = true,
                            )
                        },
                        enabled = padController.hasContent && !state.isBusy,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Save Copy")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        pendingExportItem = null
                        val base = state.signatureName.trim().ifBlank { "omnikit_signature" }
                            .replace(Regex("[^A-Za-z0-9._-]"), "_")
                        exportPngLauncher.launch("$base.png")
                    },
                    enabled = padController.hasContent && !state.isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("signature_export_png_btn"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export PNG")
                }
                OutlinedButton(
                    onClick = { viewModel.shareStrokesAsPng(padController.strokes.toList()) },
                    enabled = padController.hasContent && !state.isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("signature_share_btn"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share PNG")
                }
            }

            // Saved Signatures Library
            Text(
                text = "Saved Signatures (${savedList.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(top = 6.dp),
            )

            if (savedList.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extColors.cardBorder),
                ) {
                    Text(
                        "No saved signatures yet. Draw one above and tap Save to reuse it in Signature Maker and Visual PDF Signing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                savedList.forEach { sig ->
                    SavedSignatureCard(
                        entity = sig,
                        isEditing = state.editingSignatureId == sig.id,
                        onLoad = { viewModel.selectForEditing(sig, padController) },
                        onExport = {
                            pendingExportItem = sig
                            val base = sig.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                            exportPngLauncher.launch("$base.png")
                        },
                        onShare = { viewModel.shareSavedSignature(sig) },
                        onRename = {
                            renameText = sig.name
                            renameTarget = sig
                        },
                        onDelete = { deleteTarget = sig },
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedSignatureCard(
    entity: SavedSignatureEntity,
    isEditing: Boolean,
    onLoad: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val extColors = LocalOmniKitColors.current
    val preview by produceState<ImageBitmap?>(initialValue = null, entity.imagePath, entity.updatedAt) {
        value = withContext(Dispatchers.IO) {
            val file = File(entity.imagePath)
            if (file.exists()) {
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
            } else {
                null
            }
        }
    }
    val dateLabel = remember(entity.updatedAt) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(entity.updatedAt))
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isEditing) 2.dp else 1.dp,
            color = if (isEditing) MaterialTheme.colorScheme.primary else extColors.cardBorder,
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 110.dp, height = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF8FAFC)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (preview != null) {
                        Image(
                            bitmap = preview!!,
                            contentDescription = entity.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(4.dp),
                        )
                    } else {
                        Text("No preview", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entity.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Updated $dateLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                OutlinedButton(
                    onClick = onLoad,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Text(if (isEditing) "Editing" else "Edit")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                IconButton(onClick = onRename, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.Edit, contentDescription = "Rename signature")
                }
                IconButton(onClick = onExport, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.Download, contentDescription = "Export PNG")
                }
                IconButton(onClick = onShare, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.Share, contentDescription = "Share PNG")
                }
                IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete signature", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
