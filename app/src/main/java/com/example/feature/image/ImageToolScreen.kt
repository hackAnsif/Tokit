package com.example.feature.image

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.catalog.ToolCatalog
import com.example.core.ui.components.ProcessingErrorCard
import com.example.core.ui.components.ProcessingProgressCard
import com.example.core.ui.components.ProcessingSuccessCard
import com.example.core.ui.components.formatReadableBytes
import com.example.ui.theme.LocalOmniKitColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImageToolScreen(
    toolId: String,
    viewModel: ImageViewModel,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    LaunchedEffect(toolId) { viewModel.initTool(toolId) }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tool = ToolCatalog.toolById(toolId)
    val extColors = LocalOmniKitColors.current

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.selectImage(uri) }

    val docImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.selectImage(uri) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(tool?.title ?: "Image Tool", style = MaterialTheme.typography.titleLarge) },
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.weight(1f).height(50.dp).testTag("img_pick_photo"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Photo")
                }
                OutlinedButton(
                    onClick = { docImagePicker.launch(arrayOf("image/*")) },
                    modifier = Modifier.height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("BMP / File")
                }
            }

            state.metadata?.let { meta ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extColors.cardBorder),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(state.selectedName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${meta.width} × ${meta.height} px • ${formatReadableBytes(meta.sizeBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        state.sourcePreview?.let { bmp ->
                            val showCropBox = toolId == "img_crop" || toolId == "img_passport"
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1))
                                        .fillMaxSize(),
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Selected image preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (showCropBox) {
                                        val borderColor = MaterialTheme.colorScheme.primary
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            val left = state.cropLeft.coerceIn(0f, 0.9f) * size.width
                                            val top = state.cropTop.coerceIn(0f, 0.9f) * size.height
                                            val right = state.cropRight.coerceIn(left / size.width + 0.05f, 1f) * size.width
                                            val bottom = state.cropBottom.coerceIn(top / size.height + 0.05f, 1f) * size.height
                                            val scrim = Color.Black.copy(alpha = 0.42f)
                                            if (top > 0f) drawRect(scrim, Offset.Zero, Size(size.width, top))
                                            if (bottom < size.height) drawRect(scrim, Offset(0f, bottom), Size(size.width, size.height - bottom))
                                            if (left > 0f) drawRect(scrim, Offset(0f, top), Size(left, bottom - top))
                                            if (right < size.width) drawRect(scrim, Offset(right, top), Size(size.width - right, bottom - top))
                                            drawRect(
                                                color = borderColor,
                                                topLeft = Offset(left, top),
                                                size = Size((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f)),
                                                style = Stroke(width = 2.5.dp.toPx()),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (toolId == "img_strip_exif") {
                            if (meta.exifSummary.isEmpty()) {
                                Text(
                                    "No GPS or camera EXIF tags detected in this image.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extColors.success,
                                )
                            } else {
                                Text("Detected metadata to remove:", style = MaterialTheme.typography.labelMedium)
                                meta.exifSummary.forEach { tag ->
                                    Text("• $tag", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            // Tool controls
            when (toolId) {
                "img_target_kb" -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Target File Size", style = MaterialTheme.typography.titleSmall)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(20, 50, 100, 200, 500, 1024).forEach { kb ->
                                    val label = if (kb >= 1024) "1 MB" else "$kb KB"
                                    FilterChip(
                                        selected = state.targetKb == kb,
                                        onClick = { viewModel.setTargetKbPreset(kb) },
                                        label = { Text(label) },
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = state.customTargetKbText,
                                onValueChange = viewModel::setCustomTargetKb,
                                label = { Text("Custom target (KB)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutputFormatRow(state.outputFormat, viewModel::setOutputFormat, excludePng = true)
                        }
                    }
                }

                "img_compress" -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Quality: ${state.quality}%", style = MaterialTheme.typography.titleSmall)
                            Slider(
                                value = state.quality.toFloat(),
                                onValueChange = { viewModel.setQuality(it.toInt()) },
                                valueRange = 10f..100f,
                            )
                            OutputFormatRow(state.outputFormat, viewModel::setOutputFormat)
                        }
                    }
                }

                "img_resize" -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = state.resizeWidthText,
                                    onValueChange = viewModel::setResizeWidth,
                                    label = { Text("Width (px)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = state.resizeHeightText,
                                    onValueChange = viewModel::setResizeHeight,
                                    label = { Text("Height (px)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = state.lockAspectRatio,
                                    onCheckedChange = viewModel::setLockAspectRatio,
                                )
                                Text("Lock aspect ratio", style = MaterialTheme.typography.bodyMedium)
                            }
                            OutputFormatRow(state.outputFormat, viewModel::setOutputFormat)
                        }
                    }
                }

                "img_crop" -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Adjust Crop Margins", style = MaterialTheme.typography.titleSmall)
                            Text("Left ${(state.cropLeft * 100).toInt()}% • Right ${(state.cropRight * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = state.cropLeft,
                                onValueChange = { viewModel.setCropBounds(it, state.cropTop, state.cropRight, state.cropBottom) },
                                valueRange = 0f..0.75f,
                            )
                            Slider(
                                value = state.cropRight,
                                onValueChange = { viewModel.setCropBounds(state.cropLeft, state.cropTop, it.coerceAtLeast(state.cropLeft + 0.1f), state.cropBottom) },
                                valueRange = 0.25f..1f,
                            )
                            Text("Top ${(state.cropTop * 100).toInt()}% • Bottom ${(state.cropBottom * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = state.cropTop,
                                onValueChange = { viewModel.setCropBounds(state.cropLeft, it, state.cropRight, state.cropBottom) },
                                valueRange = 0f..0.75f,
                            )
                            Slider(
                                value = state.cropBottom,
                                onValueChange = { viewModel.setCropBounds(state.cropLeft, state.cropTop, state.cropRight, it.coerceAtLeast(state.cropTop + 0.1f)) },
                                valueRange = 0.25f..1f,
                            )
                        }
                    }
                }

                "img_passport" -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Passport & ID Presets", style = MaterialTheme.typography.titleSmall)
                            PassportPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = state.passportPreset == preset,
                                    onClick = { viewModel.setPassportPreset(preset) },
                                    label = { Text("${preset.label} (${preset.outWidth}×${preset.outHeight})") },
                                )
                            }
                        }
                    }
                }

                "img_rotate" -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Rotation & Flip", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(90 to "90° CW", 180 to "180°", 270 to "90° CCW", 0 to "0°").forEach { (deg, lbl) ->
                                    FilterChip(
                                        selected = state.rotateDegrees == deg,
                                        onClick = { viewModel.setRotation(deg, state.flipHorizontal) },
                                        label = { Text(lbl) },
                                    )
                                }
                                FilterChip(
                                    selected = state.flipHorizontal,
                                    onClick = { viewModel.setRotation(state.rotateDegrees, !state.flipHorizontal) },
                                    label = { Text("Flip Horizontal") },
                                )
                            }
                        }
                    }
                }

                "img_png_to_jpg", "img_webp_to_jpg" -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Output: JPG (Quality ${state.quality}%)", style = MaterialTheme.typography.titleSmall)
                            Slider(value = state.quality.toFloat(), onValueChange = { viewModel.setQuality(it.toInt()) }, valueRange = 40f..100f)
                        }
                    }
                }
            }

            Button(
                onClick = { viewModel.runCurrentTool() },
                enabled = state.selectedUri != null && !state.isProcessing,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("img_run_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Process Image")
            }

            if (state.isProcessing) {
                ProcessingProgressCard(
                    message = "Processing image offline…",
                    progress = state.progress,
                    onCancel = viewModel::cancelProcessing,
                )
            }

            if (state.errorMessage != null) {
                ProcessingErrorCard(errorMessage = state.errorMessage!!)
            }

            state.result?.let { res ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, extColors.cardBorder),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Output Preview", style = MaterialTheme.typography.titleSmall)
                        Image(
                            bitmap = res.previewBitmap.asImageBitmap(),
                            contentDescription = "Output image preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                }

                val details = buildList {
                    state.metadata?.let { add("Original Size" to formatReadableBytes(it.sizeBytes)) }
                    add("Output Size" to formatReadableBytes(res.sizeBytes))
                    add("Dimensions" to "${res.width} × ${res.height} px")
                    add("Format" to res.extension.uppercase())
                    if (res.targetBytes != null) {
                        val note = if (res.targetAchieved) {
                            "Target ${formatReadableBytes(res.targetBytes)} achieved"
                        } else {
                            "Target ${formatReadableBytes(res.targetBytes)} could not be reached without extreme loss; actual size is ${formatReadableBytes(res.sizeBytes)}"
                        }
                        add("Target Status" to note)
                    }
                }

                ProcessingSuccessCard(
                    title = "Image Ready",
                    details = details,
                    savedLocation = state.savedOutput?.locationLabel,
                    onSave = viewModel::saveResult,
                    onShare = viewModel::shareResult,
                    saveLabel = if (state.savedOutput == null) "Save" else "Saved ✓",
                )
            }
        }
    }
}

@Composable
private fun OutputFormatRow(
    selected: ImageOutputFormat,
    onSelect: (ImageOutputFormat) -> Unit,
    excludePng: Boolean = false,
) {
    val formats = if (excludePng) {
        listOf(ImageOutputFormat.JPEG, ImageOutputFormat.WEBP)
    } else {
        ImageOutputFormat.entries
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        formats.forEach { fmt ->
            FilterChip(
                selected = selected == fmt,
                onClick = { onSelect(fmt) },
                label = { Text(fmt.label) },
            )
        }
    }
}
