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
import com.inferno.gallery.data.ai.EdgeSamEngine
import com.inferno.gallery.data.ai.EdgeSamModelRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * Downloads the EdgeSAM 3x ONNX encoder + decoder (~38 MB) for on-demand subject cutouts & stickers.
 */
class EdgeSamModelDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "EdgeSamDownloadWorker"
        const val UNIQUE_WORK_NAME = "EdgeSamModelDownloadWorker"
        private const val NOTIFICATION_ID = 59
        private const val CHANNEL_ID = "edgesam_model_download_channel"
    }

    private data class DownloadTarget(
        val url: String,
        val fileName: String
    )

    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo(applicationContext.getString(R.string.worker_cutout_dl_preparing))

    private fun createForegroundInfo(progress: String, progressPercent: Int = -1): ForegroundInfo {
        val context = applicationContext
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.worker_cutout_dl_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = context.getString(R.string.worker_cutout_dl_channel_desc) }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(R.string.worker_cutout_dl_notif_title))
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
                "totalBytes" to EdgeSamModelRegistry.TOTAL_MODEL_SIZE
            )
        )

        val targetDir = File(context.filesDir, EdgeSamModelRegistry.MODEL_DIR).apply {
            if (!exists()) mkdirs()
        }

        val targets = listOf(
            DownloadTarget(EdgeSamModelRegistry.ENCODER_MODEL_URL, EdgeSamModelRegistry.ENCODER_MODEL_NAME),
            DownloadTarget(EdgeSamModelRegistry.DECODER_MODEL_URL, EdgeSamModelRegistry.DECODER_MODEL_NAME)
        )

        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(2, 30, TimeUnit.SECONDS))
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        var cumulativeDownloaded = 0L
        var lastProgressEmitMs = 0L

        try {
            for (target in targets) {
                if (isStopped) return@withContext Result.retry()
                val destFile = File(targetDir, target.fileName)
                if (destFile.exists() && destFile.length() > EdgeSamEngine.MIN_VALID_BYTES) {
                    cumulativeDownloaded += destFile.length()
                    continue
                }

                val tmpFile = File(targetDir, "${target.fileName}.tmp")
                if (tmpFile.exists()) tmpFile.delete()

                val request = Request.Builder().url(target.url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.w(TAG, "Failed downloading ${target.fileName}: HTTP ${response.code}")
                        return@withContext Result.retry()
                    }
                    val body = response.body ?: return@withContext Result.retry()
                    body.byteStream().use { input ->
                        BufferedOutputStream(FileOutputStream(tmpFile), 64 * 1024).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                if (isStopped) {
                                    tmpFile.delete()
                                    return@withContext Result.retry()
                                }
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                cumulativeDownloaded += read

                                val now = android.os.SystemClock.elapsedRealtime()
                                if (now - lastProgressEmitMs >= 300L) {
                                    lastProgressEmitMs = now
                                    val pct = ((cumulativeDownloaded * 100L) / EdgeSamModelRegistry.TOTAL_MODEL_SIZE)
                                        .toInt().coerceIn(0, 99)
                                    setProgress(
                                        workDataOf(
                                            "progress" to pct,
                                            "bytesDownloaded" to cumulativeDownloaded,
                                            "totalBytes" to EdgeSamModelRegistry.TOTAL_MODEL_SIZE
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                }

                if (!tmpFile.renameTo(destFile)) {
                    tmpFile.copyTo(destFile, overwrite = true)
                    tmpFile.delete()
                }
            }

            setProgress(
                workDataOf(
                    "progress" to 100,
                    "bytesDownloaded" to EdgeSamModelRegistry.TOTAL_MODEL_SIZE,
                    "totalBytes" to EdgeSamModelRegistry.TOTAL_MODEL_SIZE
                )
            )
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "EdgeSAM download error", e)
            Result.retry()
        }
    }
}
