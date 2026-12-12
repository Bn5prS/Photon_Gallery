package com.inferno.gallery.ui

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.inferno.gallery.data.AlbumMediaFilter
import com.inferno.gallery.data.MediaSyncEngine
import com.inferno.gallery.data.updateAlbumsExpandedUtilities
import com.inferno.gallery.workers.OcrIndexWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun GalleryViewModel.refreshMedia(onComplete: (() -> Unit)? = null) {
    if (_isRefreshing.value) return
    viewModelScope.launch {
        _isRefreshing.value = true
        val startedAt = android.os.SystemClock.elapsedRealtime()
        try {
            withContext(Dispatchers.IO) {
                val engine = MediaSyncEngine.getInstance(getApplication())
                engine.sync(forceFullSync = true)
                if (settingsRepository.photoStacksEnabledFlow.first()) {
                    photoStackBurstHashStarted.set(false)
                    recomputePhotoStacks(
                        manualPicks = settingsRepository.photoStackBestOverridesFlow.first(),
                        unstackedIds = settingsRepository.photoStackUnstackedIdsFlow.first(),
                        manualGroups = settingsRepository.photoStackManualGroupsFlow.first(),
                        allowLazyHash = true
                    )
                }
            }
            refreshMemories()
            refreshEmptyAlbums()
            nativeTimelineRepository.refresh()
        } catch (e: Exception) {
            Log.e("GalleryViewModel", "Refresh failed", e)
        } finally {
            val elapsed = android.os.SystemClock.elapsedRealtime() - startedAt
            val minIndicatorMs = 520L
            if (elapsed < minIndicatorMs) {
                delay(minIndicatorMs - elapsed)
            }
            _isRefreshing.value = false
            onComplete?.invoke()
        }
    }
}

private const val FAST_SYNC_DEBOUNCE_MS = 2_000L

internal fun GalleryViewModel.runFastInitialSync(force: Boolean = false) {
    if (!hasStoragePermissions(getApplication())) {
        android.util.Log.d("GalleryViewModel", "Fast sync deferred: storage permissions not yet granted")
        return
    }
    if (!force &&
        android.os.SystemClock.elapsedRealtime() - lastFastSyncCompletedAt < FAST_SYNC_DEBOUNCE_MS
    ) {
        return
    }
    if (!initialSyncInFlight.compareAndSet(false, true)) return
    _isInitialSyncRunning.value = true
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val count = database.mediaDao().getAllMediaCount()
            val imported = count == 0 || force
            if (imported) {
                android.util.Log.d("GalleryViewModel", "Room empty or forced: running initial import on IO")
                // The engine does the one-time import (no per-file EXIF reads, saves the
                // generation, queues a background date pass); a second caller just waits for it.
                MediaSyncEngine.getInstance(getApplication()).syncDelta()
            } else {
                // GalleryApplication already enqueues MediaSyncWorker for incremental catch-up.
                // Avoid running a second full sync from the UI process on every cold start.
                android.util.Log.d("GalleryViewModel", "Room populated: deferring catch-up to MediaSyncWorker")
            }
            _isInitialSyncRunning.value = false
            refreshMemories()
            // The repository loads itself on construction and Room invalidation keeps it
            // current, so an explicit refresh is only needed after an import or if the
            // initial load never started/finished.
            val needsRefresh = imported ||
                (!nativeTimelineRepository.isInitialLoaded.value && !nativeTimelineRepository.isLoading.value)
            if (needsRefresh) {
                nativeTimelineRepository.refresh()
            }
            scanPhotoSpheres()
        } catch (e: Exception) {
            android.util.Log.e("GalleryViewModel", "Fast sync failed: ${e.message}")
            _isInitialSyncRunning.value = false
        } finally {
            lastFastSyncCompletedAt = android.os.SystemClock.elapsedRealtime()
            initialSyncInFlight.set(false)
        }
    }
}

internal fun GalleryViewModel.updateAlbumsGridCellsCount(count: Int) {
    viewModelScope.launch {
        settingsRepository.updateAlbumsGridCellsCount(count)
    }
}

internal fun GalleryViewModel.setBucket(bucket: String?) {
    if (_currentBucket.value != bucket) {
        _currentBucket.value = bucket
        _albumMediaFilter.value = AlbumMediaFilter.ALL
    }
}

internal fun GalleryViewModel.startOcrIndexing() {
    viewModelScope.launch {
        val request = OneTimeWorkRequestBuilder<OcrIndexWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(getApplication()).enqueueUniqueWork("OcrIndexWorker", ExistingWorkPolicy.KEEP, request)
    }
}

internal fun GalleryViewModel.stopOcrIndexing() {
    viewModelScope.launch {
        WorkManager.getInstance(getApplication()).cancelUniqueWork("OcrIndexWorker")
    }
}

internal fun GalleryViewModel.toggleAlbumsExpandedUtilities() {
    viewModelScope.launch {
        settingsRepository.updateAlbumsExpandedUtilities(!albumsExpandedUtilities.value)
    }
}
