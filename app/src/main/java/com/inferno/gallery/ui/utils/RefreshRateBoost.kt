package com.inferno.gallery.ui.utils

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.Window

/**
 * Requests the display's peak refresh rate only while the user is actively scrolling
 * or dragging a fast-scroller, then resets back to system default (`0f`) after idle.
 *
 * Uses `WindowManager.LayoutParams.preferredRefreshRate` alone — never `preferredDisplayModeId`
 * or `preferredMinDisplayRefreshRate` — so multi-resolution LTPO panels (e.g. Pixel 9 Pro)
 * do not suffer SurfaceFlinger mode-switch stalls on open/exit and can still idle down.
 */
internal object RefreshRateBoost {
    private const val RESET_DELAY_MS = 400L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var cachedPeakHz: Float = -1f
    private val activeSources = HashSet<Int>(4)
    private var resetRunnable: Runnable? = null

    fun setScrolling(view: View?, active: Boolean) {
        if (view == null) return
        val window = findWindow(view.context) ?: return
        val peakHz = resolvePeakRefreshRate(window)
        if (peakHz <= 61f) return

        val key = System.identityHashCode(view)
        if (active) {
            resetRunnable?.let { mainHandler.removeCallbacks(it) }
            resetRunnable = null
            activeSources.add(key)
            applyPreferredRefreshRate(window, peakHz)
        } else {
            activeSources.remove(key)
            if (activeSources.isEmpty()) {
                scheduleReset(window)
            }
        }
    }

    fun clear(view: View?) {
        resetRunnable?.let { mainHandler.removeCallbacks(it) }
        resetRunnable = null
        activeSources.clear()
        val window = findWindow(view?.context) ?: return
        applyPreferredRefreshRate(window, 0f)
    }

    private fun scheduleReset(window: Window) {
        resetRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            resetRunnable = null
            if (activeSources.isEmpty()) {
                applyPreferredRefreshRate(window, 0f)
            }
        }
        resetRunnable = r
        mainHandler.postDelayed(r, RESET_DELAY_MS)
    }

    private fun applyPreferredRefreshRate(window: Window, hz: Float) {
        try {
            val lp = window.attributes
            if (lp.preferredRefreshRate != hz) {
                lp.preferredRefreshRate = hz
                window.attributes = lp
            }
        } catch (_: Throwable) {
        }
    }

    private fun resolvePeakRefreshRate(window: Window): Float {
        if (cachedPeakHz >= 0f) return cachedPeakHz
        val peak = try {
            window.decorView.display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 0f
        } catch (_: Throwable) {
            0f
        }
        cachedPeakHz = peak
        return peak
    }

    private fun findWindow(context: Context?): Window? {
        var ctx = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx.window
            ctx = ctx.baseContext
        }
        return null
    }
}
