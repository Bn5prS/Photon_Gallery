package com.inferno.gallery.workers

import com.inferno.gallery.data.db.MediaEmbeddingEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException

class WorkerReliabilityTest {

    @Test
    fun ocrEmptyFtsRecovery_triggersAtMostOnceAndNeverLoopsOnTextlessGalleries() {
        assertTrue(
            OcrIndexWorker.shouldRunOneTimeEmptyFtsRecovery(
                alreadyRan = false,
                ftsCount = 0,
                totalIndexed = 50,
                eligibleTotal = 50
            )
        )
        assertFalse(
            "Must NOT loop infinitely once the one-time self-healing check already ran",
            OcrIndexWorker.shouldRunOneTimeEmptyFtsRecovery(
                alreadyRan = true,
                ftsCount = 0,
                totalIndexed = 50,
                eligibleTotal = 50
            )
        )
        assertFalse(
            "Must NOT reset when FTS rows exist",
            OcrIndexWorker.shouldRunOneTimeEmptyFtsRecovery(
                alreadyRan = false,
                ftsCount = 10,
                totalIndexed = 50,
                eligibleTotal = 50
            )
        )
        assertFalse(
            "Must NOT reset when no items were indexed yet",
            OcrIndexWorker.shouldRunOneTimeEmptyFtsRecovery(
                alreadyRan = false,
                ftsCount = 0,
                totalIndexed = 0,
                eligibleTotal = 50
            )
        )
    }

    @Test
    fun smartSearchDecodeClassification_separatesMissingFilesFromTransientErrors() {
        assertEquals(
            MediaEmbeddingEntity.STATUS_FAILED_PERMANENT,
            SmartSearchIndexWorker.classifyDecodeThrowable(FileNotFoundException("gone"))
        )
        assertEquals(
            MediaEmbeddingEntity.STATUS_FAILED_TRANSIENT,
            SmartSearchIndexWorker.classifyDecodeThrowable(SecurityException("denied"))
        )
        assertEquals(
            MediaEmbeddingEntity.STATUS_FAILED_TRANSIENT,
            SmartSearchIndexWorker.classifyDecodeThrowable(IOException("transient io"))
        )
        assertEquals(
            MediaEmbeddingEntity.STATUS_FAILED_TRANSIENT,
            SmartSearchIndexWorker.classifyDecodeThrowable(OutOfMemoryError("oom"))
        )
    }

    @Test
    fun cleanupPendingPHashQuery_skipsKnownUndecodableIdsWithoutExceedingBindLimit() {
        val emptySkippedQuery = PhotoCleanupIndexWorker.buildPendingPHashQuery(emptyList(), limit = 600)
        assertTrue(emptySkippedQuery.sql.contains("pHash IS NULL"))
        assertTrue(emptySkippedQuery.sql.contains("uriString NOT IN (SELECT originalUri FROM vault_media)"))
        assertTrue(emptySkippedQuery.sql.contains("filePath NOT IN (SELECT originalPath FROM vault_media)"))
        assertFalse(emptySkippedQuery.sql.contains("id NOT IN"))
        assertEquals(1, emptySkippedQuery.argCount)

        val skippedIds = (1L..950L).toList() + (1L..50L).toList()
        val query = PhotoCleanupIndexWorker.buildPendingPHashQuery(skippedIds, limit = 600)
        val notInCount = Regex("""id NOT IN \(""").findAll(query.sql).count()
        assertEquals("Expected 3 chunks of <=400 skipped IDs for 950 unique IDs", 3, notInCount)
        assertEquals(1, query.argCount)
    }
}
