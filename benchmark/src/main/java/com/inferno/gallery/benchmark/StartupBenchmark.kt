package com.inferno.gallery.benchmark

import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cold startup measured to the first rendered photo.
 *
 * Run this only after onboarding and media permissions are completed once on the
 * device: the benchmark intentionally does not automate the welcome flow.
 * `FirstImageReporter` calls `reportFullyDrawn()` when the first grid thumbnail
 * is displayed, so `timeToFullDisplayMs` reflects photos being on screen.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun coldStartup() = benchmarkRule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(StartupTimingMetric()),
        iterations = 10,
        startupMode = StartupMode.COLD,
        setupBlock = {
            pressHome()
        }
    ) {
        startActivityAndWait()
    }

    private companion object {
        const val PACKAGE_NAME = "com.inferno.gallery"
    }
}
