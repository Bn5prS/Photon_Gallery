package com.inferno.gallery.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.viewModelScope
import androidx.paging.filter
import androidx.paging.map
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.R
import com.inferno.gallery.data.PhotoQualityCache
import com.inferno.gallery.data.PhotoQualityMetrics
import com.inferno.gallery.data.PhotoSphereHelper
import com.inferno.gallery.data.SimilarPhotoAnalyzer
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.data.db.PhotoSphereEntity
import com.inferno.gallery.utils.HashUtils
import com.inferno.gallery.workers.ReverseGeocodeWorker
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal fun GalleryViewModel.scanForDuplicates(scanLimit: Int = 500) {
    if (_duplicateScanState.value is DuplicateScanState.Scanning) return
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val app = getApplication<Application>()

            // Phase 1: Exact duplicates (same byte size -> SHA-256)
            val candidates = database.mediaDao().getMediaSharingSameSize()
            val needsHash = candidates.filter { it.fileHash == null }

            // Phase 2: Similar / Burst & Blurry photo perceptual hash + sharpness scan
            val needsPHash = database.mediaDao().getImagesNeedingPHash(limit = scanLimit)
            val totalWork = needsHash.size + needsPHash.size

            if (totalWork == 0) {
                _qualityCacheTick.value++
                _duplicateScanState.value = DuplicateScanState.Done
                return@launch
            }

            _duplicateScanState.value = DuplicateScanState.Scanning(
                0,
                totalWork,
                getApplication<Application>().getString(R.string.cleaner_stage_exact)
            )

            val updates = mutableListOf<CoreMediaEntity>()
            val saveBatchSize = 100
            var processed = 0

            for (entity in needsHash) {
                val uri = Uri.parse(entity.uriString)
                val hash = HashUtils.computeMediaHash(
                    app.contentResolver,
                    uri,
                    entity.filePath
                )
                if (hash != null && hash != entity.fileHash) {
                    updates.add(entity.copy(fileHash = hash))
                }

                if (updates.size >= saveBatchSize) {
                    database.mediaDao().insertAll(updates)
                    updates.clear()
                }

                processed++
                if (processed % 5 == 0 || processed == needsHash.size) {
                    _duplicateScanState.value = DuplicateScanState.Scanning(
                        processed,
                        totalWork,
                        getApplication<Application>().getString(R.string.cleaner_stage_exact)
                    )
                }
            }

            if (updates.isNotEmpty()) {
                database.mediaDao().insertAll(updates)
                updates.clear()
            }

            if (needsPHash.isNotEmpty()) {
                val qualityCache = PhotoQualityCache.getInstance(app)
                qualityCache.ensureLoaded()
                val pHashBatch = ArrayList<Pair<Long, Long>>(40)

                for (entity in needsPHash) {
                    val sig = SimilarPhotoAnalyzer.analyze(
                        contentResolver = app.contentResolver,
                        uri = Uri.parse(entity.uriString),
                        filePath = entity.filePath
                    )
                    if (sig != null) {
                        pHashBatch.add(entity.id to sig.pHash)
                        qualityCache.put(
                            entity.id,
                            PhotoQualityMetrics(
                                dateModified = entity.dateModified,
                                sharpness = sig.sharpness,
                                pixelCount = sig.pixelCount
                            )
                        )
                    }
                    if (pHashBatch.size >= 40) {
                        database.mediaDao().updatePHashBatch(pHashBatch)
                        pHashBatch.clear()
                        _qualityCacheTick.value++
                    }
                    processed++
                    if (processed % 8 == 0 || processed == totalWork) {
                        _duplicateScanState.value = DuplicateScanState.Scanning(
                            processed,
                            totalWork,
                            getApplication<Application>().getString(R.string.cleaner_stage_similar)
                        )
                    }
                }

                if (pHashBatch.isNotEmpty()) {
                    database.mediaDao().updatePHashBatch(pHashBatch)
                    pHashBatch.clear()
                }
                qualityCache.persist()
                _qualityCacheTick.value++
            }

            _duplicateScanState.value = DuplicateScanState.Done
        } catch (e: Exception) {
            android.util.Log.e("GalleryViewModel", "Duplicate scan failed", e)
            _duplicateScanState.value = DuplicateScanState.Done
        }
    }
}

internal fun GalleryViewModel.scanPhotoSpheres() {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val candidates = database.mediaDao().getUncheckedSphereCandidates()
            if (candidates.isEmpty()) return@launch
            val app = getApplication<Application>()
            val updates = candidates.map { candidate ->
                val isSphere = PhotoSphereHelper.isPhotoSphere(
                    context = app,
                    filePath = candidate.filePath,
                    uriString = candidate.uriString
                )
                PhotoSphereEntity(mediaId = candidate.id, isSphere = isSphere)
            }
            database.mediaDao().insertPhotoSpheres(updates)
            Log.d("GalleryViewModel", "Classified ${updates.size} photo sphere candidates")
        } catch (e: Exception) {
            Log.e("GalleryViewModel", "Failed to scan photo spheres: ${e.message}")
        }
    }
}

internal fun GalleryViewModel.scanGpsMetadata() {
    if (_gpsScanState.value is GalleryViewModel.GpsScanState.Scanning) return
    viewModelScope.launch(Dispatchers.IO) {
        _gpsScanState.value = GalleryViewModel.GpsScanState.Scanning(0, 0)
        try {
            val needsGps = database.mediaDao().getMediaNeedingGps()
            val total = needsGps.size

            if (total > 0) {
                val batchSize = 100
                var processed = 0

                for (batch in needsGps.chunked(batchSize)) {
                    val updates = batch.mapNotNull { entity ->
                        try {
                            val file = if (entity.filePath.isNotEmpty()) File(entity.filePath) else null
                            if (file != null && file.exists()) {
                                val exif = ExifInterface(entity.filePath)
                                val latLong = exif.latLong
                                if (latLong != null) {
                                    entity.copy(latitude = latLong[0], longitude = latLong[1])
                                } else null
                            } else null
                        } catch (_: Exception) { null }
                    }

                    if (updates.isNotEmpty()) {
                        database.mediaDao().insertAll(updates)
                    }

                    processed += batch.size
                    _gpsScanState.value = GalleryViewModel.GpsScanState.Scanning(processed, total)
                }
            }

            // Load geotagged results & trigger reverse geocoding to populate Places Carousel
            loadGeotaggedMedia()
            val geocodeRequest = OneTimeWorkRequestBuilder<ReverseGeocodeWorker>().build()
            WorkManager.getInstance(getApplication()).enqueueUniqueWork(
                "ReverseGeocodeWorker",
                ExistingWorkPolicy.REPLACE,
                geocodeRequest
            )
            _gpsScanState.value = GalleryViewModel.GpsScanState.Done
        } catch (e: Exception) {
            android.util.Log.e("GalleryViewModel", "GPS scan failed", e)
            _gpsScanState.value = GalleryViewModel.GpsScanState.Done
        }
    }
}

internal fun GalleryViewModel.loadGeotaggedMedia() {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val excluded = excludedFolders.value
            val entities = database.mediaDao().getGeotaggedMedia()
            _geotaggedMedia.value = entities
                .filter { !excluded.contains(it.bucketName) && it.bucketName != "Trash" }
                .map { entity ->
                    val uri = Uri.parse(entity.uriString)
                    GalleryItem(
                        id = entity.id.toString(),
                        uri = uri,
                        bucketName = entity.bucketName,
                        dateAdded = entity.dateAdded,
                        size = entity.size,
                        name = entity.name,
                        dateModified = entity.dateModified,
                        path = entity.filePath,
                        isVideo = entity.isVideo,
                        durationMs = entity.durationMs,
                        localExists = true,
                        resolvedUri = resolveFileUri(uri, entity.filePath, entity.bucketName),
                        latitude = entity.latitude,
                        longitude = entity.longitude
                    )
                }
        } catch (e: Exception) {
            Log.e("GalleryViewModel", "Failed to load geotagged media: ${e.message}")
        }
    }
}
