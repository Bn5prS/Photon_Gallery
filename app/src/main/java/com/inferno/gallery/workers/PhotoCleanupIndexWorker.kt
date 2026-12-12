package com.inferno.gallery.workers

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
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
        private const val BATCH_LIMIT = 600
        private const val SKIP_PREFS = "photo_cleanup_skipped_ids"
        private const val SQL_ARG_CHUNK_SIZE = 400

        /**
         * Queries pending non-vault photos whose pHash hasn't been computed yet, excluding IDs
         * already known to fail decoding for their current `dateModified`. Chunks the exclusion
         * list at [SQL_ARG_CHUNK_SIZE] so large galleries never hit SQLite's bind-parameter cap.
         */
        internal fun buildPendingPHashQuery(
            skippedIds: Collection<Long>,
            limit: Int
        ): SupportSQLiteQuery {
            val sql = StringBuilder(
                """
                SELECT * FROM core_media
                WHERE isVideo = 0
                  AND bucketName != 'Trash'
                  AND pHash IS NULL
                  AND uriString NOT IN (SELECT originalUri FROM vault_media)
                  AND filePath NOT IN (SELECT originalPath FROM vault_media)
                """.trimIndent()
            )
            val distinctSkipped = skippedIds.distinct()
            if (distinctSkipped.isNotEmpty()) {
                distinctSkipped.chunked(SQL_ARG_CHUNK_SIZE).forEach { chunk ->
                    sql.append(" AND id NOT IN (")
                    sql.append(chunk.joinToString(","))
                    sql.append(")")
                }
            }
            sql.append(" ORDER BY dateAdded DESC LIMIT ?")
            return SimpleSQLiteQuery(sql.toString(), arrayOf(limit))
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        } catch (e: Throwable) { android.util.Log.w("PhotoCleanupIndexWorker", "Non-fatal failure", e) }

        try {
            val db = DatabaseProvider.getDatabase(applicationContext)
            val qualityCache = PhotoQualityCache.getInstance(applicationContext)
            qualityCache.ensureLoaded()

            val prefs = applicationContext.getSharedPreferences(SKIP_PREFS, Context.MODE_PRIVATE)
            val skippedModifiedById = prefs.all.mapNotNull { (k, v) ->
                val id = k.toLongOrNull()
                val mod = (v as? Number)?.toLong()
                if (id != null && mod != null) id to mod else null
            }.toMap().toMutableMap()

            val pending = db.mediaDao().getMediaEntitiesRaw(
                buildPendingPHashQuery(skippedModifiedById.keys, BATCH_LIMIT)
            )
            if (pending.isEmpty()) return@withContext Result.success()

            val hashBatch = ArrayList<Pair<Long, Long>>(50)
            var skippedChanged = false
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
                    if (skippedModifiedById.remove(entity.id) != null) {
                        skippedChanged = true
                    }
                } else if (!isStopped) {
                    // Remember undecodable photos so subsequent sweeps don't stall on the same leading rows.
                    if (skippedModifiedById[entity.id] != entity.dateModified) {
                        skippedModifiedById[entity.id] = entity.dateModified
                        skippedChanged = true
                    }
                }
                if (hashBatch.size >= 50) {
                    db.mediaDao().updatePHashBatch(hashBatch)
                    hashBatch.clear()
                }
            }
            if (hashBatch.isNotEmpty()) {
                db.mediaDao().updatePHashBatch(hashBatch)
            }
            if (skippedChanged) {
                prefs.edit().apply {
                    clear()
                    skippedModifiedById.forEach { (id, mod) -> putLong(id.toString(), mod) }
                    apply()
                }
            }
            qualityCache.persist()
            if (isStopped) {
                return@withContext Result.retry()
            }
            Log.d(TAG, "Indexed perceptual hashes for ${pending.size} photos")
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Background perceptual hash pass failed: ${e.message}")
            Result.retry()
        }
    }
}
