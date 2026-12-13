package com.inferno.gallery.data.cloud

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Synchronization lifecycle state for a media item tracked in the cloud index.
 */
enum class CloudSyncState {
    /** Present on device only; queued or eligible for upload when cloud sync is enabled. */
    LOCAL_ONLY,
    /** Currently uploading to the remote cloud server. */
    UPLOADING,
    /** Original exists both locally on device and verified on the remote server. */
    SYNCED,
    /** Local original has been safely offloaded (or imported from remote); persistent preview lives on device. */
    REMOTE_ONLY,
    /** Last transfer attempt failed; will retry according to backoff policy. */
    ERROR
}

/**
 * UI badge state displayed subtly on grid cells and the detail viewer when cloud sync is enabled.
 */
enum class CloudBadgeState {
    NONE,
    LOCAL_ONLY,
    SYNCING,
    SYNCED,
    REMOTE_ONLY,
    CACHED,
    PINNED,
    ERROR
}

/**
 * How local WebP previews are compressed on-device.
 */
enum class PreviewCompressionMode {
    /** Iteratively searches WebP quality to hit [CloudSettings.previewTargetSizeKb] (default ~100 KB). */
    TARGET_SIZE,
    /** Uses a fixed WebP lossy quality factor ([CloudSettings.previewFixedQuality]). */
    FIXED_QUALITY
}

/**
 * When full-resolution originals are automatically downloaded into the LRU cache upon opening a remote photo.
 */
enum class OriginalDownloadPolicy {
    /** Always download the original when viewing a remote photo. */
    ALWAYS,
    /** Automatically download originals only on unmetered Wi-Fi; tap to download on cellular. */
    WIFI_ONLY,
    /** Never auto-download; display instant preview until user explicitly requests original, share, or edit. */
    MANUAL
}

/**
 * Per-media-type storage optimization policy.
 */
enum class MediaOffloadPolicy {
    /** Eligible for automatic local removal once verified synced, previewed, and past retention window. */
    AUTO_OFFLOAD,
    /** Never automatically remove local originals of this media type (still eligible for manual cleanup unless pinned). */
    KEEP_LOCAL
}

enum class CloudTransferType {
    UPLOAD,
    DOWNLOAD,
    IMPORT_PREVIEW
}

enum class CloudTransferStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED,
    FAILED,
    CANCELLED
}

/**
 * Immutable snapshot of all Cloud & Storage settings.
 */
data class CloudSettings(
    // Master toggle & provider
    val enabled: Boolean = false,
    val providerType: CloudProviderType = CloudProviderType.COPYPARTY,

    // Server
    val serverUrl: String = "",
    val remoteBaseDir: String = "/Photos",
    val allowSelfSignedCerts: Boolean = false,

    // Previews
    val previewMaxDimensionPx: Int = 1440,
    val previewCompressionMode: PreviewCompressionMode = PreviewCompressionMode.TARGET_SIZE,
    val previewTargetSizeKb: Int = 100,
    val previewFixedQuality: Int = 80,
    val useCopypartyPreviews: Boolean = true,

    // Storage optimization
    val autoOptimizeStorage: Boolean = false,
    val retentionDays: Int = 30,
    val minFreeStorageGb: Int = 5,
    val photoOffloadPolicy: MediaOffloadPolicy = MediaOffloadPolicy.AUTO_OFFLOAD,
    val videoOffloadPolicy: MediaOffloadPolicy = MediaOffloadPolicy.AUTO_OFFLOAD,

    // Original LRU cache
    val maxOriginalCacheMb: Int = 2048,
    val originalDownloadPolicy: OriginalDownloadPolicy = OriginalDownloadPolicy.WIFI_ONLY,
    val streamVideosDirectly: Boolean = true,

    // Synchronization
    val autoSyncEnabled: Boolean = true,
    val wifiOnly: Boolean = true,
    val requireCharging: Boolean = false,
    /** When true (default), heavy background work (bulk uploads, local preview generation, verification, storage optimization) runs automatically while plugged in. */
    val syncHeavyWorkOnChargerOnly: Boolean = true,
    val minBatteryPercent: Int = 20,
    val transferConcurrency: Int = 2,
    val autoRetryEnabled: Boolean = true,
    val selectedAlbums: Set<String> = emptySet(), // empty = all non-excluded albums
    val showStatusBadges: Boolean = true,
    /** Show a live sync progress, speed & ETA banner at the top of the Fotos gallery. */
    val showGallerySyncBanner: Boolean = true,
    /** Prioritize the most recent N days first on initial sync & remote preview fetch (default 30 days). */
    val initialSyncRecentDays: Int = 30,
    /** Timeframe of remote images to download previews for: 7, 30, 90, 365 days, or 0 = All. */
    val remoteDownloadTimeframeDays: Int = 30,
    /** Pre-cache full-resolution originals (within LRU cache limit) for remote photos inside [remoteDownloadTimeframeDays] (default true). */
    val downloadOriginalsForTimeframe: Boolean = true
)

/**
 * Live progress, speed & ETA telemetry exposed to the Gallery top banner and Cloud & Storage settings UI.
 */
data class CloudSyncProgress(
    val isRunning: Boolean = false,
    val phase: String = "",
    val activeAlbum: String? = null,
    val currentFileName: String? = null,
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val estimatedRemainingSec: Long? = null,
    val isRemoteImport: Boolean = false,
    val lastError: String? = null,
    val lastSyncedAtMs: Long = 0L
) {
    val fraction: Float
        get() = when {
            totalBytes > 0L -> (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            totalCount > 0 -> (completedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

/**
 * Pure ETA estimation & formatting helper (unit-tested on JVM).
 */
object CloudProgressEstimator {
    fun estimateRemainingSeconds(
        completedCount: Int,
        totalCount: Int,
        bytesTransferred: Long,
        totalBytes: Long,
        elapsedMs: Long
    ): Long? {
        if (elapsedMs < 500L) return null
        val elapsedSec = elapsedMs / 1000.0
        if (totalBytes > 0L && bytesTransferred > 0L && bytesTransferred < totalBytes) {
            val bytesPerSec = bytesTransferred / elapsedSec
            if (bytesPerSec > 1.0) {
                return ((totalBytes - bytesTransferred) / bytesPerSec).toLong().coerceAtLeast(1L)
            }
        }
        if (totalCount > 0 && completedCount > 0 && completedCount < totalCount) {
            val itemsPerSec = completedCount / elapsedSec
            if (itemsPerSec > 0.001) {
                return ((totalCount - completedCount) / itemsPerSec).toLong().coerceAtLeast(1L)
            }
        }
        return null
    }

    fun formatEta(seconds: Long?): String? {
        if (seconds == null || seconds <= 0L) return null
        return when {
            seconds < 10L -> "< 10s left"
            seconds < 60L -> "${seconds}s left"
            seconds < 3600L -> {
                val m = seconds / 60L
                val s = seconds % 60L
                if (s > 0L) "${m}m ${s}s left" else "${m}m left"
            }
            else -> {
                val h = seconds / 3600L
                val m = (seconds % 3600L) / 60L
                if (m > 0L) "${h}h ${m}m left" else "${h}h left"
            }
        }
    }
}

/**
 * Storage breakdown shown in the Cloud & Storage overview card.
 */
data class CloudStorageStats(
    val totalCloudItems: Int = 0,
    val remoteTotalOnServerCount: Int = 0,
    val remoteWithinTimeframeCount: Int = 0,
    val remoteWithinTimeframePreviewsCount: Int = 0,
    val syncedLocalCount: Int = 0,
    val remoteOnlyCount: Int = 0,
    val localOnlyCount: Int = 0,
    val pinnedCount: Int = 0,
    val errorCount: Int = 0,
    val localOriginalsBytes: Long = 0L,
    val remoteLibraryBytes: Long = 0L,
    val persistentPreviewsBytes: Long = 0L,
    val originalCacheBytes: Long = 0L,
    val deviceFreeBytes: Long = 0L,
    val deviceTotalBytes: Long = 0L,
    val reclaimableBytes: Long = 0L,
    val reclaimableCount: Int = 0
)

/**
 * Persistent record of a completed cloud sync, remote import, preview generation, or storage cleanup run.
 */
data class CloudSyncLogEntry(
    val timestampMs: Long,
    val operation: String,
    val durationMs: Long,
    val itemsProcessed: Int = 0,
    val bytesTransferred: Long = 0L,
    val summary: String = "",
    val onCharger: Boolean = false,
    val onWifi: Boolean = false,
    val success: Boolean = true
)

/**
 * Result of testing the Copyparty HTTPS/WebDAV connection.
 */
data class ConnectionTestResult(
    val success: Boolean,
    val latencyMs: Long = 0L,
    val serverBanner: String? = null,
    val webDavSupported: Boolean = false,
    val directoryAccessible: Boolean = false,
    val message: String = ""
)

/**
 * URI scheme and deterministic ID helpers for cloud-backed media items.
 *
 * Remote-only / offloaded items are inserted into `core_media` with a deterministic negative
 * synthetic ID (`<= -1000L`) and URI `photon-cloud://<cloudId>` so `MediaSyncEngine` and
 * `DeltaSyncer` never prune them while keeping the timeline, albums, and search unified.
 */
object CloudUriContract {
    const val SCHEME = "photon-cloud"
    const val PREFIX = "photon-cloud://"

    fun isCloudUri(uriString: String?): Boolean =
        uriString != null && uriString.startsWith(PREFIX)

    fun isSyntheticMediaId(id: Long): Boolean = id <= -1000L

    fun buildUriString(cloudId: String): String = "$PREFIX$cloudId"

    fun extractCloudId(uriString: String?): String? {
        if (!isCloudUri(uriString)) return null
        return uriString!!.removePrefix(PREFIX).substringBefore('?').substringBefore('#').takeIf { it.isNotBlank() }
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
    private val MULTI_SLASH_REGEX = Regex("/+")
    private val SHA256_TL: ThreadLocal<MessageDigest> = ThreadLocal.withInitial {
        MessageDigest.getInstance("SHA-256")
    }

    internal fun bytesToHex(bytes: ByteArray, length: Int = bytes.size): String {
        val count = length.coerceAtMost(bytes.size)
        val out = CharArray(count * 2)
        for (i in 0 until count) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(out)
    }

    /**
     * Generates a stable, deterministic `cloudId` from a normalized remote path.
     */
    fun cloudIdForRemotePath(remotePath: String): String {
        val normalized = normalizeRemotePath(remotePath)
        val md = SHA256_TL.get() ?: MessageDigest.getInstance("SHA-256")
        md.reset()
        val digest = md.digest(normalized.toByteArray(StandardCharsets.UTF_8))
        return bytesToHex(digest, 16)
    }

    /**
     * Generates a deterministic negative synthetic `core_media.id` (`<= -1000L`) from a `cloudId`.
     */
    fun syntheticMediaIdFor(cloudId: String): Long {
        val md = SHA256_TL.get() ?: MessageDigest.getInstance("SHA-256")
        md.reset()
        val digest = md.digest(cloudId.toByteArray(StandardCharsets.UTF_8))
        var raw = 0L
        for (i in 0 until 8) {
            raw = (raw shl 8) or (digest[i].toLong() and 0xFFL)
        }
        val positive = raw and Long.MAX_VALUE // 0 .. Long.MAX_VALUE
        val bounded = (positive % (Long.MAX_VALUE - 2000L)) + 1000L
        return -bounded
    }

    fun normalizeRemotePath(path: String): String {
        if (path.isEmpty()) return "/"
        // Zero-allocation fast path for already-normalized paths
        if (path[0] == '/' && path.indexOf('\\') < 0 && path.indexOf("//") < 0) {
            return path
        }
        val replaced = if (path.indexOf('\\') >= 0) path.replace('\\', '/') else path
        val collapsed = if (replaced.indexOf("//") >= 0) replaced.replace(MULTI_SLASH_REGEX, "/") else replaced
        return if (collapsed.startsWith("/")) collapsed else "/$collapsed"
    }

    fun joinRemotePath(baseDir: String, vararg segments: String): String {
        val parts = mutableListOf<String>()
        baseDir.split('/').filter { it.isNotBlank() }.forEach { parts.add(it) }
        for (seg in segments) {
            seg.split('/').filter { it.isNotBlank() }.forEach { parts.add(it) }
        }
        return "/" + parts.joinToString("/")
    }

    fun sanitizeAlbumSegment(bucketName: String): String {
        val cleaned = bucketName.trim()
            .replace('/', '_')
            .replace('\\', '_')
            .replace("..", "_")
            .ifBlank { "Unsorted" }
        return cleaned
    }

    /**
     * Resolves the remote directory path for a given album/bucket:
     * - If [remoteFolderOverride] is null/blank:
     *     - If [baseDir] already ends with [bucketName] (e.g. `/louis/Pixel 9 Pro/Camera` for `Camera`),
     *       returns [baseDir] directly without duplicating `/Camera/Camera`.
     *     - Otherwise `<baseDir>/<sanitizedBucketName>`.
     * - If [remoteFolderOverride] starts with `/`: normalized `[remoteFolderOverride]` directly.
     * - Otherwise: `<baseDir>/<remoteFolderOverride>`.
     */
    fun resolveAlbumRemoteDir(
        baseDir: String,
        bucketName: String,
        remoteFolderOverride: String? = null
    ): String {
        val override = remoteFolderOverride?.trim().orEmpty()
        val normBase = normalizeRemotePath(baseDir).trimEnd('/').ifEmpty { "/" }
        val safeBucket = sanitizeAlbumSegment(bucketName)
        return when {
            override.isEmpty() -> {
                val baseLeaf = normBase.substringAfterLast('/')
                if (baseLeaf.equals(safeBucket, ignoreCase = true)) {
                    normBase
                } else {
                    joinRemotePath(normBase, safeBucket)
                }
            }
            override.startsWith("/") -> normalizeRemotePath(override).trimEnd('/').ifEmpty { "/" }
            else -> joinRemotePath(normBase, override)
        }
    }

    /**
     * Infers the local album/bucket name for a remote file at [decodedPath] under [baseDir].
     * Files directly inside `/louis/Pixel 9 Pro/Camera/` inherit `"Camera"` (the leaf of `baseDir`)
     * instead of falling back to `"Cloud"`.
     */
    fun inferAlbumNameFromRemotePath(baseDir: String, decodedPath: String): String {
        val normBase = normalizeRemotePath(baseDir).trimEnd('/')
        val normFile = normalizeRemotePath(decodedPath)
        val relPath = normFile.removePrefix(normBase).trimStart('/')
        return if (relPath.contains('/')) {
            relPath.substringBeforeLast('/').substringAfterLast('/').ifBlank { "Cloud" }
        } else {
            normBase.substringAfterLast('/').ifBlank { "Cloud" }
        }
    }

    fun resolveAlbumRemoteFilePath(
        baseDir: String,
        bucketName: String,
        fileName: String,
        remoteFolderOverride: String? = null
    ): String {
        val dir = resolveAlbumRemoteDir(baseDir, bucketName, remoteFolderOverride)
        return joinRemotePath(dir, fileName)
    }
}
