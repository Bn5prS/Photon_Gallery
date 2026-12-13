package com.inferno.gallery.data.cloud

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persistent cloud media index row.
 *
 * Tracks every photo/video participating in cloud sync - whether currently present locally,
 * synced to Copyparty, offloaded (remote-only with persistent local WebP preview), or imported
 * from an existing remote library.
 */
@Entity(
    tableName = "cloud_media",
    indices = [
        Index(value = ["localMediaId"]),
        Index(value = ["syntheticMediaId"]),
        Index(value = ["remotePath"], unique = true),
        Index(value = ["sha256"]),
        Index(value = ["syncState"]),
        Index(value = ["bucketName"]),
        Index(value = ["isPinned"]),
        Index(value = ["cachedLastAccessedAt"])
    ]
)
data class CloudMediaEntity(
    @PrimaryKey val cloudId: String,
    /** Positive MediaStore `core_media.id` when local original exists on device; null when offloaded/remote-only. */
    val localMediaId: Long? = null,
    /** Negative synthetic `core_media.id` (`<= -1000L`) used in `core_media` when local original is absent. */
    val syntheticMediaId: Long,
    /** Normalized WebDAV path relative to server root, e.g. `/Photos/Camera/IMG_001.jpg`. */
    val remotePath: String,
    val bucketName: String,
    val fileName: String,
    val mimeType: String? = null,
    val isVideo: Boolean = false,
    val durationMs: Long? = null,
    val sizeBytes: Long = 0L,
    /** Unix timestamp in seconds (matches `core_media.dateAdded`). */
    val dateAdded: Long = 0L,
    /** Unix timestamp in seconds (matches `core_media.dateModified`). */
    val dateModified: Long = 0L,
    /** SHA-256 hex digest of the original uncompressed file for deduplication & integrity checks. */
    val sha256: String? = null,
    /** WebDAV ETag captured from Copyparty after verified upload or PROPFIND/HEAD. */
    val remoteEtag: String? = null,
    /** Remote Content-Length verified via HEAD/PROPFIND. */
    val remoteSizeBytes: Long? = null,
    /** Absolute path in `<filesDir>/cloud_previews/` - permanently retained, NEVER auto-evicted. */
    val previewPath: String? = null,
    val previewSizeBytes: Long = 0L,
    /** Absolute path in `<cacheDir>/cloud_originals/` when full original is cached locally. */
    val cachedOriginalPath: String? = null,
    val cachedOriginalSizeBytes: Long = 0L,
    val cachedLastAccessedAt: Long = 0L,
    /** Stored as `CloudSyncState.name`. */
    val syncState: String = CloudSyncState.LOCAL_ONLY.name,
    /** Pinned items are permanently kept offline and excluded from storage optimization & LRU eviction. */
    val isPinned: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val retryCount: Int = 0,
    val lastError: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val width: Int? = null,
    val height: Int? = null
) {
    /** The active `core_media.id` representing this item in the gallery right now. */
    val activeMediaId: Long
        get() = localMediaId ?: syntheticMediaId

    val parsedSyncState: CloudSyncState
        get() = runCatching { CloudSyncState.valueOf(syncState) }.getOrDefault(CloudSyncState.LOCAL_ONLY)

    fun toBadgeState(): CloudBadgeState {
        if (isPinned) return CloudBadgeState.PINNED
        return when (parsedSyncState) {
            CloudSyncState.UPLOADING -> CloudBadgeState.SYNCING
            CloudSyncState.ERROR -> CloudBadgeState.ERROR
            CloudSyncState.LOCAL_ONLY -> CloudBadgeState.LOCAL_ONLY
            CloudSyncState.SYNCED -> CloudBadgeState.SYNCED
            CloudSyncState.REMOTE_ONLY -> {
                if (!cachedOriginalPath.isNullOrBlank()) CloudBadgeState.CACHED
                else CloudBadgeState.REMOTE_ONLY
            }
        }
    }
}

/**
 * Persistent resumable transfer queue entry surviving app restarts.
 */
@Entity(
    tableName = "cloud_transfer_queue",
    indices = [
        Index(value = ["cloudId"]),
        Index(value = ["status", "nextRetryAt"]),
        Index(value = ["transferType", "status"])
    ]
)
data class CloudTransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cloudId: String,
    /** `CloudTransferType.name` */
    val transferType: String,
    val localPath: String,
    val remotePath: String,
    val totalBytes: Long = 0L,
    val bytesTransferred: Long = 0L,
    /** `CloudTransferStatus.name` */
    val status: String = CloudTransferStatus.PENDING.name,
    val priority: Int = 0,
    val retryCount: Int = 0,
    val nextRetryAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val errorMessage: String? = null
)

/**
 * Per-album cloud sync, offline pinning, and storage optimization rules.
 */
@Entity(tableName = "cloud_album_rules")
data class CloudAlbumRuleEntity(
    @PrimaryKey val bucketName: String,
    /** Whether this album participates in automatic cloud backup. */
    val syncEnabled: Boolean = true,
    /** If true, all media in this album is pinned for permanent offline availability (never offloaded). */
    val isPinnedOffline: Boolean = false,
    /** Optional per-album retention period override in days; null uses global setting. */
    val retentionDaysOverride: Int? = null,
    /** Optional per-album photo offload policy (`MediaOffloadPolicy.name`); null uses global setting. */
    val photoOffloadPolicy: String? = null,
    /** Optional per-album video offload policy (`MediaOffloadPolicy.name`); null uses global setting. */
    val videoOffloadPolicy: String? = null,
    /** Optional custom remote folder path on Copyparty for this album (e.g. `/Photos/MyCamera` or `MyCamera`). Null defaults to `<remoteBaseDir>/<bucketName>`. */
    val remoteFolderOverride: String? = null
)
