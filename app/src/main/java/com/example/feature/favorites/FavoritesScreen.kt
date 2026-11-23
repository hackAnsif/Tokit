package com.example.feature.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.model.ToolDefinition
import com.example.core.ui.components.EmptyStateCard
import com.example.core.ui.components.SectionHeader
import com.example.core.ui.components.ToolListCard

@Composable
fun FavoritesScreen(
    viewModel: FavoritesViewModel,
    onOpenTool: (ToolDefinition) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val otherTools = state.allTools.filter { it.id !in state.favoriteIds }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("favorites_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "favorites_header") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.nav_favorites),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Pin the everyday tools you use most",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.favoriteTools.isEmpty()) {
            item(key = "favorites_empty") {
                EmptyStateCard(
                    icon = Icons.Filled.StarOutline,
                    title = stringResource(R.string.empty_favorites_title),
                    subtitle = stringResource(R.string.empty_favorites_subtitle),
                )
            }
        } else {
            item(key = "pinned_header") {
                SectionHeader(title = "Pinned (${state.favoriteTools.size})")
            }
            items(
                items = state.favoriteTools,
                key = { "pinned_${it.id}" },
            ) { tool ->
                ToolListCard(
                    tool = tool,
                    isFavorite = true,
                    onClick = {
                        viewModel.recordToolOpened(tool.id)
                        onOpenTool(tool)
                    },
                    onToggleFavorite = { viewModel.toggleFavorite(tool.id) },
                )
            }
        }

        item(key = "browse_all_header") {
            SectionHeader(title = "All Tools (${otherTools.size})")
        }

        items(
            items = otherTools,
            key = { "all_${it.id}" },
        ) { tool ->
            ToolListCard(
                tool = tool,
                isFavorite = false,
                onClick = {
                    viewModel.recordToolOpened(tool.id)
                    onOpenTool(tool)
                },
                onToggleFavorite = { viewModel.toggleFavorite(tool.id) },
            )
        }
    }
}
