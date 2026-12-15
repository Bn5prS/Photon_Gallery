package com.inferno.gallery.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.inferno.gallery.R
import com.inferno.gallery.data.ai.EmbeddingGemmaEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Downloads the optional EmbeddingGemma-2 (q4 ONNX) multimodal search model pack (~315 MB)
 * for multilingual & descriptive semantic search.
 */
class Gemma2ModelDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "Gemma2DownloadWorker"
        const val UNIQUE_WORK_NAME = "Gemma2ModelDownloadWorker"
        private const val NOTIFICATION_ID = 61
        private const val CHANNEL_ID = "gemma2_model_download_channel"

        private const val BASE_URL = "https://huggingface.co/onnx-community/embeddinggemma-2-ONNX/resolve/main"
        const val TOTAL_MODEL_SIZE = 504_900_000L
    }

    private data class DownloadTarget(
        val url: String,
        val fileName: String
    )

    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo(applicationContext.getString(R.string.worker_model_dl_preparing))

    private fun createForegroundInfo(progress: String, progressPercent: Int = -1): ForegroundInfo {
        val context = applicationContext
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.worker_gemma2_dl_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = context.getString(R.string.worker_gemma2_dl_channel_desc) }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(R.string.worker_gemma2_dl_notif_title))
            .setContentText(progress)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)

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
        setProgress(
            workDataOf(
                "progress" to 0,
                "bytesDownloaded" to 0L,
                "totalBytes" to TOTAL_MODEL_SIZE
            )
        )

        val targetDir = File(context.filesDir, EmbeddingGemmaEngine.MODEL_DIR).apply {
            if (!exists()) mkdirs()
        }

        val targets = listOf(
            DownloadTarget("$BASE_URL/onnx/${EmbeddingGemmaEngine.VISION_MODEL_NAME}", EmbeddingGemmaEngine.VISION_MODEL_NAME),
            DownloadTarget("$BASE_URL/onnx/${EmbeddingGemmaEngine.VISION_DATA_NAME}", EmbeddingGemmaEngine.VISION_DATA_NAME),
            DownloadTarget("$BASE_URL/onnx/${EmbeddingGemmaEngine.AUDIO_MODEL_NAME}", EmbeddingGemmaEngine.AUDIO_MODEL_NAME),
            DownloadTarget("$BASE_URL/onnx/${EmbeddingGemmaEngine.AUDIO_DATA_NAME}", EmbeddingGemmaEngine.AUDIO_DATA_NAME),
            DownloadTarget("$BASE_URL/onnx/${EmbeddingGemmaEngine.TEXT_MODEL_NAME}", EmbeddingGemmaEngine.TEXT_MODEL_NAME),
            DownloadTarget("$BASE_URL/onnx/${EmbeddingGemmaEngine.TEXT_DATA_NAME}", EmbeddingGemmaEngine.TEXT_DATA_NAME),
            DownloadTarget("$BASE_URL/${EmbeddingGemmaEngine.TOKENIZER_NAME}", EmbeddingGemmaEngine.TOKENIZER_NAME)
        )

        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(2, 1, TimeUnit.MINUTES))
            .build()

        var bytesDownloadedSoFar = 0L
        var lastUpdateMs = 0L

        return@withContext try {
            for (target in targets) {
                val dest = File(targetDir, target.fileName)
                if (dest.exists() && dest.length() > 1024L) {
                    bytesDownloadedSoFar += dest.length()
                    continue
                }
                val tmp = File(targetDir, "${target.fileName}.tmp")
                val req = Request.Builder().url(target.url).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.e(TAG, "Failed downloading ${target.fileName}: HTTP ${resp.code}")
                        return@withContext Result.retry()
                    }
                    val body = resp.body ?: return@withContext Result.retry()
                    body.byteStream().use { input ->
                        BufferedOutputStream(FileOutputStream(tmp)).use { out ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                if (isStopped) return@withContext Result.failure()
                                val read = input.read(buf)
                                if (read == -1) break
                                out.write(buf, 0, read)
                                bytesDownloadedSoFar += read
                                val now = System.currentTimeMillis()
                                if (now - lastUpdateMs > 350L) {
                                    lastUpdateMs = now
                                    val pct = ((bytesDownloadedSoFar * 100L) / TOTAL_MODEL_SIZE).toInt().coerceIn(0, 99)
                                    setProgress(
                                        workDataOf(
                                            "progress" to pct,
                                            "bytesDownloaded" to bytesDownloadedSoFar,
                                            "totalBytes" to TOTAL_MODEL_SIZE
                                        )
                                    )
                                    runCatching {
                                        setForegroundAsync(createForegroundInfo("$pct%", pct))
                                    }
                                }
                            }
                            out.flush()
                        }
                    }
                }
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    return@withContext Result.failure()
                }
            }
            setProgress(
                workDataOf(
                    "progress" to 100,
                    "bytesDownloaded" to TOTAL_MODEL_SIZE,
                    "totalBytes" to TOTAL_MODEL_SIZE
                )
            )
            runCatching {
                val repo = com.inferno.gallery.data.SettingsRepository.getInstance(context)
                if (repo.smartSearchAutoIndexFlow.first() &&
                    repo.smartSearchBackendFlow.first() == com.inferno.gallery.data.SmartSearchBackend.EMBEDDING_GEMMA2
                ) {
                    val req = androidx.work.OneTimeWorkRequestBuilder<SmartSearchIndexWorker>()
                        .setInputData(workDataOf(SmartSearchIndexWorker.KEY_BACKEND to com.inferno.gallery.data.SmartSearchBackend.EMBEDDING_GEMMA2.id))
                        .build()
                    androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(
                        "SmartSearchIndexWorker",
                        androidx.work.ExistingWorkPolicy.REPLACE,
                        req
                    )
                }
            }
            Result.success()
        } catch (e: Throwable) {
            Log.e(TAG, "EmbeddingGemma-2 download failed", e)
            Result.retry()
        }
    }
}
