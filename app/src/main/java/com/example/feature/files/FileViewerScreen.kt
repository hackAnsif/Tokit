package com.example.feature.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.storage.StorageHelper
import com.example.ui.theme.LocalOmniKitColors
import com.example.ui.theme.MonoFontFamily
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.max

enum class ViewerKind { PDF, IMAGE, TEXT, CSV, VIDEO, AUDIO, UNSUPPORTED }

fun resolveViewerKind(name: String, mimeType: String): ViewerKind {
    val lower = name.lowercase()
    val mime = mimeType.lowercase()
    return when {
        mime == "application/pdf" || lower.endsWith(".pdf") -> ViewerKind.PDF
        mime.startsWith("image/") && !mime.contains("svg") ||
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
            lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".bmp") -> ViewerKind.IMAGE
        mime == "text/csv" || lower.endsWith(".csv") -> ViewerKind.CSV
        mime.startsWith("text/") || lower.endsWith(".txt") || lower.endsWith(".log") -> ViewerKind.TEXT
        mime == "video/mp4" || lower.endsWith(".mp4") -> ViewerKind.VIDEO
        mime.startsWith("audio/") || lower.endsWith(".mp3") || lower.endsWith(".wav") ||
            lower.endsWith(".m4a") || lower.endsWith(".ogg") || lower.endsWith(".aac") -> ViewerKind.AUDIO
        else -> ViewerKind.UNSUPPORTED
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileViewerScreen(
    uri: Uri,
    displayName: String,
    mimeType: String,
    storageHelper: StorageHelper,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val kind = remember(displayName, mimeType) { resolveViewerKind(displayName, mimeType) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = displayName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("viewer_back"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { storageHelper.shareUri(uri, mimeType, "Share $displayName") },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("viewer_share"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (kind) {
                ViewerKind.PDF -> PdfViewerContent(uri = uri, storageHelper = storageHelper)
                ViewerKind.IMAGE -> ImageViewerContent(uri = uri)
                ViewerKind.TEXT -> TextViewerContent(uri = uri, isCsv = false)
                ViewerKind.CSV -> TextViewerContent(uri = uri, isCsv = true)
                ViewerKind.VIDEO -> VideoViewerContent(uri = uri)
                ViewerKind.AUDIO -> AudioViewerContent(uri = uri, title = displayName)
                ViewerKind.UNSUPPORTED -> UnsupportedViewerContent(
                    displayName = displayName,
                    mimeType = mimeType,
                    onOpenExternal = { storageHelper.openWithExternalApp(uri, mimeType) },
                )
            }
        }
    }
}

@Composable
fun PdfViewerContent(
    uri: Uri,
    storageHelper: StorageHelper,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pageCount by remember { mutableIntStateOf(0) }
    var currentPage by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var thumbnails by remember { mutableStateOf<List<Bitmap?>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var matchingPages by remember { mutableStateOf<List<Int>>(emptyList()) }
    var searchInProgress by remember { mutableStateOf(false) }
    var pfdState by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var rendererState by remember { mutableStateOf<PdfRenderer?>(null) }

    DisposableEffect(uri) {
        onDispose {
            runCatching { rendererState?.close() }
            runCatching { pfdState?.close() }
        }
    }

    LaunchedEffect(uri) {
        loading = true
        errorMsg = null
        withContext(Dispatchers.IO) {
            runCatching {
                val temp = storageHelper.copyUriToTempFile(uri, "viewer_", ".pdf")
                val pfd = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                pfdState = pfd
                rendererState = renderer
                val count = renderer.pageCount
                if (count <= 0) error("PDF contains 0 pages")
                val firstBmp = renderPdfPage(renderer, 0, targetWidth = 1400)
                val thumbs = (0 until minOf(count, 24)).map { idx ->
                    renderPdfPage(renderer, idx, targetWidth = 140)
                }
                withContext(Dispatchers.Main) {
                    pageCount = count
                    currentPage = 0
                    pageBitmap = firstBmp
                    thumbnails = thumbs
                    loading = false
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    errorMsg = err.message ?: "Unable to open PDF (file may be corrupted or encrypted)."
                    loading = false
                }
            }
        }
    }

    fun selectPage(index: Int) {
        val renderer = rendererState ?: return
        if (index !in 0 until pageCount) return
        currentPage = index
        scale = 1f
        offset = Offset.Zero
        scope.launch(Dispatchers.IO) {
            val bmp = runCatching { renderPdfPage(renderer, index, targetWidth = 1400) }.getOrNull()
            withContext(Dispatchers.Main) {
                if (bmp != null) pageBitmap = bmp
            }
        }
    }

    if (loading) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (errorMsg != null) {
        UnsupportedViewerContent(
            displayName = "PDF Error",
            mimeType = errorMsg!!,
            onOpenExternal = { storageHelper.openWithExternalApp(uri, "application/pdf") },
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Toolbar: Page Nav, Zoom, Text Search
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { selectPage(currentPage - 1) },
                            enabled = currentPage > 0,
                        ) {
                            Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous page")
                        }
                        Text(
                            text = "Page ${currentPage + 1} / $pageCount",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        IconButton(
                            onClick = { selectPage(currentPage + 1) },
                            enabled = currentPage < pageCount - 1,
                        ) {
                            Icon(Icons.Filled.ChevronRight, contentDescription = "Next page")
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { scale = (scale - 0.5f).coerceAtLeast(1f); if (scale == 1f) offset = Offset.Zero }) {
                            Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out")
                        }
                        Text("${(scale * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                        IconButton(onClick = { scale = (scale + 0.5f).coerceAtMost(4f) }) {
                            Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in")
                        }
                        IconButton(onClick = { showSearch = !showSearch }) {
                            Icon(Icons.Filled.Search, contentDescription = "Search text in PDF")
                        }
                    }
                }

                if (showSearch) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search selectable text…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = ""; matchingPages = emptyList() }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear")
                                    }
                                }
                            },
                        )
                        Button(
                            enabled = searchQuery.isNotBlank() && !searchInProgress,
                            onClick = {
                                searchInProgress = true
                                scope.launch(Dispatchers.IO) {
                                    val hits = mutableListOf<Int>()
                                    runCatching {
                                        context.contentResolver.openInputStream(uri)?.use { stream ->
                                            PDDocument.load(stream).use { doc ->
                                                val stripper = PDFTextStripper()
                                                val q = searchQuery.trim().lowercase()
                                                for (p in 1..doc.numberOfPages) {
                                                    stripper.startPage = p
                                                    stripper.endPage = p
                                                    val text = stripper.getText(doc).lowercase()
                                                    if (text.contains(q)) hits.add(p - 1)
                                                }
                                            }
                                        }
                                    }
                                    withContext(Dispatchers.Main) {
                                        matchingPages = hits
                                        searchInProgress = false
                                        if (hits.isNotEmpty()) selectPage(hits.first())
                                    }
                                }
                            },
                        ) {
                            Text(if (searchInProgress) "…" else "Find")
                        }
                    }
                    if (matchingPages.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            itemsIndexed(matchingPages) { _, pageIdx ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (pageIdx == currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.clickable { selectPage(pageIdx) },
                                ) {
                                    Text(
                                        text = "p.${pageIdx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (pageIdx == currentPage) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Main Zoomable Page Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        offset = if (nextScale > 1f) offset + pan else Offset.Zero
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            pageBitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "PDF page ${currentPage + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y,
                        ),
                )
            }
        }

        // Page Thumbnails Strip
        if (thumbnails.size > 1) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(thumbnails) { index, thumb ->
                    val selected = index == currentPage
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable { selectPage(index) }
                            .padding(4.dp),
                    ) {
                        if (thumb != null) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = "Thumbnail ${index + 1}",
                                modifier = Modifier.size(width = 44.dp, height = 58.dp),
                                contentScale = ContentScale.Fit,
                            )
                        }
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun renderPdfPage(renderer: PdfRenderer, index: Int, targetWidth: Int): Bitmap {
    renderer.openPage(index).use { page ->
        val ratio = targetWidth.toFloat() / max(1, page.width)
        val w = max(1, targetWidth)
        val h = max(1, (page.height * ratio).toInt())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bitmap
    }
}

@Composable
private fun ImageViewerContent(uri: Uri) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(uri) {
        withContext(Dispatchers.IO) {
            runCatching {
                val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, optsBounds)
                }
                val sample = calculateSampleSize(optsBounds.outWidth, optsBounds.outHeight, 2048, 2048)
                val optsDecode = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, optsDecode)
                } ?: error("Could not decode image")
                withContext(Dispatchers.Main) { bitmap = decoded }
            }.onFailure {
                withContext(Dispatchers.Main) { error = it.message ?: "Corrupted or unsupported image" }
            }
        }
    }

    when {
        error != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
        }
        bitmap == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        else -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.05f))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val next = (scale * zoom).coerceIn(1f, 5f)
                        scale = next
                        offset = if (next > 1f) offset + pan else Offset.Zero
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Image preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
            )
        }
    }
}

private fun calculateSampleSize(w: Int, h: Int, reqW: Int, reqH: Int): Int {
    var inSample = 1
    if (h > reqH || w > reqW) {
        val halfH = h / 2
        val halfW = w / 2
        while (halfH / inSample >= reqH && halfW / inSample >= reqW) {
            inSample *= 2
        }
    }
    return max(1, inSample)
}

@Composable
private fun TextViewerContent(uri: Uri, isCsv: Boolean) {
    val context = LocalContext.current
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var truncated by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(uri) {
        withContext(Dispatchers.IO) {
            runCatching {
                val readLines = mutableListOf<String>()
                var totalChars = 0
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            readLines.add(line)
                            totalChars += line.length
                            if (readLines.size >= 2500 || totalChars > 350_000) {
                                truncated = true
                                break
                            }
                        }
                    }
                } ?: error("Cannot read file")
                withContext(Dispatchers.Main) {
                    lines = readLines
                    loading = false
                }
            }.onFailure {
                withContext(Dispatchers.Main) {
                    error = it.message ?: "Unable to read text"
                    loading = false
                }
            }
        }
    }

    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (error != null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        if (truncated) {
            Text(
                text = "Preview capped at 2,500 lines to keep memory usage low.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        if (isCsv) {
            val hScroll = rememberScrollState()
            val extColors = LocalOmniKitColors.current
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(hScroll),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(lines) { rowIdx, line ->
                    val cols = parseCsvRow(line)
                    Row(
                        modifier = Modifier
                            .background(
                                if (rowIdx == 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else if (rowIdx % 2 == 0) MaterialTheme.colorScheme.surface
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            )
                            .border(0.5.dp, extColors.cardBorder),
                    ) {
                        cols.forEach { cell ->
                            Text(
                                text = cell,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (rowIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                modifier = Modifier
                                    .width(132.dp)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        } else {
            val scroll = rememberScrollState()
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, LocalOmniKitColors.current.cardBorder),
            ) {
                Text(
                    text = lines.joinToString("\n"),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(14.dp),
                )
            }
        }
    }
}

private fun parseCsvRow(line: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    for (ch in line) {
        when {
            ch == '"' -> inQuotes = !inQuotes
            ch == ',' && !inQuotes -> {
                result.add(current.toString().trim())
                current.clear()
            }
            else -> current.append(ch)
        }
    }
    result.add(current.toString().trim())
    return result
}

@Composable
private fun VideoViewerContent(uri: Uri) {
    var error by remember { mutableStateOf<String?>(null) }
    if (error != null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
        }
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    val controller = MediaController(ctx)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                    setVideoURI(uri)
                    setOnPreparedListener { mp ->
                        mp.isLooping = false
                        start()
                    }
                    setOnErrorListener { _, _, _ ->
                        error = "Unable to play this video format."
                        true
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun AudioViewerContent(uri: Uri, title: String) {
    val context = LocalContext.current
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var durationMs by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    DisposableEffect(uri) {
        val mp = MediaPlayer()
        runCatching {
            mp.setDataSource(context, uri)
            mp.prepare()
            durationMs = mp.duration.coerceAtLeast(1)
            mp.setOnCompletionListener { isPlaying = false }
            player = mp
        }.onFailure {
            error = it.message ?: "Unable to play this audio file."
            mp.release()
        }
        onDispose {
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
    }

    LaunchedEffect(isPlaying, player) {
        while (isPlaying && player != null) {
            positionMs = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
            delay(250L)
        }
    }

    if (error != null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(error!!, color = MaterialTheme.colorScheme.error)
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.size(96.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.AudioFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(20.dp))
        Slider(
            value = positionMs.toFloat().coerceIn(0f, max(1, durationMs).toFloat()),
            onValueChange = { pos ->
                positionMs = pos.toInt()
                runCatching { player?.seekTo(positionMs) }
            },
            valueRange = 0f..max(1, durationMs).toFloat(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(formatDuration(positionMs), style = MaterialTheme.typography.labelSmall)
            Text(formatDuration(durationMs), style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val mp = player ?: return@Button
                if (mp.isPlaying) {
                    mp.pause()
                    isPlaying = false
                } else {
                    mp.start()
                    isPlaying = true
                }
            },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.height(52.dp),
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
            )
            Spacer(Modifier.width(8.dp))
            Text(if (isPlaying) "Pause" else "Play")
        }
    }
}

private fun formatDuration(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%d:%02d".format(min, sec)
}

@Composable
private fun UnsupportedViewerContent(
    displayName: String,
    mimeType: String,
    onOpenExternal: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Unsupported or unreadable format",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "$displayName ($mimeType)\nOMNIKIT opens PDF, JPG, PNG, WebP, BMP, TXT, CSV, MP4, and common Android audio formats.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = onOpenExternal, shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Open with another app")
        }
    }
}
