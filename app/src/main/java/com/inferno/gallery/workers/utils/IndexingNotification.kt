package com.inferno.gallery.workers.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import com.inferno.gallery.R
import kotlinx.coroutines.CancellationException

fun canPostNotifications(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/** Lets one update through per [intervalMs]. */
internal class UpdateThrottle(
    private val intervalMs: Long = 500L,
    private val now: () -> Long = SystemClock::elapsedRealtime
) {
    private var lastAt: Long? = null

    fun tryAcquire(): Boolean {
        val current = now()
        if (lastAt?.let { current - it < intervalMs } == true) return false
        lastAt = current
        return true
    }
}

/**
 * Silent progress notification that also promotes [worker] to a foreground service.
 * All workers share one notification, which shows the scan that is running. A waiting worker calls [update] too:
 * Android refuses a new foreground service in the background, so it has to join while the running one is still up.
 */
class IndexingNotification(
    private val worker: CoroutineWorker,
    @StringRes private val titleRes: Int
) {
    private val context = worker.applicationContext
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val throttle = UpdateThrottle()
    private var isForeground = false

    suspend fun update(processed: Int, totalPending: Int) {
        if (!throttle.tryAcquire()) return
        try {
            val info = foregroundInfo(processed, totalPending)
            if (isForeground) {
                // With several foreground workers, setForeground can put a waiting worker's notification back on top.
                manager.notify(NOTIFICATION_ID, info.notification)
            } else {
                worker.setForeground(info)
                isForeground = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Android refuses to start a foreground service while the app is in the background.
            // Indexing continues, and the next update tries again.
            Log.w(TAG, "Progress notification not shown: ${e.message}")
        }
    }

    fun dismiss() = manager.cancel(NOTIFICATION_ID)

    fun foregroundInfo(processed: Int, totalPending: Int): ForegroundInfo {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.indexing_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = context.getString(R.string.indexing_channel_desc) }
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(titleRes))
            .setContentText(context.getString(R.string.indexing_progress, processed, totalPending))
            .setSmallIcon(R.drawable.ic_ms_photo_album)
            .setProgress(totalPending, processed, totalPending == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(
                // Android may hold back a short scan's notification, so a single new photo does not flash one.
                if (totalPending >= SHOW_IMMEDIATELY_FROM) {
                    NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE
                } else {
                    NotificationCompat.FOREGROUND_SERVICE_DEFAULT
                }
            )
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private companion object {
        const val TAG = "IndexingNotification"
        const val CHANNEL_ID = "media_indexing_progress"
        const val NOTIFICATION_ID = 44
        const val SHOW_IMMEDIATELY_FROM = 10
    }
}
