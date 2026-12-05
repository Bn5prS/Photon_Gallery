@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.inferno.gallery.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import kotlinx.coroutines.delay

// ─────────────────────────────────────────────────────────────────────────────
//  PhotonGalleryTheme — Flagship M3 Expressive Theme Engine for Photon Gallery
//
//  • Dynamic 13-tone tonal palette generation via material-kolor with PaletteStyle.TonalSpot.
//  • When dynamicColor is true on Android 12+: derives the seed color from system wallpaper.
//  • When a curated palette preset is active: derives the seed color from the selected palette.
//  • Full 5-level surface container hierarchy:
//    - Canvas / scaffold background: surface & background
//    - Recessed / grouping cards: surfaceContainerLow
//    - Standard cards / items: surfaceContainer
//    - Elevated dialogs / sheets: surfaceContainerHigh
//    - Floating badges / chips: surfaceContainerHighest
//  • AMOLED dark mode: pure Color.Black canvas while surfaceContainer & surfaceContainerHigh
//    retain distinct tinted dark tones so cards stand out cleanly above OLED pitch black.
//  • Fully memoized typography, photon colors, and harmonized colors for zero frame drops.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun PhotonGalleryTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    colorPresetName: String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "dynamic" else "default_blue",
    paletteStyleName: String = "TonalSpot",
    appSeedColor: Int = -1,
    useAmoledBlack: Boolean = true,
    useSystemFont: Boolean = false,
    fontScale: Float = 1.0f,
    animateTransitions: Boolean = true,
    motionStyle: String = "expressive",
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current

    // Memoize the target color scheme to prevent re-querying system resources on arbitrary recompositions
    val targetColorScheme: ColorScheme = remember(darkTheme, dynamicColor, colorPresetName, paletteStyleName, appSeedColor, useAmoledBlack, context) {
        val useDynamic = (dynamicColor || colorPresetName == "dynamic") &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (colorPresetName == "dynamic" || dynamicColor) &&
            (colorPresetName != "custom")

        val baseScheme: ColorScheme = if (useDynamic) {
            // Official Stock Material 3 Monet engine directly from Android OS framework
            if (darkTheme) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context)
            }
        } else {
            val seedColor: Color = if (colorPresetName == "custom" && appSeedColor != -1) {
                Color(appSeedColor)
            } else {
                val palette = ThemePalettes.getById(colorPresetName)
                palette.seedColor
            }

            val resolvedStyle = try {
                val style = PaletteStyle.valueOf(paletteStyleName)
                if (style == PaletteStyle.Expressive) PaletteStyle.TonalSpot else style
            } catch (e: Exception) {
                PaletteStyle.TonalSpot
            }

            val effectiveSeed = if (resolvedStyle == PaletteStyle.Monochrome) Color.Gray else seedColor

            dynamicColorScheme(
                seedColor = effectiveSeed,
                isDark = darkTheme,
                isAmoled = false,
                style = resolvedStyle,
            )
        }

        if (darkTheme && useAmoledBlack) {
            baseScheme.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceDim = Color.Black,
                surfaceBright = baseScheme.surfaceBright,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = baseScheme.surfaceContainerLow,
                surfaceContainer = baseScheme.surfaceContainer,
                surfaceContainerHigh = baseScheme.surfaceContainerHigh,
                surfaceContainerHighest = baseScheme.surfaceContainerHighest,
                surfaceVariant = baseScheme.surfaceVariant,
            )
        } else {
            baseScheme.copy(
                background = baseScheme.surface,
            )
        }
    }

    // Track theme mode and palette switches to run animated scheme transitions without thrashing
    var previousDarkTheme by remember { mutableStateOf(darkTheme) }
    var previousColorPreset by remember { mutableStateOf(colorPresetName) }
    var previousDynamicColor by remember { mutableStateOf(dynamicColor) }
    var isThemeAnimating by remember { mutableStateOf(false) }

    LaunchedEffect(darkTheme, colorPresetName, dynamicColor) {
        if (darkTheme != previousDarkTheme || colorPresetName != previousColorPreset || dynamicColor != previousDynamicColor) {
            previousDarkTheme = darkTheme
            previousColorPreset = colorPresetName
            previousDynamicColor = dynamicColor
            if (animateTransitions) {
                isThemeAnimating = true
                delay(180)
                isThemeAnimating = false
            }
        }
    }

    val resolvedScheme = if (animateTransitions && isThemeAnimating) {
        animateColorScheme(target = targetColorScheme)
    } else {
        targetColorScheme
    }

    val photonColors = remember(useAmoledBlack, darkTheme) {
        when {
            useAmoledBlack && darkTheme -> AmoledPhotonColors
            darkTheme -> DarkPhotonColors
            else -> LightPhotonColors
        }
    }

    val isStandardMotion = (motionStyle == "standard")
    MotionTokens.isStandardMotion = isStandardMotion
    val motionScheme = remember(isStandardMotion) {
        if (isStandardMotion) MotionScheme.standard() else MotionScheme.expressive()
    }

    // Memoize typography so font families and variation settings are never reallocated on color changes
    val typography = remember(useSystemFont, darkTheme) {
        appTypography(useSystemFont = useSystemFont, isDark = darkTheme)
    }

    val currentDensity = androidx.compose.ui.platform.LocalDensity.current
    val scaledDensity = remember(currentDensity.density, currentDensity.fontScale, fontScale) {
        androidx.compose.ui.unit.Density(
            density = currentDensity.density,
            fontScale = currentDensity.fontScale * fontScale
        )
    }

    CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides scaledDensity
    ) {
        MaterialExpressiveTheme(
            colorScheme = resolvedScheme,
            shapes = AppShapes,
            typography = typography,
            motionScheme = motionScheme,
        ) {
            val harmonized = harmonizedColors()
            CompositionLocalProvider(
                LocalHarmonizedColors provides harmonized,
                LocalPhotonColors provides photonColors,
                content = content,
            )
        }
    }
}

/**
 * Fast, lightweight Compose implementation of ColorScheme surface animation for Light/Dark mode transitions.
 * Uses a crisp 150ms tween on active surface and accent tokens.
 */
@Composable
private fun animateColorScheme(
    target: ColorScheme,
    animationSpec: AnimationSpec<Color> = tween(durationMillis = 150, easing = FastOutSlowInEasing),
): ColorScheme {
    val bg = animateColorAsState(target.background, animationSpec, label = "bg").value
    val surface = animateColorAsState(target.surface, animationSpec, label = "surface").value
    val surfaceDim = animateColorAsState(target.surfaceDim, animationSpec, label = "surfaceDim").value
    val surfaceLow = animateColorAsState(target.surfaceContainerLow, animationSpec, label = "surfaceLow").value
    val surfaceLowest = animateColorAsState(target.surfaceContainerLowest, animationSpec, label = "surfaceLowest").value
    val surfaceContainer = animateColorAsState(target.surfaceContainer, animationSpec, label = "surfaceContainer").value
    val surfaceHigh = animateColorAsState(target.surfaceContainerHigh, animationSpec, label = "surfaceHigh").value
    val surfaceHighest = animateColorAsState(target.surfaceContainerHighest, animationSpec, label = "surfaceHighest").value

    val primary = animateColorAsState(target.primary, animationSpec, label = "primary").value
    val onPrimary = animateColorAsState(target.onPrimary, animationSpec, label = "onPrimary").value
    val primaryContainer = animateColorAsState(target.primaryContainer, animationSpec, label = "primaryContainer").value
    val onPrimaryContainer = animateColorAsState(target.onPrimaryContainer, animationSpec, label = "onPrimaryContainer").value

    return target.copy(
        background = bg,
        surface = surface,
        surfaceDim = surfaceDim,
        surfaceContainerLow = surfaceLow,
        surfaceContainerLowest = surfaceLowest,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHighest,
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
    )
}

/**
 * Immersive Pitch-Black (#000000) Studio Theme for Photo Editor, Collage, and Stitch.
 * Always uses a pure black canvas and Google Photos-style dark charcoal tonal surfaces (#282228),
 * even when the main gallery is in Light Mode.
 */
@Composable
fun PhotonStudioTheme(
    content: @Composable () -> Unit
) {
    val currentScheme = androidx.compose.material3.MaterialTheme.colorScheme
    val studioScheme = remember(currentScheme) {
        // Ensure primary accents are dark-theme friendly (high luminance on dark surfaces)
        val isCurrentlyLight = currentScheme.background.luminance() > 0.5f
        val studioPrimary = if (isCurrentlyLight) {
            currentScheme.inversePrimary
        } else {
            currentScheme.primary
        }
        val studioPrimaryContainer = if (isCurrentlyLight) {
            Color(0xFF3B2D4A)
        } else {
            currentScheme.primaryContainer
        }
        val studioOnPrimaryContainer = if (isCurrentlyLight) {
            Color(0xFFF2DAFF)
        } else {
            currentScheme.onPrimaryContainer
        }
        currentScheme.copy(
            primary = studioPrimary,
            onPrimary = Color(0xFF062E6F),
            primaryContainer = studioPrimaryContainer,
            onPrimaryContainer = studioOnPrimaryContainer,
            secondaryContainer = Color(0xFF1F3352),
            onSecondaryContainer = Color(0xFFD3E3FD),
            background = Color(0xFF0B0C0E),
            onBackground = Color(0xFFEEF1F7),
            surface = Color(0xFF0B0C0E),
            onSurface = Color(0xFFEEF1F7),
            surfaceVariant = Color(0xFF1E2128),
            onSurfaceVariant = Color(0xFF9AA0AE),
            surfaceDim = Color(0xFF0B0C0E),
            surfaceBright = Color(0xFF2D313B),
            surfaceContainerLowest = Color(0xFF0B0C0E),
            surfaceContainerLow = Color(0xFF14161B),
            surfaceContainer = Color(0xFF191C22),
            surfaceContainerHigh = Color(0xFF1E2128),
            surfaceContainerHighest = Color(0xFF272B34),
            outline = Color(0xFF838996),
            outlineVariant = Color(0xFF343844),
        )
    }

    val view = LocalView.current
    DisposableEffect(view) {
        var ctx = view.context
        var window: android.view.Window? = null
        while (ctx is android.content.ContextWrapper) {
            if (ctx is android.app.Activity) {
                window = ctx.window
                break
            }
            ctx = ctx.baseContext
        }
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = insetsController?.isAppearanceLightStatusBars
        val prevLightNav = insetsController?.isAppearanceLightNavigationBars
        if (insetsController != null) {
            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = false
        }
        onDispose {
            if (insetsController != null) {
                if (prevLightStatus != null) insetsController.isAppearanceLightStatusBars = prevLightStatus
                if (prevLightNav != null) insetsController.isAppearanceLightNavigationBars = prevLightNav
            }
        }
    }

    MaterialExpressiveTheme(
        colorScheme = studioScheme,
        shapes = AppShapes,
        typography = androidx.compose.material3.MaterialTheme.typography,
        motionScheme = androidx.compose.material3.MaterialTheme.motionScheme,
    ) {
        val harmonized = harmonizedColors()
        CompositionLocalProvider(
            LocalHarmonizedColors provides harmonized,
            LocalPhotonColors provides AmoledPhotonColors,
            content = content
        )
    }
}
