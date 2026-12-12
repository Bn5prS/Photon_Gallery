package com.inferno.gallery.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.inferno.gallery.data.PhotoStackPlanner
import com.inferno.gallery.data.PhotoStackSelectionSummary

internal fun GalleryViewModel.summarizeSelectionForStacks(
    selectedUris: Collection<String>,
    expandActiveStacks: Boolean
): PhotoStackSelectionSummary {
    return PhotoStackPlanner.summarizeSelectedUris(
        selectedUris = selectedUris,
        stackIndex = _photoStackIndex.value,
        expandStacks = expandActiveStacks
    )
}

internal fun GalleryViewModel.toggleSelection(uri: String) {
    val current = _selectedUris.value.toMutableSet()
    if (current.contains(uri)) {
        current.remove(uri)
    } else {
        current.add(uri)
    }
    _selectedUris.value = current
}

internal fun GalleryViewModel.toggleSelectionBatch(uris: Collection<String>) {
    if (uris.isEmpty()) return
    val current = _selectedUris.value.toMutableSet()
    val allSelected = uris.all { it in current }
    if (allSelected) {
        current.removeAll(uris.toSet())
    } else {
        current.addAll(uris)
    }
    _selectedUris.value = current
}

internal fun GalleryViewModel.clearSelection() {
    _isDragSelecting.value = false
    _selectedUris.value = emptySet()
    _draggedUris.value = emptySet()
    baseSelectedUris = emptySet()
}

internal fun GalleryViewModel.startDragSelection(initialUri: String, isSelecting: Boolean) {
    _isDragSelecting.value = true
    baseSelectedUris = _selectedUris.value
    dragSelecting = isSelecting
    _draggedUris.value = setOf(initialUri)
    updateSelectionState()
}

internal fun GalleryViewModel.updateDragSelection(uris: Set<String>) {
    _draggedUris.value = uris
    updateSelectionState()
}

internal fun GalleryViewModel.endDragSelection() {
    _isDragSelecting.value = false
    _selectedUris.value = getMergedSelection()
    _draggedUris.value = emptySet()
    baseSelectedUris = emptySet()
}

internal fun GalleryViewModel.getMergedSelection(): Set<String> {
    return if (dragSelecting) {
        baseSelectedUris + _draggedUris.value
    } else {
        baseSelectedUris - _draggedUris.value
    }
}

internal fun GalleryViewModel.updateSelectionState() {
    _selectedUris.value = getMergedSelection()
}
