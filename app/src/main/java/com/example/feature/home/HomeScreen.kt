package com.example.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.catalog.ToolCatalog
import com.example.core.model.OperationRecord
import com.example.core.model.RecentFileItem
import com.example.core.model.ToolCategoryId
import com.example.core.model.ToolDefinition
import com.example.core.ui.components.EmptyStateCard
import com.example.core.ui.components.HeroIdentityBanner
import com.example.core.ui.components.OmniSearchBar
import com.example.core.ui.components.QuickToolTile
import com.example.core.ui.components.SectionHeader
import com.example.core.ui.components.ToolCategoryCard
import com.example.core.ui.components.ToolListCard
import com.example.core.ui.components.formatReadableBytes
import com.example.core.ui.components.recentFileIcon
import com.example.ui.theme.LocalOmniKitColors
import java.text.DateFormat
import java.util.Date

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenTool: (ToolDefinition) -> Unit,
    onOpenCategory: (ToolCategoryId) -> Unit,
    onOpenFilesTab: () -> Unit,
    onOpenHistoryTab: () -> Unit,
    onOpenFavoritesTab: () -> Unit,
    onOpenRecentFile: (RecentFileItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val gridColumns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_screen_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(key = "hero_banner") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    HeroIdentityBanner(
                        greeting = state.greeting,
                        modifier = Modifier.widthIn(max = 900.dp),
                    )
                }
            }

            item(key = "search_bar") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    OmniSearchBar(
                        query = state.searchQuery,
                        onQueryChange = viewModel::onSearchQueryChange,
                        modifier = Modifier.widthIn(max = 900.dp),
                    )
                }
            }

            if (state.searchQuery.isNotBlank()) {
                item(key = "search_results_header") {
                    Text(
                        text = if (state.searchResults.isEmpty()) {
                            "Search results"
                        } else {
                            "${state.searchResults.size} matching tool${if (state.searchResults.size == 1) "" else "s"}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }

                if (state.searchResults.isEmpty()) {
                    item(key = "search_empty") {
                        EmptyStateCard(
                            icon = Icons.Filled.SearchOff,
                            title = stringResource(R.string.search_empty_title),
                            subtitle = stringResource(R.string.search_empty_subtitle),
                        )
                    }
                } else {
                    items(
                        items = state.searchResults,
                        key = { "search_${it.id}" },
                    ) { tool ->
                        ToolListCard(
                            tool = tool,
                            isFavorite = tool.id in state.favoriteToolIds,
                            onClick = {
                                viewModel.recordToolOpened(tool.id)
                                onOpenTool(tool)
                            },
                            onToggleFavorite = { viewModel.toggleFavorite(tool.id) },
                        )
                    }
                }
            } else {
                // Quick Access to Favorite Tools
                item(key = "favorites_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = stringResource(R.string.section_favorites),
                            actionLabel = stringResource(R.string.action_see_all),
                            onActionClick = onOpenFavoritesTab,
                        )
                        AnimatedVisibility(
                            visible = state.favoriteTools.isNotEmpty(),
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    items = state.favoriteTools,
                                    key = { "fav_quick_${it.id}" },
                                ) { tool ->
                                    QuickToolTile(
                                        tool = tool,
                                        onClick = {
                                            viewModel.recordToolOpened(tool.id)
                                            onOpenTool(tool)
                                        },
                                    )
                                }
                            }
                        }
                        if (state.favoriteTools.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Filled.StarOutline,
                                title = stringResource(R.string.empty_favorites_title),
                                subtitle = stringResource(R.string.empty_favorites_subtitle),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(onClick = onOpenFavoritesTab),
                            )
                        }
                    }
                }

                // Frequently Used / Quick Everyday Tools
                item(key = "frequent_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = stringResource(
                                if (state.hasRecordedUsage) R.string.section_frequent_used else R.string.section_frequent,
                            ),
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = state.frequentTools,
                                key = { "freq_${it.id}" },
                            ) { tool ->
                                QuickToolTile(
                                    tool = tool,
                                    onClick = {
                                        viewModel.recordToolOpened(tool.id)
                                        onOpenTool(tool)
                                    },
                                )
                            }
                        }
                    }
                }

                // Eight Main Tool Categories
                item(key = "categories_header") {
                    SectionHeader(title = stringResource(R.string.section_categories))
                }

                val rows = state.categories.chunked(gridColumns)
                items(
                    items = rows,
                    key = { row -> row.joinToString("_") { it.id.name } },
                ) { rowCategories ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        rowCategories.forEach { category ->
                            ToolCategoryCard(
                                category = category,
                                toolCount = ToolCatalog.toolsForCategory(category.id).size,
                                onClick = { onOpenCategory(category.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(gridColumns - rowCategories.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                // Recent Files
                item(key = "recent_files_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = stringResource(R.string.section_recent_files),
                            actionLabel = stringResource(R.string.action_see_all),
                            onActionClick = onOpenFilesTab,
                        )
                        if (state.recentFiles.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Filled.FolderOpen,
                                title = stringResource(R.string.empty_recent_files_title),
                                subtitle = stringResource(R.string.empty_recent_files_subtitle),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(onClick = onOpenFilesTab),
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.recentFiles.forEach { file ->
                                    RecentFileRowCard(file = file, onClick = { onOpenRecentFile(file) })
                                }
                            }
                        }
                    }
                }

                // Recent Operations
                item(key = "recent_ops_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = stringResource(R.string.section_recent_operations),
                            actionLabel = stringResource(R.string.action_see_all),
                            onActionClick = onOpenHistoryTab,
                        )
                        if (state.recentOperations.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Filled.History,
                                title = stringResource(R.string.empty_recent_ops_title),
                                subtitle = stringResource(R.string.empty_recent_ops_subtitle),
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.recentOperations.forEach { op ->
                                    RecentOperationRowCard(operation = op, onClick = onOpenHistoryTab)
                                }
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun RecentFileRowCard(
    file: RecentFileItem,
    onClick: () -> Unit,
) {
    val extColors = LocalOmniKitColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extColors.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = recentFileIcon(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatReadableBytes(file.sizeBytes)} • ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(file.lastOpenedAt))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun RecentOperationRowCard(
    operation: OperationRecord,
    onClick: () -> Unit,
) {
    val extColors = LocalOmniKitColors.current
    val category = ToolCatalog.categoryById(operation.categoryId)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extColors.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(category.accentColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    tint = category.accentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = operation.toolTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = operation.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
