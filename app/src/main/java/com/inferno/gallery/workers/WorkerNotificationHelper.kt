package com.inferno.gallery.workers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo

internal fun createDataSyncForegroundInfo(
    context: Context,
    channelId: String,
    @StringRes channelNameRes: Int,
    @StringRes channelDescRes: Int,
    notificationId: Int,
    @StringRes titleRes: Int,
    progressText: String,
    @DrawableRes smallIconRes: Int,
    silent: Boolean = true,
    progressCurrent: Int? = null,
    progressMax: Int? = null,
    indeterminate: Boolean = false
): ForegroundInfo {
    val channel = NotificationChannel(
        channelId,
        context.getString(channelNameRes),
        NotificationManager.IMPORTANCE_LOW
    ).apply { description = context.getString(channelDescRes) }

    val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    notificationManager.createNotificationChannel(channel)

    val builder = NotificationCompat.Builder(context, channelId)
        .setContentTitle(context.getString(titleRes))
        .setContentText(progressText)
        .setSmallIcon(smallIconRes)
        .setOngoing(true)

    if (silent) {
        builder.setSilent(true)
    }

    if (progressMax != null && progressCurrent != null) {
        builder.setProgress(progressMax, progressCurrent, indeterminate)
    }

    val notification = builder.build()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } else {
        ForegroundInfo(notificationId, notification)
    }
}
