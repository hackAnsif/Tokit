package com.example.feature.pdf

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.data.local.SavedSignatureEntity
import com.example.core.data.repository.SettingsRepository
import com.example.core.data.repository.ToolboxRepository
import com.example.core.model.ToolCategoryId
import com.example.core.storage.SavedOutput
import com.example.core.storage.StorageHelper
import com.example.feature.signature.SignatureRepository
import com.example.feature.signature.SignatureStroke
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class PickedPdfItem(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val pageCount: Int? = null,
)

data class PdfToolUiState(
    val toolId: String = "pdf_compress",
    val selectedPdfs: List<PickedPdfItem> = emptyList(),
    val selectedImages: List<Uri> = emptyList(),
    val compressionLevel: PdfCompressionLevel = PdfCompressionLevel.BALANCED,
    val pageRangeSpec: String = "",
    val rotationDegrees: Int = 90,
    val signaturePageIndex: Int = 0,
    val signaturePagePreview: Bitmap? = null,
    val signatureNormX: Float = 0.72f,
    val signatureNormY: Float = 0.80f,
    val signatureNormWidth: Float = 0.28f,
    val isProcessing: Boolean = false,
    val progress: Float = 0f,
    val progressLabel: String = "",
    val errorMessage: String? = null,
    val outputFiles: List<File> = emptyList(),
    val outputMimeType: String = "application/pdf",
    val outputSuggestedName: String = "omnikit_output.pdf",
    val originalSizeBytes: Long? = null,
    val outputSizeBytes: Long? = null,
    val savedOutputs: List<SavedOutput> = emptyList(),
    val resultSummary: String? = null,
)

class PdfViewModel(
    private val processor: PdfProcessor,
    private val storageHelper: StorageHelper,
    private val settingsRepository: SettingsRepository,
    private val toolboxRepository: ToolboxRepository,
    private val signatureRepository: SignatureRepository,
) : ViewModel() {

    val savedSignatures: StateFlow<List<SavedSignatureEntity>> = signatureRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(PdfToolUiState())
    val uiState: StateFlow<PdfToolUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun initTool(toolId: String) {
        if (_uiState.value.toolId != toolId) {
            activeJob?.cancel()
            _uiState.value = PdfToolUiState(toolId = toolId)
        }
    }

    fun setSinglePdf(uri: Uri) {
        val info = storageHelper.queryFileInfo(uri)
        _uiState.update {
            it.copy(
                selectedPdfs = listOf(PickedPdfItem(uri, info.displayName, info.sizeBytes)),
                errorMessage = null,
                outputFiles = emptyList(),
                savedOutputs = emptyList(),
                resultSummary = null,
            )
        }
        viewModelScope.launch {
            runCatching { processor.getPageCount(uri) }.onSuccess { count ->
                _uiState.update { state ->
                    state.copy(
                        selectedPdfs = state.selectedPdfs.map { item ->
                            if (item.uri == uri) item.copy(pageCount = count) else item
                        },
                        pageRangeSpec = if (state.pageRangeSpec.isBlank()) "1-$count" else state.pageRangeSpec,
                    )
                }
                if (_uiState.value.toolId == "pdf_sign") {
                    loadSignaturePreview(uri, 0)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Unable to read PDF") }
            }
        }
    }

    fun addMergePdfs(uris: List<Uri>) {
        val added = uris.map { uri ->
            val info = storageHelper.queryFileInfo(uri)
            PickedPdfItem(uri, info.displayName, info.sizeBytes)
        }
        _uiState.update {
            it.copy(
                selectedPdfs = it.selectedPdfs + added,
                errorMessage = null,
                outputFiles = emptyList(),
                savedOutputs = emptyList(),
            )
        }
    }

    fun moveMergePdf(index: Int, delta: Int) {
        val list = _uiState.value.selectedPdfs.toMutableList()
        val target = index + delta
        if (index !in list.indices || target !in list.indices) return
        val item = list.removeAt(index)
        list.add(target, item)
        _uiState.update { it.copy(selectedPdfs = list) }
    }

    fun removeMergePdf(index: Int) {
        val list = _uiState.value.selectedPdfs.toMutableList()
        if (index !in list.indices) return
        list.removeAt(index)
        _uiState.update { it.copy(selectedPdfs = list) }
    }

    fun setSelectedImages(uris: List<Uri>) {
        _uiState.update {
            it.copy(
                selectedImages = it.selectedImages + uris,
                errorMessage = null,
                outputFiles = emptyList(),
                savedOutputs = emptyList(),
            )
        }
    }

    fun moveImage(index: Int, delta: Int) {
        val list = _uiState.value.selectedImages.toMutableList()
        val target = index + delta
        if (index !in list.indices || target !in list.indices) return
        val item = list.removeAt(index)
        list.add(target, item)
        _uiState.update { it.copy(selectedImages = list) }
    }

    fun removeImage(index: Int) {
        val list = _uiState.value.selectedImages.toMutableList()
        if (index !in list.indices) return
        list.removeAt(index)
        _uiState.update { it.copy(selectedImages = list) }
    }

    fun setCompressionLevel(level: PdfCompressionLevel) {
        _uiState.update { it.copy(compressionLevel = level) }
    }

    fun setPageRangeSpec(spec: String) {
        _uiState.update { it.copy(pageRangeSpec = spec) }
    }

    fun setRotationDegrees(degrees: Int) {
        _uiState.update { it.copy(rotationDegrees = degrees) }
    }

    fun setSignaturePlacement(x: Float, y: Float, width: Float) {
        _uiState.update {
            it.copy(
                signatureNormX = x.coerceIn(0f, 1f),
                signatureNormY = y.coerceIn(0f, 1f),
                signatureNormWidth = width.coerceIn(0.15f, 0.65f),
            )
        }
    }

    fun loadSignaturePreview(uri: Uri, pageIndex: Int) {
        _uiState.update { it.copy(signaturePageIndex = pageIndex) }
        viewModelScope.launch {
            runCatching { processor.renderPagePreview(uri, pageIndex) }
                .onSuccess { bmp -> _uiState.update { it.copy(signaturePagePreview = bmp) } }
        }
    }

    fun runCompress() {
        val pdf = _uiState.value.selectedPdfs.firstOrNull() ?: return
        launchPdfTask("Compressing PDF…") {
            val res = processor.compressPdf(
                uri = pdf.uri,
                originalSizeBytes = pdf.sizeBytes,
                level = _uiState.value.compressionLevel,
                onProgress = { p -> _uiState.update { it.copy(progress = p) } },
            )
            val base = pdf.name.removeSuffix(".pdf").removeSuffix(".PDF")
            val name = "${base}_compressed.pdf"
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    outputFiles = listOf(res.outputFile),
                    outputMimeType = "application/pdf",
                    outputSuggestedName = name,
                    originalSizeBytes = res.originalSizeBytes,
                    outputSizeBytes = res.compressedSizeBytes,
                    resultSummary = "Compressed ${res.pageCount} page(s)",
                )
            }
            recordOp("pdf_compress", "Compress PDF", "Compressed ${pdf.name}", name, res.compressedSizeBytes)
        }
    }

    fun runMerge() {
        val list = _uiState.value.selectedPdfs
        if (list.size < 2) return
        launchPdfTask("Merging ${list.size} PDFs…") {
            val out = processor.mergePdfs(list.map { it.uri }) { p ->
                _uiState.update { it.copy(progress = p) }
            }
            val name = "merged_${System.currentTimeMillis() % 10000}.pdf"
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    outputFiles = listOf(out),
                    outputMimeType = "application/pdf",
                    outputSuggestedName = name,
                    originalSizeBytes = list.sumOf { p -> p.sizeBytes },
                    outputSizeBytes = out.length(),
                    resultSummary = "Merged ${list.size} PDFs",
                )
            }
            recordOp("pdf_merge", "Merge PDFs", "Merged ${list.size} documents", name, out.length())
        }
    }

    fun runSplit() {
        val pdf = _uiState.value.selectedPdfs.firstOrNull() ?: return
        launchPdfTask("Extracting pages…") {
            val out = processor.splitPdf(pdf.uri, _uiState.value.pageRangeSpec) { p ->
                _uiState.update { it.copy(progress = p) }
            }
            val base = pdf.name.removeSuffix(".pdf").removeSuffix(".PDF")
            val name = "${base}_pages.pdf"
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    outputFiles = listOf(out),
                    outputMimeType = "application/pdf",
                    outputSuggestedName = name,
                    originalSizeBytes = pdf.sizeBytes,
                    outputSizeBytes = out.length(),
                    resultSummary = "Extracted pages (${_uiState.value.pageRangeSpec})",
                )
            }
            recordOp("pdf_split", "Split PDF", "Split ${pdf.name} (${_uiState.value.pageRangeSpec})", name, out.length())
        }
    }

    fun runImagesToPdf() {
        val imgs = _uiState.value.selectedImages
        if (imgs.isEmpty()) return
        launchPdfTask("Creating PDF from ${imgs.size} image(s)…") {
            val out = processor.imagesToPdf(imgs) { p ->
                _uiState.update { it.copy(progress = p) }
            }
            val name = "images_${System.currentTimeMillis() % 10000}.pdf"
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    outputFiles = listOf(out),
                    outputMimeType = "application/pdf",
                    outputSuggestedName = name,
                    originalSizeBytes = null,
                    outputSizeBytes = out.length(),
                    resultSummary = "Converted ${imgs.size} image(s) into PDF",
                )
            }
            recordOp("pdf_from_images", "Images to PDF", "Converted ${imgs.size} images", name, out.length())
        }
    }

    fun runPdfToJpg() {
        val pdf = _uiState.value.selectedPdfs.firstOrNull() ?: return
        launchPdfTask("Rendering PDF pages to JPG…") {
            val files = processor.pdfToJpg(pdf.uri, _uiState.value.pageRangeSpec) { p ->
                _uiState.update { it.copy(progress = p) }
            }
            val totalSize = files.sumOf { it.length() }
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    outputFiles = files,
                    outputMimeType = "image/jpeg",
                    outputSuggestedName = "${pdf.name.removeSuffix(".pdf")}_page",
                    originalSizeBytes = pdf.sizeBytes,
                    outputSizeBytes = totalSize,
                    resultSummary = "Exported ${files.size} JPG page image(s)",
                )
            }
            recordOp("pdf_to_jpg", "PDF to JPG", "Exported ${files.size} JPGs from ${pdf.name}", "${files.size} JPG files", totalSize)
        }
    }

    fun runRotate() {
        val pdf = _uiState.value.selectedPdfs.firstOrNull() ?: return
        val deg = _uiState.value.rotationDegrees
        launchPdfTask("Rotating PDF pages…") {
            val out = processor.rotatePdf(pdf.uri, deg, _uiState.value.pageRangeSpec) { p ->
                _uiState.update { it.copy(progress = p) }
            }
            val base = pdf.name.removeSuffix(".pdf").removeSuffix(".PDF")
            val name = "${base}_rotated.pdf"
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    outputFiles = listOf(out),
                    outputMimeType = "application/pdf",
                    outputSuggestedName = name,
                    originalSizeBytes = pdf.sizeBytes,
                    outputSizeBytes = out.length(),
                    resultSummary = "Rotated by $deg°",
                )
            }
            recordOp("pdf_rotate", "Rotate PDF", "Rotated ${pdf.name} ($deg°)", name, out.length())
        }
    }

    fun runSign(signatureBitmap: Bitmap) {
        val pdf = _uiState.value.selectedPdfs.firstOrNull() ?: return
        val st = _uiState.value
        launchPdfTask("Applying visual signature…") {
            val out = processor.applyVisualSignature(
                uri = pdf.uri,
                pageIndex = st.signaturePageIndex,
                signatureBitmap = signatureBitmap,
                normalizedX = st.signatureNormX,
                normalizedY = st.signatureNormY,
                normalizedWidth = st.signatureNormWidth,
                onProgress = { p -> _uiState.update { it.copy(progress = p) } },
            )
            val base = pdf.name.removeSuffix(".pdf").removeSuffix(".PDF")
            val name = "${base}_signed.pdf"
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    outputFiles = listOf(out),
                    outputMimeType = "application/pdf",
                    outputSuggestedName = name,
                    originalSizeBytes = pdf.sizeBytes,
                    outputSizeBytes = out.length(),
                    resultSummary = "Visual signature applied on page ${st.signaturePageIndex + 1}",
                )
            }
            recordOp("pdf_sign", "Visual PDF Signature", "Signed ${pdf.name} (p.${st.signaturePageIndex + 1})", name, out.length())
        }
    }

    fun runSignWithSaved(entity: SavedSignatureEntity) {
        val pdf = _uiState.value.selectedPdfs.firstOrNull() ?: return
        val st = _uiState.value
        launchPdfTask("Applying \"${entity.name}\"…") {
            val bmp = signatureRepository.loadBitmap(entity)
                ?: error("Could not load saved signature image")
            val out = try {
                processor.applyVisualSignature(
                    uri = pdf.uri,
                    pageIndex = st.signaturePageIndex,
                    signatureBitmap = bmp,
                    normalizedX = st.signatureNormX,
                    normalizedY = st.signatureNormY,
                    normalizedWidth = st.signatureNormWidth,
                    onProgress = { p -> _uiState.update { it.copy(progress = p) } },
                )
            } finally {
                bmp.recycle()
            }
            val base = pdf.name.removeSuffix(".pdf").removeSuffix(".PDF")
            val name = "${base}_signed.pdf"
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    outputFiles = listOf(out),
                    outputMimeType = "application/pdf",
                    outputSuggestedName = name,
                    originalSizeBytes = pdf.sizeBytes,
                    outputSizeBytes = out.length(),
                    resultSummary = "Applied saved signature \"${entity.name}\" on page ${st.signaturePageIndex + 1}",
                )
            }
            recordOp("pdf_sign", "Visual PDF Signature", "Signed ${pdf.name} with ${entity.name}", name, out.length())
        }
    }

    fun rasterizeDrawnSignature(strokes: List<SignatureStroke>): Bitmap =
        signatureRepository.processor.rasterizeTrimmedTransparentPng(strokes)

    fun renderTypedSignature(text: String): Bitmap = processor.renderTypedSignatureBitmap(text)

    fun saveOutputs() {
        val files = _uiState.value.outputFiles
        if (files.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val folder = settingsRepository.outputFolder.first()
                val mime = _uiState.value.outputMimeType
                val baseName = _uiState.value.outputSuggestedName
                val saved = files.mapIndexed { idx, file ->
                    val name = if (files.size == 1) baseName else "${baseName}_${idx + 1}.jpg"
                    storageHelper.saveFileToUserOutput(file, name, mime, folder)
                }
                _uiState.update { it.copy(savedOutputs = saved) }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Failed to save output") }
            }
        }
    }

    fun shareOutputs() {
        val saved = _uiState.value.savedOutputs
        val mime = _uiState.value.outputMimeType
        val uris = if (saved.isNotEmpty()) {
            saved.map { it.uri }
        } else {
            _uiState.value.outputFiles.map { storageHelper.getShareUriForTempFile(it) }
        }
        if (uris.size == 1) {
            storageHelper.shareUri(uris.first(), mime)
        } else if (uris.isNotEmpty()) {
            storageHelper.shareMultipleUris(uris, mime)
        }
    }

    fun cancelProcessing() {
        activeJob?.cancel()
        _uiState.update { it.copy(isProcessing = false, progress = 0f, progressLabel = "") }
    }

    private fun launchPdfTask(label: String, block: suspend () -> Unit) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    progress = 0.05f,
                    progressLabel = label,
                    errorMessage = null,
                    savedOutputs = emptyList(),
                )
            }
            try {
                block()
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isProcessing = false, progress = 0f) }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = t.message ?: "PDF processing failed",
                    )
                }
            }
        }
    }

    private suspend fun recordOp(
        toolId: String,
        title: String,
        summary: String,
        outputName: String,
        size: Long,
    ) {
        toolboxRepository.recordOperation(
            toolId = toolId,
            toolTitle = title,
            categoryId = ToolCategoryId.PDF,
            summary = summary,
            outputName = outputName,
            outputSizeBytes = size,
        )
    }

    class Factory(
        private val processor: PdfProcessor,
        private val storageHelper: StorageHelper,
        private val settingsRepository: SettingsRepository,
        private val toolboxRepository: ToolboxRepository,
        private val signatureRepository: SignatureRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PdfViewModel(processor, storageHelper, settingsRepository, toolboxRepository, signatureRepository) as T
    }
}
