package com.example.core.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.core.data.repository.OutputFolderOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream

data class SafFileInfo(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
)

data class SavedOutput(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val locationLabel: String,
)

class StorageHelper(private val context: Context) {

    fun queryFileInfo(uri: Uri): SafFileInfo {
        var name = "file"
        var size = -1L
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.let { name = it }
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        if (size < 0L) {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length >= 0) size = afd.length
                }
            }
        }
        return SafFileInfo(
            uri = uri,
            displayName = name,
            sizeBytes = size.coerceAtLeast(0L),
            mimeType = mime,
        )
    }

    fun openInputStream(uri: Uri): InputStream? =
        context.contentResolver.openInputStream(uri)

    suspend fun copyUriToTempFile(uri: Uri, prefix: String = "tokit_", suffix: String = ".tmp"): File =
        withContext(Dispatchers.IO) {
            val tempDir = File(context.cacheDir, "tokit_tmp").apply { mkdirs() }
            val outFile = File.createTempFile(prefix, suffix, tempDir)
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            } ?: throw IllegalStateException("Unable to open selected file")
            outFile
        }

    fun createTempFile(prefix: String = "tokit_", suffix: String = ".tmp"): File {
        val tempDir = File(context.cacheDir, "tokit_tmp").apply { mkdirs() }
        return File.createTempFile(prefix, suffix, tempDir)
    }

    suspend fun saveFileToUserOutput(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        folderOption: OutputFolderOption,
    ): SavedOutput = withContext(Dispatchers.IO) {
        saveStreamToUserOutput(
            fileName = fileName,
            mimeType = mimeType,
            folderOption = folderOption,
        ) { out ->
            sourceFile.inputStream().use { input -> input.copyTo(out, 16 * 1024) }
        }
    }

    suspend fun saveBytesToUserOutput(
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        folderOption: OutputFolderOption,
    ): SavedOutput = withContext(Dispatchers.IO) {
        saveStreamToUserOutput(
            fileName = fileName,
            mimeType = mimeType,
            folderOption = folderOption,
        ) { out ->
            out.write(bytes)
        }
    }

    private fun saveStreamToUserOutput(
        fileName: String,
        mimeType: String,
        folderOption: OutputFolderOption,
        writer: (OutputStream) -> Unit,
    ): SavedOutput {
        val sanitizedName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val isImage = mimeType.startsWith("image/")
            val collection = when {
                isImage -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                folderOption == OutputFolderOption.DOWNLOADS -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
                else -> MediaStore.Files.getContentUri("external")
            }
            val relPath = when {
                isImage -> "${Environment.DIRECTORY_PICTURES}/ToKit"
                folderOption == OutputFolderOption.DOWNLOADS -> "${Environment.DIRECTORY_DOWNLOADS}/ToKit"
                else -> "${Environment.DIRECTORY_DOCUMENTS}/ToKit"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, sanitizedName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Could not create destination file in MediaStore")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    writer(out)
                } ?: throw IllegalStateException("Failed to write output file")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                val info = queryFileInfo(uri)
                return SavedOutput(
                    uri = uri,
                    displayName = info.displayName,
                    mimeType = mimeType,
                    sizeBytes = info.sizeBytes,
                    locationLabel = relPath,
                )
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
        } else {
            // API 26-28 fallback: save inside app-external files directory and expose via FileProvider
            val baseDir = context.getExternalFilesDir(
                if (mimeType.startsWith("image/")) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOCUMENTS,
            ) ?: context.filesDir
            val outDir = File(baseDir, "ToKit").apply { mkdirs() }
            val target = uniqueFile(outDir, sanitizedName)
            target.outputStream().use { out -> writer(out) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
            return SavedOutput(
                uri = uri,
                displayName = target.name,
                mimeType = mimeType,
                sizeBytes = target.length(),
                locationLabel = "ToKit/${target.name}",
            )
        }
    }

    suspend fun copyFileToSafUri(sourceFile: File, targetUri: Uri): Long = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            sourceFile.inputStream().use { input -> input.copyTo(out, 16 * 1024) }
        } ?: throw IllegalStateException("Unable to write to chosen location")
        sourceFile.length()
    }

    fun getShareUriForTempFile(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun shareUri(uri: Uri, mimeType: String, title: String = "Share file") {
        runCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }

    fun shareMultipleUris(uris: List<Uri>, mimeType: String = "*/*", title: String = "Share files") {
        if (uris.isEmpty()) return
        runCatching {
            val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }

    fun shareText(text: String, subject: String = "Shared from ToKit") {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(intent, subject).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }

    fun openWithExternalApp(uri: Uri, mimeType: String): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Open with").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$index$ext")
            index++
        }
        return candidate
    }
}
