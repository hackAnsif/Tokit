package com.example.feature.signature

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.data.local.SavedSignatureEntity
import com.example.core.data.repository.ToolboxRepository
import com.example.core.model.ToolCategoryId
import com.example.core.storage.StorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SignatureEditorUiState(
    val editingSignatureId: Long? = null,
    val signatureName: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val isBusy: Boolean = false,
)

class SignatureViewModel(
    private val repository: SignatureRepository,
    private val storageHelper: StorageHelper,
    private val toolboxRepository: ToolboxRepository,
) : ViewModel() {

    val savedSignatures: StateFlow<List<SavedSignatureEntity>> = repository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(SignatureEditorUiState())
    val uiState: StateFlow<SignatureEditorUiState> = _uiState.asStateFlow()

    fun setSignatureName(name: String) {
        _uiState.update { it.copy(signatureName = name) }
    }

    fun startNewSignature() {
        _uiState.update {
            it.copy(
                editingSignatureId = null,
                signatureName = "",
                statusMessage = null,
                errorMessage = null,
            )
        }
    }

    fun selectForEditing(entity: SavedSignatureEntity, controller: SignaturePadController) {
        val strokes = SignatureJsonCodec.decode(entity.strokesJson)
        controller.transparentPreview = entity.hasTransparentBg
        controller.loadStrokes(strokes)
        _uiState.update {
            it.copy(
                editingSignatureId = entity.id,
                signatureName = entity.name,
                statusMessage = "Loaded \"${entity.name}\"",
                errorMessage = null,
            )
        }
    }

    fun saveSignature(
        strokes: List<SignatureStroke>,
        hasTransparentBg: Boolean,
        saveAsNew: Boolean = false,
    ) {
        if (strokes.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Draw a signature first before saving") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                val targetId = if (saveAsNew) null else _uiState.value.editingSignatureId
                val saved = repository.saveSignature(
                    existingId = targetId,
                    name = _uiState.value.signatureName,
                    strokes = strokes,
                    hasTransparentBg = hasTransparentBg,
                )
                toolboxRepository.recordOperation(
                    toolId = "signature_maker",
                    toolTitle = "Signature Maker",
                    categoryId = ToolCategoryId.PDF,
                    summary = "Saved signature \"${saved.name}\"",
                    outputName = "${saved.name}.png",
                    outputSizeBytes = repository.fileFor(saved).length(),
                )
                saved
            }.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        editingSignatureId = saved.id,
                        signatureName = saved.name,
                        statusMessage = "Saved \"${saved.name}\" locally",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = err.message ?: "Failed to save signature")
                }
            }
        }
    }

    fun renameSignature(entity: SavedSignatureEntity, newName: String) {
        viewModelScope.launch {
            repository.renameSignature(entity, newName)
            if (_uiState.value.editingSignatureId == entity.id) {
                _uiState.update { it.copy(signatureName = newName.trim()) }
            }
            _uiState.update { it.copy(statusMessage = "Renamed signature") }
        }
    }

    fun deleteSignature(entity: SavedSignatureEntity) {
        viewModelScope.launch {
            repository.deleteSignature(entity)
            if (_uiState.value.editingSignatureId == entity.id) {
                _uiState.update { it.copy(editingSignatureId = null, signatureName = "") }
            }
            _uiState.update { it.copy(statusMessage = "Deleted \"${entity.name}\"") }
        }
    }

    fun exportTransparentPngToUri(strokes: List<SignatureStroke>, targetUri: Uri) {
        if (strokes.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Draw a signature first before exporting") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                val bytes = repository.exportTransparentPng(strokes, targetUri)
                toolboxRepository.recordOperation(
                    toolId = "signature_maker",
                    toolTitle = "Export Transparent Signature PNG",
                    categoryId = ToolCategoryId.PDF,
                    summary = "Exported transparent PNG signature",
                    outputName = (_uiState.value.signatureName.ifBlank { "signature" }) + ".png",
                    outputSizeBytes = bytes,
                )
                bytes
            }.onSuccess {
                _uiState.update { it.copy(isBusy = false, statusMessage = "Exported transparent PNG") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Export failed") }
            }
        }
    }

    fun exportSavedPngToUri(entity: SavedSignatureEntity, targetUri: Uri) {
        val strokes = SignatureJsonCodec.decode(entity.strokesJson)
        if (strokes.isNotEmpty()) {
            exportTransparentPngToUri(strokes, targetUri)
        } else {
            viewModelScope.launch {
                runCatching {
                    storageHelper.copyFileToSafUri(repository.fileFor(entity), targetUri)
                }.onSuccess {
                    _uiState.update { it.copy(statusMessage = "Exported \"${entity.name}\" as PNG") }
                }.onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Export failed") }
                }
            }
        }
    }

    fun shareStrokesAsPng(strokes: List<SignatureStroke>) {
        if (strokes.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Draw a signature first before sharing") }
            return
        }
        viewModelScope.launch {
            runCatching {
                val temp = storageHelper.createTempFile("signature_share_", ".png")
                val bmp = repository.processor.rasterizeStrokes(strokes, transparentBackground = true)
                try {
                    temp.outputStream().use { out ->
                        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                    }
                } finally {
                    bmp.recycle()
                }
                val uri = storageHelper.getShareUriForTempFile(temp)
                storageHelper.shareUri(uri, "image/png", "Share Signature PNG")
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Unable to share signature") }
            }
        }
    }

    fun shareSavedSignature(entity: SavedSignatureEntity) {
        runCatching {
            val file = repository.fileFor(entity)
            val uri = storageHelper.getShareUriForTempFile(file)
            storageHelper.shareUri(uri, "image/png", "Share ${entity.name}")
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = err.message ?: "Unable to share file") }
        }
    }

    fun consumeMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    class Factory(
        private val repository: SignatureRepository,
        private val storageHelper: StorageHelper,
        private val toolboxRepository: ToolboxRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SignatureViewModel(repository, storageHelper, toolboxRepository) as T
    }
}
