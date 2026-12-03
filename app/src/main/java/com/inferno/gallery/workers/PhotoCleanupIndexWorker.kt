package com.inferno.gallery.workers

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.inferno.gallery.data.PhotoQualityCache
import com.inferno.gallery.data.PhotoQualityMetrics
import com.inferno.gallery.data.SimilarPhotoAnalyzer
import com.inferno.gallery.data.db.DatabaseProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Background charging/idle worker that computes 64-bit perceptual hashes (dHash) and
 * Laplacian sharpness scores offline so Smart Clean Up is instant when opened (#51).
 */
class PhotoCleanupIndexWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "PhotoCleanupIndexWorker"
        private const val SKIP_PREFS = "photon_phash_skipped"
        private const val BATCH_LIMIT = 600
        private const val SQL_IN_CHUNK_SIZE = 400
        private const val MAX_SKIPPED_QUERY_IDS = 1200

        internal fun buildPendingPHashQuery(
            skippedIds: Collection<Long>,
            limit: Int = BATCH_LIMIT
        ): SimpleSQLiteQuery {
            val conditions = mutableListOf(
                "isVideo = 0",
                "pHash IS NULL",
                "bucketName != 'Trash'",
                "uriString NOT IN (SELECT originalUri FROM vault_media)",
                "filePath NOT IN (SELECT originalPath FROM vault_media)"
            )
            // Guard against SQLite's 999 bind-parameter limit even with many skipped undecodable IDs.
            val uniqueSkipped = skippedIds.distinct().take(MAX_SKIPPED_QUERY_IDS)
            for (chunk in uniqueSkipped.chunked(SQL_IN_CHUNK_SIZE)) {
                conditions.add("id NOT IN (${chunk.joinToString(",")})")
            }
            val sql = "SELECT * FROM core_media WHERE ${conditions.joinToString(" AND ")} ORDER BY dateAdded DESC LIMIT ?"
            return SimpleSQLiteQuery(sql, arrayOf(limit.coerceAtLeast(1)))
        }
    }

    private fun skipPrefs(): SharedPreferences =
        applicationContext.getSharedPreferences(SKIP_PREFS, Context.MODE_PRIVATE)

    private fun loadSkippedModifiedMap(): Map<Long, Long> {
        val raw = skipPrefs().all
        if (raw.isEmpty()) return emptyMap()
        val result = HashMap<Long, Long>(raw.size)
        for ((k, v) in raw) {
            val id = k.toLongOrNull() ?: continue
            val mod = (v as? Number)?.toLong() ?: continue
            result[id] = mod
        }
        return result
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        } catch (_: Throwable) {}

        try {
            val db = DatabaseProvider.getDatabase(applicationContext)
            val qualityCache = PhotoQualityCache.getInstance(applicationContext)
            qualityCache.ensureLoaded()

            val skippedModifiedById = loadSkippedModifiedMap()
            val pending = db.mediaDao().getMediaEntitiesRaw(
                buildPendingPHashQuery(skippedModifiedById.keys, BATCH_LIMIT)
            )
            if (pending.isEmpty()) return@withContext Result.success()

            val hashBatch = ArrayList<Pair<Long, Long>>(50)
            val newlySkipped = mutableListOf<Pair<Long, Long>>()
            for (entity in pending) {
                if (isStopped) break
                val sig = SimilarPhotoAnalyzer.analyze(
                    contentResolver = applicationContext.contentResolver,
                    uri = Uri.parse(entity.uriString),
                    filePath = entity.filePath
                )
                if (sig != null) {
                    hashBatch.add(entity.id to sig.pHash)
                    qualityCache.put(
                        entity.id,
                        PhotoQualityMetrics(
                            dateModified = entity.dateModified,
                            sharpness = sig.sharpness,
                            pixelCount = sig.pixelCount
                        )
                    )
                } else if (!isStopped) {
                    // Avoid head-of-line starvation on undecodable files (RAW/corrupt streams).
                    newlySkipped.add(entity.id to entity.dateModified)
                }
                if (hashBatch.size >= 50) {
                    db.mediaDao().updatePHashBatch(hashBatch)
                    hashBatch.clear()
                }
            }
            if (hashBatch.isNotEmpty()) {
                db.mediaDao().updatePHashBatch(hashBatch)
            }
            if (newlySkipped.isNotEmpty()) {
                val editor = skipPrefs().edit()
                for ((id, mod) in newlySkipped) {
                    editor.putLong(id.toString(), mod)
                }
                editor.apply()
            }
            qualityCache.persist()
            Log.d(TAG, "Indexed perceptual hashes for ${pending.size} photos (skipped=${newlySkipped.size})")
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Background perceptual hash pass failed: ${e.message}")
            Result.retry()
        }
    }
}

