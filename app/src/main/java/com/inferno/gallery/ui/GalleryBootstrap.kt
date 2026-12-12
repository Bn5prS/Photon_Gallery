package com.inferno.gallery.ui

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.map
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.data.ExcludedPathRule
import com.inferno.gallery.data.ExternalUriMigration
import com.inferno.gallery.data.MediaSyncEngine
import com.inferno.gallery.data.MemoriesManager
import com.inferno.gallery.data.PhotoStackIndex
import com.inferno.gallery.data.ai.SmartSearchEngine
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.db.PlaceClusterQueryBuilder
import com.inferno.gallery.data.docClassifierVersionFlow
import com.inferno.gallery.data.updateDocClassifierVersion
import com.inferno.gallery.workers.ReverseGeocodeWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal fun GalleryViewModel.bootstrapGallery1() {
    viewModelScope.launch(Dispatchers.IO) {
        ExternalUriMigration.runIfNeeded(getApplication(), database.mediaDao())
    }

    // Ensure default filter is 0 (All Photos)
    viewModelScope.launch {
        settingsRepository.updateSelectedFilterIndex(0)
    }

    // Collect place clusters (excluding vault media and user-excluded folders & paths)
    viewModelScope.launch(Dispatchers.IO) {
        combine(
            settingsRepository.excludedFoldersFlow,
            settingsRepository.excludedPathRulesFlow
        ) { excluded, excludedPaths -> excluded to excludedPaths }
            .flatMapLatest { (excluded, excludedPaths) ->
                database.placesDao().observePlaceClustersRaw(
                    PlaceClusterQueryBuilder.buildPlaceClustersQuery(excluded, excludedPaths)
                )
            }
            .collect { clusters ->
                _placesClusters.value = clusters
            }
    }

    // Fast initial sync: if Room is empty, bulk-insert MediaStore metadata
    // directly on IO. This populates the grid in sub-second time instead of waiting
    // for WorkManager to schedule and execute MediaSyncWorker.
    runFastInitialSync()

    // Auto-trigger GPS extraction & Reverse Geocoding in background on startup
    val geocodeRequest = OneTimeWorkRequestBuilder<ReverseGeocodeWorker>().build()
    WorkManager.getInstance(getApplication()).enqueueUniqueWork(
        "ReverseGeocodeWorker",
        ExistingWorkPolicy.KEEP,
        geocodeRequest
    )

    getApplication<Application>().contentResolver.registerContentObserver(
        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        true,
        mediaStoreObserver
    )
    getApplication<Application>().contentResolver.registerContentObserver(
        android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        true,
        mediaStoreObserver
    )

    // Coalesce MediaStore change bursts on IO without cancelling an active sync mid-flight.
    // During large PC-to-phone imports, cancelling sync() prevents last_generation from saving
    // and starves Room/Paging3; instead, let each sync finish and throttle consecutive runs.
    viewModelScope.launch(Dispatchers.IO) {
        for (signal in mediaStoreChangeChannel) {
            // Act on the change at once, like the system gallery. No delay: events that
            // arrive while this sync runs are conflated by the channel into one more pass.
            try {
                Log.d("GalleryViewModel", "MediaStore change detected, executing coalesced incremental sync...")
                val syncResult = MediaSyncEngine.getInstance(getApplication()).syncDelta()
                if (syncResult.inserted > 0 || syncResult.deleted > 0) {
                    nativeTimelineRepository.refresh()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GalleryViewModel", "Fast incremental sync failed: ${e.message}")
            }
        }
    }

    // Silently scan for duplicates and photo spheres in the background on startup
    scanForDuplicates()
    scanPhotoSpheres()
    viewModelScope.launch(Dispatchers.IO) {
        val currentVersion = 3
        val storedVersion = settingsRepository.docClassifierVersionFlow.first()
        val force = storedVersion < currentVersion
        DatabaseProvider.backfillDocumentClassifications(database, forceReclassify = force)
        if (force) {
            settingsRepository.updateDocClassifierVersion(currentVersion)
        }
    }

    // Collect & observe memories whenever excluded folders, favorites, or media count changes
    viewModelScope.launch(Dispatchers.IO) {
        @OptIn(FlowPreview::class)
        combine(
            combine(
                settingsRepository.excludedFoldersFlow,
                settingsRepository.memoriesExcludedFoldersFlow
            ) { galleryExcl, memExcl -> galleryExcl + memExcl },
            settingsRepository.excludedPathRulesFlow,
            favoritesManager.favoritesFlow,
            database.mediaDao().observeTotalImageCount()
        ) { excluded, excludedPaths, favs, _ ->
            Triple(excluded, excludedPaths, favs)
        }.debounce(500L).collectLatest { (excluded, excludedPaths, favs) ->
            try {
                val groups = MemoriesManager.loadOnThisDayMemories(
                    mediaDao = database.mediaDao(),
                    excludedFolders = excluded,
                    favoriteIds = favs,
                    excludedPaths = excludedPaths
                )
                _onThisDayMemories.value = groups
            } catch (e: Exception) {
                Log.e("GalleryViewModel", "Error loading memories in collector", e)
            }
        }
    }

    // Observe memories dismissed state from DataStore settings
    viewModelScope.launch {
        settingsRepository.memoriesDismissedFlow.collect { dismissed ->
            _isMemoriesDismissed.value = dismissed
        }
    }
}

internal fun GalleryViewModel.bootstrapGallery2() {
    @OptIn(FlowPreview::class)
    viewModelScope.launch(Dispatchers.IO) {
        combine(
            settingsRepository.photoStacksEnabledFlow,
            settingsRepository.photoStackBestOverridesFlow,
            settingsRepository.photoStackUnstackedIdsFlow,
            settingsRepository.photoStackManualGroupsFlow,
            database.mediaDao().observeTotalImageCount().distinctUntilChanged()
        ) { enabled, manualPicks, unstackedIds, manualGroups, _ ->
            GalleryStateBase.PhotoStackInputs(enabled, manualPicks, unstackedIds, manualGroups)
        }
            .debounce(120L)
            .collectLatest { inputs ->
                if (!inputs.enabled) {
                    _photoStackIndex.value = PhotoStackIndex.EMPTY
                    _restorableStacksByMemberId.value = emptyMap()
                    _restorableStackCount.value = 0
                    return@collectLatest
                }
                recomputePhotoStacks(
                    manualPicks = inputs.manualPicks,
                    unstackedIds = inputs.unstackedIds,
                    manualGroups = inputs.manualGroups,
                    allowLazyHash = true
                )
            }
    }
}

internal fun GalleryViewModel.bootstrapGallery3() {
    viewModelScope.launch {
        settingsRepository.sortOrderFlow.collect { raw ->
            val parsed = try { SortOrder.valueOf(raw) } catch (e: Exception) { SortOrder.NewToOld }
            if (_sortOrder.value != parsed) {
                _sortOrder.value = parsed
            }
        }
    }
    viewModelScope.launch {
        settingsRepository.albumSortOrderFlow.collect { raw ->
            val parsed = try { SortOrder.valueOf(raw) } catch (e: Exception) { SortOrder.NameAsc }
            if (_albumSortOrder.value != parsed) {
                _albumSortOrder.value = parsed
            }
        }
    }
    viewModelScope.launch {
        settingsRepository.albumLayoutModeFlow.collect { mode ->
            if (_albumLayoutMode.value != mode) {
                _albumLayoutMode.value = mode
            }
        }
    }
    viewModelScope.launch {
        settingsRepository.viewModeFlow.collect { raw ->
            val parsed = try { ViewMode.valueOf(raw) } catch (e: Exception) { ViewMode.Grouped }
            if (_viewMode.value != parsed) {
                _viewMode.value = parsed
            }
        }
    }
    viewModelScope.launch {
        settingsRepository.timelineGroupByFlow.collect { raw ->
            val parsed = try { TimelineGroupBy.valueOf(raw) } catch (e: Exception) { TimelineGroupBy.Day }
            if (_timelineGroupBy.value != parsed) {
                _timelineGroupBy.value = parsed
            }
        }
    }
    viewModelScope.launch {
        combine(
            combine(_currentBucket, selectedFilterIndex, sortOrder, albumMediaFilter) { b, f, o, af ->
                Triple(b, f, Pair(o, af))
            },
            combine(viewMode, timelineGroupBy, excludedFolders, excludedPathRules, favoritesManager.favoritesFlow) { m, g, e, ep, fav ->
                listOf(m, g, e, ep, fav)
            },
            combine(ftsSearchResults, smartSearchResults) { fts, smart -> Pair(fts, smart) }
        ) { (b, f, orderAndFilter), viewConfig, (fts, smart) ->
            val (o, af) = orderAndFilter
            val m = viewConfig[0] as ViewMode
            val g = viewConfig[1] as TimelineGroupBy

            @Suppress("UNCHECKED_CAST")
            val e = viewConfig[2] as Set<String>

            @Suppress("UNCHECKED_CAST")
            val ep = viewConfig[3] as List<ExcludedPathRule>

            @Suppress("UNCHECKED_CAST")
            val fav = viewConfig[4] as Set<String>
            nativeTimelineRepository.updatePipeline(
                bucket = b,
                filterIndex = f,
                sortOrder = o,
                viewMode = m,
                groupBy = g,
                excluded = e,
                favIds = fav,
                ftsIds = fts.map { it.id },
                smartIds = smart.map { it.id },
                albumMediaFilter = af,
                excludedPaths = ep
            )
        }.collect()
    }
}

internal fun GalleryViewModel.bootstrapGallery4() {
    viewModelScope.launch {
        _gridCellsCount.value = settingsRepository.gridCellsCountFlow.first().coerceIn(2, 8)
    }
    viewModelScope.launch(Dispatchers.Default) {
        try {
            val searchEngine = SmartSearchEngine.getInstance(getApplication())
            if (searchEngine.isModelDownloaded()) {
                Log.d("GalleryViewModel", "Pre-warming Smart Search tokenizer...")
                searchEngine.prewarmTokenizer()
            }
        } catch (e: Exception) {
            Log.w("GalleryViewModel", "Failed to pre-warm Smart Search tokenizer: ${e.message}")
        }
    }
}
