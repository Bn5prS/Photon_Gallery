package com.inferno.gallery.data.db

import android.content.ContentValues
import com.inferno.gallery.data.ai.OcrResult
import com.inferno.gallery.data.ai.OcrResultCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object OcrCacheStore {
/**
     * Insert or replace an FTS5 row for a given media item.
     * Uses openHelper directly since the table is not in the @Database schema.
     * Must be called from a coroutine on Dispatchers.IO.
     */
    suspend fun insertFtsRow(
        db: GalleryDatabase,
        mediaId: Long,
        extractedText: String,
        generatedTags: String
    ) = withContext(Dispatchers.IO) {
        val rawDb = db.openHelper.writableDatabase
        // Delete existing row first (FTS5 UPDATE is an INSERT + DELETE)
        rawDb.execSQL("DELETE FROM image_fts WHERE mediaId = ?", arrayOf(mediaId.toString()))
        val cv = ContentValues().apply {
            put("mediaId", mediaId.toString())
            put("extractedText", extractedText)
            put("generatedTags", generatedTags)
        }
        rawDb.insert("image_fts", 0, cv)
    }

    suspend fun deleteFtsRows(
        db: GalleryDatabase,
        mediaIds: List<Long>
    ) = withContext(Dispatchers.IO) {
        if (mediaIds.isEmpty()) return@withContext
        val rawDb = db.openHelper.writableDatabase
        mediaIds.distinct().chunked(500).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            rawDb.execSQL(
                "DELETE FROM image_fts WHERE mediaId IN ($placeholders)",
                chunk.map { it.toString() }.toTypedArray()
            )
        }
    }

    suspend fun hasFtsText(
        db: GalleryDatabase,
        mediaId: Long
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            db.openHelper.readableDatabase.query(
                "SELECT 1 FROM image_fts WHERE mediaId = ? AND length(trim(extractedText)) > 0 LIMIT 1",
                arrayOf(mediaId.toString())
            ).use { cursor ->
                cursor.moveToFirst()
            }
        }.getOrDefault(false)
    }

    data class OcrCacheLookup(
        val cachedResult: OcrResult?,
        val isOcrIndexed: Boolean,
        val hasSearchableText: Boolean
    )

    suspend fun lookupOcrCacheState(
        db: GalleryDatabase,
        mediaId: Long,
        expectedDateModified: Long
    ): OcrCacheLookup = withContext(Dispatchers.IO) {
        val cached = getCachedOcrResult(db, mediaId, expectedDateModified)
        if (cached != null) {
            return@withContext OcrCacheLookup(
                cachedResult = cached,
                isOcrIndexed = true,
                hasSearchableText = cached.lines.isNotEmpty()
            )
        }
        val isIndexed = runCatching {
            db.openHelper.readableDatabase.query(
                "SELECT is_indexed_ocr FROM core_media WHERE id = ? LIMIT 1",
                arrayOf(mediaId.toString())
            ).use { cursor ->
                cursor.moveToFirst() && cursor.getInt(0) != 0
            }
        }.getOrDefault(false)
        val hasText = if (isIndexed) hasFtsText(db, mediaId) else false
        OcrCacheLookup(
            cachedResult = null,
            isOcrIndexed = isIndexed,
            hasSearchableText = hasText
        )
    }

    suspend fun getCachedOcrResult(
        db: GalleryDatabase,
        mediaId: Long,
        expectedDateModified: Long
    ): OcrResult? = withContext(Dispatchers.IO) {
        val entity = runCatching { db.ocrLayoutDao().getLayout(mediaId) }.getOrNull()
            ?: return@withContext null
        if (entity.dateModified != expectedDateModified) return@withContext null
        OcrResultCodec.decodeResult(
            imageWidth = entity.imageWidth,
            imageHeight = entity.imageHeight,
            blob = entity.layoutBlob
        )
    }

    suspend fun saveCachedOcrResult(
        db: GalleryDatabase,
        mediaId: Long,
        dateModified: Long,
        result: OcrResult
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val blob = OcrResultCodec.encodeLines(result.lines)
            db.ocrLayoutDao().upsertLayout(
                OcrLayoutEntity(
                    mediaId = mediaId,
                    dateModified = dateModified,
                    imageWidth = result.imageWidth,
                    imageHeight = result.imageHeight,
                    layoutBlob = blob
                )
            )
        }
    }
}
