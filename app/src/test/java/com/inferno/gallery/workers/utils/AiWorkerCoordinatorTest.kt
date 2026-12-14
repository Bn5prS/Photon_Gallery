package com.inferno.gallery.workers.utils

import androidx.work.NetworkType
import com.inferno.gallery.data.AiIndexingSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AiWorkerCoordinatorTest {

    @Test
    fun `model downloads allow any active network connection`() {
        val constraints = AiWorkerCoordinator.buildModelDownloadConstraints()
        assertEquals(NetworkType.CONNECTED, constraints.requiredNetworkType)
    }

    @Test
    fun `anytime schedule does not require charging`() {
        val constraints = AiWorkerCoordinator.buildBackgroundAiConstraints(AiIndexingSchedule.ANYTIME)
        assertFalse(constraints.requiresCharging())
        assertFalse(constraints.requiresBatteryNotLow())
        assertEquals(0L, AiWorkerCoordinator.computeInitialDelayMs(AiIndexingSchedule.ANYTIME))
    }

    @Test
    fun `charging only schedule requires charging and battery not low`() {
        val constraints = AiWorkerCoordinator.buildBackgroundAiConstraints(AiIndexingSchedule.CHARGING_ONLY)
        assertTrue(constraints.requiresCharging())
        assertTrue(constraints.requiresBatteryNotLow())
        assertEquals(0L, AiWorkerCoordinator.computeInitialDelayMs(AiIndexingSchedule.CHARGING_ONLY))
    }

    @Test
    fun `at night schedule runs immediately during night window and delays during daytime`() {
        val daytime = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val expectedEightHoursMs = 8L * 60L * 60L * 1000L
        assertEquals(
            expectedEightHoursMs,
            AiWorkerCoordinator.computeInitialDelayMs(AiIndexingSchedule.AT_NIGHT, daytime)
        )

        val lateNight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 15)
        }
        assertEquals(0L, AiWorkerCoordinator.computeInitialDelayMs(AiIndexingSchedule.AT_NIGHT, lateNight))

        val earlyMorning = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 3)
            set(Calendar.MINUTE, 30)
        }
        assertEquals(0L, AiWorkerCoordinator.computeInitialDelayMs(AiIndexingSchedule.AT_NIGHT, earlyMorning))
    }
}
