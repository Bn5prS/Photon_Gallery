package com.inferno.gallery.data.cloud

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.data.MediaSyncEngine
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.data.db.DatabaseProvider
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Central orchestrator for offline-first Copyparty cloud sync, remote library import,
 * on-demand original downloads, preview regeneration, pinning, and storage stats.
 *
 * Entirely modular and optional: when `CloudSettings.enabled == false`, no background
 * network activity or local optimization runs.
 */
class CloudSyncManager private constructor(private val appContext: Context) {

    companion object {
        private const val TAG = "CloudSyncManager"
        const val UNIQUE_ONE_TIME_SYNC = "PhotonCloudSyncImmediate"
        const val UNIQUE_PERIODIC_SYNC = "PhotonCloudSyncPeriodic"

        private val VIDEO_EXTS = setOf("mp4", "mkv", "mov", "webm", "3gp", "ts", "avi", "flv", "m4v")

        @Volatile
        private var INSTANCE: CloudSyncManager? = null

        fun getInstance(context: Context): CloudSyncManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CloudSyncManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val db get() = DatabaseProvider.getDatabase(appContext)
    private val settingsRepo get() = CloudSettingsRepository.getInstance(appContext)
    private val localSettingsRepo get() = SettingsRepository.getInstance(appContext)
    private val credentialStore get() = CloudCredentialStore.getInstance(appContext)
    private val previewGenerator by lazy { PreviewGenerator(appContext) }
    private val originalCache get() = OriginalCacheManager.getInstance(appContext)
    private val storageOptimizer by lazy { StorageOptimizer(appContext) }

    private val syncMutex = Mutex()
    private val _progress = MutableStateFlow(CloudSyncProgress())
    val progress: StateFlow<CloudSyncProgress> = _progress.asStateFlow()

    /**
     * Reactive map of `activeMediaId -> CloudBadgeState` for subtle UI indicators in grids & detail viewer.
     */
    fun observeBadgeMap(): Flow<Map<Long, CloudBadgeState>> {
        return db.cloudMediaDao().observeAll().map { entities ->
            val map = HashMap<Long, CloudBadgeState>(entities.size)
            for (entity in entities) {
                val badge = entity.toBadgeState()
                map[entity.activeMediaId] = badge
                entity.localMediaId?.let { map[it] = badge }
                map[entity.syntheticMediaId] = badge
            }
            map
        }
    }

    fun buildClient(settings: CloudSettings): WebDavClient {
        return WebDavClient(
            baseUrl = settings.serverUrl,
            credentials = credentialStore.loadCredentials(),
            allowSelfSignedCerts = settings.allowSelfSignedCerts
        )
    }

    suspend fun testConnection(): ConnectionTestResult {
        val settings = settingsRepo.getSettings()
        return buildClient(settings).testConnection(settings.remoteBaseDir)
    }

    fun isOnWifiOrUnmetered(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
    }

    fun isChargingNow(): Boolean {
        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return false
        val status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    /**
     * Checks live device conditions (Wi-Fi, charging, minimum battery level) before starting sync.
     * Note: `wifiOnly` is ALWAYS enforced unless `allowCellular == true`, so mobile data is never used unexpectedly.
     */
    fun checkConstraintsSatisfied(
        settings: CloudSettings,
        ignorePowerConstraints: Boolean = false,
        allowCellular: Boolean = false
    ): String? {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return "No internet connection"
        }
        if (settings.wifiOnly && !allowCellular && !isOnWifiOrUnmetered()) {
            return "Waiting for Wi-Fi (Wi-Fi only enabled)"
        }
        if (ignorePowerConstraints) return null

        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (batteryIntent != null) {
            val status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            if ((settings.requireCharging || settings.syncHeavyWorkOnChargerOnly) && !isCharging) {
                return "Waiting for charger (battery saver)"
            }
            val level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val pct = if (level >= 0) (level * 100) / scale else 100
            if (pct < settings.minBatteryPercent && !isCharging) {
                return "Battery below ${settings.minBatteryPercent}%"
            }
        }
        return null
    }

    /**
     * Schedules or cancels periodic background cloud synchronization according to [CloudSettings].
     */
    suspend fun refreshScheduling() {
        val settings = settingsRepo.getSettings()
        val wm = WorkManager.getInstance(appContext)
        if (!settings.enabled || !settings.autoSyncEnabled || settings.serverUrl.isBlank()) {
            wm.cancelUniqueWork(UNIQUE_PERIODIC_SYNC)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (settings.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresCharging(settings.requireCharging || settings.syncHeavyWorkOnChargerOnly)
            .setRequiresBatteryNotLow(settings.minBatteryPercent >= 15)
            .build()

        val request = PeriodicWorkRequestBuilder<CloudSyncWorker>(2, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()

        wm.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_SYNC,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun triggerImmediateSync(manual: Boolean = true, includeRemoteImport: Boolean = false) {
        val workBuilder = OneTimeWorkRequestBuilder<CloudSyncWorker>()
            .setInputData(
                androidx.work.workDataOf(
                    CloudSyncWorker.KEY_MANUAL to manual,
                    CloudSyncWorker.KEY_INCLUDE_REMOTE_IMPORT to includeRemoteImport
                )
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
        // If automatic/setup sync, attach UNMETERED constraint when wifiOnly is on so WorkManager
        // wakes up automatically the moment the device connects to Wi-Fi!
        val wifiOnlySync = runCatching {
            kotlinx.coroutines.runBlocking { settingsRepo.getSettings().wifiOnly }
        }.getOrDefault(true)
        if (wifiOnlySync) {
            workBuilder.setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build()
            )
        }
        WorkManager.getInstance(appContext)
            .enqueueUniqueWork(UNIQUE_ONE_TIME_SYNC, ExistingWorkPolicy.REPLACE, workBuilder.build())
    }

    /**
     * Convenience entry point called right after enabling Cloud Sync (in Onboarding or Settings):
     * immediately indexes remote skeletons + syncs the chosen timeframe first (respecting Wi-Fi only).
     */
    fun triggerInitialSetupSync() {
        triggerImmediateSync(manual = false, includeRemoteImport = true)
    }

    fun cancelActiveSync() {
        WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_ONE_TIME_SYNC)
        _progress.value = _progress.value.copy(isRunning = false, phase = "Cancelled")
    }

    /**
     * Main synchronization pass:
     * 1. Resets any transfers interrupted by an earlier app restart.
     * 2. Discovers eligible local media, deduplicating against existing `cloud_media`.
     * 3. Generates persistent local WebP previews and uploads uncompressed originals concurrently.
     * 4. Downloads pinned remote items into the protected original cache.
     * 5. Optionally runs auto-storage-optimization if enabled.
     */
    suspend fun runFullSync(manual: Boolean = false): Boolean = syncMutex.withLock {
        val settings = settingsRepo.getSettings()
        if (!settings.enabled || settings.serverUrl.isBlank()) {
            _progress.value = _progress.value.copy(isRunning = false, phase = "")
            return@withLock false
        }

        val constraintBlocker = checkConstraintsSatisfied(
            settings = settings,
            ignorePowerConstraints = manual,
            allowCellular = false
        )
        if (constraintBlocker != null) {
            _progress.value = _progress.value.copy(
                isRunning = false,
                phase = constraintBlocker,
                lastError = null
            )
            return@withLock false
        }

        val client = buildClient(settings)
        val startedMs = System.currentTimeMillis()
        _progress.value = CloudSyncProgress(
            isRunning = true,
            phase = "Scanning local library…",
            lastSyncedAtMs = settingsRepo.lastSyncedAtFlow.first()
        )

        try {
            // Resume any transfers left IN_PROGRESS across app restarts
            db.cloudTransferDao().resetInterruptedTransfers()

            val excludedFolders = localSettingsRepo.excludedFoldersFlow.first()
            val albumRules = db.cloudAlbumRuleDao().getAll().associateBy { it.bucketName }
            val localMedia = db.mediaDao().getAllMedia()
                .filter { !CloudUriContract.isSyntheticMediaId(it.id) && !CloudUriContract.isCloudUri(it.uriString) }
                .filter { it.bucketName != "Trash" && it.bucketName !in excludedFolders }
                .filter { entity ->
                    val rule = albumRules[entity.bucketName]
                    when {
                        rule != null -> rule.syncEnabled
                        settings.selectedAlbums.isNotEmpty() -> entity.bucketName in settings.selectedAlbums
                        else -> true
                    }
                }
                .sortedByDescending { it.dateAdded } // Recent-first: last 30 days upload immediately before older archive

            // Build in-memory indices once (eliminates O(4*N) N+1 SQLite queries per local photo!)
            val existingCloudAll = db.cloudMediaDao().getAll()
            val byLocalId = HashMap<Long, CloudMediaEntity>(existingCloudAll.size)
            val bySyntheticId = HashMap<Long, CloudMediaEntity>(existingCloudAll.size)
            val bySha256 = HashMap<String, CloudMediaEntity>(existingCloudAll.size)
            val byRemotePath = HashMap<String, CloudMediaEntity>(existingCloudAll.size)
            val byBucketNameSize = HashMap<String, CloudMediaEntity>(existingCloudAll.size)
            for (c in existingCloudAll) {
                c.localMediaId?.let { byLocalId[it] = c }
                bySyntheticId[c.syntheticMediaId] = c
                c.sha256?.takeIf { it.isNotBlank() }?.let { bySha256[it] = c }
                byRemotePath[CloudUriContract.normalizeRemotePath(c.remotePath)] = c
                byBucketNameSize["${c.bucketName.lowercase()}|${c.fileName.lowercase()}|${c.sizeBytes}"] = c
            }
            val validPreviewNames = previewGenerator.snapshotValidPreviewNames()
            val allowHeavyLocalPreviewWork = manual || !settings.syncHeavyWorkOnChargerOnly || isChargingNow()

            val toUpload = mutableListOf<Pair<CoreMediaEntity, CloudMediaEntity>>()
            val newCloudRecords = mutableListOf<CloudMediaEntity>()
            val syntheticDuplicatesToRemove = mutableListOf<Long>()

            for (local in localMedia) {
                val albumRule = albumRules[local.bucketName]
                val expectedRemotePath = buildRemotePath(
                    settings.remoteBaseDir,
                    local.bucketName,
                    local.name,
                    albumRule?.remoteFolderOverride
                )
                val existing = byLocalId[local.id]
                    ?: bySyntheticId[local.id]
                    ?: local.fileHash?.takeIf { it.isNotBlank() }?.let { bySha256[it] }
                    ?: byRemotePath[expectedRemotePath]
                    ?: byBucketNameSize["${local.bucketName.lowercase()}|${local.name.lowercase()}|${local.size}"]

                if (existing != null) {
                    // Relink local media if it was previously remote-only or missing localMediaId
                    if (existing.localMediaId != local.id) {
                        db.cloudMediaDao().relinkLocalMedia(existing.cloudId, local.id)
                        syntheticDuplicatesToRemove.add(existing.syntheticMediaId)
                    }
                    // Ensure persistent preview exists even for already-synced items (defer heavy encoding to charger if configured)
                    val hasPreview = existing.previewPath?.let { validPreviewNames.contains(File(it).name) } == true ||
                        validPreviewNames.contains("${existing.cloudId}.webp")
                    if (!hasPreview && allowHeavyLocalPreviewWork) {
                        val preview = previewGenerator.generatePreview(
                            cloudId = existing.cloudId,
                            sourceUri = runCatching { Uri.parse(local.uriString) }.getOrNull(),
                            sourceFilePath = local.filePath,
                            isVideo = local.isVideo,
                            settings = settings
                        )
                        if (preview != null) {
                            db.cloudMediaDao().updatePreview(existing.cloudId, preview.file.absolutePath, preview.sizeBytes)
                        }
                    }
                    val state = existing.parsedSyncState
                    if (state == CloudSyncState.LOCAL_ONLY || (state == CloudSyncState.ERROR && settings.autoRetryEnabled)) {
                        toUpload.add(local to existing)
                    }
                } else {
                    val cloudId = CloudUriContract.cloudIdForRemotePath(expectedRemotePath)
                    val isAlbumPinned = albumRule?.isPinnedOffline == true
                    val record = CloudMediaEntity(
                        cloudId = cloudId,
                        localMediaId = local.id,
                        syntheticMediaId = CloudUriContract.syntheticMediaIdFor(cloudId),
                        remotePath = expectedRemotePath,
                        bucketName = local.bucketName,
                        fileName = local.name,
                        mimeType = local.mimeType ?: guessMimeType(local.name, local.isVideo),
                        isVideo = local.isVideo,
                        durationMs = local.durationMs,
                        sizeBytes = local.size,
                        dateAdded = local.dateAdded,
                        dateModified = local.dateModified,
                        sha256 = local.fileHash,
                        syncState = CloudSyncState.LOCAL_ONLY.name,
                        isPinned = isAlbumPinned,
                        latitude = local.latitude,
                        longitude = local.longitude
                    )
                    newCloudRecords.add(record)
                    byRemotePath[expectedRemotePath] = record
                    toUpload.add(local to record)
                }
            }
            if (syntheticDuplicatesToRemove.isNotEmpty()) {
                db.mediaDao().deleteByIdsChunked(syntheticDuplicatesToRemove)
            }
            if (newCloudRecords.isNotEmpty()) {
                db.cloudMediaDao().upsertAllChunked(newCloudRecords)
            }

            val totalBytes = toUpload.sumOf { it.first.size.coerceAtLeast(0L) }
            val completedCount = AtomicInteger(0)
            val transferredBytes = AtomicLong(0L)
            val transferStartMs = System.currentTimeMillis()
            val lastUiEmitMs = AtomicLong(0L)
            val semaphore = Semaphore(settings.transferConcurrency.coerceIn(1, 4))

            _progress.value = _progress.value.copy(
                phase = if (toUpload.isEmpty()) "Checking pinned items…" else "Uploading originals (last ${settings.initialSyncRecentDays}d first)…",
                totalCount = toUpload.size,
                totalBytes = totalBytes,
                isRemoteImport = false
            )

            coroutineScope {
                toUpload.map { (local, record) ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            uploadSingleItem(
                                client = client,
                                local = local,
                                record = record,
                                settings = settings,
                                onBytesDelta = { delta ->
                                    val doneBytes = transferredBytes.addAndGet(delta)
                                    val nowMs = System.currentTimeMillis()
                                    val prevEmit = lastUiEmitMs.get()
                                    if (nowMs - prevEmit >= 200L && lastUiEmitMs.compareAndSet(prevEmit, nowMs)) {
                                        val elapsedMs = (nowMs - transferStartMs).coerceAtLeast(250L)
                                        val speed = ((doneBytes * 1000.0) / elapsedMs).toLong()
                                        val eta = CloudProgressEstimator.estimateRemainingSeconds(
                                            completedCount = completedCount.get(),
                                            totalCount = toUpload.size,
                                            bytesTransferred = doneBytes,
                                            totalBytes = totalBytes,
                                            elapsedMs = elapsedMs
                                        )
                                        _progress.value = _progress.value.copy(
                                            activeAlbum = local.bucketName,
                                            currentFileName = local.name,
                                            bytesTransferred = doneBytes,
                                            speedBytesPerSec = speed,
                                            estimatedRemainingSec = eta
                                        )
                                    }
                                }
                            )
                            val done = completedCount.incrementAndGet()
                            val elapsedMs = (System.currentTimeMillis() - transferStartMs).coerceAtLeast(250L)
                            val eta = CloudProgressEstimator.estimateRemainingSeconds(
                                completedCount = done,
                                totalCount = toUpload.size,
                                bytesTransferred = transferredBytes.get(),
                                totalBytes = totalBytes,
                                elapsedMs = elapsedMs
                            )
                            _progress.value = _progress.value.copy(
                                completedCount = done,
                                estimatedRemainingSec = eta
                            )
                        }
                    }
                }.awaitAll()
            }

            // Ensure pinned remote-only items are downloaded to protected cache
            val pinnedRemote = db.cloudMediaDao().getPinnedItems()
                .filter { it.localMediaId == null && (it.cachedOriginalPath.isNullOrBlank() || !File(it.cachedOriginalPath).exists()) }
            if (pinnedRemote.isNotEmpty()) {
                _progress.value = _progress.value.copy(phase = "Downloading pinned offline items…")
                for (pinned in pinnedRemote) {
                    runCatching { ensureOriginalCached(pinned.cloudId) }
                }
            }

            // Optional automatic storage optimization (deferred to charger when syncHeavyWorkOnChargerOnly is enabled)
            var reclaimedDuringSync = 0
            if (settings.autoOptimizeStorage && allowHeavyLocalPreviewWork) {
                _progress.value = _progress.value.copy(phase = "Checking storage optimization…")
                val optRes = storageOptimizer.optimizeStorage(manualCleanup = false)
                reclaimedDuringSync = optRes.reclaimedCount
            }

            db.cloudTransferDao().pruneFinished()
            val finishedAt = System.currentTimeMillis()
            val durationMs = (finishedAt - startedMs).coerceAtLeast(1L)
            settingsRepo.setLastSyncedAt(finishedAt)
            settingsRepo.appendActivityLog(
                CloudSyncLogEntry(
                    timestampMs = finishedAt,
                    operation = if (manual) "Manual Sync" else "Background Sync",
                    durationMs = durationMs,
                    itemsProcessed = completedCount.get(),
                    bytesTransferred = transferredBytes.get(),
                    summary = buildString {
                        append("Uploaded ${completedCount.get()}/${toUpload.size}")
                        if (pinnedRemote.isNotEmpty()) append(" · ${pinnedRemote.size} pinned")
                        if (reclaimedDuringSync > 0) append(" · freed $reclaimedDuringSync")
                    },
                    onCharger = isChargingNow(),
                    onWifi = isOnWifiOrUnmetered(),
                    success = true
                )
            )
            _progress.value = CloudSyncProgress(
                isRunning = false,
                phase = "Up to date",
                completedCount = completedCount.get(),
                totalCount = toUpload.size,
                bytesTransferred = transferredBytes.get(),
                totalBytes = totalBytes,
                speedBytesPerSec = 0L,
                lastError = null,
                lastSyncedAtMs = finishedAt
            )
            Log.d(TAG, "Cloud sync finished in $durationMs ms (${toUpload.size} uploads)")
            true
        } catch (e: CancellationException) {
            _progress.value = _progress.value.copy(isRunning = false, phase = "Cancelled")
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cloud sync error: ${e.message}", e)
            _progress.value = _progress.value.copy(
                isRunning = false,
                phase = "Sync error",
                lastError = e.message ?: "Unknown sync error"
            )
            false
        }
    }

    private suspend fun uploadSingleItem(
        client: WebDavClient,
        local: CoreMediaEntity,
        record: CloudMediaEntity,
        settings: CloudSettings,
        onBytesDelta: (Long) -> Unit
    ) {
        val transferId = db.cloudTransferDao().insert(
            CloudTransferEntity(
                cloudId = record.cloudId,
                transferType = CloudTransferType.UPLOAD.name,
                localPath = local.filePath.ifBlank { local.uriString },
                remotePath = record.remotePath,
                totalBytes = local.size,
                status = CloudTransferStatus.IN_PROGRESS.name
            )
        )

        db.cloudMediaDao().updateSyncStatus(
            cloudId = record.cloudId,
            syncState = CloudSyncState.UPLOADING.name,
            remoteEtag = null,
            remoteSizeBytes = null,
            sha256 = null,
            lastSyncedAt = record.lastSyncedAt,
            retryCount = record.retryCount,
            lastError = null
        )

        try {
            val uri = runCatching { Uri.parse(local.uriString) }.getOrNull()
            // 1. Generate persistent local WebP preview first (stored in filesDir/cloud_previews/)
            if (!previewGenerator.verifyPreviewValid(record.previewPath)) {
                val preview = previewGenerator.generatePreview(
                    cloudId = record.cloudId,
                    sourceUri = uri,
                    sourceFilePath = local.filePath,
                    isVideo = local.isVideo,
                    settings = settings
                )
                if (preview != null) {
                    db.cloudMediaDao().updatePreview(record.cloudId, preview.file.absolutePath, preview.sizeBytes)
                }
            }

            // 2. Stream uncompressed original to Copyparty WebDAV (computing SHA-256 in a single pass!) + verify via HEAD
            var lastReported = 0L
            val result = client.uploadStream(
                openInputStream = { openLocalOriginalStream(local.filePath, uri) },
                totalBytes = local.size,
                remotePath = record.remotePath,
                mimeType = record.mimeType ?: guessMimeType(local.name, local.isVideo),
                onProgress = { sent, _ ->
                    val delta = (sent - lastReported).coerceAtLeast(0L)
                    lastReported = sent
                    if (delta > 0L) onBytesDelta(delta)
                }
            )
            val sha256 = record.sha256 ?: result.computedSha256 ?: local.fileHash
            if (sha256 != null && local.fileHash == null) {
                db.mediaDao().updateFileHash(local.id, sha256)
            }

            val now = System.currentTimeMillis()
            db.cloudMediaDao().updateSyncStatus(
                cloudId = record.cloudId,
                syncState = CloudSyncState.SYNCED.name,
                remoteEtag = result.remoteEtag,
                remoteSizeBytes = result.remoteSizeBytes,
                sha256 = sha256,
                lastSyncedAt = now,
                retryCount = 0,
                lastError = null
            )
            db.cloudTransferDao().updateProgress(
                id = transferId,
                status = CloudTransferStatus.COMPLETED.name,
                bytesTransferred = local.size,
                totalBytes = local.size,
                updatedAt = now,
                errorMessage = null,
                retryCount = 0,
                nextRetryAt = 0L
            )
        } catch (e: CancellationException) {
            db.cloudTransferDao().updateProgress(
                id = transferId,
                status = CloudTransferStatus.PENDING.name,
                bytesTransferred = 0L,
                totalBytes = local.size,
                updatedAt = System.currentTimeMillis(),
                errorMessage = "Paused",
                retryCount = record.retryCount,
                nextRetryAt = 0L
            )
            throw e
        } catch (e: Exception) {
            val nextRetry = record.retryCount + 1
            val backoffMs = (30_000L * (1L shl nextRetry.coerceAtMost(6)))
            val now = System.currentTimeMillis()
            db.cloudMediaDao().updateSyncStatus(
                cloudId = record.cloudId,
                syncState = CloudSyncState.ERROR.name,
                remoteEtag = null,
                remoteSizeBytes = null,
                sha256 = null,
                lastSyncedAt = record.lastSyncedAt,
                retryCount = nextRetry,
                lastError = e.message ?: "Upload failed"
            )
            db.cloudTransferDao().updateProgress(
                id = transferId,
                status = CloudTransferStatus.FAILED.name,
                bytesTransferred = 0L,
                totalBytes = local.size,
                updatedAt = now,
                errorMessage = e.message,
                retryCount = nextRetry,
                nextRetryAt = now + backoffMs
            )
        }
    }

    /**
     * Delegates two-phase remote library discovery, deleted-item pruning, preview fetching,
     * and optional timeframe original pre-caching to [CloudRemoteImporter].
     */
    suspend fun importRemoteLibrary(): Int = syncMutex.withLock {
        val settings = settingsRepo.getSettings()
        if (!settings.enabled || settings.serverUrl.isBlank()) return@withLock 0
        val importer = CloudRemoteImporter(
            appContext = appContext,
            db = db,
            settingsRepo = settingsRepo,
            previewGenerator = previewGenerator,
            originalCache = originalCache,
            progressState = _progress,
            buildClient = ::buildClient,
            isOnWifiOrUnmetered = ::isOnWifiOrUnmetered,
            isChargingNow = ::isChargingNow,
            ensureOriginalCached = { cloudId -> ensureOriginalCached(cloudId) },
            guessMimeType = ::guessMimeType
        )
        importer.importRemoteLibrary(settings)
    }

    /**
     * Ensures the full-resolution original for [cloudId] is downloaded into `<cacheDir>/cloud_originals/`
     * with HTTP Range resumability, and returns the local [File].
     */
    suspend fun ensureOriginalCached(
        cloudId: String,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): File? = withContext(Dispatchers.IO) {
        val entity = db.cloudMediaDao().getByCloudId(cloudId) ?: return@withContext null

        // If local original still exists, return it directly
        entity.localMediaId?.let { localId ->
            val local = db.mediaDao().getMediaById(localId)
            if (local != null && local.filePath.isNotBlank()) {
                val f = File(local.filePath)
                if (f.exists() && f.length() > 0L) return@withContext f
            }
        }

        // Check LRU original cache
        originalCache.getCachedOriginal(entity)?.let { return@withContext it }

        val settings = settingsRepo.getSettings()
        if (!settings.enabled || settings.serverUrl.isBlank()) return@withContext null

        val destFile = originalCache.targetFileFor(entity.cloudId, entity.fileName)
        val client = buildClient(settings)
        val downloaded = client.downloadFileResumable(
            remotePath = entity.remotePath,
            destFile = destFile,
            expectedSizeBytes = entity.remoteSizeBytes ?: entity.sizeBytes,
            onProgress = onProgress
        )
        originalCache.registerCachedOriginal(entity.cloudId, downloaded)
        downloaded
    }

    /**
     * Regenerates persistent local WebP previews using current preview settings
     * from any available local original or cached original.
     */
    suspend fun regeneratePreviews(): Int = syncMutex.withLock {
        val settings = settingsRepo.getSettings()
        val all = db.cloudMediaDao().getAll()
        var regenerated = 0
        _progress.value = CloudSyncProgress(
            isRunning = true,
            phase = "Regenerating WebP previews…",
            totalCount = all.size
        )

        for ((idx, item) in all.withIndex()) {
            _progress.value = _progress.value.copy(completedCount = idx, currentFileName = item.fileName)
            val local = item.localMediaId?.let { db.mediaDao().getMediaById(it) }
            val sourcePath = local?.filePath?.takeIf { it.isNotBlank() && File(it).exists() }
                ?: item.cachedOriginalPath?.takeIf { File(it).exists() }
            val sourceUri = local?.uriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
            if (sourcePath == null && sourceUri == null) continue

            val preview = previewGenerator.generatePreview(
                cloudId = item.cloudId,
                sourceUri = sourceUri,
                sourceFilePath = sourcePath,
                isVideo = item.isVideo,
                settings = settings
            )
            if (preview != null) {
                db.cloudMediaDao().updatePreview(item.cloudId, preview.file.absolutePath, preview.sizeBytes)
                regenerated++
            }
        }
        _progress.value = _progress.value.copy(
            isRunning = false,
            phase = "Regenerated $regenerated previews",
            completedCount = all.size
        )
        regenerated
    }

    suspend fun setItemPinned(mediaId: Long, pinned: Boolean) = withContext(Dispatchers.IO) {
        val existing = db.cloudMediaDao().getByAnyMediaId(mediaId)
        if (existing != null) {
            db.cloudMediaDao().setPinned(existing.cloudId, pinned)
            if (pinned && existing.localMediaId == null) {
                runCatching { ensureOriginalCached(existing.cloudId) }
            }
        } else {
            // Item not yet in cloud_media - create entry and mark pinned
            val local = db.mediaDao().getMediaById(mediaId) ?: return@withContext
            val settings = settingsRepo.getSettings()
            val rule = db.cloudAlbumRuleDao().getRule(local.bucketName)
            val remotePath = buildRemotePath(settings.remoteBaseDir, local.bucketName, local.name, rule?.remoteFolderOverride)
            val cloudId = CloudUriContract.cloudIdForRemotePath(remotePath)
            db.cloudMediaDao().upsert(
                CloudMediaEntity(
                    cloudId = cloudId,
                    localMediaId = local.id,
                    syntheticMediaId = CloudUriContract.syntheticMediaIdFor(cloudId),
                    remotePath = remotePath,
                    bucketName = local.bucketName,
                    fileName = local.name,
                    mimeType = local.mimeType,
                    isVideo = local.isVideo,
                    durationMs = local.durationMs,
                    sizeBytes = local.size,
                    dateAdded = local.dateAdded,
                    dateModified = local.dateModified,
                    isPinned = pinned,
                    syncState = CloudSyncState.LOCAL_ONLY.name
                )
            )
        }
    }

    suspend fun setAlbumPinned(bucketName: String, pinned: Boolean) = withContext(Dispatchers.IO) {
        val existingRule = db.cloudAlbumRuleDao().getRule(bucketName)
        db.cloudAlbumRuleDao().upsert(
            (existingRule ?: CloudAlbumRuleEntity(bucketName = bucketName)).copy(isPinnedOffline = pinned)
        )
        db.cloudMediaDao().setPinnedForBucket(bucketName, pinned)
    }

    /**
     * Safely moves remote copies of the specified media items into `<remoteBaseDir>/.Trash/<album>/<file>`
     * via WebDAV `MOVE` (never issuing HTTP `DELETE`), then removes their local cloud index rows,
     * synthetic `core_media` placeholders, and cached previews/originals.
     */
    suspend fun moveItemsToCloudTrash(
        mediaIds: List<Long> = emptyList(),
        uriStrings: List<String> = emptyList()
    ): Int = withContext(Dispatchers.IO) {
        val settings = settingsRepo.getSettings()
        if (!settings.enabled || settings.serverUrl.isBlank()) return@withContext 0

        val startedMs = System.currentTimeMillis()
        val matched = LinkedHashMap<String, CloudMediaEntity>()
        for (id in mediaIds) {
            db.cloudMediaDao().getByAnyMediaId(id)?.let { matched[it.cloudId] = it }
        }
        for (uriStr in uriStrings) {
            val cid = CloudUriContract.extractCloudId(uriStr)
            if (cid != null) {
                db.cloudMediaDao().getByCloudId(cid)?.let { matched[it.cloudId] = it }
            } else {
                val local = db.mediaDao().getMediaByUri(uriStr)
                if (local != null) {
                    db.cloudMediaDao().getByAnyMediaId(local.id)?.let { matched[it.cloudId] = it }
                }
            }
        }
        if (matched.isEmpty()) return@withContext 0

        val client = buildClient(settings)
        val baseDir = CloudUriContract.normalizeRemotePath(settings.remoteBaseDir).trimEnd('/')
        var movedCount = 0
        val cloudIdsToDelete = mutableListOf<String>()
        val syntheticIdsToDelete = mutableListOf<Long>()

        for (entity in matched.values) {
            val safeBucket = CloudUriContract.sanitizeAlbumSegment(entity.bucketName)
            val trashDest = CloudUriContract.joinRemotePath(baseDir, ".Trash", safeBucket, entity.fileName)
            val moved = runCatching { client.moveFile(entity.remotePath, trashDest) }.getOrDefault(false)
            if (moved) {
                movedCount++
                cloudIdsToDelete.add(entity.cloudId)
                syntheticIdsToDelete.add(entity.syntheticMediaId)
                entity.previewPath?.let { runCatching { File(it).delete() } }
                entity.cachedOriginalPath?.let { runCatching { File(it).delete() } }
            }
        }

        if (cloudIdsToDelete.isNotEmpty()) {
            db.cloudMediaDao().deleteByCloudIdsChunked(cloudIdsToDelete)
        }
        if (syntheticIdsToDelete.isNotEmpty()) {
            db.mediaDao().deleteByIdsChunked(syntheticIdsToDelete)
        }

        val now = System.currentTimeMillis()
        settingsRepo.appendActivityLog(
            CloudSyncLogEntry(
                timestampMs = now,
                operation = "Cloud Trash",
                durationMs = (now - startedMs).coerceAtLeast(1L),
                itemsProcessed = movedCount,
                summary = "Moved $movedCount/${matched.size} item(s) to $baseDir/.Trash",
                onCharger = isChargingNow(),
                onWifi = isOnWifiOrUnmetered(),
                success = movedCount == matched.size
            )
        )
        movedCount
    }

    suspend fun computeStorageStats(): CloudStorageStats = withContext(Dispatchers.IO) {
        val settings = settingsRepo.getSettings()
        val all = db.cloudMediaDao().getAll()
        val validPreviewNames = previewGenerator.snapshotValidPreviewNames()
        val (freeBytes, totalBytes) = storageOptimizer.getDeviceStorageInfo()
        val (reclaimCount, reclaimBytes) = storageOptimizer.estimateReclaimable(manualCleanup = true)

        val nowSec = System.currentTimeMillis() / 1000L
        val timeframeDays = settings.remoteDownloadTimeframeDays
        val cutoffSec = if (timeframeDays > 0) nowSec - (timeframeDays.toLong() * 86_400L) else 0L

        var syncedLocal = 0
        var remoteOnly = 0
        var localOnly = 0
        var pinned = 0
        var errors = 0
        var localOrigBytes = 0L
        var remoteLibBytes = 0L
        var withinTimeframe = 0
        var withinTimeframePreviews = 0

        for (item in all) {
            if (item.isPinned) pinned++
            val state = item.parsedSyncState
            if (state == CloudSyncState.SYNCED || state == CloudSyncState.REMOTE_ONLY) {
                val itemSec = StorageOptimizationPolicy.normalizeToSeconds(item.dateAdded)
                if (timeframeDays <= 0 || itemSec >= cutoffSec) {
                    withinTimeframe++
                    val hasPrev = item.previewPath?.let { validPreviewNames.contains(File(it).name) } == true ||
                        validPreviewNames.contains("${item.cloudId}.webp")
                    if (hasPrev) withinTimeframePreviews++
                }
            }
            when (state) {
                CloudSyncState.SYNCED -> {
                    syncedLocal++
                    localOrigBytes += item.sizeBytes
                    remoteLibBytes += item.remoteSizeBytes ?: item.sizeBytes
                }
                CloudSyncState.REMOTE_ONLY -> {
                    remoteOnly++
                    remoteLibBytes += item.remoteSizeBytes ?: item.sizeBytes
                }
                CloudSyncState.LOCAL_ONLY, CloudSyncState.UPLOADING -> {
                    localOnly++
                    localOrigBytes += item.sizeBytes
                }
                CloudSyncState.ERROR -> {
                    errors++
                    if (item.localMediaId != null) localOrigBytes += item.sizeBytes
                }
            }
        }

        val previewsBytes = previewGenerator.previewsDir.listFiles()
            ?.filter { it.isFile }
            ?.sumOf { it.length() } ?: 0L
        val cacheBytes = originalCache.computeCacheDirectoryBytes()

        val remoteTotalOnServer = settingsRepo.remoteTotalOnServerFlow.first()
        val storedWithinWindow = settingsRepo.remoteWithinTimeframeCountFlow.first()
        CloudStorageStats(
            totalCloudItems = all.size,
            remoteTotalOnServerCount = maxOf(remoteTotalOnServer, syncedLocal + remoteOnly),
            remoteWithinTimeframeCount = maxOf(withinTimeframe, if (withinTimeframe == 0) storedWithinWindow else withinTimeframe),
            remoteWithinTimeframePreviewsCount = withinTimeframePreviews,
            syncedLocalCount = syncedLocal,
            remoteOnlyCount = remoteOnly,
            localOnlyCount = localOnly,
            pinnedCount = pinned,
            errorCount = errors,
            localOriginalsBytes = localOrigBytes,
            remoteLibraryBytes = remoteLibBytes,
            persistentPreviewsBytes = previewsBytes,
            originalCacheBytes = cacheBytes,
            deviceFreeBytes = freeBytes,
            deviceTotalBytes = totalBytes,
            reclaimableBytes = reclaimBytes,
            reclaimableCount = reclaimCount
        )
    }

    private suspend fun findMatchingCloudRecord(
        local: CoreMediaEntity,
        settings: CloudSettings,
        remoteFolderOverride: String? = null
    ): CloudMediaEntity? {
        db.cloudMediaDao().getByAnyMediaId(local.id)?.let { return it }
        local.fileHash?.takeIf { it.isNotBlank() }?.let { hash ->
            db.cloudMediaDao().getBySha256(hash)?.let { return it }
        }
        val expectedRemotePath = buildRemotePath(settings.remoteBaseDir, local.bucketName, local.name, remoteFolderOverride)
        db.cloudMediaDao().getByRemotePath(expectedRemotePath)?.let { return it }
        return db.cloudMediaDao().findByBucketNameAndSize(local.bucketName, local.name, local.size)
    }

    private fun buildRemotePath(
        baseDir: String,
        bucketName: String,
        fileName: String,
        remoteFolderOverride: String? = null
    ): String {
        return CloudUriContract.resolveAlbumRemoteFilePath(baseDir, bucketName, fileName, remoteFolderOverride)
    }

    private fun openLocalOriginalStream(filePath: String, uri: Uri?): InputStream? {
        if (filePath.isNotBlank()) {
            val file = File(filePath)
            if (file.exists() && file.canRead()) {
                return FileInputStream(file)
            }
        }
        if (uri != null) {
            return appContext.contentResolver.openInputStream(uri)
        }
        return null
    }

    private fun computeSha256(filePath: String, uri: Uri?): String? {
        return try {
            val stream = openLocalOriginalStream(filePath, uri) ?: return null
            val digest = MessageDigest.getInstance("SHA-256")
            stream.use { input ->
                val buffer = ByteArray(64 * 1024)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Throwable) {
            null
        }
    }

    private fun guessMimeType(fileName: String, isVideo: Boolean): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        if (!mime.isNullOrBlank()) return mime
        return if (isVideo) "video/*" else "image/*"
    }
}
