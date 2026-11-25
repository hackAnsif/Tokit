package com.example.feature.files

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.data.repository.ToolboxRepository
import com.example.core.model.RecentFileItem
import com.example.core.storage.StorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FolderBreadcrumb(
    val uri: Uri,
    val title: String,
)

enum class PendingTreeAction {
    BROWSE_ROOT,
    COPY_FILE,
    MOVE_FILE,
}

data class FilesUiState(
    val breadcrumbs: List<FolderBreadcrumb> = emptyList(),
    val items: List<ManagedFileItem> = emptyList(),
    val recentFiles: List<RecentFileItem> = emptyList(),
    val searchQuery: String = "",
    val typeFilter: FileTypeFilter = FileTypeFilter.ALL,
    val sortField: FileSortField = FileSortField.NAME,
    val ascending: Boolean = true,
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val pendingActionFile: ManagedFileItem? = null,
    val pendingTreeAction: PendingTreeAction = PendingTreeAction.BROWSE_ROOT,
)

class FilesViewModel(
    private val processor: FileManagerProcessor,
    private val storageHelper: StorageHelper,
    private val repository: ToolboxRepository,
) : ViewModel() {

    private val breadcrumbsFlow = MutableStateFlow<List<FolderBreadcrumb>>(emptyList())
    private val rawItemsFlow = MutableStateFlow<List<ManagedFileItem>>(emptyList())
    private val searchQueryFlow = MutableStateFlow("")
    private val filterFlow = MutableStateFlow(FileTypeFilter.ALL)
    private val sortFieldFlow = MutableStateFlow(FileSortField.NAME)
    private val ascendingFlow = MutableStateFlow(true)
    private val isLoadingFlow = MutableStateFlow(false)
    private val statusMessageFlow = MutableStateFlow<String?>(null)
    private val pendingFileFlow = MutableStateFlow<ManagedFileItem?>(null)
    private val pendingTreeActionFlow = MutableStateFlow(PendingTreeAction.BROWSE_ROOT)

    val uiState: StateFlow<FilesUiState> = combine(
        breadcrumbsFlow,
        rawItemsFlow,
        repository.recentFiles,
        searchQueryFlow,
        filterFlow,
        sortFieldFlow,
        ascendingFlow,
        isLoadingFlow,
        statusMessageFlow,
        pendingFileFlow,
        pendingTreeActionFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val crumbs = values[0] as List<FolderBreadcrumb>
        @Suppress("UNCHECKED_CAST")
        val rawItems = values[1] as List<ManagedFileItem>
        @Suppress("UNCHECKED_CAST")
        val recent = values[2] as List<RecentFileItem>
        val query = values[3] as String
        val filter = values[4] as FileTypeFilter
        val sortField = values[5] as FileSortField
        val ascending = values[6] as Boolean
        val loading = values[7] as Boolean
        val status = values[8] as String?
        val pendingFile = values[9] as ManagedFileItem?
        val pendingAction = values[10] as PendingTreeAction

        FilesUiState(
            breadcrumbs = crumbs,
            items = processor.filterAndSort(rawItems, query, filter, sortField, ascending),
            recentFiles = recent,
            searchQuery = query,
            typeFilter = filter,
            sortField = sortField,
            ascending = ascending,
            isLoading = loading,
            statusMessage = status,
            pendingActionFile = pendingFile,
            pendingTreeAction = pendingAction,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FilesUiState(),
    )

    fun onTreePicked(treeUri: Uri) {
        processor.persistTreePermission(treeUri)
        when (pendingTreeActionFlow.value) {
            PendingTreeAction.BROWSE_ROOT -> {
                val title = processor.getFolderTitle(treeUri)
                breadcrumbsFlow.value = listOf(FolderBreadcrumb(treeUri, title))
                loadFolder(treeUri)
            }
            PendingTreeAction.COPY_FILE -> {
                val file = pendingFileFlow.value ?: return
                executeCopyOrMove(file, treeUri, deleteSource = false)
            }
            PendingTreeAction.MOVE_FILE -> {
                val file = pendingFileFlow.value ?: return
                executeCopyOrMove(file, treeUri, deleteSource = true)
            }
        }
        pendingTreeActionFlow.value = PendingTreeAction.BROWSE_ROOT
        pendingFileFlow.value = null
    }

    fun prepareBrowseRoot() {
        pendingTreeActionFlow.value = PendingTreeAction.BROWSE_ROOT
        pendingFileFlow.value = null
    }

    fun prepareCopy(item: ManagedFileItem) {
        pendingTreeActionFlow.value = PendingTreeAction.COPY_FILE
        pendingFileFlow.value = item
    }

    fun prepareMove(item: ManagedFileItem) {
        pendingTreeActionFlow.value = PendingTreeAction.MOVE_FILE
        pendingFileFlow.value = item
    }

    fun openSubfolder(item: ManagedFileItem) {
        if (!item.isDirectory) return
        breadcrumbsFlow.value = breadcrumbsFlow.value + FolderBreadcrumb(item.uri, item.name)
        loadFolder(item.uri)
    }

    fun navigateToBreadcrumb(index: Int) {
        val current = breadcrumbsFlow.value
        if (index !in current.indices) return
        val next = current.take(index + 1)
        breadcrumbsFlow.value = next
        loadFolder(next.last().uri)
    }

    fun navigateUp(): Boolean {
        val current = breadcrumbsFlow.value
        if (current.size <= 1) return false
        val next = current.dropLast(1)
        breadcrumbsFlow.value = next
        loadFolder(next.last().uri)
        return true
    }

    fun refreshCurrentFolder() {
        val current = breadcrumbsFlow.value.lastOrNull() ?: return
        loadFolder(current.uri)
    }

    private fun loadFolder(uri: Uri) {
        viewModelScope.launch {
            isLoadingFlow.value = true
            rawItemsFlow.value = processor.listDirectory(uri)
            isLoadingFlow.value = false
        }
    }

    fun onSearchQueryChange(query: String) {
        searchQueryFlow.value = query
    }

    fun onFilterChange(filter: FileTypeFilter) {
        filterFlow.value = filter
    }

    fun onSortChange(field: FileSortField) {
        if (sortFieldFlow.value == field) {
            ascendingFlow.value = !ascendingFlow.value
        } else {
            sortFieldFlow.value = field
            ascendingFlow.value = true
        }
    }

    fun renameFile(item: ManagedFileItem, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val ok = processor.renameFile(item.uri, trimmed)
            statusMessageFlow.value = if (ok) "Renamed to $trimmed" else "Unable to rename file."
            refreshCurrentFolder()
        }
    }

    fun deleteFile(item: ManagedFileItem) {
        viewModelScope.launch {
            val ok = processor.deleteFile(item.uri)
            statusMessageFlow.value = if (ok) "Deleted ${item.name}" else "Unable to delete file."
            refreshCurrentFolder()
        }
    }

    private fun executeCopyOrMove(item: ManagedFileItem, targetTreeUri: Uri, deleteSource: Boolean) {
        viewModelScope.launch {
            isLoadingFlow.value = true
            val copied = processor.copyFileToFolder(item.uri, item.name, item.mimeType, targetTreeUri)
            if (copied == null) {
                statusMessageFlow.value = "Failed to ${if (deleteSource) "move" else "copy"} ${item.name}"
            } else {
                if (deleteSource) {
                    val deleted = processor.deleteFile(item.uri)
                    statusMessageFlow.value = if (deleted) "Moved ${item.name}" else "Copied ${item.name} (original kept)"
                } else {
                    statusMessageFlow.value = "Copied ${item.name}"
                }
                refreshCurrentFolder()
            }
            isLoadingFlow.value = false
        }
    }

    fun recordOpenedFile(uri: Uri, name: String, mime: String, sizeBytes: Long) {
        viewModelScope.launch {
            repository.recordRecentFile(name, uri.toString(), mime, sizeBytes)
        }
    }

    fun queryPickedSingleFile(uri: Uri): ManagedFileItem {
        val info = storageHelper.queryFileInfo(uri)
        return ManagedFileItem(
            uri = uri,
            name = info.displayName,
            isDirectory = false,
            mimeType = info.mimeType,
            sizeBytes = info.sizeBytes,
            lastModified = System.currentTimeMillis(),
        )
    }

    fun consumeStatusMessage() {
        statusMessageFlow.value = null
    }

    class Factory(
        private val processor: FileManagerProcessor,
        private val storageHelper: StorageHelper,
        private val repository: ToolboxRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            FilesViewModel(processor, storageHelper, repository) as T
    }
}
