package com.example.feature.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class FileSortField { NAME, DATE, SIZE }
enum class FileTypeFilter(val label: String) {
    ALL("All"),
    DOCUMENTS("Docs"),
    IMAGES("Images"),
    ARCHIVES("ZIP"),
    MEDIA("Audio/Video"),
}

data class ManagedFileItem(
    val uri: Uri,
    val name: String,
    val isDirectory: Boolean,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModified: Long,
)

class FileManagerProcessor(private val context: Context) {

    fun persistTreePermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }
    }

    suspend fun listDirectory(dirUri: Uri): List<ManagedFileItem> = withContext(Dispatchers.IO) {
        val doc = DocumentFile.fromTreeUri(context, dirUri)
            ?: DocumentFile.fromSingleUri(context, dirUri)
            ?: return@withContext emptyList()
        doc.listFiles().mapNotNull { child ->
            val name = child.name ?: return@mapNotNull null
            ManagedFileItem(
                uri = child.uri,
                name = name,
                isDirectory = child.isDirectory,
                mimeType = child.type ?: guessMimeType(name),
                sizeBytes = if (child.isDirectory) 0L else child.length(),
                lastModified = child.lastModified(),
            )
        }
    }

    fun getFolderTitle(dirUri: Uri): String {
        val doc = DocumentFile.fromTreeUri(context, dirUri)
        return doc?.name ?: "Selected Folder"
    }

    suspend fun renameFile(fileUri: Uri, newName: String): Boolean = withContext(Dispatchers.IO) {
        val doc = DocumentFile.fromSingleUri(context, fileUri) ?: return@withContext false
        doc.renameTo(newName)
    }

    suspend fun deleteFile(fileUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val doc = DocumentFile.fromSingleUri(context, fileUri) ?: return@withContext false
        doc.delete()
    }

    suspend fun copyFileToFolder(
        sourceUri: Uri,
        sourceName: String,
        mimeType: String,
        targetTreeUri: Uri,
    ): Uri? = withContext(Dispatchers.IO) {
        val targetDir = DocumentFile.fromTreeUri(context, targetTreeUri) ?: return@withContext null
        val created = targetDir.createFile(mimeType, sourceName) ?: return@withContext null
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            context.contentResolver.openOutputStream(created.uri)?.use { output ->
                input.copyTo(output, 16 * 1024)
            } ?: return@withContext null
        } ?: return@withContext null
        created.uri
    }

    fun filterAndSort(
        items: List<ManagedFileItem>,
        query: String,
        filter: FileTypeFilter,
        sortField: FileSortField,
        ascending: Boolean,
    ): List<ManagedFileItem> {
        val q = query.trim().lowercase()
        val filtered = items.filter { item ->
            val matchesQuery = q.isEmpty() || item.name.lowercase().contains(q)
            val matchesFilter = item.isDirectory || matchesTypeFilter(item, filter)
            matchesQuery && matchesFilter
        }
        val comparator = when (sortField) {
            FileSortField.NAME -> compareBy<ManagedFileItem> { !it.isDirectory }.thenBy { it.name.lowercase() }
            FileSortField.DATE -> compareBy<ManagedFileItem> { !it.isDirectory }.thenBy { it.lastModified }
            FileSortField.SIZE -> compareBy<ManagedFileItem> { !it.isDirectory }.thenBy { it.sizeBytes }
        }
        val sorted = filtered.sortedWith(comparator)
        return if (ascending) sorted else sorted.sortedWith(
            compareBy<ManagedFileItem> { !it.isDirectory }.thenByDescending {
                when (sortField) {
                    FileSortField.NAME -> it.name.lowercase()
                    FileSortField.DATE -> it.lastModified.toString().padStart(20, '0')
                    FileSortField.SIZE -> it.sizeBytes.toString().padStart(20, '0')
                }
            },
        )
    }

    private fun matchesTypeFilter(item: ManagedFileItem, filter: FileTypeFilter): Boolean {
        val lowerName = item.name.lowercase()
        val mime = item.mimeType.lowercase()
        return when (filter) {
            FileTypeFilter.ALL -> true
            FileTypeFilter.DOCUMENTS -> mime.contains("pdf") || mime.startsWith("text/") ||
                lowerName.endsWith(".pdf") || lowerName.endsWith(".txt") || lowerName.endsWith(".csv")
            FileTypeFilter.IMAGES -> mime.startsWith("image/") ||
                lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                lowerName.endsWith(".png") || lowerName.endsWith(".webp") || lowerName.endsWith(".bmp")
            FileTypeFilter.ARCHIVES -> mime.contains("zip") || lowerName.endsWith(".zip")
            FileTypeFilter.MEDIA -> mime.startsWith("video/") || mime.startsWith("audio/") ||
                lowerName.endsWith(".mp4") || lowerName.endsWith(".mp3") ||
                lowerName.endsWith(".wav") || lowerName.endsWith(".m4a") || lowerName.endsWith(".ogg")
        }
    }

    companion object {
        fun guessMimeType(name: String): String {
            val lower = name.lowercase()
            return when {
                lower.endsWith(".pdf") -> "application/pdf"
                lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
                lower.endsWith(".png") -> "image/png"
                lower.endsWith(".webp") -> "image/webp"
                lower.endsWith(".bmp") -> "image/bmp"
                lower.endsWith(".txt") || lower.endsWith(".log") -> "text/plain"
                lower.endsWith(".csv") -> "text/csv"
                lower.endsWith(".zip") -> "application/zip"
                lower.endsWith(".mp4") -> "video/mp4"
                lower.endsWith(".mp3") -> "audio/mpeg"
                lower.endsWith(".wav") -> "audio/wav"
                lower.endsWith(".m4a") -> "audio/mp4"
                lower.endsWith(".ogg") -> "audio/ogg"
                lower.endsWith(".aac") -> "audio/aac"
                else -> "application/octet-stream"
            }
        }
    }
}
