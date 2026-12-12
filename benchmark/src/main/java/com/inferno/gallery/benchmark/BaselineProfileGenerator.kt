package com.inferno.gallery.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates `app/src/main/baseline-prof.txt` from a connected device or emulator:
 *
 * `./gradlew :benchmark:generateBaselineProfile`
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun generate() = baselineProfileRule.collect(packageName = "com.inferno.gallery") {
        pressHome()
        startActivityAndWait()
        device.wait(Until.hasObject(By.pkg("com.inferno.gallery").depth(0)), 5_000)
        device.waitForIdle()
    }
}
