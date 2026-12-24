package com.inferno.gallery.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.exifinterface.media.ExifInterface
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.inferno.gallery.R
import com.inferno.gallery.data.ai.OcrEngine
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.decoder.RawImageHelper
import android.graphics.BitmapFactory
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OcrIndexWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "OcrIndexWorker"
        private const val NOTIFICATION_ID = 44
        private const val CHANNEL_ID = "ocr_indexing_channel"
        private const val WRITE_BATCH_SIZE = 5
        private const val LOAD_CHANNEL_CAPACITY = 2
        private const val EMBED_CHANNEL_CAPACITY = 2
        private const val WORKER_PREFS = "ocr_index_worker_state"
        private const val KEY_OCR_FTS_RECOVERY_V1_DONE = "ocr_fts_recovery_v1_done"

        internal fun shouldRunOneTimeEmptyFtsRecovery(
            alreadyRan: Boolean,
            ftsCount: Int,
            totalIndexed: Int,
            eligibleTotal: Int
        ): Boolean = !alreadyRan && ftsCount == 0 && totalIndexed > 0 && eligibleTotal > 0
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo(applicationContext.getString(R.string.worker_ocr_preparing))

    private fun createForegroundInfo(progress: String): ForegroundInfo {
        val context = applicationContext
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.worker_ocr_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = context.getString(R.string.worker_ocr_channel_desc) }
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(R.string.worker_ocr_notif_title))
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
        val entity: CoreMediaEntity,
        val bitmap: Bitmap,
        val rotationDegrees: Int = 0
    )

    private data class EmbeddedImage(
        val entity: CoreMediaEntity,
        val ocrResult: com.inferno.gallery.data.ai.OcrResult?
    )

    private data class OcrWorkPlan(
        val items: List<CoreMediaEntity>,
        val backfillIds: Set<Long>,
        val eligibleTotal: Int,
        val unindexedCount: Int
    )

    private fun getExifOrientationDegrees(context: Context, filePath: String, uriString: String): Int {
        return try {
            openInputStream(context, filePath, uriString).use { input ->
                val orientation = ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
                when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            }
        } catch (e: Exception) {
            0
        }
    }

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

    private fun decodeOcrBitmap(context: Context, filePath: String, uriString: String): Bitmap? {
        var input: InputStream? = null
        try {
            input = openInputStream(context, filePath, uriString)
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeStream(input, null, options)
            input.close()

            if (options.outWidth <= 0 || options.outHeight <= 0) {
                return null
            }

            // Downsample if either dimension exceeds 1600px (DBNet downscales to <=736px while keeping sharp line crops)
            val maxDim = 1600
            var sampleSize = 1
            var w = options.outWidth
            var h = options.outHeight
            while (w > maxDim || h > maxDim) {
                sampleSize *= 2
                w /= 2
                h /= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            input = openInputStream(context, filePath, uriString)
            val decoded = BitmapFactory.decodeStream(input, null, decodeOptions)
            return decoded
        } finally {
            try {
                input?.close()
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun doWork(): Result {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        } catch (_: Throwable) {}
        (applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(NOTIFICATION_ID)
        try {
            safeSetForeground(applicationContext.getString(R.string.worker_ocr_starting))

            val ocrEngine = OcrEngine.getInstance(applicationContext)
            if (!OcrEngine.isSupported()) {
                Log.w(TAG, "Device architecture does not support ONNX Runtime OCR inference.")
                return Result.success()
            }
            if (!ocrEngine.isModelDownloaded()) {
                Log.d(TAG, "PP-OCRv5 models not downloaded yet. Deferring OCR indexing until user downloads models.")
                return Result.success()
            }

            val db = DatabaseProvider.getDatabase(applicationContext)
            val (aiConfig, galleryExcluded) = com.inferno.gallery.data.ai.AiIndexingSupport.loadScope(applicationContext)

            val (unindexed, backfillIds, totalImageCount, unindexedCount) = withContext(Dispatchers.IO) {
                val eligibleTotal = com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleTotalCount(
                    db,
                    com.inferno.gallery.data.ai.AiIndexingFeature.OCR_TEXT,
                    aiConfig,
                    galleryExcluded
                )
                // One-time self-healing check: if eligible photos are marked indexed for OCR, but image_fts
                // is completely empty (older buggy builds), reset is_indexed_ocr at most once so they can
                // be processed without trapping textless galleries in an infinite reset loop.
                val workerPrefs = applicationContext.getSharedPreferences(WORKER_PREFS, Context.MODE_PRIVATE)
                val alreadyRanRecovery = workerPrefs.getBoolean(KEY_OCR_FTS_RECOVERY_V1_DONE, false)
                val ftsCount = try {
                    val cursor = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM image_fts")
                    cursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
                } catch (_: Exception) { 0 }

                val unindexedBefore = com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedOcrCount(
                    db,
                    aiConfig,
                    galleryExcluded
                )
                val totalIndexed = (eligibleTotal - unindexedBefore).coerceAtLeast(0)

                if (shouldRunOneTimeEmptyFtsRecovery(alreadyRanRecovery, ftsCount, totalIndexed, eligibleTotal)) {
                    Log.w(TAG, "Self-healing: Found $totalIndexed eligible photos marked as indexed, but image_fts has 0 rows. Resetting OCR index status (one-time).")
                    db.mediaDao().resetOcrIndexStatus()
                    workerPrefs.edit().putBoolean(KEY_OCR_FTS_RECOVERY_V1_DONE, true).apply()
                } else if (!alreadyRanRecovery && (ftsCount > 0 || totalIndexed == 0)) {
                    workerPrefs.edit().putBoolean(KEY_OCR_FTS_RECOVERY_V1_DONE, true).apply()
                }

                val list = com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedOcrMedia(
                    db,
                    aiConfig,
                    galleryExcluded
                )
                val backfillList = com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleOcrLayoutBackfillMedia(
                    db,
                    aiConfig,
                    galleryExcluded
                )
                val merged = if (backfillList.isEmpty()) list else list + backfillList
                val backfillIdSet = backfillList.map { it.id }.toHashSet()
                OcrWorkPlan(
                    items = merged,
                    backfillIds = backfillIdSet,
                    eligibleTotal = eligibleTotal.coerceAtLeast(list.size),
                    unindexedCount = list.size
                )
            }

            if (unindexed.isEmpty()) {
                Log.d(TAG, "Nothing to index or backfill in eligible folders.")
                return Result.success()
            }

            val isBackfillOnly = unindexedCount == 0
            val alreadyIndexed = (totalImageCount - unindexedCount).coerceAtLeast(0)
            var processedNewCount = 0
            val recentUris = ArrayDeque<String>(5)

            Log.d(
                TAG,
                "OCR indexing started. New: $unindexedCount, layout backfill: ${backfillIds.size}, total: $totalImageCount"
            )

            if (!isBackfillOnly) {
                com.inferno.gallery.data.IndexingProgressManager.updateOcrProgress(
                    isIndexing = true,
                    progress = alreadyIndexed,
                    total = totalImageCount,
                    currentImageName = applicationContext.getString(R.string.worker_ocr_starting)
                )

                setProgress(workDataOf(
                    "progress" to alreadyIndexed,
                    "total" to totalImageCount,
                    "recent_uris" to emptyArray<String>()
                ))
            }

            val loadChannel  = Channel<LoadedImage>(LOAD_CHANNEL_CAPACITY)
            val embedChannel = Channel<EmbeddedImage>(EMBED_CHANNEL_CAPACITY)

            val requireCharging = inputData.getBoolean(
                com.inferno.gallery.workers.utils.AiWorkerCoordinator.KEY_REQUIRE_CHARGING,
                false
            )
            val thermalYielded = java.util.concurrent.atomic.AtomicBoolean(false)
            var lastProgressUpdateMs = 0L

            com.inferno.gallery.workers.utils.AiWorkerCoordinator.withInferenceLock {
            val pacer = com.inferno.gallery.workers.utils.ScanThermalPacer(
                context = applicationContext,
                workerTag = "OCR",
                batchSize = 25,
                cooldownMs = 2500L,
                interItemYieldMs = 40L,
                requireCharging = requireCharging
            )
            if (!pacer.checkCanContinue { isStopped }) {
                thermalYielded.set(true)
                return@withInferenceLock
            }

            coroutineScope {
                launch(Dispatchers.IO) {
                    try {
                        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                    } catch (_: Throwable) {}
                    val queue = com.inferno.gallery.workers.utils.ScanQueue(
                        first = unindexed,
                        id = { it.id },
                        reload = {
                            val (cfg, excl) = com.inferno.gallery.data.ai.AiIndexingSupport.loadScope(applicationContext)
                            com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedOcrMedia(db, cfg, excl)
                        }
                    )
                    while (true) {
                        if (isStopped || thermalYielded.get()) break
                        val entity = queue.next() ?: break
                        if (RawImageHelper.isDng(entity.mimeType, entity.name, entity.filePath)) {
                            // Text is unreadable in a small preview, so RAW files are skipped, not retried.
                            db.mediaDao().updateOcrIndexStatus(entity.id, true)
                            continue
                        }
                        try {
                            val bitmap = decodeOcrBitmap(applicationContext, entity.filePath, entity.uriString)
                            if (bitmap != null) {
                                val rotation = getExifOrientationDegrees(applicationContext, entity.filePath, entity.uriString)
                                loadChannel.send(LoadedImage(entity, bitmap, rotation))
                            } else {
                                Log.w(TAG, "Bitmap decoding returned null for OCR: ${entity.name}. Marking as indexed.")
                                db.mediaDao().updateOcrIndexStatus(entity.id, true)
                            }

                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: java.io.FileNotFoundException) {
                            Log.e(TAG, "FileNotFoundException loading ${entity.id} for OCR (${e.message}). Marking as indexed.")
                            runCatching { 
                                db.mediaDao().updateOcrIndexStatus(entity.id, true)
                            }
                        } catch (e: SecurityException) {
                            Log.e(TAG, "SecurityException loading ${entity.id} for OCR: ${e.message}. Skipping to retry later.")
                        } catch (e: Throwable) {
                            Log.e(TAG, "Stage1 load failed for ${entity.name}: ${e.message}")
                        }
                    }
                    loadChannel.close()
                }

                launch(Dispatchers.Default.limitedParallelism(1)) {
                    try {
                        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                    } catch (_: Throwable) {}
                    val engineLoaded = ocrEngine.loadModels()
                    if (!engineLoaded) {
                        Log.w(TAG, "PP-OCRv5 models failed to load; skipping batch without marking indexed.")
                    }

                    for (loaded in loadChannel) {
                        if (isStopped || thermalYielded.get()) {
                            loaded.bitmap.recycle()
                            continue
                        }
                        while (!isStopped && !thermalYielded.get() && ocrEngine.hasUiPriorityRequest()) {
                            delay(50L)
                        }
                        try {
                            val ocrResult = if (engineLoaded) {
                                ocrEngine.recognize(
                                    bitmap = loaded.bitmap,
                                    rotationDegrees = loaded.rotationDegrees,
                                    detLimitSideLen = com.inferno.gallery.data.ai.OcrModelRegistry.DET_INDEX_LIMIT_SIDE_LEN,
                                    recMaxWidth = com.inferno.gallery.data.ai.OcrModelRegistry.VIEWER_REC_MAX_WIDTH
                                )
                            } else {
                                null
                            }

                            embedChannel.send(EmbeddedImage(loaded.entity, ocrResult))

                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            Log.e(TAG, "Stage2 inference failed for ${loaded.entity.name}: ${e.message}")
                        } finally {
                            loaded.bitmap.recycle()
                        }
                        if (!pacer.recordItemAndThrottle { isStopped }) {
                            thermalYielded.set(true)
                        }
                    }
                    embedChannel.close()
                }

                launch(Dispatchers.IO) {
                    try {
                        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                    } catch (_: Throwable) {}
                    val ocrIndexedBatch = mutableListOf<Long>()
                    val ocrLayoutsBatch = mutableListOf<com.inferno.gallery.data.db.OcrLayoutEntity>()

                    suspend fun flush() {
                        if (ocrLayoutsBatch.isNotEmpty()) {
                            db.ocrLayoutDao().upsertLayouts(ocrLayoutsBatch.toList())
                            ocrLayoutsBatch.clear()
                        }
                        if (ocrIndexedBatch.isNotEmpty()) {
                            db.mediaDao().markOcrIndexedChunked(ocrIndexedBatch.toList())
                            ocrIndexedBatch.clear()
                        }
                    }

                    for (embedded in embedChannel) {
                        if (isStopped) continue

                        val isBackfillItem = embedded.entity.id in backfillIds
                        val res = embedded.ocrResult
                        if (res != null) {
                            val extractedText = res.fullText
                            if (!isBackfillItem && extractedText.isNotBlank()) {
                                DatabaseProvider.insertFtsRow(db, embedded.entity.id, extractedText, "")
                            }
                            if (res.imageWidth > 0 && res.imageHeight > 0) {
                                ocrLayoutsBatch.add(
                                    com.inferno.gallery.data.db.OcrLayoutEntity(
                                        mediaId = embedded.entity.id,
                                        dateModified = embedded.entity.dateModified,
                                        imageWidth = res.imageWidth,
                                        imageHeight = res.imageHeight,
                                        layoutBlob = com.inferno.gallery.data.ai.OcrResultCodec.encodeLines(res.lines)
                                    )
                                )
                            }
                            if (!isBackfillItem) {
                                // Classify document categories
                                val categories = com.inferno.gallery.data.ai.DocumentClassifier.classify(
                                    extractedText = extractedText,
                                    filePath = embedded.entity.filePath,
                                    bucketName = embedded.entity.bucketName
                                )
                                if (categories.isNotEmpty()) {
                                    val docEntities = categories.map { cat ->
                                        com.inferno.gallery.data.db.DocumentClassificationEntity(
                                            mediaId = embedded.entity.id,
                                            category = cat
                                        )
                                    }
                                    db.mediaDao().insertDocumentClassifications(docEntities)
                                }
                                // Valid OCR run completed (either found text or image contains no text). Mark indexed!
                                ocrIndexedBatch.add(embedded.entity.id)
                            }
                        } else if (!isBackfillItem) {
                            // PP-OCRv5 engine unavailable or failed on this item.
                            // Do NOT mark as indexed so it can be scanned when the engine is ready!
                            Log.w(TAG, "Skipping marking ${embedded.entity.name} as indexed due to OCR engine failure.")
                        }

                        if (!isBackfillItem) {
                            processedNewCount++
                            recentUris.addLast(embedded.entity.uriString)
                            if (recentUris.size > 5) recentUris.removeFirst()
                        }

                        if (ocrIndexedBatch.size >= WRITE_BATCH_SIZE || ocrLayoutsBatch.size >= WRITE_BATCH_SIZE) {
                            flush()
                        }

                        if (!isBackfillItem) {
                            val current = alreadyIndexed + processedNewCount
                            com.inferno.gallery.data.IndexingProgressManager.updateOcrProgress(
                                isIndexing = true,
                                progress = current,
                                total = totalImageCount,
                                currentImageName = embedded.entity.name
                            )
                            val nowMs = android.os.SystemClock.elapsedRealtime()
                            if (processedNewCount == unindexedCount || nowMs - lastProgressUpdateMs >= 1500L) {
                                lastProgressUpdateMs = nowMs
                                setProgress(workDataOf(
                                    "progress" to current,
                                    "total" to totalImageCount,
                                    "current_image" to embedded.entity.name,
                                    "recent_uris" to recentUris.toTypedArray()
                                ))
                            }
                            safeSetForeground(
                                applicationContext.getString(
                                    R.string.worker_ocr_images_progress,
                                    current,
                                    totalImageCount
                                )
                            )
                        }
                    }

                    flush()
                }
            }
            }

            Log.d(TAG, "OCR indexing complete. Indexed $processedNewCount new images, backfilled up to ${backfillIds.size} layouts.")
            return if (isStopped || thermalYielded.get()) Result.retry() else Result.success()

        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "OcrIndexWorker failed fatally: ${e.message}")
            e.printStackTrace()
            return Result.retry()
        } finally {
            withContext(kotlinx.coroutines.NonCancellable) {
                runCatching { OcrEngine.getInstance(applicationContext).unloadModels() }
                val db = DatabaseProvider.getDatabase(applicationContext)
                val scope = runCatching {
                    com.inferno.gallery.data.ai.AiIndexingSupport.loadScope(applicationContext)
                }.getOrNull()
                val total = if (scope != null) {
                    runCatching {
                        com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleTotalCount(
                            db,
                            com.inferno.gallery.data.ai.AiIndexingFeature.OCR_TEXT,
                            scope.first,
                            scope.second
                        )
                    }.getOrDefault(0)
                } else 0
                val unindexed = if (scope != null) {
                    runCatching {
                        com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedOcrCount(
                            db,
                            scope.first,
                            scope.second
                        )
                    }.getOrDefault(0)
                } else 0
                com.inferno.gallery.data.IndexingProgressManager.updateOcrProgress(
                    isIndexing = false,
                    progress = (total - unindexed).coerceAtLeast(0),
                    total = total,
                    currentImageName = null
                )
            }
        }
    }
}
