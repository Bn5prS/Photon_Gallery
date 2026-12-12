package com.inferno.gallery.ui

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.filter
import androidx.paging.map
import androidx.sqlite.db.SimpleSQLiteQuery
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.NativeTimelineItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal fun GalleryViewModel.seedDetailFromTimelineCache(
    targetId: String,
    bucketName: String?,
    queryKey: GalleryStateBase.DetailQueryKey
): Boolean {
    val snapshot = nativeTimelineRepository.timelineSnapshot.value
    val snapshotExact = snapshot.isLoaded &&
        snapshot.bucket == bucketName &&
        nativeTimelineRepository.currentBucket.value == bucketName &&
        nativeTimelineRepository.filterIndex.value == queryKey.filterIndex &&
        nativeTimelineRepository.sortOrder.value == queryKey.order &&
        nativeTimelineRepository.albumMediaFilter.value == queryKey.albumMediaFilter &&
        nativeTimelineRepository.excludedFolders.value == queryKey.excluded &&
        nativeTimelineRepository.excludedPathRules.value == queryKey.excludedPaths

    val timelineSource = when {
        snapshotExact -> snapshot.items
        else -> nativeTimelineRepository.getCachedItems(bucketName)
    }
    if (timelineSource.isEmpty()) return false

    val seeded = ArrayList<GalleryItem>(timelineSource.size)
    var containsTarget = false
    for (entry in timelineSource) {
        if (entry is NativeTimelineItem.Media) {
            val item = GalleryItem(
                id = entry.id,
                uri = entry.uri,
                bucketName = entry.bucketName,
                dateAdded = entry.dateAdded,
                size = entry.size,
                name = entry.path.substringAfterLast('/').ifEmpty { entry.id },
                dateModified = entry.dateModified,
                path = entry.path,
                isVideo = entry.isVideo,
                durationMs = entry.durationMs,
                localExists = true,
                resolvedUri = entry.uri,
                uriString = entry.uriString.ifEmpty { entry.uri.toString() }
            )
            if (item.id == targetId || item.uri.toString() == targetId) {
                containsTarget = true
            }
            seeded.add(item)
        }
    }
    if (!containsTarget || seeded.isEmpty()) return false

    _detailMedia.value = seeded
    if (snapshotExact) {
        currentDetailQueryKey = queryKey
    }
    return true
}

internal fun GalleryViewModel.setInitialDetailItem(item: GalleryItem, bucketName: String? = null) {
    _initialDetailItem.value = item

    val queryKey = GalleryStateBase.DetailQueryKey(
        bucket = bucketName,
        filterIndex = selectedFilterIndex.value,
        order = sortOrder.value,
        albumMediaFilter = albumMediaFilter.value,
        excluded = excludedFolders.value,
        excludedPaths = excludedPathRules.value
    )
    val isSameQuery = currentDetailQueryKey == queryKey

    if (isSameQuery && _detailMedia.value.any { it.id == item.id || it.uri.toString() == item.id }) {
        return
    }

    when (bucketName) {
        BucketNames.SEARCH_TEXT -> {
            if (_ftsSearchResults.value.isNotEmpty()) {
                _detailMedia.value = _ftsSearchResults.value
                currentDetailQueryKey = queryKey
                return
            }
        }

        BucketNames.SEARCH_SMART -> {
            if (_smartSearchResults.value.isNotEmpty()) {
                _detailMedia.value = _smartSearchResults.value
                currentDetailQueryKey = queryKey
                return
            }
        }

        BucketNames.FAVORITES -> {
            if (favoriteMedia.value.isNotEmpty()) {
                _detailMedia.value = favoriteMedia.value
                currentDetailQueryKey = queryKey
                return
            }
        }

        "geotagged" -> {
            if (_geotaggedMedia.value.isNotEmpty()) {
                _detailMedia.value = _geotaggedMedia.value
                currentDetailQueryKey = queryKey
                return
            }
        }
    }

    val seededFromTimeline = seedDetailFromTimelineCache(item.id, bucketName, queryKey)
    if (seededFromTimeline && currentDetailQueryKey == queryKey) {
        return
    }
    if (!seededFromTimeline) {
        _detailMedia.value = emptyList()
    }
    loadDetailMedia(item.id, bucketName)
}

internal fun GalleryViewModel.loadDetailMedia(mediaId: String? = null, bucketName: String? = null) {
    val filterIndex = selectedFilterIndex.value
    val order = sortOrder.value
    val albumFilter = albumMediaFilter.value
    val excluded = excludedFolders.value
    val excludedPaths = excludedPathRules.value
    val queryKey = GalleryStateBase.DetailQueryKey(
        bucket = bucketName,
        filterIndex = filterIndex,
        order = order,
        albumMediaFilter = albumFilter,
        excluded = excluded,
        excludedPaths = excludedPaths
    )
    val isSameQuery = currentDetailQueryKey == queryKey

    if (isSameQuery && _detailMedia.value.isNotEmpty() && (mediaId == null || _detailMedia.value.any { it.id == mediaId || it.uri.toString() == mediaId })) {
        return
    }
    if (loadDetailJob?.isActive == true && inFlightDetailQueryKey == queryKey && (mediaId == null || inFlightDetailMediaId == mediaId)) {
        return
    }

    inFlightDetailQueryKey = queryKey
    inFlightDetailMediaId = mediaId
    loadDetailJob?.cancel()
    loadDetailJob = viewModelScope.launch(Dispatchers.IO) {
        if (bucketName == "External") {
            val parsedUri = runCatching { Uri.parse(mediaId) }.getOrNull()
            if (parsedUri != null && (parsedUri.scheme == "content" || parsedUri.scheme == "file")) {
                _detailMedia.value = listOf(createExternalGalleryItem(mediaId ?: parsedUri.toString(), parsedUri))
                currentDetailQueryKey = queryKey
                return@launch
            }
        }
        if (bucketName == BucketNames.SEARCH_TEXT) {
            _detailMedia.value = _ftsSearchResults.value
            currentDetailQueryKey = queryKey
            return@launch
        }
        if (bucketName == BucketNames.SEARCH_SMART) {
            _detailMedia.value = _smartSearchResults.value
            currentDetailQueryKey = queryKey
            return@launch
        }
        if (bucketName == BucketNames.FAVORITES) {
            _detailMedia.value = favoriteMedia.value
            currentDetailQueryKey = queryKey
            return@launch
        }
        if (bucketName == "geotagged") {
            val excluded = excludedFolders.value.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            val excludedClauses = StringBuilder()
            val queryArgs = mutableListOf<Any>()
            for (chunk in excluded.chunked(400)) {
                val placeholders = chunk.joinToString(",") { "?" }
                excludedClauses.append(" AND cm.bucketName NOT IN ($placeholders)")
                queryArgs.addAll(chunk)
            }
            val queryString = "SELECT cm.* FROM core_media cm WHERE cm.latitude IS NOT NULL AND cm.longitude IS NOT NULL AND cm.bucketName != 'Trash' AND cm.uriString NOT IN (SELECT originalUri FROM vault_media) AND cm.filePath NOT IN (SELECT originalPath FROM vault_media)$excludedClauses ORDER BY cm.dateAdded DESC"
            val query = SimpleSQLiteQuery(queryString, queryArgs.toTypedArray())
            val entities = try {
                database.mediaDao().getMediaRaw(query)
            } catch (e: Exception) {
                emptyList()
            }
            val items = entities.map { entity ->
                val uri = Uri.parse(entity.uriString)
                val (exists, resolved) = resolveItemFields(uri, entity.filePath, entity.bucketName)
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
                    localExists = exists,
                    resolvedUri = resolved,
                    latitude = entity.latitude,
                    longitude = entity.longitude
                )
            }

            _detailMedia.value = items
            currentDetailQueryKey = queryKey
            return@launch
        }

        if (bucketName?.startsWith("person:") == true) {
            val personId = bucketName.removePrefix("person:").toLongOrNull()
            if (personId != null) {
                val entities = database.faceDao().getMediaForPerson(personId)
                val items = entities.map { entity ->
                    val uri = Uri.parse(entity.uriString)
                    val (exists, resolved) = resolveItemFields(uri, entity.filePath, entity.bucketName)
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
                        localExists = exists,
                        resolvedUri = resolved,
                        latitude = entity.latitude,
                        longitude = entity.longitude
                    )
                }
                _detailMedia.value = items
                currentDetailQueryKey = queryKey
                return@launch
            }
        }

        // Build the SQLite query for the bucket
        val smartIds = smartSearchResults.value.map { it.id }
        val ftsIds = ftsSearchResults.value.map { it.id }
        val qc = buildMediaConditions(
            bucket = bucketName,
            filterIndex = filterIndex,
            excluded = excluded,
            favIds = favoriteIds.value,
            ftsIds = ftsIds,
            smartIds = smartIds,
            albumMediaFilter = albumFilter
        )
        val queryString = "SELECT cm.* FROM core_media cm " +
            buildWhereClause(qc) + buildOrderClause(order, bucketName, smartIds)

        val query = SimpleSQLiteQuery(queryString, qc.args.toTypedArray())
        val entities = try {
            database.mediaDao().getMediaRaw(query)
        } catch (e: Exception) {
            emptyList()
        }
        val items = entities.map { entity ->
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
                resolvedUri = uri
            )
        }

        val finalItems = items

        val containsTarget = if (mediaId != null) finalItems.any { it.id == mediaId || it.uri.toString() == mediaId } else true
        if (finalItems.isNotEmpty() && containsTarget) {
            _detailMedia.value = finalItems
            currentDetailQueryKey = queryKey
        } else if (mediaId != null) {
            // Fetch the clicked item as a fallback
            val idLong = mediaId.toLongOrNull()
            val entity = idLong?.let { database.mediaDao().getMediaById(it) }
                ?: database.mediaDao().getMediaByUri(mediaId)
            if (entity != null) {
                val uri = Uri.parse(entity.uriString)
                val (exists, resolved) = resolveItemFields(uri, entity.filePath, entity.bucketName)
                val fallbackItem = GalleryItem(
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
                    localExists = exists,
                    resolvedUri = resolved
                )
                _detailMedia.value = listOf(fallbackItem)
            } else {
                val parsedUri = runCatching { Uri.parse(mediaId) }.getOrNull()
                if (parsedUri != null && (parsedUri.scheme == "content" || parsedUri.scheme == "file")) {
                    _detailMedia.value = listOf(createExternalGalleryItem(mediaId, parsedUri))
                } else {
                    _detailMedia.value = emptyList()
                }
            }
        } else if (finalItems.isNotEmpty()) {
            _detailMedia.value = finalItems
            currentDetailQueryKey = queryKey
        }
    }
}

internal fun GalleryViewModel.recordMediaView(mediaId: String) {
    // No-op for local-first gallery
}
