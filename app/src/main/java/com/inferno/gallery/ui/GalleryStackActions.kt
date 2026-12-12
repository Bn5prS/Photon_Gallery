package com.inferno.gallery.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.filter
import androidx.paging.map
import com.inferno.gallery.data.PhotoQualityCache
import com.inferno.gallery.data.PhotoQualityMetrics
import com.inferno.gallery.data.PhotoStack
import com.inferno.gallery.data.PhotoStackCandidate
import com.inferno.gallery.data.PhotoStackPlanner
import com.inferno.gallery.data.SimilarPhotoAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun GalleryViewModel.setPhotoStacksEnabled(enabled: Boolean) {
    viewModelScope.launch {
        settingsRepository.updatePhotoStacksEnabled(enabled)
    }
}

internal suspend fun GalleryViewModel.recomputePhotoStacks(
    manualPicks: Map<Long, Long>,
    unstackedIds: Set<Long>,
    manualGroups: List<List<Long>>,
    allowLazyHash: Boolean
) {
    try {
        val rows = database.mediaDao().getPhotoStackCandidates()
        val qualityCache = PhotoQualityCache.getInstance(getApplication())
        qualityCache.ensureLoaded()
        val candidates = rows.map { row ->
            val metrics = qualityCache.get(row.id, row.dateModified)
            PhotoStackCandidate(
                id = row.id,
                name = row.name,
                bucketName = row.bucketName,
                dateAddedSec = row.dateAdded,
                sizeBytes = row.size,
                pHash = row.pHash,
                sharpness = metrics?.sharpness ?: 0f,
                pixelCount = metrics?.pixelCount ?: 0L,
                isVideo = row.isVideo
            )
        }
        val nextIndex = PhotoStackPlanner.buildStacks(
            candidates = candidates,
            manualBestShotPicks = manualPicks,
            unstackedIds = unstackedIds,
            manualGroups = manualGroups
        )
        if (_photoStackIndex.value != nextIndex) {
            _photoStackIndex.value = nextIndex
        }

        if (unstackedIds.isEmpty()) {
            if (_restorableStackCount.value != 0) _restorableStackCount.value = 0
            if (_restorableStacksByMemberId.value.isNotEmpty()) _restorableStacksByMemberId.value = emptyMap()
        } else {
            val restorable = PhotoStackPlanner.findRestorableAutoStacks(
                candidates = candidates,
                unstackedIds = unstackedIds,
                manualGroups = manualGroups
            )
            _restorableStackCount.value = restorable.size
            val byMember = HashMap<Long, PhotoStack>()
            for (stack in restorable) {
                for (mid in stack.memberIds) {
                    if (mid in unstackedIds) {
                        byMember[mid] = stack
                    }
                }
            }
            _restorableStacksByMemberId.value = byMember
        }

        // Lightweight one-shot background hashing ONLY for unhashed burst neighbors (within 120s)
        if (allowLazyHash && photoStackBurstHashStarted.compareAndSet(false, true)) {
            val idsToHash = PhotoStackPlanner.findBurstHashCandidates(candidates, maxCount = 240)
            if (idsToHash.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        val app = getApplication<Application>()
                        val entities = database.mediaDao().getMediaByIdsList(idsToHash)
                        val updatedHashes = ArrayList<Pair<Long, Long>>(entities.size)
                        val cache = PhotoQualityCache.getInstance(app)
                        cache.ensureLoaded()
                        for (entity in entities) {
                            val sig = SimilarPhotoAnalyzer.analyze(
                                app.contentResolver,
                                Uri.parse(entity.uriString),
                                entity.filePath
                            ) ?: continue
                            updatedHashes.add(entity.id to sig.pHash)
                            cache.put(
                                entity.id,
                                PhotoQualityMetrics(
                                    dateModified = entity.dateModified,
                                    sharpness = sig.sharpness,
                                    pixelCount = sig.pixelCount
                                )
                            )
                        }
                        if (updatedHashes.isNotEmpty()) {
                            database.mediaDao().updatePHashBatch(updatedHashes)
                            cache.persist()
                            val latestEnabled = settingsRepository.photoStacksEnabledFlow.first()
                            if (latestEnabled) {
                                val latestPicks = settingsRepository.photoStackBestOverridesFlow.first()
                                val latestUnstacked = settingsRepository.photoStackUnstackedIdsFlow.first()
                                val latestManualGroups = settingsRepository.photoStackManualGroupsFlow.first()
                                recomputePhotoStacks(
                                    manualPicks = latestPicks,
                                    unstackedIds = latestUnstacked,
                                    manualGroups = latestManualGroups,
                                    allowLazyHash = false
                                )
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("GalleryViewModel", "Lazy burst pHash pass failed: ${e.message}")
                    }
                }
            }
        }
    } catch (e: Exception) {
        android.util.Log.w("GalleryViewModel", "Failed to compute photo stacks: ${e.message}")
    }
}

internal fun GalleryViewModel.setPhotoStackBestShot(stack: PhotoStack, newBestShotId: Long) {
    if (newBestShotId !in stack.memberIds) return
    viewModelScope.launch(Dispatchers.IO) {
        settingsRepository.setPhotoStackBestShot(newBestShotId, stack.memberIds)
    }
}

internal fun GalleryViewModel.unstackPhotoStack(stack: PhotoStack) {
    viewModelScope.launch(Dispatchers.IO) {
        settingsRepository.unstackPhotos(stack.memberIds)
    }
}

internal fun GalleryViewModel.removePhotoFromStack(stack: PhotoStack, mediaId: Long) {
    if (mediaId !in stack.memberIds) return
    viewModelScope.launch(Dispatchers.IO) {
        settingsRepository.removePhotoFromStack(mediaId, stack.memberIds)
    }
}

internal fun GalleryViewModel.undoUnstackPhotoStack(stack: PhotoStack) {
    viewModelScope.launch(Dispatchers.IO) {
        if (stack.isManual) {
            settingsRepository.createManualStack(
                memberIds = stack.memberIds,
                preferredBestShotId = if (stack.isManualBestPick) stack.bestShotId else null
            )
        } else {
            settingsRepository.restackPhotos(stack.memberIds)
        }
    }
}

internal fun GalleryViewModel.restackPhotoWithSimilar(mediaId: Long, onResult: (Int) -> Unit = {}) {
    viewModelScope.launch(Dispatchers.IO) {
        val targetStack = _restorableStacksByMemberId.value[mediaId]
        if (targetStack != null && targetStack.memberIds.size >= 2) {
            settingsRepository.restackPhotos(targetStack.memberIds)
            withContext(Dispatchers.Main) {
                onResult(targetStack.count)
            }
        } else {
            settingsRepository.restackPhotos(listOf(mediaId))
            withContext(Dispatchers.Main) {
                onResult(0)
            }
        }
    }
}

internal fun GalleryViewModel.restoreAllUnstackedPhotos(onResult: (Int) -> Unit = {}) {
    viewModelScope.launch(Dispatchers.IO) {
        val count = _restorableStackCount.value
        settingsRepository.clearAllUnstackedPhotos()
        withContext(Dispatchers.Main) {
            onResult(count)
        }
    }
}

internal fun GalleryViewModel.stackSelectedUris(uriStrings: List<String>, onResult: (Int) -> Unit = {}) {
    if (uriStrings.size < 2) {
        onResult(0)
        return
    }
    viewModelScope.launch(Dispatchers.IO) {
        val matchedByUri = database.mediaDao().getMediaByUrisListChunked(uriStrings)
        val matchedIds = matchedByUri.map { it.id }.toMutableSet()
        if (matchedIds.size < uriStrings.size) {
            val fallbackIds = uriStrings.mapNotNull { uri ->
                uri.substringAfterLast('/').toLongOrNull()
            }.filter { it !in matchedIds }
            if (fallbackIds.isNotEmpty()) {
                database.mediaDao().getMediaByIdsListChunked(fallbackIds).forEach { matchedIds.add(it.id) }
            }
        }
        val entities = if (matchedIds.isEmpty()) emptyList() else database.mediaDao().getMediaByIdsListChunked(matchedIds.toList())
        val eligiblePhotoIds = entities
            .filter { !it.isVideo && !it.bucketName.equals("Trash", ignoreCase = true) }
            .map { it.id }

        // Expand any selected stack cover so stacking a cover + extra photo merges cleanly into one stack
        val currentIndex = _photoStackIndex.value
        val expandedIds = LinkedHashSet<Long>()
        for (id in eligiblePhotoIds) {
            val existingStack = currentIndex.stacksByCoverId[id]
            if (existingStack != null) {
                expandedIds.addAll(existingStack.memberIds)
            } else {
                expandedIds.add(id)
            }
        }

        if (expandedIds.size < 2) {
            withContext(Dispatchers.Main) { onResult(0) }
            return@launch
        }

        settingsRepository.updatePhotoStacksEnabled(true)
        settingsRepository.createManualStack(expandedIds.toList())
        withContext(Dispatchers.Main) {
            clearSelection()
            onResult(expandedIds.size)
        }
    }
}

internal suspend fun GalleryViewModel.getStackMemberItems(memberIds: List<Long>): List<GalleryItem> = withContext(Dispatchers.IO) {
    if (memberIds.isEmpty()) return@withContext emptyList()
    val entities = database.mediaDao().getMediaByIdsListChunked(memberIds).associateBy { it.id }
    memberIds.mapNotNull { id ->
        val entity = entities[id] ?: return@mapNotNull null
        val uri = Uri.parse(entity.uriString)
        GalleryItem(
            id = entity.id.toString(),
            uri = uri,
            uriString = entity.uriString,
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
            pHash = entity.pHash,
            latitude = entity.latitude,
            longitude = entity.longitude
        )
    }
}
