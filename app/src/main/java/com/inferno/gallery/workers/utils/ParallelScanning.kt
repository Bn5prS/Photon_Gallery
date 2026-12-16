package com.inferno.gallery.workers.utils

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.inferno.gallery.data.SettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Photos a scan works on at once when the user turns on parallel scanning. */
const val PARALLEL_SCANS = 3

/** Photos a Faces scan prepares at once with parallel scanning on. */
const val FACE_PARALLEL_SCANS = 4 // measured on a Pixel 6: +11% over 3, no extra dropped frames; 5 dropped more

/** Read once when a scan starts; a change applies from the next scan. */
suspend fun isParallelScanningEnabled(context: Context): Boolean =
    runCatching { SettingsRepository.getInstance(context).parallelScanningEnabledFlow.first() }.getOrDefault(false)

/**
 * Runs [block] at normal thread priority when [enabled], then restores the priority. Background priority
 * keeps a thread on the small cores (cores 0-3 on a Pixel 6), several times slower for the scan models.
 * [block] must not suspend: the coroutine could resume on another thread.
 */
inline fun <T> atFullSpeed(enabled: Boolean, block: () -> T): T {
    if (!enabled) return block()
    val tid = android.os.Process.myTid()
    val before = runCatching { android.os.Process.getThreadPriority(tid) }.getOrNull()
    runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DEFAULT) }
    try {
        return block()
    } finally {
        if (before != null) runCatching { android.os.Process.setThreadPriority(before) }
    }
}

internal enum class ScanSpeed { PARALLEL, ONE_AT_A_TIME, PAUSED }

/**
 * Heat limits for parallel scanning, shared by all parallel scans of a worker.
 *
 * Apps cannot read the skin temperature, only the thermal headroom: 1.0 is the device's SEVERE limit and
 * about 0.033 is one degree. On a Pixel 6 that is one photo at a time from about 45 °C and a pause from
 * about 47 °C, until the phone is back under 45 °C.
 */
class ScanHeatLimiter(context: Context) {
    private val powerManager = context.getSystemService(PowerManager::class.java)
    private val oneAtATime = Mutex()
    private var checkedAt = 0L
    private var speed = ScanSpeed.PARALLEL

    /** Runs [scan] for one photo as soon as the temperature allows it; false when [isStopped] while paused. */
    suspend fun <T> pace(isStopped: () -> Boolean, scan: suspend () -> T): T? {
        if (!awaitCooling(isStopped)) return null
        if (currentSpeed() == ScanSpeed.PARALLEL) return scan()
        return oneAtATime.withLock {
            if (!awaitCooling(isStopped)) null else scan()
        }
    }

    private suspend fun awaitCooling(isStopped: () -> Boolean): Boolean {
        while (currentSpeed() == ScanSpeed.PAUSED) {
            if (isStopped()) return false
            delay(500L)
        }
        return !isStopped()
    }

    @Synchronized
    private fun currentSpeed(): ScanSpeed {
        val now = SystemClock.elapsedRealtime()
        // Android answers NaN when the headroom is read more often than about once a second.
        if (checkedAt == 0L || now - checkedAt >= CHECK_INTERVAL_MS) {
            checkedAt = now
            val headroom = powerManager?.getThermalHeadroom(0) ?: Float.NaN
            val status = powerManager?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
            val next = speedFor(headroom, status, speed)
            if (next != speed) Log.i(TAG, "Scan speed $speed -> $next (headroom $headroom)")
            speed = next
        }
        return speed
    }

    companion object {
        private const val TAG = "ScanHeatLimiter"
        private const val CHECK_INTERVAL_MS = 60_000L
        private const val HOT_HEADROOM = 1f
        private const val PAUSE_HEADROOM = 1.067f

        internal fun speedFor(headroom: Float, thermalStatus: Int, previous: ScanSpeed): ScanSpeed {
            // Not every device reports a headroom; the thermal status is coarser but always there.
            val hot = if (headroom.isNaN()) thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE else headroom >= HOT_HEADROOM
            val tooHot = if (headroom.isNaN()) thermalStatus >= PowerManager.THERMAL_STATUS_CRITICAL else headroom >= PAUSE_HEADROOM
            return when {
                tooHot -> ScanSpeed.PAUSED
                // After a pause, cool down fully first instead of flipping around the limit.
                hot && previous == ScanSpeed.PAUSED -> ScanSpeed.PAUSED
                hot -> ScanSpeed.ONE_AT_A_TIME
                else -> ScanSpeed.PARALLEL
            }
        }
    }
}
