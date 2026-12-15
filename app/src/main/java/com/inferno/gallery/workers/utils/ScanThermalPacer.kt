package com.inferno.gallery.workers.utils

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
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
        private const val INTER_ITEM_YIELD_MS = 20L
        private const val SENSOR_CACHE_MS = 2000L
        private const val WARM_BATTERY_TENTHS_C = 385 // 38.5 C
        private const val HOT_BATTERY_TENTHS_C = 415  // 41.5 C
    }

    private var itemsInCurrentBatch = 0
    private var totalProcessedInSession = 0
    private var lastSensorReadMs = 0L
    private var cachedIsCharging: Boolean = true
    private var cachedBatteryTenthsC: Int = 320
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private fun refreshBatteryInfo(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastSensorReadMs < SENSOR_CACHE_MS) return
        lastSensorReadMs = now
        try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent != null) {
                val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                cachedIsCharging = plugged != 0
                val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 320)
                if (temp > 0) cachedBatteryTenthsC = temp
            }
        } catch (_: Throwable) {
            // Keep previous reading if sticky broadcast is unavailable
        }
    }

    private fun isChargingNow(force: Boolean = false): Boolean {
        if (!requireCharging) return true
        refreshBatteryInfo(force)
        return cachedIsCharging
    }

    private fun computeAdaptiveCooldownMs(): Long {
        refreshBatteryInfo(force = false)
        val pm = powerManager
        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            runCatching { pm.currentThermalStatus }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        } else {
            PowerManager.THERMAL_STATUS_NONE
        }
        return when {
            thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE || cachedBatteryTenthsC >= HOT_BATTERY_TENTHS_C -> {
                Log.w(TAG, "[$workerTag] Device hot (thermal=$thermalStatus, temp=${cachedBatteryTenthsC / 10f}C); cooling 18s.")
                18_000L
            }
            thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE || cachedBatteryTenthsC >= WARM_BATTERY_TENTHS_C -> {
                Log.i(TAG, "[$workerTag] Device warm (thermal=$thermalStatus, temp=${cachedBatteryTenthsC / 10f}C); pacing 7s.")
                7_000L
            }
            else -> cooldownMs
        }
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
     * Records a processed item (or micro-batch), performs an adaptive thermal check, and pauses
     * when the device warms up so SoC clocks don't collapse.
     */
    suspend fun recordItemAndThrottle(isStopped: () -> Boolean): Boolean =
        recordBatchAndThrottle(count = 1, isStopped = isStopped)

    /**
     * Records a processed micro-batch of [count] items, performs an adaptive thermal check,
     * and pauses when the device warms up so SoC clocks don't collapse.
     */
    suspend fun recordBatchAndThrottle(count: Int, isStopped: () -> Boolean): Boolean {
        if (isStopped()) return false
        if (requireCharging && !isChargingNow()) {
            Log.i(TAG, "[$workerTag] Charger unplugged mid-batch; yielding cleanly.")
            return false
        }

        val step = count.coerceAtLeast(1)
        itemsInCurrentBatch += step
        totalProcessedInSession += step

        if (itemsInCurrentBatch >= batchSize) {
            itemsInCurrentBatch = 0
            val pauseMs = computeAdaptiveCooldownMs()
            Log.d(
                TAG,
                "[$workerTag] Batch pause (${pauseMs}ms) after $totalProcessedInSession items."
            )
            sleepCooperatively(pauseMs, isStopped)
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
