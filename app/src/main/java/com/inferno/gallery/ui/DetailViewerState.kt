package com.inferno.gallery.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Job

/** Per-page zoom/pan state for the detail pager. */
internal class DetailZoomState {
    var imageAspectRatio by mutableFloatStateOf(1f)
    val scale = mutableFloatStateOf(1f)
    val offsetX = mutableFloatStateOf(0f)
    val offsetY = mutableFloatStateOf(0f)
    var animJob by mutableStateOf<Job?>(null)
}
