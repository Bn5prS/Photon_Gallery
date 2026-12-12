package com.inferno.gallery.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.ui.components.OcrModelDownloadSheet
import com.inferno.gallery.workers.OcrModelDownloadWorker

@Composable
internal fun DetailOcrModelDownloadHost(
    isOpen: Boolean,
    isDownloading: Boolean,
    progress: Float,
    context: Context,
    onDismiss: () -> Unit,
    onAutoRunChange: (Boolean) -> Unit
) {
    if (isOpen) {
        OcrModelDownloadSheet(
            isDownloading = isDownloading,
            progress = progress,
            onStartDownload = {
                val request = OneTimeWorkRequestBuilder<OcrModelDownloadWorker>()
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build()
                    )
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    OcrModelDownloadWorker.UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            },
            onCancelDownload = {
                onAutoRunChange(false)
                WorkManager.getInstance(context).cancelUniqueWork(
                    OcrModelDownloadWorker.UNIQUE_WORK_NAME
                )
            },
            onDismiss = {
                onAutoRunChange(false)
                onDismiss()
            }
        )
    }
}
