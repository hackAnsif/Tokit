package com.example.feature.signature

import android.graphics.Bitmap
import android.net.Uri
import com.example.core.data.local.SavedSignatureDao
import com.example.core.data.local.SavedSignatureEntity
import kotlinx.coroutines.flow.Flow
import java.io.File

class SignatureRepository(
    private val dao: SavedSignatureDao,
    val processor: SignatureProcessor,
) {
    fun observeAll(): Flow<List<SavedSignatureEntity>> = dao.observeAll()

    suspend fun getById(id: Long): SavedSignatureEntity? = dao.getById(id)

    suspend fun saveSignature(
        existingId: Long?,
        name: String,
        strokes: List<SignatureStroke>,
        hasTransparentBg: Boolean,
    ): SavedSignatureEntity {
        val now = System.currentTimeMillis()
        val existing = existingId?.let { dao.getById(it) }
        val cleanName = name.trim().ifEmpty { "Signature ${(now / 1000L) % 10000L}" }
        val path = processor.saveTransparentPngToInternal(
            strokes = strokes,
            existingPath = existing?.imagePath,
        )
        val json = SignatureJsonCodec.encode(strokes)
        return if (existing != null) {
            val updated = existing.copy(
                name = cleanName,
                imagePath = path,
                strokesJson = json,
                hasTransparentBg = hasTransparentBg,
                updatedAt = now,
            )
            dao.update(updated)
            updated
        } else {
            val entity = SavedSignatureEntity(
                name = cleanName,
                imagePath = path,
                strokesJson = json,
                hasTransparentBg = hasTransparentBg,
                createdAt = now,
                updatedAt = now,
            )
            val id = dao.insert(entity)
            entity.copy(id = id)
        }
    }

    suspend fun renameSignature(entity: SavedSignatureEntity, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        dao.update(entity.copy(name = clean, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSignature(entity: SavedSignatureEntity) {
        dao.deleteById(entity.id)
        processor.deleteFileIfExists(entity.imagePath)
    }

    suspend fun loadBitmap(entity: SavedSignatureEntity): Bitmap? {
        val fromDisk = processor.loadBitmapFromPath(entity.imagePath)
        if (fromDisk != null) return fromDisk
        val strokes = SignatureJsonCodec.decode(entity.strokesJson)
        return if (strokes.isNotEmpty()) processor.rasterizeStrokes(strokes) else null
    }

    suspend fun exportTransparentPng(strokes: List<SignatureStroke>, targetUri: Uri): Long =
        processor.exportTransparentPngToUri(strokes, targetUri, trimmed = false)

    fun fileFor(entity: SavedSignatureEntity): File = File(entity.imagePath)
}
