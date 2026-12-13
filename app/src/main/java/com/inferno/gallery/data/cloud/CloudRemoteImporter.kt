package com.inferno.gallery.data.cloud

import android.content.Context
import android.net.Uri
import android.util.Log
import com.inferno.gallery.data.FilenameDateParser
import com.inferno.gallery.data.MediaSyncEngine
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.data.db.GalleryDatabase
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Handles remote cloud library discovery (`PROPFIND`), deleted-item pruning, instant skeleton
 * registration, prioritized preview fetching, and optional timeframe full-original pre-caching.
 */
internal class CloudRemoteImporter(
    private val appContext: Context,
    private val db: GalleryDatabase,
    private val settingsRepo: CloudSettingsRepository,
    private val previewGenerator: PreviewGenerator,
    private val originalCache: OriginalCacheManager,
    private val progressState: MutableStateFlow<CloudSyncProgress>,
    private val buildClient: (CloudSettings) -> WebDavClient,
    private val isOnWifiOrUnmetered: () -> Boolean,
    private val isChargingNow: () -> Boolean,
    private val ensureOriginalCached: suspend (String) -> File?,
    private val guessMimeType: (String, Boolean) -> String
) {
    companion object {
        private const val TAG = "CloudRemoteImporter"
        private val VIDEO_EXTS = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v")
    }

    /**
     * Two-phase remote library import for instant gallery responsiveness:
     *
     * Phase 1 (Fast Skeleton Pass): Walks remote cloud directories via `PROPFIND`,
     * deduplicates against local `core_media`, prunes deleted remote-only items, and immediately
     * inserts all remote items into `cloud_media` + `core_media`.
     *
     * Phase 2 (Prioritized Preview Fetch): Downloads previews newest-first using the provider's
     * server thumbnail endpoint when supported (e.g. Copyparty `?th=fw`), falling back to
     * on-device WebP generation if unavailable.
     *
     * Optional Phase 3: Pre-caches full-resolution originals within the configured timeframe window.
     */
    suspend fun importRemoteLibrary(settings: CloudSettings): Int {
        if (!settings.enabled || settings.serverUrl.isBlank()) return 0

        val startedMs = System.currentTimeMillis()
        val client = buildClient(settings)
        progressState.value = CloudSyncProgress(
            isRunning = true,
            phase = "Scanning remote ${settings.providerType.displayName} catalog…",
            isRemoteImport = true,
            lastSyncedAtMs = settingsRepo.lastSyncedAtFlow.first()
        )

        var importedCount = 0
        try {
            val discovered = mutableListOf<Pair<String, WebDavResource>>()
            val baseDir = CloudUriContract.normalizeRemotePath(settings.remoteBaseDir).trimEnd('/')
            val albumRulesList = db.cloudAlbumRuleDao().getAll()
            val overrideDirToBucket = albumRulesList
                .filter { it.syncEnabled && !it.remoteFolderOverride.isNullOrBlank() }
                .associate { rule ->
                    CloudUriContract.resolveAlbumRemoteDir(baseDir, rule.bucketName, rule.remoteFolderOverride) to rule.bucketName
                }

            val scannedRoots = LinkedHashSet<String>()
            scannedRoots.add(baseDir)
            scannedRoots.addAll(overrideDirToBucket.keys)

            val visitedDirs = HashSet<String>()
            val queue = ArrayDeque<String>()
            scannedRoots.forEach { queue.add(it) }

            while (queue.isNotEmpty()) {
                val currentDir = queue.removeFirst()
                if (!visitedDirs.add(currentDir)) continue
                val entries = client.listDirectory(currentDir)
                for (entry in entries) {
                    if (entry.isCollection) {
                        val childDir = entry.decodedPath.trimEnd('/')
                        val childLeaf = childDir.substringAfterLast('/')
                        val isTrashDir = childLeaf.equals(".Trash", ignoreCase = true) ||
                            childDir.contains("/.Trash/", ignoreCase = true)
                        if (!isTrashDir && childDir != currentDir && scannedRoots.any { childDir.startsWith(it) }) {
                            queue.add(childDir)
                        }
                    } else if (MediaSyncEngine.isMediaFile(entry.displayName)) {
                        val parentDir = CloudUriContract.normalizeRemotePath(entry.decodedPath)
                            .substringBeforeLast('/', "")
                            .ifBlank { "/" }
                        val albumName = overrideDirToBucket[parentDir]
                            ?: CloudUriContract.inferAlbumNameFromRemotePath(baseDir, entry.decodedPath)
                        discovered.add(albumName to entry)
                    }
                }
            }

            // Sort newest-first so the most recent photos are always indexed & previewed first
            val sortedDiscovered = discovered
                .distinctBy { CloudUriContract.normalizeRemotePath(it.second.decodedPath) }
                .sortedByDescending { it.second.lastModifiedEpochSec }
            settingsRepo.setRemoteTotalOnServer(sortedDiscovered.size)

            // -- Prune stale remote-only entries that were deleted on the remote server (batched) --
            val discoveredPaths = sortedDiscovered.mapTo(HashSet(sortedDiscovered.size)) {
                CloudUriContract.normalizeRemotePath(it.second.decodedPath)
            }
            val existingAllCloud = db.cloudMediaDao().getAll()
            val existingByRemotePath = HashMap<String, CloudMediaEntity>(existingAllCloud.size)
            val staleSyntheticIds = mutableListOf<Long>()
            val staleCloudIdsToDelete = mutableListOf<String>()
            val localOnlyCloudIdsToRevert = mutableListOf<String>()
            for (existing in existingAllCloud) {
                val normPath = CloudUriContract.normalizeRemotePath(existing.remotePath)
                existingByRemotePath[normPath] = existing
                val underScannedRoot = scannedRoots.any { root ->
                    normPath == root || normPath.startsWith("$root/")
                }
                if (!underScannedRoot || normPath in discoveredPaths) continue

                if (existing.localMediaId == null) {
                    // Remote-only item deleted on server -> cleanly remove ghost entry + orphan preview/cache
                    staleSyntheticIds.add(existing.syntheticMediaId)
                    staleCloudIdsToDelete.add(existing.cloudId)
                    existing.previewPath?.let { runCatching { File(it).delete() } }
                    existing.cachedOriginalPath?.let { runCatching { File(it).delete() } }
                } else if (existing.parsedSyncState == CloudSyncState.SYNCED) {
                    // Local original still exists on device -> NEVER delete local photo; mark back to LOCAL_ONLY
                    localOnlyCloudIdsToRevert.add(existing.cloudId)
                }
            }
            val prunedDeletedCount = staleCloudIdsToDelete.size
            if (staleCloudIdsToDelete.isNotEmpty()) {
                db.cloudMediaDao().deleteByCloudIdsChunked(staleCloudIdsToDelete)
            }
            if (localOnlyCloudIdsToRevert.isNotEmpty()) {
                db.cloudMediaDao().markLocalOnlyByCloudIdsChunked(localOnlyCloudIdsToRevert)
            }
            if (staleSyntheticIds.isNotEmpty()) {
                db.mediaDao().deleteByIdsChunked(staleSyntheticIds)
            }

            val localMedia = db.mediaDao().getAllMedia()
                .filter { !CloudUriContract.isSyntheticMediaId(it.id) }
            val localByKey = HashMap<String, CoreMediaEntity>(localMedia.size)
            val localByNameAndSize = HashMap<String, CoreMediaEntity>(localMedia.size)
            for (m in localMedia) {
                val lowName = m.name.lowercase()
                localByKey["${m.bucketName.lowercase()}|$lowName|${m.size}"] = m
                localByNameAndSize["$lowName|${m.size}"] = m
            }
            val validPreviewNames = previewGenerator.snapshotValidPreviewNames()

            // -- Phase 1: Instant Skeleton Registration (metadata only - no downloads yet) --
            progressState.value = progressState.value.copy(
                phase = "Found ${sortedDiscovered.size} remote items - indexing…",
                totalCount = sortedDiscovered.size,
                completedCount = 0
            )

            val pendingPreviews = mutableListOf<Triple<CloudMediaEntity, CoreMediaEntity?, WebDavResource>>()
            val cloudBatch = ArrayList<CloudMediaEntity>(sortedDiscovered.size)
            val coreBatch = ArrayList<CoreMediaEntity>(sortedDiscovered.size)
            val syntheticIdsToRemove = mutableListOf<Long>()
            val nowMs = System.currentTimeMillis()
            val nowSec = nowMs / 1000L
            val timeframeDays = settings.remoteDownloadTimeframeDays
            val cutoffSec = if (timeframeDays > 0) nowSec - (timeframeDays.toLong() * 86_400L) else 0L
            var withinTimeframeTotal = 0

            for ((albumName, res) in sortedDiscovered) {
                val remotePath = CloudUriContract.normalizeRemotePath(res.decodedPath)
                val existingCloud = existingByRemotePath[remotePath]
                val isVideo = res.displayName.substringAfterLast('.', "").lowercase() in VIDEO_EXTS
                val cloudId = existingCloud?.cloudId ?: CloudUriContract.cloudIdForRemotePath(remotePath)
                val syntheticId = CloudUriContract.syntheticMediaIdFor(cloudId)
                val lowName = res.displayName.lowercase()
                val localMatch = localByKey["${albumName.lowercase()}|$lowName|${res.contentLength}"]
                    ?: localByNameAndSize["$lowName|${res.contentLength}"]
                val parsedFilenameSec = FilenameDateParser.parseDateFromFilename(res.displayName)
                val dateSec = parsedFilenameSec
                    ?: res.lastModifiedEpochSec.takeIf { it > 0L }
                    ?: nowSec

                val resolvedBucket = localMatch?.bucketName ?: albumName
                val resolvedDateAdded = localMatch?.dateAdded ?: dateSec
                val normalizedDateSec = StorageOptimizationPolicy.normalizeToSeconds(resolvedDateAdded)
                if (timeframeDays <= 0 || normalizedDateSec >= cutoffSec) {
                    withinTimeframeTotal++
                }
                val existingPreviewValid = existingCloud?.previewPath?.let { validPreviewNames.contains(File(it).name) } == true ||
                    validPreviewNames.contains("$cloudId.webp")

                val entity = (existingCloud ?: CloudMediaEntity(
                    cloudId = cloudId,
                    localMediaId = localMatch?.id,
                    syntheticMediaId = syntheticId,
                    remotePath = remotePath,
                    bucketName = resolvedBucket,
                    fileName = res.displayName,
                    mimeType = res.contentType ?: guessMimeType(res.displayName, isVideo),
                    isVideo = isVideo,
                    sizeBytes = res.contentLength,
                    dateAdded = resolvedDateAdded,
                    dateModified = localMatch?.dateModified ?: dateSec,
                    remoteEtag = res.etag,
                    remoteSizeBytes = res.contentLength,
                    syncState = if (localMatch != null) CloudSyncState.SYNCED.name else CloudSyncState.REMOTE_ONLY.name,
                    lastSyncedAt = nowMs
                )).copy(
                    bucketName = resolvedBucket,
                    dateAdded = resolvedDateAdded,
                    localMediaId = localMatch?.id ?: existingCloud?.localMediaId,
                    syncState = if (localMatch != null) CloudSyncState.SYNCED.name else (existingCloud?.syncState ?: CloudSyncState.REMOTE_ONLY.name),
                    remoteEtag = res.etag ?: existingCloud?.remoteEtag,
                    remoteSizeBytes = res.contentLength
                )

                cloudBatch.add(entity)
                if (localMatch == null) {
                    coreBatch.add(StorageOptimizer.buildSyntheticCoreMedia(entity))
                } else {
                    syntheticIdsToRemove.add(syntheticId)
                }
                if (!existingPreviewValid) {
                    pendingPreviews.add(Triple(entity, localMatch, res))
                }
                importedCount++
            }
            settingsRepo.setRemoteWithinTimeframeCount(withinTimeframeTotal)

            if (syntheticIdsToRemove.isNotEmpty()) db.mediaDao().deleteByIdsChunked(syntheticIdsToRemove)
            if (cloudBatch.isNotEmpty()) db.cloudMediaDao().upsertAllChunked(cloudBatch)
            if (coreBatch.isNotEmpty()) db.mediaDao().insertAllChunked(coreBatch)

            // -- Phase 2: Fetch Previews (newest-first for ALL remote items when charging or battery saver off) --
            val wifiAllowedForPreviews = !settings.wifiOnly || isOnWifiOrUnmetered()
            var downloadedPreviewsCount = 0
            var downloadedPreviewBytes = 0L
            var downloadedOriginalsCount = 0
            if (pendingPreviews.isNotEmpty() && wifiAllowedForPreviews) {
                val bulkOlderAllowed = !settings.syncHeavyWorkOnChargerOnly || isChargingNow()
                val previewTargets = if (bulkOlderAllowed || timeframeDays <= 0) {
                    pendingPreviews
                } else {
                    pendingPreviews.filter {
                        StorageOptimizationPolicy.normalizeToSeconds(it.first.dateAdded) >= cutoffSec
                    }
                }
                val prioritized = previewTargets.sortedByDescending {
                    StorageOptimizationPolicy.normalizeToSeconds(it.first.dateAdded)
                }

                val doneCounter = AtomicInteger(0)
                val previewBytesTotal = AtomicLong(0L)
                val previewStartMs = System.currentTimeMillis()
                val lastUiEmitMs = AtomicLong(0L)
                val semaphore = Semaphore(settings.transferConcurrency.coerceIn(1, 4))
                val tempDir = File(appContext.cacheDir, "cloud_import_tmp").apply { mkdirs() }
                val pendingDbUpdates = java.util.Collections.synchronizedList(mutableListOf<Triple<String, String, Long>>())

                val previewScopeLabel = if (bulkOlderAllowed || timeframeDays <= 0) "all folders" else "last ${timeframeDays}d (older on charger/scroll)"
                progressState.value = progressState.value.copy(
                    phase = "Downloading previews ($previewScopeLabel · ${prioritized.size} new)…",
                    totalCount = prioritized.size,
                    completedCount = 0,
                    isRemoteImport = true,
                    estimatedRemainingSec = null
                )

                try {
                    coroutineScope {
                        prioritized.map { (entity, localMatch, res) ->
                            async(Dispatchers.IO) {
                                semaphore.withPermit {
                                    val fetchedFile = fetchOrGeneratePreviewForRemoteItem(
                                        client = client,
                                        entity = entity,
                                        localMatch = localMatch,
                                        remoteSizeBytes = res.contentLength,
                                        tempDir = tempDir,
                                        settings = settings
                                    )
                                    val fetchedBytes = fetchedFile?.length() ?: 0L
                                    if (fetchedFile != null) {
                                        pendingDbUpdates.add(Triple(entity.cloudId, fetchedFile.absolutePath, fetchedBytes))
                                        if (pendingDbUpdates.size >= 12) {
                                            val batch = synchronized(pendingDbUpdates) {
                                                val copy = pendingDbUpdates.toList()
                                                pendingDbUpdates.clear()
                                                copy
                                            }
                                            if (batch.isNotEmpty()) {
                                                db.cloudMediaDao().updatePreviewsBatch(batch)
                                            }
                                        }
                                    }
                                    val done = doneCounter.incrementAndGet()
                                    val totalPreviewBytes = previewBytesTotal.addAndGet(fetchedBytes)
                                    val emitNow = System.currentTimeMillis()
                                    val prevEmit = lastUiEmitMs.get()
                                    if (done == prioritized.size || (emitNow - prevEmit >= 200L && lastUiEmitMs.compareAndSet(prevEmit, emitNow))) {
                                        val elapsedMs = (emitNow - previewStartMs).coerceAtLeast(250L)
                                        val speed = ((totalPreviewBytes * 1000.0) / elapsedMs).toLong()
                                        val eta = CloudProgressEstimator.estimateRemainingSeconds(
                                            completedCount = done,
                                            totalCount = prioritized.size,
                                            bytesTransferred = 0L,
                                            totalBytes = 0L,
                                            elapsedMs = elapsedMs
                                        )
                                        progressState.value = progressState.value.copy(
                                            activeAlbum = entity.bucketName,
                                            currentFileName = entity.fileName,
                                            completedCount = done,
                                            bytesTransferred = totalPreviewBytes,
                                            speedBytesPerSec = speed,
                                            estimatedRemainingSec = eta,
                                            isRemoteImport = true
                                        )
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                    val remaining = synchronized(pendingDbUpdates) {
                        val copy = pendingDbUpdates.toList()
                        pendingDbUpdates.clear()
                        copy
                    }
                    if (remaining.isNotEmpty()) {
                        db.cloudMediaDao().updatePreviewsBatch(remaining)
                    }
                } finally {
                    tempDir.deleteRecursively()
                }
                downloadedPreviewsCount = doneCounter.get()
                downloadedPreviewBytes = previewBytesTotal.get()
            }

            // -- Optional Phase 3: Pre-cache full originals for timeframe if enabled --
            if (settings.downloadOriginalsForTimeframe && wifiAllowedForPreviews) {
                val maxBudgetBytes = (settings.maxOriginalCacheMb.toLong() * 1024L * 1024L * 3L) / 4L
                var currentCacheBytes = originalCache.computeCacheDirectoryBytes()
                val candidatesForOriginals = cloudBatch
                    .asSequence()
                    .filter { it.localMediaId == null && it.cachedOriginalPath.isNullOrBlank() }
                    .filter { timeframeDays <= 0 || StorageOptimizationPolicy.normalizeToSeconds(it.dateAdded) >= cutoffSec }
                    .sortedByDescending { StorageOptimizationPolicy.normalizeToSeconds(it.dateAdded) }
                    .toList()

                if (candidatesForOriginals.isNotEmpty() && currentCacheBytes < maxBudgetBytes) {
                    progressState.value = progressState.value.copy(
                        phase = "Caching originals (${candidatesForOriginals.size} in window)…",
                        totalCount = candidatesForOriginals.size,
                        completedCount = 0,
                        isRemoteImport = true
                    )
                    for ((idx, item) in candidatesForOriginals.withIndex()) {
                        if (currentCacheBytes >= maxBudgetBytes) break
                        val cached = runCatching { ensureOriginalCached(item.cloudId) }.getOrNull()
                        if (cached != null) {
                            downloadedOriginalsCount++
                            currentCacheBytes += cached.length()
                        }
                        progressState.value = progressState.value.copy(
                            completedCount = idx + 1,
                            currentFileName = item.fileName
                        )
                    }
                }
            }

            val now = System.currentTimeMillis()
            val durationMs = (now - startedMs).coerceAtLeast(1L)
            settingsRepo.setLastSyncedAt(now)
            val prunedSuffix = if (prunedDeletedCount > 0) " · removed $prunedDeletedCount deleted" else ""
            val windowSuffix = if (timeframeDays > 0) " · $withinTimeframeTotal in ${timeframeDays}d" else ""
            val finishPhase = if (!wifiAllowedForPreviews && pendingPreviews.isNotEmpty()) {
                "Cataloged $importedCount remote items$windowSuffix$prunedSuffix · Waiting for Wi-Fi for previews"
            } else {
                "Synced $importedCount remote items$windowSuffix$prunedSuffix"
            }
            settingsRepo.appendActivityLog(
                CloudSyncLogEntry(
                    timestampMs = now,
                    operation = "Remote Scan",
                    durationMs = durationMs,
                    itemsProcessed = importedCount,
                    bytesTransferred = downloadedPreviewBytes,
                    summary = buildString {
                        append("$importedCount on server ($withinTimeframeTotal in ${if (timeframeDays > 0) "${timeframeDays}d" else "all"})")
                        if (downloadedPreviewsCount > 0) append(" · $downloadedPreviewsCount previews")
                        if (downloadedOriginalsCount > 0) append(" · $downloadedOriginalsCount originals")
                        if (prunedDeletedCount > 0) append(" · $prunedDeletedCount deleted pruned")
                    },
                    onCharger = isChargingNow(),
                    onWifi = isOnWifiOrUnmetered(),
                    success = true
                )
            )
            progressState.value = CloudSyncProgress(
                isRunning = false,
                phase = finishPhase,
                completedCount = sortedDiscovered.size,
                totalCount = sortedDiscovered.size,
                lastSyncedAtMs = now
            )
            return importedCount
        } catch (e: Exception) {
            val now = System.currentTimeMillis()
            settingsRepo.appendActivityLog(
                CloudSyncLogEntry(
                    timestampMs = now,
                    operation = "Remote Scan",
                    durationMs = (now - startedMs).coerceAtLeast(1L),
                    itemsProcessed = importedCount,
                    summary = e.message ?: "Remote import failed",
                    onCharger = isChargingNow(),
                    onWifi = isOnWifiOrUnmetered(),
                    success = false
                )
            )
            progressState.value = progressState.value.copy(
                isRunning = false,
                phase = "Import failed",
                lastError = e.message ?: "Remote import failed"
            )
            return importedCount
        }
    }

    private suspend fun fetchOrGeneratePreviewForRemoteItem(
        client: WebDavClient,
        entity: CloudMediaEntity,
        localMatch: CoreMediaEntity?,
        remoteSizeBytes: Long,
        tempDir: File,
        settings: CloudSettings
    ): File? {
        val destPreview = previewGenerator.previewFileFor(entity.cloudId)
        if (destPreview.exists() && destPreview.length() >= 64L) {
            return destPreview
        }

        // 1. If local original exists on device, generate WebP preview locally (zero network)
        if (localMatch != null) {
            val generated = previewGenerator.generatePreview(
                cloudId = entity.cloudId,
                sourceUri = runCatching { Uri.parse(localMatch.uriString) }.getOrNull(),
                sourceFilePath = localMatch.filePath,
                isVideo = entity.isVideo,
                settings = settings
            )
            return generated?.file
        }

        // 2. Fast path: fetch provider-native preview (e.g. Copyparty ?th=fw) when supported
        if (settings.providerType.supportsServerPreviews && settings.useCopypartyPreviews) {
            val serverPreview = client.downloadServerPreview(
                remotePath = entity.remotePath,
                destFile = destPreview,
                originalSizeBytes = remoteSizeBytes
            )
            if (serverPreview != null && serverPreview.exists() && serverPreview.length() >= 64L) {
                return serverPreview
            }
        }

        // 3. Fallback: download original to temp file and generate WebP preview on-device
        val tmpFile = File(tempDir, "${entity.cloudId}.tmp")
        try {
            client.downloadFileResumable(entity.remotePath, tmpFile, remoteSizeBytes)
            val generated = previewGenerator.generatePreview(
                cloudId = entity.cloudId,
                sourceUri = null,
                sourceFilePath = tmpFile.absolutePath,
                isVideo = entity.isVideo,
                settings = settings
            )
            return generated?.file
        } catch (e: Exception) {
            Log.w(TAG, "Preview generation failed for ${entity.remotePath}: ${e.message}")
        } finally {
            tmpFile.delete()
        }
        return null
    }
}
