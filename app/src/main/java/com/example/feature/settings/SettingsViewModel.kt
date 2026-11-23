package com.example.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.data.repository.OutputFolderOption
import com.example.core.data.repository.SettingsRepository
import com.example.core.data.repository.ToolboxRepository
import com.example.core.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val outputFolder: OutputFolderOption = OutputFolderOption.DOCUMENTS,
    val tempCacheBytes: Long = 0L,
    val statusMessage: String? = null,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val toolboxRepository: ToolboxRepository,
) : ViewModel() {

    private val tempCacheBytesFlow = MutableStateFlow(0L)
    private val statusMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.themeMode,
        settingsRepository.outputFolder,
        tempCacheBytesFlow,
        statusMessageFlow,
    ) { themeMode, outputFolder, cacheBytes, status ->
        SettingsUiState(
            themeMode = themeMode,
            outputFolder = outputFolder,
            tempCacheBytes = cacheBytes,
            statusMessage = status,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState(),
    )

    init {
        refreshCacheSize()
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            tempCacheBytesFlow.value = settingsRepository.calculateTempCacheSizeBytes()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun setOutputFolder(option: OutputFolderOption) {
        viewModelScope.launch {
            settingsRepository.setOutputFolder(option)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            toolboxRepository.clearHistory()
            toolboxRepository.clearRecentFiles()
            statusMessageFlow.value = "Processing history cleared."
        }
    }

    fun clearTempFiles() {
        viewModelScope.launch {
            val freed = settingsRepository.clearTempFiles()
            tempCacheBytesFlow.value = settingsRepository.calculateTempCacheSizeBytes()
            statusMessageFlow.value = if (freed > 0L) {
                "Temporary files cleared."
            } else {
                "Temporary cache is already clean."
            }
        }
    }

    fun consumeStatusMessage() {
        statusMessageFlow.value = null
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val toolboxRepository: ToolboxRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(settingsRepository, toolboxRepository) as T
    }
}
