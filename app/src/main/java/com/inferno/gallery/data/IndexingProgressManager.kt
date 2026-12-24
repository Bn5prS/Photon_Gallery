package com.inferno.gallery.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object IndexingProgressManager {
    data class ProgressState(
        val isIndexing: Boolean = false,
        val progress: Int = 0,
        val total: Int = 0,
        val currentImageName: String? = null
    )

    private val _ocrProgress = MutableStateFlow(ProgressState())
    val ocrProgress: StateFlow<ProgressState> = _ocrProgress.asStateFlow()

    private val _clipProgress = MutableStateFlow(ProgressState())
    val clipProgress: StateFlow<ProgressState> = _clipProgress.asStateFlow()

    private val _faceProgress = MutableStateFlow(ProgressState())
    val faceProgress: StateFlow<ProgressState> = _faceProgress.asStateFlow()

    /** Shows a paused scan as stopped at once; the worker still needs a moment to finish its current photo. */
    fun markOcrPaused() = _ocrProgress.update { it.copy(isIndexing = false) }

    fun markClipPaused() = _clipProgress.update { it.copy(isIndexing = false) }

    fun updateOcrProgress(isIndexing: Boolean, progress: Int, total: Int, currentImageName: String? = null) {
        _ocrProgress.value = ProgressState(isIndexing, progress, total, currentImageName)
    }

    fun updateClipProgress(isIndexing: Boolean, progress: Int, total: Int, currentImageName: String? = null) {
        _clipProgress.value = ProgressState(isIndexing, progress, total, currentImageName)
    }

    fun updateFaceProgress(isIndexing: Boolean, progress: Int, total: Int, currentImageName: String? = null) {
        _faceProgress.value = ProgressState(isIndexing, progress, total, currentImageName)
    }
}
