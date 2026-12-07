package com.inferno.gallery.ui.settings

import android.app.Application
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.inferno.gallery.data.cloud.CloudAlbumRuleEntity
import com.inferno.gallery.data.cloud.CloudCredentialStore
import com.inferno.gallery.data.cloud.CloudCredentials
import com.inferno.gallery.data.cloud.CloudIndexTransferManager
import com.inferno.gallery.data.cloud.CloudSettings
import com.inferno.gallery.data.cloud.CloudSettingsRepository
import com.inferno.gallery.data.cloud.CloudStorageStats
import com.inferno.gallery.data.cloud.CloudSyncLogEntry
import com.inferno.gallery.data.cloud.CloudSyncManager
import com.inferno.gallery.data.cloud.CloudSyncProgress
import com.inferno.gallery.data.cloud.ConnectionTestResult
import com.inferno.gallery.data.cloud.MediaOffloadPolicy
import com.inferno.gallery.data.cloud.OriginalCacheManager
import com.inferno.gallery.data.cloud.OriginalDownloadPolicy
import com.inferno.gallery.data.cloud.PreviewCompressionMode
import com.inferno.gallery.data.cloud.StorageOptimizer
import com.inferno.gallery.data.cloud.VerifiedOffloadItem
import com.inferno.gallery.data.db.DatabaseProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingScopedCleanup(
    val intentSender: IntentSender,
    val items: List<VerifiedOffloadItem>
)

class CloudSettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsRepo = CloudSettingsRepository.getInstance(appContext)
    private val credentialStore = CloudCredentialStore.getInstance(appContext)
    private val syncManager = CloudSyncManager.getInstance(appContext)
    private val originalCache = OriginalCacheManager.getInstance(appContext)
    private val storageOptimizer = StorageOptimizer(appContext)
    private val indexTransfer = CloudIndexTransferManager(appContext)
    private val db = DatabaseProvider.getDatabase(appContext)

    val settings: StateFlow<CloudSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CloudSettings()
    )

    val syncProgress: StateFlow<CloudSyncProgress> = syncManager.progress

    val activityLogs: StateFlow<List<CloudSyncLogEntry>> = settingsRepo.activityLogsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val albumRules: StateFlow<List<CloudAlbumRuleEntity>> = db.cloudAlbumRuleDao().observeAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _mediaStoreAlbums = MutableStateFlow<List<String>>(emptyList())

    val availableAlbums: StateFlow<List<String>> = kotlinx.coroutines.flow.combine(
        db.mediaDao().observeAllBucketNames(),
        _mediaStoreAlbums
    ) { dbBuckets, msBuckets ->
        (dbBuckets + msBuckets)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("Trash", ignoreCase = true) }
            .distinct()
            .sortedWith(compareByDescending<String> { it.equals("Camera", ignoreCase = true) }.thenBy { it.lowercase() })
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _credentials = MutableStateFlow(credentialStore.loadCredentials())
    val credentials: StateFlow<CloudCredentials> = _credentials.asStateFlow()

    private val _storageStats = MutableStateFlow(CloudStorageStats())
    val storageStats: StateFlow<CloudStorageStats> = _storageStats.asStateFlow()

    private val _connectionTestResult = MutableStateFlow<ConnectionTestResult?>(null)
    val connectionTestResult: StateFlow<ConnectionTestResult?> = _connectionTestResult.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pendingScopedCleanup = MutableStateFlow<PendingScopedCleanup?>(null)
    val pendingScopedCleanup: StateFlow<PendingScopedCleanup?> = _pendingScopedCleanup.asStateFlow()

    init {
        refreshStorageStats()
        refreshDeviceAlbums()
    }

    fun refreshDeviceAlbums() {
        viewModelScope.launch(Dispatchers.IO) {
            val names = LinkedHashSet<String>()
            try {
                val uris = listOf(
                    android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                )
                for (u in uris) {
                    appContext.contentResolver.query(
                        u,
                        arrayOf(android.provider.MediaStore.MediaColumns.BUCKET_DISPLAY_NAME),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        val col = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                        while (cursor.moveToNext()) {
                            val name = if (col >= 0) cursor.getString(col)?.trim() else null
                            if (!name.isNullOrBlank() && !name.equals("Trash", ignoreCase = true)) {
                                names.add(name)
                            }
                        }
                    }
                }
            } catch (_: Throwable) {}
            _mediaStoreAlbums.value = names.toList()
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            _storageStats.value = syncManager.computeStorageStats()
        }
    }

    fun setCloudEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setEnabled(enabled)
            syncManager.refreshScheduling()
            if (enabled) {
                val current = settingsRepo.getSettings()
                if (current.serverUrl.isNotBlank()) {
                    syncManager.triggerInitialSetupSync()
                }
            }
            refreshStorageStats()
        }
    }

    fun saveServerConfig(
        serverUrl: String,
        username: String,
        password: String,
        remoteBaseDir: String,
        allowSelfSignedCerts: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setServerConfig(serverUrl, remoteBaseDir, allowSelfSignedCerts)
            credentialStore.saveCredentials(username, password)
            _credentials.value = CloudCredentials(username.trim(), password)
            syncManager.refreshScheduling()
            if (settingsRepo.getSettings().enabled && serverUrl.isNotBlank()) {
                syncManager.triggerInitialSetupSync()
                _statusMessage.value = "Server saved - starting recent import & sync"
            } else {
                _statusMessage.value = "Server settings saved securely"
            }
        }
    }

    fun setProviderType(providerType: com.inferno.gallery.data.cloud.CloudProviderType) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setProviderType(providerType)
        }
    }

    fun testConnection(
        serverUrl: String,
        username: String,
        password: String,
        remoteBaseDir: String,
        allowSelfSignedCerts: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _isTestingConnection.value = true
            _connectionTestResult.value = null
            settingsRepo.setServerConfig(serverUrl, remoteBaseDir, allowSelfSignedCerts)
            credentialStore.saveCredentials(username, password)
            _credentials.value = CloudCredentials(username.trim(), password)
            _connectionTestResult.value = syncManager.testConnection()
            _isTestingConnection.value = false
        }
    }

    fun updatePreviewSettings(
        maxDimPx: Int,
        mode: PreviewCompressionMode,
        targetSizeKb: Int,
        fixedQuality: Int,
        useCopypartyPreviews: Boolean? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setPreviewSettings(maxDimPx, mode, targetSizeKb, fixedQuality, useCopypartyPreviews)
        }
    }

    fun regeneratePreviews() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = syncManager.regeneratePreviews()
            _statusMessage.value = "Regenerated $count WebP previews"
            refreshStorageStats()
        }
    }

    fun updateStorageOptimization(
        autoOptimize: Boolean,
        retentionDays: Int,
        minFreeGb: Int,
        photoPolicy: MediaOffloadPolicy,
        videoPolicy: MediaOffloadPolicy
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setStorageOptimization(autoOptimize, retentionDays, minFreeGb, photoPolicy, videoPolicy)
            refreshStorageStats()
        }
    }

    fun updateCacheSettings(
        maxCacheMb: Int,
        downloadPolicy: OriginalDownloadPolicy,
        streamVideos: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setCacheSettings(maxCacheMb, downloadPolicy, streamVideos)
            originalCache.enforceMaxSize(maxCacheMb.toLong() * 1024L * 1024L)
            refreshStorageStats()
        }
    }

    fun clearOriginalCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = originalCache.clearCache(includePinned = false)
            _statusMessage.value = "Cleared ${formatBytes(freed)} from original cache (previews & pinned items kept)"
            refreshStorageStats()
        }
    }

    fun updateSyncSettings(
        autoSync: Boolean,
        wifiOnly: Boolean,
        requireCharging: Boolean,
        minBatteryPercent: Int,
        concurrency: Int,
        autoRetry: Boolean,
        showBadges: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setSyncSettings(
                autoSyncEnabled = autoSync,
                wifiOnly = wifiOnly,
                requireCharging = requireCharging,
                minBatteryPercent = minBatteryPercent,
                transferConcurrency = concurrency,
                autoRetryEnabled = autoRetry,
                showStatusBadges = showBadges
            )
            syncManager.refreshScheduling()
        }
    }

    fun setSelectedAlbums(albums: Set<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setSelectedAlbums(albums)
        }
    }

    fun setShowGallerySyncBanner(show: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setShowGallerySyncBanner(show)
        }
    }

    fun setInitialSyncRecentDays(days: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setInitialSyncRecentDays(days)
        }
    }

    fun setRemoteDownloadTimeframeDays(days: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setRemoteDownloadTimeframeDays(days)
            refreshStorageStats()
        }
    }

    fun setDownloadOriginalsForTimeframe(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setDownloadOriginalsForTimeframe(enabled)
        }
    }

    fun setSyncHeavyWorkOnChargerOnly(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setSyncHeavyWorkOnChargerOnly(enabled)
            syncManager.refreshScheduling()
        }
    }

    fun clearActivityLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.clearActivityLogs()
            _statusMessage.value = "Sync activity logs cleared"
        }
    }

    fun upsertAlbumRule(rule: CloudAlbumRuleEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            db.cloudAlbumRuleDao().upsert(rule)
            db.cloudMediaDao().setPinnedForBucket(rule.bucketName, rule.isPinnedOffline)
            // Keep selectedAlbums in sync when albums are enabled/disabled post-setup
            val currentSelected = settingsRepo.getSettings().selectedAlbums
            if (currentSelected.isNotEmpty() || !rule.syncEnabled) {
                val updated = currentSelected.toMutableSet()
                if (rule.syncEnabled) updated.add(rule.bucketName) else updated.remove(rule.bucketName)
                settingsRepo.setSelectedAlbums(updated)
            }
            refreshStorageStats()
        }
    }

    fun triggerManualSync() {
        syncManager.triggerImmediateSync(manual = true)
    }

    fun cancelSync() {
        syncManager.cancelActiveSync()
    }

    fun importRemoteLibrary() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = syncManager.importRemoteLibrary()
            _statusMessage.value = "Indexed $count remote items into your gallery"
            refreshStorageStats()
        }
    }

    fun runManualSpaceCleanup() {
        viewModelScope.launch(Dispatchers.IO) {
            _statusMessage.value = "Verifying remote integrity before freeing space…"
            val result = storageOptimizer.optimizeStorage(manualCleanup = true)
            when {
                result.errorMessage != null -> {
                    _statusMessage.value = result.errorMessage
                }
                result.pendingDeleteIntent != null -> {
                    _pendingScopedCleanup.value = PendingScopedCleanup(
                        intentSender = result.pendingDeleteIntent.intentSender,
                        items = result.pendingItems
                    )
                }
                result.reclaimedCount > 0 -> {
                    _statusMessage.value = "Freed ${formatBytes(result.reclaimedBytes)} (${result.reclaimedCount} verified originals; previews retained)"
                }
                else -> {
                    _statusMessage.value = "No eligible synced & verified local originals to free up"
                }
            }
            refreshStorageStats()
        }
    }

    fun resolveScopedCleanup(approved: Boolean) {
        val pending = _pendingScopedCleanup.value ?: return
        _pendingScopedCleanup.value = null
        if (!approved) {
            _statusMessage.value = "Space cleanup cancelled"
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val (count, bytes) = storageOptimizer.finalizeScopedOffload(pending.items)
            _statusMessage.value = "Freed ${formatBytes(bytes)} ($count verified originals; previews retained)"
            refreshStorageStats()
        }
    }

    fun exportPreviewIndexBundle(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                appContext.contentResolver.openOutputStream(uri)?.use { out ->
                    val summary = indexTransfer.exportBundle(out)
                    _statusMessage.value = "Exported ${summary.entriesProcessed} index entries & ${summary.previewsIncluded} previews"
                } ?: run {
                    _statusMessage.value = "Unable to open destination file"
                }
            } catch (e: Exception) {
                _statusMessage.value = "Export failed: ${e.message}"
            }
        }
    }

    fun importPreviewIndexBundle(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    val summary = indexTransfer.importBundle(input)
                    _statusMessage.value = "Imported ${summary.entriesProcessed} items & ${summary.previewsIncluded} WebP previews"
                } ?: run {
                    _statusMessage.value = "Unable to open bundle file"
                }
            } catch (e: Exception) {
                _statusMessage.value = "Import failed: ${e.message}"
            }
            refreshStorageStats()
        }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            val b = bytes.coerceAtLeast(0L)
            return when {
                b >= 1024L * 1024L * 1024L -> "%.2f GB".format(b / (1024.0 * 1024.0 * 1024.0))
                b >= 1024L * 1024L -> "%.1f MB".format(b / (1024.0 * 1024.0))
                b >= 1024L -> "%.0f KB".format(b / 1024.0)
                else -> "$b B"
            }
        }
    }
}
