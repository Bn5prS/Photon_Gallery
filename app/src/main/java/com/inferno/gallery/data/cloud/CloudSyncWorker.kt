package com.inferno.gallery.data.cloud

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException

/**
 * WorkManager worker executing resumable background Copyparty cloud synchronization.
 */
class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_MANUAL = "manual_sync"
        const val KEY_INCLUDE_REMOTE_IMPORT = "include_remote_import"
    }

    override suspend fun doWork(): Result {
        val manual = inputData.getBoolean(KEY_MANUAL, false)
        val includeRemoteImport = inputData.getBoolean(KEY_INCLUDE_REMOTE_IMPORT, false)
        val settings = CloudSettingsRepository.getInstance(applicationContext).getSettings()
        if (!settings.enabled || settings.serverUrl.isBlank()) {
            return Result.success()
        }

        return try {
            val manager = CloudSyncManager.getInstance(applicationContext)
            if (includeRemoteImport) {
                manager.importRemoteLibrary()
            }
            val ok = manager.runFullSync(manual = manual)
            if (ok || !settings.autoRetryEnabled) Result.success() else Result.retry()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (settings.autoRetryEnabled && runAttemptCount < 5) Result.retry() else Result.failure()
        }
    }
}
