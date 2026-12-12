package com.inferno.gallery.ui

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.filter
import androidx.paging.map
import androidx.sqlite.db.SimpleSQLiteQuery
import com.inferno.gallery.data.AlbumLayoutMode
import com.inferno.gallery.data.AlbumMediaFilter
import com.inferno.gallery.data.ExcludedFolderMatcher
import com.inferno.gallery.data.ExcludedPathRule
import com.inferno.gallery.data.TimelineLayoutMode
import com.inferno.gallery.data.updateAlbumsExpandedDocuments
import com.inferno.gallery.data.updateAlbumsExpandedMediaTypes
import com.inferno.gallery.data.updateAlbumsExpandedPeople
import com.inferno.gallery.data.updateAlbumsExpandedPlaces
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal fun GalleryViewModel.setTopBarCollapsed(collapsed: Boolean) {
    if (_isTopBarCollapsed.value != collapsed) {
        _isTopBarCollapsed.value = collapsed
    }
}

internal fun GalleryViewModel.setTrashSessionOptions(skipConfirm: Boolean, skipRecycleBin: Boolean) {
    sessionSkipDeleteConfirmation = skipConfirm
    sessionSkipRecycleBin = skipRecycleBin
}

internal fun GalleryViewModel.toggleAlbumsExpandedPeople() {
    viewModelScope.launch {
        settingsRepository.updateAlbumsExpandedPeople(!albumsExpandedPeople.value)
    }
}

internal fun GalleryViewModel.toggleAlbumsExpandedPlaces() {
    viewModelScope.launch {
        settingsRepository.updateAlbumsExpandedPlaces(!albumsExpandedPlaces.value)
    }
}

internal fun GalleryViewModel.toggleAlbumsExpandedMediaTypes() {
    viewModelScope.launch {
        settingsRepository.updateAlbumsExpandedMediaTypes(!albumsExpandedMediaTypes.value)
    }
}

internal fun GalleryViewModel.toggleAlbumsExpandedDocuments() {
    viewModelScope.launch {
        settingsRepository.updateAlbumsExpandedDocuments(!albumsExpandedDocuments.value)
    }
}

internal fun GalleryViewModel.toggleExcludedFolder(bucketName: String) {
    viewModelScope.launch {
        val current = excludedFolders.value.toMutableSet()
        if (current.contains(bucketName)) current.remove(bucketName) else current.add(bucketName)
        settingsRepository.updateExcludedFolders(current)
    }
}

internal fun GalleryViewModel.toggleMemoriesExcludedFolder(bucketName: String) {
    viewModelScope.launch {
        val current = memoriesExcludedFolders.value.toMutableSet()
        if (current.contains(bucketName)) current.remove(bucketName) else current.add(bucketName)
        settingsRepository.updateMemoriesExcludedFolders(current)
    }
}

internal fun GalleryViewModel.addExcludedPathRule(path: String, includeSubfolders: Boolean = true) {
    val norm = ExcludedFolderMatcher.normalizePath(path)
    if (norm.isEmpty()) return
    viewModelScope.launch {
        val current = excludedPathRules.value.filterNot { it.path == norm }
        settingsRepository.updateExcludedPathRules(
            current + ExcludedPathRule(norm, includeSubfolders)
        )
    }
}

internal fun GalleryViewModel.toggleExcludedPathSubfolders(path: String) {
    val norm = ExcludedFolderMatcher.normalizePath(path)
    viewModelScope.launch {
        val updated = excludedPathRules.value.map { rule ->
            if (rule.path == norm) rule.copy(includeSubfolders = !rule.includeSubfolders) else rule
        }
        settingsRepository.updateExcludedPathRules(updated)
    }
}

internal fun GalleryViewModel.removeExcludedPathRule(path: String) {
    val norm = ExcludedFolderMatcher.normalizePath(path)
    viewModelScope.launch {
        settingsRepository.updateExcludedPathRules(
            excludedPathRules.value.filterNot { it.path == norm }
        )
    }
}

internal fun GalleryViewModel.setShowVideosInDock(show: Boolean) {
    viewModelScope.launch {
        settingsRepository.updateShowVideosInDock(show)
    }
}

internal fun GalleryViewModel.setTimelineLayoutMode(mode: TimelineLayoutMode) {
    viewModelScope.launch {
        settingsRepository.updateTimelineLayoutMode(mode)
    }
}

internal fun GalleryViewModel.setFastScrolling(active: Boolean) {
    if (_isFastScrolling.value != active) {
        _isFastScrolling.value = active
    }
}

internal fun GalleryViewModel.setAlbumMediaFilter(filter: AlbumMediaFilter) {
    if (_albumMediaFilter.value != filter) {
        _albumMediaFilter.value = filter
    }
}

internal fun GalleryViewModel.completeOnboarding() {
    viewModelScope.launch {
        settingsRepository.updateOnboardingV210Completed(true)
        settingsRepository.markOcrMigrationPromptShown()
    }
}

internal fun GalleryViewModel.toggleFavorite(id: String) {
    viewModelScope.launch {
        favoritesManager.toggleFavorite(id)
    }
}

internal fun GalleryViewModel.setThumbnailCornerRadius(radius: Float) {
    viewModelScope.launch {
        settingsRepository.updateThumbnailCornerRadius(radius.coerceIn(0f, 16f))
    }
}

internal fun GalleryViewModel.toggleSelectAll() {
    viewModelScope.launch(Dispatchers.IO) {
        val bucket = _currentBucket.value
        val filterIndex = selectedFilterIndex.value

        val qc = buildMediaConditions(
            bucket = bucket,
            filterIndex = filterIndex,
            ftsIds = ftsSearchResults.value.map { it.id },
            smartIds = smartSearchResults.value.map { it.id }
        )
        val queryString = "SELECT cm.uriString FROM core_media cm " +
            buildWhereClause(qc)

        try {
            val dbQuery = SimpleSQLiteQuery(queryString, qc.args.toTypedArray())
            val allUris = database.mediaDao().getUrisRaw(dbQuery).toSet()

            val currentSelected = _selectedUris.value
            val allSelected = allUris.isNotEmpty() && allUris.all { currentSelected.contains(it) }

            if (allSelected) {
                // Deselect all matching items in current view
                _selectedUris.value = currentSelected - allUris
            } else {
                // Select all matching items in current view
                _selectedUris.value = currentSelected + allUris
            }
        } catch (e: Exception) {
            android.util.Log.e("GalleryViewModel", "Error toggling select all: ${e.message}", e)
        }
    }
}

internal fun GalleryViewModel.setSortOrder(order: SortOrder) {
    if (_sortOrder.value == order) return
    _sortOrder.value = order
    saveSortOrderJob?.cancel()
    saveSortOrderJob = viewModelScope.launch {
        settingsRepository.updateSortOrder(order.name)
    }
}

internal fun GalleryViewModel.setAlbumSortOrder(order: SortOrder) {
    if (_albumSortOrder.value == order) return
    _albumSortOrder.value = order
    saveAlbumSortOrderJob?.cancel()
    saveAlbumSortOrderJob = viewModelScope.launch {
        settingsRepository.updateAlbumSortOrder(order.name)
    }
}

internal fun GalleryViewModel.setAlbumLayoutMode(mode: AlbumLayoutMode) {
    if (_albumLayoutMode.value == mode) return
    _albumLayoutMode.value = mode
    saveAlbumLayoutJob?.cancel()
    saveAlbumLayoutJob = viewModelScope.launch {
        settingsRepository.updateAlbumLayoutMode(mode)
    }
}

internal fun GalleryViewModel.setViewMode(mode: ViewMode) {
    if (_viewMode.value == mode) return
    _viewMode.value = mode
    saveViewModeJob?.cancel()
    saveViewModeJob = viewModelScope.launch {
        settingsRepository.updateViewMode(mode.name)
    }
}

internal fun GalleryViewModel.setTimelineGroupBy(groupBy: TimelineGroupBy) {
    if (_timelineGroupBy.value == groupBy) return
    _timelineGroupBy.value = groupBy
    saveGroupByJob?.cancel()
    saveGroupByJob = viewModelScope.launch {
        settingsRepository.updateTimelineGroupBy(groupBy.name)
    }
}

internal fun GalleryViewModel.setFilter(index: Int) {
    viewModelScope.launch {
        settingsRepository.updateSelectedFilterIndex(index)
    }
}

internal fun GalleryViewModel.setGridCellsCount(count: Int) {
    val clamped = count.coerceIn(2, 8)
    _gridCellsCount.value = clamped
    saveGridCellsJob?.cancel()
    saveGridCellsJob = viewModelScope.launch {
        delay(500)
        settingsRepository.updateGridCellsCount(clamped)
    }
}
