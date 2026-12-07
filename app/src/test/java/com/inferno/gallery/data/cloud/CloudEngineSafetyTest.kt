package com.inferno.gallery.data.cloud

import com.inferno.gallery.data.goneIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudEngineSafetyTest {

    private fun sampleSyncedEntity(
        cloudId: String = "cid_1",
        localMediaId: Long? = 101L,
        isVideo: Boolean = false,
        isPinned: Boolean = false,
        syncState: CloudSyncState = CloudSyncState.SYNCED,
        dateAddedSec: Long = 1_700_000_000L
    ) = CloudMediaEntity(
        cloudId = cloudId,
        localMediaId = localMediaId,
        syntheticMediaId = CloudUriContract.syntheticMediaIdFor(cloudId),
        remotePath = "/Photos/Camera/IMG_001.jpg",
        bucketName = "Camera",
        fileName = "IMG_001.jpg",
        mimeType = if (isVideo) "video/mp4" else "image/jpeg",
        isVideo = isVideo,
        sizeBytes = 5_000_000L,
        dateAdded = dateAddedSec,
        dateModified = dateAddedSec,
        previewPath = "/data/user/0/com.inferno.gallery/files/cloud_previews/$cloudId.webp",
        previewSizeBytes = 98_000L,
        syncState = syncState.name,
        isPinned = isPinned
    )

    @Test
    fun `DeltaSync goneIds never prunes synthetic negative cloud IDs`() {
        val syntheticId = CloudUriContract.syntheticMediaIdFor("cloud_item_abc")
        val roomIds = setOf(1L, 2L, 3L, syntheticId)
        val storeIds = setOf(1L)
        val trashedIds = setOf(2L)

        val gone = goneIds(roomIds, storeIds, trashedIds)
        assertEquals(listOf(3L), gone)
        assertFalse(gone.contains(syntheticId))
    }

    @Test
    fun `PreviewQualityPlanner hits ~100KB target via binary search`() {
        val target = 100 * 1024
        val (quality, bytes) = PreviewQualityPlanner.searchQualityForTargetSize(
            targetBytes = target,
            encodeAtQuality = { q -> ByteArray(q * 1500) } // 68 * 1500 = 102,000 <= 102,400
        )
        assertTrue("Encoded size (${bytes.size}) should not exceed target ($target)", bytes.size <= target)
        assertTrue("Quality should converge near 68, got $quality", quality in 65..69)
    }

    @Test
    fun `PreviewQualityPlanner preserves aspect ratio when scaling down`() {
        val (w, h) = PreviewQualityPlanner.computeScaledDimensions(4000, 3000, 1440)
        assertEquals(1440, w)
        assertEquals(1080, h)

        val (wSmall, hSmall) = PreviewQualityPlanner.computeScaledDimensions(800, 600, 1440)
        assertEquals(800, wSmall)
        assertEquals(600, hSmall)
    }

    @Test
    fun `OriginalCacheEvictionPlanner evicts LRU entries and never evicts pinned items`() {
        val entries = listOf(
            OriginalCacheEvictionPlanner.CacheEntry("pinned_old", 600L, lastAccessedAt = 10L, isPinned = true),
            OriginalCacheEvictionPlanner.CacheEntry("unpinned_old", 400L, lastAccessedAt = 20L, isPinned = false),
            OriginalCacheEvictionPlanner.CacheEntry("unpinned_mid", 400L, lastAccessedAt = 30L, isPinned = false),
            OriginalCacheEvictionPlanner.CacheEntry("unpinned_new", 400L, lastAccessedAt = 40L, isPinned = false)
        )
        // Total = 1800, max = 1000 -> must evict 800 bytes from unpinned oldest first
        val victims = OriginalCacheEvictionPlanner.selectForEviction(entries, maxBytes = 1000L)
        assertEquals(listOf("unpinned_old", "unpinned_mid"), victims.map { it.cloudId })
        assertTrue(victims.none { it.isPinned })
    }

    @Test
    fun `StorageOptimizationPolicy enforces all zero-data-loss safety invariants`() {
        val nowSec = 1_700_000_000L + 60L * 86_400L // 60 days after photo
        val settings = CloudSettings(
            enabled = true,
            autoOptimizeStorage = true,
            retentionDays = 30,
            photoOffloadPolicy = MediaOffloadPolicy.AUTO_OFFLOAD,
            videoOffloadPolicy = MediaOffloadPolicy.KEEP_LOCAL
        )

        // 1. Valid synced photo past retention -> ELIGIBLE
        assertEquals(
            OffloadEligibility.ELIGIBLE,
            StorageOptimizationPolicy.evaluateCandidate(
                entity = sampleSyncedEntity(),
                albumRule = null,
                settings = settings,
                nowEpochSec = nowSec,
                previewValid = true
            )
        )

        // 2. Missing/invalid preview -> NEVER offload (even on manual cleanup!)
        assertEquals(
            OffloadEligibility.SKIP_MISSING_PREVIEW,
            StorageOptimizationPolicy.evaluateCandidate(
                entity = sampleSyncedEntity(),
                albumRule = null,
                settings = settings,
                nowEpochSec = nowSec,
                previewValid = false,
                ignoreRetentionForManualCleanup = true
            )
        )

        // 3. Pinned item -> NEVER offload (even on manual cleanup!)
        assertEquals(
            OffloadEligibility.SKIP_PINNED_ITEM,
            StorageOptimizationPolicy.evaluateCandidate(
                entity = sampleSyncedEntity(isPinned = true),
                albumRule = null,
                settings = settings,
                nowEpochSec = nowSec,
                previewValid = true,
                ignoreRetentionForManualCleanup = true
            )
        )

        // 4. Pinned album -> NEVER offload (even on manual cleanup!)
        assertEquals(
            OffloadEligibility.SKIP_PINNED_ALBUM,
            StorageOptimizationPolicy.evaluateCandidate(
                entity = sampleSyncedEntity(),
                albumRule = CloudAlbumRuleEntity(bucketName = "Camera", isPinnedOffline = true),
                settings = settings,
                nowEpochSec = nowSec,
                previewValid = true,
                ignoreRetentionForManualCleanup = true
            )
        )

        // 5. Not synced -> NEVER offload
        assertEquals(
            OffloadEligibility.SKIP_NOT_SYNCED,
            StorageOptimizationPolicy.evaluateCandidate(
                entity = sampleSyncedEntity(syncState = CloudSyncState.LOCAL_ONLY),
                albumRule = null,
                settings = settings,
                nowEpochSec = nowSec,
                previewValid = true,
                ignoreRetentionForManualCleanup = true
            )
        )

        // 6. Video with KEEP_LOCAL policy -> skipped for auto, allowed for manual
        assertEquals(
            OffloadEligibility.SKIP_POLICY_KEEP_LOCAL,
            StorageOptimizationPolicy.evaluateCandidate(
                entity = sampleSyncedEntity(isVideo = true),
                albumRule = null,
                settings = settings,
                nowEpochSec = nowSec,
                previewValid = true,
                ignoreRetentionForManualCleanup = false
            )
        )

        // 7. Recent photo within retention window -> skipped for auto
        assertEquals(
            OffloadEligibility.SKIP_WITHIN_RETENTION,
            StorageOptimizationPolicy.evaluateCandidate(
                entity = sampleSyncedEntity(dateAddedSec = nowSec - 5L * 86_400L),
                albumRule = null,
                settings = settings,
                nowEpochSec = nowSec,
                previewValid = true,
                ignoreRetentionForManualCleanup = false
            )
        )
    }

    @Test
    fun `CloudIndexJsonCodec round-trips cloud metadata and preview references`() {
        val original = sampleSyncedEntity(cloudId = "abc12345", isPinned = true).copy(
            sha256 = "deadbeef",
            remoteEtag = "etag-99",
            latitude = 48.8566,
            longitude = 2.3522
        )
        val json = CloudIndexJsonCodec.encodeIndex(listOf(original))
        val decoded = CloudIndexJsonCodec.decodeIndex(json)

        assertEquals(1, decoded.size)
        val item = decoded.first()
        assertEquals("abc12345", item.cloudId)
        assertEquals("/Photos/Camera/IMG_001.jpg", item.remotePath)
        assertEquals("Camera", item.bucketName)
        assertEquals("IMG_001.jpg", item.fileName)
        assertEquals("deadbeef", item.sha256)
        assertEquals("etag-99", item.remoteEtag)
        assertEquals("abc12345.webp", item.previewPath)
        assertTrue(item.isPinned)
        assertEquals(48.8566, item.latitude!!, 0.0001)
        assertEquals(2.3522, item.longitude!!, 0.0001)
    }
}
