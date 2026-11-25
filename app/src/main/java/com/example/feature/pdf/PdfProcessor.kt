package com.example.feature.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.core.storage.StorageHelper
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PdfCompressionLevel(val label: String, val jpegQuality: Int, val maxImageDim: Int, val description: String) {
    LOW("Low", 85, 1800, "Minimal quality loss, preserves crisp images & text"),
    BALANCED("Balanced", 68, 1350, "Recommended balance of size & readability"),
    HIGH("High", 48, 960, "Maximum reduction for upload limits"),
}

data class PdfCompressionResult(
    val outputFile: File,
    val originalSizeBytes: Long,
    val compressedSizeBytes: Long,
    val pageCount: Int,
)

class PdfProcessor(
    private val context: Context,
    private val storageHelper: StorageHelper,
) {

    suspend fun getPageCount(uri: Uri): Int = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            PDDocument.load(stream).use { doc -> doc.numberOfPages }
        } ?: throw IllegalStateException("Could not open PDF")
    }

    suspend fun renderPagePreview(uri: Uri, pageIndex: Int, targetWidth: Int = 900): Bitmap =
        withContext(Dispatchers.IO) {
            val temp = storageHelper.copyUriToTempFile(uri, "pdf_prev_", ".pdf")
            try {
                ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val safeIdx = pageIndex.coerceIn(0, max(0, renderer.pageCount - 1))
                        renderer.openPage(safeIdx).use { page ->
                            val ratio = targetWidth.toFloat() / max(1, page.width)
                            val w = max(1, targetWidth)
                            val h = max(1, (page.height * ratio).roundToInt())
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        }
                    }
                }
            } finally {
                temp.delete()
            }
        }

    suspend fun compressPdf(
        uri: Uri,
        originalSizeBytes: Long,
        level: PdfCompressionLevel,
        onProgress: (Float) -> Unit,
    ): PdfCompressionResult = withContext(Dispatchers.IO) {
        val outFile = storageHelper.createTempFile("compressed_", ".pdf")
        val pageCount: Int
        context.contentResolver.openInputStream(uri)?.use { stream ->
            PDDocument.load(stream).use { doc ->
                pageCount = doc.numberOfPages
                if (pageCount == 0) error("PDF has no pages")
                val seenObjects = HashSet<String>()
                for (i in 0 until pageCount) {
                    coroutineContext.ensureActive()
                    val page = doc.getPage(i)
                    val resources = page.resources
                    if (resources != null) {
                        for (name in resources.xObjectNames) {
                            coroutineContext.ensureActive()
                            val xObj = runCatching { resources.getXObject(name) }.getOrNull()
                            if (xObj is PDImageXObject) {
                                val key = "${i}_${name.name}"
                                if (seenObjects.add(key)) {
                                    recompressImageXObject(doc, resources, name, xObj, level)
                                }
                            }
                        }
                    }
                    onProgress((i + 1).toFloat() / pageCount * 0.9f)
                }
                doc.save(outFile)
            }
        } ?: throw IllegalStateException("Unable to read selected PDF")
        onProgress(1f)
        PdfCompressionResult(
            outputFile = outFile,
            originalSizeBytes = originalSizeBytes,
            compressedSizeBytes = outFile.length(),
            pageCount = pageCount,
        )
    }

    private fun recompressImageXObject(
        doc: PDDocument,
        resources: com.tom_roush.pdfbox.pdmodel.PDResources,
        name: COSName,
        imageXObject: PDImageXObject,
        level: PdfCompressionLevel,
    ) {
        runCatching {
            // Skip tiny icons or masks so vector/UI logos remain sharp
            if (imageXObject.width < 120 || imageXObject.height < 120 || imageXObject.isStencil) return
            val src = imageXObject.image ?: return
            val maxDim = level.maxImageDim
            val scale = min(1f, min(maxDim.toFloat() / src.width, maxDim.toFloat() / src.height))
            val scaled = if (scale < 0.99f) {
                Bitmap.createScaledBitmap(
                    src,
                    max(1, (src.width * scale).roundToInt()),
                    max(1, (src.height * scale).roundToInt()),
                    true,
                )
            } else {
                src
            }
            val compressedBytes = ByteArrayOutputStream().use { baos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, level.jpegQuality, baos)
                baos.toByteArray()
            }
            if (scaled !== src) scaled.recycle()
            val replacement = JPEGFactory.createFromStream(doc, ByteArrayInputStream(compressedBytes))
            resources.put(name, replacement)
        }
    }

    suspend fun mergePdfs(
        uris: List<Uri>,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (uris.size < 2) error("Select at least 2 PDF files to merge")
        val outFile = storageHelper.createTempFile("merged_", ".pdf")
        val sourceDocs = mutableListOf<PDDocument>()
        try {
            PDDocument().use { targetDoc ->
                uris.forEachIndexed { idx, uri ->
                    coroutineContext.ensureActive()
                    val doc = context.contentResolver.openInputStream(uri)?.use { PDDocument.load(it) }
                        ?: throw IllegalStateException("Could not read PDF #${idx + 1}")
                    sourceDocs.add(doc)
                    for (p in 0 until doc.numberOfPages) {
                        targetDoc.importPage(doc.getPage(p))
                    }
                    onProgress((idx + 1).toFloat() / uris.size * 0.9f)
                }
                targetDoc.save(outFile)
            }
        } finally {
            sourceDocs.forEach { runCatching { it.close() } }
        }
        onProgress(1f)
        outFile
    }

    suspend fun splitPdf(
        uri: Uri,
        rangeSpec: String,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val outFile = storageHelper.createTempFile("split_", ".pdf")
        context.contentResolver.openInputStream(uri)?.use { stream ->
            PDDocument.load(stream).use { source ->
                val indices = parsePageRanges(rangeSpec, source.numberOfPages)
                if (indices.isEmpty()) error("No valid pages matched \"$rangeSpec\" (1–${source.numberOfPages})")
                PDDocument().use { target ->
                    indices.forEachIndexed { idx, zeroBased ->
                        coroutineContext.ensureActive()
                        target.importPage(source.getPage(zeroBased))
                        onProgress((idx + 1).toFloat() / indices.size * 0.9f)
                    }
                    target.save(outFile)
                }
            }
        } ?: throw IllegalStateException("Could not open PDF")
        onProgress(1f)
        outFile
    }

    suspend fun imagesToPdf(
        imageUris: List<Uri>,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (imageUris.isEmpty()) error("Select at least one image")
        val outFile = storageHelper.createTempFile("images_", ".pdf")
        PDDocument().use { doc ->
            imageUris.forEachIndexed { idx, uri ->
                coroutineContext.ensureActive()
                val bmp = decodeBoundedBitmap(uri, maxDim = 2000)
                    ?: throw IllegalStateException("Failed to decode image #${idx + 1}")
                try {
                    val pageWidth = PDRectangle.A4.width
                    val pageHeight = PDRectangle.A4.height
                    val page = PDPage(PDRectangle.A4)
                    doc.addPage(page)

                    val pdImage = if (bmp.hasAlpha()) {
                        LosslessFactory.createFromImage(doc, bmp)
                    } else {
                        val baos = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                        JPEGFactory.createFromStream(doc, ByteArrayInputStream(baos.toByteArray()))
                    }

                    val margin = 24f
                    val availW = pageWidth - margin * 2
                    val availH = pageHeight - margin * 2
                    val scale = min(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val drawX = (pageWidth - drawW) / 2f
                    val drawY = (pageHeight - drawH) / 2f

                    PDPageContentStream(doc, page).use { cs ->
                        cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                    }
                } finally {
                    bmp.recycle()
                }
                onProgress((idx + 1).toFloat() / imageUris.size * 0.9f)
            }
            doc.save(outFile)
        }
        onProgress(1f)
        outFile
    }

    suspend fun pdfToJpg(
        uri: Uri,
        rangeSpec: String,
        onProgress: (Float) -> Unit,
    ): List<File> = withContext(Dispatchers.IO) {
        val tempPdf = storageHelper.copyUriToTempFile(uri, "p2j_", ".pdf")
        val outputFiles = mutableListOf<File>()
        try {
            ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount
                    val indices = if (rangeSpec.isBlank()) (0 until count).toList() else parsePageRanges(rangeSpec, count)
                    if (indices.isEmpty()) error("No valid pages in range (1–$count)")
                    indices.forEachIndexed { idx, pageIdx ->
                        coroutineContext.ensureActive()
                        renderer.openPage(pageIdx).use { page ->
                            val targetW = min(2000, max(1200, page.width * 2))
                            val ratio = targetW.toFloat() / max(1, page.width)
                            val targetH = max(1, (page.height * ratio).roundToInt())
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val jpgFile = storageHelper.createTempFile("page_${pageIdx + 1}_", ".jpg")
                            jpgFile.outputStream().use { out ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                            }
                            bmp.recycle()
                            outputFiles.add(jpgFile)
                        }
                        onProgress((idx + 1).toFloat() / indices.size)
                    }
                }
            }
        } finally {
            tempPdf.delete()
        }
        outputFiles
    }

    suspend fun rotatePdf(
        uri: Uri,
        degrees: Int,
        rangeSpec: String,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val outFile = storageHelper.createTempFile("rotated_", ".pdf")
        context.contentResolver.openInputStream(uri)?.use { stream ->
            PDDocument.load(stream).use { doc ->
                val count = doc.numberOfPages
                val indices = if (rangeSpec.isBlank()) (0 until count).toList() else parsePageRanges(rangeSpec, count)
                if (indices.isEmpty()) error("No valid pages in range (1–$count)")
                indices.forEachIndexed { idx, pageIdx ->
                    coroutineContext.ensureActive()
                    val page = doc.getPage(pageIdx)
                    page.rotation = ((page.rotation + degrees) % 360 + 360) % 360
                    onProgress((idx + 1).toFloat() / indices.size * 0.9f)
                }
                doc.save(outFile)
            }
        } ?: throw IllegalStateException("Could not open PDF")
        onProgress(1f)
        outFile
    }

    suspend fun applyVisualSignature(
        uri: Uri,
        pageIndex: Int,
        signatureBitmap: Bitmap,
        normalizedX: Float,
        normalizedY: Float,
        normalizedWidth: Float,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val outFile = storageHelper.createTempFile("signed_", ".pdf")
        onProgress(0.25f)
        context.contentResolver.openInputStream(uri)?.use { stream ->
            PDDocument.load(stream).use { doc ->
                val safeIdx = pageIndex.coerceIn(0, max(0, doc.numberOfPages - 1))
                val page = doc.getPage(safeIdx)
                val cropBox = page.cropBox ?: page.mediaBox
                val pdSig = LosslessFactory.createFromImage(doc, signatureBitmap)
                val drawW = (cropBox.width * normalizedWidth.coerceIn(0.12f, 0.7f))
                val aspect = signatureBitmap.height.toFloat() / max(1, signatureBitmap.width)
                val drawH = drawW * aspect
                // PDF Y coordinate originates at bottom-left, UI normalizedY originates at top-left
                val drawX = cropBox.lowerLeftX + (cropBox.width - drawW) * normalizedX.coerceIn(0f, 1f)
                val topY = cropBox.upperRightY - (cropBox.height - drawH) * normalizedY.coerceIn(0f, 1f)
                val drawY = topY - drawH

                onProgress(0.65f)
                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true,
                ).use { cs ->
                    cs.drawImage(pdSig, drawX, drawY, drawW, drawH)
                }
                doc.save(outFile)
            }
        } ?: throw IllegalStateException("Could not open PDF")
        onProgress(1f)
        outFile
    }

    fun renderTypedSignatureBitmap(text: String, inkColor: Int = Color.rgb(18, 42, 118)): Bitmap {
        val clean = text.trim().ifEmpty { "Signature" }
        val bmp = Bitmap.createBitmap(640, 200, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 72f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            textAlign = Paint.Align.CENTER
        }
        val baseline = (bmp.height / 2f) - ((paint.descent() + paint.ascent()) / 2f)
        canvas.drawText(clean, bmp.width / 2f, baseline, paint)
        return bmp
    }

    private fun decodeBoundedBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        }
    }

    companion object {
        /** Parses "1, 3, 5-7" into sorted distinct 0-based page indices within [0, totalPages). */
        fun parsePageRanges(spec: String, totalPages: Int): List<Int> {
            if (totalPages <= 0 || spec.isBlank()) return emptyList()
            val result = LinkedHashSet<Int>()
            spec.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
                if (part.contains('-')) {
                    val bounds = part.split('-').map { it.trim().toIntOrNull() }
                    if (bounds.size == 2 && bounds[0] != null && bounds[1] != null) {
                        val start = min(bounds[0]!!, bounds[1]!!).coerceIn(1, totalPages)
                        val end = max(bounds[0]!!, bounds[1]!!).coerceIn(1, totalPages)
                        for (p in start..end) result.add(p - 1)
                    }
                } else {
                    val page = part.toIntOrNull()
                    if (page != null && page in 1..totalPages) {
                        result.add(page - 1)
                    }
                }
            }
            return result.toList()
        }
    }
}
