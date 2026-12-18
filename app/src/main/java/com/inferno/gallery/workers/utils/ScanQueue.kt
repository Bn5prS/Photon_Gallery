package com.inferno.gallery.workers.utils

/**
 * Work list of one scan. Once [first] is done it asks [reload] for photos that arrived meanwhile,
 * because WorkManager drops their own scan request (KEEP) while this scan is running.
 * Every id is handed out once, so photos that fail cannot loop.
 */
class ScanQueue<T>(
    first: List<T>,
    private val id: (T) -> Long,
    private val reload: suspend () -> List<T>
) {
    private val seen = first.mapTo(HashSet(), id)
    private val queue = ArrayDeque(first)

    /** How many photos joined after the scan started. */
    @Volatile
    var added = 0
        private set

    suspend fun next(): T? {
        if (queue.isEmpty()) {
            val arrived = reload().filter { seen.add(id(it)) }
            added += arrived.size
            queue.addAll(arrived)
        }
        return queue.removeFirstOrNull()
    }
}
