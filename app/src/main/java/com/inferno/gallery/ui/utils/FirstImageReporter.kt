package com.inferno.gallery.ui.utils

import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Marks the first time a grid thumbnail is actually rendered. `reportFullyDrawn`
 * feeds TTFD in Macrobenchmark, and the debug log keeps before/after cold-start
 * numbers comparable across builds.
 */
internal object FirstImageReporter {
    private const val TAG = "StartupProbe"
    private val reported = AtomicBoolean(false)

    fun report(context: Context) {
        if (!reported.compareAndSet(false, true)) return
        val elapsedMs = SystemClock.uptimeMillis() - Process.getStartUptimeMillis()
        Log.d(TAG, "FIRST_PHOTO_MS=$elapsedMs")
        UltraHdrHelper.findActivity(context)?.reportFullyDrawn()
    }
}
