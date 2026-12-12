package com.inferno.gallery.ui

import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.filter
import androidx.paging.map
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.MediaUriUtils
import com.inferno.gallery.data.PhotoStack
import com.inferno.gallery.data.PhotoStackPlanner
import com.inferno.gallery.data.TrashRetentionTracker
import com.inferno.gallery.ui.utils.ImageCacheEvictor
import com.inferno.gallery.workers.MediaSyncWorker
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal suspend fun GalleryViewModel.resolveDeletionUris(
    selectedUris: Collection<String>,
    expandActiveStacks: Boolean
): List<String> = withContext(Dispatchers.IO) {
    val distinctRaw = selectedUris.distinct()
    if (distinctRaw.isEmpty() || !expandActiveStacks) return@withContext distinctRaw

    val currentIndex = _photoStackIndex.value
    if (currentIndex.isEmpty) return@withContext distinctRaw

    val uriVariants = distinctRaw.flatMap { raw ->
        val normalized = MediaUriUtils.normalizeUriString(raw)
        if (raw.startsWith("content://media/external/")) {
            listOf(raw, normalized, raw.replaceFirst("content://media/external/", "content://media/external_primary/"))
        } else {
            listOf(raw, normalized)
        }
    }.distinct()

    val entitiesByUri = uriVariants
        .chunked(500)
        .flatMap { chunk -> database.mediaDao().getMediaByUrisList(chunk) }
        .associateBy { MediaUriUtils.normalizeUriString(it.uriString) }

    val expandedStacksByRawUri = HashMap<String, PhotoStack>()
    val memberIdsToFetch = LinkedHashSet<Long>()

    for (raw in distinctRaw) {
        val normalized = MediaUriUtils.normalizeUriString(raw)
        val entity = entitiesByUri[normalized]
        if (entity?.isVideo == true) continue
        val mediaId = entity?.id ?: PhotoStackPlanner.extractMediaIdFromUri(raw)
        if (mediaId != null) {
            val stack = currentIndex.stacksByCoverId[mediaId]
            if (stack != null && stack.count > 1) {
                expandedStacksByRawUri[raw] = stack
                memberIdsToFetch.addAll(stack.memberIds)
            }
        }
    }

    if (memberIdsToFetch.isEmpty()) return@withContext distinctRaw

    val memberEntitiesById = memberIdsToFetch
        .toList()
        .chunked(500)
        .flatMap { chunk -> database.mediaDao().getMediaByIdsList(chunk) }
        .associateBy { it.id }

    val resolved = LinkedHashSet<String>(distinctRaw.size + memberIdsToFetch.size)
    for (raw in distinctRaw) {
        val stack = expandedStacksByRawUri[raw]
        if (stack != null) {
            var addedAny = false
            for (memberId in stack.memberIds) {
                val memberUri = memberEntitiesById[memberId]?.uriString
                if (memberUri != null) {
                    resolved.add(memberUri)
                    addedAny = true
                }
            }
            if (!addedAny) {
                resolved.add(raw)
            }
        } else {
            resolved.add(raw)
        }
    }

    resolved.toList()
}

internal fun GalleryViewModel.removeMediaOptimistically(uriString: String) {
    viewModelScope.launch(Dispatchers.IO) {
        val allPossibleUris = uriVariants(uriString)
        val entities = database.mediaDao().getMediaByUrisList(allPossibleUris)
        if (entities.isNotEmpty()) {
            TrashRetentionTracker.recordTrashedIfAbsent(
                getApplication(),
                entities.map { it.id }
            )
        }
        database.mediaDao().updateBucketByUrisChunked(allPossibleUris, "Trash")
        // Also remove from the detail pager list immediately
        withContext(Dispatchers.Main) {
            _detailMedia.value = _detailMedia.value.filter { it.uri.toString() !in allPossibleUris }
            if (_initialDetailItem.value?.uri?.toString() in allPossibleUris) {
                _initialDetailItem.value = null
            }
        }
    }
}

internal fun GalleryViewModel.notifyExternalMediaModifiedOrDeleted(uriString: String) {
    viewModelScope.launch(Dispatchers.IO) {
        database.mediaDao().deleteByUri(uriString)
        withContext(Dispatchers.Main) {
            _detailMedia.value = _detailMedia.value.filter { it.uri.toString() != uriString }
            if (_initialDetailItem.value?.uri?.toString() == uriString) {
                _initialDetailItem.value = null
            }
        }
        val syncRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>()
            .build()
        WorkManager.getInstance(getApplication()).enqueueUniqueWork(
            "MediaSyncWorker_Foreground",
            ExistingWorkPolicy.REPLACE,
            syncRequest
        )
    }
}

internal fun GalleryViewModel.notifyMediaItemEdited(savedUri: Uri, isOverwrite: Boolean) {
    val now = System.currentTimeMillis() / 1000
    viewModelScope.launch(Dispatchers.IO) {
        // 1. Evict all caches (Coil memory, Coil disk, MediaStore OS thumbnail)
        ImageCacheEvictor.evictMedia(getApplication(), savedUri)

        if (isOverwrite) {
            // 2. Update Room DB dateModified so timeline & paging detect modification
            database.mediaDao().updateDateModifiedByUri(savedUri.toString(), now)

            // 3. Update current detail view item so DetailScreen re-evaluates its image request
            withContext(Dispatchers.Main) {
                val uriStr = savedUri.toString()
                val currentList = _detailMedia.value
                if (currentList.isNotEmpty()) {
                    _detailMedia.value = currentList.map { item ->
                        if (item.uriString == uriStr || item.uri == savedUri) {
                            item.copy(dateModified = now)
                        } else {
                            item
                        }
                    }
                }
                _initialDetailItem.value?.let { initItem ->
                    if (initItem.uriString == uriStr || initItem.uri == savedUri) {
                        _initialDetailItem.value = initItem.copy(dateModified = now)
                    }
                }
            }
        }

        // 4. Invalidate and refresh media in background
        refreshMedia()
    }
}

internal fun GalleryViewModel.restoreMediaOptimistically(uriString: String) {
    viewModelScope.launch(Dispatchers.IO) {
        val allPossibleUris = uriVariants(uriString)
        val entities = database.mediaDao().getMediaByUrisList(allPossibleUris)
        if (entities.isNotEmpty()) {
            TrashRetentionTracker.removeTrashed(
                getApplication(),
                entities.map { it.id }
            )
        }
        val entity = entities.firstOrNull()
        val parentName = if (entity != null && entity.filePath.isNotBlank()) {
            File(entity.filePath).parentFile?.name
        } else null
        val originalBucket = if (parentName != null && !parentName.startsWith(".")) {
            parentName
        } else "Camera"
        database.mediaDao().updateBucketByUrisChunked(allPossibleUris, originalBucket)
        withContext(Dispatchers.Main) {
            _detailMedia.value = _detailMedia.value.filter { it.uri.toString() !in allPossibleUris }
            if (_initialDetailItem.value?.uri?.toString() in allPossibleUris) {
                _initialDetailItem.value = null
            }
        }
    }
}

internal fun GalleryViewModel.trashSelectedMedia(uris: List<String>) {
    if (uris.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
        val allPossibleUris = uris.flatMap {
            listOf(
                it,
                MediaUriUtils.normalizeUriString(it),
                if (it.startsWith("content://media/external/")) it.replaceFirst("content://media/external/", "content://media/external_primary/") else it
            )
        }.distinct()
        val entities = allPossibleUris.chunked(500).flatMap { database.mediaDao().getMediaByUrisList(it) }
        if (entities.isNotEmpty()) {
            TrashRetentionTracker.recordTrashedIfAbsent(
                getApplication(),
                entities.map { it.id }
            )
        }
        database.mediaDao().updateBucketByUrisChunked(allPossibleUris, "Trash")
    }
}

internal fun GalleryViewModel.deleteMediaPermanentlyOptimistically(uriString: String) {
    viewModelScope.launch(Dispatchers.IO) {
        val allPossibleUris = uriVariants(uriString)
        val entities = database.mediaDao().getMediaByUrisList(allPossibleUris)
        if (entities.isNotEmpty()) {
            TrashRetentionTracker.removeTrashed(
                getApplication(),
                entities.map { it.id }
            )
        }
        database.mediaDao().deleteByUrisChunked(allPossibleUris)
        withContext(Dispatchers.Main) {
            _detailMedia.value = _detailMedia.value.filter { it.uri.toString() !in allPossibleUris }
            if (_initialDetailItem.value?.uri?.toString() in allPossibleUris) {
                _initialDetailItem.value = null
            }
        }
    }
}

internal fun GalleryViewModel.restoreSelectedMedia(uris: List<String>) {
    if (uris.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
        val allPossibleUris = uris.flatMap {
            listOf(
                it,
                MediaUriUtils.normalizeUriString(it),
                if (it.startsWith("content://media/external/")) it.replaceFirst("content://media/external/", "content://media/external_primary/") else it
            )
        }.distinct()
        val updatesByBucket = mutableMapOf<String, MutableList<String>>()
        for (chunk in allPossibleUris.chunked(500)) {
            val entities = database.mediaDao().getMediaByUrisList(chunk)
            for (entity in entities) {
                val parentName = if (entity.filePath.isNotBlank()) {
                    File(entity.filePath).parentFile?.name
                } else null
                val originalBucket = if (parentName != null && !parentName.startsWith(".")) {
                    parentName
                } else "Camera"
                updatesByBucket.getOrPut(originalBucket) { mutableListOf() }.add(entity.uriString)
            }
        }
        database.mediaDao().restoreMediaToBuckets(updatesByBucket)
    }
}

internal fun GalleryViewModel.deleteSelectedMediaFromDb(uris: List<String>) {
    if (uris.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
        val allPossibleUris = uris.flatMap {
            listOf(
                it,
                MediaUriUtils.normalizeUriString(it),
                if (it.startsWith("content://media/external/")) it.replaceFirst("content://media/external/", "content://media/external_primary/") else it
            )
        }.distinct()
        database.mediaDao().deleteByUrisChunked(allPossibleUris)
    }
}

internal suspend fun GalleryViewModel.getAllTrashUris(): List<String> = withContext(Dispatchers.IO) {
    val qc = buildMediaConditions(bucket = BucketNames.TRASH, filterIndex = 0)
    val queryString = "SELECT cm.uriString FROM core_media cm " + buildWhereClause(qc)
    try {
        database.mediaDao().getUrisRaw(
            SimpleSQLiteQuery(queryString, qc.args.toTypedArray())
        )
    } catch (e: Exception) {
        android.util.Log.e("GalleryViewModel", "Error loading trash URIs: ${e.message}", e)
        emptyList()
    }
}
