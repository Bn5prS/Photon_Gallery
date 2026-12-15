package com.inferno.gallery.workers.utils

import android.os.PowerManager
import com.inferno.gallery.workers.utils.ScanSpeed.ONE_AT_A_TIME
import com.inferno.gallery.workers.utils.ScanSpeed.PARALLEL
import com.inferno.gallery.workers.utils.ScanSpeed.PAUSED
import com.inferno.gallery.workers.utils.ScanHeatLimiter.Companion.speedFor
import org.junit.Assert.assertEquals
import org.junit.Test

class ScanHeatLimiterTest {

    @Test
    fun slowsDownThenPausesThenResumesOnceCool() {
        var speed = PARALLEL
        val speeds = listOf(0.8f, 1.0f, 1.05f, 1.07f, 1.02f, 0.99f).map { headroom ->
            speedFor(headroom, PowerManager.THERMAL_STATUS_NONE, speed).also { speed = it }
        }
        assertEquals(listOf(PARALLEL, ONE_AT_A_TIME, ONE_AT_A_TIME, PAUSED, PAUSED, PARALLEL), speeds)
    }

    @Test
    fun usesThermalStatusWhenHeadroomIsUnavailable() {
        assertEquals(PARALLEL, speedFor(Float.NaN, PowerManager.THERMAL_STATUS_MODERATE, PARALLEL))
        assertEquals(ONE_AT_A_TIME, speedFor(Float.NaN, PowerManager.THERMAL_STATUS_SEVERE, PARALLEL))
        assertEquals(PAUSED, speedFor(Float.NaN, PowerManager.THERMAL_STATUS_CRITICAL, PARALLEL))
    }
}
