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
 * Pure thermal & charging decision logic extracted for JVM unit testing.
 * Keeps battery temperature strictly below 40.0°C even while plugged in.
 */
object ThermalPolicy {
    const val WARM_BATTERY_TEMP_C = 36.0f
    const val HOT_BATTERY_TEMP_C = 38.0f
    const val CEILING_BATTERY_TEMP_C = 39.5f
    const val RESUME_BATTERY_TEMP_C = 37.5f

    // Mirror PowerManager.THERMAL_STATUS_* constants for pure JVM testing without Robolectric
    const val STATUS_NONE = 0
    const val STATUS_LIGHT = 1
    const val STATUS_MODERATE = 2
    const val STATUS_SEVERE = 3

    enum class Tier {
        /** Cool (<36°C, THERMAL_STATUS_NONE): normal gentle pacing. */
        NORMAL,
        /** Warm (36-38°C or THERMAL_STATUS_LIGHT): aggressive throttling. */
        WARM,
        /** Hot (38-39.5°C): extended cooldown pause between items. */
        HOT,
        /** Thermal ceiling (>=39.5°C or THERMAL_STATUS_MODERATE+): pause until cooled or yield worker. */
        CEILING_PAUSE,
        /** Charger unplugged during a charging-required background run: yield cleanly to WorkManager. */
        UNPLUGGED_YIELD
    }

    fun evaluate(
        batteryTempC: Float?,
        thermalStatus: Int,
        isCharging: Boolean,
        requireCharging: Boolean
    ): Tier {
        if (requireCharging && !isCharging) {
            return Tier.UNPLUGGED_YIELD
        }
        if (thermalStatus >= STATUS_MODERATE || (batteryTempC != null && batteryTempC >= CEILING_BATTERY_TEMP_C)) {
            return Tier.CEILING_PAUSE
        }
        if (batteryTempC != null && batteryTempC >= HOT_BATTERY_TEMP_C) {
            return Tier.HOT
        }
        if (thermalStatus >= STATUS_LIGHT || (batteryTempC != null && batteryTempC >= WARM_BATTERY_TEMP_C)) {
            return Tier.WARM
        }
        return Tier.NORMAL
    }

    fun isSafeToResume(batteryTempC: Float?, thermalStatus: Int): Boolean {
        if (thermalStatus >= STATUS_MODERATE) return false
        if (batteryTempC != null && batteryTempC > RESUME_BATTERY_TEMP_C) return false
        return true
    }
}

/**
 * Battery-temperature and Android PowerManager thermal-status-aware pacer for background AI indexing
 * (Face Recognition, OCR, Smart Search).
 *
 * - Monitors real battery temperature (`BatteryManager.EXTRA_TEMPERATURE`) and
 *   `PowerManager.currentThermalStatus` (API 29+) to keep the phone below 40°C even while charging.
 * - Immediately yields (`recordItemAndThrottle` returns `false`) if `requireCharging == true` and
 *   the charger is unplugged mid-run, or if the device stays above the 39.5°C / MODERATE ceiling.
 * - Uses cooperative chunked sleeps so cancellation (`isStopped()`) is responsive within 500ms.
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
        private const val MAX_CEILING_WAIT_MS = 90_000L
    }

    private var itemsInCurrentBatch = 0
    private var totalProcessedInSession = 0
    private var lastSensorReadMs = 0L
    private var cachedBatteryTempC: Float? = null
    private var cachedIsCharging: Boolean = true
    private var cachedThermalStatus: Int = ThermalPolicy.STATUS_NONE

    private fun refreshSensors(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastSensorReadMs < SENSOR_CACHE_MS) return
        lastSensorReadMs = now

        try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent != null) {
                val rawTemp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                cachedBatteryTempC = if (rawTemp > 0) rawTemp / 10f else null
                val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                cachedIsCharging = plugged != 0
            }
        } catch (_: Throwable) {
            // Keep previous reading if sticky broadcast is unavailable
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                if (pm != null) {
                    cachedThermalStatus = pm.currentThermalStatus
                }
            } catch (_: Throwable) {
                cachedThermalStatus = ThermalPolicy.STATUS_NONE
            }
        }
    }

    /**
     * Quick pre-check before starting a batch or heavy inference step.
     * Returns `false` if the worker should yield immediately (e.g., unplugged or sustained overheat).
     */
    suspend fun checkCanContinue(isStopped: () -> Boolean): Boolean {
        if (isStopped()) return false
        refreshSensors(force = true)
        val tier = ThermalPolicy.evaluate(
            batteryTempC = cachedBatteryTempC,
            thermalStatus = cachedThermalStatus,
            isCharging = cachedIsCharging,
            requireCharging = requireCharging
        )
        return when (tier) {
            ThermalPolicy.Tier.UNPLUGGED_YIELD -> {
                Log.i(TAG, "[$workerTag] Charger unplugged during charging-only scan; yielding cleanly.")
                false
            }
            ThermalPolicy.Tier.CEILING_PAUSE -> waitForThermalCooldown(isStopped)
            else -> true
        }
    }

    /**
     * Called by workers after finishing each image.
     * Enforces adaptive thermal throttling, batch cooldowns, and charging checks.
     *
     * @return `true` if scanning may continue, `false` if the worker should stop and `Result.retry()`.
     */
    suspend fun recordItemAndThrottle(isStopped: () -> Boolean): Boolean {
        if (isStopped()) return false

        itemsInCurrentBatch++
        totalProcessedInSession++
        refreshSensors()

        val tier = ThermalPolicy.evaluate(
            batteryTempC = cachedBatteryTempC,
            thermalStatus = cachedThermalStatus,
            isCharging = cachedIsCharging,
            requireCharging = requireCharging
        )

        when (tier) {
            ThermalPolicy.Tier.UNPLUGGED_YIELD -> {
                Log.i(TAG, "[$workerTag] Unplugged mid-scan (processed=$totalProcessedInSession); yielding to WorkManager.")
                return false
            }
            ThermalPolicy.Tier.CEILING_PAUSE -> {
                itemsInCurrentBatch = 0
                return waitForThermalCooldown(isStopped)
            }
            ThermalPolicy.Tier.HOT -> {
                Log.w(
                    TAG,
                    "[$workerTag] Battery warm/hot (${cachedBatteryTempC}°C, thermal=$cachedThermalStatus). " +
                        "Pausing 10s to stay below 40°C."
                )
                itemsInCurrentBatch = 0
                sleepCooperatively(10_000L, isStopped)
                return !isStopped()
            }
            ThermalPolicy.Tier.WARM -> {
                val warmBatch = (batchSize / 2).coerceAtLeast(10)
                if (itemsInCurrentBatch >= warmBatch) {
                    Log.i(
                        TAG,
                        "[$workerTag] Warm throttle (${cachedBatteryTempC}°C, thermal=$cachedThermalStatus): " +
                            "pausing 8s after $itemsInCurrentBatch items."
                    )
                    itemsInCurrentBatch = 0
                    sleepCooperatively(8_000L, isStopped)
                } else {
                    sleepCooperatively(250L, isStopped)
                }
                return !isStopped()
            }
            ThermalPolicy.Tier.NORMAL -> {
                if (cooldownMs > 0L && itemsInCurrentBatch >= batchSize) {
                    Log.d(
                        TAG,
                        "[$workerTag] Batch of $itemsInCurrentBatch complete (total=$totalProcessedInSession, " +
                            "temp=${cachedBatteryTempC}°C). Cooldown ${cooldownMs}ms."
                    )
                    itemsInCurrentBatch = 0
                    sleepCooperatively(cooldownMs, isStopped)
                    return !isStopped()
                }
                if (interItemYieldMs > 0L) {
                    delay(interItemYieldMs)
                }
                return !isStopped()
            }
        }
    }

    private suspend fun waitForThermalCooldown(isStopped: () -> Boolean): Boolean {
        Log.w(
            TAG,
            "[$workerTag] Thermal ceiling reached (temp=${cachedBatteryTempC}°C, status=$cachedThermalStatus). " +
                "Pausing until cooled below ${ThermalPolicy.RESUME_BATTERY_TEMP_C}°C."
        )
        var waited = 0L
        while (waited < MAX_CEILING_WAIT_MS && !isStopped()) {
            sleepCooperatively(3_000L, isStopped)
            waited += 3_000L
            refreshSensors(force = true)
            if (requireCharging && !cachedIsCharging) {
                Log.i(TAG, "[$workerTag] Unplugged while cooling down; yielding cleanly.")
                return false
            }
            if (ThermalPolicy.isSafeToResume(cachedBatteryTempC, cachedThermalStatus)) {
                Log.i(
                    TAG,
                    "[$workerTag] Cooled to ${cachedBatteryTempC}°C (status=$cachedThermalStatus) after ${waited}ms; resuming."
                )
                return true
            }
        }
        Log.w(
            TAG,
            "[$workerTag] Still hot after ${waited}ms (temp=${cachedBatteryTempC}°C, status=$cachedThermalStatus); yielding worker."
        )
        return false
    }

    private suspend fun sleepCooperatively(durationMs: Long, isStopped: () -> Boolean) {
        var elapsed = 0L
        val chunk = 500L
        while (elapsed < durationMs && !isStopped()) {
            val step = (durationMs - elapsed).coerceAtMost(chunk)
            delay(step)
            elapsed += step
        }
    }
}
