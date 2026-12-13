package com.inferno.gallery.data.cloud

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.core.content.FileProvider
import com.inferno.gallery.data.db.DatabaseProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CloudVideoPlaybackSource(
    val uri: Uri,
    val httpHeaders: Map<String, String> = emptyMap(),
    val isRemoteStream: Boolean = false
)

/**
 * Resolves `photon-cloud://` URIs for seamless display, video streaming, sharing, and editing.
 */
object CloudMediaResolver {

    /**
     * Synchronous, zero-DB O(1) lookup for a cached full-resolution original URI.
     * Used on frame 1 in the full-screen viewer so already-downloaded originals open immediately
     * without briefly flashing the low-resolution preview.
     */
    fun peekCachedOriginalUri(context: Context, uri: Uri): Uri? {
        val cloudId = CloudUriContract.extractCloudId(uri.toString()) ?: return null
        val cached = OriginalCacheManager.getInstance(context).peekCachedOriginal(cloudId) ?: return null
        return Uri.fromFile(cached)
    }

    /**
     * Returns the local cached original URI if already present on disk, or null if not cached yet.
     */
    suspend fun getCachedOriginalUri(context: Context, uri: Uri): Uri? = withContext(Dispatchers.IO) {
        val cloudId = CloudUriContract.extractCloudId(uri.toString()) ?: return@withContext null
        val db = DatabaseProvider.getDatabase(context)
        val entity = db.cloudMediaDao().getByCloudId(cloudId) ?: return@withContext null
        val cached = OriginalCacheManager.getInstance(context).getCachedOriginal(entity) ?: return@withContext null
        Uri.fromFile(cached)
    }

    /**
     * Checks whether the current network and [OriginalDownloadPolicy] allow automatic original download.
     */
    fun shouldAutoDownloadOriginal(context: Context, settings: CloudSettings): Boolean {
        if (!settings.enabled || settings.serverUrl.isBlank()) return false
        return when (settings.originalDownloadPolicy) {
            OriginalDownloadPolicy.MANUAL -> false
            OriginalDownloadPolicy.ALWAYS -> isNetworkAvailable(context)
            OriginalDownloadPolicy.WIFI_ONLY -> isUnmeteredNetwork(context)
        }
    }

    /**
     * Downloads the full-resolution original into the LRU cache and returns `file://` URI for Coil/DetailScreen.
     */
    suspend fun downloadOriginalForViewer(
        context: Context,
        uri: Uri,
        forceDownload: Boolean = false,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Uri? = withContext(Dispatchers.IO) {
        val cloudId = CloudUriContract.extractCloudId(uri.toString()) ?: return@withContext uri
        getCachedOriginalUri(context, uri)?.let { return@withContext it }

        val settings = CloudSettingsRepository.getInstance(context).getSettings()
        if (!forceDownload && !shouldAutoDownloadOriginal(context, settings)) {
            return@withContext null
        }

        val file = runCatching {
            CloudSyncManager.getInstance(context).ensureOriginalCached(cloudId, onProgress)
        }.getOrNull() ?: return@withContext null
        Uri.fromFile(file)
    }

    /**
     * Ensures the full-resolution original is available locally and returns a shareable/editable
     * `FileProvider` content URI (for external Share intents, PhotonEditorScreen, and VideoTrimmerScreen).
     */
    suspend fun resolveForShareOrEdit(context: Context, uri: Uri): Uri? = withContext(Dispatchers.IO) {
        val cloudId = CloudUriContract.extractCloudId(uri.toString()) ?: return@withContext uri
        val file = runCatching {
            CloudSyncManager.getInstance(context).ensureOriginalCached(cloudId)
        }.getOrNull() ?: return@withContext null
        if (!file.exists() || file.length() == 0L) return@withContext null
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /**
     * Resolves a video URI for ExoPlayer:
     * - Local or cached original -> direct local URI (zero buffering).
     * - Remote-only with `streamVideosDirectly == true` -> authenticated Copyparty HTTPS stream URL + headers.
     * - Remote-only with streaming disabled -> downloads to cache and returns local file URI.
     */
    suspend fun resolveVideoPlaybackSource(context: Context, uri: Uri): CloudVideoPlaybackSource = withContext(Dispatchers.IO) {
        val cloudId = CloudUriContract.extractCloudId(uri.toString())
            ?: return@withContext CloudVideoPlaybackSource(uri = uri)

        val db = DatabaseProvider.getDatabase(context)
        val entity = db.cloudMediaDao().getByCloudId(cloudId)
            ?: return@withContext CloudVideoPlaybackSource(uri = uri)

        // 1. Check cached original first
        OriginalCacheManager.getInstance(context).getCachedOriginal(entity)?.let { cachedFile ->
            return@withContext CloudVideoPlaybackSource(uri = Uri.fromFile(cachedFile))
        }

        val settings = CloudSettingsRepository.getInstance(context).getSettings()
        if (!settings.enabled || settings.serverUrl.isBlank()) {
            return@withContext CloudVideoPlaybackSource(uri = uri)
        }

        // 2. Stream directly from Copyparty HTTPS with auth headers when enabled
        if (settings.streamVideosDirectly) {
            val client = CloudSyncManager.getInstance(context).buildClient(settings)
            val streamUrl = client.resolveUrl(entity.remotePath)
            return@withContext CloudVideoPlaybackSource(
                uri = Uri.parse(streamUrl),
                httpHeaders = client.authHeaders(),
                isRemoteStream = true
            )
        }

        // 3. Otherwise download to LRU cache and play locally
        val downloaded = runCatching {
            CloudSyncManager.getInstance(context).ensureOriginalCached(cloudId)
        }.getOrNull()
        if (downloaded != null && downloaded.exists()) {
            CloudVideoPlaybackSource(uri = Uri.fromFile(downloaded))
        } else {
            CloudVideoPlaybackSource(uri = uri)
        }
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isUnmeteredNetwork(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
    }
}
