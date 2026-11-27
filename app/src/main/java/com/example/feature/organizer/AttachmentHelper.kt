package com.example.feature.organizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.core.data.local.NoteAttachmentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max

class AttachmentHelper(private val context: Context) {

    fun folderForNote(noteId: Long): File =
        File(File(context.filesDir, "note_attachments"), noteId.toString()).apply { mkdirs() }

    suspend fun copyUriToPrivateAttachment(noteId: Long, uri: Uri): NoteAttachmentEntity =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            var displayName = "attachment_${System.currentTimeMillis()}"
            var sizeBytes = -1L
            resolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) c.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                }
            }
            val mimeType = resolver.getType(uri) ?: guessMimeFromName(displayName)
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val uniqueName = "${UUID.randomUUID().toString().take(8)}_$safeName"
            val destFile = File(folderForNote(noteId), uniqueName)

            resolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            } ?: error("Cannot read selected file")

            val actualSize = if (sizeBytes > 0) sizeBytes else destFile.length()
            NoteAttachmentEntity(
                noteId = noteId,
                displayName = displayName,
                mimeType = mimeType,
                sizeBytes = actualSize,
                internalPath = destFile.absolutePath,
                addedAt = System.currentTimeMillis(),
            )
        }

    fun getFileProviderUri(attachment: NoteAttachmentEntity): Uri {
        val file = File(attachment.internalPath)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun loadImageThumbnail(attachment: NoteAttachmentEntity, maxDim: Int = 360): Bitmap? =
        withContext(Dispatchers.IO) {
            if (!attachment.mimeType.startsWith("image/")) return@withContext null
            val file = File(attachment.internalPath)
            if (!file.exists()) return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = max(1, sample) }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }

    fun deleteAttachmentFile(internalPath: String) {
        runCatching { File(internalPath).delete() }
    }

    fun deleteNoteAttachmentFolder(noteId: Long) {
        runCatching {
            val dir = File(File(context.filesDir, "note_attachments"), noteId.toString())
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    private fun guessMimeFromName(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".txt") -> "text/plain"
            lower.endsWith(".csv") -> "text/csv"
            lower.endsWith(".html") || lower.endsWith(".htm") -> "text/html"
            lower.endsWith(".zip") -> "application/zip"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".mp4") -> "video/mp4"
            else -> "application/octet-stream"
        }
    }
}
