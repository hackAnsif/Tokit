package com.example.core.model

import androidx.compose.ui.graphics.Color

enum class ThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}

enum class ToolCategoryId {
    PDF,
    IMAGE,
    SCANNER,
    FILES,
    ZIP,
    QR,
    TEXT,
    CALCULATOR,
    NOTES,
}

enum class ToolIconType {
    PDF_COMPRESS,
    PDF_MERGE,
    PDF_SPLIT,
    PDF_FROM_IMAGES,
    PDF_TO_JPG,
    PDF_SIGN,
    PDF_ROTATE,
    PDF_VIEWER,
    SIGNATURE_MAKER,
    IMAGE_COMPRESS,
    IMAGE_TARGET_KB,
    IMAGE_RESIZE,
    IMAGE_CROP,
    IMAGE_ROTATE,
    IMAGE_CONVERT,
    IMAGE_STRIP_EXIF,
    IMAGE_PASSPORT,
    SCAN_DOCUMENT,
    FILE_BROWSE,
    FILE_RECENT,
    ZIP_EXTRACT,
    ZIP_CREATE,
    QR_GENERATE,
    QR_SCAN,
    TEXT_EDITOR,
    TEXT_CASE,
    TEXT_CLEANUP,
    CALC_ARITHMETIC,
    CALC_SCIENTIFIC,
    UNIT_CONVERTER,
    DATE_CALCULATOR,
    NOTES_ORGANIZER,
    NOTE_RICH_EDITOR,
    TODO_LIST,
    SHOPPING_LIST,
    REMINDER,
}

data class ToolCategory(
    val id: ToolCategoryId,
    val title: String,
    val shortTitle: String,
    val subtitle: String,
    val accentColor: Color,
    val scheduledStep: Int,
)

data class ToolDefinition(
    val id: String,
    val title: String,
    val shortTitle: String,
    val subtitle: String,
    val categoryId: ToolCategoryId,
    val iconType: ToolIconType,
    val keywords: List<String>,
    val scheduledStep: Int,
    val workflowSummary: String,
    val isQuickDefault: Boolean = false,
)

data class RecentFileItem(
    val id: Long = 0L,
    val displayName: String,
    val uriString: String,
    val mimeType: String,
    val sizeBytes: Long,
    val lastOpenedAt: Long,
)

data class OperationRecord(
    val id: Long = 0L,
    val toolId: String,
    val toolTitle: String,
    val categoryId: ToolCategoryId,
    val summary: String,
    val outputName: String?,
    val outputSizeBytes: Long?,
    val timestamp: Long,
)

data class SupportedFormatGroup(
    val moduleName: String,
    val formats: String,
    val notes: String,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
