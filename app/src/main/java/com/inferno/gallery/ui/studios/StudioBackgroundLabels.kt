package com.inferno.gallery.ui.studios

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.inferno.gallery.R

/**
 * Localized display name for the shared studio backdrop presets.
 * Both Collage and Stitch use the same preset labels.
 */
@Composable
fun localizedBackgroundLabel(label: String): String = when (label) {
    "Paper" -> stringResource(R.string.bg_paper)
    "White" -> stringResource(R.string.bg_white)
    "Cinema" -> stringResource(R.string.bg_cinema)
    "Black" -> stringResource(R.string.bg_black)
    "Warm Paper" -> stringResource(R.string.bg_warm_paper)
    "Dot Grid" -> stringResource(R.string.bg_dot_grid)
    "Dots" -> stringResource(R.string.bg_dots)
    "Blueprint" -> stringResource(R.string.bg_blueprint)
    "Primary" -> stringResource(R.string.bg_primary)
    "Tonal" -> stringResource(R.string.bg_tonal)
    "Accent" -> stringResource(R.string.bg_accent)
    "Sunset" -> stringResource(R.string.bg_sunset)
    "Lagoon" -> stringResource(R.string.bg_lagoon)
    "Aurora" -> stringResource(R.string.bg_aurora)
    "Cosmic" -> stringResource(R.string.bg_cosmic)
    "Moss" -> stringResource(R.string.bg_moss)
    else -> label
}
