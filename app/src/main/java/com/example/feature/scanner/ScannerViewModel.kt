package com.example.feature.scanner

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.data.repository.SettingsRepository
import com.example.core.data.repository.ToolboxRepository
import com.example.core.model.ToolCategoryId
import com.example.core.storage.SavedOutput
import com.example.core.storage.StorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class ScannedPageItem(
    val id: Long,
    val rawBitmap: Bitmap,
    val quad: NormalizedQuad,
    val rotationDegrees: Int,
    val filterMode: ScanFilterMode,
    val processedBitmap: Bitmap,
)

enum class ScannerStage {
    CAPTURE,
    EDIT_PAGE,
    DECK_PREVIEW,
}

data class ScannerUiState(
    val stage: ScannerStage = ScannerStage.CAPTURE,
    val pages: List<ScannedPageItem> = emptyList(),
    val activeEditBitmap: Bitmap? = null,
    val activeEditQuad: NormalizedQuad = NormalizedQuad(),
    val activeEditRotation: Int = 0,
    val activeEditFilter: ScanFilterMode = ScanFilterMode.COLOR,
    val activeEditIndex: Int? = null,
    val isProcessing: Boolean = false,
    val progress: Float = 0f,
    val errorMessage: String? = null,
    val exportedFiles: List<File> = emptyList(),
    val exportedMimeType: String = "application/pdf",
    val savedOutputs: List<SavedOutput> = emptyList(),
)

class ScannerViewModel(
    private val processor: DocumentScanProcessor,
    private val storageHelper: StorageHelper,
    private val settingsRepository: SettingsRepository,
    private val toolboxRepository: ToolboxRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    fun onCapturedFile(file: File) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            runCatching {
                val bmp = processor.loadOrientedBitmapFromFile(file)
                file.delete()
                val quad = processor.detectDocumentQuad(bmp)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        stage = ScannerStage.EDIT_PAGE,
                        activeEditBitmap = bmp,
                        activeEditQuad = quad,
                        activeEditRotation = 0,
                        activeEditFilter = ScanFilterMode.COLOR,
                        activeEditIndex = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isProcessing = false, errorMessage = err.message ?: "Failed to load capture") }
            }
        }
    }

    fun onImportedUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            runCatching {
                val bmp = processor.loadOrientedBitmapFromUri(uri)
                val quad = processor.detectDocumentQuad(bmp)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        stage = ScannerStage.EDIT_PAGE,
                        activeEditBitmap = bmp,
                        activeEditQuad = quad,
                        activeEditRotation = 0,
                        activeEditFilter = ScanFilterMode.COLOR,
                        activeEditIndex = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isProcessing = false, errorMessage = err.message ?: "Failed to import image") }
            }
        }
    }

    fun updateActiveQuad(quad: NormalizedQuad) {
        _uiState.update { it.copy(activeEditQuad = quad) }
    }

    fun rotateActivePage() {
        _uiState.update { it.copy(activeEditRotation = (it.activeEditRotation + 90) % 360) }
    }

    fun setActiveFilter(mode: ScanFilterMode) {
        _uiState.update { it.copy(activeEditFilter = mode) }
    }

    fun commitActivePage() {
        val st = _uiState.value
        val raw = st.activeEditBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            runCatching {
                val processed = processor.processPage(
                    src = raw,
                    quad = st.activeEditQuad,
                    rotationDegrees = st.activeEditRotation,
                    filterMode = st.activeEditFilter,
                )
                val list = st.pages.toMutableList()
                val newItem = ScannedPageItem(
                    id = System.nanoTime(),
                    rawBitmap = raw,
                    quad = st.activeEditQuad,
                    rotationDegrees = st.activeEditRotation,
                    filterMode = st.activeEditFilter,
                    processedBitmap = processed,
                )
                if (st.activeEditIndex != null && st.activeEditIndex in list.indices) {
                    list[st.activeEditIndex] = newItem
                } else {
                    list.add(newItem)
                }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        stage = ScannerStage.DECK_PREVIEW,
                        pages = list,
                        activeEditBitmap = null,
                        activeEditIndex = null,
                        exportedFiles = emptyList(),
                        savedOutputs = emptyList(),
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isProcessing = false, errorMessage = err.message ?: "Processing failed") }
            }
        }
    }

    fun editExistingPage(index: Int) {
        val page = _uiState.value.pages.getOrNull(index) ?: return
        _uiState.update {
            it.copy(
                stage = ScannerStage.EDIT_PAGE,
                activeEditBitmap = page.rawBitmap,
                activeEditQuad = page.quad,
                activeEditRotation = page.rotationDegrees,
                activeEditFilter = page.filterMode,
                activeEditIndex = index,
            )
        }
    }

    fun openCaptureForNextPage() {
        _uiState.update { it.copy(stage = ScannerStage.CAPTURE, activeEditBitmap = null, activeEditIndex = null) }
    }

    fun openDeckPreview() {
        if (_uiState.value.pages.isNotEmpty()) {
            _uiState.update { it.copy(stage = ScannerStage.DECK_PREVIEW) }
        }
    }

    fun movePage(index: Int, delta: Int) {
        val list = _uiState.value.pages.toMutableList()
        val target = index + delta
        if (index !in list.indices || target !in list.indices) return
        val item = list.removeAt(index)
        list.add(target, item)
        _uiState.update { it.copy(pages = list, exportedFiles = emptyList(), savedOutputs = emptyList()) }
    }

    fun deletePage(index: Int) {
        val list = _uiState.value.pages.toMutableList()
        if (index !in list.indices) return
        list.removeAt(index)
        _uiState.update {
            it.copy(
                pages = list,
                stage = if (list.isEmpty()) ScannerStage.CAPTURE else ScannerStage.DECK_PREVIEW,
                exportedFiles = emptyList(),
                savedOutputs = emptyList(),
            )
        }
    }

    fun exportPdf() {
        val pages = _uiState.value.pages.map { it.processedBitmap }
        if (pages.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, progress = 0.1f, errorMessage = null, savedOutputs = emptyList()) }
            runCatching {
                val file = processor.exportAsPdf(pages) { p -> _uiState.update { it.copy(progress = p) } }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        exportedFiles = listOf(file),
                        exportedMimeType = "application/pdf",
                    )
                }
                toolboxRepository.recordOperation(
                    toolId = "scan_document",
                    toolTitle = "Document Scanner",
                    categoryId = ToolCategoryId.SCANNER,
                    summary = "Scanned ${pages.size} page(s) to PDF",
                    outputName = "scan.pdf",
                    outputSizeBytes = file.length(),
                )
            }.onFailure { err ->
                _uiState.update { it.copy(isProcessing = false, errorMessage = err.message ?: "PDF export failed") }
            }
        }
    }

    fun exportJpgs() {
        val pages = _uiState.value.pages.map { it.processedBitmap }
        if (pages.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, progress = 0.1f, errorMessage = null, savedOutputs = emptyList()) }
            runCatching {
                val files = processor.exportAsJpgs(pages) { p -> _uiState.update { it.copy(progress = p) } }
                val total = files.sumOf { it.length() }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        exportedFiles = files,
                        exportedMimeType = "image/jpeg",
                    )
                }
                toolboxRepository.recordOperation(
                    toolId = "scan_document",
                    toolTitle = "Document Scanner",
                    categoryId = ToolCategoryId.SCANNER,
                    summary = "Scanned ${pages.size} page(s) as JPG",
                    outputName = "${files.size} JPGs",
                    outputSizeBytes = total,
                )
            }.onFailure { err ->
                _uiState.update { it.copy(isProcessing = false, errorMessage = err.message ?: "JPG export failed") }
            }
        }
    }

    fun saveExports() {
        val files = _uiState.value.exportedFiles
        if (files.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val folder = settingsRepository.outputFolder.first()
                val mime = _uiState.value.exportedMimeType
                val stamp = System.currentTimeMillis() % 100000
                val saved = files.mapIndexed { idx, file ->
                    val name = if (mime == "application/pdf") {
                        "omnikit_scan_$stamp.pdf"
                    } else {
                        "omnikit_scan_${stamp}_p${idx + 1}.jpg"
                    }
                    storageHelper.saveFileToUserOutput(file, name, mime, folder)
                }
                _uiState.update { it.copy(savedOutputs = saved) }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Failed to save scan") }
            }
        }
    }

    fun shareExports() {
        val saved = _uiState.value.savedOutputs
        val mime = _uiState.value.exportedMimeType
        val uris = if (saved.isNotEmpty()) saved.map { it.uri } else _uiState.value.exportedFiles.map { storageHelper.getShareUriForTempFile(it) }
        if (uris.size == 1) storageHelper.shareUri(uris.first(), mime)
        else if (uris.isNotEmpty()) storageHelper.shareMultipleUris(uris, mime)
    }

    fun createTempCaptureFile(): File = storageHelper.createTempFile("cam_scan_", ".jpg")

    class Factory(
        private val processor: DocumentScanProcessor,
        private val storageHelper: StorageHelper,
        private val settingsRepository: SettingsRepository,
        private val toolboxRepository: ToolboxRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ScannerViewModel(processor, storageHelper, settingsRepository, toolboxRepository) as T
    }
}
