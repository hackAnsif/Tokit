package com.example.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.catalog.ToolCatalog
import com.example.core.data.repository.ToolboxRepository
import com.example.core.model.OperationRecord
import com.example.core.model.RecentFileItem
import com.example.core.model.ToolCategory
import com.example.core.model.ToolDefinition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class HomeUiState(
    val greeting: String = "Welcome to OMNIKIT",
    val searchQuery: String = "",
    val searchResults: List<ToolDefinition> = emptyList(),
    val favoriteTools: List<ToolDefinition> = emptyList(),
    val favoriteToolIds: Set<String> = emptySet(),
    val frequentTools: List<ToolDefinition> = ToolCatalog.defaultQuickTools(),
    val hasRecordedUsage: Boolean = false,
    val categories: List<ToolCategory> = ToolCatalog.categories,
    val recentFiles: List<RecentFileItem> = emptyList(),
    val recentOperations: List<OperationRecord> = emptyList(),
)

class HomeViewModel(
    private val repository: ToolboxRepository,
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")

    val uiState: StateFlow<HomeUiState> = combine(
        searchQueryFlow,
        repository.favoriteTools,
        repository.favoriteToolIds,
        repository.frequentlyUsedTools,
        repository.recentFiles,
        repository.recentOperations,
    ) { values ->
        val query = values[0] as String
        @Suppress("UNCHECKED_CAST")
        val favorites = values[1] as List<ToolDefinition>
        @Suppress("UNCHECKED_CAST")
        val favoriteIds = values[2] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val usedTools = values[3] as List<ToolDefinition>
        @Suppress("UNCHECKED_CAST")
        val recentFiles = values[4] as List<RecentFileItem>
        @Suppress("UNCHECKED_CAST")
        val recentOps = values[5] as List<OperationRecord>

        HomeUiState(
            greeting = timeGreeting(),
            searchQuery = query,
            searchResults = ToolCatalog.searchTools(query),
            favoriteTools = favorites,
            favoriteToolIds = favoriteIds,
            frequentTools = if (usedTools.isNotEmpty()) usedTools else ToolCatalog.defaultQuickTools(),
            hasRecordedUsage = usedTools.isNotEmpty(),
            categories = ToolCatalog.categories,
            recentFiles = recentFiles,
            recentOperations = recentOps,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState(greeting = timeGreeting()),
    )

    fun onSearchQueryChange(query: String) {
        searchQueryFlow.value = query
    }

    fun toggleFavorite(toolId: String) {
        viewModelScope.launch {
            repository.toggleFavorite(toolId)
        }
    }

    fun recordToolOpened(toolId: String) {
        viewModelScope.launch {
            repository.recordToolOpened(toolId)
        }
    }

    private fun timeGreeting(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Ready offline"
        }
    }

    class Factory(private val repository: ToolboxRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HomeViewModel(repository) as T
    }
}
