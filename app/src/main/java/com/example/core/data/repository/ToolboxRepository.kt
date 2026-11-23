package com.example.core.data.repository

import com.example.core.catalog.ToolCatalog
import com.example.core.data.local.OperationHistoryDao
import com.example.core.data.local.OperationHistoryEntity
import com.example.core.data.local.RecentFileDao
import com.example.core.data.local.RecentFileEntity
import com.example.core.data.local.ToolUsageDao
import com.example.core.data.local.ToolUsageEntity
import com.example.core.model.OperationRecord
import com.example.core.model.RecentFileItem
import com.example.core.model.ToolCategoryId
import com.example.core.model.ToolDefinition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ToolboxRepository(
    private val toolUsageDao: ToolUsageDao,
    private val operationHistoryDao: OperationHistoryDao,
    private val recentFileDao: RecentFileDao,
) {

    val favoriteToolIds: Flow<Set<String>> =
        toolUsageDao.observeFavorites().map { list -> list.map { it.toolId }.toSet() }

    val favoriteTools: Flow<List<ToolDefinition>> =
        toolUsageDao.observeFavorites().map { list ->
            list.mapNotNull { ToolCatalog.toolById(it.toolId) }
        }

    val frequentlyUsedTools: Flow<List<ToolDefinition>> =
        toolUsageDao.observeFrequentlyUsed(limit = 6).map { list ->
            list.mapNotNull { ToolCatalog.toolById(it.toolId) }
        }

    val recentFiles: Flow<List<RecentFileItem>> =
        recentFileDao.observeRecent(limit = 6).map { rows ->
            rows.map {
                RecentFileItem(
                    id = it.id,
                    displayName = it.displayName,
                    uriString = it.uriString,
                    mimeType = it.mimeType,
                    sizeBytes = it.sizeBytes,
                    lastOpenedAt = it.lastOpenedAt,
                )
            }
        }

    val recentOperations: Flow<List<OperationRecord>> =
        operationHistoryDao.observeRecent(limit = 5).map { rows -> rows.map { it.toDomain() } }

    val allOperations: Flow<List<OperationRecord>> =
        operationHistoryDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun toggleFavorite(toolId: String) {
        val current = toolUsageDao.getUsage(toolId)
        val updated = if (current == null) {
            ToolUsageEntity(toolId = toolId, isFavorite = true, useCount = 0, lastUsedAt = 0L)
        } else {
            current.copy(isFavorite = !current.isFavorite)
        }
        toolUsageDao.upsert(updated)
    }

    suspend fun recordToolOpened(toolId: String) {
        val current = toolUsageDao.getUsage(toolId)
        val now = System.currentTimeMillis()
        val updated = if (current == null) {
            ToolUsageEntity(toolId = toolId, isFavorite = false, useCount = 1, lastUsedAt = now)
        } else {
            current.copy(useCount = current.useCount + 1, lastUsedAt = now)
        }
        toolUsageDao.upsert(updated)
    }

    suspend fun recordOperation(
        toolId: String,
        toolTitle: String,
        categoryId: ToolCategoryId,
        summary: String,
        outputName: String? = null,
        outputSizeBytes: Long? = null,
    ) {
        operationHistoryDao.insert(
            OperationHistoryEntity(
                toolId = toolId,
                toolTitle = toolTitle,
                categoryName = categoryId.name,
                summary = summary,
                outputName = outputName,
                outputSizeBytes = outputSizeBytes,
                timestamp = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun recordRecentFile(
        displayName: String,
        uriString: String,
        mimeType: String,
        sizeBytes: Long,
    ) {
        recentFileDao.deleteByUri(uriString)
        recentFileDao.insert(
            RecentFileEntity(
                displayName = displayName,
                uriString = uriString,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                lastOpenedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clearHistory() {
        operationHistoryDao.clearAll()
    }

    suspend fun clearRecentFiles() {
        recentFileDao.clearAll()
    }

    private fun OperationHistoryEntity.toDomain(): OperationRecord =
        OperationRecord(
            id = id,
            toolId = toolId,
            toolTitle = toolTitle,
            categoryId = ToolCategoryId.entries.firstOrNull { it.name == categoryName } ?: ToolCategoryId.FILES,
            summary = summary,
            outputName = outputName,
            outputSizeBytes = outputSizeBytes,
            timestamp = timestamp,
        )
}
