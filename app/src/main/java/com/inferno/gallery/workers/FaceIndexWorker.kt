package com.inferno.gallery.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.inferno.gallery.R
import com.inferno.gallery.data.IndexingProgressManager
import com.inferno.gallery.data.ai.AiIndexingFeature
import com.inferno.gallery.data.ai.AiIndexingSupport
import com.inferno.gallery.data.ai.FaceClusteringManager
import com.inferno.gallery.data.ai.FaceRecognitionEngine
import com.inferno.gallery.data.ai.FaceScanHelper
import com.inferno.gallery.data.ai.YuNetFaceDetector
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.db.MediaFaceStatusEntity
import com.inferno.gallery.workers.utils.ScanThermalPacer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class FaceIndexWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "FaceIndexWorker"
        private const val NOTIFICATION_ID = 57
        private const val CHANNEL_ID = "face_indexing_channel"
        private const val BATCH_SIZE = 10
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo(applicationContext.getString(R.string.worker_face_preparing))

    private fun createForegroundInfo(progress: String, current: Int = 0, total: Int = 0): ForegroundInfo {
        val context = applicationContext
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.worker_face_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = context.getString(R.string.worker_face_channel_desc) }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(R.string.worker_face_notif_title))
            .setContentText(progress)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setOngoing(true)

        if (total > 0) {
            builder.setProgress(total, current, false)
        } else {
            builder.setProgress(100, 0, true)
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, builder.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, builder.build())
        }
    }

    private suspend fun safeSetForeground(text: String, current: Int = 0, total: Int = 0) {
        try {
            setForeground(createForegroundInfo(text, current, total))
        } catch (e: Exception) {
            Log.w(TAG, "Cannot set foreground info: ${e.message}")
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        val database = DatabaseProvider.getDatabase(context)
        val faceDao = database.faceDao()
        val engine = FaceRecognitionEngine.getInstance(context)
        val clusteringManager = FaceClusteringManager.getInstance(context)

        // 1. Ensure engine is supported and model is available
        if (!FaceRecognitionEngine.isSupported()) {
            Log.w(TAG, "Device architecture does not support ONNX Runtime face inference.")
            IndexingProgressManager.updateFaceProgress(
                isIndexing = false,
                progress = 0,
                total = 0
            )
            return@withContext Result.success()
        }

        if (!engine.isModelDownloaded()) {
            Log.w(TAG, "Face model is not yet downloaded. Triggering download and deferring indexing.")
            IndexingProgressManager.updateFaceProgress(
                isIndexing = false,
                progress = 0,
                total = 0
            )
            val downloadRequest = OneTimeWorkRequestBuilder<FaceModelDownloadWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "FaceModelDownloadWorker",
                ExistingWorkPolicy.KEEP,
                downloadRequest
            )
            return@withContext Result.failure()
        }

        var detector: YuNetFaceDetector? = null
        var processedCount = 0
        var totalPhotos = 0

        try {
            engine.loadModel()

            // 2. Query strictly non-vault, unindexed media within eligible folders
            val (aiConfig, galleryExcluded) = AiIndexingSupport.loadScope(context)
            val unindexedIds = AiIndexingSupport.getEligibleUnindexedFaceIds(
                database,
                aiConfig,
                galleryExcluded
            )
            totalPhotos = AiIndexingSupport.getEligibleTotalCount(
                database,
                AiIndexingFeature.FACE_RECOGNITION,
                aiConfig,
                galleryExcluded
            ).coerceAtLeast(unindexedIds.size)
            if (unindexedIds.isEmpty()) {
                Log.d(TAG, "All media faces are up to date.")
                IndexingProgressManager.updateFaceProgress(
                    isIndexing = false,
                    progress = totalPhotos,
                    total = totalPhotos
                )
                setProgress(workDataOf("processed" to totalPhotos, "total" to totalPhotos))
                return@withContext Result.success()
            }

            val alreadyIndexed = (totalPhotos - unindexedIds.size).coerceAtLeast(0)
            safeSetForeground(
                context.getString(R.string.worker_face_scanning_counts, alreadyIndexed, totalPhotos),
                alreadyIndexed,
                totalPhotos
            )

            IndexingProgressManager.updateFaceProgress(
                isIndexing = true,
                progress = alreadyIndexed,
                total = totalPhotos
            )
            setProgress(workDataOf("processed" to alreadyIndexed, "total" to totalPhotos))

            // 3. Initialize YuNet ONNX detector (bundled MIT model, zero Play Services)
            detector = YuNetFaceDetector.getInstance(context).also { it.loadModel() }
            val pacer = ScanThermalPacer(context, "FaceIndex")
            var stoppedBySystemOrUser = false

            for (batch in unindexedIds.chunked(BATCH_SIZE)) {
                if (isStopped) {
                    Log.d(TAG, "Face indexing worker stopped by system or user.")
                    stoppedBySystemOrUser = true
                    break
                }

                val mediaEntities = database.mediaDao().getMediaByIdsList(batch)
                val foundIds = mediaEntities.map { it.id }.toSet()
                val missingIds = batch.filter { it !in foundIds }
                if (missingIds.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    faceDao.insertFaceStatuses(
                        missingIds.map {
                            MediaFaceStatusEntity(mediaId = it, faceCount = 0, scannedAt = now)
                        }
                    )
                }

                for (media in mediaEntities) {
                    if (isStopped) {
                        stoppedBySystemOrUser = true
                        break
                    }
                    if (!aiConfig.isBucketEligible(
                            AiIndexingFeature.FACE_RECOGNITION,
                            media.bucketName,
                            galleryExcluded
                        )
                    ) {
                        continue
                    }

                    val uri = Uri.parse(media.uriString)
                    val savedFaceCount = FaceScanHelper.scanSingleMedia(
                        context = context,
                        mediaId = media.id,
                        filePath = media.filePath,
                        uri = uri,
                        database = database,
                        engine = engine,
                        clusteringManager = clusteringManager,
                        detector = detector,
                        isVideo = media.isVideo,
                        durationMs = media.durationMs
                    )
                    if (savedFaceCount > 0) {
                        Log.i(TAG, "Indexed media ${media.id}: found $savedFaceCount faces")
                    }

                    if (media.isVideo) {
                        delay(60L)
                    }
                    pacer.recordItemAndThrottle { isStopped }

                    processedCount++
                    val currentProgress = alreadyIndexed + processedCount
                    val photoName = media.name.ifBlank { media.filePath.substringAfterLast('/') }
                    IndexingProgressManager.updateFaceProgress(
                        isIndexing = true,
                        progress = currentProgress,
                        total = totalPhotos,
                        currentImageName = photoName
                    )
                    if (processedCount % 5 == 0 || processedCount == unindexedIds.size) {
                        setProgress(workDataOf("processed" to currentProgress, "total" to totalPhotos))
                        safeSetForeground(
                            context.getString(R.string.worker_face_scanning_item, photoName, currentProgress, totalPhotos),
                            currentProgress,
                            totalPhotos
                        )
                    }
                }

                if (stoppedBySystemOrUser) break

                val currentBatchProgress = alreadyIndexed + processedCount
                setProgress(workDataOf("processed" to currentBatchProgress, "total" to totalPhotos))

                // Periodically refresh centroids and consolidate clusters every 100 photos
                if (processedCount > 0 && processedCount % 100 == 0) {
                    runCatching { clusteringManager.refreshAllClusterCentroids() }
                    runCatching { clusteringManager.consolidateClusters() }
                }

                delay(50)
            }

            if (stoppedBySystemOrUser) Result.retry() else Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "FaceIndexWorker encountered error: ${e.message}", e)
            Result.retry()
        } finally {
            withContext(NonCancellable) {
                val scope = runCatching {
                    AiIndexingSupport.loadScope(context)
                }.getOrNull()
                val total = if (scope != null) {
                    runCatching {
                        AiIndexingSupport.getEligibleTotalCount(
                            database,
                            AiIndexingFeature.FACE_RECOGNITION,
                            scope.first,
                            scope.second
                        )
                    }.getOrDefault(totalPhotos)
                } else totalPhotos
                val unindexed = if (scope != null) {
                    runCatching {
                        AiIndexingSupport.getEligibleUnindexedFaceCount(
                            database,
                            scope.first,
                            scope.second
                        )
                    }.getOrDefault(0)
                } else 0
                IndexingProgressManager.updateFaceProgress(
                    isIndexing = false,
                    progress = (total - unindexed).coerceAtLeast(0),
                    total = total
                )
                if (processedCount > 0) {
                    runCatching { clusteringManager.refreshAllClusterCentroids() }
                    runCatching { clusteringManager.consolidateClusters() }
                }
                runCatching { faceDao.recalculateAllPersonFaceCounts() }
                runCatching {
                    val emptyUnnamed = faceDao.getUnnamedEmptyPersons()
                    if (emptyUnnamed.isNotEmpty()) {
                        val emptyIds = emptyUnnamed.map { it.id }
                        faceDao.deleteMergeSuggestionsForPersonsChunked(emptyIds)
                        faceDao.deletePersonsByIdsChunked(emptyIds)
                        clusteringManager.invalidateCache()
                    }
                }
                runCatching { detector?.unloadModel() }
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(NOTIFICATION_ID)
            }
        }
    }
}
