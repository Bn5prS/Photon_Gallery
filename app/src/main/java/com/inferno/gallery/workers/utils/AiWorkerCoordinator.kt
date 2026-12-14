package com.inferno.gallery.workers.utils

import androidx.work.Constraints
import androidx.work.NetworkType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates heavy on-device AI workers ([com.inferno.gallery.workers.FaceIndexWorker],
 * [com.inferno.gallery.workers.OcrIndexWorker], [com.inferno.gallery.workers.SmartSearchIndexWorker])
 * so they never run ML inference concurrently and share safe battery/network defaults.
 */
object AiWorkerCoordinator {

    /**
     * WorkManager inputData boolean key: when true (default for automatic background runs),
     * the worker yields with Result.retry() if the charger is unplugged mid-scan.
     * Explicit manual scans started by the user may pass false while still honoring the <40°C thermal ceiling.
     */
    const val KEY_REQUIRE_CHARGING = "require_charging"

    private val inferenceMutex = Mutex()

    /**
     * Serializes heavy ML inference across all AI indexing workers so at most ONE model
     * pipeline uses CPU cores at a time.
     */
    suspend fun <T> withInferenceLock(block: suspend () -> T): T {
        return inferenceMutex.withLock { block() }
    }

    /**
     * Standard WorkManager constraints for automatic background AI indexing:
     * requires charging + battery not low so on-battery CPU drain stays near zero.
     */
    fun buildBackgroundAiConstraints(requireCharging: Boolean = true): Constraints {
        return Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .apply {
                if (requireCharging) {
                    setRequiresCharging(true)
                }
            }
            .build()
    }

    /**
     * Standard WorkManager constraints for heavy ONNX model downloads (20-150 MB):
     * requires unmetered Wi-Fi by default so cellular data is never consumed unexpectedly.
     */
    fun buildModelDownloadConstraints(allowCellular: Boolean = false): Constraints {
        return Constraints.Builder()
            .setRequiredNetworkType(if (allowCellular) NetworkType.CONNECTED else NetworkType.UNMETERED)
            .build()
    }
}
