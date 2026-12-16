package com.inferno.gallery.workers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.inferno.gallery.R
import com.inferno.gallery.data.ai.FaceClusteringManager
import com.inferno.gallery.data.ai.FaceNormalizer
import com.inferno.gallery.data.ai.FacePoint
import com.inferno.gallery.data.ai.FaceRecognitionEngine
import com.inferno.gallery.data.ai.FaceScanHelper
import com.inferno.gallery.data.ai.YuNetFaceDetector
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.decoder.RawImageHelper
import com.inferno.gallery.workers.utils.IndexingNotification
import com.inferno.gallery.workers.utils.ScanQueue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class FaceIndexWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "FaceIndexWorker"
        private const val BATCH_SIZE = 10
        private const val PROGRESS_THROTTLE_MS = 1500L
    }

    private var lastProgressUpdateMs = 0L

    private val notification = IndexingNotification(this, R.string.worker_face_notif_title)

    override suspend fun getForegroundInfo(): ForegroundInfo = notification.foregroundInfo(0, 0)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        } catch (_: Throwable) {}
        val context = applicationContext
        val database = DatabaseProvider.getDatabase(context)
        val faceDao = database.faceDao()
        val engine = FaceRecognitionEngine.getInstance(context)
        val clusteringManager = FaceClusteringManager.getInstance(context)

        // 1. Ensure engine is supported and model is available
        if (!FaceRecognitionEngine.isSupported()) {
            Log.w(TAG, "Device architecture does not support ONNX Runtime face inference.")
            com.inferno.gallery.data.IndexingProgressManager.updateFaceProgress(
                isIndexing = false,
                progress = 0,
                total = 0
            )
            return@withContext Result.success()
        }

        if (!engine.isModelDownloaded()) {
            Log.w(TAG, "Face model is not yet downloaded. Triggering download and deferring indexing.")
            com.inferno.gallery.data.IndexingProgressManager.updateFaceProgress(
                isIndexing = false,
                progress = 0,
                total = 0
            )
            val downloadRequest = androidx.work.OneTimeWorkRequestBuilder<FaceModelDownloadWorker>()
                .setConstraints(com.inferno.gallery.workers.utils.AiWorkerCoordinator.buildModelDownloadConstraints())
                .build()
            androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(
                "FaceModelDownloadWorker",
                androidx.work.ExistingWorkPolicy.KEEP,
                downloadRequest
            )
            return@withContext Result.failure()
        }

        val requireCharging = inputData.getBoolean(
            com.inferno.gallery.workers.utils.AiWorkerCoordinator.KEY_REQUIRE_CHARGING,
            false
        )
        var detector: YuNetFaceDetector? = null
        var processedCount = 0
        var totalPhotos = 0

        // Parallel scanning finds and embeds the faces of the next photos at once, each with its own
        // single-core models, and rests by temperature. Faces are still saved and grouped photo by photo, in order.
        val parallel = com.inferno.gallery.workers.utils.isParallelScanningEnabled(context)
        val heat = if (parallel) com.inferno.gallery.workers.utils.ScanHeatLimiter(context) else null
        val faceScans = com.inferno.gallery.workers.utils.FACE_PARALLEL_SCANS
        val scanModels = kotlinx.coroutines.channels.Channel<Pair<YuNetFaceDetector, FaceRecognitionEngine>>(
            faceScans
        )
        val createdScanModels = if (!parallel) emptyList() else List(faceScans) {
            YuNetFaceDetector.createForScan(context) to FaceRecognitionEngine(context.applicationContext, threads = 1)
        }.onEach { scanModels.trySend(it) }

        try {
            notification.update(0, 0)
            com.inferno.gallery.workers.utils.AiWorkerCoordinator.withInferenceLock {
            val pacer = com.inferno.gallery.workers.utils.ScanThermalPacer(
                context = context,
                workerTag = "FaceIndex",
                // Parallel scanning rests by temperature ([heat]) instead of after every batch.
                batchSize = if (parallel) Int.MAX_VALUE else 25,
                requireCharging = requireCharging
            )
            if (!pacer.checkCanContinue { isStopped }) {
                return@withInferenceLock Result.retry()
            }

            engine.loadModel()

            // 2. Query strictly non-vault, unindexed media within eligible folders
            val (aiConfig, galleryExcluded) = com.inferno.gallery.data.ai.AiIndexingSupport.loadScope(context)
            val unindexedIds = com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedFaceIds(
                database,
                aiConfig,
                galleryExcluded
            )
            totalPhotos = com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleTotalCount(
                database,
                com.inferno.gallery.data.ai.AiIndexingFeature.FACE_RECOGNITION,
                aiConfig,
                galleryExcluded
            ).coerceAtLeast(unindexedIds.size)
            if (unindexedIds.isEmpty()) {
                Log.d(TAG, "All media faces are up to date.")
                com.inferno.gallery.data.IndexingProgressManager.updateFaceProgress(
                    isIndexing = false,
                    progress = totalPhotos,
                    total = totalPhotos
                )
                setProgress(workDataOf("processed" to totalPhotos, "total" to totalPhotos))
                return@withInferenceLock Result.success()
            }

            val alreadyIndexed = (totalPhotos - unindexedIds.size).coerceAtLeast(0)
            notification.update(0, unindexedIds.size)

            com.inferno.gallery.data.IndexingProgressManager.updateFaceProgress(
                isIndexing = true,
                progress = alreadyIndexed,
                total = totalPhotos
            )
            setProgress(workDataOf("processed" to alreadyIndexed, "total" to totalPhotos))

            // 3. Initialize YuNet ONNX detector (bundled MIT model, zero Play Services)
            detector = YuNetFaceDetector.getInstance(context).also { it.loadModel() }
            var stoppedBySystemOrUser = false

            val queue = ScanQueue(unindexedIds, { it }) {
                com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedFaceIds(database, aiConfig, galleryExcluded)
            }
            while (true) {
                val batch = buildList { while (size < BATCH_SIZE) add(queue.next() ?: break) }
                if (batch.isEmpty()) break
                if (isStopped || !pacer.checkCanContinue { isStopped }) {
                    Log.d(TAG, "Face indexing worker stopped or yielded by thermal/charging policy.")
                    stoppedBySystemOrUser = true
                    break
                }

                val mediaEntities = database.mediaDao().getMediaByIdsList(batch)
                val foundIds = mediaEntities.map { it.id }.toSet()
                val missingIds = batch.filter { it !in foundIds }
                if (missingIds.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    faceDao.insertFaceStatuses(missingIds.map {
                        com.inferno.gallery.data.db.MediaFaceStatusEntity(mediaId = it, faceCount = 0, scannedAt = now)
                    })
                }

                val ahead = HashMap<Long, kotlinx.coroutines.Deferred<FaceScanHelper.PreparedImage>>()
                coroutineScope {
                for ((index, media) in mediaEntities.withIndex()) {
                    if (isStopped) {
                        stoppedBySystemOrUser = true
                        break
                    }
                    if (parallel) {
                        for (next in mediaEntities.subList(index, minOf(index + faceScans, mediaEntities.size))) {
                            if (next.isVideo || next.id in ahead || RawImageHelper.isDng(next.mimeType, next.name, next.filePath)) continue
                            if (!aiConfig.isBucketEligible(
                                    com.inferno.gallery.data.ai.AiIndexingFeature.FACE_RECOGNITION,
                                    next.bucketName,
                                    galleryExcluded
                                )
                            ) continue
                            ahead[next.id] = async(Dispatchers.Default) {
                                val models = scanModels.receive()
                                try {
                                    com.inferno.gallery.workers.utils.atFullSpeed(true) {
                                        FaceScanHelper.prepareImage(
                                            context, next.filePath, Uri.parse(next.uriString), models.second, models.first
                                        )
                                    }
                                } finally {
                                    scanModels.trySend(models)
                                }
                            }
                        }
                    }
                    if (!aiConfig.isBucketEligible(
                            com.inferno.gallery.data.ai.AiIndexingFeature.FACE_RECOGNITION,
                            media.bucketName,
                            galleryExcluded
                        )
                    ) {
                        continue
                    }

                    if (RawImageHelper.isDng(media.mimeType, media.name, media.filePath)) {
                        // Small-preview faces would pollute the clusters, so RAW files are skipped, not retried.
                        faceDao.insertFaceStatus(
                            com.inferno.gallery.data.db.MediaFaceStatusEntity(mediaId = media.id, faceCount = 0)
                        )
                        processedCount++
                        continue
                    }

                    val uri = Uri.parse(media.uriString)
                    val waitStartMs = android.os.SystemClock.elapsedRealtime()
                    val prepared = ahead.remove(media.id)?.await()
                    if (prepared != null) {
                        Log.i(FaceScanHelper.TIMING_TAG, "wait ${android.os.SystemClock.elapsedRealtime() - waitStartMs} ms")
                    }
                    val scan: suspend () -> Int = { FaceScanHelper.scanSingleMedia(
                        context = context,
                        mediaId = media.id,
                        filePath = media.filePath,
                        uri = uri,
                        database = database,
                        engine = engine,
                        clusteringManager = clusteringManager,
                        detector = detector,
                        isVideo = media.isVideo,
                        durationMs = media.durationMs,
                        prepared = prepared,
                        fullSpeed = parallel
                    ) }
                    // Stopped while paused for heat: leave the photo for the next scan.
                    val savedFaceCount = if (heat == null) scan() else heat.pace({ isStopped }) { scan() } ?: run {
                        (prepared?.decoded as? FaceScanHelper.SampledDecodeOutcome.Success)?.bitmap?.recycle()
                        stoppedBySystemOrUser = true
                        null
                    } ?: break
                    if (savedFaceCount > 0) {
                        Log.i(TAG, "Indexed media ${media.id}: found $savedFaceCount faces")
                    }

                    if (media.isVideo) {
                        delay(60L)
                    }

                    processedCount++
                    val currentProgress = alreadyIndexed + processedCount
                    val photoName = media.name.ifBlank { media.filePath.substringAfterLast('/') }
                    com.inferno.gallery.data.IndexingProgressManager.updateFaceProgress(
                        isIndexing = true,
                        progress = currentProgress,
                        total = totalPhotos + queue.added,
                        currentImageName = photoName
                    )
                    val nowMs = android.os.SystemClock.elapsedRealtime()
                    val isFinalItem = processedCount == unindexedIds.size
                    if (isFinalItem || nowMs - lastProgressUpdateMs >= PROGRESS_THROTTLE_MS) {
                        lastProgressUpdateMs = nowMs
                        setProgress(workDataOf("processed" to currentProgress, "total" to totalPhotos + queue.added))
                    }
                    notification.update(processedCount, unindexedIds.size + queue.added)

                    if (!pacer.recordItemAndThrottle { isStopped }) {
                        stoppedBySystemOrUser = true
                        break
                    }
                }
                // Decoded ahead but not scanned (stopped): free them.
                for (pending in ahead.values) {
                    pending.cancel()
                    if (pending.isCompleted && !pending.isCancelled) {
                        (pending.getCompleted().decoded as? FaceScanHelper.SampledDecodeOutcome.Success)?.bitmap?.recycle()
                    }
                }
                }

                if (stoppedBySystemOrUser) break

                // Periodically refresh centroids and consolidate clusters every 100 photos
                if (processedCount > 0 && processedCount % 100 == 0) {
                    runCatching { clusteringManager.refreshAllClusterCentroids() }
                    runCatching { clusteringManager.consolidateClusters() }
                }

                delay(50)
            }

            if (stoppedBySystemOrUser) Result.retry() else Result.success()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "FaceIndexWorker encountered error: ${e.message}", e)
            Result.retry()
        } finally {
            withContext(NonCancellable) {
                val scope = runCatching {
                    com.inferno.gallery.data.ai.AiIndexingSupport.loadScope(context)
                }.getOrNull()
                val total = if (scope != null) {
                    runCatching {
                        com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleTotalCount(
                            database,
                            com.inferno.gallery.data.ai.AiIndexingFeature.FACE_RECOGNITION,
                            scope.first,
                            scope.second
                        )
                    }.getOrDefault(totalPhotos)
                } else totalPhotos
                val unindexed = if (scope != null) {
                    runCatching {
                        com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedFaceCount(
                            database,
                            scope.first,
                            scope.second
                        )
                    }.getOrDefault(0)
                } else 0
                com.inferno.gallery.data.IndexingProgressManager.updateFaceProgress(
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
                createdScanModels.forEach { (scanDetector, scanEngine) ->
                    runCatching { scanDetector.unloadModel() }
                    runCatching { scanEngine.close() }
                }
                notification.dismiss()
            }
        }
    }
}
