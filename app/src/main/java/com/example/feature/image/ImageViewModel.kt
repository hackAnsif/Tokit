package com.example.feature.image

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.catalog.ToolCatalog
import com.example.core.data.repository.SettingsRepository
import com.example.core.data.repository.ToolboxRepository
import com.example.core.model.ToolCategoryId
import com.example.core.storage.SavedOutput
import com.example.core.storage.StorageHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImageToolUiState(
    val toolId: String = "img_compress",
    val selectedUri: Uri? = null,
    val selectedName: String = "",
    val metadata: ImageMetadataInfo? = null,
    val sourcePreview: Bitmap? = null,
    val outputFormat: ImageOutputFormat = ImageOutputFormat.JPEG,
    val quality: Int = 78,
    val targetKb: Int = 100,
    val customTargetKbText: String = "100",
    val resizeWidthText: String = "",
    val resizeHeightText: String = "",
    val lockAspectRatio: Boolean = true,
    val cropLeft: Float = 0.08f,
    val cropTop: Float = 0.08f,
    val cropRight: Float = 0.92f,
    val cropBottom: Float = 0.92f,
    val passportPreset: PassportPreset = PassportPreset.US_2X2,
    val rotateDegrees: Int = 90,
    val flipHorizontal: Boolean = false,
    val isProcessing: Boolean = false,
    val progress: Float = 0f,
    val errorMessage: String? = null,
    val result: ImageProcessResult? = null,
    val savedOutput: SavedOutput? = null,
)

class ImageViewModel(
    private val processor: ImageProcessor,
    private val storageHelper: StorageHelper,
    private val settingsRepository: SettingsRepository,
    private val toolboxRepository: ToolboxRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImageToolUiState())
    val uiState: StateFlow<ImageToolUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun initTool(toolId: String) {
        if (_uiState.value.toolId != toolId) {
            activeJob?.cancel()
            val defaultFormat = when (toolId) {
                "img_jpg_to_png" -> ImageOutputFormat.PNG
                "img_jpg_to_webp" -> ImageOutputFormat.WEBP
                else -> ImageOutputFormat.JPEG
            }
            _uiState.value = ImageToolUiState(toolId = toolId, outputFormat = defaultFormat)
        }
    }

    fun selectImage(uri: Uri) {
        val info = storageHelper.queryFileInfo(uri)
        _uiState.update {
            it.copy(
                selectedUri = uri,
                selectedName = info.displayName,
                result = null,
                savedOutput = null,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            runCatching {
                val meta = processor.inspectImage(uri, info.sizeBytes, info.mimeType)
                val preview = processor.decodeOrientedBitmap(uri, maxDim = 900)
                _uiState.update { state ->
                    val nextFormat = when (state.toolId) {
                        "img_jpg_to_png" -> ImageOutputFormat.PNG
                        "img_jpg_to_webp" -> ImageOutputFormat.WEBP
                        "img_png_to_jpg", "img_webp_to_jpg" -> ImageOutputFormat.JPEG
                        else -> when {
                            info.mimeType.contains("png") -> ImageOutputFormat.PNG
                            info.mimeType.contains("webp") -> ImageOutputFormat.WEBP
                            else -> ImageOutputFormat.JPEG
                        }
                    }
                    state.copy(
                        metadata = meta,
                        sourcePreview = preview,
                        outputFormat = nextFormat,
                        resizeWidthText = meta.width.toString(),
                        resizeHeightText = meta.height.toString(),
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Unable to read image") }
            }
        }
    }

    fun setQuality(q: Int) {
        _uiState.update { it.copy(quality = q.coerceIn(10, 100)) }
    }

    fun setOutputFormat(format: ImageOutputFormat) {
        _uiState.update { it.copy(outputFormat = format) }
    }

    fun setTargetKbPreset(kb: Int) {
        _uiState.update { it.copy(targetKb = kb, customTargetKbText = kb.toString()) }
    }

    fun setCustomTargetKb(text: String) {
        val parsed = text.filter { it.isDigit() }
        val num = parsed.toIntOrNull()?.coerceIn(5, 25000) ?: _uiState.value.targetKb
        _uiState.update { it.copy(customTargetKbText = parsed, targetKb = num) }
    }

    fun setResizeWidth(text: String) {
        val digits = text.filter { it.isDigit() }
        val st = _uiState.value
        val meta = st.metadata
        val newH = if (st.lockAspectRatio && meta != null && meta.width > 0) {
            val w = digits.toIntOrNull()
            if (w != null && w > 0) ((w.toFloat() / meta.width) * meta.height).toInt().coerceAtLeast(1).toString()
            else st.resizeHeightText
        } else st.resizeHeightText
        _uiState.update { it.copy(resizeWidthText = digits, resizeHeightText = newH) }
    }

    fun setResizeHeight(text: String) {
        val digits = text.filter { it.isDigit() }
        val st = _uiState.value
        val meta = st.metadata
        val newW = if (st.lockAspectRatio && meta != null && meta.height > 0) {
            val h = digits.toIntOrNull()
            if (h != null && h > 0) ((h.toFloat() / meta.height) * meta.width).toInt().coerceAtLeast(1).toString()
            else st.resizeWidthText
        } else st.resizeWidthText
        _uiState.update { it.copy(resizeHeightText = digits, resizeWidthText = newW) }
    }

    fun setLockAspectRatio(locked: Boolean) {
        _uiState.update { it.copy(lockAspectRatio = locked) }
    }

    fun setCropBounds(left: Float, top: Float, right: Float, bottom: Float) {
        _uiState.update {
            it.copy(
                cropLeft = left.coerceIn(0f, 0.9f),
                cropTop = top.coerceIn(0f, 0.9f),
                cropRight = right.coerceIn(0.1f, 1f),
                cropBottom = bottom.coerceIn(0.1f, 1f),
            )
        }
    }

    fun setPassportPreset(preset: PassportPreset) {
        val meta = _uiState.value.metadata
        if (meta != null && meta.width > 0 && meta.height > 0) {
            val imgRatio = meta.width.toFloat() / meta.height.toFloat()
            val targetRatio = preset.aspectRatio
            var wNorm = 0.75f
            var hNorm = wNorm * (imgRatio / targetRatio)
            if (hNorm > 0.88f) {
                hNorm = 0.88f
                wNorm = hNorm * (targetRatio / imgRatio)
            }
            val cx = 0.5f
            val cy = 0.45f
            val l = (cx - wNorm / 2f).coerceIn(0f, 1f - wNorm)
            val t = (cy - hNorm / 2f).coerceIn(0f, 1f - hNorm)
            _uiState.update {
                it.copy(
                    passportPreset = preset,
                    cropLeft = l,
                    cropTop = t,
                    cropRight = (l + wNorm).coerceAtMost(1f),
                    cropBottom = (t + hNorm).coerceAtMost(1f),
                )
            }
        } else {
            _uiState.update { it.copy(passportPreset = preset) }
        }
    }

    fun setRotation(degrees: Int, flipH: Boolean) {
        _uiState.update { it.copy(rotateDegrees = degrees, flipHorizontal = flipH) }
    }

    fun runCurrentTool() {
        val st = _uiState.value
        val uri = st.selectedUri ?: return
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isProcessing = true, progress = 0.05f, errorMessage = null, savedOutput = null)
            }
            try {
                val res = when (st.toolId) {
                    "img_target_kb" -> processor.compressToTargetKb(uri, st.targetKb, st.outputFormat) { p ->
                        _uiState.update { it.copy(progress = p) }
                    }
                    "img_compress", "img_png_to_jpg", "img_jpg_to_png", "img_jpg_to_webp", "img_webp_to_jpg" ->
                        processor.compressQuality(uri, st.outputFormat, st.quality) { p ->
                            _uiState.update { it.copy(progress = p) }
                        }
                    "img_resize" -> {
                        val w = st.resizeWidthText.toIntOrNull() ?: (st.metadata?.width ?: 800)
                        val h = st.resizeHeightText.toIntOrNull() ?: (st.metadata?.height ?: 800)
                        processor.resizeImage(uri, w, h, st.outputFormat, st.quality) { p ->
                            _uiState.update { it.copy(progress = p) }
                        }
                    }
                    "img_crop" -> processor.cropImage(
                        uri = uri,
                        leftNorm = st.cropLeft,
                        topNorm = st.cropTop,
                        rightNorm = st.cropRight,
                        bottomNorm = st.cropBottom,
                        format = st.outputFormat,
                    ) { p -> _uiState.update { it.copy(progress = p) } }
                    "img_passport" -> processor.cropImage(
                        uri = uri,
                        leftNorm = st.cropLeft,
                        topNorm = st.cropTop,
                        rightNorm = st.cropRight,
                        bottomNorm = st.cropBottom,
                        outputScaleWidth = st.passportPreset.outWidth,
                        outputScaleHeight = st.passportPreset.outHeight,
                        format = ImageOutputFormat.JPEG,
                    ) { p -> _uiState.update { it.copy(progress = p) } }
                    "img_rotate" -> processor.rotateOrFlipImage(
                        uri = uri,
                        degrees = st.rotateDegrees,
                        flipHorizontal = st.flipHorizontal,
                        format = st.outputFormat,
                    ) { p -> _uiState.update { it.copy(progress = p) } }
                    "img_strip_exif" -> processor.stripExifAndGps(uri, st.outputFormat) { p ->
                        _uiState.update { it.copy(progress = p) }
                    }
                    else -> processor.compressQuality(uri, st.outputFormat, st.quality) { p ->
                        _uiState.update { it.copy(progress = p) }
                    }
                }
                _uiState.update { it.copy(isProcessing = false, result = res) }
                val toolTitle = ToolCatalog.toolById(st.toolId)?.title ?: "Image Tool"
                toolboxRepository.recordOperation(
                    toolId = st.toolId,
                    toolTitle = toolTitle,
                    categoryId = ToolCategoryId.IMAGE,
                    summary = "${st.selectedName} -> ${res.width}×${res.height} (${res.extension.uppercase()})",
                    outputName = "${st.selectedName.substringBeforeLast('.')}_omnikit.${res.extension}",
                    outputSizeBytes = res.sizeBytes,
                )
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isProcessing = false, progress = 0f) }
            } catch (t: Throwable) {
                _uiState.update { it.copy(isProcessing = false, errorMessage = t.message ?: "Image processing failed") }
            }
        }
    }

    fun saveResult() {
        val st = _uiState.value
        val res = st.result ?: return
        viewModelScope.launch {
            runCatching {
                val folder = settingsRepository.outputFolder.first()
                val base = st.selectedName.substringBeforeLast('.').ifBlank { "image" }
                val outName = "${base}_omnikit.${res.extension}"
                val saved = storageHelper.saveFileToUserOutput(res.outputFile, outName, res.mimeType, folder)
                _uiState.update { it.copy(savedOutput = saved) }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Save failed") }
            }
        }
    }

    fun shareResult() {
        val st = _uiState.value
        val res = st.result ?: return
        val shareUri = st.savedOutput?.uri ?: storageHelper.getShareUriForTempFile(res.outputFile)
        storageHelper.shareUri(shareUri, res.mimeType)
    }

    fun cancelProcessing() {
        activeJob?.cancel()
        _uiState.update { it.copy(isProcessing = false, progress = 0f) }
    }

    class Factory(
        private val processor: ImageProcessor,
        private val storageHelper: StorageHelper,
        private val settingsRepository: SettingsRepository,
        private val toolboxRepository: ToolboxRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ImageViewModel(processor, storageHelper, settingsRepository, toolboxRepository) as T
    }
}
