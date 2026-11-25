package com.example.feature.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.example.core.storage.StorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ScanFilterMode(val label: String) {
    COLOR("Color"),
    GRAYSCALE("Grayscale"),
    BLACK_AND_WHITE("B&W"),
}

data class NormalizedQuad(
    val topLeft: PointF = PointF(0.08f, 0.08f),
    val topRight: PointF = PointF(0.92f, 0.08f),
    val bottomRight: PointF = PointF(0.92f, 0.92f),
    val bottomLeft: PointF = PointF(0.08f, 0.92f),
)

class DocumentScanProcessor(
    private val context: Context,
    private val storageHelper: StorageHelper,
) {

    suspend fun loadOrientedBitmapFromFile(file: File, maxDim: Int = 2000): Bitmap =
        withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = BitmapFactory.decodeFile(file.absolutePath, opts)
                ?: error("Failed to decode captured image")
            val orientation = runCatching {
                ExifInterface(file.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            rotateForExif(raw, orientation)
        }

    suspend fun loadOrientedBitmapFromUri(uri: Uri, maxDim: Int = 2000): Bitmap =
        withContext(Dispatchers.IO) {
            val temp = storageHelper.copyUriToTempFile(uri, "scan_in_", ".jpg")
            try {
                loadOrientedBitmapFromFile(temp, maxDim)
            } finally {
                temp.delete()
            }
        }

    /**
     * Heuristic document boundary detection: downsamples and searches for bright paper edges
     * against a darker surround, returning a reliable fallback inset quad if contrast is uniform.
     */
    suspend fun detectDocumentQuad(src: Bitmap): NormalizedQuad = withContext(Dispatchers.Default) {
        val w = 160
        val h = max(80, (src.height * (w.toFloat() / src.width)).roundToInt())
        val small = Bitmap.createScaledBitmap(src, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        small.recycle()

        val luma = FloatArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            luma[i] = (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p))
        }

        // Measure edge gradient magnitude
        val edgeThreshold = 26f
        val candidates = ArrayList<Pair<Int, Int>>()
        for (y in 4 until h - 4) {
            for (x in 4 until w - 4) {
                val gx = abs(luma[y * w + x + 1] - luma[y * w + x - 1])
                val gy = abs(luma[(y + 1) * w + x] - luma[(y - 1) * w + x])
                if (gx + gy > edgeThreshold) {
                    candidates.add(x to y)
                }
            }
        }

        if (candidates.size < 40) {
            return@withContext NormalizedQuad()
        }

        // Find extreme points towards the 4 image corners
        var tl = candidates.first()
        var tr = candidates.first()
        var br = candidates.first()
        var bl = candidates.first()
        var minSum = Int.MAX_VALUE
        var maxSum = Int.MIN_VALUE
        var maxDiff = Int.MIN_VALUE // x - y
        var minDiff = Int.MAX_VALUE

        for (pt in candidates) {
            val sum = pt.first + pt.second
            val diff = pt.first - pt.second
            if (sum < minSum) { minSum = sum; tl = pt }
            if (sum > maxSum) { maxSum = sum; br = pt }
            if (diff > maxDiff) { maxDiff = diff; tr = pt }
            if (diff < minDiff) { minDiff = diff; bl = pt }
        }

        val quad = NormalizedQuad(
            topLeft = PointF((tl.first.toFloat() / w).coerceIn(0.03f, 0.45f), (tl.second.toFloat() / h).coerceIn(0.03f, 0.45f)),
            topRight = PointF((tr.first.toFloat() / w).coerceIn(0.55f, 0.97f), (tr.second.toFloat() / h).coerceIn(0.03f, 0.45f)),
            bottomRight = PointF((br.first.toFloat() / w).coerceIn(0.55f, 0.97f), (br.second.toFloat() / h).coerceIn(0.55f, 0.97f)),
            bottomLeft = PointF((bl.first.toFloat() / w).coerceIn(0.03f, 0.45f), (bl.second.toFloat() / h).coerceIn(0.55f, 0.97f)),
        )

        // Ensure detected box spans a meaningful area (>= 25% width & height), else use safe inset
        val topW = quad.topRight.x - quad.topLeft.x
        val leftH = quad.bottomLeft.y - quad.topLeft.y
        if (topW < 0.25f || leftH < 0.25f) NormalizedQuad() else quad
    }

    suspend fun processPage(
        src: Bitmap,
        quad: NormalizedQuad,
        rotationDegrees: Int,
        filterMode: ScanFilterMode,
    ): Bitmap = withContext(Dispatchers.Default) {
        val warped = warpPerspective(src, quad)
        val rotated = if (rotationDegrees % 360 != 0) {
            val m = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            Bitmap.createBitmap(warped, 0, 0, warped.width, warped.height, m, true).also {
                if (it !== warped) warped.recycle()
            }
        } else {
            warped
        }
        applyFilter(rotated, filterMode).also {
            if (it !== rotated) rotated.recycle()
        }
    }

    private fun warpPerspective(src: Bitmap, quad: NormalizedQuad): Bitmap {
        val w = src.width.toFloat()
        val h = src.height.toFloat()
        val tl = PointF(quad.topLeft.x * w, quad.topLeft.y * h)
        val tr = PointF(quad.topRight.x * w, quad.topRight.y * h)
        val br = PointF(quad.bottomRight.x * w, quad.bottomRight.y * h)
        val bl = PointF(quad.bottomLeft.x * w, quad.bottomLeft.y * h)

        val outW = max(
            hypot((tr.x - tl.x).toDouble(), (tr.y - tl.y).toDouble()),
            hypot((br.x - bl.x).toDouble(), (br.y - bl.y).toDouble()),
        ).roundToInt().coerceIn(200, 2200)
        val outH = max(
            hypot((bl.x - tl.x).toDouble(), (bl.y - tl.y).toDouble()),
            hypot((br.x - tr.x).toDouble(), (br.y - tr.y).toDouble()),
        ).roundToInt().coerceIn(200, 2800)

        val srcPts = floatArrayOf(tl.x, tl.y, tr.x, tr.y, br.x, br.y, bl.x, bl.y)
        val dstPts = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())
        val matrix = Matrix()
        matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)

        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, matrix, paint)
        return result
    }

    private fun applyFilter(src: Bitmap, mode: ScanFilterMode): Bitmap {
        return when (mode) {
            ScanFilterMode.COLOR -> {
                // Mild contrast & clarity boost for paper scans
                val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val contrast = 1.18f
                val shift = (-0.5f * contrast + 0.5f) * 255f
                val cm = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, shift,
                        0f, contrast, 0f, 0f, shift,
                        0f, 0f, contrast, 0f, shift,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                )
                val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
                canvas.drawBitmap(src, 0f, 0f, paint)
                out
            }
            ScanFilterMode.GRAYSCALE -> {
                val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val cm = ColorMatrix().apply { setSaturation(0f) }
                val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
                canvas.drawBitmap(src, 0f, 0f, paint)
                out
            }
            ScanFilterMode.BLACK_AND_WHITE -> {
                // Fast integral-image adaptive thresholding for crisp document text
                val w = src.width
                val h = src.height
                val pixels = IntArray(w * h)
                src.getPixels(pixels, 0, w, 0, 0, w, h)
                val gray = IntArray(w * h)
                for (i in pixels.indices) {
                    val p = pixels[i]
                    gray[i] = ((Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11) / 100)
                }
                val integral = LongArray((w + 1) * (h + 1))
                for (y in 1..h) {
                    var rowSum = 0L
                    for (x in 1..w) {
                        rowSum += gray[(y - 1) * w + (x - 1)]
                        integral[y * (w + 1) + x] = integral[(y - 1) * (w + 1) + x] + rowSum
                    }
                }
                val radius = max(10, min(w, h) / 28)
                val outPixels = IntArray(w * h)
                for (y in 0 until h) {
                    val y1 = max(0, y - radius)
                    val y2 = min(h - 1, y + radius)
                    for (x in 0 until w) {
                        val x1 = max(0, x - radius)
                        val x2 = min(w - 1, x + radius)
                        val count = (x2 - x1 + 1) * (y2 - y1 + 1)
                        val sum = integral[(y2 + 1) * (w + 1) + (x2 + 1)] -
                            integral[y1 * (w + 1) + (x2 + 1)] -
                            integral[(y2 + 1) * (w + 1) + x1] +
                            integral[y1 * (w + 1) + x1]
                        val mean = sum.toFloat() / count
                        val v = gray[y * w + x]
                        outPixels[y * w + x] = if (v < mean * 0.88f) Color.BLACK else Color.WHITE
                    }
                }
                Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
            }
        }
    }

    suspend fun exportAsPdf(pages: List<Bitmap>, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            if (pages.isEmpty()) error("No scanned pages to export")
            val outFile = storageHelper.createTempFile("scan_", ".pdf")
            val pdf = PdfDocument()
            try {
                pages.forEachIndexed { idx, bmp ->
                    val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, idx + 1).create()
                    val page = pdf.startPage(pageInfo)
                    page.canvas.drawBitmap(bmp, 0f, 0f, null)
                    pdf.finishPage(page)
                    onProgress((idx + 1).toFloat() / pages.size * 0.9f)
                }
                outFile.outputStream().use { pdf.writeTo(it) }
            } finally {
                pdf.close()
            }
            onProgress(1f)
            outFile
        }

    suspend fun exportAsJpgs(pages: List<Bitmap>, onProgress: (Float) -> Unit): List<File> =
        withContext(Dispatchers.IO) {
            if (pages.isEmpty()) error("No scanned pages to export")
            pages.mapIndexed { idx, bmp ->
                val file = storageHelper.createTempFile("scan_page_${idx + 1}_", ".jpg")
                file.outputStream().use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                onProgress((idx + 1).toFloat() / pages.size)
                file
            }
        }

    private fun rotateForExif(bmp: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            else -> return bmp
        }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        if (rotated !== bmp) bmp.recycle()
        return rotated
    }
}
