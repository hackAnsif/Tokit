package com.example.feature.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.catalog.ToolCatalog
import com.example.core.data.repository.ToolboxRepository
import com.example.core.model.ToolDefinition
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FavoritesUiState(
    val favoriteTools: List<ToolDefinition> = emptyList(),
    val favoriteIds: Set<String> = emptySet(),
    val allTools: List<ToolDefinition> = ToolCatalog.tools,
)

class FavoritesViewModel(
    private val repository: ToolboxRepository,
) : ViewModel() {

    val uiState: StateFlow<FavoritesUiState> = combine(
        repository.favoriteTools,
        repository.favoriteToolIds,
    ) { tools, ids ->
        FavoritesUiState(
            favoriteTools = tools,
            favoriteIds = ids,
            allTools = ToolCatalog.tools,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FavoritesUiState(),
    )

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

    class Factory(private val repository: ToolboxRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            FavoritesViewModel(repository) as T
    }
}
