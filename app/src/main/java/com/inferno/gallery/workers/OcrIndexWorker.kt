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
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.data.db.DatabaseProvider
import android.graphics.BitmapFactory
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine

class OcrIndexWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "OcrIndexWorker"
        private const val NOTIFICATION_ID = 44
        private const val CHANNEL_ID = "ocr_indexing_channel"
        private const val WRITE_BATCH_SIZE = 25
        private const val LOAD_CHANNEL_CAPACITY = 2
        private const val EMBED_CHANNEL_CAPACITY = 2
        private const val WORKER_META_PREFS = "photon_worker_meta"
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
        val extractedText: String?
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

            // Downsample if either dimension exceeds 2560px (preserves full resolution on standard phone screenshots)
            val maxDim = 2560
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
        com.inferno.gallery.data.IndexingProgressManager.updateOcrProgress(
            isIndexing = true,
            progress = 0,
            total = 0,
            currentImageName = applicationContext.getString(R.string.worker_ocr_initializing)
        )
        try {
            safeSetForeground(applicationContext.getString(R.string.worker_ocr_starting))

            val db = DatabaseProvider.getDatabase(applicationContext)
            val (aiConfig, galleryExcluded) = com.inferno.gallery.data.ai.AiIndexingSupport.loadScope(applicationContext)

            val (unindexed, totalImageCount) = withContext(Dispatchers.IO) {
                val eligibleTotal = com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleTotalCount(
                    db,
                    com.inferno.gallery.data.ai.AiIndexingFeature.OCR_TEXT,
                    aiConfig,
                    galleryExcluded
                )
                // One-time self-healing check: only reset if an older build marked photos indexed without FTS.
                // Mark completion permanently so galleries with zero recognizable text do not loop infinitely.
                val workerPrefs = applicationContext.getSharedPreferences(WORKER_META_PREFS, Context.MODE_PRIVATE)
                val recoveryDone = workerPrefs.getBoolean(KEY_OCR_FTS_RECOVERY_V1_DONE, false)
                if (!recoveryDone) {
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

                    if (shouldRunOneTimeEmptyFtsRecovery(recoveryDone, ftsCount, totalIndexed, eligibleTotal)) {
                        Log.w(TAG, "One-time self-healing: Found $totalIndexed eligible photos marked as indexed, but image_fts has 0 rows. Resetting OCR index status once.")
                        db.mediaDao().resetOcrIndexStatus()
                        workerPrefs.edit().putBoolean(KEY_OCR_FTS_RECOVERY_V1_DONE, true).apply()
                    } else if (ftsCount > 0 || totalIndexed > 0) {
                        workerPrefs.edit().putBoolean(KEY_OCR_FTS_RECOVERY_V1_DONE, true).apply()
                    }
                }

                val list = com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedOcrMedia(
                    db,
                    aiConfig,
                    galleryExcluded
                )
                list to eligibleTotal.coerceAtLeast(list.size)
            }

            if (unindexed.isEmpty()) {
                Log.d(TAG, "Nothing to index in eligible folders.")
                return Result.success()
            }

            val alreadyIndexed = (totalImageCount - unindexed.size).coerceAtLeast(0)
            var processedCount = 0
            val recentUris = ArrayDeque<String>(5)

            Log.d(TAG, "OCR indexing started. Unindexed: ${unindexed.size}, total: $totalImageCount")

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

            val loadChannel  = Channel<LoadedImage>(LOAD_CHANNEL_CAPACITY)
            val embedChannel = Channel<EmbeddedImage>(EMBED_CHANNEL_CAPACITY)

            coroutineScope {
                launch(Dispatchers.IO) {
                    try {
                        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                    } catch (_: Throwable) {}
                    for (entity in unindexed) {
                        if (isStopped) break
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
                        delay(15L)
                    }
                    loadChannel.close()
                }

                launch(Dispatchers.Default.limitedParallelism(1)) {
                    try {
                        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                    } catch (_: Throwable) {}
                    val pacer = com.inferno.gallery.workers.utils.ScanThermalPacer(applicationContext, "OCR")
                    val textRecognizer = com.google.mlkit.vision.text.TextRecognition.getClient(
                        com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS
                    )

                    try {
                        for (loaded in loadChannel) {
                            if (isStopped) {
                                loaded.bitmap.recycle()
                                break
                            }
                            try {
                                val inputImage = com.google.mlkit.vision.common.InputImage.fromBitmap(
                                    loaded.bitmap,
                                    loaded.rotationDegrees
                                )
                                val extractedText = suspendCancellableCoroutine { cont ->
                                    textRecognizer.process(inputImage)
                                        .addOnSuccessListener { visionText ->
                                            if (cont.isActive) {
                                                cont.resumeWith(kotlin.Result.success(visionText.text))
                                            }
                                        }
                                        .addOnFailureListener { e ->
                                            Log.w(TAG, "ML Kit OCR failed for ${loaded.entity.name}: ${e.message}")
                                            if (cont.isActive) {
                                                cont.resumeWith(kotlin.Result.success(null))
                                            }
                                        }
                                        .addOnCanceledListener {
                                            if (cont.isActive) {
                                                cont.cancel()
                                            }
                                        }
                                }

                                embedChannel.send(EmbeddedImage(loaded.entity, extractedText))

                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                Log.e(TAG, "Stage2 inference failed for ${loaded.entity.name}: ${e.message}")
                            } finally {
                                if (!loaded.bitmap.isRecycled) {
                                    loaded.bitmap.recycle()
                                }
                            }
                            pacer.recordItemAndThrottle { isStopped }
                        }
                    } finally {
                        while (true) {
                            val remaining = loadChannel.tryReceive().getOrNull() ?: break
                            if (!remaining.bitmap.isRecycled) remaining.bitmap.recycle()
                        }
                        runCatching { textRecognizer.close() }
                        embedChannel.close()
                    }
                }

                launch(Dispatchers.IO) {
                    try {
                        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                    } catch (_: Throwable) {}
                    val ocrIndexedBatch  = mutableListOf<Long>()

                    suspend fun flush() {
                        if (ocrIndexedBatch.isNotEmpty()) {
                            ocrIndexedBatch.chunked(500).forEach { chunk ->
                                db.mediaDao().markOcrIndexed(chunk)
                            }
                        }
                        ocrIndexedBatch.clear()
                    }

                    for (embedded in embedChannel) {
                        if (isStopped) break

                        if (embedded.extractedText != null) {
                            if (embedded.extractedText.isNotBlank()) {
                                DatabaseProvider.insertFtsRow(db, embedded.entity.id, embedded.extractedText, "")
                            }
                            // Classify document categories
                            val categories = com.inferno.gallery.data.ai.DocumentClassifier.classify(
                                extractedText = embedded.extractedText,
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
                        } else {
                            // ML Kit threw an exception (e.g. model still downloading or engine error).
                            // Do NOT mark as indexed so it can be scanned when the engine is ready!
                            Log.w(TAG, "Skipping marking ${embedded.entity.name} as indexed due to OCR engine failure.")
                        }

                        processedCount++
                        recentUris.addLast(embedded.entity.uriString)
                        if (recentUris.size > 5) recentUris.removeFirst()

                        if (ocrIndexedBatch.size >= WRITE_BATCH_SIZE) {
                            flush()
                        }

                        val current = alreadyIndexed + processedCount
                        com.inferno.gallery.data.IndexingProgressManager.updateOcrProgress(
                            isIndexing = true,
                            progress = current,
                            total = totalImageCount,
                            currentImageName = embedded.entity.name
                        )
                        setProgress(workDataOf(
                            "progress" to current,
                            "total" to totalImageCount,
                            "current_image" to embedded.entity.name,
                            "recent_uris" to recentUris.toTypedArray()
                        ))
                        safeSetForeground(
                            applicationContext.getString(
                                R.string.worker_ocr_images_progress,
                                current,
                                totalImageCount
                            )
                        )
                    }

                    flush()
                }
            } 

            Log.d(TAG, "OCR indexing complete. Indexed $processedCount images.")
            return Result.success()

        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "OcrIndexWorker failed fatally: ${e.message}")
            e.printStackTrace()
            return Result.retry()
        } finally {
            withContext(kotlinx.coroutines.NonCancellable) {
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
