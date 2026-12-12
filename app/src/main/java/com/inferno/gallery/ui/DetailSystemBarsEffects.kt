package com.inferno.gallery.ui

import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

@Composable
internal fun DetailSystemBarsEffects(
    window: Window?,
    insetsController: WindowInsetsControllerCompat?,
    useFullScreenGlobal: Boolean,
    isDarkTheme: Boolean,
    showUi: Boolean,
    hasNavigatedBack: Boolean
) {
    DisposableEffect(useFullScreenGlobal, isDarkTheme) {
        val prevLightStatusBars = insetsController?.isAppearanceLightStatusBars ?: false
        val prevLightNavBars = insetsController?.isAppearanceLightNavigationBars ?: false
        if (window != null && insetsController != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            insetsController.isAppearanceLightStatusBars = !isDarkTheme
            insetsController.isAppearanceLightNavigationBars = !isDarkTheme

            if (useFullScreenGlobal) {
                // Global full screen mode is enabled -> hide system bars
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                // Global full screen mode is disabled -> show system bars
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }

        onDispose {
            // Restore to the global state when leaving DetailScreen
            if (window != null && insetsController != null) {
                insetsController.isAppearanceLightStatusBars = prevLightStatusBars
                insetsController.isAppearanceLightNavigationBars = prevLightNavBars
                if (!useFullScreenGlobal) {
                    insetsController.show(WindowInsetsCompat.Type.systemBars())
                } else {
                    insetsController.hide(WindowInsetsCompat.Type.systemBars())
                    insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
        }
    }

    LaunchedEffect(showUi, useFullScreenGlobal, isDarkTheme, hasNavigatedBack) {
        if (insetsController != null && !useFullScreenGlobal) {
            if (showUi || hasNavigatedBack) {
                insetsController.isAppearanceLightStatusBars = !isDarkTheme
                insetsController.isAppearanceLightNavigationBars = !isDarkTheme
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            } else {
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
                insetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }
}
