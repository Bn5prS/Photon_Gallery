package com.inferno.gallery.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.inferno.gallery.R
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.SmartSearchBackend
import com.inferno.gallery.data.ai.EmbeddingGemmaEngine
import com.inferno.gallery.data.ai.SmartSearchEngine
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.db.Gemma2EmbeddingEntity
import com.inferno.gallery.data.decoder.RawImageHelper
import com.inferno.gallery.data.db.MediaEmbeddingEntity
import com.inferno.gallery.data.db.MediaEmbeddingStatusEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

class SmartSearchIndexWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "SmartSearchIndexWorker"
        const val KEY_BACKEND = "backend"
        private const val NOTIFICATION_ID = 66
        private const val CHANNEL_ID = "smart_search_indexing_channel"
        private const val DNG_PREVIEW_DIM = 320 // Enough for the 256px vision model
        private const val LOAD_CHANNEL_CAPACITY = 4
        private const val EMBED_CHANNEL_CAPACITY = 4

        internal fun classifyDecodeThrowable(error: Throwable): String = when (error) {
            is FileNotFoundException -> MediaEmbeddingEntity.STATUS_FAILED_PERMANENT
            is SecurityException -> MediaEmbeddingEntity.STATUS_FAILED_TRANSIENT
            is IOException -> MediaEmbeddingEntity.STATUS_FAILED_TRANSIENT
            is OutOfMemoryError -> MediaEmbeddingEntity.STATUS_FAILED_TRANSIENT
            else -> MediaEmbeddingEntity.STATUS_FAILED_TRANSIENT
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo(applicationContext.getString(R.string.worker_smart_preparing))

    private fun createForegroundInfo(progress: String): ForegroundInfo {
        val context = applicationContext
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.worker_smart_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = context.getString(R.string.worker_smart_channel_desc) }
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(R.string.worker_smart_channel_name))
            .setContentText(progress)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setOngoing(true)
            .setSilent(true)
            .build()

        return ForegroundInfo(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    private suspend fun safeSetForeground(progress: String) {
        // Disabled: do not show image processing progress in notifications per user request
    }

    private data class LoadedImage(
        val mediaId: Long,
        val bitmap: Bitmap?,
        val name: String,
        val dateModified: Long,
        val size: Long,
        val isVideo: Boolean = false,
        val uriString: String = "",
        val filePath: String = ""
    )

    private data class EmbeddedImage(
        val mediaId: Long,
        val embedding: FloatArray,
        val name: String,
        val dateModified: Long,
        val size: Long
    )

    private fun openInputStream(context: Context, filePath: String, uriString: String): InputStream {
        try {
            val input = context.contentResolver.openInputStream(Uri.parse(uriString))
            if (input != null) return input
        } catch (e: SecurityException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "ContentResolver failed to open Uri $uriString: ${e.message}")
        }

        val file = java.io.File(filePath)
        if (!file.exists() || !file.canRead()) {
            throw java.io.FileNotFoundException("File does not exist or cannot be read: $filePath")
        }
        return file.inputStream()
    }

    private fun readExifOrientation(context: Context, filePath: String, uriString: String): Int {
        return try {
            openInputStream(context, filePath, uriString).use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        } catch (e: Exception) {
            Log.d(TAG, "Unable to read EXIF orientation for $uriString: ${e.message}")
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            rotated
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to apply EXIF orientation: ${e.message}")
            bitmap
        }
    }

    private fun decodeDownsampledBitmap(context: Context, filePath: String, uriString: String): Bitmap? {
        val uri = Uri.parse(uriString)
        if (RawImageHelper.isDngMedia(context, filePath, uri)) {
            return RawImageHelper.decodeDngBitmap(context, uri, DNG_PREVIEW_DIM)
        }
        val orientation = readExifOrientation(context, filePath, uriString)
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        openInputStream(context, filePath, uriString).use { input ->
            BitmapFactory.decodeStream(input, null, options)
        }

        if (options.outWidth <= 0 || options.outHeight <= 0) {
            return null
        }

        var sampleSize = 1
        val halfHeight = options.outHeight / 2
        val halfWidth = options.outWidth / 2
        while (halfHeight / sampleSize >= 256 && halfWidth / sampleSize >= 256) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = openInputStream(context, filePath, uriString).use { input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        }
        return decoded?.let { applyExifOrientation(it, orientation) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun doWork(): Result {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_LESS_FAVORABLE)
        } catch (_: Throwable) {}
        (applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(NOTIFICATION_ID)
        com.inferno.gallery.data.IndexingProgressManager.updateClipProgress(
            isIndexing = true,
            progress = 0,
            total = 0,
            currentImageName = applicationContext.getString(R.string.worker_ocr_initializing)
        )
        val activeBackend = SmartSearchBackend.MOBILECLIP2
        val gemmaEngine = EmbeddingGemmaEngine.getInstance(applicationContext)
        val useGemma2 = false
        val expectedDim = SmartSearchEngine.EMBEDDING_DIM

        val searchEngine = SmartSearchEngine.getInstance(applicationContext)
        var visionModelAcquired = false
        var gemmaModelLoaded = false
        try {
            if (useGemma2) {
                safeSetForeground(applicationContext.getString(R.string.worker_smart_loading_model))
                if (!gemmaEngine.ensureLoaded()) {
                    Log.e(TAG, "EmbeddingGemma-2 failed to load. Cannot index.")
                    return Result.failure()
                }
                gemmaModelLoaded = true
            } else {
                if (!searchEngine.isModelDownloaded()) {
                    Log.e(TAG, "Models not downloaded. Cannot index.")
                    return Result.failure()
                }

                safeSetForeground(applicationContext.getString(R.string.worker_smart_loading_model))
                searchEngine.acquireVisionModel()
                visionModelAcquired = true
            }

            val db = DatabaseProvider.getDatabase(applicationContext)

            // Clean up any zero-vector embeddings in paged cursor chunks so large libraries don't OOM
            if (!useGemma2) {
                withContext(Dispatchers.IO) {
                    val zeroIds = mutableListOf<Long>()
                    val converter = com.inferno.gallery.data.db.EmbeddingConverter()
                    val rawDb = db.openHelper.readableDatabase
                    var lastMediaId = Long.MIN_VALUE
                    while (true) {
                        var rowCount = 0
                        rawDb.query(
                            "SELECT mediaId, embedding FROM media_embeddings WHERE mediaId > ? ORDER BY mediaId ASC LIMIT 500",
                            arrayOf(lastMediaId.toString())
                        ).use { cursor ->
                            while (cursor.moveToNext()) {
                                rowCount++
                                val id = cursor.getLong(0)
                                lastMediaId = id
                                val blob = cursor.getBlob(1)
                                val vec = converter.toFloatArray(blob)
                                if (vec == null || vec.isEmpty() || vec.all { it == 0f }) {
                                    zeroIds.add(id)
                                }
                            }
                        }
                        if (rowCount < 500) break
                    }
                    if (zeroIds.isNotEmpty()) {
                        Log.d(TAG, "Cleaning up ${zeroIds.size} zero-vector embeddings from DB...")
                        db.embeddingDao().deleteEmbeddingsByMediaIdsChunked(zeroIds)
                    }
                }
            }

            val (aiConfig, galleryExcluded) = com.inferno.gallery.data.ai.AiIndexingSupport.loadScope(applicationContext)
            val unindexedIds = withContext(Dispatchers.IO) {
                if (useGemma2) {
                    com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedGemma2Ids(db, aiConfig, galleryExcluded)
                } else {
                    com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedSmartIds(db, aiConfig, galleryExcluded)
                }
            }

            if (unindexedIds.isEmpty()) {
                Log.d(TAG, "No unindexed images found in eligible folders.")
                return Result.success()
            }

            val totalCount = withContext(Dispatchers.IO) {
                com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleTotalCount(
                    db,
                    com.inferno.gallery.data.ai.AiIndexingFeature.SMART_SEARCH,
                    aiConfig,
                    galleryExcluded
                ).coerceAtLeast(unindexedIds.size)
            }
            val alreadyIndexed = (totalCount - unindexedIds.size).coerceAtLeast(0)
            var processedCount = 0

            Log.i(TAG, "Smart Search indexing started. backend=$activeBackend, unindexed=${unindexedIds.size}, total=$totalCount")

            com.inferno.gallery.data.IndexingProgressManager.updateClipProgress(
                isIndexing = true,
                progress = alreadyIndexed,
                total = totalCount,
                currentImageName = applicationContext.getString(R.string.worker_ocr_starting)
            )

            setProgress(workDataOf(
                "progress" to alreadyIndexed,
                "total" to totalCount,
                "current_image" to ""
            ))

            val loadChannel = Channel<LoadedImage>(LOAD_CHANNEL_CAPACITY)
            val embedChannel = Channel<EmbeddedImage>(EMBED_CHANNEL_CAPACITY)

            // Limited parallelism dispatcher for AI execution (isolated CPU thread context)
            val aiDispatcher = Dispatchers.Default.limitedParallelism(1)

            val requireCharging = inputData.getBoolean(
                com.inferno.gallery.workers.utils.AiWorkerCoordinator.KEY_REQUIRE_CHARGING,
                false
            )
            val thermalYielded = java.util.concurrent.atomic.AtomicBoolean(false)
            var lastProgressUpdateMs = 0L

            com.inferno.gallery.workers.utils.AiWorkerCoordinator.withInferenceLock {
            val pacer = com.inferno.gallery.workers.utils.ScanThermalPacer(
                context = applicationContext,
                workerTag = "SmartSearch",
                batchSize = if (useGemma2) 20 else 25,
                cooldownMs = if (useGemma2) 1500L else 2500L,
                interItemYieldMs = if (useGemma2) 0L else 40L,
                requireCharging = requireCharging
            )
            if (!pacer.checkCanContinue { isStopped }) {
                thermalYielded.set(true)
                return@withInferenceLock
            }

            coroutineScope {
                // 1. Loading Stage (IO thread)
                launch(Dispatchers.IO) {
                    val queue = com.inferno.gallery.workers.utils.ScanQueue(
                        first = unindexedIds,
                        id = { it },
                        reload = {
                            val (cfg, excl) = com.inferno.gallery.data.ai.AiIndexingSupport.loadScope(applicationContext)
                            if (useGemma2) {
                                com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedGemma2Ids(db, cfg, excl)
                            } else {
                                com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedSmartIds(db, cfg, excl)
                            }
                        }
                    )
                    while (true) {
                        if (isStopped || thermalYielded.get()) break
                        val mediaId = queue.next() ?: break
                        var entity: com.inferno.gallery.data.db.CoreMediaEntity? = null
                        try {
                            entity = db.mediaDao().getMediaById(mediaId)
                            if (entity == null || !aiConfig.isBucketEligible(
                                    com.inferno.gallery.data.ai.AiIndexingFeature.SMART_SEARCH,
                                    entity.bucketName,
                                    galleryExcluded
                                )
                            ) {
                                // Deleted or excluded, skip
                                continue
                            }
                            if (entity.isVideo && useGemma2) {
                                loadChannel.send(
                                    LoadedImage(
                                        mediaId = mediaId,
                                        bitmap = null,
                                        name = entity.name,
                                        dateModified = entity.dateModified,
                                        size = entity.size,
                                        isVideo = true,
                                        uriString = entity.uriString,
                                        filePath = entity.filePath
                                    )
                                )
                            } else {
                                val bitmap = decodeDownsampledBitmap(applicationContext, entity.filePath, entity.uriString)
                                if (bitmap != null) {
                                    loadChannel.send(
                                        LoadedImage(
                                            mediaId = mediaId,
                                            bitmap = bitmap,
                                            name = entity.name,
                                            dateModified = entity.dateModified,
                                            size = entity.size
                                        )
                                    )
                                } else {
                                    // Invalid file format / corrupt image, mark failed
                                    Log.w(TAG, "Bitmap decoding returned null for ${entity.name}. Marking failed.")
                                    db.embeddingStatusDao().upsertStatus(
                                        MediaEmbeddingStatusEntity(
                                            mediaId = mediaId,
                                            status = MediaEmbeddingEntity.STATUS_FAILED_PERMANENT,
                                            dateModified = entity.dateModified,
                                            size = entity.size,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                    )
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            val status = classifyDecodeThrowable(e)
                            Log.e(TAG, "Failed loading $mediaId (${e.javaClass.simpleName}: ${e.message}). Marking $status.")
                            val fallback = entity
                            if (fallback != null) {
                                db.embeddingStatusDao().upsertStatus(
                                    MediaEmbeddingStatusEntity(
                                        mediaId = mediaId,
                                        status = status,
                                        dateModified = fallback.dateModified,
                                        size = fallback.size,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    }
                    loadChannel.close()
                }

                // 2. Inference Stage (Isolated CPU thread; micro-batches of 4 for Gemma-2 photos)
                launch(aiDispatcher) {
                    val photoBatch = ArrayList<LoadedImage>(4)
                    try {
                        for (loaded in loadChannel) {
                            if (isStopped || thermalYielded.get()) {
                                loaded.bitmap?.let { if (!it.isRecycled) it.recycle() }
                                break
                            }
                            if (useGemma2 && !loaded.isVideo && loaded.bitmap != null) {
                                photoBatch.add(loaded)
                                while (photoBatch.size < 4) {
                                    val next = loadChannel.tryReceive().getOrNull() ?: break
                                    if (!next.isVideo && next.bitmap != null) {
                                        photoBatch.add(next)
                                    } else {
                                        // Flush current photo batch first, then handle this video/item
                                        if (photoBatch.isNotEmpty()) {
                                            com.inferno.gallery.data.IndexingProgressManager.updateClipProgress(
                                                isIndexing = true,
                                                progress = alreadyIndexed + processedCount,
                                                total = totalCount,
                                                currentImageName = photoBatch.last().name
                                            )
                                            try {
                                                val embs = gemmaEngine.encodeImagesBatch(photoBatch.mapNotNull { it.bitmap })
                                                for (i in photoBatch.indices) {
                                                    val item = photoBatch[i]
                                                    val emb = embs.getOrNull(i) ?: continue
                                                    embedChannel.send(
                                                        EmbeddedImage(item.mediaId, emb, item.name, item.dateModified, item.size)
                                                    )
                                                }
                                            } finally {
                                                photoBatch.forEach { it.bitmap?.let { b -> if (!b.isRecycled) b.recycle() } }
                                                val batchCount = photoBatch.size
                                                photoBatch.clear()
                                                if (!pacer.recordBatchAndThrottle(batchCount) { isStopped }) {
                                                    thermalYielded.set(true)
                                                }
                                            }
                                        }
                                        if (thermalYielded.get() || isStopped) {
                                            next.bitmap?.let { if (!it.isRecycled) it.recycle() }
                                            break
                                        }
                                        // Process video item individually
                                        try {
                                            com.inferno.gallery.data.IndexingProgressManager.updateClipProgress(
                                                isIndexing = true,
                                                progress = alreadyIndexed + processedCount,
                                                total = totalCount,
                                                currentImageName = next.name
                                            )
                                            val emb = if (next.isVideo) {
                                                gemmaEngine.encodeVideo(applicationContext, next.uriString, next.filePath)
                                            } else null
                                            if (emb != null) {
                                                embedChannel.send(
                                                    EmbeddedImage(next.mediaId, emb, next.name, next.dateModified, next.size)
                                                )
                                            }
                                        } finally {
                                            next.bitmap?.let { if (!it.isRecycled) it.recycle() }
                                        }
                                        if (!pacer.recordItemAndThrottle({ isStopped })) {
                                            thermalYielded.set(true)
                                        }
                                        break
                                    }
                                }
                                if (thermalYielded.get() || isStopped) break
                                if (photoBatch.isEmpty()) continue
                                com.inferno.gallery.data.IndexingProgressManager.updateClipProgress(
                                    isIndexing = true,
                                    progress = alreadyIndexed + processedCount,
                                    total = totalCount,
                                    currentImageName = photoBatch.last().name
                                )
                                val batchSizeNow = photoBatch.size
                                try {
                                    val embs = gemmaEngine.encodeImagesBatch(photoBatch.mapNotNull { it.bitmap })
                                    for (i in photoBatch.indices) {
                                        val item = photoBatch[i]
                                        val emb = embs.getOrNull(i)
                                        if (emb == null) {
                                            Log.w(TAG, "Stage2 batch embedding null for ${item.name}")
                                            continue
                                        }
                                        embedChannel.send(
                                            EmbeddedImage(item.mediaId, emb, item.name, item.dateModified, item.size)
                                        )
                                    }
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Throwable) {
                                    Log.e(TAG, "Stage2 batch failed: ${e.message}")
                                } finally {
                                    photoBatch.forEach { it.bitmap?.let { b -> if (!b.isRecycled) b.recycle() } }
                                    photoBatch.clear()
                                }
                                if (!pacer.recordBatchAndThrottle(batchSizeNow) { isStopped }) {
                                    thermalYielded.set(true)
                                    break
                                }
                                continue
                            }

                            try {
                                com.inferno.gallery.data.IndexingProgressManager.updateClipProgress(
                                    isIndexing = true,
                                    progress = alreadyIndexed + processedCount,
                                    total = totalCount,
                                    currentImageName = loaded.name
                                )
                                val embedding = when {
                                    loaded.isVideo && useGemma2 ->
                                        gemmaEngine.encodeVideo(applicationContext, loaded.uriString, loaded.filePath)
                                    useGemma2 && loaded.bitmap != null ->
                                        gemmaEngine.encodeImage(loaded.bitmap)
                                    loaded.bitmap != null ->
                                        searchEngine.encodeImage(loaded.bitmap)
                                    else -> null
                                }
                                if (embedding == null) {
                                    Log.w(TAG, "Stage2 embedding returned null for ${loaded.name} (useGemma2=$useGemma2, isVideo=${loaded.isVideo})")
                                    continue
                                }
                                embedChannel.send(
                                    EmbeddedImage(
                                        mediaId = loaded.mediaId,
                                        embedding = embedding,
                                        name = loaded.name,
                                        dateModified = loaded.dateModified,
                                        size = loaded.size
                                    )
                                )
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                Log.e(TAG, "Stage2 embedding failed for ${loaded.name}: ${e.message}")
                            } finally {
                                loaded.bitmap?.let { if (!it.isRecycled) it.recycle() }
                            }
                            if (!pacer.recordItemAndThrottle { isStopped }) {
                                thermalYielded.set(true)
                                break
                            }
                        }
                    } finally {
                        photoBatch.forEach { it.bitmap?.let { b -> if (!b.isRecycled) b.recycle() } }
                        photoBatch.clear()
                        while (true) {
                            val remaining = loadChannel.tryReceive().getOrNull() ?: break
                            remaining.bitmap?.let { if (!it.isRecycled) it.recycle() }
                        }
                        embedChannel.close()
                    }
                }

                // 3. Database Writing Stage (IO thread)
                launch(Dispatchers.IO) {
                    for (embedded in embedChannel) {
                        if (isStopped) break
                        try {
                            if (useGemma2) {
                                db.gemma2EmbeddingDao().insertEmbedding(
                                    Gemma2EmbeddingEntity(
                                        mediaId = embedded.mediaId,
                                        embedding = embedded.embedding,
                                        dateModified = embedded.dateModified,
                                        size = embedded.size
                                    )
                                )
                            } else {
                                db.embeddingDao().insertEmbedding(
                                    MediaEmbeddingEntity(
                                        mediaId = embedded.mediaId,
                                        embedding = embedded.embedding,
                                        dateModified = embedded.dateModified,
                                        size = embedded.size
                                    )
                                )
                            }
                            db.embeddingStatusDao().deleteStatus(embedded.mediaId)
                            processedCount++

                            val sample = embedded.embedding.take(5).joinToString(", ")
                            val nonZero = embedded.embedding.count { it != 0f }
                            Log.d(TAG, "Inserted embedding for ${embedded.name} (ID: ${embedded.mediaId}). Size: ${embedded.embedding.size}, Non-Zero count: $nonZero, Sample: [$sample]")

                            val current = alreadyIndexed + processedCount
                            com.inferno.gallery.data.IndexingProgressManager.updateClipProgress(
                                isIndexing = true,
                                progress = current,
                                total = totalCount,
                                currentImageName = embedded.name
                            )
                            val nowMs = android.os.SystemClock.elapsedRealtime()
                            if (processedCount == unindexedIds.size || nowMs - lastProgressUpdateMs >= 1500L) {
                                lastProgressUpdateMs = nowMs
                                setProgress(workDataOf(
                                    "progress" to current,
                                    "total" to totalCount,
                                    "current_image" to embedded.name
                                ))
                            }
                            safeSetForeground(
                                applicationContext.getString(
                                    R.string.worker_smart_images_scanned,
                                    current,
                                    totalCount
                                )
                            )
                        } catch (e: Exception) {
                            Log.e(TAG, "Stage3 db insert failed for media ID ${embedded.mediaId}: ${e.message}")
                        }
                    }
                }
            }
            }

            Log.d(TAG, "Smart Search indexing complete. Indexed $processedCount images.")
            return if (isStopped || thermalYielded.get()) Result.retry() else Result.success()

        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "SmartSearchIndexWorker failed fatally: ${e.message}", e)
            return Result.retry()
        } finally {
            withContext(NonCancellable) {
                if (visionModelAcquired) {
                    searchEngine.releaseVisionModel()
                }
                if (gemmaModelLoaded) {
                    gemmaEngine.closeSessions()
                }
                val db = DatabaseProvider.getDatabase(applicationContext)
                val scope = runCatching {
                    com.inferno.gallery.data.ai.AiIndexingSupport.loadScope(applicationContext)
                }.getOrNull()
                val total = if (scope != null) {
                    runCatching {
                        com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleTotalCount(
                            db,
                            com.inferno.gallery.data.ai.AiIndexingFeature.SMART_SEARCH,
                            scope.first,
                            scope.second
                        )
                    }.getOrDefault(0)
                } else 0
                val unindexed = if (scope != null) {
                    runCatching {
                        if (useGemma2) {
                            com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedGemma2Count(
                                db,
                                scope.first,
                                scope.second
                            )
                        } else {
                            com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedSmartCount(
                                db,
                                scope.first,
                                scope.second
                            )
                        }
                    }.getOrDefault(0)
                } else 0
                if (!isStopped) {
                    com.inferno.gallery.data.IndexingProgressManager.updateClipProgress(
                        isIndexing = false,
                        progress = (total - unindexed).coerceAtLeast(0),
                        total = total,
                        currentImageName = null
                    )
                }
            }
        }
    }
}
