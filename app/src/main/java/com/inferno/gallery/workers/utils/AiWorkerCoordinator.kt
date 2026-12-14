package com.inferno.gallery.workers.utils

import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.workDataOf
import com.inferno.gallery.data.AiIndexingSchedule
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Coordinates AI workers ([com.inferno.gallery.workers.FaceIndexWorker],
 * [com.inferno.gallery.workers.OcrIndexWorker], [com.inferno.gallery.workers.SmartSearchIndexWorker])
 * so they never run ML inference concurrently and share consistent schedule/network defaults.
 */
object AiWorkerCoordinator {

    /**
     * WorkManager inputData boolean key: true only when the user chose
     * [AiIndexingSchedule.CHARGING_ONLY], so the worker yields cleanly if unplugged mid-scan.
     */
    const val KEY_REQUIRE_CHARGING = "require_charging"

    const val NIGHT_START_HOUR = 22
    const val NIGHT_END_HOUR = 6

    private val inferenceMutex = Mutex()

    /**
     * Serializes heavy ML inference across all AI indexing workers so at most ONE model
     * pipeline uses CPU cores at a time.
     */
    suspend fun <T> withInferenceLock(block: suspend () -> T): T {
        return inferenceMutex.withLock { block() }
    }

    /**
     * WorkManager constraints for automatic background AI indexing based on the user's
     * chosen [AiIndexingSchedule].
     */
    fun buildBackgroundAiConstraints(schedule: AiIndexingSchedule): Constraints {
        return Constraints.Builder()
            .apply {
                when (schedule) {
                    AiIndexingSchedule.ANYTIME -> {
                        // Runs on any battery/power state
                    }
                    AiIndexingSchedule.CHARGING_ONLY -> {
                        setRequiresCharging(true)
                        setRequiresBatteryNotLow(true)
                    }
                    AiIndexingSchedule.AT_NIGHT -> {
                        setRequiresBatteryNotLow(true)
                    }
                }
            }
            .build()
    }

    /**
     * Computes initial delay in milliseconds before running background indexing for [schedule].
     * For [AiIndexingSchedule.AT_NIGHT], runs immediately if local time is between 22:00 and 06:00,
     * otherwise delays until 22:00.
     */
    fun computeInitialDelayMs(
        schedule: AiIndexingSchedule,
        now: Calendar = Calendar.getInstance()
    ): Long {
        if (schedule != AiIndexingSchedule.AT_NIGHT) return 0L
        val hour = now.get(Calendar.HOUR_OF_DAY)
        if (hour >= NIGHT_START_HOUR || hour < NIGHT_END_HOUR) {
            return 0L
        }
        val target = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, NIGHT_START_HOUR)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(0L)
    }

    fun buildBackgroundAiInputData(schedule: AiIndexingSchedule): Data {
        return workDataOf(
            KEY_REQUIRE_CHARGING to (schedule == AiIndexingSchedule.CHARGING_ONLY)
        )
    }

    inline fun <reified W : ListenableWorker> buildBackgroundAiWorkRequest(
        schedule: AiIndexingSchedule
    ): OneTimeWorkRequest {
        val delayMs = computeInitialDelayMs(schedule)
        return OneTimeWorkRequestBuilder<W>()
            .setConstraints(buildBackgroundAiConstraints(schedule))
            .setInputData(buildBackgroundAiInputData(schedule))
            .apply {
                if (delayMs > 0L) {
                    setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                }
            }
            .build()
    }

    /**
     * Standard WorkManager constraints for AI model downloads:
     * allows any active network connection (Wi-Fi or mobile data).
     */
    fun buildModelDownloadConstraints(): Constraints {
        return Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    }
}
