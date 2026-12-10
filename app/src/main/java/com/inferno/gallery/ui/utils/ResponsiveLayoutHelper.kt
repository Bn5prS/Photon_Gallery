package com.inferno.gallery.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

/**
 * Window width breakpoints aligned with Material 3 adaptive layout classes.
 */
enum class ScreenSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

object ResponsiveLayoutHelper {
    val TabletContentMaxWidth = 960.dp
    val TabletSettingsMaxWidth = 760.dp
    val TabletSheetMaxWidth = 640.dp

    fun screenSizeClass(screenWidthDp: Int): ScreenSizeClass = when {
        screenWidthDp >= 840 -> ScreenSizeClass.EXPANDED
        screenWidthDp >= 600 -> ScreenSizeClass.MEDIUM
        else -> ScreenSizeClass.COMPACT
    }

    /**
     * Scales user-chosen media grid column count for tablets/foldables while
     * leaving compact phones completely unchanged.
     */
    fun adaptiveMediaGridColumns(baseColumns: Int, screenWidthDp: Int): Int {
        val safeBase = baseColumns.coerceIn(2, 8)
        return when (screenSizeClass(screenWidthDp)) {
            ScreenSizeClass.COMPACT -> safeBase
            ScreenSizeClass.MEDIUM -> (safeBase + 2).coerceIn(4, 8)
            ScreenSizeClass.EXPANDED -> (safeBase + 3).coerceIn(5, 8)
        }
    }

    /**
     * Scales album grid column count for tablets/foldables so album cards don't
     * stretch into oversized tiles on wide screens.
     */
    fun adaptiveAlbumGridColumns(baseColumns: Int, screenWidthDp: Int): Int {
        val safeBase = baseColumns.coerceIn(2, 4)
        return when (screenSizeClass(screenWidthDp)) {
            ScreenSizeClass.COMPACT -> safeBase
            ScreenSizeClass.MEDIUM -> (safeBase + 1).coerceIn(3, 5)
            ScreenSizeClass.EXPANDED -> (safeBase + 2).coerceIn(4, 6)
        }
    }

    /**
     * Scales People/Faces grid columns on tablets while keeping phone spacing exact.
     */
    fun adaptivePeopleGridColumns(baseColumns: Int, screenWidthDp: Int): Int {
        val safeBase = baseColumns.coerceIn(2, 5)
        return when (screenSizeClass(screenWidthDp)) {
            ScreenSizeClass.COMPACT -> safeBase
            ScreenSizeClass.MEDIUM -> (safeBase + 1).coerceIn(4, 6)
            ScreenSizeClass.EXPANDED -> (safeBase + 2).coerceIn(5, 7)
        }
    }

    /**
     * Returns how many columns multi-card sections (e.g. Utilities) should span.
     */
    fun adaptiveSectionColumns(screenWidthDp: Int): Int = when (screenSizeClass(screenWidthDp)) {
        ScreenSizeClass.COMPACT -> 1
        ScreenSizeClass.MEDIUM -> 2
        ScreenSizeClass.EXPANDED -> 3
    }
}

@Composable
fun rememberScreenWidthDp(): Int = LocalConfiguration.current.screenWidthDp

@Composable
fun isWideScreen(): Boolean = rememberScreenWidthDp() >= 600
