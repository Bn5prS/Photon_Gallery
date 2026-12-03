package com.inferno.gallery.workers

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.inferno.gallery.data.MediaUriUtils
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.TrashRetentionTracker
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.data.db.DatabaseProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

class AutoCleanTrashWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "AutoCleanTrashWorker"
        private const val SQL_IN_CHUNK_SIZE = 400
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Starting AutoCleanTrashWorker...")
            val settings = SettingsRepository.getInstance(applicationContext)
            val enabled = settings.autoCleanTrashEnabledFlow.first()
            if (!enabled) {
                Log.d(TAG, "Auto clean trash is disabled. Exiting.")
                return@withContext Result.success()
            }

            val days = settings.autoCleanTrashDaysFlow.first()
            if (days <= 0) {
                Log.w(TAG, "Invalid auto clean retention days=$days. Exiting safely.")
                return@withContext Result.success()
            }
            Log.d(TAG, "Auto clean trash is enabled. Retention days: $days")

            val database = DatabaseProvider.getDatabase(applicationContext)
            val allMedia = database.mediaDao().getAllMedia()
            val trashItems = allMedia.filter { it.bucketName == "Trash" }
            if (trashItems.isEmpty()) {
                TrashRetentionTracker.retainActiveIds(applicationContext, emptySet())
                Log.d(TAG, "No items in trash. Exiting.")
                return@withContext Result.success()
            }

            val activeTrashIds = trashItems.map { it.id }.toSet()
            TrashRetentionTracker.retainActiveIds(applicationContext, activeTrashIds)

            val nowSec = System.currentTimeMillis() / 1000L
            // Record any newly observed trashed items starting now rather than aging from file dateModified.
            val unrecordedIds = trashItems.mapNotNull { item ->
                if (TrashRetentionTracker.getRecordedTrashedAtSec(applicationContext, item.id) == null) item.id else null
            }
            if (unrecordedIds.isNotEmpty()) {
                TrashRetentionTracker.recordTrashedIfAbsent(applicationContext, unrecordedIds, nowSec)
            }

            val mediaStoreStatuses = queryMediaStoreTrashStatuses(
                contentResolver = applicationContext.contentResolver,
                mediaIds = activeTrashIds
            )

            val deletedIds = mutableListOf<Long>()
            for (item in trashItems) {
                if (isStopped) break
                val recordedAt = TrashRetentionTracker.getRecordedTrashedAtSec(applicationContext, item.id)
                val msStatus = mediaStoreStatuses[item.id]
                val file = item.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
                val fileExistsOnDisk = file?.exists() == true

                when (
                    TrashRetentionTracker.evaluateTrashItem(
                        nowSec = nowSec,
                        retentionDays = days,
                        recordedTrashedAtSec = recordedAt,
                        mediaStoreStatus = msStatus,
                        fileExistsOnDisk = fileExistsOnDisk
                    )
                ) {
                    TrashRetentionTracker.TrashEvaluationOutcome.KEEP_NOT_EXPIRED -> Unit
                    TrashRetentionTracker.TrashEvaluationOutcome.SKIP_RESTORED_EXTERNALLY -> {
                        Log.d(TAG, "Item ${item.id} (${item.name}) was restored in MediaStore; skipping deletion.")
                        TrashRetentionTracker.removeTrashed(applicationContext, listOf(item.id))
                    }
                    TrashRetentionTracker.TrashEvaluationOutcome.PRUNE_MISSING_ORPHAN -> {
                        Log.d(TAG, "Pruning missing trash orphan ${item.id} (${item.name}) from Room.")
                        deletedIds.add(item.id)
                    }
                    TrashRetentionTracker.TrashEvaluationOutcome.DELETE_EXPIRED -> {
                        if (deleteExpiredTrashItem(item)) {
                            deletedIds.add(item.id)
                        }
                    }
                }
            }

            if (deletedIds.isNotEmpty()) {
                database.mediaDao().deleteByIdsChunked(deletedIds)
                TrashRetentionTracker.removeTrashed(applicationContext, deletedIds)
                Log.d(TAG, "Successfully cleaned ${deletedIds.size} expired items from trash.")
            }

            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "AutoCleanTrashWorker failed: ${e.message}", e)
            Result.retry()
        }
    }

    private fun queryMediaStoreTrashStatuses(
        contentResolver: ContentResolver,
        mediaIds: Set<Long>
    ): Map<Long, TrashRetentionTracker.TrashMediaStoreStatus> {
        if (mediaIds.isEmpty()) return emptyMap()
        val result = HashMap<Long, TrashRetentionTracker.TrashMediaStoreStatus>(mediaIds.size)
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.IS_TRASHED,
            MediaStore.MediaColumns.DATE_EXPIRES
        )
        for (chunk in mediaIds.chunked(SQL_IN_CHUNK_SIZE)) {
            val selection = "${MediaStore.MediaColumns._ID} IN (${chunk.joinToString(",") { "?" }})"
            val args = chunk.map { it.toString() }.toTypedArray()
            val queryArgs = Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
            }
            try {
                contentResolver.query(collection, projection, queryArgs, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    val trashedCol = cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                    val expiresCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_EXPIRES)
                    while (cursor.moveToNext()) {
                        val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                        val isTrashed = if (trashedCol >= 0) cursor.getInt(trashedCol) == 1 else true
                        val dateExpires = if (expiresCol >= 0 && !cursor.isNull(expiresCol)) cursor.getLong(expiresCol) else null
                        result[id] = TrashRetentionTracker.TrashMediaStoreStatus(
                            existsInMediaStore = true,
                            isTrashed = isTrashed,
                            dateExpiresSec = dateExpires
                        )
                    }
                    // Mark remaining queried IDs in this successful batch as absent from MediaStore.
                    for (queriedId in chunk) {
                        result.putIfAbsent(
                            queriedId,
                            TrashRetentionTracker.TrashMediaStoreStatus(
                                existsInMediaStore = false,
                                isTrashed = false,
                                dateExpiresSec = null
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed querying MediaStore trash metadata: ${e.message}")
            }
        }
        // Any ID missing from MediaStore is marked as non-existent only if query succeeded without exception.
        return result
    }

    private fun isStillPresentInMediaStore(contentResolver: ContentResolver, mediaId: Long): Boolean {
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val queryArgs = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns._ID} = ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(mediaId.toString()))
        }
        return try {
            contentResolver.query(collection, projection, queryArgs, null)?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (_: Exception) {
            true
        }
    }

    private fun deleteExpiredTrashItem(item: CoreMediaEntity): Boolean {
        val targetUri = MediaUriUtils.normalizeMediaUri(Uri.parse(item.uriString))
        val file = item.filePath.takeIf { it.isNotBlank() }?.let { File(it) }

        try {
            applicationContext.contentResolver.delete(targetUri, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "ContentResolver delete failed for trash item ${item.id}: ${e.message}")
        }

        if (file != null && file.exists()) {
            try {
                if (file.delete()) {
                    try {
                        applicationContext.contentResolver.delete(targetUri, null, null)
                    } catch (_: Exception) {}
                }
            } catch (e: Exception) {
                Log.w(TAG, "Direct file delete failed for trash item ${item.id}: ${e.message}")
            }
        }

        val fileGone = file == null || !file.exists()
        val mediaStoreGone = !isStillPresentInMediaStore(applicationContext.contentResolver, item.id)
        if (!fileGone || !mediaStoreGone) {
            Log.w(
                TAG,
                "Retaining Room entry for trash item ${item.id} (${item.name}): fileGone=$fileGone, mediaStoreGone=$mediaStoreGone"
            )
            return false
        }
        return true
    }
}
