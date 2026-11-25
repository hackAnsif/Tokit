package com.example.feature.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.PointF
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ui.components.ProcessingErrorCard
import com.example.core.ui.components.ProcessingProgressCard
import com.example.core.ui.components.ProcessingSuccessCard
import com.example.core.ui.components.formatReadableBytes
import com.example.ui.theme.LocalOmniKitColors
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentScannerScreen(
    viewModel: ScannerViewModel,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    val galleryImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.onImportedUri(uri) }

    BackHandler {
        when (state.stage) {
            ScannerStage.EDIT_PAGE -> if (state.pages.isNotEmpty()) viewModel.openDeckPreview() else onBack()
            ScannerStage.DECK_PREVIEW -> onBack()
            ScannerStage.CAPTURE -> if (state.pages.isNotEmpty()) viewModel.openDeckPreview() else onBack()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (state.stage) {
                            ScannerStage.CAPTURE -> "Scan Document"
                            ScannerStage.EDIT_PAGE -> "Crop & Filter Page"
                            ScannerStage.DECK_PREVIEW -> "Scanned Pages (${state.pages.size})"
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
                    if (state.stage == ScannerStage.CAPTURE && state.pages.isNotEmpty()) {
                        TextButton(onClick = viewModel::openDeckPreview) {
                            Text("Deck (${state.pages.size})")
                        }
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (state.stage) {
                ScannerStage.CAPTURE -> {
                    ScannerCaptureView(
                        hasCameraPermission = hasCameraPermission,
                        onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                        onImportPhoto = {
                            galleryImportLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onCreateCaptureFile = viewModel::createTempCaptureFile,
                        onCapturedFile = viewModel::onCapturedFile,
                    )
                }

                ScannerStage.EDIT_PAGE -> {
                    ScannerEditPageView(
                        state = state,
                        onQuadChange = viewModel::updateActiveQuad,
                        onRotate = viewModel::rotateActivePage,
                        onSelectFilter = viewModel::setActiveFilter,
                        onConfirm = viewModel::commitActivePage,
                    )
                }

                ScannerStage.DECK_PREVIEW -> {
                    ScannerDeckPreview(
                        state = state,
                        onAddPage = viewModel::openCaptureForNextPage,
                        onEditPage = viewModel::editExistingPage,
                        onMovePage = viewModel::movePage,
                        onDeletePage = viewModel::deletePage,
                        onExportPdf = viewModel::exportPdf,
                        onExportJpgs = viewModel::exportJpgs,
                        onSave = viewModel::saveExports,
                        onShare = viewModel::shareExports,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScannerCaptureView(
    hasCameraPermission: Boolean,
    onRequestPermission: () -> Unit,
    onImportPhoto: () -> Unit,
    onCreateCaptureFile: () -> java.io.File,
    onCapturedFile: (java.io.File) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var captureError by remember { mutableStateOf<String?>(null) }

    if (!hasCameraPermission) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Filled.CameraAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text("Camera permission needed to scan documents", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "Grant camera access to capture paper pages, or import an existing document photo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onRequestPermission,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp).testTag("scanner_grant_camera"),
            ) {
                Text("Allow Camera")
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onImportPhoto,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Import from Gallery")
            }
        }
        return
    }

    val previewView = remember { PreviewView(context) }

    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .build()
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                imageCapture = capture
            }.onFailure { err ->
                captureError = err.message ?: "Camera unavailable"
            }
        }, executor)

        onDispose {
            runCatching { future.get().unbindAll() }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize(),
        )

        captureError?.let { err ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.TopCenter).padding(16.dp),
            ) {
                Text(err, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onImportPhoto,
                colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Import photo")
                Spacer(Modifier.width(6.dp))
                Text("Gallery")
            }

            FloatingActionButton(
                onClick = {
                    val cap = imageCapture ?: return@FloatingActionButton
                    val outFile = onCreateCaptureFile()
                    val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
                    cap.takePicture(
                        outputOptions,
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                onCapturedFile(outFile)
                            }

                            override fun onError(exception: ImageCaptureException) {
                                captureError = exception.message ?: "Capture failed"
                            }
                        },
                    )
                },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                modifier = Modifier.size(68.dp).testTag("scanner_shutter"),
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = "Capture page", modifier = Modifier.size(30.dp))
            }

            Spacer(Modifier.width(84.dp))
        }
    }
}

@Composable
private fun ScannerEditPageView(
    state: ScannerUiState,
    onQuadChange: (NormalizedQuad) -> Unit,
    onRotate: () -> Unit,
    onSelectFilter: (ScanFilterMode) -> Unit,
    onConfirm: () -> Unit,
) {
    val bmp = state.activeEditBitmap ?: return
    var activeHandle by remember { mutableIntStateOf(-1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Drag corners to refine document edges",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1))
                    .fillMaxSize(),
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Captured page",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.activeEditQuad) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val pts = listOf(
                                        state.activeEditQuad.topLeft,
                                        state.activeEditQuad.topRight,
                                        state.activeEditQuad.bottomRight,
                                        state.activeEditQuad.bottomLeft,
                                    )
                                    activeHandle = pts.indices.minByOrNull { idx ->
                                        hypot((pts[idx].x * w - start.x).toDouble(), (pts[idx].y * h - start.y).toDouble())
                                    } ?: -1
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val nx = (change.position.x / w).coerceIn(0.02f, 0.98f)
                                    val ny = (change.position.y / h).coerceIn(0.02f, 0.98f)
                                    val q = state.activeEditQuad
                                    val updated = when (activeHandle) {
                                        0 -> q.copy(topLeft = PointF(nx, ny))
                                        1 -> q.copy(topRight = PointF(nx, ny))
                                        2 -> q.copy(bottomRight = PointF(nx, ny))
                                        3 -> q.copy(bottomLeft = PointF(nx, ny))
                                        else -> q
                                    }
                                    onQuadChange(updated)
                                },
                                onDragEnd = { activeHandle = -1 },
                            )
                        },
                ) {
                    val q = state.activeEditQuad
                    val p0 = Offset(q.topLeft.x * size.width, q.topLeft.y * size.height)
                    val p1 = Offset(q.topRight.x * size.width, q.topRight.y * size.height)
                    val p2 = Offset(q.bottomRight.x * size.width, q.bottomRight.y * size.height)
                    val p3 = Offset(q.bottomLeft.x * size.width, q.bottomLeft.y * size.height)

                    val path = Path().apply {
                        moveTo(p0.x, p0.y)
                        lineTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                        lineTo(p3.x, p3.y)
                        close()
                    }
                    drawPath(path, color = Color(0xFF38BDF8), style = Stroke(width = 5f))
                    listOf(p0, p1, p2, p3).forEach { corner ->
                        drawCircle(color = Color(0xFF2563EB), radius = 22f, center = corner)
                        drawCircle(color = Color.White, radius = 12f, center = corner)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScanFilterMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.activeEditFilter == mode,
                    onClick = { onSelectFilter(mode) },
                    label = { Text(mode.label) },
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onRotate) {
                Icon(Icons.Filled.RotateRight, contentDescription = "Rotate 90°")
            }
        }

        if (state.isProcessing) {
            ProcessingProgressCard(message = "Applying perspective correction…", progress = null)
        }

        Button(
            onClick = onConfirm,
            enabled = !state.isProcessing,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.Check, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Apply Crop & Filter (${state.activeEditRotation}°)")
        }
    }
}

@Composable
private fun ScannerDeckPreview(
    state: ScannerUiState,
    onAddPage: () -> Unit,
    onEditPage: (Int) -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onDeletePage: (Int) -> Unit,
    onExportPdf: () -> Unit,
    onExportJpgs: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    val extColors = LocalOmniKitColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(state.pages, key = { _, p -> p.id }) { idx, page ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extColors.cardBorder),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        bitmap = page.processedBitmap.asImageBitmap(),
                        contentDescription = "Scanned page ${idx + 1}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 72.dp, height = 94.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Page ${idx + 1}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${page.filterMode.label} • ${page.processedBitmap.width}×${page.processedBitmap.height}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onEditPage(idx) }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit page")
                    }
                    IconButton(onClick = { onMovePage(idx, -1) }, enabled = idx > 0) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up")
                    }
                    IconButton(onClick = { onMovePage(idx, 1) }, enabled = idx < state.pages.lastIndex) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down")
                    }
                    IconButton(onClick = { onDeletePage(idx) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete page")
                    }
                }
            }
        }

        item(key = "scanner_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onAddPage,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Another Page")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onExportPdf,
                        enabled = !state.isProcessing,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Export PDF")
                    }
                    OutlinedButton(
                        onClick = onExportJpgs,
                        enabled = !state.isProcessing,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Export JPG")
                    }
                }

                if (state.isProcessing) {
                    ProcessingProgressCard(message = "Exporting scanned pages…", progress = state.progress)
                }

                state.errorMessage?.let { err ->
                    ProcessingErrorCard(errorMessage = err)
                }

                if (state.exportedFiles.isNotEmpty() && !state.isProcessing) {
                    val totalSize = state.exportedFiles.sumOf { it.length() }
                    ProcessingSuccessCard(
                        title = "Scan Ready",
                        details = listOf(
                            "Pages" to "${state.pages.size}",
                            "Format" to if (state.exportedMimeType == "application/pdf") "PDF" else "JPG (${state.exportedFiles.size} files)",
                            "Output Size" to formatReadableBytes(totalSize),
                        ),
                        savedLocation = state.savedOutputs.firstOrNull()?.locationLabel,
                        onSave = onSave,
                        onShare = onShare,
                        saveLabel = if (state.savedOutputs.isEmpty()) "Save" else "Saved ✓",
                    )
                }
            }
        }
    }
}
