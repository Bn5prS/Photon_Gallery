@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.inferno.gallery.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.inferno.gallery.R
import com.inferno.gallery.data.ThumbnailScrollThrottle
import com.inferno.gallery.data.TimelineLayoutMode
import com.inferno.gallery.ui.GalleryItem
import com.inferno.gallery.ui.GalleryListItem
import com.inferno.gallery.ui.GalleryViewModel
import com.inferno.gallery.ui.StableUriSet
import com.inferno.gallery.ui.ViewMode
import com.inferno.gallery.ui.setTopBarCollapsed
import com.inferno.gallery.ui.utils.isWideScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
// Clean 2dp gap between thumbnails in the gallery grid
private val ThumbnailGridSpacing = 2.dp

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PhotonGrid(
    pagedMedia: LazyPagingItems<GalleryListItem>,
    lazyGridState: LazyGridState,
    gridCellsCount: Int,
    onGridCountChange: (Int) -> Unit,
    isSelectionMode: Boolean,
    selectedUris: StableUriSet,
    onMediaClick: (GalleryItem) -> Unit,
    viewMode: ViewMode,
    thumbnailCornerRadius: Float,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    viewModel: GalleryViewModel,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    timelineLayoutMode: TimelineLayoutMode = TimelineLayoutMode.STANDARD_GRID,
    showMatchBadge: Boolean = false,
    headerContent: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val gridSpacing = if (isWideScreen()) 5.dp else ThumbnailGridSpacing

    // Hoisted static image vectors resolved once per grid, avoiding per-cell recomposition lookups
    val videoIconVector = ImageVector.vectorResource(R.drawable.ic_ms_play_arrow)
    val checkIconVector = ImageVector.vectorResource(R.drawable.ic_ms_check)
    val favoriteIconVector = ImageVector.vectorResource(R.drawable.ic_ms_favorite_filled)
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val faceQualityByMediaId = if (timelineLayoutMode == TimelineLayoutMode.EDITORIAL_MOSAIC) {
        viewModel.faceQualityByMediaId.collectAsState().value
    } else {
        emptyMap()
    }

    // ── Live Pinch-to-Zoom Spring Animation & Scale State ───────────────────────
    var isPinching by remember { mutableStateOf(false) }
    val livePinchScaleAnim = remember { Animatable(1f) }
    val pinchScaleScope = rememberCoroutineScope()

    val basePinchModifier = Modifier
        .fillMaxSize()
        .smoothGridPinchZoom(
            gridCellsCount = gridCellsCount,
            onGridCountChange = onGridCountChange,
            isSelectionMode = isSelectionMode,
            haptic = haptic,
            onPinchScaleChange = { scale, _ ->
                isPinching = true
                pinchScaleScope.launch {
                    livePinchScaleAnim.snapTo(scale.coerceIn(0.84f, 1.20f))
                }
            },
            onPinchEnd = {
                pinchScaleScope.launch {
                    try {
                        livePinchScaleAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = 0.80f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    } finally {
                        isPinching = false
                    }
                }
            }
        )
        .graphicsLayer {
            val scale = livePinchScaleAnim.value
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin.Center
        }

    LaunchedEffect(lazyGridState) {
        snapshotFlow {
            lazyGridState.firstVisibleItemIndex > 0 || lazyGridState.firstVisibleItemScrollOffset > 32
        }
            .distinctUntilChanged()
            .collect { isScrolled ->
                viewModel.setTopBarCollapsed(isScrolled)
            }
    }

    LaunchedEffect(lazyGridState) {
        snapshotFlow { lazyGridState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                ThumbnailScrollThrottle.isFastScrolling = scrolling
            }
    }

    val visibleCellBounds = remember { mutableMapOf<String, Rect>() }
    val onCellBoundsChanged = remember {
        { key: String, rect: Rect ->
            visibleCellBounds[key] = rect
        }
    }
    val onCellBoundsDisposed = remember {
        { key: String ->
            visibleCellBounds.remove(key)
            Unit
        }
    }

    DisposableEffect(Unit) {
        val resolver: (String) -> Rect? = { key -> visibleCellBounds[key] }
        MediaTransitionRegistry.registerResolver(resolver)
        onDispose {
            MediaTransitionRegistry.unregisterResolver(resolver)
            visibleCellBounds.clear()
            isPinching = false
            ThumbnailScrollThrottle.isFastScrolling = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(modifier = basePinchModifier) {
            when (timelineLayoutMode) {
                TimelineLayoutMode.EDITORIAL_MOSAIC -> {
                    // ── Editorial Mosaic Layout (Date-Grid Hero Architecture) ──
                    val mosaicCols = gridCellsCount.coerceIn(2, 8)
                    val mosaicDisplayItems = remember(
                        pagedMedia.itemSnapshotList,
                        mosaicCols,
                        favoriteIds,
                        faceQualityByMediaId
                    ) {
                        buildMosaicDisplayItems(
                            pagedMedia = pagedMedia,
                            columns = mosaicCols,
                            favoriteIds = favoriteIds,
                            faceQualityByMediaId = faceQualityByMediaId
                        )
                    }

                    // Keep timeline anchored at (0, 0) when new items prepend while sitting at the top
                    var wasMosaicAtTop by remember { mutableStateOf(true) }
                    LaunchedEffect(lazyGridState) {
                        snapshotFlow {
                            Triple(
                                lazyGridState.isScrollInProgress,
                                lazyGridState.firstVisibleItemIndex,
                                lazyGridState.firstVisibleItemScrollOffset
                            )
                        }.collect { (scrolling, idx, offset) ->
                            if (scrolling || (idx == 0 && offset <= 4)) {
                                wasMosaicAtTop = (idx == 0 && offset <= 4)
                            }
                        }
                    }
                    val topMosaicSignature = remember(mosaicDisplayItems) {
                        mosaicDisplayItems.take(2).joinToString("|") { it.key }
                    }
                    LaunchedEffect(topMosaicSignature) {
                        if (wasMosaicAtTop && !lazyGridState.isScrollInProgress && mosaicDisplayItems.isNotEmpty()) {
                            if (lazyGridState.firstVisibleItemIndex != 0 || lazyGridState.firstVisibleItemScrollOffset != 0) {
                                lazyGridState.scrollToItem(0, 0)
                                viewModel.setTopBarCollapsed(false)
                            }
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(mosaicCols),
                        state = lazyGridState,
                        contentPadding = contentPadding,
                        verticalArrangement = Arrangement.spacedBy(gridSpacing),
                        horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                        modifier = Modifier
                            .fillMaxSize()
                            .gridDragSelectGesture(
                                lazyGridState = lazyGridState,
                                pagedMedia = pagedMedia,
                                viewModel = viewModel,
                                hapticFeedback = haptic,
                                coroutineScope = coroutineScope,
                                headerOffset = if (headerContent != null) 1 else 0,
                                mosaicDisplayItems = mosaicDisplayItems
                            )
                    ) {
                        if (headerContent != null) {
                            item(
                                key = "grid_top_header_content",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "header_content"
                            ) {
                                headerContent()
                            }
                        }
                        items(
                            count = mosaicDisplayItems.size,
                            key = { idx -> mosaicDisplayItems[idx].key },
                            contentType = { idx ->
                                when (mosaicDisplayItems[idx]) {
                                    is MosaicDisplayItem.HeaderItem -> "header"
                                    is MosaicDisplayItem.BigTileItem -> "big"
                                    is MosaicDisplayItem.QuadTileItem -> "quad"
                                    is MosaicDisplayItem.PairTileItem -> "pair"
                                    is MosaicDisplayItem.SingleItem -> "single"
                                }
                            },
                            span = { idx ->
                                when (val item = mosaicDisplayItems[idx]) {
                                    is MosaicDisplayItem.HeaderItem -> GridItemSpan(maxLineSpan)
                                    is MosaicDisplayItem.BigTileItem -> GridItemSpan(item.span.coerceIn(1, mosaicCols))
                                    is MosaicDisplayItem.QuadTileItem -> GridItemSpan(2.coerceIn(1, mosaicCols))
                                    is MosaicDisplayItem.PairTileItem -> GridItemSpan(1)
                                    is MosaicDisplayItem.SingleItem -> GridItemSpan(1)
                                }
                            }
                        ) { idx ->
                            when (val item = mosaicDisplayItems[idx]) {
                                is MosaicDisplayItem.HeaderItem -> {
                                    if (item.sourceIndex < pagedMedia.itemCount) {
                                        pagedMedia[item.sourceIndex]
                                    }
                                    if (viewMode != ViewMode.Immersive) {
                                        TimelineSectionHeader(title = item.header.title)
                                    }
                                }

                                is MosaicDisplayItem.BigTileItem -> {
                                    if (item.sourceIndex < pagedMedia.itemCount) {
                                        pagedMedia[item.sourceIndex]
                                    }
                                    val isSelected = selectedUris.contains(item.item.uriString)
                                    val isFav = favoriteIds.contains(item.item.id)
                                    OptimizedThumbnailCell(
                                        modifier = Modifier,
                                        item = item.item,
                                        sharedTransitionScope = sharedTransitionScope,
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        onClick = onMediaClick,
                                        isSelected = isSelected,
                                        gridCellsCount = mosaicCols,
                                        thumbnailCornerRadius = thumbnailCornerRadius,
                                        aspectRatio = item.aspectRatio,
                                        videoIconVector = videoIconVector,
                                        checkIconVector = checkIconVector,
                                        favoriteIconVector = favoriteIconVector,
                                        isFavorite = isFav,
                                        showMatchBadge = showMatchBadge,
                                        targetPxOverride = mosaicCellTargetPxOverride(item),
                                        useContainerTransform = true,
                                        recordLaunchBounds = !isSelectionMode,
                                        onBoundsChanged = onCellBoundsChanged,
                                        onBoundsDisposed = onCellBoundsDisposed
                                    )
                                }

                                is MosaicDisplayItem.QuadTileItem -> {
                                    item.sourceIndices.forEach { srcIdx ->
                                        if (srcIdx < pagedMedia.itemCount) {
                                            pagedMedia[srcIdx]
                                        }
                                    }
                                    Box(modifier = Modifier.aspectRatio(1.0f)) {
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalArrangement = Arrangement.spacedBy(gridSpacing)
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.spacedBy(gridSpacing)
                                            ) {
                                                for (i in 0..1) {
                                                    val subItem = item.items.getOrNull(i)
                                                    if (subItem != null) {
                                                        val cellModifier = Modifier
                                                            .weight(1f)
                                                            .aspectRatio(1f)
                                                        key(subItem.id) {
                                                            val isSubSelected = selectedUris.contains(subItem.uriString)
                                                            val isSubFav = favoriteIds.contains(subItem.id)
                                                            OptimizedThumbnailCell(
                                                                modifier = cellModifier,
                                                                item = subItem,
                                                                sharedTransitionScope = sharedTransitionScope,
                                                                animatedVisibilityScope = animatedVisibilityScope,
                                                                onClick = onMediaClick,
                                                                isSelected = isSubSelected,
                                                                gridCellsCount = mosaicCols,
                                                                thumbnailCornerRadius = thumbnailCornerRadius,
                                                                aspectRatio = 1.0f,
                                                                videoIconVector = videoIconVector,
                                                                checkIconVector = checkIconVector,
                                                                favoriteIconVector = favoriteIconVector,
                                                                isFavorite = isSubFav,
                                                                showMatchBadge = showMatchBadge,
                                                                useContainerTransform = true,
                                                                recordLaunchBounds = !isSelectionMode,
                                                                onBoundsChanged = onCellBoundsChanged,
                                                                onBoundsDisposed = onCellBoundsDisposed
                                                            )
                                                        }
                                                    } else {
                                                        Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.spacedBy(gridSpacing)
                                            ) {
                                                for (i in 2..3) {
                                                    val subItem = item.items.getOrNull(i)
                                                    if (subItem != null) {
                                                        val cellModifier = Modifier
                                                            .weight(1f)
                                                            .aspectRatio(1f)
                                                        key(subItem.id) {
                                                            val isSubSelected = selectedUris.contains(subItem.uriString)
                                                            val isSubFav = favoriteIds.contains(subItem.id)
                                                            OptimizedThumbnailCell(
                                                                modifier = cellModifier,
                                                                item = subItem,
                                                                sharedTransitionScope = sharedTransitionScope,
                                                                animatedVisibilityScope = animatedVisibilityScope,
                                                                onClick = onMediaClick,
                                                                isSelected = isSubSelected,
                                                                gridCellsCount = mosaicCols,
                                                                thumbnailCornerRadius = thumbnailCornerRadius,
                                                                aspectRatio = 1.0f,
                                                                videoIconVector = videoIconVector,
                                                                checkIconVector = checkIconVector,
                                                                favoriteIconVector = favoriteIconVector,
                                                                isFavorite = isSubFav,
                                                                showMatchBadge = showMatchBadge,
                                                                useContainerTransform = true,
                                                                recordLaunchBounds = !isSelectionMode,
                                                                onBoundsChanged = onCellBoundsChanged,
                                                                onBoundsDisposed = onCellBoundsDisposed
                                                            )
                                                        }
                                                    } else {
                                                        Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                is MosaicDisplayItem.PairTileItem -> {
                                    item.sourceIndices.forEach { srcIdx ->
                                        if (srcIdx < pagedMedia.itemCount) {
                                            pagedMedia[srcIdx]
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(gridSpacing)
                                    ) {
                                        for (i in 0..1) {
                                            val subItem = item.items.getOrNull(i)
                                            if (subItem != null) {
                                                key(subItem.id) {
                                                    val isSubSelected = selectedUris.contains(subItem.uriString)
                                                    val isSubFav = favoriteIds.contains(subItem.id)
                                                    OptimizedThumbnailCell(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(1f),
                                                        item = subItem,
                                                        sharedTransitionScope = sharedTransitionScope,
                                                        animatedVisibilityScope = animatedVisibilityScope,
                                                        onClick = onMediaClick,
                                                        isSelected = isSubSelected,
                                                        gridCellsCount = mosaicCols,
                                                        thumbnailCornerRadius = thumbnailCornerRadius,
                                                        aspectRatio = 1.0f,
                                                        videoIconVector = videoIconVector,
                                                        checkIconVector = checkIconVector,
                                                        favoriteIconVector = favoriteIconVector,
                                                        isFavorite = isSubFav,
                                                        showMatchBadge = showMatchBadge,
                                                        useContainerTransform = true,
                                                        recordLaunchBounds = !isSelectionMode,
                                                        onBoundsChanged = onCellBoundsChanged,
                                                        onBoundsDisposed = onCellBoundsDisposed
                                                    )
                                                }
                                            } else {
                                                Spacer(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(1f)
                                                )
                                            }
                                        }
                                    }
                                }

                                is MosaicDisplayItem.SingleItem -> {
                                    if (item.sourceIndex < pagedMedia.itemCount) {
                                        pagedMedia[item.sourceIndex]
                                    }
                                    val isSelected = selectedUris.contains(item.item.uriString)
                                    val isFav = favoriteIds.contains(item.item.id)
                                    OptimizedThumbnailCell(
                                        modifier = Modifier,
                                        item = item.item,
                                        sharedTransitionScope = sharedTransitionScope,
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        onClick = onMediaClick,
                                        isSelected = isSelected,
                                        gridCellsCount = mosaicCols,
                                        thumbnailCornerRadius = thumbnailCornerRadius,
                                        aspectRatio = 1.0f,
                                        videoIconVector = videoIconVector,
                                        checkIconVector = checkIconVector,
                                        favoriteIconVector = favoriteIconVector,
                                        isFavorite = isFav,
                                        showMatchBadge = showMatchBadge,
                                        targetPxOverride = mosaicCellTargetPxOverride(item),
                                        useContainerTransform = true,
                                        recordLaunchBounds = !isSelectionMode,
                                        onBoundsChanged = onCellBoundsChanged,
                                        onBoundsDisposed = onCellBoundsDisposed
                                    )
                                }
                            }
                        }
                    }
                }

                TimelineLayoutMode.STANDARD_GRID -> {
                    // ── Standard Uniform Square Grid ──────────────────────────────
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridCellsCount),
                        state = lazyGridState,
                        contentPadding = contentPadding,
                        verticalArrangement = Arrangement.spacedBy(gridSpacing),
                        horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                        modifier = Modifier
                            .fillMaxSize()
                            .gridDragSelectGesture(
                                lazyGridState = lazyGridState,
                                pagedMedia = pagedMedia,
                                viewModel = viewModel,
                                hapticFeedback = haptic,
                                coroutineScope = coroutineScope,
                                headerOffset = if (headerContent != null) 1 else 0
                            )
                    ) {
                        if (headerContent != null) {
                            item(
                                key = "grid_top_header_content",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "header_content"
                            ) {
                                headerContent()
                            }
                        }
                        items(
                            count = pagedMedia.itemCount,
                            key = pagedMedia.itemKey { item ->
                                when (item) {
                                    is GalleryListItem.Header -> "header_${item.id}"
                                    is GalleryListItem.Item -> item.galleryItem.id
                                }
                            },
                            contentType = pagedMedia.itemContentType { item ->
                                if (item is GalleryListItem.Header) "header" else "media"
                            },
                            span = { index ->
                                val listItem = if (index < pagedMedia.itemCount) pagedMedia.peek(index) else null
                                if (listItem is GalleryListItem.Header) GridItemSpan(maxLineSpan)
                                else GridItemSpan(1)
                            }
                        ) { index ->
                            val listItem = pagedMedia[index]
                            if (listItem is GalleryListItem.Header && viewMode != ViewMode.Immersive) {
                                TimelineSectionHeader(
                                    title = listItem.title,
                                    modifier = Modifier
                                )
                            } else if (listItem is GalleryListItem.Item) {
                                val item = listItem.galleryItem
                                val isSelected = selectedUris.contains(item.uriString)
                                val isFav = favoriteIds.contains(item.id)

                                OptimizedThumbnailCell(
                                    modifier = Modifier,
                                    item = item,
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    onClick = onMediaClick,
                                    isSelected = isSelected,
                                    gridCellsCount = gridCellsCount,
                                    thumbnailCornerRadius = thumbnailCornerRadius,
                                    aspectRatio = 1.0f,
                                    videoIconVector = videoIconVector,
                                    checkIconVector = checkIconVector,
                                    favoriteIconVector = favoriteIconVector,
                                    isFavorite = isFav,
                                    showMatchBadge = showMatchBadge,
                                    useContainerTransform = true,
                                    recordLaunchBounds = !isSelectionMode,
                                    onBoundsChanged = onCellBoundsChanged,
                                    onBoundsDisposed = onCellBoundsDisposed
                                )
                            } else {
                                val placeholderShape = remember(thumbnailCornerRadius) {
                                    if (thumbnailCornerRadius > 0f) RoundedCornerShape(thumbnailCornerRadius.dp) else null
                                }
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1.0f)
                                        .run { if (placeholderShape != null) clip(placeholderShape) else this }
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Timeline section date group header composable.
 */
