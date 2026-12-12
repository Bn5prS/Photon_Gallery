package com.inferno.gallery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.inferno.gallery.R
import com.inferno.gallery.data.AlbumMediaFilter
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.MemoryDayGroup
import com.inferno.gallery.data.NativeTimelineItem
import com.inferno.gallery.data.PhotoStackPlanner
import com.inferno.gallery.data.TimelineLayoutMode
import com.inferno.gallery.ui.GalleryListItem
import com.inferno.gallery.ui.components.ExpressiveScrollBar
import com.inferno.gallery.ui.components.MemoriesSpotlightCard
import com.inferno.gallery.ui.components.MemoryReelViewer
import com.inferno.gallery.ui.components.NativePhotonGrid
import com.inferno.gallery.ui.components.PhotonEmptyState
import com.inferno.gallery.ui.components.PhotonGrid
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.TimelineDateHeaderStyle
import com.inferno.gallery.ui.utils.ResponsiveLayoutHelper
import com.inferno.gallery.ui.utils.rememberScreenWidthDp
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

// Removed resolvedUriCache

// Profiling switch for the prefetch pipeline (kept false to prevent thread competition during fling deceleration)
private const val PREFETCH_EXPERIMENT_ENABLED = false

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onPhotoClick: (mediaId: String, bucketName: String?, query: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GalleryViewModel = viewModel(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    bucketName: String? = null,
    isMainTab: Boolean = false,
    topBarCollapseFractionProvider: () -> Float = { 0f },
    onNavigateToSettings: () -> Unit = {}
) {
    val selectedFilterIndex by viewModel.selectedFilterIndex.collectAsState()
    val timelineLayoutMode by viewModel.timelineLayoutMode.collectAsState()

    LaunchedEffect(bucketName) {
        viewModel.setBucket(bucketName)
    }

    val timelineSnapshot by viewModel.nativeTimelineSnapshot.collectAsState()
    val scopedTimelineItems = remember(bucketName) {
        mutableStateOf(
            if (timelineSnapshot.isLoaded && timelineSnapshot.bucket == bucketName) {
                timelineSnapshot.items
            } else {
                viewModel.getCachedTimelineItems(bucketName)
            }
        )
    }
    if (timelineSnapshot.isLoaded && timelineSnapshot.bucket == bucketName) {
        scopedTimelineItems.value = timelineSnapshot.items
    }
    val nativeTimelineItemsRaw = scopedTimelineItems.value
    val photoStacksEnabled by viewModel.photoStacksEnabled.collectAsState()
    val photoStackIndex by viewModel.photoStackIndex.collectAsState()
    val nativeTimelineItems = remember(nativeTimelineItemsRaw, photoStacksEnabled, photoStackIndex, bucketName, selectedFilterIndex) {
        if (photoStacksEnabled && bucketName == null && selectedFilterIndex == 0 && !photoStackIndex.isEmpty) {
            PhotoStackPlanner.collapseNativeTimeline(nativeTimelineItemsRaw, photoStackIndex)
        } else {
            nativeTimelineItemsRaw
        }
    }
    val viewMode by viewModel.viewMode.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val albumMediaFilter by viewModel.albumMediaFilter.collectAsState()

    val isDateSorted = sortOrder == SortOrder.NewToOld ||
        sortOrder == SortOrder.OldToNew ||
        sortOrder == SortOrder.DateModifiedNewToOld ||
        sortOrder == SortOrder.DateModifiedOldToNew
    val showDateBadge = !BucketNames.isFlatGridBucket(bucketName) && isDateSorted
    val showFastScroller = BucketNames.supportsFastScroller(bucketName)

    var showNativeDateBadge by remember { mutableStateOf(false) }
    var activeNativeDateBadge by remember { mutableStateOf("") }

    var showMosaicDateBadge by remember { mutableStateOf(false) }
    var activeMosaicDateBadge by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(showDateBadge) {
        if (!showDateBadge) {
            showNativeDateBadge = false
            showMosaicDateBadge = false
        }
    }
    var isMosaicEmpty by remember { mutableStateOf(false) }
    var isMosaicNotLoading by remember { mutableStateOf(false) }

    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    val isFastScrolling by viewModel.isFastScrolling.collectAsState()
    val selectedUrisRaw by viewModel.selectedUris.collectAsState()
    // Re-wrap so the grid receives a stable, content-comparable type. See StableUriSet.
    val selectedUris = remember(selectedUrisRaw) { StableUriSet(selectedUrisRaw) }
    val screenWidthDp = rememberScreenWidthDp()
    val baseGridCellsCount by viewModel.gridCellsCount.collectAsState()
    val gridCellsCount = remember(baseGridCellsCount, screenWidthDp) {
        ResponsiveLayoutHelper.adaptiveMediaGridColumns(baseGridCellsCount, screenWidthDp)
    }
    val tabletColumnBoost = gridCellsCount - baseGridCellsCount
    val thumbnailCornerRadius by viewModel.thumbnailCornerRadius.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val totalMediaCount by viewModel.currentMediaCount.collectAsState()

    val onThisDayMemories by viewModel.onThisDayMemories.collectAsState()
    val isMemoriesDismissed by viewModel.isMemoriesDismissed.collectAsState()
    val showMemoriesSetting by viewModel.showMemoriesSetting.collectAsState()
    val memoriesCarouselStyle by viewModel.memoriesCarouselStyle.collectAsState()
    var activeMemoryReelGroup by remember { mutableStateOf<MemoryDayGroup?>(null) }

    val shouldShowMemoriesHeader = bucketName == null &&
        isMainTab &&
        !isSelectionMode &&
        showMemoriesSetting &&
        onThisDayMemories.isNotEmpty()

    BackHandler(enabled = activeMemoryReelGroup != null) {
        activeMemoryReelGroup = null
    }

    BackHandler(enabled = isSelectionMode && activeMemoryReelGroup == null) {
        viewModel.clearSelection()
    }

    val onNativeMediaClick = remember(viewModel, bucketName, onPhotoClick) {
        { item: GalleryItem ->
            if (viewModel.isSelectionMode.value) {
                viewModel.toggleSelection(item.uri.toString())
            } else {
                viewModel.setInitialDetailItem(item, bucketName)
                val query = if (bucketName == "search_text" || bucketName == "search_smart") viewModel.searchQuery.value else null
                onPhotoClick(item.id, bucketName, query)
            }
        }
    }

    val onGridCountChange = remember(viewModel, tabletColumnBoost) {
        { count: Int -> viewModel.setGridCellsCount((count - tabletColumnBoost).coerceIn(2, 8)) }
    }
    val onToggleSelectionStable = remember(viewModel) {
        { media: NativeTimelineItem.Media -> viewModel.toggleSelection(media.uriString) }
    }
    val onToggleDateGroupStable = remember(viewModel) {
        { uris: List<String> -> viewModel.toggleSelectionBatch(uris) }
    }
    val onStartDragSelectionStable = remember(viewModel) {
        { uri: String, isSelecting: Boolean -> viewModel.startDragSelection(uri, isSelecting) }
    }
    val onUpdateDragSelectionStable = remember(viewModel) {
        { uris: Set<String> -> viewModel.updateDragSelection(uris) }
    }
    val onEndDragSelectionStable = remember(viewModel) {
        { viewModel.endDragSelection() }
    }
    val onScrolledAwayFromTopStable = remember(viewModel) {
        { isScrolled: Boolean -> viewModel.setTopBarCollapsed(isScrolled) }
    }
    val onSaveScrollPositionStable = remember(viewModel, bucketName) {
        { index: Int, offset: Int -> viewModel.saveGridScrollPosition(bucketName, index, offset) }
    }
    val onScrollDateStateChangedStable = remember {
        { visible: Boolean, dateText: String ->
            showNativeDateBadge = visible
            if (dateText.isNotEmpty()) {
                activeNativeDateBadge = dateText
            }
        }
    }

    val isGridEmpty = remember(timelineLayoutMode, isMosaicEmpty, nativeTimelineItems) {
        derivedStateOf {
            if (timelineLayoutMode == TimelineLayoutMode.EDITORIAL_MOSAIC) {
                isMosaicEmpty
            } else {
                nativeTimelineItems.isEmpty()
            }
        }
    }

    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val pullToRefreshState = rememberPullToRefreshState()
    val haptic = LocalHapticFeedback.current

    val memoriesHeaderContent = remember(shouldShowMemoriesHeader, onThisDayMemories, isMemoriesDismissed, memoriesCarouselStyle) {
        if (shouldShowMemoriesHeader) {
            @Composable {
                MemoriesSpotlightCard(
                    memoryGroups = onThisDayMemories,
                    isDismissed = isMemoriesDismissed,
                    style = memoriesCarouselStyle,
                    onOpenMemory = { group ->
                        activeMemoryReelGroup = group
                    },
                    onDismiss = {
                        viewModel.dismissMemories()
                    },
                    onRestore = {
                        viewModel.uncollapseMemories()
                    }
                )
            }
        } else null
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            viewModel.refreshMedia()
        },
        modifier = Modifier.fillMaxSize(),
        state = pullToRefreshState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullToRefreshState,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = contentPadding.calculateTopPadding())
            )
        }
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            if (timelineLayoutMode == TimelineLayoutMode.EDITORIAL_MOSAIC) {
                EditorialMosaicGridHost(
                    viewModel = viewModel,
                    bucketName = bucketName,
                    selectedFilterIndex = selectedFilterIndex,
                    sortOrder = sortOrder,
                    viewMode = viewMode,
                    albumMediaFilter = albumMediaFilter,
                    gridCellsCount = gridCellsCount,
                    onGridCountChange = onGridCountChange,
                    isSelectionMode = isSelectionMode,
                    selectedUris = selectedUris,
                    onPhotoClick = onPhotoClick,
                    thumbnailCornerRadius = thumbnailCornerRadius,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    contentPadding = contentPadding,
                    shouldShowMemoriesHeader = shouldShowMemoriesHeader,
                    totalMediaCount = totalMediaCount,
                    isRefreshing = isRefreshing,
                    showFastScroller = showFastScroller,
                    showDateBadge = showDateBadge,
                    headerContent = memoriesHeaderContent,
                    onDateBadgeChanged = { visible, dateText ->
                        showMosaicDateBadge = visible
                        if (!dateText.isNullOrBlank()) {
                            activeMosaicDateBadge = dateText
                        }
                    },
                    onLoadStateChanged = { empty, notLoading ->
                        isMosaicEmpty = empty
                        isMosaicNotLoading = notLoading
                    },
                    modifier = modifier
                )
            } else {
                key(bucketName) {
                    val (savedIndex, savedOffset) = remember(bucketName) { viewModel.getSavedGridScrollPosition(bucketName) }
                    val nativeScrollToTopKey = remember(selectedFilterIndex, bucketName, sortOrder, viewMode) {
                        Triple(selectedFilterIndex, bucketName, sortOrder to viewMode)
                    }
                    NativePhotonGrid(
                        items = nativeTimelineItems,
                        initialFirstVisibleItemIndex = savedIndex,
                        initialFirstVisibleItemScrollOffset = savedOffset,
                        gridCellsCount = gridCellsCount,
                        onGridCountChange = onGridCountChange,
                        isSelectionMode = isSelectionMode,
                        selectedUris = selectedUris,
                        favoriteIds = favoriteIds,
                        onMediaClick = onNativeMediaClick,
                        onToggleSelection = onToggleSelectionStable,
                        onToggleDateGroup = onToggleDateGroupStable,
                        onMediaLongClick = onToggleSelectionStable,
                        onStartDragSelection = onStartDragSelectionStable,
                        onUpdateDragSelection = onUpdateDragSelectionStable,
                        onEndDragSelection = onEndDragSelectionStable,
                        thumbnailCornerRadius = thumbnailCornerRadius,
                        contentPadding = contentPadding,
                        headerContent = memoriesHeaderContent,
                        scrollToTopTrigger = if (bucketName == BucketNames.VIDEOS) {
                            viewModel.videosScrollToTopTrigger
                        } else {
                            viewModel.photosScrollToTopTrigger
                        },
                        scrollToTopKey = nativeScrollToTopKey,
                        onScrolledAwayFromTop = onScrolledAwayFromTopStable,
                        onSaveScrollPosition = onSaveScrollPositionStable,
                        onScrollDateStateChanged = if (showDateBadge) onScrollDateStateChangedStable else null,
                        showFastScroller = showFastScroller,
                        showFastScrollerDateBubble = showDateBadge,
                        onFastScrollStateChanged = remember(viewModel) {
                            { active: Boolean -> viewModel.setFastScrolling(active) }
                        }
                    )
                }
            }

            val isSyncRunning by viewModel.isInitialSyncRunning.collectAsState()
            val isNativeTimelineLoading by viewModel.isNativeTimelineLoading.collectAsState()
            val isNativeTimelineLoaded by viewModel.isNativeTimelineLoaded.collectAsState()
            val isNotLoading = if (timelineLayoutMode == TimelineLayoutMode.EDITORIAL_MOSAIC) {
                isMosaicNotLoading
            } else {
                isNativeTimelineLoaded && !isNativeTimelineLoading
            }
            AnimatedVisibility(
                visible = isGridEmpty.value && isSyncRunning,
                enter = fadeIn(MotionTokens.snappySpring()),
                exit = fadeOut(MotionTokens.snappySpring()),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ContainedLoadingIndicator(
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = stringResource(R.string.scanning_media),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isGridEmpty.value && isNotLoading && !isSyncRunning,
                enter = fadeIn(MotionTokens.snappySpring()) +
                    scaleIn(MotionTokens.snappySpring(), initialScale = 0.7f),
                exit = fadeOut(MotionTokens.snappySpring()),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
            ) {
                val emptyIcon = when (bucketName) {
                    "Trash" -> ImageVector.vectorResource(R.drawable.ic_ms_delete)
                    "Favorites" -> ImageVector.vectorResource(R.drawable.ic_ms_check_circle)
                    "search_text", "search_smart" -> ImageVector.vectorResource(R.drawable.ic_ms_search)
                    null -> ImageVector.vectorResource(R.drawable.ic_ms_image)
                    else -> ImageVector.vectorResource(R.drawable.ic_ms_image)
                }
                val (title, subtitle) = when (bucketName) {
                    "Trash" -> stringResource(R.string.empty_trash_title) to stringResource(R.string.empty_trash_sub)
                    "Favorites" -> stringResource(R.string.empty_favorites_title) to stringResource(R.string.empty_favorites_sub)
                    "search_text", "search_smart" -> stringResource(R.string.no_search_results) to stringResource(R.string.empty_search_sub)
                    null -> stringResource(R.string.empty_photos_title) to stringResource(R.string.empty_photos_sub)
                    else -> stringResource(R.string.empty_album_title) to stringResource(R.string.empty_album_sub, bucketName)
                }
                PhotonEmptyState(
                    icon = emptyIcon,
                    title = title,
                    subtitle = subtitle,
                    modifier = Modifier.fillMaxSize(),
                    action = null
                )
            }

            val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            if (contentPadding.calculateTopPadding() > 0.dp) {
                val scrimHeight = statusBarTop + 16.dp
                val scrimColor = MaterialTheme.colorScheme.surfaceContainerLow
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(scrimHeight)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                0.0f to scrimColor.copy(alpha = 0.82f),
                                0.35f to scrimColor.copy(alpha = 0.60f),
                                0.65f to scrimColor.copy(alpha = 0.32f),
                                0.85f to scrimColor.copy(alpha = 0.10f),
                                1.0f to Color.Transparent
                            )
                        )
                )
            }

            val topBarContentPadding = contentPadding.calculateTopPadding()
            val density = LocalDensity.current
            val maxUpwardShiftPx = remember(topBarContentPadding, statusBarTop, density) {
                with(density) {
                    // Expanded top offset: topBarContentPadding + 12dp.
                    // Collapsed top offset: statusBarTop + 8dp.
                    val expandedTop = topBarContentPadding + 12.dp
                    val collapsedTop = statusBarTop + 8.dp
                    (expandedTop - collapsedTop).coerceAtLeast(0.dp).toPx()
                }
            }

            if (showDateBadge) {
                DynamicDateBadge(
                    // Lambda, not a value: reading showDateBadge/activeDateBadge in the screen's
                    // composition subscribed the whole GalleryScreen to state that is written every
                    // ~60ms while scrolling, forcing a full-screen recompose mid-fling. The reads now
                    // happen inside DynamicDateBadge's own (small) restart scope.
                    visible = {
                        !isFastScrolling &&
                            (!isMainTab || topBarCollapseFractionProvider() >= 0.5f) &&
                            (if (timelineLayoutMode == TimelineLayoutMode.EDITORIAL_MOSAIC) showMosaicDateBadge else showNativeDateBadge)
                    },
                    dateText = {
                        if (timelineLayoutMode == TimelineLayoutMode.EDITORIAL_MOSAIC) activeMosaicDateBadge else activeNativeDateBadge
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(
                            top = topBarContentPadding + 12.dp,
                            start = 14.dp
                        )
                        .graphicsLayer {
                            translationY = -topBarCollapseFractionProvider() * maxUpwardShiftPx
                        }
                )
            }

            // Full-screen Memory Reel Viewer
            val activeGroup = activeMemoryReelGroup
            if (activeGroup != null) {
                MemoryReelViewer(
                    group = activeGroup,
                    favoriteIds = favoriteIds,
                    onToggleFavorite = { id -> viewModel.toggleFavorite(id) },
                    onOpenPhotoDetail = { mediaId ->
                        activeMemoryReelGroup = null
                        onPhotoClick(mediaId, null, null)
                    },
                    onDismiss = { activeMemoryReelGroup = null },
                    stripMetadataFlow = viewModel.settingsRepository.stripMetadataOnShareFlow
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun BoxScope.EditorialMosaicGridHost(
    viewModel: GalleryViewModel,
    bucketName: String?,
    selectedFilterIndex: Int,
    sortOrder: SortOrder,
    viewMode: ViewMode,
    albumMediaFilter: AlbumMediaFilter,
    gridCellsCount: Int,
    onGridCountChange: (Int) -> Unit,
    isSelectionMode: Boolean,
    selectedUris: StableUriSet,
    onPhotoClick: (mediaId: String, bucketName: String?, query: String?) -> Unit,
    thumbnailCornerRadius: Float,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    contentPadding: PaddingValues,
    shouldShowMemoriesHeader: Boolean,
    totalMediaCount: Int,
    isRefreshing: Boolean,
    showFastScroller: Boolean,
    showDateBadge: Boolean,
    headerContent: (@Composable () -> Unit)?,
    onDateBadgeChanged: (Boolean, String?) -> Unit,
    onLoadStateChanged: (isEmpty: Boolean, isNotLoading: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val lazyGridState = key(bucketName) {
        val savedPosition = remember(bucketName) { viewModel.getSavedGridScrollPosition(bucketName) }
        rememberLazyGridState(
            initialFirstVisibleItemIndex = savedPosition.first,
            initialFirstVisibleItemScrollOffset = savedPosition.second
        )
    }

    val pagedMedia = viewModel.pagedMedia.collectAsLazyPagingItems()

    var previousFilter by rememberSaveable { mutableIntStateOf(selectedFilterIndex) }
    var previousBucket by rememberSaveable { mutableStateOf(bucketName) }
    var previousSortOrder by rememberSaveable { mutableStateOf(sortOrder) }
    var previousViewMode by rememberSaveable { mutableStateOf(viewMode) }
    var previousAlbumFilter by rememberSaveable { mutableStateOf(albumMediaFilter) }

    LaunchedEffect(selectedFilterIndex, bucketName, sortOrder, viewMode, albumMediaFilter) {
        if (previousFilter != selectedFilterIndex || previousBucket != bucketName || previousSortOrder != sortOrder || previousViewMode != viewMode || previousAlbumFilter != albumMediaFilter) {
            previousFilter = selectedFilterIndex
            previousBucket = bucketName
            previousSortOrder = sortOrder
            previousViewMode = viewMode
            previousAlbumFilter = albumMediaFilter
            viewModel.resetGridScrollPosition(bucketName)
            lazyGridState.scrollToItem(0, 0)
        }
    }

    LaunchedEffect(viewModel, bucketName) {
        if (bucketName == BucketNames.VIDEOS) {
            viewModel.videosScrollToTopTrigger.collect {
                lazyGridState.animateScrollToItem(0, 0)
            }
        } else {
            viewModel.photosScrollToTopTrigger.collect {
                lazyGridState.animateScrollToItem(0, 0)
            }
        }
    }

    LaunchedEffect(lazyGridState, bucketName) {
        snapshotFlow { lazyGridState.isScrollInProgress }
            .distinctUntilChanged()
            .drop(1)
            .collect { inProgress ->
                if (!inProgress) {
                    viewModel.saveGridScrollPosition(
                        bucketName,
                        lazyGridState.firstVisibleItemIndex,
                        lazyGridState.firstVisibleItemScrollOffset
                    )
                }
            }
    }

    LaunchedEffect(bucketName) {
        val count = snapshotFlow { pagedMedia.itemCount }.first { it > 0 }
        val (savedIndex, savedOffset) = viewModel.getSavedGridScrollPosition(bucketName)
        if (savedIndex > 0 && count > savedIndex && lazyGridState.firstVisibleItemIndex == 0) {
            lazyGridState.scrollToItem(savedIndex, savedOffset)
        }
    }

    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) {
            val (savedIndex, savedOffset) = viewModel.getSavedGridScrollPosition(bucketName)
            if (savedIndex > 0 && pagedMedia.itemCount > savedIndex) {
                lazyGridState.scrollToItem(savedIndex, savedOffset)
            }
        }
    }

    LaunchedEffect(pagedMedia) {
        snapshotFlow {
            (pagedMedia.itemCount == 0) to (pagedMedia.loadState.refresh is LoadState.NotLoading)
        }
            .distinctUntilChanged()
            .collect { (empty, notLoading) ->
                onLoadStateChanged(empty, notLoading)
            }
    }

    LaunchedEffect(lazyGridState, showDateBadge) {
        if (!showDateBadge) {
            onDateBadgeChanged(false, null)
            return@LaunchedEffect
        }
        var cachedDateSeconds = -1L
        var cachedDateString = ""
        var badgeVisible = false

        @OptIn(FlowPreview::class)
        snapshotFlow { lazyGridState.firstVisibleItemIndex to lazyGridState.isScrollInProgress }
            .debounce(40L)
            .collectLatest { (index, inProgress) ->
                var emittedDate: String? = null
                val atTop = index <= 0 && !lazyGridState.canScrollBackward
                if (!atTop && index in 0 until pagedMedia.itemCount) {
                    val listItem = pagedMedia.peek(index)
                    val dateStr = when (listItem) {
                        is GalleryListItem.Header -> listItem.title

                        is GalleryListItem.Item -> {
                            val seconds = listItem.galleryItem.dateAdded
                            if (seconds > 0) {
                                val dayStart = (seconds / 86400) * 86400
                                if (dayStart != cachedDateSeconds) {
                                    cachedDateSeconds = dayStart
                                    cachedDateString = GalleryViewModel.formatGroupHeader(seconds)
                                }
                                cachedDateString
                            } else null
                        }

                        null -> null
                    }
                    if (!dateStr.isNullOrBlank()) {
                        emittedDate = dateStr
                    }
                }
                if (atTop) {
                    badgeVisible = false
                    onDateBadgeChanged(false, null)
                } else if (inProgress) {
                    if (emittedDate != null) {
                        badgeVisible = true
                        onDateBadgeChanged(true, emittedDate)
                    }
                } else if (badgeVisible) {
                    if (emittedDate != null) onDateBadgeChanged(true, emittedDate)
                    delay(1000)
                    badgeVisible = false
                    onDateBadgeChanged(false, null)
                }
            }
    }

    val onMosaicMediaClick = remember(viewModel, bucketName, onPhotoClick, lazyGridState) {
        { item: GalleryItem ->
            if (viewModel.isSelectionMode.value) {
                viewModel.toggleSelection(item.uri.toString())
            } else {
                viewModel.saveGridScrollPosition(
                    bucketName,
                    lazyGridState.firstVisibleItemIndex,
                    lazyGridState.firstVisibleItemScrollOffset
                )
                viewModel.setInitialDetailItem(item, bucketName)
                val query = if (bucketName == "search_text" || bucketName == "search_smart") viewModel.searchQuery.value else null
                onPhotoClick(item.id, bucketName, query)
            }
        }
    }

    PhotonGrid(
        pagedMedia = pagedMedia,
        lazyGridState = lazyGridState,
        gridCellsCount = gridCellsCount,
        onGridCountChange = onGridCountChange,
        isSelectionMode = isSelectionMode,
        selectedUris = selectedUris,
        onMediaClick = onMosaicMediaClick,
        viewMode = viewMode,
        thumbnailCornerRadius = thumbnailCornerRadius,
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
        viewModel = viewModel,
        modifier = modifier,
        contentPadding = contentPadding,
        timelineLayoutMode = TimelineLayoutMode.EDITORIAL_MOSAIC,
        showMatchBadge = (bucketName == "search_text" || bucketName == "search_smart"),
        headerContent = headerContent
    )

    if (showFastScroller) {
        FastScroller(
            lazyGridState = lazyGridState,
            pagedMedia = pagedMedia,
            headerOffset = if (shouldShowMemoriesHeader) 1 else 0,
            gridCellsCount = gridCellsCount,
            totalMediaCount = totalMediaCount,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(
                    top = contentPadding.calculateTopPadding(),
                    bottom = contentPadding.calculateBottomPadding()
                )
        )
    }
}

@Composable
fun FastScroller(
    lazyGridState: LazyGridState,
    pagedMedia: LazyPagingItems<GalleryListItem>,
    modifier: Modifier = Modifier,
    headerOffset: Int = 0,
    gridCellsCount: Int = 3,
    totalMediaCount: Int = 0
) {
    // Read here, not in the caller: keeps the paging snapshot subscription out of the
    // screen's restart scope.
    if (pagedMedia.itemCount < 50 && totalMediaCount < 50) return

    // Sample header density once when the first page lands, then lock it so the scrollbar track
    // denominator NEVER fluctuates or jumps while scrolling or loading subsequent pages.
    var sampledHeaderRatio by remember { mutableFloatStateOf(0.06f) }
    var hasSampledHeaders by remember { mutableStateOf(false) }

    val loadedCount = pagedMedia.itemCount
    if (!hasSampledHeaders && loadedCount >= 40) {
        val sampleSize = minOf(loadedCount, 150)
        var headers = 0
        for (i in 0 until sampleSize) {
            val item = if (i in 0 until loadedCount) pagedMedia.peek(i) else null
            if (item is GalleryListItem.Header) headers++
        }
        sampledHeaderRatio = (headers.toFloat() / sampleSize.toFloat()).coerceIn(0.02f, 0.25f)
        hasSampledHeaders = true
    }

    // Stable upfront total items count derived from Room SQLite count + sampled date headers:
    // Completely eliminates denominator expansion and jumping during fresh scrolling,
    // while accurately reflecting the entire gallery without premature bottom-sticking!
    val totalEstimatedItems = remember(totalMediaCount, sampledHeaderRatio, loadedCount > 0) {
        val baseCount = if (totalMediaCount > 0) totalMediaCount else maxOf(loadedCount, 1)
        val estimatedHeaders = (baseCount.toFloat() * sampledHeaderRatio).toInt().coerceAtLeast(0)
        maxOf(baseCount + estimatedHeaders + headerOffset, loadedCount)
    }

    val todayLabel = stringResource(R.string.today)
    val yesterdayLabel = stringResource(R.string.yesterday)
    ExpressiveScrollBar(
        gridState = lazyGridState,
        totalItemsCount = totalEstimatedItems,
        labelProvider = { index ->
            val adjusted = (index - headerOffset).coerceAtLeast(0)
            if (adjusted in 0 until pagedMedia.itemCount) {
                val raw = when (val item = pagedMedia.peek(adjusted)) {
                    is GalleryListItem.Header -> item.title
                    is GalleryListItem.Item -> GalleryViewModel.formatGroupHeader(item.galleryItem.dateAdded)
                    null -> null
                }
                when (raw) {
                    "Today" -> todayLabel
                    "Yesterday" -> yesterdayLabel
                    else -> raw
                }
            } else {
                null
            }
        },
        modifier = modifier
    )
}

@Composable
private fun DynamicDateBadge(
    visible: () -> Boolean,
    dateText: () -> String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible() && !dateText().isNullOrBlank(),
        enter = fadeIn(animationSpec = MotionTokens.fastEffectsSpec()),
        exit = fadeOut(animationSpec = MotionTokens.fastEffectsSpec()),
        modifier = modifier
    ) {
        Surface(
            shape = ShapeFull,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shadowElevation = 3.dp,
            border = BorderStroke(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
        ) {
            val rawDate = dateText() ?: ""
            val displayDate = when (rawDate) {
                "Today" -> stringResource(R.string.today)
                "Yesterday" -> stringResource(R.string.yesterday)
                else -> rawDate
            }
            Text(
                text = displayDate,
                style = TimelineDateHeaderStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(
                    horizontal = 12.dp,
                    vertical = 6.dp
                )
            )
        }
    }
}
