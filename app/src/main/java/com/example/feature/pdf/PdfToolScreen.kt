package com.example.feature.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.catalog.ToolCatalog
import com.example.core.storage.StorageHelper
import com.example.core.ui.components.ProcessingErrorCard
import com.example.core.ui.components.ProcessingProgressCard
import com.example.core.ui.components.ProcessingSuccessCard
import com.example.core.ui.components.formatReadableBytes
import com.example.feature.files.PdfViewerContent
import com.example.ui.theme.LocalOmniKitColors
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Path as ComposePath

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToolScreen(
    toolId: String,
    viewModel: PdfViewModel,
    storageHelper: StorageHelper,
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

    val singlePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.setSinglePdf(uri) }

    val multiPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> if (uris.isNotEmpty()) viewModel.addMergePdfs(uris) }

    val multiImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30),
    ) { uris -> if (uris.isNotEmpty()) viewModel.setSelectedImages(uris) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(tool?.title ?: "PDF Tool", style = MaterialTheme.typography.titleLarge) },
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
        if (toolId == "pdf_viewer") {
            val selected = state.selectedPdfs.firstOrNull()
            if (selected == null) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Open a PDF to read, zoom & search text", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { singlePdfLauncher.launch(arrayOf("application/pdf")) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(50.dp),
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Choose PDF")
                    }
                }
            } else {
                PdfViewerContent(
                    uri = selected.uri,
                    storageHelper = storageHelper,
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // File picker section
            when (toolId) {
                "pdf_merge" -> {
                    Button(
                        onClick = { multiPdfLauncher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pdf_pick_multiple"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add PDF Files (${state.selectedPdfs.size} selected)")
                    }
                    state.selectedPdfs.forEachIndexed { idx, item ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, extColors.cardBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${idx + 1}. ", style = MaterialTheme.typography.labelLarge)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(formatReadableBytes(item.sizeBytes), style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { viewModel.moveMergePdf(idx, -1) }, enabled = idx > 0) {
                                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up")
                                }
                                IconButton(onClick = { viewModel.moveMergePdf(idx, 1) }, enabled = idx < state.selectedPdfs.lastIndex) {
                                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down")
                                }
                                IconButton(onClick = { viewModel.removeMergePdf(idx) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Remove")
                                }
                            }
                        }
                    }
                }

                "pdf_from_images" -> {
                    Button(
                        onClick = {
                            multiImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pdf_pick_images"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Select Images (${state.selectedImages.size} selected)")
                    }
                    state.selectedImages.forEachIndexed { idx, uri ->
                        val info = remember(uri) { storageHelper.queryFileInfo(uri) }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, extColors.cardBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${idx + 1}. ", style = MaterialTheme.typography.labelLarge)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(info.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(formatReadableBytes(info.sizeBytes), style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { viewModel.moveImage(idx, -1) }, enabled = idx > 0) {
                                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up")
                                }
                                IconButton(onClick = { viewModel.moveImage(idx, 1) }, enabled = idx < state.selectedImages.lastIndex) {
                                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down")
                                }
                                IconButton(onClick = { viewModel.removeImage(idx) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Remove")
                                }
                            }
                        }
                    }
                }

                else -> {
                    val selected = state.selectedPdfs.firstOrNull()
                    Button(
                        onClick = { singlePdfLauncher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pdf_pick_single"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (selected == null) "Select PDF File" else "Change PDF File")
                    }
                    if (selected != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, extColors.cardBorder),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(selected.name, style = MaterialTheme.typography.titleSmall)
                                val pages = selected.pageCount?.let { "$it page(s) • " } ?: ""
                                Text(
                                    "$pages${formatReadableBytes(selected.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Tool-specific settings & execution
            when (toolId) {
                "pdf_compress" -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, extColors.cardBorder),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Compression Level", style = MaterialTheme.typography.titleSmall)
                            PdfCompressionLevel.entries.forEach { level ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(
                                        selected = state.compressionLevel == level,
                                        onClick = { viewModel.setCompressionLevel(level) },
                                    )
                                    Column {
                                        Text(level.label, style = MaterialTheme.typography.bodyMedium)
                                        Text(level.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { viewModel.runCompress() },
                        enabled = state.selectedPdfs.isNotEmpty() && !state.isProcessing,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pdf_run_compress"),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Compress PDF") }
                }

                "pdf_merge" -> {
                    Button(
                        onClick = { viewModel.runMerge() },
                        enabled = state.selectedPdfs.size >= 2 && !state.isProcessing,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pdf_run_merge"),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Merge ${state.selectedPdfs.size} PDFs") }
                }

                "pdf_split", "pdf_to_jpg", "pdf_rotate" -> {
                    OutlinedTextField(
                        value = state.pageRangeSpec,
                        onValueChange = viewModel::setPageRangeSpec,
                        label = { Text("Pages or ranges (e.g. 1, 3, 5-8)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (toolId == "pdf_rotate") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(90 to "90° CW", 180 to "180°", 270 to "90° CCW").forEach { (deg, label) ->
                                FilterChip(
                                    selected = state.rotationDegrees == deg,
                                    onClick = { viewModel.setRotationDegrees(deg) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                    Button(
                        onClick = {
                            when (toolId) {
                                "pdf_split" -> viewModel.runSplit()
                                "pdf_to_jpg" -> viewModel.runPdfToJpg()
                                "pdf_rotate" -> viewModel.runRotate()
                            }
                        },
                        enabled = state.selectedPdfs.isNotEmpty() && !state.isProcessing,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            when (toolId) {
                                "pdf_split" -> "Split Selected Pages"
                                "pdf_to_jpg" -> "Convert Pages to JPG"
                                else -> "Rotate Pages"
                            },
                        )
                    }
                }

                "pdf_from_images" -> {
                    Button(
                        onClick = { viewModel.runImagesToPdf() },
                        enabled = state.selectedImages.isNotEmpty() && !state.isProcessing,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Create PDF") }
                }

                "pdf_sign" -> {
                    PdfSignaturePanel(
                        state = state,
                        onPageChange = { idx ->
                            state.selectedPdfs.firstOrNull()?.let { viewModel.loadSignaturePreview(it.uri, idx) }
                        },
                        onPlacementChange = viewModel::setSignaturePlacement,
                        onRenderTyped = viewModel::renderTypedSignature,
                        onApplySignature = viewModel::runSign,
                    )
                }
            }

            if (state.isProcessing) {
                ProcessingProgressCard(
                    message = state.progressLabel,
                    progress = state.progress,
                    onCancel = viewModel::cancelProcessing,
                )
            }

            if (state.errorMessage != null) {
                ProcessingErrorCard(errorMessage = state.errorMessage!!)
            }

            if (state.outputFiles.isNotEmpty() && !state.isProcessing) {
                val details = buildList {
                    state.originalSizeBytes?.let { add("Original Size" to formatReadableBytes(it)) }
                    state.outputSizeBytes?.let { add("Output Size" to formatReadableBytes(it)) }
                    if (state.originalSizeBytes != null && state.outputSizeBytes != null && state.originalSizeBytes!! > 0) {
                        val saved = state.originalSizeBytes!! - state.outputSizeBytes!!
                        val pct = (saved * 100.0 / state.originalSizeBytes!!).roundToInt()
                        if (saved >= 0) {
                            add("Space Saved" to "${formatReadableBytes(saved)} ($pct%)")
                        } else {
                            add("Note" to "PDF was already compact (text/vectors preserved)")
                        }
                    }
                    add("Result" to (state.resultSummary ?: "Ready"))
                }
                ProcessingSuccessCard(
                    title = "PDF Ready",
                    details = details,
                    savedLocation = state.savedOutputs.firstOrNull()?.locationLabel,
                    onSave = viewModel::saveOutputs,
                    onShare = viewModel::shareOutputs,
                    saveLabel = if (state.savedOutputs.isEmpty()) "Save" else "Saved ✓",
                )
            }
        }
    }
}

@Composable
private fun PdfSignaturePanel(
    state: PdfToolUiState,
    onPageChange: (Int) -> Unit,
    onPlacementChange: (Float, Float, Float) -> Unit,
    onRenderTyped: (String) -> Bitmap,
    onApplySignature: (Bitmap) -> Unit,
) {
    val extColors = LocalOmniKitColors.current
    var useTyped by remember { mutableStateOf(false) }
    var typedName by remember { mutableStateOf("") }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasWidthPx by remember { mutableStateOf(600f) }
    var canvasHeightPx by remember { mutableStateOf(240f) }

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
                "Visual signature only — places an image signature onto the page, not a cryptographic digital certificate.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !useTyped, onClick = { useTyped = false }, label = { Text("Draw Signature") })
        FilterChip(selected = useTyped, onClick = { useTyped = true }, label = { Text("Type Signature") })
    }

    if (useTyped) {
        OutlinedTextField(
            value = typedName,
            onValueChange = { typedName = it },
            label = { Text("Type your name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, extColors.cardBorder),
        ) {
            Column {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .pointerInput(Unit) {
                            canvasWidthPx = size.width.toFloat().coerceAtLeast(1f)
                            canvasHeightPx = size.height.toFloat().coerceAtLeast(1f)
                            detectDragGestures(
                                onDragStart = { start -> activeStroke = listOf(start) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    activeStroke = activeStroke + change.position
                                },
                                onDragEnd = {
                                    if (activeStroke.isNotEmpty()) {
                                        strokes.add(activeStroke)
                                        activeStroke = emptyList()
                                    }
                                },
                            )
                        },
                ) {
                    val ink = Color(0xFF122A76)
                    (strokes + listOf(activeStroke)).forEach { pts ->
                        if (pts.size >= 2) {
                            val p = ComposePath().apply {
                                moveTo(pts.first().x, pts.first().y)
                                pts.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(p, color = ink, style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { strokes.clear(); activeStroke = emptyList() }) {
                        Text("Clear pad")
                    }
                }
            }
        }
    }

    val totalPages = state.selectedPdfs.firstOrNull()?.pageCount ?: 1
    if (totalPages > 1) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Target Page: ${state.signaturePageIndex + 1} / $totalPages", style = MaterialTheme.typography.titleSmall)
            Row {
                OutlinedButton(
                    onClick = { onPageChange((state.signaturePageIndex - 1).coerceAtLeast(0)) },
                    enabled = state.signaturePageIndex > 0,
                ) { Text("Prev") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { onPageChange((state.signaturePageIndex + 1).coerceAtMost(totalPages - 1)) },
                    enabled = state.signaturePageIndex < totalPages - 1,
                ) { Text("Next") }
            }
        }
    }

    state.signaturePagePreview?.let { previewBmp ->
        Text("Tap on page preview to position signature:", style = MaterialTheme.typography.bodySmall)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(previewBmp.width.toFloat() / previewBmp.height.coerceAtLeast(1))
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, extColors.cardBorder, RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTapGestures { tap ->
                        onPlacementChange(
                            tap.x / size.width.toFloat(),
                            tap.y / size.height.toFloat(),
                            state.signatureNormWidth,
                        )
                    }
                },
        ) {
            Image(
                bitmap = previewBmp.asImageBitmap(),
                contentDescription = "Page preview for signature placement",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            val markerW = maxWidth * state.signatureNormWidth
            val markerH = markerW * 0.35f
            val xPx = (constraints.maxWidth * state.signatureNormX - (constraints.maxWidth * state.signatureNormWidth / 2f))
                .coerceIn(0f, (constraints.maxWidth * (1f - state.signatureNormWidth)))
            val yPx = (constraints.maxHeight * state.signatureNormY - 24f).coerceIn(0f, (constraints.maxHeight - 48f))
            Box(
                modifier = Modifier
                    .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                    .size(width = markerW, height = markerH)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("SIGN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        Text("Signature size", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = state.signatureNormWidth,
            onValueChange = { w -> onPlacementChange(state.signatureNormX, state.signatureNormY, w) },
            valueRange = 0.15f..0.60f,
        )
    }

    Button(
        onClick = {
            val bmp = if (useTyped) {
                onRenderTyped(typedName)
            } else {
                rasterizeStrokesToBitmap(strokes, canvasWidthPx, canvasHeightPx)
            }
            onApplySignature(bmp)
        },
        enabled = state.selectedPdfs.isNotEmpty() && !state.isProcessing && (useTyped || strokes.isNotEmpty()),
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(14.dp),
    ) {
        Text("Apply Visual Signature")
    }
}

private fun rasterizeStrokesToBitmap(
    strokes: List<List<Offset>>,
    sourceWidth: Float,
    sourceHeight: Float,
): Bitmap {
    val w = 640
    val h = 220
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.eraseColor(android.graphics.Color.TRANSPARENT)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(18, 42, 118)
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val sx = w / sourceWidth.coerceAtLeast(1f)
    val sy = h / sourceHeight.coerceAtLeast(1f)
    strokes.forEach { pts ->
        if (pts.size >= 2) {
            val path = Path()
            path.moveTo(pts.first().x * sx, pts.first().y * sy)
            pts.drop(1).forEach { path.lineTo(it.x * sx, it.y * sy) }
            canvas.drawPath(path, paint)
        }
    }
    return bmp
}
