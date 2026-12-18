package com.inferno.gallery.workers.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateThrottleTest {

    @Test
    fun letsTheFirstUpdateThrough_thenOnePerInterval() {
        var now = 0L
        val throttle = UpdateThrottle(intervalMs = 500L) { now }
        val passed = listOf(0L, 1L, 499L, 500L, 900L, 1000L).filter { now = it; throttle.tryAcquire() }
        assertEquals(listOf(0L, 500L, 1000L), passed)
    }
}
