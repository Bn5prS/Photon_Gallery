package com.inferno.gallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaQueryBuilderTest {

    @Test
    fun testDocBucketConditions() {
        val result = MediaQueryBuilder.buildMediaConditions(
            bucket = BucketNames.DOC_RECEIPTS,
            filterIndex = 0
        )
        assertTrue(
            "Expected document_classifications subquery condition",
            result.conditions.any { it.contains("document_classifications WHERE category = ?") }
        )
        assertTrue(
            "Expected args to contain DOC_RECEIPTS",
            result.args.contains(BucketNames.DOC_RECEIPTS)
        )
        assertTrue(
            "Expected not hidden condition",
            result.conditions.any { it.contains("cm.bucketName != 'Trash'") }
        )
    }

    @Test
    fun testDocPaymentsConditions() {
        val result = MediaQueryBuilder.buildMediaConditions(
            bucket = BucketNames.DOC_PAYMENTS,
            filterIndex = 0
        )
        assertTrue(
            "Expected document_classifications subquery condition",
            result.conditions.any { it.contains("document_classifications WHERE category = ?") }
        )
        assertTrue(
            "Expected args to contain DOC_PAYMENTS",
            result.args.contains(BucketNames.DOC_PAYMENTS)
        )
    }

    @Test
    fun testSearchTextConditions_withIds() {
        val result = MediaQueryBuilder.buildMediaConditions(
            bucket = BucketNames.SEARCH_TEXT,
            filterIndex = 0,
            ftsIds = listOf("101", "202", "303")
        )
        assertTrue(
            "Expected IN condition for FTS ids",
            result.conditions.any { it == "cm.id IN (101,202,303)" }
        )
        assertTrue(
            "Expected not hidden condition",
            result.conditions.any { it.contains("cm.bucketName != 'Trash'") }
        )
    }

    @Test
    fun testSearchTextConditions_empty() {
        val result = MediaQueryBuilder.buildMediaConditions(
            bucket = BucketNames.SEARCH_TEXT,
            filterIndex = 0,
            ftsIds = emptyList()
        )
        assertTrue(
            "Expected 0-match condition when no FTS ids",
            result.conditions.any { it == "cm.id IN (0)" }
        )
    }

    @Test
    fun testSearchSmartConditions_withIds() {
        val result = MediaQueryBuilder.buildMediaConditions(
            bucket = BucketNames.SEARCH_SMART,
            filterIndex = 0,
            smartIds = listOf("501", "502")
        )
        assertTrue(
            "Expected IN condition for smart ids",
            result.conditions.any { it == "cm.id IN (501,502)" }
        )
        assertTrue(
            "Expected not hidden condition",
            result.conditions.any { it.contains("cm.bucketName != 'Trash'") }
        )
    }

    @Test
    fun testSearchSmartConditions_empty() {
        val result = MediaQueryBuilder.buildMediaConditions(
            bucket = BucketNames.SEARCH_SMART,
            filterIndex = 0,
            smartIds = emptyList()
        )
        assertTrue(
            "Expected 0-match condition when no smart ids",
            result.conditions.any { it == "cm.id IN (0)" }
        )
    }

    @Test
    fun testSearchSmartOrderClause() {
        val orderClause = MediaQueryBuilder.buildOrderClause(
            order = "NewToOld",
            bucket = BucketNames.SEARCH_SMART,
            smartIds = listOf("501", "502")
        )
        assertTrue(
            "Expected CASE ordering for smart search relevance",
            orderClause.contains("ORDER BY CASE cm.id WHEN 501 THEN 0 WHEN 502 THEN 1 ELSE 2 END, cm.id DESC")
        )
    }

    @Test
    fun testLargeIdListsAreChunkedBelowSqliteLimit() {
        val largeIds = (1L..1200L).map { it.toString() }
        val textQuery = MediaQueryBuilder.buildMediaConditions(
            bucket = BucketNames.SEARCH_TEXT,
            filterIndex = 0,
            ftsIds = largeIds
        )
        val idCondition = textQuery.conditions.first { it.contains("cm.id IN") }
        assertTrue("Multiple IN clauses should be OR-joined", idCondition.contains(" OR cm.id IN ("))
        val inClauseCount = Regex("""cm\.id IN \(""").findAll(idCondition).count()
        assertEquals("Expected 3 chunks of <=450 items for 1200 IDs", 3, inClauseCount)

        val favQuery = MediaQueryBuilder.buildMediaConditions(
            bucket = BucketNames.CAMERA,
            filterIndex = 0,
            favIds = largeIds.toSet(),
            albumMediaFilter = AlbumMediaFilter.FAVORITES
        )
        val favCondition = favQuery.conditions.first { it.contains("cm.id IN") }
        assertTrue("Album FAVORITES filter should chunk large ID sets", favCondition.contains(" OR cm.id IN ("))
    }

    @Test
    fun testLargeExcludedFoldersListIsChunked() {
        val excluded = (1..950).map { "Folder_$it" }.toSet()
        val query = MediaQueryBuilder.buildMediaConditions(
            bucket = BucketNames.ALL,
            filterIndex = 0,
            excluded = excluded
        )
        val notInConditions = query.conditions.filter { it.startsWith("cm.bucketName NOT IN (") }
        assertEquals("Expected 3 chunked NOT IN clauses for 950 excluded folders", 3, notInConditions.size)
        assertEquals(950, query.args.size)
    }

    @Test
    fun testDocBucketExcludesExcludedFolders() {
        val result = MediaQueryBuilder.buildMediaConditions(
            bucket = BucketNames.DOC_RECEIPTS,
            filterIndex = 0,
            excluded = setOf("PrivateDocs", "WorkHidden")
        )
        assertTrue(
            "Excluded folders must still apply inside doc:* buckets",
            result.conditions.any { it == "cm.bucketName NOT IN (?,?)" }
        )
        assertTrue(result.args.contains("PrivateDocs"))
        assertTrue(result.args.contains("WorkHidden"))
    }

    @Test
    fun testPlaceBucketExcludesTrashAndExcludedFolders() {
        val result = MediaQueryBuilder.buildMediaConditions(
            bucket = "place:Tokyo",
            filterIndex = 0,
            excluded = setOf("HiddenTrip")
        )
        assertTrue(
            "place:* query must exclude Trash items",
            result.conditions.any { it.contains("cm.bucketName != 'Trash'") }
        )
        assertTrue(
            "place:* query must exclude user-excluded folders",
            result.conditions.any { it == "cm.bucketName NOT IN (?)" }
        )
        assertTrue(result.args.contains("HiddenTrip"))
        assertTrue(
            "place:* query must exclude vault items by URI and path",
            result.conditions.any { it.contains("originalUri") } &&
                result.conditions.any { it.contains("originalPath") }
        )
    }
}
