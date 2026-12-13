package com.inferno.gallery.ui

import android.app.Application
import android.content.IntentSender
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.map
import androidx.sqlite.db.SimpleSQLiteQuery
import com.inferno.gallery.R
import com.inferno.gallery.data.AlbumLayoutMode
import com.inferno.gallery.data.AlbumMediaFilter
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.DockPosition
import com.inferno.gallery.data.DockStyle
import com.inferno.gallery.data.ExcludedPathRule
import com.inferno.gallery.data.FavoritesManager
import com.inferno.gallery.data.LocalMediaRepository
import com.inferno.gallery.data.MediaQueryBuilder
import com.inferno.gallery.data.MemoriesCarouselStyle
import com.inferno.gallery.data.MemoriesManager
import com.inferno.gallery.data.MemoryDayGroup
import com.inferno.gallery.data.NativeTimelineItem
import com.inferno.gallery.data.NativeTimelineRepository
import com.inferno.gallery.data.PhotoStack
import com.inferno.gallery.data.PhotoStackIndex
import com.inferno.gallery.data.PillLabelMode
import com.inferno.gallery.data.PinnedAlbumsStyle
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.TimelineLayoutMode
import com.inferno.gallery.data.VaultAuthManager
import com.inferno.gallery.data.VaultRepository
import com.inferno.gallery.data.albumsExpandedDocumentsFlow
import com.inferno.gallery.data.albumsExpandedMediaTypesFlow
import com.inferno.gallery.data.albumsExpandedMoreFlow
import com.inferno.gallery.data.albumsExpandedPeopleFlow
import com.inferno.gallery.data.albumsExpandedPinnedFlow
import com.inferno.gallery.data.albumsExpandedPlacesFlow
import com.inferno.gallery.data.albumsExpandedUtilitiesFlow
import com.inferno.gallery.data.db.BucketInfo
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.data.db.CoreMediaProjection
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.db.VaultMediaEntity
import com.inferno.gallery.data.media.MediaOperationsController
import com.inferno.gallery.data.searchAiBannerDismissedFlow
import com.inferno.gallery.data.showAlbumSizeFlow
import com.inferno.gallery.ui.model.SelectionDockAction
import com.inferno.gallery.ui.model.ViewerToolbarAction
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

abstract class GalleryStateBase(application: Application) : AndroidViewModel(application) {

    internal val repository = LocalMediaRepository(application.contentResolver, application.packageName)
    internal val mediaOps = MediaOperationsController(application)
    val settingsRepository = SettingsRepository.getInstance(application)
    internal val favoritesManager = FavoritesManager(application)
    val favoriteIds: StateFlow<Set<String>> = favoritesManager.favoritesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptySet()
    )
    internal val database = DatabaseProvider.getDatabase(application)
    val faceQualityByMediaId: StateFlow<Map<String, Float>> = database.faceDao()
        .observeMediaFaceQualities()
        .map(::mapMediaFaceQualities)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    // UI State for Place Clusters
    internal val _placesClusters = MutableStateFlow<List<BucketInfo>>(emptyList())
    val placesClusters: StateFlow<List<BucketInfo>> = _placesClusters.asStateFlow()

    // Map of mediaId → placeName from geocoded_locations cache (used by PhotoMapScreen)
    val placeNameByMediaId: StateFlow<Map<Long, String>> = database.placesDao()
        .observeAllGeocodedLocations()
        .map { locations -> locations.associate { it.mediaId to it.placeName } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // ── Duplicate & Similar Photo Scan State ──
    internal val _duplicateScanState = MutableStateFlow<DuplicateScanState>(DuplicateScanState.Idle)
    val duplicateScanState: StateFlow<DuplicateScanState> = _duplicateScanState.asStateFlow()
    internal val _qualityCacheTick = MutableStateFlow(0)

    // ── Toast Event Channel ──
    internal val _toastEvent = Channel<String>(Channel.BUFFERED)
    val toastEvent = _toastEvent.receiveAsFlow()

    internal fun showToast(message: String) {
        _toastEvent.trySend(message)
    }

    /** True while the initial fast sync is running — used to show loading UI on first launch. */
    internal val _isInitialSyncRunning = MutableStateFlow(false)
    val isInitialSyncRunning: StateFlow<Boolean> = _isInitialSyncRunning.asStateFlow()

    internal val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    internal val _isTopBarCollapsed = MutableStateFlow(false)
    val isTopBarCollapsed: StateFlow<Boolean> = _isTopBarCollapsed.asStateFlow()

    // ── Trash & Delete In-Session State ──
    var sessionSkipDeleteConfirmation by mutableStateOf(false)
        internal set

    var sessionSkipRecycleBin by mutableStateOf(false)
        internal set

    // ── On This Day Memories State ──
    internal val _onThisDayMemories = MutableStateFlow<List<MemoryDayGroup>>(emptyList())
    val onThisDayMemories: StateFlow<List<MemoryDayGroup>> = _onThisDayMemories.asStateFlow()

    internal val _isMemoriesDismissed = MutableStateFlow(false)
    val isMemoriesDismissed: StateFlow<Boolean> = _isMemoriesDismissed.asStateFlow()

    val showMemoriesSetting: StateFlow<Boolean> = settingsRepository.showMemoriesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val memoriesCarouselStyle: StateFlow<MemoriesCarouselStyle> = settingsRepository.memoriesCarouselStyleFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MemoriesCarouselStyle.SPOTLIGHT
    )

    val pinnedAlbumsStyle: StateFlow<PinnedAlbumsStyle> = settingsRepository.pinnedAlbumsStyleFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PinnedAlbumsStyle.DEFAULT
    )

    fun dismissMemories() {
        _isMemoriesDismissed.value = true
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.updateMemoriesDismissed(true)
        }
    }

    fun uncollapseMemories() {
        _isMemoriesDismissed.value = false
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepository.updateMemoriesDismissed(false)
        }
    }

    fun refreshMemories() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val excluded = settingsRepository.excludedFoldersFlow.first() + settingsRepository.memoriesExcludedFoldersFlow.first()
                val excludedPaths = settingsRepository.excludedPathRulesFlow.first()
                val favs = favoritesManager.favoritesFlow.first()
                val groups = MemoriesManager.loadOnThisDayMemories(
                    mediaDao = database.mediaDao(),
                    excludedFolders = excluded,
                    favoriteIds = favs,
                    excludedPaths = excludedPaths
                )
                _onThisDayMemories.value = groups
            } catch (e: Exception) {
                Log.e("GalleryViewModel", "Failed to load On This Day memories", e)
            }
        }
    }

    // ── Albums Section Expansion Persistence ──
    val albumsExpandedPinned: StateFlow<Boolean> = settingsRepository.albumsExpandedPinnedFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )
    val albumsExpandedMore: StateFlow<Boolean> = settingsRepository.albumsExpandedMoreFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )
    val albumsExpandedPeople: StateFlow<Boolean> = settingsRepository.albumsExpandedPeopleFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )
    val albumsExpandedPlaces: StateFlow<Boolean> = settingsRepository.albumsExpandedPlacesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )
    val albumsExpandedMediaTypes: StateFlow<Boolean> = settingsRepository.albumsExpandedMediaTypesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )

    val viewerToolbarActions: StateFlow<List<String>> = settingsRepository.viewerToolbarActionsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ViewerToolbarAction.DEFAULTS
    )

    val selectionDockActions: StateFlow<List<String>> = settingsRepository.selectionDockActionsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SelectionDockAction.DEFAULTS
    )
    val albumsExpandedDocuments: StateFlow<Boolean> = settingsRepository.albumsExpandedDocumentsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )
    val albumsExpandedUtilities: StateFlow<Boolean> = settingsRepository.albumsExpandedUtilitiesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = true
    )

    val isSearchAiBannerDismissed: StateFlow<Boolean> =
        settingsRepository.searchAiBannerDismissedFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    // Only one start-up sync at a time. Several onResume calls on first open used to start
    // up to five full MediaStore reads in parallel.
    // Declared before init {} because init calls runFastInitialSync().
    internal val initialSyncInFlight = AtomicBoolean(false)

    /** Guards against duplicate startup sync passes triggered by several screens. */
    @Volatile
    internal var lastFastSyncCompletedAt = 0L

    internal val mediaStoreChangeChannel = Channel<Unit>(Channel.CONFLATED)
    internal val observerThread = android.os.HandlerThread("MediaStoreObserver").apply { start() }
    internal val observerHandler = android.os.Handler(observerThread.looper)

    internal val mediaStoreObserver = object : android.database.ContentObserver(observerHandler) {
        override fun onChange(selfChange: Boolean) {
            mediaStoreChangeChannel.trySend(Unit)
        }
    }
    val excludedFolders: StateFlow<Set<String>> = settingsRepository.excludedFoldersFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptySet()
    )

    val excludedPathRules: StateFlow<List<ExcludedPathRule>> = settingsRepository.excludedPathRulesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val memoriesExcludedFolders: StateFlow<Set<String>> = settingsRepository.memoriesExcludedFoldersFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptySet()
    )

    // ── Private Space ──
    val vaultAuthManager = VaultAuthManager()
    internal val vaultRepository = VaultRepository(application, database.vaultDao())

    val vaultItems: StateFlow<List<VaultMediaEntity>> = vaultRepository.vaultItems.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val vaultItemCount: StateFlow<Int> = vaultRepository.vaultCount.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val isVaultUnlocked: StateFlow<Boolean> = vaultAuthManager.isAuthenticated

    data class PendingVaultHideDelete(
        val intentSender: android.content.IntentSender,
        val staged: List<VaultRepository.StagedVaultItem>,
        val immediateCount: Int,
        val lockAfter: Boolean
    )

    internal val _pendingVaultHideDelete = MutableStateFlow<PendingVaultHideDelete?>(null)
    val pendingVaultHideDelete: StateFlow<PendingVaultHideDelete?> = _pendingVaultHideDelete.asStateFlow()

    data class PendingMediaConsent(
        val intentSender: IntentSender,
        val onApproved: () -> Unit,
        val onDenied: () -> Unit = {}
    )

    internal val _mediaConsentEvent = MutableSharedFlow<PendingMediaConsent>(extraBufferCapacity = 1)
    val mediaConsentEvent: SharedFlow<PendingMediaConsent> = _mediaConsentEvent.asSharedFlow()

    internal fun requestMediaConsent(
        intentSender: IntentSender,
        onApproved: () -> Unit,
        onDenied: () -> Unit = {}
    ) {
        _mediaConsentEvent.tryEmit(
            PendingMediaConsent(
                intentSender = intentSender,
                onApproved = onApproved,
                onDenied = onDenied
            )
        )
    }

    internal val _sortOrder = MutableStateFlow(SortOrder.NewToOld)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    internal val _albumSortOrder = MutableStateFlow(SortOrder.NameAsc)
    val albumSortOrder: StateFlow<SortOrder> = _albumSortOrder.asStateFlow()

    internal val _albumLayoutMode = MutableStateFlow(AlbumLayoutMode.GRID)
    val albumLayoutMode: StateFlow<AlbumLayoutMode> = _albumLayoutMode.asStateFlow()

    val albumsGridCellsCount: StateFlow<Int> = settingsRepository.albumsGridCellsCountFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 3
        )

    internal val _viewMode = MutableStateFlow(ViewMode.Grouped)
    val viewMode: StateFlow<ViewMode> = _viewMode.asStateFlow()

    internal val _timelineGroupBy = MutableStateFlow(TimelineGroupBy.Day)
    val timelineGroupBy: StateFlow<TimelineGroupBy> = _timelineGroupBy.asStateFlow()

    val dockStyle: StateFlow<DockStyle> = settingsRepository.dockStyleFlow.map {
        try {
            DockStyle.valueOf(it)
        } catch (e: Exception) {
            DockStyle.PILL
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DockStyle.PILL
    )

    val dockPosition: StateFlow<DockPosition> = settingsRepository.dockPositionFlow.map {
        try {
            DockPosition.valueOf(it)
        } catch (e: Exception) {
            DockPosition.BOTTOM_CENTER
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DockPosition.BOTTOM_CENTER
    )

    val showVideosInDock: StateFlow<Boolean> = settingsRepository.showVideosInDockFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val showPillLabels: StateFlow<Boolean> = settingsRepository.showPillLabelsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val pillLabelMode: StateFlow<PillLabelMode> = settingsRepository.pillLabelModeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PillLabelMode.ICONS_ONLY
    )

    val timelineLayoutMode: StateFlow<TimelineLayoutMode> = settingsRepository.timelineLayoutModeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TimelineLayoutMode.STANDARD_GRID
    )

    // ── Timeline Photo Stacks (Burst & Rapid Similar Retake Grouping) ──

    val photoStacksEnabled: StateFlow<Boolean> = settingsRepository.photoStacksEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    internal val _photoStackIndex = MutableStateFlow(PhotoStackIndex.EMPTY)
    val photoStackIndex: StateFlow<PhotoStackIndex> = _photoStackIndex.asStateFlow()

    internal val _restorableStacksByMemberId = MutableStateFlow<Map<Long, PhotoStack>>(emptyMap())
    val restorableStacksByMemberId: StateFlow<Map<Long, PhotoStack>> = _restorableStacksByMemberId.asStateFlow()

    internal val _restorableStackCount = MutableStateFlow(0)
    val restorableStackCount: StateFlow<Int> = _restorableStackCount.asStateFlow()

    internal data class PhotoStackInputs(
        val enabled: Boolean,
        val manualPicks: Map<Long, Long>,
        val unstackedIds: Set<Long>,
        val manualGroups: List<List<Long>>
    )

    internal val photoStackBurstHashStarted = AtomicBoolean(false)
    internal fun resolveFileUri(uri: Uri, path: String, bucketName: String? = null): Uri {
        val file = if (path.isNotEmpty()) File(path) else null
        if (bucketName == "Trash") {
            return if (file != null && file.exists() && file.canRead() && file.length() > 0L) {
                Uri.fromFile(file)
            } else {
                uri
            }
        }
        return if (file != null && file.exists()) {
            Uri.fromFile(file)
        } else {
            uri
        }
    }
    internal fun resolveItemFields(
        uri: Uri,
        path: String,
        bucketName: String? = null
    ): Pair<Boolean, Uri> {
        val file = if (path.isNotEmpty()) File(path) else null
        if (bucketName == "Trash") {
            val resolved = if (file != null && file.exists() && file.canRead() && file.length() > 0L) {
                Uri.fromFile(file)
            } else {
                uri
            }
            return true to resolved
        }
        val exists = file != null && file.exists()
        val resolved = if (exists) Uri.fromFile(file) else uri
        return exists to resolved
    }

    private fun buildGalleryItem(
        id: Long,
        uriString: String,
        filePath: String,
        bucketName: String,
        dateAdded: Long,
        dateModified: Long,
        size: Long,
        name: String,
        isVideo: Boolean,
        durationMs: Long?,
        pHash: Long?,
        latitude: Double?,
        longitude: Double?,
        fileHash: String? = null,
        resolveFields: Boolean = true,
        resolveFile: Boolean = true,
        searchScore: Float? = null,
        matchType: String? = null,
        matchSnippet: String? = null
    ): GalleryItem {
        val uri = Uri.parse(uriString)
        val (exists, resolved) = when {
            resolveFields -> resolveItemFields(uri, filePath, bucketName)
            resolveFile -> true to resolveFileUri(uri, filePath, bucketName)
            else -> true to uri
        }
        return GalleryItem(
            id = id.toString(),
            uri = uri,
            uriString = uriString,
            bucketName = bucketName,
            dateAdded = dateAdded,
            size = size,
            name = name,
            dateModified = dateModified,
            path = filePath,
            isVideo = isVideo,
            durationMs = durationMs,
            searchScore = searchScore,
            localExists = exists,
            resolvedUri = resolved,
            pHash = pHash,
            latitude = latitude,
            longitude = longitude,
            fileHash = fileHash,
            matchType = matchType,
            matchSnippet = matchSnippet
        )
    }

    internal fun CoreMediaEntity.toGalleryItem(
        resolveFields: Boolean = true,
        resolveFile: Boolean = true,
        searchScore: Float? = null,
        matchType: String? = null,
        matchSnippet: String? = null
    ): GalleryItem = buildGalleryItem(
        id = id,
        uriString = uriString,
        filePath = filePath,
        bucketName = bucketName,
        dateAdded = dateAdded,
        dateModified = dateModified,
        size = size,
        name = name,
        isVideo = isVideo,
        durationMs = durationMs,
        pHash = pHash,
        latitude = latitude,
        longitude = longitude,
        fileHash = fileHash,
        resolveFields = resolveFields,
        resolveFile = resolveFile,
        searchScore = searchScore,
        matchType = matchType,
        matchSnippet = matchSnippet
    )

    internal fun CoreMediaProjection.toGalleryItem(
        resolveFields: Boolean = false,
        resolveFile: Boolean = true,
        matchType: String? = null,
        matchSnippet: String? = null
    ): GalleryItem = buildGalleryItem(
        id = id,
        uriString = uriString,
        filePath = filePath,
        bucketName = bucketName,
        dateAdded = dateAdded,
        dateModified = dateModified,
        size = size,
        name = name,
        isVideo = isVideo,
        durationMs = durationMs,
        pHash = pHash,
        latitude = latitude,
        longitude = longitude,
        resolveFields = resolveFields,
        resolveFile = resolveFile,
        matchType = matchType,
        matchSnippet = matchSnippet
    )
    internal fun buildMediaConditions(
        bucket: String?,
        filterIndex: Int,
        excluded: Set<String> = emptySet(),
        favIds: Set<String> = emptySet(),
        ftsIds: List<String> = emptyList(),
        smartIds: List<String> = emptyList(),
        albumMediaFilter: AlbumMediaFilter = AlbumMediaFilter.ALL,
        excludedPaths: List<ExcludedPathRule> = excludedPathRules.value
    ): MediaQueryBuilder.QueryConditions {
        return MediaQueryBuilder.buildMediaConditions(bucket, filterIndex, excluded, favIds, ftsIds, smartIds, albumMediaFilter, excludedPaths)
    }
    internal fun buildWhereClause(qc: MediaQueryBuilder.QueryConditions): String {
        return MediaQueryBuilder.buildWhereClause(qc)
    }
    internal fun buildOrderClause(order: SortOrder): String = MediaQueryBuilder.buildOrderClause(order.name)

    internal val _isFastScrolling = MutableStateFlow(false)
    val isFastScrolling: StateFlow<Boolean> = _isFastScrolling.asStateFlow()

    internal val _currentBucket = MutableStateFlow<String?>(null)
    val currentBucket: StateFlow<String?> = _currentBucket.asStateFlow()

    internal val _albumMediaFilter = MutableStateFlow(AlbumMediaFilter.ALL)
    val albumMediaFilter: StateFlow<AlbumMediaFilter> = _albumMediaFilter.asStateFlow()

    val selectedFilterIndex: StateFlow<Int> = settingsRepository.selectedFilterIndexFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val nativeTimelineRepository = NativeTimelineRepository(
        database = database,
        scope = viewModelScope
    )
    val nativeTimelineItems: StateFlow<List<NativeTimelineItem>> =
        nativeTimelineRepository.timelineItems

    val nativeTimelineSnapshot: StateFlow<NativeTimelineRepository.TimelineSnapshot> =
        nativeTimelineRepository.timelineSnapshot

    val onboardingV210Completed: StateFlow<Boolean?> = settingsRepository.onboardingV210CompletedFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    val onboardingCompleted: StateFlow<Boolean?> = settingsRepository.onboardingCompletedFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    val trashCount: StateFlow<Int> = database.mediaDao().observeTrashCount().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val videoCount: StateFlow<Int> = database.mediaDao().observeVideoStats()
        .map { it.itemCount }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    val showAlbumSize: StateFlow<Boolean> = settingsRepository.showAlbumSizeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val favoriteMedia: StateFlow<List<GalleryItem>> = combine(
        favoritesManager.favoritesFlow,
        excludedFolders
    ) { favs, excluded ->
        Pair(favs, excluded)
    }.flatMapLatest { (favs, excluded) ->
        val numericIds = favs.mapNotNull { it.toLongOrNull() }
        if (numericIds.isEmpty()) {
            flowOf(emptyList())
        } else {
            val qc = buildMediaConditions(
                bucket = BucketNames.FAVORITES,
                filterIndex = 0,
                favIds = favs,
                excluded = excluded
            )
            val queryString = "SELECT cm.* FROM core_media cm " +
                buildWhereClause(qc) + " ORDER BY cm.dateAdded DESC"
            val query = SimpleSQLiteQuery(queryString, qc.args.toTypedArray())
            database.mediaDao().observeMediaEntitiesRaw(query)
                .map { entities ->
                    entities.map { it.toGalleryItem() }
                }
        }
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    internal val _geotaggedMedia = MutableStateFlow<List<GalleryItem>>(emptyList())
    val geotaggedMedia: StateFlow<List<GalleryItem>> = _geotaggedMedia.asStateFlow()

    internal val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    internal val _detailMedia = MutableStateFlow<List<GalleryItem>>(emptyList())
    val detailMedia: StateFlow<List<GalleryItem>> = _detailMedia.asStateFlow()

    internal val _initialDetailItem = MutableStateFlow<GalleryItem?>(null)
    val initialDetailItem: StateFlow<GalleryItem?> = _initialDetailItem.asStateFlow()
    override fun onCleared() {
        super.onCleared()
        getApplication<Application>().contentResolver.unregisterContentObserver(mediaStoreObserver)
        mediaStoreChangeChannel.close()
        observerThread.quitSafely()
    }

    internal data class DetailQueryKey(
        val bucket: String?,
        val filterIndex: Int,
        val order: SortOrder,
        val albumMediaFilter: AlbumMediaFilter,
        val excluded: Set<String>,
        val excludedPaths: List<ExcludedPathRule>
    )

    internal var currentDetailQueryKey: DetailQueryKey? = null
    internal var inFlightDetailQueryKey: DetailQueryKey? = null
    internal var inFlightDetailMediaId: String? = null
    internal var loadDetailJob: Job? = null

    internal fun createExternalGalleryItem(mediaId: String, parsedUri: Uri): GalleryItem {
        val app = getApplication<android.app.Application>()
        val isVideo = runCatching {
            val mime = app.contentResolver.getType(parsedUri)
            mime?.startsWith("video/") == true ||
                (parsedUri.lastPathSegment ?: "").lowercase().let {
                    it.endsWith(".mp4") || it.endsWith(".mkv") || it.endsWith(".mov") || it.endsWith(".webm") || it.endsWith(".avi") || it.endsWith(".3gp")
                }
        }.getOrDefault(false)

        val resolvedPath = if (parsedUri.scheme == "file") {
            parsedUri.path ?: ""
        } else {
            runCatching {
                var filePath = ""
                app.contentResolver.query(
                    parsedUri,
                    arrayOf(android.provider.MediaStore.MediaColumns.DATA),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val dataIdx = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.DATA)
                        if (dataIdx >= 0) {
                            filePath = cursor.getString(dataIdx) ?: ""
                        }
                    }
                }
                if (filePath.isNotEmpty() && File(filePath).exists()) filePath else ""
            }.getOrDefault("")
        }

        val fileName = runCatching {
            var displayName: String? = null
            if (parsedUri.scheme == "content") {
                app.contentResolver.query(
                    parsedUri,
                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    }
                }
            }
            val defaultName = getApplication<Application>().getString(R.string.media_default_name)
            displayName ?: parsedUri.lastPathSegment ?: defaultName
        }.getOrDefault(parsedUri.lastPathSegment ?: getApplication<Application>().getString(R.string.media_default_name))

        val fileSize = runCatching {
            var s = 0L
            if (parsedUri.scheme == "content") {
                app.contentResolver.query(
                    parsedUri,
                    arrayOf(android.provider.OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val sizeIdx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                        if (sizeIdx >= 0) s = cursor.getLong(sizeIdx)
                    }
                }
            } else if (parsedUri.scheme == "file") {
                val f = File(parsedUri.path ?: "")
                if (f.exists()) s = f.length()
            }
            s
        }.getOrDefault(0L)

        return GalleryItem(
            id = mediaId,
            uri = parsedUri,
            bucketName = "External",
            dateAdded = System.currentTimeMillis() / 1000L,
            size = fileSize,
            name = fileName,
            dateModified = System.currentTimeMillis() / 1000L,
            path = resolvedPath,
            isVideo = isVideo,
            durationMs = null,
            localExists = true,
            resolvedUri = parsedUri
        )
    }
}
