package com.example.feature.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.example.core.storage.StorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ImageOutputFormat(val label: String, val extension: String, val mimeType: String) {
    JPEG("JPG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WebP", "webp", "image/webp"),
}

enum class PassportPreset(val label: String, val aspectRatio: Float, val outWidth: Int, val outHeight: Int) {
    US_2X2("US Passport (2×2 in)", 1f, 600, 600),
    EU_INDIA_35X45("India / EU / UK (35×45 mm)", 35f / 45f, 413, 531),
    SCHENGEN_35X45("Schengen Visa (35×45 mm)", 35f / 45f, 413, 531),
    ID_SQUARE("Square ID (1:1)", 1f, 600, 600),
}

data class ImageMetadataInfo(
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val mimeType: String,
    val exifSummary: List<String>,
)

data class ImageProcessResult(
    val outputFile: File,
    val previewBitmap: Bitmap,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val mimeType: String,
    val extension: String,
    val targetBytes: Long? = null,
    val targetAchieved: Boolean = true,
)

class ImageProcessor(
    private val context: Context,
    private val storageHelper: StorageHelper,
) {

    suspend fun inspectImage(uri: Uri, sizeBytes: Long, mimeType: String): ImageMetadataInfo =
        withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val exifTags = mutableListOf<String>()
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    val latLong = exif.latLong
                    if (latLong != null) {
                        exifTags.add("GPS: %.5f, %.5f".format(latLong[0], latLong[1]))
                    }
                    exif.getAttribute(ExifInterface.TAG_MAKE)?.let { exifTags.add("Make: $it") }
                    exif.getAttribute(ExifInterface.TAG_MODEL)?.let { exifTags.add("Model: $it") }
                    exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { exifTags.add("Captured: $it") }
                    exif.getAttribute(ExifInterface.TAG_SOFTWARE)?.let { exifTags.add("Software: $it") }
                }
            }
            ImageMetadataInfo(
                width = max(0, bounds.outWidth),
                height = max(0, bounds.outHeight),
                sizeBytes = sizeBytes,
                mimeType = mimeType,
                exifSummary = exifTags,
            )
        }

    suspend fun decodeOrientedBitmap(uri: Uri, maxDim: Int = 2400): Bitmap = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            error("Unable to decode image — unsupported or corrupted file")
        }
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: error("Failed to read image data")

        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        applyExifOrientation(raw, orientation)
    }

    suspend fun compressQuality(
        uri: Uri,
        format: ImageOutputFormat,
        quality: Int,
        onProgress: (Float) -> Unit,
    ): ImageProcessResult = withContext(Dispatchers.IO) {
        onProgress(0.2f)
        val bmp = decodeOrientedBitmap(uri, maxDim = 2800)
        onProgress(0.6f)
        val encoded = encodeBitmap(bmp, format, quality)
        val outFile = storageHelper.createTempFile("img_", ".${format.extension}")
        outFile.writeBytes(encoded)
        onProgress(1f)
        ImageProcessResult(
            outputFile = outFile,
            previewBitmap = makePreviewCopy(bmp),
            width = bmp.width,
            height = bmp.height,
            sizeBytes = outFile.length(),
            mimeType = format.mimeType,
            extension = format.extension,
        ).also { bmp.recycle() }
    }

    suspend fun compressToTargetKb(
        uri: Uri,
        targetKb: Int,
        format: ImageOutputFormat,
        onProgress: (Float) -> Unit,
    ): ImageProcessResult = withContext(Dispatchers.IO) {
        val targetBytes = max(5, targetKb) * 1024L
        var working = decodeOrientedBitmap(uri, maxDim = 2400)
        onProgress(0.2f)

        var bestBytes: ByteArray? = null
        var bestW = working.width
        var bestH = working.height

        // PNG doesn't respond to lossy quality parameter; convert to WebP/JPEG or resize if PNG chosen
        val effectiveFormat = if (format == ImageOutputFormat.PNG) ImageOutputFormat.JPEG else format

        var scaleFactor = 1.0f
        var stepCount = 0
        while (stepCount < 8) {
            coroutineContext.ensureActive()
            val candidate = if (scaleFactor < 0.99f) {
                Bitmap.createScaledBitmap(
                    working,
                    max(64, (working.width * scaleFactor).roundToInt()),
                    max(64, (working.height * scaleFactor).roundToInt()),
                    true,
                )
            } else {
                working
            }

            // Binary search quality in [15, 95]
            var lo = 15
            var hi = 95
            var bestForScale: ByteArray? = null
            while (lo <= hi) {
                val mid = (lo + hi) / 2
                val encoded = encodeBitmap(candidate, effectiveFormat, mid)
                if (encoded.size <= targetBytes) {
                    bestForScale = encoded
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }

            if (bestForScale != null) {
                bestBytes = bestForScale
                bestW = candidate.width
                bestH = candidate.height
                if (candidate !== working) candidate.recycle()
                break
            } else {
                // Keep smallest at quality 15 for this scale in case target is impossible
                val smallest = encodeBitmap(candidate, effectiveFormat, 15)
                if (bestBytes == null || smallest.size < bestBytes.size) {
                    bestBytes = smallest
                    bestW = candidate.width
                    bestH = candidate.height
                }
                if (candidate !== working) candidate.recycle()
                scaleFactor *= 0.72f
                stepCount++
                onProgress(0.2f + (stepCount / 8f) * 0.7f)
            }
        }

        val finalBytes = bestBytes ?: encodeBitmap(working, effectiveFormat, 50)
        val outFile = storageHelper.createTempFile("target_${targetKb}kb_", ".${effectiveFormat.extension}")
        outFile.writeBytes(finalBytes)
        val preview = BitmapFactory.decodeByteArray(finalBytes, 0, finalBytes.size) ?: makePreviewCopy(working)
        working.recycle()
        onProgress(1f)

        ImageProcessResult(
            outputFile = outFile,
            previewBitmap = preview,
            width = bestW,
            height = bestH,
            sizeBytes = outFile.length(),
            mimeType = effectiveFormat.mimeType,
            extension = effectiveFormat.extension,
            targetBytes = targetBytes,
            targetAchieved = outFile.length() <= targetBytes,
        )
    }

    suspend fun resizeImage(
        uri: Uri,
        targetWidth: Int,
        targetHeight: Int,
        format: ImageOutputFormat,
        quality: Int = 92,
        onProgress: (Float) -> Unit,
    ): ImageProcessResult = withContext(Dispatchers.IO) {
        onProgress(0.25f)
        val src = decodeOrientedBitmap(uri, maxDim = 3200)
        val w = targetWidth.coerceIn(16, 4096)
        val h = targetHeight.coerceIn(16, 4096)
        val resized = Bitmap.createScaledBitmap(src, w, h, true)
        if (resized !== src) src.recycle()
        onProgress(0.7f)
        val bytes = encodeBitmap(resized, format, quality)
        val outFile = storageHelper.createTempFile("resized_", ".${format.extension}")
        outFile.writeBytes(bytes)
        onProgress(1f)
        ImageProcessResult(
            outputFile = outFile,
            previewBitmap = makePreviewCopy(resized),
            width = resized.width,
            height = resized.height,
            sizeBytes = outFile.length(),
            mimeType = format.mimeType,
            extension = format.extension,
        ).also { resized.recycle() }
    }

    suspend fun cropImage(
        uri: Uri,
        leftNorm: Float,
        topNorm: Float,
        rightNorm: Float,
        bottomNorm: Float,
        outputScaleWidth: Int? = null,
        outputScaleHeight: Int? = null,
        format: ImageOutputFormat,
        onProgress: (Float) -> Unit,
    ): ImageProcessResult = withContext(Dispatchers.IO) {
        onProgress(0.25f)
        val src = decodeOrientedBitmap(uri, maxDim = 2800)
        val x = (leftNorm.coerceIn(0f, 0.95f) * src.width).roundToInt()
        val y = (topNorm.coerceIn(0f, 0.95f) * src.height).roundToInt()
        val maxW = src.width - x
        val maxH = src.height - y
        val w = ((rightNorm - leftNorm).coerceAtLeast(0.05f) * src.width).roundToInt().coerceIn(1, maxW)
        val h = ((bottomNorm - topNorm).coerceAtLeast(0.05f) * src.height).roundToInt().coerceIn(1, maxH)
        var cropped = Bitmap.createBitmap(src, x, y, w, h)
        if (cropped !== src) src.recycle()
        if (outputScaleWidth != null && outputScaleHeight != null) {
            val scaled = Bitmap.createScaledBitmap(cropped, outputScaleWidth, outputScaleHeight, true)
            if (scaled !== cropped) cropped.recycle()
            cropped = scaled
        }
        onProgress(0.75f)
        val bytes = encodeBitmap(cropped, format, 92)
        val outFile = storageHelper.createTempFile("cropped_", ".${format.extension}")
        outFile.writeBytes(bytes)
        onProgress(1f)
        ImageProcessResult(
            outputFile = outFile,
            previewBitmap = makePreviewCopy(cropped),
            width = cropped.width,
            height = cropped.height,
            sizeBytes = outFile.length(),
            mimeType = format.mimeType,
            extension = format.extension,
        ).also { cropped.recycle() }
    }

    suspend fun rotateOrFlipImage(
        uri: Uri,
        degrees: Int,
        flipHorizontal: Boolean,
        format: ImageOutputFormat,
        onProgress: (Float) -> Unit,
    ): ImageProcessResult = withContext(Dispatchers.IO) {
        onProgress(0.25f)
        val src = decodeOrientedBitmap(uri, maxDim = 2800)
        val matrix = Matrix().apply {
            if (degrees != 0) postRotate(degrees.toFloat())
            if (flipHorizontal) postScale(-1f, 1f)
        }
        val transformed = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        if (transformed !== src) src.recycle()
        onProgress(0.75f)
        val bytes = encodeBitmap(transformed, format, 92)
        val outFile = storageHelper.createTempFile("rotated_", ".${format.extension}")
        outFile.writeBytes(bytes)
        onProgress(1f)
        ImageProcessResult(
            outputFile = outFile,
            previewBitmap = makePreviewCopy(transformed),
            width = transformed.width,
            height = transformed.height,
            sizeBytes = outFile.length(),
            mimeType = format.mimeType,
            extension = format.extension,
        ).also { transformed.recycle() }
    }

    suspend fun stripExifAndGps(
        uri: Uri,
        targetFormat: ImageOutputFormat,
        onProgress: (Float) -> Unit,
    ): ImageProcessResult = withContext(Dispatchers.IO) {
        onProgress(0.3f)
        // Decoding oriented pixels and re-encoding produces a clean file free of EXIF/GPS/Camera tags
        val bmp = decodeOrientedBitmap(uri, maxDim = 3200)
        onProgress(0.75f)
        val bytes = encodeBitmap(bmp, targetFormat, 94)
        val outFile = storageHelper.createTempFile("clean_no_exif_", ".${targetFormat.extension}")
        outFile.writeBytes(bytes)
        onProgress(1f)
        ImageProcessResult(
            outputFile = outFile,
            previewBitmap = makePreviewCopy(bmp),
            width = bmp.width,
            height = bmp.height,
            sizeBytes = outFile.length(),
            mimeType = targetFormat.mimeType,
            extension = targetFormat.extension,
        ).also { bmp.recycle() }
    }

    private fun encodeBitmap(bmp: Bitmap, format: ImageOutputFormat, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val q = quality.coerceIn(10, 100)
        when (format) {
            ImageOutputFormat.JPEG -> {
                val prepared = flattenTransparencyWhite(bmp)
                prepared.compress(Bitmap.CompressFormat.JPEG, q, baos)
                if (prepared !== bmp) prepared.recycle()
            }
            ImageOutputFormat.PNG -> {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
            }
            ImageOutputFormat.WEBP -> {
                val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                bmp.compress(webpFormat, q, baos)
            }
        }
        return baos.toByteArray()
    }

    private fun flattenTransparencyWhite(src: Bitmap): Bitmap {
        if (!src.hasAlpha()) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(src, 0f, 0f, null)
        return out
    }

    private fun makePreviewCopy(src: Bitmap): Bitmap {
        val scale = min(1f, 900f / max(src.width, src.height))
        return if (scale < 0.99f) {
            Bitmap.createScaledBitmap(
                src,
                max(1, (src.width * scale).roundToInt()),
                max(1, (src.height * scale).roundToInt()),
                true,
            )
        } else {
            src.copy(Bitmap.Config.ARGB_8888, false)
        }
    }

    private fun applyExifOrientation(bmp: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bmp
        }
        val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        if (rotated !== bmp) bmp.recycle()
        return rotated
    }
}
