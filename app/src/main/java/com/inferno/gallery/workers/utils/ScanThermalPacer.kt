package com.inferno.gallery.workers.utils

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.delay

/**
 * Cooperative batch-cadence pacer for background AI scanning tasks (Face Recognition, OCR,
 * Smart Search).
 *
 * - Yields briefly between items and pauses between batches so the UI thread stays responsive.
 * - Uses chunked sleeps so cancellation (`isStopped()`) is responsive within 500 ms.
 * - When `requireCharging == true` (user selected "Only while charging"), yields cleanly if the
 *   charger is unplugged mid-run so WorkManager can reschedule when plugged back in.
 */
class ScanThermalPacer(
    private val context: Context,
    private val workerTag: String,
    private val batchSize: Int = 25,
    private val cooldownMs: Long = 2500L,
    private val interItemYieldMs: Long = INTER_ITEM_YIELD_MS,
    private val requireCharging: Boolean = false
) {
    companion object {
        private const val TAG = "ScanThermalPacer"
        private const val INTER_ITEM_YIELD_MS = 40L
        private const val SENSOR_CACHE_MS = 2000L
    }

    private var itemsInCurrentBatch = 0
    private var totalProcessedInSession = 0
    private var lastSensorReadMs = 0L
    private var cachedIsCharging: Boolean = true

    private fun isChargingNow(force: Boolean = false): Boolean {
        if (!requireCharging) return true
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastSensorReadMs < SENSOR_CACHE_MS) return cachedIsCharging
        lastSensorReadMs = now
        try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent != null) {
                val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                cachedIsCharging = plugged != 0
            }
        } catch (_: Throwable) {
            // Keep previous reading if sticky broadcast is unavailable
        }
        return cachedIsCharging
    }

    /**
     * Quick pre-check before starting a batch or heavy inference step.
     * Returns `false` if cancelled or if the user chose charging-only and unplugged.
     */
    suspend fun checkCanContinue(isStopped: () -> Boolean): Boolean {
        if (isStopped()) return false
        if (requireCharging && !isChargingNow(force = true)) {
            Log.i(TAG, "[$workerTag] Charger unplugged during charging-only scan; yielding cleanly.")
            return false
        }
        return true
    }

    /**
     * Records a processed item, performs a short inter-item yield, and pauses every [batchSize]
     * items so background work stays responsive to cancellation and UI scheduling.
     *
     * @return `true` if safe to continue, `false` if cancelled or unplugged in charging-only mode.
     */
    suspend fun recordItemAndThrottle(isStopped: () -> Boolean): Boolean {
        if (isStopped()) return false
        if (requireCharging && !isChargingNow()) {
            Log.i(TAG, "[$workerTag] Charger unplugged mid-batch; yielding cleanly.")
            return false
        }

        itemsInCurrentBatch++
        totalProcessedInSession++

        if (itemsInCurrentBatch >= batchSize) {
            itemsInCurrentBatch = 0
            Log.d(
                TAG,
                "[$workerTag] Batch pause (${cooldownMs}ms) after $totalProcessedInSession items."
            )
            sleepCooperatively(cooldownMs, isStopped)
            return !isStopped() && (!requireCharging || isChargingNow(force = true))
        }

        if (interItemYieldMs > 0L) {
            delay(interItemYieldMs)
        }
        return !isStopped()
    }

    private suspend fun sleepCooperatively(durationMs: Long, isStopped: () -> Boolean) {
        var elapsed = 0L
        val chunk = 500L
        while (elapsed < durationMs && !isStopped()) {
            val step = (durationMs - elapsed).coerceAtMost(chunk)
            delay(step)
            elapsed += step
            if (requireCharging && !isChargingNow()) break
        }
    }
}
