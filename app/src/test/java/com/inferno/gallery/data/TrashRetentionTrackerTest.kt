package com.inferno.gallery.data

import com.inferno.gallery.data.TrashRetentionTracker.TrashEvaluationOutcome
import com.inferno.gallery.data.TrashRetentionTracker.TrashMediaStoreStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class TrashRetentionTrackerTest {

    private val daySec = 86_400L

    @Test
    fun evaluateTrashItem_neverDeletesOldPhotoNewlyMovedToTrash() {
        val nowSec = 1_800_000_000L
        // Even if the underlying photo's file dateModified was years ago, it was trashed only 2 days ago
        val twoDaysAgo = nowSec - 2L * daySec

        val firstObserved = TrashRetentionTracker.evaluateTrashItem(
            nowSec = nowSec,
            retentionDays = 30,
            recordedTrashedAtSec = null,
            mediaStoreStatus = TrashMediaStoreStatus(
                existsInMediaStore = true,
                isTrashed = true,
                dateExpiresSec = nowSec + 28L * daySec
            ),
            fileExistsOnDisk = true
        )
        assertEquals(TrashEvaluationOutcome.KEEP_NOT_EXPIRED, firstObserved)

        val withinWindow = TrashRetentionTracker.evaluateTrashItem(
            nowSec = nowSec,
            retentionDays = 30,
            recordedTrashedAtSec = twoDaysAgo,
            mediaStoreStatus = TrashMediaStoreStatus(
                existsInMediaStore = true,
                isTrashed = true,
                dateExpiresSec = nowSec + 28L * daySec
            ),
            fileExistsOnDisk = true
        )
        assertEquals(TrashEvaluationOutcome.KEEP_NOT_EXPIRED, withinWindow)
    }

    @Test
    fun evaluateTrashItem_deletesOnceRecordedRetentionElapsesOrMediaStoreExpires() {
        val nowSec = 1_800_000_000L

        val expiredByRetention = TrashRetentionTracker.evaluateTrashItem(
            nowSec = nowSec,
            retentionDays = 7,
            recordedTrashedAtSec = nowSec - 7L * daySec,
            mediaStoreStatus = TrashMediaStoreStatus(
                existsInMediaStore = true,
                isTrashed = true,
                dateExpiresSec = nowSec + 23L * daySec
            ),
            fileExistsOnDisk = true
        )
        assertEquals(TrashEvaluationOutcome.DELETE_EXPIRED, expiredByRetention)

        val expiredBySystem = TrashRetentionTracker.evaluateTrashItem(
            nowSec = nowSec,
            retentionDays = 60,
            recordedTrashedAtSec = nowSec - 29L * daySec,
            mediaStoreStatus = TrashMediaStoreStatus(
                existsInMediaStore = true,
                isTrashed = true,
                dateExpiresSec = nowSec - 1L
            ),
            fileExistsOnDisk = true
        )
        assertEquals(TrashEvaluationOutcome.DELETE_EXPIRED, expiredBySystem)
    }

    @Test
    fun evaluateTrashItem_skipsExternallyRestoredAndPrunesOnlyConfirmedOrphans() {
        val nowSec = 1_800_000_000L

        val restored = TrashRetentionTracker.evaluateTrashItem(
            nowSec = nowSec,
            retentionDays = 30,
            recordedTrashedAtSec = nowSec - 40L * daySec,
            mediaStoreStatus = TrashMediaStoreStatus(
                existsInMediaStore = true,
                isTrashed = false,
                dateExpiresSec = null
            ),
            fileExistsOnDisk = true
        )
        assertEquals(TrashEvaluationOutcome.SKIP_RESTORED_EXTERNALLY, restored)

        val confirmedOrphan = TrashRetentionTracker.evaluateTrashItem(
            nowSec = nowSec,
            retentionDays = 30,
            recordedTrashedAtSec = nowSec - 1L * daySec,
            mediaStoreStatus = TrashMediaStoreStatus(
                existsInMediaStore = false,
                isTrashed = false,
                dateExpiresSec = null
            ),
            fileExistsOnDisk = false
        )
        assertEquals(TrashEvaluationOutcome.PRUNE_MISSING_ORPHAN, confirmedOrphan)

        val stillOnDisk = TrashRetentionTracker.evaluateTrashItem(
            nowSec = nowSec,
            retentionDays = 30,
            recordedTrashedAtSec = nowSec - 1L * daySec,
            mediaStoreStatus = TrashMediaStoreStatus(
                existsInMediaStore = false,
                isTrashed = false,
                dateExpiresSec = null
            ),
            fileExistsOnDisk = true
        )
        assertEquals(TrashEvaluationOutcome.KEEP_NOT_EXPIRED, stillOnDisk)
    }
}
