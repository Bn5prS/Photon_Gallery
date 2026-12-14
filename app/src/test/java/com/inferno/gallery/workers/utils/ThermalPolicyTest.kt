package com.inferno.gallery.workers.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalPolicyTest {

    @Test
    fun `unplugged during charging-required scan yields immediately`() {
        val tier = ThermalPolicy.evaluate(
            batteryTempC = 30.0f,
            thermalStatus = ThermalPolicy.STATUS_NONE,
            isCharging = false,
            requireCharging = true
        )
        assertEquals(ThermalPolicy.Tier.UNPLUGGED_YIELD, tier)
    }

    @Test
    fun `manual scan on battery runs normally when cool`() {
        val tier = ThermalPolicy.evaluate(
            batteryTempC = 33.5f,
            thermalStatus = ThermalPolicy.STATUS_NONE,
            isCharging = false,
            requireCharging = false
        )
        assertEquals(ThermalPolicy.Tier.NORMAL, tier)
    }

    @Test
    fun `battery temperature tiers enforce strict sub-40C ceiling`() {
        assertEquals(
            ThermalPolicy.Tier.NORMAL,
            ThermalPolicy.evaluate(35.9f, ThermalPolicy.STATUS_NONE, isCharging = true, requireCharging = true)
        )
        assertEquals(
            ThermalPolicy.Tier.WARM,
            ThermalPolicy.evaluate(36.0f, ThermalPolicy.STATUS_NONE, isCharging = true, requireCharging = true)
        )
        assertEquals(
            ThermalPolicy.Tier.HOT,
            ThermalPolicy.evaluate(38.0f, ThermalPolicy.STATUS_NONE, isCharging = true, requireCharging = true)
        )
        assertEquals(
            ThermalPolicy.Tier.CEILING_PAUSE,
            ThermalPolicy.evaluate(39.5f, ThermalPolicy.STATUS_NONE, isCharging = true, requireCharging = true)
        )
        assertEquals(
            ThermalPolicy.Tier.CEILING_PAUSE,
            ThermalPolicy.evaluate(40.2f, ThermalPolicy.STATUS_NONE, isCharging = true, requireCharging = true)
        )
    }

    @Test
    fun `android thermal status light and moderate throttle or pause even when battery sensor is lower`() {
        assertEquals(
            ThermalPolicy.Tier.WARM,
            ThermalPolicy.evaluate(34.0f, ThermalPolicy.STATUS_LIGHT, isCharging = true, requireCharging = true)
        )
        assertEquals(
            ThermalPolicy.Tier.CEILING_PAUSE,
            ThermalPolicy.evaluate(35.0f, ThermalPolicy.STATUS_MODERATE, isCharging = true, requireCharging = true)
        )
    }

    @Test
    fun `resume hysteresis requires cooling below 37_5C and below MODERATE`() {
        assertFalse(ThermalPolicy.isSafeToResume(39.0f, ThermalPolicy.STATUS_NONE))
        assertFalse(ThermalPolicy.isSafeToResume(37.6f, ThermalPolicy.STATUS_NONE))
        assertFalse(ThermalPolicy.isSafeToResume(35.0f, ThermalPolicy.STATUS_MODERATE))
        assertTrue(ThermalPolicy.isSafeToResume(37.5f, ThermalPolicy.STATUS_NONE))
        assertTrue(ThermalPolicy.isSafeToResume(36.0f, ThermalPolicy.STATUS_LIGHT))
    }
}
