package com.inferno.gallery.workers.utils

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ScanQueueTest {

    @Test
    fun picksUpPhotosAddedDuringTheScan_andNeverRepeatsOne() = runBlocking {
        // 2 could not be read, so the database still lists it. 4 and 5 arrive while the scan runs.
        val reloads = ArrayDeque(listOf(listOf(2L, 4L), listOf(2L, 5L), listOf(2L)))
        val queue = ScanQueue(listOf(1L, 2L, 3L), { it }) { reloads.removeFirst() }
        val scanned = generateSequence { runBlocking { queue.next() } }.toList()
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), scanned)
        assertEquals(2, queue.added)
    }
}
