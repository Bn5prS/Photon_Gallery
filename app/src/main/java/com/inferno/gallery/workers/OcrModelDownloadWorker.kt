package com.inferno.gallery.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.inferno.gallery.R
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.ai.OcrModelRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Downloads and SHA-256 verifies the Apache-2.0 PaddleOCR PP-OCRv5 Mobile ONNX models
 * (`det` ~4.6 MB + `rec` ~15.8 MB = ~20.4 MB total) from official PaddlePaddle Hugging Face repos.
 */
class OcrModelDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "OcrModelDownloadWorker"
        const val UNIQUE_WORK_NAME = "OcrModelDownloadWorker"
        private const val NOTIFICATION_ID = 58
        private const val CHANNEL_ID = "ocr_model_download_channel"
    }

    private data class DownloadTarget(
        val url: String,
        val fileName: String,
        val expectedSize: Long,
        val expectedSha256: String
    )

    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo(applicationContext.getString(R.string.worker_ocr_dl_preparing))

    private fun createForegroundInfo(progress: String, progressPercent: Int = -1): ForegroundInfo {
        val context = applicationContext
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.worker_ocr_dl_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = context.getString(R.string.worker_ocr_dl_channel_desc) }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(R.string.worker_ocr_dl_notif_title))
            .setContentText(progress)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setSilent(true)

        if (progressPercent in 0..100) {
            builder.setProgress(100, progressPercent, false)
        } else {
            builder.setProgress(100, 0, true)
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, builder.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, builder.build())
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(NOTIFICATION_ID)
        setProgress(
            workDataOf(
                "progress" to 0,
                "bytesDownloaded" to 0L,
                "totalBytes" to OcrModelRegistry.TOTAL_MODEL_SIZE,
                "speedBytesPerSec" to 0L
            )
        )

        val targetDir = File(context.filesDir, OcrModelRegistry.MODEL_DIR).apply {
            if (!exists()) mkdirs()
        }

        val targets = listOf(
            DownloadTarget(
                url = OcrModelRegistry.DET_MODEL_URL,
                fileName = OcrModelRegistry.DET_MODEL_NAME,
                expectedSize = OcrModelRegistry.DET_MODEL_SIZE,
                expectedSha256 = OcrModelRegistry.DET_MODEL_SHA256
            ),
            DownloadTarget(
                url = OcrModelRegistry.REC_MODEL_URL,
                fileName = OcrModelRegistry.REC_MODEL_NAME,
                expectedSize = OcrModelRegistry.REC_MODEL_SIZE,
                expectedSha256 = OcrModelRegistry.REC_MODEL_SHA256
            )
        )

        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(2, 2, TimeUnit.MINUTES))
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .build()

        val totalExpected = targets.sumOf { it.expectedSize }
        var completedBytes = 0L
        var lastSpeedTimestamp = System.currentTimeMillis()
        var lastSpeedBytes = 0L
        var currentSpeedBytesPerSec = 0L

        try {
            val bundledAssets = runCatching { context.assets.list("models") ?: emptyArray() }
                .getOrDefault(emptyArray())

            for (target in targets) {
                if (isStopped) return@withContext Result.failure()

                val targetFile = File(targetDir, target.fileName)

                // 1. Already present and valid
                if (targetFile.exists() && targetFile.length() > 1024 * 1024L) {
                    if (verifyChecksum(targetFile, target.expectedSha256)) {
                        completedBytes += target.expectedSize
                        val pct = ((completedBytes * 100) / totalExpected).toInt().coerceIn(0, 100)
                        setProgress(
                            workDataOf(
                                "progress" to pct,
                                "bytesDownloaded" to completedBytes,
                                "totalBytes" to totalExpected,
                                "speedBytesPerSec" to currentSpeedBytesPerSec
                            )
                        )
                        continue
                    } else {
                        Log.w(TAG, "Existing OCR model ${target.fileName} failed checksum, redownloading.")
                        targetFile.delete()
                    }
                }

                // 2. Optional bundled fallback in assets/models/
                if (bundledAssets.contains(target.fileName)) {
                    runCatching {
                        context.assets.open("models/${target.fileName}").use { input ->
                            FileOutputStream(targetFile).use { output -> input.copyTo(output) }
                        }
                    }
                    if (targetFile.exists() && verifyChecksum(targetFile, target.expectedSha256)) {
                        Log.d(TAG, "Copied ${target.fileName} from bundled assets.")
                        completedBytes += target.expectedSize
                        val pct = ((completedBytes * 100) / totalExpected).toInt().coerceIn(0, 100)
                        setProgress(
                            workDataOf(
                                "progress" to pct,
                                "bytesDownloaded" to completedBytes,
                                "totalBytes" to totalExpected,
                                "speedBytesPerSec" to currentSpeedBytesPerSec
                            )
                        )
                        continue
                    } else {
                        targetFile.delete()
                    }
                }

                // 3. Download from official PaddlePaddle Hugging Face repo
                val tempFile = File(targetDir, "${target.fileName}.tmp")
                val request = Request.Builder()
                    .url(target.url)
                    .header("User-Agent", "PhotonGallery-ModelDownloader/4.4")
                    .build()

                val response = client.newCall(request).execute()
                if (!response.isSuccessful) {
                    Log.e(TAG, "Failed downloading ${target.fileName}: HTTP ${response.code}")
                    response.close()
                    return@withContext Result.retry()
                }

                val body = response.body ?: run {
                    response.close()
                    return@withContext Result.retry()
                }

                var fileBytes = 0L
                val buffer = ByteArray(32 * 1024)
                var lastUpdate = 0L

                try {
                    body.byteStream().use { input: InputStream ->
                        BufferedOutputStream(FileOutputStream(tempFile)).use { output ->
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                if (isStopped) {
                                    tempFile.delete()
                                    return@withContext Result.failure()
                                }
                                output.write(buffer, 0, read)
                                fileBytes += read
                                val currentTotal = completedBytes + fileBytes
                                val now = System.currentTimeMillis()
                                val timeDelta = now - lastSpeedTimestamp
                                if (timeDelta >= 500L) {
                                    val bytesDelta = currentTotal - lastSpeedBytes
                                    if (bytesDelta >= 0) {
                                        currentSpeedBytesPerSec = (bytesDelta * 1000L) / timeDelta
                                    }
                                    lastSpeedTimestamp = now
                                    lastSpeedBytes = currentTotal
                                }
                                if (now - lastUpdate > 400L) {
                                    lastUpdate = now
                                    val pct = ((currentTotal * 100) / totalExpected).toInt().coerceIn(0, 100)
                                    setProgress(
                                        workDataOf(
                                            "progress" to pct,
                                            "bytesDownloaded" to currentTotal,
                                            "totalBytes" to totalExpected,
                                            "speedBytesPerSec" to currentSpeedBytesPerSec
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                } finally {
                    response.close()
                }

                if (!verifyChecksum(tempFile, target.expectedSha256)) {
                    Log.e(TAG, "SHA-256 verification failed for ${target.fileName}.")
                    tempFile.delete()
                    return@withContext Result.retry()
                }

                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                completedBytes += target.expectedSize
                Log.d(TAG, "OCR model ${target.fileName} downloaded and verified.")
            }

            setProgress(
                workDataOf(
                    "progress" to 100,
                    "bytesDownloaded" to totalExpected,
                    "totalBytes" to totalExpected,
                    "speedBytesPerSec" to currentSpeedBytesPerSec
                )
            )
            triggerAutoOcrIndexing(context)
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading OCR models: ${e.message}", e)
            Result.retry()
        } finally {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(NOTIFICATION_ID)
        }
    }

    private suspend fun triggerAutoOcrIndexing(context: Context) {
        try {
            val settingsRepo = SettingsRepository.getInstance(context)
            val enabled = settingsRepo.ocrIndexingEnabledFlow.first()
            if (!enabled) return

            val request = OneTimeWorkRequestBuilder<OcrIndexWorker>()
                .setConstraints(
                    com.inferno.gallery.workers.utils.AiWorkerCoordinator.buildBackgroundAiConstraints(requireCharging = true)
                )
                .setInputData(
                    workDataOf(com.inferno.gallery.workers.utils.AiWorkerCoordinator.KEY_REQUIRE_CHARGING to true)
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "OcrIndexWorker",
                ExistingWorkPolicy.KEEP,
                request
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not auto-trigger OcrIndexWorker: ${e.message}")
        }
    }

    private fun verifyChecksum(file: File, expectedSha256: String): Boolean {
        if (expectedSha256.isBlank()) return true
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                var read = input.read(buffer)
                while (read > 0) {
                    digest.update(buffer, 0, read)
                    read = input.read(buffer)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            actual.equals(expectedSha256, ignoreCase = true)
        } catch (e: Exception) {
            Log.e(TAG, "Checksum error for ${file.name}: ${e.message}")
            false
        }
    }
}
