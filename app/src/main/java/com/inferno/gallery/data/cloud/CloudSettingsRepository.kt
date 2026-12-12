package com.inferno.gallery.data.cloud

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.cloudSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "photon_cloud_settings")

/**
 * DataStore-backed repository for all optional Cloud & Storage configuration.
 * Secrets (username/password) are never written here; they live exclusively in [CloudCredentialStore].
 */
class CloudSettingsRepository private constructor(private val appContext: Context) {

    companion object {
        val KEY_ENABLED = booleanPreferencesKey("cloud_enabled")
        val KEY_PROVIDER_TYPE = stringPreferencesKey("cloud_provider_type")
        val KEY_SERVER_URL = stringPreferencesKey("cloud_server_url")
        val KEY_REMOTE_BASE_DIR = stringPreferencesKey("cloud_remote_base_dir")
        val KEY_ALLOW_SELF_SIGNED = booleanPreferencesKey("cloud_allow_self_signed")

        val KEY_PREVIEW_MAX_DIM = intPreferencesKey("cloud_preview_max_dim")
        val KEY_PREVIEW_MODE = stringPreferencesKey("cloud_preview_mode")
        val KEY_PREVIEW_TARGET_KB = intPreferencesKey("cloud_preview_target_kb")
        val KEY_PREVIEW_QUALITY = intPreferencesKey("cloud_preview_quality")
        val KEY_USE_COPYPARTY_PREVIEWS = booleanPreferencesKey("cloud_use_copyparty_previews")
        val KEY_INITIAL_SYNC_RECENT_DAYS = intPreferencesKey("cloud_initial_sync_recent_days")
        val KEY_REMOTE_DOWNLOAD_TIMEFRAME_DAYS = intPreferencesKey("cloud_remote_download_timeframe_days")
        val KEY_DOWNLOAD_ORIGINALS_FOR_TIMEFRAME = booleanPreferencesKey("cloud_download_originals_for_timeframe")
        val KEY_REMOTE_TOTAL_ON_SERVER = intPreferencesKey("cloud_remote_total_on_server")
        val KEY_REMOTE_WITHIN_TIMEFRAME_COUNT = intPreferencesKey("cloud_remote_within_timeframe_count")
        val KEY_SYNC_ACTIVITY_LOGS = stringPreferencesKey("cloud_sync_activity_logs_json")

        val KEY_AUTO_OPTIMIZE = booleanPreferencesKey("cloud_auto_optimize")
        val KEY_RETENTION_DAYS = intPreferencesKey("cloud_retention_days")
        val KEY_MIN_FREE_GB = intPreferencesKey("cloud_min_free_gb")
        val KEY_PHOTO_OFFLOAD_POLICY = stringPreferencesKey("cloud_photo_offload_policy")
        val KEY_VIDEO_OFFLOAD_POLICY = stringPreferencesKey("cloud_video_offload_policy")

        val KEY_MAX_CACHE_MB = intPreferencesKey("cloud_max_cache_mb")
        val KEY_ORIGINAL_DOWNLOAD_POLICY = stringPreferencesKey("cloud_original_download_policy")
        val KEY_STREAM_VIDEOS = booleanPreferencesKey("cloud_stream_videos")

        val KEY_AUTO_SYNC = booleanPreferencesKey("cloud_auto_sync")
        val KEY_WIFI_ONLY = booleanPreferencesKey("cloud_wifi_only")
        val KEY_REQUIRE_CHARGING = booleanPreferencesKey("cloud_require_charging")
        val KEY_SYNC_HEAVY_ON_CHARGER = booleanPreferencesKey("cloud_sync_heavy_on_charger")
        val KEY_MIN_BATTERY = intPreferencesKey("cloud_min_battery")
        val KEY_CONCURRENCY = intPreferencesKey("cloud_concurrency")
        val KEY_AUTO_RETRY = booleanPreferencesKey("cloud_auto_retry")
        val KEY_SELECTED_ALBUMS = stringSetPreferencesKey("cloud_selected_albums")
        val KEY_SHOW_BADGES = booleanPreferencesKey("cloud_show_badges")
        val KEY_SHOW_GALLERY_BANNER = booleanPreferencesKey("cloud_show_gallery_banner")
        val KEY_LAST_SYNCED_AT = longPreferencesKey("cloud_last_synced_at")

        @Volatile
        private var INSTANCE: CloudSettingsRepository? = null

        fun getInstance(context: Context): CloudSettingsRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CloudSettingsRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val dataStore = appContext.cloudSettingsDataStore

    val settingsFlow: Flow<CloudSettings> = dataStore.data.map { prefs ->
        CloudSettings(
            enabled = prefs[KEY_ENABLED] ?: false,
            providerType = CloudProviderType.fromStorageKey(prefs[KEY_PROVIDER_TYPE]),
            serverUrl = prefs[KEY_SERVER_URL] ?: "",
            remoteBaseDir = prefs[KEY_REMOTE_BASE_DIR]?.ifBlank { "/Photos" } ?: "/Photos",
            allowSelfSignedCerts = prefs[KEY_ALLOW_SELF_SIGNED] ?: false,
            previewMaxDimensionPx = (prefs[KEY_PREVIEW_MAX_DIM] ?: 1440).coerceIn(480, 2560),
            previewCompressionMode = prefs[KEY_PREVIEW_MODE]?.let {
                runCatching { PreviewCompressionMode.valueOf(it) }.getOrNull()
            } ?: PreviewCompressionMode.TARGET_SIZE,
            previewTargetSizeKb = (prefs[KEY_PREVIEW_TARGET_KB] ?: 100).coerceIn(30, 500),
            previewFixedQuality = (prefs[KEY_PREVIEW_QUALITY] ?: 80).coerceIn(30, 95),
            useCopypartyPreviews = prefs[KEY_USE_COPYPARTY_PREVIEWS] ?: true,
            autoOptimizeStorage = prefs[KEY_AUTO_OPTIMIZE] ?: false,
            retentionDays = (prefs[KEY_RETENTION_DAYS] ?: 30).coerceIn(0, 3650),
            minFreeStorageGb = (prefs[KEY_MIN_FREE_GB] ?: 5).coerceIn(1, 256),
            photoOffloadPolicy = prefs[KEY_PHOTO_OFFLOAD_POLICY]?.let {
                runCatching { MediaOffloadPolicy.valueOf(it) }.getOrNull()
            } ?: MediaOffloadPolicy.AUTO_OFFLOAD,
            videoOffloadPolicy = prefs[KEY_VIDEO_OFFLOAD_POLICY]?.let {
                runCatching { MediaOffloadPolicy.valueOf(it) }.getOrNull()
            } ?: MediaOffloadPolicy.AUTO_OFFLOAD,
            maxOriginalCacheMb = (prefs[KEY_MAX_CACHE_MB] ?: 2048).coerceIn(128, 32768),
            originalDownloadPolicy = prefs[KEY_ORIGINAL_DOWNLOAD_POLICY]?.let {
                runCatching { OriginalDownloadPolicy.valueOf(it) }.getOrNull()
            } ?: OriginalDownloadPolicy.WIFI_ONLY,
            streamVideosDirectly = prefs[KEY_STREAM_VIDEOS] ?: true,
            autoSyncEnabled = prefs[KEY_AUTO_SYNC] ?: true,
            wifiOnly = prefs[KEY_WIFI_ONLY] ?: true,
            requireCharging = prefs[KEY_REQUIRE_CHARGING] ?: false,
            syncHeavyWorkOnChargerOnly = prefs[KEY_SYNC_HEAVY_ON_CHARGER] ?: true,
            minBatteryPercent = (prefs[KEY_MIN_BATTERY] ?: 20).coerceIn(5, 80),
            transferConcurrency = (prefs[KEY_CONCURRENCY] ?: 2).coerceIn(1, 4),
            autoRetryEnabled = prefs[KEY_AUTO_RETRY] ?: true,
            selectedAlbums = prefs[KEY_SELECTED_ALBUMS] ?: emptySet(),
            showStatusBadges = prefs[KEY_SHOW_BADGES] ?: true,
            showGallerySyncBanner = prefs[KEY_SHOW_GALLERY_BANNER] ?: true,
            initialSyncRecentDays = (prefs[KEY_INITIAL_SYNC_RECENT_DAYS] ?: 30).coerceIn(1, 365),
            remoteDownloadTimeframeDays = (prefs[KEY_REMOTE_DOWNLOAD_TIMEFRAME_DAYS] ?: 30).coerceIn(0, 3650),
            downloadOriginalsForTimeframe = prefs[KEY_DOWNLOAD_ORIGINALS_FOR_TIMEFRAME] ?: true
        )
    }

    val lastSyncedAtFlow: Flow<Long> = dataStore.data.map { it[KEY_LAST_SYNCED_AT] ?: 0L }
    val remoteTotalOnServerFlow: Flow<Int> = dataStore.data.map { it[KEY_REMOTE_TOTAL_ON_SERVER] ?: 0 }
    val remoteWithinTimeframeCountFlow: Flow<Int> = dataStore.data.map { it[KEY_REMOTE_WITHIN_TIMEFRAME_COUNT] ?: 0 }
    val activityLogsFlow: Flow<List<CloudSyncLogEntry>> = dataStore.data.map { prefs ->
        decodeLogs(prefs[KEY_SYNC_ACTIVITY_LOGS])
    }

    suspend fun getSettings(): CloudSettings = settingsFlow.first()

    suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_ENABLED] = enabled }
    }

    suspend fun setProviderType(providerType: CloudProviderType) {
        dataStore.edit { it[KEY_PROVIDER_TYPE] = providerType.storageKey }
    }

    suspend fun setServerConfig(serverUrl: String, remoteBaseDir: String, allowSelfSignedCerts: Boolean) {
        dataStore.edit {
            it[KEY_SERVER_URL] = serverUrl.trim().trimEnd('/')
            it[KEY_REMOTE_BASE_DIR] = CloudUriContract.normalizeRemotePath(remoteBaseDir.ifBlank { "/Photos" })
            it[KEY_ALLOW_SELF_SIGNED] = allowSelfSignedCerts
        }
    }

    suspend fun setPreviewSettings(
        maxDimensionPx: Int,
        compressionMode: PreviewCompressionMode,
        targetSizeKb: Int,
        fixedQuality: Int,
        useCopypartyPreviews: Boolean? = null
    ) {
        dataStore.edit {
            it[KEY_PREVIEW_MAX_DIM] = maxDimensionPx.coerceIn(480, 2560)
            it[KEY_PREVIEW_MODE] = compressionMode.name
            it[KEY_PREVIEW_TARGET_KB] = targetSizeKb.coerceIn(30, 500)
            it[KEY_PREVIEW_QUALITY] = fixedQuality.coerceIn(30, 95)
            if (useCopypartyPreviews != null) {
                it[KEY_USE_COPYPARTY_PREVIEWS] = useCopypartyPreviews
            }
        }
    }

    suspend fun setInitialSyncRecentDays(days: Int) {
        dataStore.edit { it[KEY_INITIAL_SYNC_RECENT_DAYS] = days.coerceIn(1, 365) }
    }

    suspend fun setShowGallerySyncBanner(show: Boolean) {
        dataStore.edit { it[KEY_SHOW_GALLERY_BANNER] = show }
    }

    suspend fun setRemoteDownloadTimeframeDays(days: Int) {
        dataStore.edit { it[KEY_REMOTE_DOWNLOAD_TIMEFRAME_DAYS] = days.coerceIn(0, 3650) }
    }

    suspend fun setDownloadOriginalsForTimeframe(enabled: Boolean) {
        dataStore.edit { it[KEY_DOWNLOAD_ORIGINALS_FOR_TIMEFRAME] = enabled }
    }

    suspend fun setSyncHeavyWorkOnChargerOnly(enabled: Boolean) {
        dataStore.edit { it[KEY_SYNC_HEAVY_ON_CHARGER] = enabled }
    }

    suspend fun setRemoteTotalOnServer(count: Int) {
        dataStore.edit { it[KEY_REMOTE_TOTAL_ON_SERVER] = count.coerceAtLeast(0) }
    }

    suspend fun setRemoteWithinTimeframeCount(count: Int) {
        dataStore.edit { it[KEY_REMOTE_WITHIN_TIMEFRAME_COUNT] = count.coerceAtLeast(0) }
    }

    suspend fun appendActivityLog(entry: CloudSyncLogEntry, maxEntries: Int = 50) {
        dataStore.edit { prefs ->
            val current = decodeLogs(prefs[KEY_SYNC_ACTIVITY_LOGS]).toMutableList()
            current.add(0, entry)
            val trimmed = if (current.size > maxEntries) current.take(maxEntries) else current
            prefs[KEY_SYNC_ACTIVITY_LOGS] = encodeLogs(trimmed)
        }
    }

    suspend fun clearActivityLogs() {
        dataStore.edit { it.remove(KEY_SYNC_ACTIVITY_LOGS) }
    }

    private fun encodeLogs(entries: List<CloudSyncLogEntry>): String {
        val arr = JSONArray()
        for (e in entries) {
            val obj = JSONObject()
            obj.put("ts", e.timestampMs)
            obj.put("op", e.operation)
            obj.put("dur", e.durationMs)
            obj.put("items", e.itemsProcessed)
            obj.put("bytes", e.bytesTransferred)
            obj.put("sum", e.summary)
            obj.put("chg", e.onCharger)
            obj.put("wifi", e.onWifi)
            obj.put("ok", e.success)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeLogs(raw: String?): List<CloudSyncLogEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<CloudSyncLogEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(
                    CloudSyncLogEntry(
                        timestampMs = obj.optLong("ts", 0L),
                        operation = obj.optString("op", "Sync"),
                        durationMs = obj.optLong("dur", 0L),
                        itemsProcessed = obj.optInt("items", 0),
                        bytesTransferred = obj.optLong("bytes", 0L),
                        summary = obj.optString("sum", ""),
                        onCharger = obj.optBoolean("chg", false),
                        onWifi = obj.optBoolean("wifi", false),
                        success = obj.optBoolean("ok", true)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    suspend fun setStorageOptimization(
        autoOptimize: Boolean,
        retentionDays: Int,
        minFreeStorageGb: Int,
        photoPolicy: MediaOffloadPolicy,
        videoPolicy: MediaOffloadPolicy
    ) {
        dataStore.edit {
            it[KEY_AUTO_OPTIMIZE] = autoOptimize
            it[KEY_RETENTION_DAYS] = retentionDays.coerceIn(0, 3650)
            it[KEY_MIN_FREE_GB] = minFreeStorageGb.coerceIn(1, 256)
            it[KEY_PHOTO_OFFLOAD_POLICY] = photoPolicy.name
            it[KEY_VIDEO_OFFLOAD_POLICY] = videoPolicy.name
        }
    }

    suspend fun setCacheSettings(
        maxOriginalCacheMb: Int,
        downloadPolicy: OriginalDownloadPolicy,
        streamVideosDirectly: Boolean
    ) {
        dataStore.edit {
            it[KEY_MAX_CACHE_MB] = maxOriginalCacheMb.coerceIn(128, 32768)
            it[KEY_ORIGINAL_DOWNLOAD_POLICY] = downloadPolicy.name
            it[KEY_STREAM_VIDEOS] = streamVideosDirectly
        }
    }

    suspend fun setSyncSettings(
        autoSyncEnabled: Boolean,
        wifiOnly: Boolean,
        requireCharging: Boolean,
        minBatteryPercent: Int,
        transferConcurrency: Int,
        autoRetryEnabled: Boolean,
        showStatusBadges: Boolean
    ) {
        dataStore.edit {
            it[KEY_AUTO_SYNC] = autoSyncEnabled
            it[KEY_WIFI_ONLY] = wifiOnly
            it[KEY_REQUIRE_CHARGING] = requireCharging
            it[KEY_MIN_BATTERY] = minBatteryPercent.coerceIn(5, 80)
            it[KEY_CONCURRENCY] = transferConcurrency.coerceIn(1, 4)
            it[KEY_AUTO_RETRY] = autoRetryEnabled
            it[KEY_SHOW_BADGES] = showStatusBadges
        }
    }

    suspend fun setSelectedAlbums(albums: Set<String>) {
        dataStore.edit { it[KEY_SELECTED_ALBUMS] = albums }
    }

    suspend fun setLastSyncedAt(timestampMs: Long) {
        dataStore.edit { it[KEY_LAST_SYNCED_AT] = timestampMs }
    }
}
