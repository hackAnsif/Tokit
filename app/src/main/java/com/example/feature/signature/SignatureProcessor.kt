package com.example.feature.signature

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

class SignatureProcessor(private val context: Context) {

    fun signaturesDir(): File = File(context.filesDir, "signatures").apply { mkdirs() }

    /**
     * Rasterizes signature strokes into an ARGB_8888 bitmap.
     * Always supports true alpha transparency when [transparentBackground] is true.
     */
    fun rasterizeStrokes(
        strokes: List<SignatureStroke>,
        width: Int = 1200,
        height: Int = 440,
        transparentBackground: Boolean = true,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(if (transparentBackground) Color.TRANSPARENT else Color.WHITE)
        val canvas = Canvas(bmp)
        val scaleFactor = height / 360f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        strokes.forEach { stroke ->
            val pts = stroke.points
            if (pts.isEmpty()) return@forEach
            val strokePx = max(2f, stroke.strokeWidth * scaleFactor)
            if (pts.size == 1) {
                dotPaint.color = stroke.colorArgb
                canvas.drawCircle(pts[0].x * width, pts[0].y * height, strokePx / 2f, dotPaint)
            } else {
                paint.color = stroke.colorArgb
                paint.strokeWidth = strokePx
                val path = Path()
                val firstX = pts[0].x * width
                val firstY = pts[0].y * height
                path.moveTo(firstX, firstY)
                for (i in 1 until pts.size) {
                    val prevX = pts[i - 1].x * width
                    val prevY = pts[i - 1].y * height
                    val curX = pts[i].x * width
                    val curY = pts[i].y * height
                    val midX = (prevX + curX) / 2f
                    val midY = (prevY + curY) / 2f
                    path.quadTo(prevX, prevY, midX, midY)
                }
                val last = pts.last()
                path.lineTo(last.x * width, last.y * height)
                canvas.drawPath(path, paint)
            }
        }
        return bmp
    }

    /**
     * Crops tight around non-transparent strokes with small padding for cleaner PDF placement
     * and crisp standalone PNG exports. Falls back to full bitmap if empty.
     */
    fun rasterizeTrimmedTransparentPng(
        strokes: List<SignatureStroke>,
        width: Int = 1200,
        height: Int = 440,
    ): Bitmap {
        val full = rasterizeStrokes(strokes, width, height, transparentBackground = true)
        if (strokes.isEmpty()) return full
        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1
        val row = IntArray(width)
        for (y in 0 until height) {
            full.getPixels(row, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                if ((row[x] ushr 24) > 0) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return full
        val pad = 28
        val cropX = max(0, minX - pad)
        val cropY = max(0, minY - pad)
        val cropW = min(width - cropX, (maxX - minX + 1) + pad * 2)
        val cropH = min(height - cropY, (maxY - minY + 1) + pad * 2)
        if (cropW <= 0 || cropH <= 0) return full
        val trimmed = Bitmap.createBitmap(full, cropX, cropY, cropW, cropH)
        if (trimmed !== full) full.recycle()
        return trimmed
    }

    suspend fun saveTransparentPngToInternal(
        strokes: List<SignatureStroke>,
        existingPath: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val targetFile = if (!existingPath.isNullOrBlank()) {
            File(existingPath).also { it.parentFile?.mkdirs() }
        } else {
            File(signaturesDir(), "sig_${System.currentTimeMillis()}.png")
        }
        val bmp = rasterizeStrokes(strokes, width = 1200, height = 440, transparentBackground = true)
        try {
            FileOutputStream(targetFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } finally {
            bmp.recycle()
        }
        targetFile.absolutePath
    }

    suspend fun exportTransparentPngToUri(
        strokes: List<SignatureStroke>,
        targetUri: Uri,
        trimmed: Boolean = false,
    ): Long = withContext(Dispatchers.IO) {
        val bmp = if (trimmed) {
            rasterizeTrimmedTransparentPng(strokes)
        } else {
            rasterizeStrokes(strokes, transparentBackground = true)
        }
        try {
            val temp = File.createTempFile("sig_export_", ".png", context.cacheDir)
            try {
                FileOutputStream(temp).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    temp.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Cannot write PNG to selected destination")
                temp.length()
            } finally {
                temp.delete()
            }
        } finally {
            bmp.recycle()
        }
    }

    suspend fun loadBitmapFromPath(path: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists()) return@withContext null
        BitmapFactory.decodeFile(file.absolutePath)
    }

    fun deleteFileIfExists(path: String) {
        runCatching { File(path).delete() }
    }
}
