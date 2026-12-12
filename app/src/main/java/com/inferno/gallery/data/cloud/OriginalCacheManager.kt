package com.inferno.gallery.data.cloud

import android.content.Context
import com.inferno.gallery.data.db.DatabaseProvider
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Pure LRU eviction planner extracted for JVM unit testing.
 */
object OriginalCacheEvictionPlanner {
    data class CacheEntry(
        val cloudId: String,
        val sizeBytes: Long,
        val lastAccessedAt: Long,
        val isPinned: Boolean
    )

    /**
     * Selects the oldest-accessed non-pinned entries to evict so total cache size fits within [maxBytes].
     * Pinned entries are NEVER selected for eviction.
     */
    fun selectForEviction(entries: List<CacheEntry>, maxBytes: Long): List<CacheEntry> {
        val currentTotal = entries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (currentTotal <= maxBytes) return emptyList()

        val evictable = entries
            .filter { !it.isPinned }
            .sortedBy { it.lastAccessedAt }

        val toEvict = mutableListOf<CacheEntry>()
        var remaining = currentTotal
        for (entry in evictable) {
            if (remaining <= maxBytes) break
            toEvict.add(entry)
            remaining -= entry.sizeBytes.coerceAtLeast(0L)
        }
        return toEvict
    }
}

/**
 * Manages the LRU cache of downloaded full-resolution originals in `<cacheDir>/cloud_originals/`.
 *
 * SAFETY INVARIANTS:
 * - Completely isolated from persistent previews (`<filesDir>/cloud_previews/`).
 * - Automatic LRU eviction NEVER deletes persistent previews and NEVER evicts pinned items.
 */
class OriginalCacheManager private constructor(private val appContext: Context) {

    companion object {
        const val ORIGINALS_CACHE_DIR = "cloud_originals"

        @Volatile
        private var INSTANCE: OriginalCacheManager? = null

        fun getInstance(context: Context): OriginalCacheManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: OriginalCacheManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val mutex = Mutex()
    private val db get() = DatabaseProvider.getDatabase(appContext)
    private val settingsRepo get() = CloudSettingsRepository.getInstance(appContext)
    private val cachedFilesByCloudId = ConcurrentHashMap<String, File>()
    private val indexWarmed = AtomicBoolean(false)

    val cacheDir: File
        get() = File(appContext.cacheDir, ORIGINALS_CACHE_DIR).apply { mkdirs() }

    /**
     * Populates the in-memory cloudId -> cached File index in a single directory scan on IO,
     * enabling instant, main-thread-safe [peekCachedOriginal] lookups when opening the viewer.
     */
    suspend fun warmIndex() = withContext(Dispatchers.IO) {
        if (!indexWarmed.compareAndSet(false, true)) return@withContext
        val dir = File(appContext.cacheDir, ORIGINALS_CACHE_DIR)
        if (!dir.exists() || !dir.isDirectory) return@withContext
        dir.listFiles()?.forEach { file ->
            if (file.isFile && !file.name.endsWith(".part") && file.length() > 0L) {
                val cloudId = file.name.substringBeforeLast('.', "")
                if (cloudId.isNotEmpty()) {
                    cachedFilesByCloudId[cloudId] = file
                }
            }
        }
    }

    /**
     * Zero-DB, O(1) in-memory lookup for a cached full-resolution original.
     * Safe to call on the main thread during initial Compose composition so the viewer
     * opens the full-quality image on frame 1 without flashing the low-res preview.
     */
    fun peekCachedOriginal(cloudId: String): File? {
        val file = cachedFilesByCloudId[cloudId] ?: return null
        if (file.exists() && file.isFile && file.length() > 0L) {
            return file
        }
        cachedFilesByCloudId.remove(cloudId, file)
        return null
    }

    fun targetFileFor(cloudId: String, fileName: String): File {
        val ext = fileName.substringAfterLast('.', "").lowercase()
            .takeIf { it.length in 1..6 && it.all(Char::isLetterOrDigit) } ?: "bin"
        return File(cacheDir, "$cloudId.$ext")
    }

    /**
     * Returns the cached original file if present and non-empty, updating LRU access timestamp.
     */
    suspend fun getCachedOriginal(entity: CloudMediaEntity): File? = withContext(Dispatchers.IO) {
        val path = entity.cachedOriginalPath ?: return@withContext null
        val file = File(path)
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            cachedFilesByCloudId.remove(entity.cloudId)
            db.cloudMediaDao().updateCachedOriginal(entity.cloudId, null, 0L, 0L)
            return@withContext null
        }
        cachedFilesByCloudId[entity.cloudId] = file
        db.cloudMediaDao().touchCachedOriginal(entity.cloudId, System.currentTimeMillis())
        file
    }

    /**
     * Registers a freshly downloaded original in the cache index and enforces LRU budget.
     */
    suspend fun registerCachedOriginal(cloudId: String, file: File) = withContext(Dispatchers.IO) {
        if (file.exists() && file.isFile && file.length() > 0L) {
            cachedFilesByCloudId[cloudId] = file
        }
        val now = System.currentTimeMillis()
        db.cloudMediaDao().updateCachedOriginal(
            cloudId = cloudId,
            path = file.absolutePath,
            sizeBytes = file.length(),
            accessedAt = now
        )
        enforceMaxSize()
    }

    /**
     * Evicts least-recently-used non-pinned originals until cache usage is <= configured limit.
     * Returns total bytes freed.
     */
    suspend fun enforceMaxSize(maxBytesOverride: Long? = null): Long = mutex.withLock {
        withContext(Dispatchers.IO) {
            val maxBytes = maxBytesOverride ?: (settingsRepo.getSettings().maxOriginalCacheMb.toLong() * 1024L * 1024L)
            val allCached = db.cloudMediaDao().getAllCachedOriginals()

            val entries = allCached.mapNotNull { entity ->
                val p = entity.cachedOriginalPath ?: return@mapNotNull null
                val f = File(p)
                if (!f.exists()) {
                    db.cloudMediaDao().updateCachedOriginal(entity.cloudId, null, 0L, 0L)
                    return@mapNotNull null
                }
                OriginalCacheEvictionPlanner.CacheEntry(
                    cloudId = entity.cloudId,
                    sizeBytes = f.length(),
                    lastAccessedAt = entity.cachedLastAccessedAt,
                    isPinned = entity.isPinned
                )
            }

            val toEvict = OriginalCacheEvictionPlanner.selectForEviction(entries, maxBytes)
            var freed = 0L
            for (victim in toEvict) {
                val entity = allCached.firstOrNull { it.cloudId == victim.cloudId } ?: continue
                val file = entity.cachedOriginalPath?.let { File(it) }
                if (file != null && file.exists()) {
                    val len = file.length()
                    if (file.delete()) {
                        freed += len
                    }
                }
                db.cloudMediaDao().updateCachedOriginal(entity.cloudId, null, 0L, 0L)
                cachedFilesByCloudId.remove(entity.cloudId)
            }
            freed
        }
    }

    /**
     * Manually clears non-pinned cached originals (and any orphan `.part` files).
     * NEVER touches persistent WebP previews in `<filesDir>/cloud_previews/`.
     */
    suspend fun clearCache(includePinned: Boolean = false): Long = mutex.withLock {
        withContext(Dispatchers.IO) {
            var freed = 0L
            val items = if (includePinned) {
                db.cloudMediaDao().getAllCachedOriginals()
            } else {
                db.cloudMediaDao().getEvictableCachedOriginals()
            }
            val keepPaths = HashSet<String>()
            if (!includePinned) {
                db.cloudMediaDao().getPinnedItems()
                    .mapNotNull { it.cachedOriginalPath }
                    .forEach { keepPaths.add(it) }
            }

            for (item in items) {
                val path = item.cachedOriginalPath ?: continue
                val file = File(path)
                if (file.exists()) {
                    val len = file.length()
                    if (file.delete()) freed += len
                }
                db.cloudMediaDao().updateCachedOriginal(item.cloudId, null, 0L, 0L)
                cachedFilesByCloudId.remove(item.cloudId)
            }

            // Also clean orphan files inside cacheDir/cloud_originals not referenced by pinned items
            cacheDir.listFiles()?.forEach { f ->
                if (f.isFile && f.absolutePath !in keepPaths) {
                    val len = f.length()
                    if (f.delete()) {
                        freed += len
                        val cid = f.name.substringBeforeLast('.', "")
                        if (cid.isNotEmpty()) cachedFilesByCloudId.remove(cid)
                    }
                }
            }
            freed
        }
    }

    fun computeCacheDirectoryBytes(): Long {
        return cacheDir.listFiles()
            ?.filter { it.isFile }
            ?.sumOf { it.length() }
            ?: 0L
    }
}
