package com.inferno.gallery.data.cloud

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CloudMediaDao {
    @Query("SELECT * FROM cloud_media ORDER BY dateAdded DESC")
    fun observeAll(): Flow<List<CloudMediaEntity>>

    @Query("SELECT * FROM cloud_media")
    suspend fun getAll(): List<CloudMediaEntity>

    @Query("SELECT * FROM cloud_media WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getByCloudId(cloudId: String): CloudMediaEntity?

    @Query("SELECT * FROM cloud_media WHERE localMediaId = :mediaId OR syntheticMediaId = :mediaId LIMIT 1")
    suspend fun getByAnyMediaId(mediaId: Long): CloudMediaEntity?

    @Query("SELECT * FROM cloud_media WHERE localMediaId = :mediaId OR syntheticMediaId = :mediaId LIMIT 1")
    fun observeByAnyMediaId(mediaId: Long): Flow<CloudMediaEntity?>

    @Query("SELECT * FROM cloud_media WHERE remotePath = :remotePath LIMIT 1")
    suspend fun getByRemotePath(remotePath: String): CloudMediaEntity?

    @Query("SELECT * FROM cloud_media WHERE sha256 = :sha256 LIMIT 1")
    suspend fun getBySha256(sha256: String): CloudMediaEntity?

    @Query("SELECT * FROM cloud_media WHERE bucketName = :bucketName AND fileName = :fileName AND sizeBytes = :sizeBytes LIMIT 1")
    suspend fun findByBucketNameAndSize(bucketName: String, fileName: String, sizeBytes: Long): CloudMediaEntity?

    @Query("SELECT * FROM cloud_media WHERE syncState IN (:states) ORDER BY dateAdded DESC")
    suspend fun getByStates(states: List<String>): List<CloudMediaEntity>

    @Query("SELECT * FROM cloud_media WHERE syncState = 'SYNCED' AND localMediaId IS NOT NULL AND isPinned = 0 ORDER BY dateAdded ASC")
    suspend fun getOffloadCandidates(): List<CloudMediaEntity>

    @Query("SELECT * FROM cloud_media WHERE cachedOriginalPath IS NOT NULL AND isPinned = 0 ORDER BY cachedLastAccessedAt ASC")
    suspend fun getEvictableCachedOriginals(): List<CloudMediaEntity>

    @Query("SELECT * FROM cloud_media WHERE cachedOriginalPath IS NOT NULL")
    suspend fun getAllCachedOriginals(): List<CloudMediaEntity>

    @Query("SELECT * FROM cloud_media WHERE isPinned = 1")
    suspend fun getPinnedItems(): List<CloudMediaEntity>

    @Query("SELECT * FROM cloud_media WHERE bucketName = :bucketName")
    suspend fun getByBucket(bucketName: String): List<CloudMediaEntity>

    @Query("SELECT COUNT(*) FROM cloud_media")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(previewSizeBytes), 0) FROM cloud_media")
    suspend fun getTotalPreviewBytes(): Long

    @Query("SELECT COALESCE(SUM(cachedOriginalSizeBytes), 0) FROM cloud_media WHERE cachedOriginalPath IS NOT NULL")
    suspend fun getTotalCachedOriginalBytes(): Long

    @Upsert
    suspend fun upsert(entity: CloudMediaEntity)

    @Upsert
    suspend fun upsertAll(entities: List<CloudMediaEntity>)

    @Transaction
    suspend fun upsertAllChunked(entities: List<CloudMediaEntity>) {
        entities.chunked(400).forEach { upsertAll(it) }
    }

    @Query("UPDATE cloud_media SET isPinned = :pinned WHERE cloudId = :cloudId")
    suspend fun setPinned(cloudId: String, pinned: Boolean)

    @Query("UPDATE cloud_media SET isPinned = :pinned WHERE bucketName = :bucketName")
    suspend fun setPinnedForBucket(bucketName: String, pinned: Boolean)

    @Query("UPDATE cloud_media SET cachedOriginalPath = :path, cachedOriginalSizeBytes = :sizeBytes, cachedLastAccessedAt = :accessedAt WHERE cloudId = :cloudId")
    suspend fun updateCachedOriginal(cloudId: String, path: String?, sizeBytes: Long, accessedAt: Long)

    @Query("UPDATE cloud_media SET cachedLastAccessedAt = :accessedAt WHERE cloudId = :cloudId")
    suspend fun touchCachedOriginal(cloudId: String, accessedAt: Long)

    @Query("UPDATE cloud_media SET previewPath = :previewPath, previewSizeBytes = :previewSizeBytes WHERE cloudId = :cloudId")
    suspend fun updatePreview(cloudId: String, previewPath: String?, previewSizeBytes: Long)

    @Query("""
        UPDATE cloud_media
        SET syncState = :syncState,
            remoteEtag = COALESCE(:remoteEtag, remoteEtag),
            remoteSizeBytes = COALESCE(:remoteSizeBytes, remoteSizeBytes),
            sha256 = COALESCE(:sha256, sha256),
            lastSyncedAt = :lastSyncedAt,
            retryCount = :retryCount,
            lastError = :lastError
        WHERE cloudId = :cloudId
    """)
    suspend fun updateSyncStatus(
        cloudId: String,
        syncState: String,
        remoteEtag: String?,
        remoteSizeBytes: Long?,
        sha256: String?,
        lastSyncedAt: Long,
        retryCount: Int,
        lastError: String?
    )

    @Query("UPDATE cloud_media SET localMediaId = NULL, syncState = 'REMOTE_ONLY' WHERE cloudId = :cloudId")
    suspend fun markOffloadedToRemoteOnly(cloudId: String)

    @Query("UPDATE cloud_media SET localMediaId = :localMediaId, syncState = 'SYNCED' WHERE cloudId = :cloudId")
    suspend fun relinkLocalMedia(cloudId: String, localMediaId: Long)

    @Query("DELETE FROM cloud_media WHERE cloudId = :cloudId")
    suspend fun deleteByCloudId(cloudId: String)

    @Query("DELETE FROM cloud_media WHERE cloudId IN (:cloudIds)")
    suspend fun deleteByCloudIds(cloudIds: List<String>)

    @Transaction
    suspend fun deleteByCloudIdsChunked(cloudIds: List<String>) {
        cloudIds.chunked(400).forEach { deleteByCloudIds(it) }
    }

    @Query("""
        UPDATE cloud_media
        SET syncState = 'LOCAL_ONLY',
            remoteEtag = NULL,
            remoteSizeBytes = NULL,
            retryCount = 0,
            lastError = NULL
        WHERE cloudId IN (:cloudIds)
    """)
    suspend fun markLocalOnlyByCloudIds(cloudIds: List<String>)

    @Transaction
    suspend fun markLocalOnlyByCloudIdsChunked(cloudIds: List<String>) {
        cloudIds.chunked(400).forEach { markLocalOnlyByCloudIds(it) }
    }

    @Transaction
    suspend fun updatePreviewsBatch(updates: List<Triple<String, String, Long>>) {
        for ((cloudId, path, sizeBytes) in updates) {
            updatePreview(cloudId, path, sizeBytes)
        }
    }

    @Query("DELETE FROM cloud_media")
    suspend fun clearAll()
}

@Dao
interface CloudTransferDao {
    @Query("SELECT * FROM cloud_transfer_queue ORDER BY priority DESC, createdAt ASC")
    fun observeQueue(): Flow<List<CloudTransferEntity>>

    @Query("SELECT * FROM cloud_transfer_queue WHERE status IN ('PENDING', 'FAILED') AND nextRetryAt <= :nowMs ORDER BY priority DESC, createdAt ASC LIMIT :limit")
    suspend fun getDueTransfers(nowMs: Long, limit: Int = 50): List<CloudTransferEntity>

    @Query("SELECT * FROM cloud_transfer_queue WHERE cloudId = :cloudId AND transferType = :transferType AND status IN ('PENDING', 'IN_PROGRESS', 'FAILED') LIMIT 1")
    suspend fun findActiveTransfer(cloudId: String, transferType: String): CloudTransferEntity?

    @Query("UPDATE cloud_transfer_queue SET status = 'PENDING', updatedAt = :nowMs WHERE status = 'IN_PROGRESS'")
    suspend fun resetInterruptedTransfers(nowMs: Long = System.currentTimeMillis())

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CloudTransferEntity): Long

    @Query("UPDATE cloud_transfer_queue SET status = :status, bytesTransferred = :bytesTransferred, totalBytes = :totalBytes, updatedAt = :updatedAt, errorMessage = :errorMessage, retryCount = :retryCount, nextRetryAt = :nextRetryAt WHERE id = :id")
    suspend fun updateProgress(
        id: Long,
        status: String,
        bytesTransferred: Long,
        totalBytes: Long,
        updatedAt: Long,
        errorMessage: String?,
        retryCount: Int,
        nextRetryAt: Long
    )

    @Query("DELETE FROM cloud_transfer_queue WHERE status IN ('COMPLETED', 'CANCELLED')")
    suspend fun pruneFinished()

    @Query("DELETE FROM cloud_transfer_queue")
    suspend fun clearAll()
}

@Dao
interface CloudAlbumRuleDao {
    @Query("SELECT * FROM cloud_album_rules ORDER BY bucketName ASC")
    fun observeAll(): Flow<List<CloudAlbumRuleEntity>>

    @Query("SELECT * FROM cloud_album_rules")
    suspend fun getAll(): List<CloudAlbumRuleEntity>

    @Query("SELECT * FROM cloud_album_rules WHERE bucketName = :bucketName LIMIT 1")
    suspend fun getRule(bucketName: String): CloudAlbumRuleEntity?

    @Upsert
    suspend fun upsert(rule: CloudAlbumRuleEntity)

    @Query("DELETE FROM cloud_album_rules WHERE bucketName = :bucketName")
    suspend fun deleteRule(bucketName: String)
}
