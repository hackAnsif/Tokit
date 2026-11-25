package com.example.feature.qr

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.data.repository.SettingsRepository
import com.example.core.data.repository.ToolboxRepository
import com.example.core.model.ToolCategoryId
import com.example.core.storage.SavedOutput
import com.example.core.storage.StorageHelper
import com.example.core.ui.components.ProcessingErrorCard
import com.example.ui.theme.LocalOmniKitColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QrToolScreen(
    toolId: String,
    processor: QrProcessor,
    storageHelper: StorageHelper,
    settingsRepository: SettingsRepository,
    toolboxRepository: ToolboxRepository,
    snackbarHostState: SnackbarHostState,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extColors = LocalOmniKitColors.current

    var isScanMode by remember(toolId) { mutableStateOf(toolId == "qr_scan") }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(if (isScanMode) "Scan QR Code" else "Create QR Code", style = MaterialTheme.typography.titleLarge) },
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !isScanMode,
                    onClick = { isScanMode = false },
                    label = { Text("Create QR") },
                    leadingIcon = { Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
                FilterChip(
                    selected = isScanMode,
                    onClick = { isScanMode = true },
                    label = { Text("Scan QR") },
                    leadingIcon = { Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }

            if (!isScanMode) {
                QrGeneratorSection(
                    processor = processor,
                    storageHelper = storageHelper,
                    settingsRepository = settingsRepository,
                    toolboxRepository = toolboxRepository,
                    snackbarHostState = snackbarHostState,
                    borderColor = extColors.cardBorder,
                )
            } else {
                QrScannerSection(
                    context = context,
                    processor = processor,
                    toolboxRepository = toolboxRepository,
                    snackbarHostState = snackbarHostState,
                    borderColor = extColors.cardBorder,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QrGeneratorSection(
    processor: QrProcessor,
    storageHelper: StorageHelper,
    settingsRepository: SettingsRepository,
    toolboxRepository: ToolboxRepository,
    snackbarHostState: SnackbarHostState,
    borderColor: Color,
) {
    val scope = rememberCoroutineScope()
    var contentType by remember { mutableStateOf(QrContentType.TEXT) }
    var plainText by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var wifiSsid by remember { mutableStateOf("") }
    var wifiPass by remember { mutableStateOf("") }
    var wifiSecurity by remember { mutableStateOf(WifiSecurity.WPA) }
    var contactName by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }
    var contactEmail by remember { mutableStateOf("") }
    var emailTo by remember { mutableStateOf("") }
    var emailSubject by remember { mutableStateOf("") }
    var emailBody by remember { mutableStateOf("") }

    val fgColors = listOf(
        "Black" to AndroidColor.BLACK,
        "Indigo" to AndroidColor.rgb(30, 58, 138),
        "Teal" to AndroidColor.rgb(13, 148, 136),
        "Crimson" to AndroidColor.rgb(185, 28, 28),
    )
    val bgColors = listOf(
        "White" to AndroidColor.WHITE,
        "Soft Blue" to AndroidColor.rgb(239, 246, 255),
        "Warm Cream" to AndroidColor.rgb(254, 249, 231),
    )
    var fgColor by remember { mutableIntStateOf(AndroidColor.BLACK) }
    var bgColor by remember { mutableIntStateOf(AndroidColor.WHITE) }
    var qrSizePx by remember { mutableIntStateOf(512) }

    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var savedOutput by remember { mutableStateOf<SavedOutput?>(null) }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QrContentType.entries.forEach { t ->
            FilterChip(selected = contentType == t, onClick = { contentType = t }, label = { Text(t.label) })
        }
    }

    when (contentType) {
        QrContentType.TEXT -> OutlinedTextField(
            value = plainText,
            onValueChange = { plainText = it },
            label = { Text("Plain text") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        QrContentType.URL -> OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Website URL (e.g. https://example.com)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        QrContentType.WIFI -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = wifiSsid, onValueChange = { wifiSsid = it }, label = { Text("Network name (SSID)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WifiSecurity.entries.forEach { sec ->
                    FilterChip(selected = wifiSecurity == sec, onClick = { wifiSecurity = sec }, label = { Text(sec.label) })
                }
            }
            if (wifiSecurity != WifiSecurity.NONE) {
                OutlinedTextField(value = wifiPass, onValueChange = { wifiPass = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        }
        QrContentType.CONTACT -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = contactName, onValueChange = { contactName = it }, label = { Text("Full name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = contactPhone, onValueChange = { contactPhone = it }, label = { Text("Phone number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = contactEmail, onValueChange = { contactEmail = it }, label = { Text("Email address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        QrContentType.EMAIL -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = emailTo, onValueChange = { emailTo = it }, label = { Text("Recipient email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = emailSubject, onValueChange = { emailSubject = it }, label = { Text("Subject (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = emailBody, onValueChange = { emailBody = it }, label = { Text("Message (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("QR Color", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                fgColors.forEach { (_, c) ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(if (fgColor == c) 3.dp else 1.dp, if (fgColor == c) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                            .clickable { fgColor = c },
                    )
                }
            }
            Text("Background Color", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                bgColors.forEach { (_, c) ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(if (bgColor == c) 3.dp else 1.dp, if (bgColor == c) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                            .clickable { bgColor = c },
                    )
                }
            }
            Text("Export Size", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(256, 512, 1024).forEach { sz ->
                    FilterChip(selected = qrSizePx == sz, onClick = { qrSizePx = sz }, label = { Text("${sz}px") })
                }
            }
        }
    }

    Button(
        onClick = {
            scope.launch {
                errorMsg = null
                savedOutput = null
                runCatching {
                    val payload = processor.buildPayload(
                        type = contentType,
                        plainText = plainText,
                        url = url,
                        wifiSsid = wifiSsid,
                        wifiPassword = wifiPass,
                        wifiSecurity = wifiSecurity,
                        contactName = contactName,
                        contactPhone = contactPhone,
                        contactEmail = contactEmail,
                        emailTo = emailTo,
                        emailSubject = emailSubject,
                        emailBody = emailBody,
                    )
                    processor.generateQrBitmap(payload, qrSizePx, fgColor, bgColor)
                }.onSuccess { bmp ->
                    qrBitmap = bmp
                    toolboxRepository.recordOperation(
                        toolId = "qr_create",
                        toolTitle = "Create QR Code",
                        categoryId = ToolCategoryId.QR,
                        summary = "Generated ${contentType.label} QR (${qrSizePx}px)",
                        outputName = "omnikit_qr.png",
                        outputSizeBytes = null,
                    )
                }.onFailure { err ->
                    errorMsg = err.message ?: "Unable to generate QR code"
                }
            }
        },
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("qr_generate_button"),
        shape = RoundedCornerShape(14.dp),
    ) {
        Text("Generate QR Code")
    }

    errorMsg?.let { ProcessingErrorCard(errorMessage = it) }

    qrBitmap?.let { bmp ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Generated QR code",
                    modifier = Modifier.size(220.dp).clip(RoundedCornerShape(12.dp)),
                )
                savedOutput?.let {
                    Text("Saved to ${it.locationLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                val bytes = ByteArrayOutputStream().use {
                                    bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                                    it.toByteArray()
                                }
                                val folder = settingsRepository.outputFolder.first()
                                savedOutput = storageHelper.saveBytesToUserOutput(
                                    bytes = bytes,
                                    fileName = "omnikit_qr_${System.currentTimeMillis() % 10000}.png",
                                    mimeType = "image/png",
                                    folderOption = folder,
                                )
                                snackbarHostState.showSnackbar("QR saved as PNG")
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.SaveAlt, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Save PNG")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val tmp = storageHelper.createTempFile("qr_", ".png")
                                tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                                val uri = savedOutput?.uri ?: storageHelper.getShareUriForTempFile(tmp)
                                storageHelper.shareUri(uri, "image/png", "Share QR Code")
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        }
    }
}

@Composable
private fun QrScannerSection(
    context: Context,
    processor: QrProcessor,
    toolboxRepository: ToolboxRepository,
    snackbarHostState: SnackbarHostState,
    borderColor: Color,
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var cameraActive by remember { mutableStateOf(false) }
    var decoded by remember { mutableStateOf<DecodedQrInfo?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pendingUrlToConfirm by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
        if (granted) cameraActive = true
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                errorMsg = null
                runCatching { processor.decodeFromUri(uri) }
                    .onSuccess { info ->
                        if (info == null) {
                            errorMsg = "No QR code found in the selected image."
                        } else {
                            decoded = info
                            cameraActive = false
                            toolboxRepository.recordOperation(
                                toolId = "qr_scan",
                                toolTitle = "Scan QR Code",
                                categoryId = ToolCategoryId.QR,
                                summary = "Scanned ${info.detectedKind} from image",
                            )
                        }
                    }
                    .onFailure { err -> errorMsg = err.message ?: "Failed to scan image" }
            }
        }
    }

    pendingUrlToConfirm?.let { targetUrl ->
        AlertDialog(
            onDismissRequest = { pendingUrlToConfirm = null },
            icon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Open external link?") },
            text = {
                Text("Verify you trust this destination before opening:\n\n$targetUrl")
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingUrlToConfirm = null
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    }
                }) { Text("Open Browser") }
            },
            dismissButton = {
                TextButton(onClick = { pendingUrlToConfirm = null }) { Text("Cancel") }
            },
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = {
                if (hasCameraPermission) cameraActive = !cameraActive
                else permissionLauncher.launch(Manifest.permission.CAMERA)
            },
            modifier = Modifier.weight(1f).height(48.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.CameraAlt, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(if (cameraActive) "Stop Camera" else "Camera Scan")
        }
        OutlinedButton(
            onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.weight(1f).height(48.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("From Image")
        }
    }

    if (cameraActive && hasCameraPermission) {
        val previewView = remember { PreviewView(context) }
        val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

        DisposableEffect(lifecycleOwner, cameraActive) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                runCatching {
                    val provider = future.get()
                    val preview = Preview.Builder().build().apply {
                        surfaceProvider = previewView.surfaceProvider
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                        try {
                            val plane = imageProxy.planes[0]
                            val buffer = plane.buffer
                            val width = imageProxy.width
                            val height = imageProxy.height
                            val rowStride = plane.rowStride
                            val yBytes = if (rowStride == width) {
                                ByteArray(buffer.remaining()).also { buffer.get(it) }
                            } else {
                                val packed = ByteArray(width * height)
                                val rowBuffer = ByteArray(rowStride)
                                for (row in 0 until height) {
                                    val bytesToRead = minOf(rowStride, buffer.remaining())
                                    if (bytesToRead <= 0) break
                                    buffer.get(rowBuffer, 0, bytesToRead)
                                    System.arraycopy(rowBuffer, 0, packed, row * width, minOf(width, bytesToRead))
                                }
                                packed
                            }
                            if (yBytes.size >= width * height) {
                                val res = processor.decodeFromYuvByteArray(yBytes, width, height)
                                if (res != null) {
                                    ContextCompat.getMainExecutor(context).execute {
                                        decoded = res
                                        cameraActive = false
                                        scope.launch {
                                            toolboxRepository.recordOperation(
                                                toolId = "qr_scan",
                                                toolTitle = "Scan QR Code",
                                                categoryId = ToolCategoryId.QR,
                                                summary = "Scanned ${res.detectedKind} via camera",
                                            )
                                        }
                                    }
                                }
                            }
                        } finally {
                            imageProxy.close()
                        }
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
            }, ContextCompat.getMainExecutor(context))

            onDispose {
                runCatching { future.get().unbindAll() }
                analysisExecutor.shutdown()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black),
        ) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        }
    }

    errorMsg?.let { ProcessingErrorCard(errorMessage = it) }

    decoded?.let { info ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Decoded: ${info.detectedKind}", style = MaterialTheme.typography.titleMedium)
                info.safeDetails.forEach { (k, v) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v, style = MaterialTheme.typography.labelMedium)
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ) {
                    Text(
                        text = info.rawText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("QR Content", info.rawText))
                            scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    if (info.isWebUrl) {
                        OutlinedButton(
                            onClick = { pendingUrlToConfirm = info.rawText },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Open URL")
                        }
                    }
                }
            }
        }
    }
}
