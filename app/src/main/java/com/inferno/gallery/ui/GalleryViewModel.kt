@file:OptIn(ExperimentalCoroutinesApi::class)

package com.inferno.gallery.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.filter
import androidx.paging.insertSeparators
import androidx.paging.map
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.inferno.gallery.R
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.ExcludedFolderMatcher
import com.inferno.gallery.data.FolderTreeNode
import com.inferno.gallery.data.IndexingProgressManager
import com.inferno.gallery.data.MediaQueryBuilder
import com.inferno.gallery.data.MediaUriUtils
import com.inferno.gallery.data.NativeTimelineItem
import com.inferno.gallery.data.PhotoQualityCache
import com.inferno.gallery.data.PhotoStackIndex
import com.inferno.gallery.data.SearchFilterState
import com.inferno.gallery.data.SimilarCandidate
import com.inferno.gallery.data.SimilarPhotoAnalyzer
import com.inferno.gallery.data.SimilarPhotoClusterer
import com.inferno.gallery.data.ai.AiIndexingFeature
import com.inferno.gallery.data.ai.AiIndexingSupport
import com.inferno.gallery.data.ai.SmartSearchEngine
import com.inferno.gallery.data.albumCustomCoversFlow
import com.inferno.gallery.data.albumCustomShapesFlow
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.data.db.CoreMediaProjection
import com.inferno.gallery.data.db.MediaFaceQuality
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.data.recentSearchesFlow
import com.inferno.gallery.data.removeAlbumCustomCover
import com.inferno.gallery.ui.editor.engine.ImageExportWorker
import com.inferno.gallery.ui.editor.model.CropState
import com.inferno.gallery.ui.editor.model.TuneValues
import com.inferno.gallery.ui.utils.ImageCacheEvictor
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class GalleryItem(
    val id: String,
    val uri: Uri,
    val bucketName: String,
    val dateAdded: Long,
    val size: Long,
    val name: String,
    val dateModified: Long,
    val path: String,
    val isVideo: Boolean = false,
    val durationMs: Long? = null,
    val searchScore: Float? = null,
    /** Pre-computed on IO: whether the local file exists on disk. */
    val localExists: Boolean = true,
    /** Pre-computed on IO: the URI to use for thumbnail loading. */
    val resolvedUri: Uri = uri,
    val pHash: Long? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val fileHash: String? = null,
    val matchType: String? = null,
    val matchSnippet: String? = null,
    val uriString: String = uri.toString(),
    val stackCount: Int = 1
)

@Immutable
data class SmartSearchStatus(
    val modelDownloaded: Boolean,
    val isIndexing: Boolean,
    val indexedCount: Int,
    val totalCount: Int,
    val isModelDownloading: Boolean = false,
    val modelDownloadProgress: Int = 0
)

sealed class GalleryListItem {
    data class Item(val galleryItem: GalleryItem) : GalleryListItem()
    data class Header(val title: String, val id: String = title) : GalleryListItem()
}

internal fun mapMediaFaceQualities(rows: List<MediaFaceQuality>): Map<String, Float> =
    rows.associate { it.mediaId.toString() to it.maxQuality }

/**
 * Stable wrapper around the current selection set.
 *
 * `kotlin.collections.Set` is an unstable Compose type, so passing a raw `Set<String>` into
 * the grid made [com.inferno.gallery.ui.components.PhotonGrid] permanently unskippable under
 * strong skipping: every selection tick rebuilt the set, so all ~100 visible cells
 * re-subcomposed — 60x/second during drag-select. Instances are replaced (never mutated) on
 * each selection change, so equality is content-based and skipping is correct.
 */
@Immutable
data class StableUriSet(val uris: Set<String>) {
    val isEmpty: Boolean get() = uris.isEmpty()
    operator fun contains(uri: String): Boolean = uris.contains(uri)
    companion object {
        val Empty = StableUriSet(emptySet())
    }
}

enum class SortOrder {
    NewToOld,
    OldToNew,
    DateModifiedNewToOld,
    DateModifiedOldToNew,
    SmallToBig,
    BigToSmall,
    NameAsc,
    NameDesc,
    CountDesc,
    CountAsc
}

enum class ViewMode {
    Immersive,
    Grouped
}

enum class TimelineGroupBy {
    Day,
    Month,
    Year
}

@Immutable
data class AlbumBucket(
    val bucketName: String,
    val coverUri: Uri,
    val itemCount: Int,
    val totalSizeBytes: Long = 0L,
    val maxDate: Long = 0L,
    val coverUris: List<Uri> = emptyList(),
    val defaultCoverUri: Uri = coverUri
)

@Immutable
data class DuplicateGroup(
    val fileHash: String,
    val items: List<GalleryItem>
)

@Immutable
data class SimilarPhotoItem(
    val item: GalleryItem,
    val sharpness: Float,
    val pixelCount: Long,
    val isBestShot: Boolean
)

@Immutable
data class SimilarPhotoGroup(
    val id: String,
    val items: List<SimilarPhotoItem>,
    val isBurst: Boolean,
    val similarityPct: Int
)

@Immutable
data class BlurryPhotoItem(
    val item: GalleryItem,
    val sharpness: Float,
    val pixelCount: Long
)

sealed class DuplicateScanState {
    data object Idle : DuplicateScanState()
    data class Scanning(val processed: Int, val total: Int, val stage: String = "") : DuplicateScanState()
    data object Done : DuplicateScanState()
}

class GalleryViewModel(application: Application) : GalleryStateBase(application) {
    init { bootstrapGallery1() }

    /**
     * Executes an immediate, sub-second fast synchronization on Dispatchers.IO.
     * When Room is empty (e.g. fresh install after permissions granted), this
     * queries MediaStore directly and bulk-inserts all entries into Room in ~200ms,
     * immediately populating the timeline without waiting 5-10s for WorkManager.
     */

    /**
     * Resolves localExists and resolvedUri for a GalleryItem.
     */

    // ── Shared SQL Query Builder ──
    // Delegates to MediaQueryBuilder for testability

    internal fun buildOrderClause(order: SortOrder, bucket: String?, smartIds: List<String>): String =
        MediaQueryBuilder.buildOrderClause(order.name, bucket, smartIds)

    // ── Excluded Folders & Path Rules ──
    init { bootstrapGallery2() }

    /**
     * Fast synchronous summary of how many collapsed Photo Stacks and total photos are represented
     * by [selectedUris] on the active screen. Used by the deletion confirmation dialog to display
     * an accurate photo count and multi-photo stack warning with zero UI latency.
     */

    /**
     * Expands [selectedUris] so that when Photo Stacks are actively collapsed on the main timeline,
     * selecting any stack cover resolves to the URIs of ALL member photos in that stack instead of
     * only the single cover photo. Standalone items and non-collapsed screens pass through unchanged.
     */

    fun getCachedTimelineItems(bucket: String?): List<NativeTimelineItem> =
        nativeTimelineRepository.getCachedItems(bucket)

    val isNativeTimelineLoading: StateFlow<Boolean> =
        nativeTimelineRepository.isLoading

    val isNativeTimelineLoaded: StateFlow<Boolean> =
        nativeTimelineRepository.isInitialLoaded

    internal val _ftsSearchResults = MutableStateFlow<List<GalleryItem>>(emptyList())
    val ftsSearchResults: StateFlow<List<GalleryItem>> = _ftsSearchResults.asStateFlow()

    internal val _smartSearchResults = MutableStateFlow<List<GalleryItem>>(emptyList())
    val smartSearchResults: StateFlow<List<GalleryItem>> = _smartSearchResults.asStateFlow()

    init { bootstrapGallery3() }

    private fun calculateRotatedOrientation(currentOrient: Int, degrees: Int): Int {
        val normDegrees = ((degrees % 360) + 360) % 360
        return when (normDegrees) {
            90 -> when (currentOrient) {
                ExifInterface.ORIENTATION_NORMAL -> ExifInterface.ORIENTATION_ROTATE_90
                ExifInterface.ORIENTATION_ROTATE_90 -> ExifInterface.ORIENTATION_ROTATE_180
                ExifInterface.ORIENTATION_ROTATE_180 -> ExifInterface.ORIENTATION_ROTATE_270
                ExifInterface.ORIENTATION_ROTATE_270 -> ExifInterface.ORIENTATION_NORMAL
                else -> ExifInterface.ORIENTATION_ROTATE_90
            }

            180 -> when (currentOrient) {
                ExifInterface.ORIENTATION_NORMAL -> ExifInterface.ORIENTATION_ROTATE_180
                ExifInterface.ORIENTATION_ROTATE_180 -> ExifInterface.ORIENTATION_NORMAL
                ExifInterface.ORIENTATION_ROTATE_90 -> ExifInterface.ORIENTATION_ROTATE_270
                ExifInterface.ORIENTATION_ROTATE_270 -> ExifInterface.ORIENTATION_ROTATE_90
                else -> ExifInterface.ORIENTATION_ROTATE_180
            }

            270 -> when (currentOrient) {
                ExifInterface.ORIENTATION_NORMAL -> ExifInterface.ORIENTATION_ROTATE_270
                ExifInterface.ORIENTATION_ROTATE_270 -> ExifInterface.ORIENTATION_ROTATE_180
                ExifInterface.ORIENTATION_ROTATE_180 -> ExifInterface.ORIENTATION_ROTATE_90
                ExifInterface.ORIENTATION_ROTATE_90 -> ExifInterface.ORIENTATION_NORMAL
                else -> ExifInterface.ORIENTATION_ROTATE_270
            }

            else -> currentOrient
        }
    }

    fun rotateMedia(
        context: android.content.Context,
        item: GalleryItem,
        degrees: Int,
        onSecurityException: (android.app.PendingIntent) -> Unit,
        onSuccess: () -> Unit = {}
    ) {
        val normDegrees = ((degrees % 360) + 360) % 360
        if (normDegrees == 0) {
            onSuccess()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            var success = false
            val uri = item.uri
            try {
                val isJpegOrHeic = item.name.endsWith(".jpg", ignoreCase = true) ||
                    item.name.endsWith(".jpeg", ignoreCase = true) ||
                    item.name.endsWith(".heic", ignoreCase = true) ||
                    item.name.endsWith(".webp", ignoreCase = true)

                if (isJpegOrHeic) {
                    val filePath = if (item.path.isNotBlank()) {
                        item.path
                    } else {
                        try {
                            context.contentResolver.query(
                                uri,
                                arrayOf(android.provider.MediaStore.Images.Media.DATA),
                                null, null, null
                            )?.use { cursor ->
                                if (cursor.moveToFirst()) {
                                    val idx = cursor.getColumnIndex(android.provider.MediaStore.Images.Media.DATA)
                                    if (idx >= 0) cursor.getString(idx) else null
                                } else null
                            }
                        } catch (_: Exception) { null }
                    }

                    val file = if (!filePath.isNullOrBlank()) File(filePath) else null
                    val hasAllFilesAccess = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && android.os.Environment.isExternalStorageManager()
                    val canWriteDirectly = file != null && file.exists() && (hasAllFilesAccess || file.canWrite())

                    if (canWriteDirectly && file != null) {
                        try {
                            val exif = ExifInterface(file)
                            val currentOrient = exif.getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )
                            val newOrient = calculateRotatedOrientation(currentOrient, normDegrees)
                            exif.setAttribute(ExifInterface.TAG_ORIENTATION, newOrient.toString())
                            exif.saveAttributes()
                            success = true
                        } catch (_: Exception) {}
                    }

                    if (!success) {
                        try {
                            val pfd = context.contentResolver.openFileDescriptor(uri, "rw")
                            if (pfd != null) {
                                pfd.use { fd ->
                                    val exif = ExifInterface(fd.fileDescriptor)
                                    val currentOrient = exif.getAttributeInt(
                                        ExifInterface.TAG_ORIENTATION,
                                        ExifInterface.ORIENTATION_NORMAL
                                    )
                                    val newOrient = calculateRotatedOrientation(currentOrient, normDegrees)
                                    exif.setAttribute(ExifInterface.TAG_ORIENTATION, newOrient.toString())
                                    exif.saveAttributes()
                                    success = true
                                }
                            }
                        } catch (sec: SecurityException) {
                            throw sec
                        } catch (_: Exception) {
                            // Fall back to bitmap rotation
                        }
                    }
                }

                if (!success) {
                    val exportResult = ImageExportWorker.exportImage(
                        context = context,
                        sourceUri = uri,
                        cropState = CropState(rotation = normDegrees),
                        tuneValues = TuneValues(),
                        overwrite = true
                    )
                    success = exportResult.isSuccess
                }

                if (success) {
                    val now = System.currentTimeMillis() / 1000
                    val cv = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.DATE_MODIFIED, now)
                    }
                    try {
                        context.contentResolver.update(uri, cv, null, null)
                    } catch (_: Exception) {}

                    // Update Room DB dateModified so timeline & paging detect modification
                    database.mediaDao().updateDateModifiedByUri(uri.toString(), now)
                    item.id.toLongOrNull()?.let { idLong ->
                        database.mediaDao().updateDateModifiedById(idLong, now)
                    }

                    // Invalidate grid thumbnail cache entries across Coil and notify MediaScanner
                    ImageCacheEvictor.evictMedia(context, uri, explicitId = item.id)

                    withContext(Dispatchers.Main) {
                        onSuccess()
                    }
                }
            } catch (securityException: SecurityException) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && !android.os.Environment.isExternalStorageManager()) {
                    try {
                        val manageIntent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = android.net.Uri.parse("package:${context.packageName}")
                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(manageIntent)
                        return@launch
                    } catch (_: Exception) {}
                }
                val recoverable = securityException as? android.app.RecoverableSecurityException
                if (recoverable != null) {
                    withContext(Dispatchers.Main) {
                        onSecurityException(recoverable.userAction.actionIntent)
                    }
                } else {
                    val pendingIntent = android.provider.MediaStore.createWriteRequest(context.contentResolver, listOf(item.uri))
                    withContext(Dispatchers.Main) {
                        onSecurityException(pendingIntent)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    val app = getApplication<Application>()
                    showToast(app.getString(R.string.toast_error_rotating, e.message ?: app.getString(R.string.err_unknown)))
                }
            }
        }
    }

    internal val _gridCellsCount = MutableStateFlow(4)
    val gridCellsCount: StateFlow<Int> = _gridCellsCount.asStateFlow()

    internal var saveGridCellsJob: Job? = null

    init { bootstrapGallery4() }

    val thumbnailCornerRadius: StateFlow<Float> = settingsRepository.thumbnailCornerRadiusFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0f
    )

    internal val _selectedUris = MutableStateFlow<Set<String>>(emptySet())
    val selectedUris: StateFlow<Set<String>> = _selectedUris.asStateFlow()

    val isSelectionMode: StateFlow<Boolean> = _selectedUris.map { it.isNotEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    internal var baseSelectedUris = emptySet<String>()
    internal val _draggedUris = MutableStateFlow<Set<String>>(emptySet())
    internal var dragSelecting = true
    internal val _isDragSelecting = MutableStateFlow(false)
    val isDragSelecting: StateFlow<Boolean> = _isDragSelecting.asStateFlow()

    fun isCoverValid(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val uri = Uri.parse(uriString)
        return try {
            when (uri.scheme) {
                "file" -> {
                    val path = uri.path ?: return false
                    File(path).exists()
                }

                "content" -> {
                    getApplication<Application>().contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
                }

                else -> false
            }
        } catch (e: Exception) {
            false
        }
    }

    val albumCustomCovers: StateFlow<Map<String, String>> = settingsRepository.albumCustomCoversFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val albumCustomShapes: StateFlow<Map<String, String>> = settingsRepository.albumCustomShapesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val showEmptyAlbums: StateFlow<Boolean> = settingsRepository.showEmptyAlbumsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    internal val _emptyAlbumsRefreshTrigger = MutableStateFlow(0L)

    val allAlbums: StateFlow<List<AlbumBucket>> = combine(
        database.mediaDao().observeBuckets(),
        albumSortOrder,
        combine(excludedFolders, excludedPathRules) { e, ep -> e to ep },
        settingsRepository.showHiddenAlbumsFlow,
        combine(
            settingsRepository.showEmptyAlbumsFlow,
            settingsRepository.albumCustomCoversFlow,
            _emptyAlbumsRefreshTrigger
        ) { showEmpty, customCovers, _ ->
            Pair(showEmpty, customCovers)
        }
    ) { buckets, order, (excluded, excludedPaths), showHidden, (showEmpty, customCovers) ->
        val excludedKeywords = setOf(BucketNames.TRASH, BucketNames.ALL, BucketNames.FAVORITES)

        val existingBuckets = buckets.filter { bucket ->
            !excludedKeywords.contains(bucket.bucketName) &&
                !excluded.contains(bucket.bucketName) &&
                !ExcludedFolderMatcher.matchesFilePath(bucket.sampleFilePath, excludedPaths) &&
                (showHidden || !bucket.bucketName.startsWith("."))
        }.map { b ->
            val defaultUri = if (b.coverUriString != null) Uri.parse(b.coverUriString) else Uri.EMPTY
            val customUriString = customCovers[b.bucketName]
            val customUri = if (customUriString != null && isCoverValid(customUriString)) {
                Uri.parse(customUriString)
            } else {
                if (customUriString != null) {
                    viewModelScope.launch(Dispatchers.IO) {
                        settingsRepository.removeAlbumCustomCover(b.bucketName)
                    }
                }
                null
            }
            AlbumBucket(
                bucketName = b.bucketName,
                coverUri = customUri ?: defaultUri,
                itemCount = b.itemCount,
                totalSizeBytes = b.totalSizeBytes,
                maxDate = b.maxDate,
                defaultCoverUri = defaultUri
            )
        }.toMutableList()

        if (showEmpty) {
            val existingNames = buckets.map { it.bucketName }.toSet()
            val emptyDirs = scanEmptyAlbumDirectories(showHidden, existingNames)
            for (dir in emptyDirs) {
                if (!excludedKeywords.contains(dir.name) &&
                    !excluded.contains(dir.name) &&
                    (showHidden || !dir.name.startsWith("."))
                ) {
                    val customUriString = customCovers[dir.name]
                    val customUri = if (customUriString != null && isCoverValid(customUriString)) {
                        Uri.parse(customUriString)
                    } else null

                    existingBuckets.add(
                        AlbumBucket(
                            bucketName = dir.name,
                            coverUri = customUri ?: Uri.EMPTY,
                            itemCount = 0,
                            totalSizeBytes = 0L,
                            maxDate = dir.lastModified() / 1000L,
                            defaultCoverUri = Uri.EMPTY
                        )
                    )
                }
            }
        }

        val sortedBuckets = when (order) {
            SortOrder.NewToOld -> existingBuckets.sortedByDescending { it.maxDate }
            SortOrder.OldToNew -> existingBuckets.sortedBy { it.maxDate }
            SortOrder.DateModifiedNewToOld -> existingBuckets.sortedByDescending { it.maxDate }
            SortOrder.DateModifiedOldToNew -> existingBuckets.sortedBy { it.maxDate }
            SortOrder.SmallToBig -> existingBuckets.sortedBy { it.totalSizeBytes }
            SortOrder.BigToSmall -> existingBuckets.sortedByDescending { it.totalSizeBytes }
            SortOrder.NameAsc -> existingBuckets.sortedBy { it.bucketName.lowercase() }
            SortOrder.NameDesc -> existingBuckets.sortedByDescending { it.bucketName.lowercase() }
            SortOrder.CountDesc -> existingBuckets.sortedByDescending { it.itemCount }
            SortOrder.CountAsc -> existingBuckets.sortedBy { it.itemCount }
        }

        sortedBuckets
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // All bucket names for the Settings "Excluded Folders" UI (includes all folders)
    val folderTreeNodes: StateFlow<List<FolderTreeNode>> = database.mediaDao().observeBuckets()
        .map { buckets ->
            val dirCounts = linkedMapOf<String, Int>()
            for (b in buckets) {
                if (b.bucketName == "Trash") continue
                val dir = ExcludedFolderMatcher.parentDirectoryOf(b.sampleFilePath)
                if (dir.isNotEmpty()) {
                    dirCounts[dir] = (dirCounts[dir] ?: 0) + b.itemCount
                }
            }
            ExcludedFolderMatcher.buildFolderTree(dirCounts)
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Bucket names whose directory falls under any excluded parent-folder path rule (#92)
    val excludedBucketNamesByPath: StateFlow<Set<String>> = combine(
        database.mediaDao().observeBuckets(),
        settingsRepository.excludedPathRulesFlow
    ) { buckets, rules ->
        if (rules.isEmpty()) return@combine emptySet()
        buckets.asSequence()
            .filter { b ->
                val dir = ExcludedFolderMatcher.parentDirectoryOf(b.sampleFilePath)
                dir.isNotEmpty() && ExcludedFolderMatcher.matchesDirectory(dir, rules)
            }
            .map { it.bucketName }
            .toSet()
    }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val allBucketNames: StateFlow<List<String>> = combine(
        database.mediaDao().observeBuckets(),
        settingsRepository.showHiddenAlbumsFlow,
        settingsRepository.showEmptyAlbumsFlow,
        _emptyAlbumsRefreshTrigger
    ) { buckets, showHidden, showEmpty, _ ->
        val bucketNames = buckets.map { it.bucketName }
            .filter { it != "Trash" && (showHidden || !it.startsWith(".")) }
            .toMutableSet()

        if (showEmpty) {
            val emptyDirs = scanEmptyAlbumDirectories(showHidden, bucketNames)
            emptyDirs.forEach { bucketNames.add(it.name) }
        }

        bucketNames.distinct().sorted()
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val duplicates: StateFlow<List<DuplicateGroup>> = combine(
        database.mediaDao().observeExactDuplicates(),
        excludedFolders,
        excludedPathRules
    ) { entities, excluded, excludedPaths ->
        entities.filter {
            !excluded.contains(it.bucketName) &&
                !ExcludedFolderMatcher.matchesFilePath(it.filePath, excludedPaths) &&
                it.bucketName != "Trash"
        }
            .map { entity ->
                val uri = Uri.parse(entity.uriString)
                val exists = File(entity.filePath).exists()
                GalleryItem(
                    id = entity.id.toString(),
                    uri = uri,
                    bucketName = entity.bucketName,
                    dateAdded = entity.dateAdded,
                    size = entity.size,
                    name = entity.name,
                    dateModified = entity.dateModified,
                    path = entity.filePath,
                    isVideo = entity.isVideo,
                    durationMs = entity.durationMs,
                    localExists = exists,
                    resolvedUri = resolveFileUri(uri, entity.filePath, entity.bucketName),
                    pHash = entity.pHash,
                    latitude = entity.latitude,
                    longitude = entity.longitude,
                    fileHash = entity.fileHash
                )
            }.filter { it.fileHash != null }
            .groupBy { it.fileHash!! }
            .filter { it.value.size > 1 }
            .map { (hash, items) -> DuplicateGroup(hash, items) }
            .sortedByDescending { group -> group.items.sumOf { it.size } }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val cleanupAnalysis: StateFlow<Pair<List<SimilarPhotoGroup>, List<BlurryPhotoItem>>> = combine(
        database.mediaDao().observeImagesWithPHash(),
        excludedFolders,
        excludedPathRules,
        _qualityCacheTick
    ) { entities, excluded, excludedPaths, _ ->
        val app = getApplication<Application>()
        val qualityCache = PhotoQualityCache.getInstance(app)
        qualityCache.ensureLoaded()
        val qualitySnapshot = qualityCache.snapshot()

        val filtered = entities.filter {
            !excluded.contains(it.bucketName) &&
                !ExcludedFolderMatcher.matchesFilePath(it.filePath, excludedPaths) &&
                it.bucketName != "Trash" &&
                it.pHash != null
        }
        if (filtered.isEmpty()) return@combine Pair(emptyList(), emptyList())

        val entityById = HashMap<Long, CoreMediaEntity>(filtered.size)
        val candidates = ArrayList<SimilarCandidate>(filtered.size)
        for (entity in filtered) {
            entityById[entity.id] = entity
            val metrics = qualitySnapshot[entity.id]?.takeIf { it.dateModified == entity.dateModified }
            candidates.add(
                SimilarCandidate(
                    id = entity.id,
                    pHash = entity.pHash!!,
                    dateAddedSec = entity.dateAdded,
                    sizeBytes = entity.size,
                    fileHash = entity.fileHash,
                    sharpness = metrics?.sharpness ?: 0f,
                    pixelCount = metrics?.pixelCount ?: 0L,
                    isScreenshotOrDownload = SimilarPhotoAnalyzer.isScreenshotOrDownload(
                        entity.bucketName,
                        entity.name,
                        entity.filePath
                    )
                )
            )
        }

        fun toGalleryItem(entity: CoreMediaEntity): GalleryItem {
            val uri = Uri.parse(entity.uriString)
            return GalleryItem(
                id = entity.id.toString(),
                uri = uri,
                bucketName = entity.bucketName,
                dateAdded = entity.dateAdded,
                size = entity.size,
                name = entity.name,
                dateModified = entity.dateModified,
                path = entity.filePath,
                isVideo = entity.isVideo,
                durationMs = entity.durationMs,
                localExists = true,
                resolvedUri = resolveFileUri(uri, entity.filePath, entity.bucketName),
                pHash = entity.pHash,
                latitude = entity.latitude,
                longitude = entity.longitude,
                fileHash = entity.fileHash
            )
        }

        val clusters = SimilarPhotoClusterer.cluster(candidates)
        val similarGroups = clusters.mapNotNull { cluster ->
            val items = cluster.memberIds.mapNotNull { id ->
                val entity = entityById[id] ?: return@mapNotNull null
                val metrics = qualitySnapshot[id]?.takeIf { it.dateModified == entity.dateModified }
                SimilarPhotoItem(
                    item = toGalleryItem(entity),
                    sharpness = metrics?.sharpness ?: 0f,
                    pixelCount = metrics?.pixelCount ?: 0L,
                    isBestShot = id == cluster.bestShotId
                )
            }
            if (items.size < 2) null
            else SimilarPhotoGroup(
                id = cluster.id,
                items = items,
                isBurst = cluster.isBurst,
                similarityPct = cluster.averageSimilarityPct
            )
        }

        val blurryIds = SimilarPhotoClusterer.detectBlurry(candidates)
        val blurryItems = blurryIds.mapNotNull { id ->
            val entity = entityById[id] ?: return@mapNotNull null
            val metrics = qualitySnapshot[id]?.takeIf { it.dateModified == entity.dateModified } ?: return@mapNotNull null
            BlurryPhotoItem(
                item = toGalleryItem(entity),
                sharpness = metrics.sharpness,
                pixelCount = metrics.pixelCount
            )
        }

        Pair(similarGroups, blurryItems)
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Pair(emptyList(), emptyList()))

    val similarPhotoGroups: StateFlow<List<SimilarPhotoGroup>> = cleanupAnalysis
        .map { it.first }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val blurryPhotos: StateFlow<List<BlurryPhotoItem>> = cleanupAnalysis
        .map { it.second }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalCleanupReclaimableBytes: StateFlow<Long> = combine(
        duplicates,
        similarPhotoGroups,
        blurryPhotos
    ) { exact, similar, blurry ->
        val seenIds = HashSet<String>()
        var bytes = 0L
        exact.forEach { group ->
            group.items.drop(1).forEach { item ->
                if (seenIds.add(item.id)) bytes += item.size
            }
        }
        similar.forEach { group ->
            group.items.filterNot { it.isBestShot }.forEach { entry ->
                if (seenIds.add(entry.item.id)) bytes += entry.item.size
            }
        }
        blurry.forEach { entry ->
            if (seenIds.add(entry.item.id)) bytes += entry.item.size
        }
        bytes
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    // ── GPS Scan State ──
    sealed class GpsScanState {
        data object Idle : GpsScanState()
        data class Scanning(val processed: Int, val total: Int) : GpsScanState()
        data object Done : GpsScanState()
    }

    internal val _gpsScanState = MutableStateFlow<GpsScanState>(GpsScanState.Idle)
    val gpsScanState: StateFlow<GpsScanState> = _gpsScanState.asStateFlow()

    val mediaTypeBuckets: StateFlow<List<AlbumBucket>> = combine(
        listOf(
            database.mediaDao().observeRawStats(),
            database.mediaDao().observePanoramaStats(),
            database.mediaDao().observeSlowMoStats(),
            database.mediaDao().observeAnimationStats(),
            database.mediaDao().observeNightStats(),
            database.mediaDao().observePhotoSphereStats(),
            database.mediaDao().observePortraitStats(),
            database.mediaDao().observeMacroStats(),
            database.mediaDao().observeTimelapseStats()
        )
    ) { statsArray ->
        val list = mutableListOf<AlbumBucket>()
        val types = listOf(
            BucketNames.MEDIA_TYPE_RAW,
            BucketNames.MEDIA_TYPE_PANORAMAS,
            BucketNames.MEDIA_TYPE_SLOW_MO,
            BucketNames.MEDIA_TYPE_ANIMATIONS,
            BucketNames.MEDIA_TYPE_NIGHT,
            BucketNames.MEDIA_TYPE_PHOTO_SPHERE,
            BucketNames.MEDIA_TYPE_PORTRAIT,
            BucketNames.MEDIA_TYPE_MACRO,
            BucketNames.MEDIA_TYPE_TIMELAPSE
        )
        types.forEachIndexed { index, bucketName ->
            val stats = statsArray[index]
            if (stats.itemCount > 0) {
                list.add(
                    AlbumBucket(
                        bucketName = bucketName,
                        coverUri = stats.coverUriString?.let { Uri.parse(it) } ?: Uri.EMPTY,
                        itemCount = stats.itemCount,
                        totalSizeBytes = stats.totalSizeBytes,
                        maxDate = stats.maxDate
                    )
                )
            }
        }
        list
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val documentBuckets: StateFlow<List<AlbumBucket>> = combine(
        listOf(
            database.mediaDao().observeDocumentCategoryStats(BucketNames.DOC_BOOKS_MAGAZINES),
            database.mediaDao().observeDocumentCategoryStats(BucketNames.DOC_EVENTS),
            database.mediaDao().observeDocumentCategoryStats(BucketNames.DOC_IDS),
            database.mediaDao().observeDocumentCategoryStats(BucketNames.DOC_NOTES),
            database.mediaDao().observeDocumentCategoryStats(BucketNames.DOC_PAYMENTS),
            database.mediaDao().observeDocumentCategoryStats(BucketNames.DOC_RECEIPTS),
            database.mediaDao().observeDocumentCategoryStats(BucketNames.DOC_SOCIAL)
        )
    ) { statsArray ->
        val types = listOf(
            BucketNames.DOC_BOOKS_MAGAZINES,
            BucketNames.DOC_EVENTS,
            BucketNames.DOC_IDS,
            BucketNames.DOC_NOTES,
            BucketNames.DOC_PAYMENTS,
            BucketNames.DOC_RECEIPTS,
            BucketNames.DOC_SOCIAL
        )
        val list = mutableListOf<AlbumBucket>()
        types.forEachIndexed { index, bucketName ->
            val stats = statsArray[index]
            if (stats.itemCount > 0) {
                list.add(
                    AlbumBucket(
                        bucketName = bucketName,
                        coverUri = stats.coverUriString?.let { Uri.parse(it) } ?: Uri.EMPTY,
                        itemCount = stats.itemCount,
                        totalSizeBytes = stats.totalSizeBytes,
                        maxDate = stats.maxDate
                    )
                )
            }
        }
        list
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // User-pinned folders (from Settings, not the hardcoded system buckets)
    val userPinnedFolderNames: StateFlow<Set<String>> = settingsRepository.pinnedFoldersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val userPinnedAlbums: StateFlow<List<AlbumBucket>> = combine(
        allAlbums,
        settingsRepository.pinnedFoldersFlow,
        settingsRepository.pinnedFoldersOrderFlow
    ) { albums, pinnedNames, order ->
        val filtered = albums.filter { it.bucketName in pinnedNames }
        if (order.isNotEmpty()) {
            filtered.sortedBy { bucket ->
                val idx = order.indexOf(bucket.bucketName)
                if (idx >= 0) idx else Int.MAX_VALUE
            }
        } else {
            filtered
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    internal val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    internal val _searchFilters = MutableStateFlow(SearchFilterState())
    val searchFilters: StateFlow<SearchFilterState> = _searchFilters.asStateFlow()

    /** All non-hidden recognized people available for composable search filtering (#53). */
    val availableSearchPeople: StateFlow<List<PersonEntity>> = database.faceDao()
        .observeAllVisiblePersons()
        .map { list ->
            list.filter { !it.isHidden }
                .sortedWith(
                    compareByDescending<PersonEntity> { !it.name.isNullOrBlank() }
                        .thenByDescending { it.faceCount }
                )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Distinct geocoded locations sorted by photo count for composable search filtering (#53). */
    val availableSearchLocations: StateFlow<List<String>> = placeNameByMediaId
        .map { map ->
            map.values
                .filter { it.isNotBlank() }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Albums whose name matches the current search query. */
    val matchingAlbums: StateFlow<List<AlbumBucket>> = combine(
        searchQuery,
        allAlbums
    ) { query, albums ->
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            emptyList()
        } else {
            albums.filter { it.bucketName.contains(trimmed, ignoreCase = true) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * People whose name matches the current search query, or only recently searched people
     * when the query is empty (never unsearched/random faces). Ordered by recency.
     */
    val matchingPeople: StateFlow<List<PersonEntity>> = combine(
        searchQuery,
        database.faceDao().observeAllVisiblePersons(),
        settingsRepository.recentSearchesFlow
    ) { query, allPersons, recentSearches ->
        filterMatchingSearchPeople(
            query = query,
            allPersons = allPersons,
            recentSearches = recentSearches
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSearches: StateFlow<List<String>> = settingsRepository.recentSearchesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    internal var searchJob: Job? = null

    /** Submits a search immediately (IME action / suggestion tap) and records recent history. */

    private val modelDownloadWorkFlow = WorkManager.getInstance(getApplication())
        .getWorkInfosForUniqueWorkFlow("ModelDownloadWorker")
        .map { it.firstOrNull() }

    val smartSearchStatus: StateFlow<SmartSearchStatus> = combine(
        AiIndexingSupport.observeEligibleTotalCount(
            db = database,
            feature = AiIndexingFeature.SMART_SEARCH,
            configFlow = settingsRepository.aiIndexingFolderConfigFlow,
            galleryExcludedFlow = excludedFolders
        ),
        AiIndexingSupport.observeEligibleUnindexedCount(
            db = database,
            feature = AiIndexingFeature.SMART_SEARCH,
            configFlow = settingsRepository.aiIndexingFolderConfigFlow,
            galleryExcludedFlow = excludedFolders
        ),
        IndexingProgressManager.clipProgress,
        modelDownloadWorkFlow
    ) { totalCount, unindexedCount, clipProgress, downloadWorkInfo ->
        val modelReady = SmartSearchEngine.getInstance(getApplication()).isModelDownloaded()
        val isDownloading = !modelReady && (
            downloadWorkInfo?.state == WorkInfo.State.RUNNING ||
                downloadWorkInfo?.state == WorkInfo.State.ENQUEUED
            )
        val downloadProgress = downloadWorkInfo?.progress?.getInt("progress", 0) ?: 0
        val indexed = (totalCount - unindexedCount).coerceAtLeast(0)
        SmartSearchStatus(
            modelDownloaded = modelReady,
            isIndexing = clipProgress.isIndexing,
            indexedCount = indexed,
            totalCount = totalCount,
            isModelDownloading = isDownloading,
            modelDownloadProgress = downloadProgress
        )
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SmartSearchStatus(false, false, 0, 0))

    val searchMatchMap = ConcurrentHashMap<String, Pair<String, String?>>()

    internal var saveSortOrderJob: Job? = null

    internal var saveAlbumSortOrderJob: Job? = null

    internal var saveAlbumLayoutJob: Job? = null

    internal var saveViewModeJob: Job? = null

    internal var saveGroupByJob: Job? = null

    internal fun uriVariants(uriString: String): List<String> = listOf(
        uriString,
        MediaUriUtils.normalizeUriString(uriString),
        if (uriString.startsWith("content://media/external/")) {
            uriString.replaceFirst("content://media/external/", "content://media/external_primary/")
        } else {
            uriString
        }
    ).distinct()

    val ocrIndexWorkInfo = WorkManager.getInstance(application)
        .getWorkInfosForUniqueWorkFlow("OcrIndexWorker")
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val unindexedOcrImagesCount: StateFlow<Int> = database.mediaDao().observeUnindexedOcrImageCount()
        .stateIn(viewModelScope, SharingStarted.Lazily, 0)

    val totalImagesCount: StateFlow<Int> = database.mediaDao().observeTotalImageCount()
        .stateIn(viewModelScope, SharingStarted.Lazily, 0)

    val currentMediaCount: StateFlow<Int> = combine(
        combine(_currentBucket, selectedFilterIndex, favoritesManager.favoritesFlow, albumMediaFilter) { b, f, favs, af ->
            Triple(b, f, Pair(favs, af))
        },
        combine(excludedFolders, ftsSearchResults, smartSearchResults) { excl, fts, smart -> Triple(excl, fts, smart) }
    ) { (bucket, filterIndex, favsAndFilter), (excluded, fts, smart) ->
        val (favs, af) = favsAndFilter
        val qc = buildMediaConditions(
            bucket = bucket,
            filterIndex = filterIndex,
            excluded = excluded,
            favIds = favs,
            ftsIds = fts.map { it.id },
            smartIds = smart.map { it.id },
            albumMediaFilter = af
        )
        val queryString = "SELECT COUNT(*) FROM core_media cm " + buildWhereClause(qc)
        SimpleSQLiteQuery(queryString, qc.args.toTypedArray())
    }.flatMapLatest { query ->
        database.mediaDao().observeCountRaw(query)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val rawPagerFlow: Flow<PagingData<CoreMediaProjection>> = combine(
        combine(_currentBucket, selectedFilterIndex, sortOrder, albumMediaFilter) { b, f, o, af ->
            Triple(b, f, Pair(o, af))
        },
        combine(favoritesManager.favoritesFlow, excludedFolders) { favs, excluded -> Pair(favs, excluded) },
        combine(ftsSearchResults, smartSearchResults) { fts, smart -> Pair(fts, smart) }
    ) { (bucket, filterIndex, orderAndFilter), (favs, excluded), (fts, smart) ->
        val (order, af) = orderAndFilter
        val smartIds = smart.map { it.id }
        val ftsIds = fts.map { it.id }
        val qc = buildMediaConditions(
            bucket = bucket,
            filterIndex = filterIndex,
            excluded = excluded,
            favIds = favs,
            ftsIds = ftsIds,
            smartIds = smartIds,
            albumMediaFilter = af
        )
        val isSmartSearch = bucket == BucketNames.SEARCH_SMART && smartIds.isNotEmpty()

        val queryString = "SELECT cm.* FROM core_media cm " +
            buildWhereClause(qc) + buildOrderClause(order, bucket, smartIds)
        val query = SimpleSQLiteQuery(queryString, qc.args.toTypedArray())
        Pager(
            // enablePlaceholders = false: the grid's `span` lambda runs during the MEASURE pass,
            // so a placeholder resolving into a date Header flipped GridItemSpan(1) ->
            // maxLineSpan mid-fling and forced a row re-measure (a dropped frame). Disabling
            // placeholders also drops a COUNT(*) over the predicate from every generation.
            config = PagingConfig(
                pageSize = 60,
                prefetchDistance = 180,
                initialLoadSize = 60,
                enablePlaceholders = false
            )
        ) {
            database.mediaDao().observeMediaPagingRaw(query)
        }.flow
    }.flatMapLatest { it }.cachedIn(viewModelScope)

    // Simplified paging pipeline — direct entity-to-GalleryItem mapping.
    // Previously this was a combine() of 5 sources (rawPagerFlow + photoStacksEnabledFlow +
    // observeUnstackedIds + duplicates + similarPhotos). Any emission from any of those 5
    // flows fully rebuilt the PagingData and caused visible grid stutter even while stationary.
    // Photo stacks feature is detached from the grid pipeline; duplicates / similarPhotos
    // StateFlows are kept for the Cleaner feature and are unaffected.
    val pagedMediaRaw: Flow<PagingData<GalleryItem>> = rawPagerFlow.map { pagingData ->
        pagingData.map { entity ->
            val uri = Uri.parse(entity.uriString)
            val matchInfo = searchMatchMap[entity.id.toString()]
            GalleryItem(
                id = entity.id.toString(),
                uri = uri,
                uriString = entity.uriString,
                bucketName = entity.bucketName,
                dateAdded = entity.dateAdded,
                size = entity.size,
                name = entity.name,
                dateModified = entity.dateModified,
                path = entity.filePath,
                isVideo = entity.isVideo,
                durationMs = entity.durationMs,
                localExists = true,
                resolvedUri = resolveFileUri(uri, entity.filePath, entity.bucketName),
                latitude = entity.latitude,
                longitude = entity.longitude,
                matchType = matchInfo?.first,
                matchSnippet = matchInfo?.second
            )
        }
    }.cachedIn(viewModelScope)

    companion object {
        private val headerFormatterSameYear = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
        private val headerFormatterWithYear = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
        private val monthHeaderFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
        private val headerCache = ConcurrentHashMap<Long, String>()
        private val monthHeaderCache = ConcurrentHashMap<Int, String>()

        fun formatGroupHeader(
            dateAddedSeconds: Long,
            groupBy: TimelineGroupBy = TimelineGroupBy.Day
        ): String {
            val timeMs = dateAddedSeconds * 1000L
            val offsetMs = TimeZone.getDefault().getOffset(timeMs).toLong()
            val localDay = (timeMs + offsetMs) / 86400000L

            return when (groupBy) {
                TimelineGroupBy.Day -> headerCache.getOrPut(localDay) {
                    val itemDate = LocalDate.ofEpochDay(localDay)
                    val today = LocalDate.now()
                    val yesterday = today.minusDays(1)

                    when {
                        itemDate == today -> "Today"
                        itemDate == yesterday -> "Yesterday"
                        itemDate.year == today.year -> itemDate.format(headerFormatterSameYear)
                        else -> itemDate.format(headerFormatterWithYear)
                    }
                }

                TimelineGroupBy.Month -> {
                    val itemDate = LocalDate.ofEpochDay(localDay)
                    val ymKey = itemDate.year * 12 + itemDate.monthValue
                    monthHeaderCache.getOrPut(ymKey) {
                        itemDate.format(monthHeaderFormatter)
                    }
                }

                TimelineGroupBy.Year -> {
                    LocalDate.ofEpochDay(localDay).year.toString()
                }
            }
        }
    }

    private data class PagingConfigState(
        val mode: ViewMode,
        val groupBy: TimelineGroupBy,
        val sortOrder: SortOrder,
        val bucket: String?,
        val filterIndex: Int,
        val stacksEnabled: Boolean,
        val stackIndex: PhotoStackIndex
    )

    val pagedMedia: Flow<PagingData<GalleryListItem>> = combine(
        viewMode,
        timelineGroupBy,
        sortOrder,
        _currentBucket,
        selectedFilterIndex,
        photoStacksEnabled,
        photoStackIndex
    ) { values ->
        PagingConfigState(
            mode = values[0] as ViewMode,
            groupBy = values[1] as TimelineGroupBy,
            sortOrder = values[2] as SortOrder,
            bucket = values[3] as String?,
            filterIndex = values[4] as Int,
            stacksEnabled = values[5] as Boolean,
            stackIndex = values[6] as PhotoStackIndex
        )
    }.distinctUntilChanged().flatMapLatest { state ->
        val mode = state.mode
        val groupBy = state.groupBy
        val order = state.sortOrder
        val bucket = state.bucket
        val filterIdx = state.filterIndex
        val stacksEnabled = state.stacksEnabled
        val stackIndex = state.stackIndex
        val shouldStack = stacksEnabled && bucket == null && filterIdx == 0 && !stackIndex.isEmpty
        val isFlatGrid = BucketNames.isFlatGridBucket(bucket)
        val isDateSort = (
            order == SortOrder.NewToOld || order == SortOrder.OldToNew ||
                order == SortOrder.DateModifiedNewToOld || order == SortOrder.DateModifiedOldToNew
            ) && !isFlatGrid
        pagedMediaRaw.map { rawData ->
            val pagingData = if (shouldStack) {
                rawData
                    .filter { item ->
                        val idLong = item.id.toLongOrNull()
                        idLong == null || idLong !in stackIndex.hiddenMemberIds
                    }
                    .map { item ->
                        val count = item.id.toLongOrNull()?.let { stackIndex.stackCountForCover(it) } ?: 1
                        if (count > 1) item.copy(stackCount = count) else item
                    }
            } else {
                rawData
            }
            if (mode == ViewMode.Immersive || !isDateSort) {
                // No date headers in Immersive mode, Smart Search (ordered by relevance), or non-date sorts
                pagingData.map { GalleryListItem.Item(it) as GalleryListItem }
            } else {
                pagingData.insertSeparators { before: GalleryItem?, after: GalleryItem? ->
                    if (after == null) return@insertSeparators null

                    val afterDate = if (order == SortOrder.DateModifiedNewToOld || order == SortOrder.DateModifiedOldToNew) {
                        after.dateModified
                    } else {
                        after.dateAdded
                    }
                    val afterTitle = formatGroupHeader(afterDate, groupBy)

                    if (before == null) {
                        GalleryListItem.Header(title = afterTitle, id = afterTitle)
                    } else {
                        val beforeDate = if (order == SortOrder.DateModifiedNewToOld || order == SortOrder.DateModifiedOldToNew) {
                            before.dateModified
                        } else {
                            before.dateAdded
                        }
                        val beforeTitle = formatGroupHeader(beforeDate, groupBy)
                        if (beforeTitle != afterTitle) {
                            GalleryListItem.Header(title = afterTitle, id = afterTitle)
                        } else {
                            null
                        }
                    }
                }.map { item ->
                    if (item is GalleryItem) GalleryListItem.Item(item) else item as GalleryListItem.Header
                }
            }
        }.cachedIn(viewModelScope)
    }

    private val scrollPositions = ConcurrentHashMap<String, Pair<Int, Int>>()

    fun saveGridScrollPosition(bucket: String?, index: Int, offset: Int) {
        val key = bucket ?: "main_gallery"
        scrollPositions[key] = Pair(index, offset)
    }

    fun getSavedGridScrollPosition(bucket: String?): Pair<Int, Int> {
        val key = bucket ?: "main_gallery"
        return scrollPositions[key] ?: Pair(0, 0)
    }

    fun resetGridScrollPosition(bucket: String?) {
        val key = bucket ?: "main_gallery"
        android.util.Log.d("NativePhotonGrid", "resetGridScrollPosition: key=$key")
        scrollPositions.remove(key)
    }

    fun syncGridScrollToMedia(bucket: String?, mediaId: String) {
        val initialId = _initialDetailItem.value?.id
        // If user is still viewing the item they opened, preserve their exact pixel scroll position
        if (initialId != null && initialId == mediaId) {
            android.util.Log.d("NativePhotonGrid", "syncGridScrollToMedia: same item $mediaId, preserving scroll")
            return
        }
        val items = nativeTimelineItems.value
        if (items.isNotEmpty()) {
            val index = items.indexOfFirst { it is NativeTimelineItem.Media && it.id == mediaId }
            if (index >= 0) {
                android.util.Log.d("NativePhotonGrid", "syncGridScrollToMedia: swiped to item $mediaId at grid index $index")
                saveGridScrollPosition(bucket, index, 0)
            }
        }
    }

    private val _albumsScrollToTopTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val albumsScrollToTopTrigger: SharedFlow<Unit> = _albumsScrollToTopTrigger.asSharedFlow()

    fun triggerAlbumsScrollToTop() {
        _albumsScrollToTopTrigger.tryEmit(Unit)
    }

    private val _collectionsScrollToTopTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val collectionsScrollToTopTrigger: SharedFlow<Unit> = _collectionsScrollToTopTrigger.asSharedFlow()

    fun triggerCollectionsScrollToTop() {
        _collectionsScrollToTopTrigger.tryEmit(Unit)
    }

    private val _photosScrollToTopTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val photosScrollToTopTrigger: SharedFlow<Unit> = _photosScrollToTopTrigger.asSharedFlow()

    fun triggerPhotosScrollToTop() {
        _photosScrollToTopTrigger.tryEmit(Unit)
    }

    private val _videosScrollToTopTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val videosScrollToTopTrigger: SharedFlow<Unit> = _videosScrollToTopTrigger.asSharedFlow()

    fun triggerVideosScrollToTop() {
        _videosScrollToTopTrigger.tryEmit(Unit)
    }
}

/**
 * Resolves people shown in Search:
 * - When [query] is blank: returns ONLY visible named people matching [recentSearches]
 *   (newest-searched first), never unsearched/random faces.
 * - When [query] is non-blank: returns visible people whose name contains [query],
 *   with recently searched people ranked first.
 */
internal fun filterMatchingSearchPeople(
    query: String,
    allPersons: List<PersonEntity>,
    recentSearches: List<String>
): List<PersonEntity> {
    // Pair of (recentSearchIndex, matchTier) where tier 0 = exact name match, 1 = partial/word match
    val recencyKey: (PersonEntity) -> Pair<Int, Int> = { person ->
        val name = person.name?.trim()
        if (name.isNullOrEmpty()) {
            Int.MAX_VALUE to Int.MAX_VALUE
        } else {
            val nameBoundaryRegex = Regex("\\b${Regex.escape(name)}\\b", RegexOption.IGNORE_CASE)
            var bestIndex = Int.MAX_VALUE
            var bestTier = Int.MAX_VALUE
            for ((index, recent) in recentSearches.withIndex()) {
                val trimmedRecent = recent.trim()
                if (trimmedRecent.isEmpty()) continue
                val tier = when {
                    trimmedRecent.equals(name, ignoreCase = true) -> 0

                    (trimmedRecent.length >= 2 && name.contains(trimmedRecent, ignoreCase = true)) ||
                        nameBoundaryRegex.containsMatchIn(trimmedRecent) -> 1

                    else -> Int.MAX_VALUE
                }
                if (tier < Int.MAX_VALUE) {
                    bestIndex = index
                    bestTier = tier
                    break
                }
            }
            bestIndex to bestTier
        }
    }
    val recencyComparator = compareBy<PersonEntity>(
        { recencyKey(it).first },
        { recencyKey(it).second }
    )
    val trimmed = query.trim()
    return if (trimmed.isEmpty()) {
        allPersons
            .filter { !it.isHidden && recencyKey(it).first != Int.MAX_VALUE }
            .sortedWith(recencyComparator)
            .take(10)
    } else {
        allPersons
            .filter { person ->
                !person.isHidden && person.name?.contains(trimmed, ignoreCase = true) == true
            }
            .sortedWith(recencyComparator)
    }
}
