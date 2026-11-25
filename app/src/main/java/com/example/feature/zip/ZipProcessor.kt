package com.example.feature.zip

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.core.storage.StorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

data class ZipEntryInfo(
    val name: String,
    val sanitizedPath: String,
    val isDirectory: Boolean,
    val compressedSize: Long,
    val uncompressedSize: Long,
)

data class ZipExtractResult(
    val extractedCount: Int,
    val totalExtractedBytes: Long,
    val skippedUnsafeCount: Int,
)

class ZipProcessor(
    private val context: Context,
    private val storageHelper: StorageHelper,
) {
    companion object {
        const val MAX_TOTAL_EXTRACT_BYTES = 512L * 1024L * 1024L // 512 MB cap
        const val MAX_ENTRY_COUNT = 5000
        const val MAX_SUSPICIOUS_RATIO = 120.0

        /**
         * Validates and normalizes an archive entry path against Zip Slip and path traversal.
         * Returns null if the entry is unsafe.
         */
        fun sanitizeZipEntryPath(rawName: String): String? {
            if (rawName.isBlank()) return null
            val normalized = rawName.replace('\\', '/').trimStart('/')
            if (normalized.isEmpty() || normalized.contains(':')) return null
            val segments = normalized.split('/').filter { it.isNotEmpty() && it != "." }
            if (segments.isEmpty()) return null
            if (segments.any { it == ".." }) return null
            val safe = segments.joinToString("/")
            // Double check canonical resolution inside a virtual root
            val virtualRoot = File("/virtual_zip_root")
            val resolved = File(virtualRoot, safe)
            val rootPath = virtualRoot.canonicalPath
            val targetPath = resolved.canonicalPath
            if (targetPath != rootPath && !targetPath.startsWith("$rootPath${File.separator}")) {
                return null
            }
            return safe
        }
    }

    suspend fun inspectZip(uri: Uri): List<ZipEntryInfo> = withContext(Dispatchers.IO) {
        val entries = mutableListOf<ZipEntryInfo>()
        context.contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(BufferedInputStream(raw)).use { zis ->
                var count = 0
                while (true) {
                    coroutineContext.ensureActive()
                    val entry = zis.nextEntry ?: break
                    count++
                    if (count > MAX_ENTRY_COUNT) {
                        error("Archive exceeds maximum safe entry limit ($MAX_ENTRY_COUNT entries)")
                    }
                    val safe = sanitizeZipEntryPath(entry.name)
                    if (safe != null) {
                        entries.add(
                            ZipEntryInfo(
                                name = entry.name,
                                sanitizedPath = safe,
                                isDirectory = entry.isDirectory,
                                compressedSize = entry.compressedSize.coerceAtLeast(0L),
                                uncompressedSize = entry.size.coerceAtLeast(0L),
                            ),
                        )
                    }
                    zis.closeEntry()
                }
            }
        } ?: throw IllegalStateException("Unable to open ZIP archive")
        entries
    }

    suspend fun extractZipToSafFolder(
        zipUri: Uri,
        targetTreeUri: Uri,
        selectedPaths: Set<String>?, // null = extract all
        onProgress: (Float) -> Unit,
    ): ZipExtractResult = withContext(Dispatchers.IO) {
        val rootDoc = DocumentFile.fromTreeUri(context, targetTreeUri)
            ?: throw IllegalStateException("Invalid target folder")
        var extractedCount = 0
        var totalBytes = 0L
        var skippedUnsafe = 0
        var processedEntries = 0

        context.contentResolver.openInputStream(zipUri)?.use { raw ->
            ZipInputStream(BufferedInputStream(raw)).use { zis ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val entry = zis.nextEntry ?: break
                    processedEntries++
                    if (processedEntries > MAX_ENTRY_COUNT) {
                        error("Extraction aborted: archive exceeds $MAX_ENTRY_COUNT entries")
                    }

                    val safePath = sanitizeZipEntryPath(entry.name)
                    if (safePath == null) {
                        skippedUnsafe++
                        zis.closeEntry()
                        continue
                    }

                    if (entry.isDirectory) {
                        if (selectedPaths == null || selectedPaths.any { it.startsWith("$safePath/") }) {
                            ensureSubdirectory(rootDoc, safePath.split('/'))
                        }
                        zis.closeEntry()
                        continue
                    }

                    if (selectedPaths != null && safePath !in selectedPaths) {
                        zis.closeEntry()
                        continue
                    }

                    val parts = safePath.split('/')
                    val parentDir = if (parts.size > 1) {
                        ensureSubdirectory(rootDoc, parts.dropLast(1))
                    } else {
                        rootDoc
                    }
                    val fileName = parts.last()
                    val mime = com.example.feature.files.FileManagerProcessor.guessMimeType(fileName)
                    val outDoc = parentDir.createFile(mime, fileName)
                        ?: throw IllegalStateException("Could not create extracted file: $fileName")

                    var entryBytes = 0L
                    context.contentResolver.openOutputStream(outDoc.uri)?.use { out ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            entryBytes += read
                            totalBytes += read
                            if (totalBytes > MAX_TOTAL_EXTRACT_BYTES) {
                                error("Extraction aborted: total uncompressed size exceeds 512 MB safety limit")
                            }
                            if (entry.compressedSize > 0 && entryBytes > 10L * 1024L * 1024L) {
                                val ratio = entryBytes.toDouble() / entry.compressedSize.toDouble()
                                if (ratio > MAX_SUSPICIOUS_RATIO) {
                                    error("Extraction aborted: suspicious compression ratio detected")
                                }
                            }
                            out.write(buffer, 0, read)
                        }
                    } ?: throw IllegalStateException("Failed to write $fileName")

                    extractedCount++
                    onProgress((extractedCount.toFloat() / maxOf(1, selectedPaths?.size ?: (extractedCount + 5))).coerceIn(0.05f, 0.95f))
                    zis.closeEntry()
                }
            }
        } ?: throw IllegalStateException("Unable to read ZIP archive")

        onProgress(1f)
        ZipExtractResult(
            extractedCount = extractedCount,
            totalExtractedBytes = totalBytes,
            skippedUnsafeCount = skippedUnsafe,
        )
    }

    suspend fun createZip(
        fileUris: List<Uri>,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (fileUris.isEmpty()) error("Select at least one file to compress")
        val outFile = storageHelper.createTempFile("archive_", ".zip")
        val usedNames = HashSet<String>()
        ZipOutputStream(outFile.outputStream().buffered()).use { zos ->
            val buffer = ByteArray(16 * 1024)
            fileUris.forEachIndexed { idx, uri ->
                coroutineContext.ensureActive()
                val info = storageHelper.queryFileInfo(uri)
                val safeName = uniquifyEntryName(info.displayName.replace('/', '_'), usedNames)
                zos.putNextEntry(ZipEntry(safeName))
                context.contentResolver.openInputStream(uri)?.use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        zos.write(buffer, 0, read)
                    }
                } ?: throw IllegalStateException("Unable to read ${info.displayName}")
                zos.closeEntry()
                onProgress((idx + 1).toFloat() / fileUris.size * 0.95f)
            }
        }
        onProgress(1f)
        outFile
    }

    private fun ensureSubdirectory(root: DocumentFile, parts: List<String>): DocumentFile {
        var current = root
        for (segment in parts) {
            if (segment.isBlank()) continue
            val existing = current.findFile(segment)
            current = if (existing != null && existing.isDirectory) {
                existing
            } else {
                current.createDirectory(segment)
                    ?: throw IllegalStateException("Failed to create folder $segment")
            }
        }
        return current
    }

    private fun uniquifyEntryName(name: String, used: MutableSet<String>): String {
        if (used.add(name)) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (true) {
            val candidate = "${base}_$i$ext"
            if (used.add(candidate)) return candidate
            i++
        }
    }
}
