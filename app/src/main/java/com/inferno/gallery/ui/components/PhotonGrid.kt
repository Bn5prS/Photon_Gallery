@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.inferno.gallery.ui.components

import androidx.compose.ui.res.stringResource

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.splineBasedDecay
import androidx.compose.animation.fadeIn
import com.inferno.gallery.ui.utils.tick
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import androidx.paging.compose.itemContentType
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import coil3.size.Precision
import com.inferno.gallery.R
import com.inferno.gallery.data.TimelineLayoutMode
import com.inferno.gallery.ui.GalleryItem
import com.inferno.gallery.ui.GalleryListItem
import com.inferno.gallery.ui.GalleryViewModel
import com.inferno.gallery.ui.StableUriSet
import com.inferno.gallery.ui.ViewMode
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeExtraSmall
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeNone
import com.inferno.gallery.ui.theme.TimelineDateHeaderStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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
    val gridSpacing = if (com.inferno.gallery.ui.utils.isWideScreen()) 5.dp else ThumbnailGridSpacing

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
                com.inferno.gallery.data.ThumbnailScrollThrottle.isFastScrolling = scrolling
            }
    }

    val visibleCellBounds = remember { mutableMapOf<String, androidx.compose.ui.geometry.Rect>() }
    val onCellBoundsChanged = remember {
        { key: String, rect: androidx.compose.ui.geometry.Rect ->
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
        val resolver: (String) -> androidx.compose.ui.geometry.Rect? = { key -> visibleCellBounds[key] }
        MediaTransitionRegistry.registerResolver(resolver)
        onDispose {
            MediaTransitionRegistry.unregisterResolver(resolver)
            visibleCellBounds.clear()
            isPinching = false
            com.inferno.gallery.data.ThumbnailScrollThrottle.isFastScrolling = false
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
                                                        androidx.compose.runtime.key(subItem.id) {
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
                                                        androidx.compose.runtime.key(subItem.id) {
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
                                                androidx.compose.runtime.key(subItem.id) {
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
@Composable
fun TimelineSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = 14.dp,
                end = 14.dp,
                top = 14.dp,
                bottom = 8.dp
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        val displayTitle = when (title) {
            "Today" -> stringResource(R.string.today)
            "Yesterday" -> stringResource(R.string.yesterday)
            else -> title
        }
        Text(
            text = displayTitle,
            style = TimelineDateHeaderStyle,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = androidx.compose.ui.text.style.TextAlign.Start
        )
    }
}

private val SelectionBorderStroke = BorderStroke(2.5.dp, Color.White)

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
fun OptimizedThumbnailCell(
    item: GalleryItem,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onClick: (GalleryItem) -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: ((GalleryItem) -> Unit)? = null,
    isSelected: Boolean = false,
    gridCellsCount: Int = 3,
    thumbnailCornerRadius: Float = 0f,
    aspectRatio: Float = 1.0f,
    videoIconVector: ImageVector = ImageVector.vectorResource(R.drawable.ic_ms_videocam),
    checkIconVector: ImageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
    favoriteIconVector: ImageVector = ImageVector.vectorResource(R.drawable.ic_ms_favorite_filled),
    isFavorite: Boolean = false,
    showMatchBadge: Boolean = false,
    targetPxOverride: Int? = null,
    useContainerTransform: Boolean = false,
    recordLaunchBounds: Boolean = true,
    onBoundsChanged: ((String, androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    onBoundsDisposed: ((String) -> Unit)? = null
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var cellBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    // Hoisted click handlers. PhotonGrid passes no onLongClick (long-press there is owned by
    // gridDragSelectGesture on the grid itself, so cells stay on plain clickable and don't add
    // a second long-press detector competing for the pointer stream). SearchScreen, which has
    // no grid-level drag-select, does supply one.
    val clickHandler = remember(item, onClick, useContainerTransform, recordLaunchBounds, thumbnailCornerRadius) {
        {
            if (useContainerTransform && recordLaunchBounds) {
                cellBounds?.let { rect ->
                    MediaTransitionRegistry.setLaunchBounds(
                        mediaKey = item.uriString,
                        rect = rect,
                        cornerRadiusDp = thumbnailCornerRadius
                    )
                }
            }
            onClick(item)
        }
    }
    val longClickHandler = remember(item, onLongClick) {
        if (onLongClick != null) {
            {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                onLongClick(item)
            }
        } else null
    }

    val cellShape = remember(thumbnailCornerRadius) {
        if (thumbnailCornerRadius > 0f) RoundedCornerShape(thumbnailCornerRadius.dp) else null
    }
    val sharedContentKey = remember(item.uriString) { "photo_${item.uriString}" }

    val boundsModifier = if (useContainerTransform) {
        Modifier.onGloballyPositioned { coords ->
            if (coords.isAttached) {
                val rect = coords.boundsInWindow()
                cellBounds = rect
                onBoundsChanged?.invoke(item.uriString, rect)
            }
        }
    } else {
        Modifier
    }

    if (useContainerTransform && onBoundsDisposed != null) {
        DisposableEffect(item.uriString) {
            onDispose { onBoundsDisposed(item.uriString) }
        }
    }

    // Shared bounds transition is active for standard grid densities (1-5 columns)
    val sharedTransitionModifier = if (!useContainerTransform && gridCellsCount <= 5) {
        with(sharedTransitionScope) {
            val overlayClip = remember(cellShape) { OverlayClip(cellShape ?: ShapeNone) }
            Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key = sharedContentKey),
                animatedVisibilityScope = animatedVisibilityScope,
                enter = CellEnterFade,
                exit = CellExitFade,
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(),
                clipInOverlayDuringTransition = overlayClip,
                boundsTransform = SharedBoundsTransform
            )
        }
    } else {
        Modifier
    }

    val cellInteractionSource = remember { MutableInteractionSource() }
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = cellInteractionSource,
            indication = null,
            onClick = clickHandler,
            onLongClick = longClickHandler
        )
    } else {
        Modifier.clickable(
            interactionSource = cellInteractionSource,
            indication = null,
            onClick = clickHandler
        )
    }

    val selectionModifier = if (isSelected) {
        Modifier.graphicsLayer {
            scaleX = 0.88f
            scaleY = 0.88f
        }
    } else {
        Modifier
    }

    // Single unified Box — provides the M3 surfaceContainer skeleton canvas tile
    // ensuring the grid cell skeleton is always visible before and during thumbnail loading.
    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .then(selectionModifier)
            .then(boundsModifier)
            .then(sharedTransitionModifier)
            .run { if (cellShape != null) clip(cellShape) else this }
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(clickModifier)
    ) {
        PhotonGridThumbnail(
            item = item,
            gridCellsCount = gridCellsCount,
            videoIconVector = videoIconVector,
            isFavorite = isFavorite,
            targetPxOverride = targetPxOverride
        )

        // ── Search Match Reason Badge & Snippet Overlay ───────────────────────
        if (showMatchBadge && item.matchType != null) {
            SearchMatchBadge(
                matchType = item.matchType,
                matchSnippet = item.matchSnippet,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
            )

            if (!item.matchSnippet.isNullOrBlank() && item.matchType in setOf("OCR", "SEMANTIC", "LOCATION")) {
                val snippetModifier = if (item.isVideo) {
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 2.dp, start = 3.dp)
                        .fillMaxWidth(0.6f)
                } else {
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                }
                SearchSnippetOverlay(
                    snippet = item.matchSnippet,
                    modifier = snippetModifier
                )
            }
        }

        // Photo Stack burst badge (Top-End) using Material Symbols burst_mode
        if (item.stackCount > 1 && !isSelected) {
            val badgePadding = when {
                gridCellsCount <= 4 -> 5.dp
                else -> 3.dp
            }
            val iconSize = when {
                gridCellsCount <= 3 -> 13.dp
                gridCellsCount <= 5 -> 11.dp
                else -> 9.dp
            }
            val fontSizeSp = when {
                gridCellsCount <= 3 -> 10.sp
                gridCellsCount <= 5 -> 9.sp
                else -> 8.sp
            }
            Surface(
                shape = ShapeFull,
                color = Color(0xBC0F0F14),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(badgePadding)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_burst_mode),
                        contentDescription = stringResource(R.string.stack_popup_title),
                        tint = Color.White,
                        modifier = Modifier.size(iconSize)
                    )
                    if (gridCellsCount < 7) {
                        Text(
                            text = "${item.stackCount}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = fontSizeSp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = fontSizeSp
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Selection overlay checkmark badge with solid white contrast border
        if (isSelected) {
            val checkPadding = when {
                gridCellsCount <= 4 -> 6.dp
                gridCellsCount <= 6 -> 4.dp
                else -> 2.dp
            }
            val checkBadgeSize = when {
                gridCellsCount <= 3 -> 24.dp
                gridCellsCount <= 5 -> 20.dp
                gridCellsCount == 6 -> 17.dp
                else -> 14.dp
            }
            val checkIconSize = when {
                gridCellsCount <= 3 -> 15.dp
                gridCellsCount <= 5 -> 12.dp
                gridCellsCount == 6 -> 10.dp
                else -> 8.5.dp
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(checkPadding)
                    .size(checkBadgeSize)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .border(SelectionBorderStroke, CircleShape)
            ) {
                Icon(
                    imageVector = checkIconVector,
                    contentDescription = stringResource(R.string.cd_selected),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(checkIconSize)
                )
            }
        }

        // Favorite heart badge on Bottom-Start in subtle translucent contrast circle (unified with NativePhotonGrid)
        if (isFavorite) {
            val badgePadding = when {
                gridCellsCount <= 3 -> 6.dp
                gridCellsCount <= 5 -> 4.dp
                else -> 2.dp
            }
            val badgeSize = when {
                gridCellsCount <= 3 -> 22.dp
                gridCellsCount <= 5 -> 18.dp
                gridCellsCount == 6 -> 15.dp
                else -> 12.dp
            }
            val heartSize = when {
                gridCellsCount <= 3 -> 14.dp
                gridCellsCount <= 5 -> 11.dp
                gridCellsCount == 6 -> 9.dp
                else -> 8.dp
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(badgePadding)
                    .size(badgeSize)
                    .background(
                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.38f),
                        shape = CircleShape
                    )
            ) {
                Icon(
                    imageVector = favoriteIconVector,
                    contentDescription = stringResource(R.string.cd_favorite),
                    tint = com.inferno.gallery.ui.theme.LocalHarmonizedColors.current.favorite,
                    modifier = Modifier.size(heartSize)
                )
            }
        }
    }
}

private data class MatchBadgeConfig(
    val iconRes: Int,
    val label: String,
    val containerColor: Color,
    val contentColor: Color
)

@Composable
fun SearchMatchBadge(
    matchType: String,
    matchSnippet: String? = null,
    modifier: Modifier = Modifier
) {
    val config = when (matchType) {
        "OCR" -> MatchBadgeConfig(
            R.drawable.ic_ms_text_fields,
            stringResource(R.string.match_badge_ocr),
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        "NAME" -> MatchBadgeConfig(
            R.drawable.ic_ms_description,
            stringResource(R.string.match_badge_name),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        "FORMAT" -> MatchBadgeConfig(
            R.drawable.ic_ms_image,
            matchSnippet?.take(8) ?: stringResource(R.string.match_badge_format),
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurface
        )
        "SEMANTIC" -> MatchBadgeConfig(
            R.drawable.ic_ms_auto_fix_high,
            stringResource(R.string.match_badge_semantic),
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        "ALBUM" -> MatchBadgeConfig(
            R.drawable.ic_ms_photo_album,
            stringResource(R.string.match_badge_album),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        "LOCATION" -> MatchBadgeConfig(
            R.drawable.ic_ms_location_on,
            stringResource(R.string.match_badge_location),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        "DATE" -> MatchBadgeConfig(
            R.drawable.ic_ms_calendar_month,
            stringResource(R.string.match_badge_date),
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurface
        )
        else -> MatchBadgeConfig(
            R.drawable.ic_ms_search,
            matchType,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurface
        )
    }

    Surface(
        shape = ShapeFull,
        color = config.containerColor.copy(alpha = 0.92f),
        contentColor = config.contentColor,
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(config.iconRes),
                contentDescription = null,
                modifier = Modifier.size(10.dp),
                tint = config.contentColor
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = config.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp
                ),
                color = config.contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SearchSnippetOverlay(
    snippet: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.78f)
                    )
                )
            )
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(
            text = snippet,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ── Shared thumbnail cache key ────────────────────────────────────────────────

/**
 * Size-qualified on purpose. An unqualified key lets a bitmap decoded for one column count
 * satisfy a request for another, and because the key matched Coil would not re-request — the
 * cell stays permanently soft at the larger size. Qualifying also stops screens that do not
 * pass a column count (e.g. SearchScreen) from poisoning the main grid's entries.
 */
fun thumbnailMemoryKey(id: String, sizePx: Int, dateModified: Long = 0L): String =
    if (dateModified > 0L) "t2_${id}_${dateModified}@$sizePx" else "t2_${id}@$sizePx"

/**
 * Shared thumbnail resolution buckets, derived from column count. Used by the grid cells, the
 * scroll-ahead prefetcher and the detail-screen placeholder so their cache keys always agree.
 */
fun thumbnailTargetPx(gridCellsCount: Int): Int = when {
    gridCellsCount <= 2 -> 576
    gridCellsCount == 3 -> 384
    gridCellsCount == 4 -> 288
    gridCellsCount == 5 -> 224
    gridCellsCount == 6 -> 192
    else -> 160
}

// Shared-element fade specs & springs — hoisted so cells don't allocate them per composition
private val CellEnterFade = fadeIn(animationSpec = MotionTokens.fastEffectsSpec())
private val CellExitFade = fadeOut(animationSpec = MotionTokens.fastEffectsSpec())
private val SharedElementSpringSpec = MotionTokens.sharedElementSpring<androidx.compose.ui.geometry.Rect>()
private val SharedBoundsTransform = androidx.compose.animation.BoundsTransform { _, _ -> SharedElementSpringSpec }

// ── Gestures ──────────────────────────────────────────────────────────────────

/**
 * Non-conflicting, smooth two-finger pinch-to-zoom gesture detector for Photon Gallery grids.
 *
 * Never blocks or delays single-finger scrolling, fast flings, or drag-selection.
 * Only engages when two fingers deliberately move apart (zoom in) or together (zoom out)
 * beyond the touch slop threshold.
 */
private fun Modifier.smoothGridPinchZoom(
    gridCellsCount: Int,
    onGridCountChange: (Int) -> Unit,
    isSelectionMode: Boolean,
    haptic: HapticFeedback,
    onPinchScaleChange: (scale: Float, centroid: Offset) -> Unit,
    onPinchEnd: () -> Unit
): Modifier = composed {
    val currentGridCount by rememberUpdatedState(gridCellsCount)
    val currentOnGridCountChange by rememberUpdatedState(onGridCountChange)
    val currentIsSelectionMode by rememberUpdatedState(isSelectionMode)
    val currentOnPinchScaleChange by rememberUpdatedState(onPinchScaleChange)
    val currentOnPinchEnd by rememberUpdatedState(onPinchEnd)

    Modifier.pointerInput(Unit) {
        val touchSlop = viewConfiguration.touchSlop

        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)

            if (currentIsSelectionMode) return@awaitEachGesture

            var initialDistance = -1f
            var pinchActive = false
            var pinchEverActivated = false
            var lastChangeTime = 0L

            try {
                do {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val changes = event.changes

                    // Ultra-fast path for 1-finger scrolls/flings when pinch was never active
                    if (changes.size < 2 && !pinchEverActivated) {
                        continue
                    }
                    var p1: Offset? = null
                    var p2: Offset? = null
                    var pressedCount = 0

                    for (i in changes.indices) {
                        val c = changes[i]
                        if (c.pressed) {
                            if (pressedCount == 0) p1 = c.position
                            else if (pressedCount == 1) p2 = c.position
                            pressedCount++
                        }
                    }

                    if (pressedCount >= 2 && p1 != null && p2 != null) {
                        val currentDistance = kotlin.math.hypot(p1.x - p2.x, p1.y - p2.y)
                        val currentCentroid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)

                        if (initialDistance <= 0f) {
                            initialDistance = currentDistance
                        } else {
                            val distanceDiff = kotlin.math.abs(currentDistance - initialDistance)
                            val rawScale = currentDistance / initialDistance

                            // Slop threshold: require noticeable finger movement before activating pinch
                            if (!pinchActive && distanceDiff > touchSlop * 1.25f && (rawScale > 1.05f || rawScale < 0.95f)) {
                                pinchActive = true
                                pinchEverActivated = true
                            }

                            if (pinchActive) {
                                // Consume in Initial pass so child scrollable never sees move events
                                event.changes.forEach { it.consume() }
                                currentOnPinchScaleChange(rawScale, currentCentroid)

                                val now = System.currentTimeMillis()
                                // Zoom IN: spreading fingers -> fewer columns (e.g. 4 -> 3)
                                if (rawScale > 1.20f && now - lastChangeTime > 260L) {
                                    val currentCols = currentGridCount
                                    if (currentCols > 1) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        currentOnGridCountChange(currentCols - 1)
                                        lastChangeTime = now
                                        initialDistance = currentDistance
                                        currentOnPinchScaleChange(1f, currentCentroid)
                                    }
                                }
                                // Zoom OUT: pinching fingers -> more columns (e.g. 3 -> 4)
                                else if (rawScale < 0.82f && now - lastChangeTime > 260L) {
                                    val currentCols = currentGridCount
                                    if (currentCols < 8) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        currentOnGridCountChange(currentCols + 1)
                                        lastChangeTime = now
                                        initialDistance = currentDistance
                                        currentOnPinchScaleChange(1f, currentCentroid)
                                    }
                                }
                            }
                        }
                    } else {
                        // Less than 2 fingers down:
                        // Crucial: if pinch was ever active in this gesture, consume ALL remaining
                        // pointers (including during lift-off) so LazyVerticalGrid never flings!
                        if (pinchEverActivated) {
                            event.changes.forEach { it.consume() }
                        }
                        pinchActive = false
                        initialDistance = -1f
                    }
                } while (event.changes.any { it.pressed })
            } finally {
                if (pinchEverActivated) {
                    currentOnPinchEnd()
                }
            }
        }
    }
}

/**
 * Unified Press-and-Hold & Drag-to-Select gesture detector for LazyVerticalGrid.
 * Supports instant hold-to-select, multi-item continuous drag selection, and smooth edge auto-scrolling.
 */
private fun Modifier.gridDragSelectGesture(
    lazyGridState: LazyGridState,
    pagedMedia: LazyPagingItems<GalleryListItem>,
    viewModel: GalleryViewModel,
    hapticFeedback: HapticFeedback,
    coroutineScope: CoroutineScope,
    headerOffset: Int = 0,
    mosaicDisplayItems: List<MosaicDisplayItem>? = null
): Modifier = this.pointerInput(lazyGridState, mosaicDisplayItems) {
    var dragStartIndex = -1
    var lastHitIndex = -1
    var currentDragPosition: Offset? = null // Plain var — never observed by Composable, no snapshot overhead
    var autoScrollJob: Job? = null

    val autoScrollThresholdPx = with(density) { 72.dp.toPx() }
    val maxScrollSpeedPx = with(density) { 24.dp.toPx() }

    fun updateSelectionForIndex(targetIndex: Int) {
        if (dragStartIndex == -1 || targetIndex == -1) return
        val adjustedStart = dragStartIndex - headerOffset
        val adjustedTarget = targetIndex - headerOffset
        if (adjustedStart < 0 || adjustedTarget < 0) return
        val start = minOf(adjustedStart, adjustedTarget)
        val end = maxOf(adjustedStart, adjustedTarget)

        val uris = mutableSetOf<String>()
        if (mosaicDisplayItems != null) {
            val count = mosaicDisplayItems.size
            if (count == 0) return
            val clampedStart = start.coerceIn(0, count - 1)
            val clampedEnd = end.coerceIn(0, count - 1)
            for (i in clampedStart..clampedEnd) {
                uris.addAll(mosaicDisplayItems[i].uris)
            }
        } else {
            val count = pagedMedia.itemCount
            if (count == 0) return
            val clampedStart = start.coerceIn(0, count - 1)
            val clampedEnd = end.coerceIn(0, count - 1)
            for (i in clampedStart..clampedEnd) {
                val item = pagedMedia.peek(i)
                if (item is GalleryListItem.Item) {
                    uris.add(item.galleryItem.uri.toString())
                }
            }
        }
        viewModel.updateDragSelection(uris)
    }

    fun startAutoScrollIfNeeded() {
        if (autoScrollJob?.isActive == true) return
        autoScrollJob = coroutineScope.launch {
            while (isActive && dragStartIndex != -1) {
                val pos = currentDragPosition ?: break
                val viewportHeight = lazyGridState.layoutInfo.viewportSize.height.toFloat()
                if (viewportHeight <= 0f) break

                val scrollDelta = when {
                    pos.y < autoScrollThresholdPx -> {
                        val factor = ((autoScrollThresholdPx - pos.y) / autoScrollThresholdPx).coerceIn(0f, 1f)
                        -maxScrollSpeedPx * factor
                    }
                    pos.y > (viewportHeight - autoScrollThresholdPx) -> {
                        val factor = ((pos.y - (viewportHeight - autoScrollThresholdPx)) / autoScrollThresholdPx).coerceIn(0f, 1f)
                        maxScrollSpeedPx * factor
                    }
                    else -> 0f
                }

                if (scrollDelta != 0f) {
                    lazyGridState.scrollBy(scrollDelta)
                    val newHit = findItemAtOffset(lazyGridState, pos)
                    if (newHit != null && newHit != lastHitIndex) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        lastHitIndex = newHit
                        updateSelectionForIndex(newHit)
                    }
                    delay(16L) // Only poll at 60fps when actively scrolling the edge
                } else {
                    delay(32L) // Idle: check at 30fps to avoid wasting coroutine wake-ups
                }
            }
        }
    }

    detectDragGesturesAfterLongPress(
        onDragStart = { offset ->
            val rawHit = findItemAtOffset(lazyGridState, offset) ?: return@detectDragGesturesAfterLongPress
            val hitItem = rawHit - headerOffset
            if (mosaicDisplayItems != null) {
                if (hitItem >= 0 && hitItem < mosaicDisplayItems.size) {
                    val displayItem = mosaicDisplayItems[hitItem]
                    val firstUri = displayItem.uris.firstOrNull()
                    if (firstUri != null) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        val isSelecting = !viewModel.selectedUris.value.contains(firstUri)
                        viewModel.startDragSelection(firstUri, isSelecting)
                        dragStartIndex = rawHit
                        lastHitIndex = rawHit
                        currentDragPosition = offset
                        startAutoScrollIfNeeded()
                    }
                }
            } else {
                if (hitItem >= 0 && hitItem < pagedMedia.itemCount) {
                    val listItem = pagedMedia.peek(hitItem)
                    if (listItem is GalleryListItem.Item) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        val uri = listItem.galleryItem.uri.toString()
                        val isSelecting = !viewModel.selectedUris.value.contains(uri)
                        viewModel.startDragSelection(uri, isSelecting)
                        dragStartIndex = rawHit
                        lastHitIndex = rawHit
                        currentDragPosition = offset
                        startAutoScrollIfNeeded()
                    }
                }
            }
        },
        onDrag = { change, _ ->
            change.consume()
            val pos = change.position
            currentDragPosition = pos
            val currentHit = findItemAtOffset(lazyGridState, pos)
            if (currentHit != null && currentHit != lastHitIndex && dragStartIndex != -1) {
                val adjustedHit = currentHit - headerOffset
                if (adjustedHit >= 0) {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    lastHitIndex = currentHit
                    updateSelectionForIndex(currentHit)
                }
            }
            startAutoScrollIfNeeded()
        },
        onDragEnd = {
            autoScrollJob?.cancel()
            autoScrollJob = null
            currentDragPosition = null
            dragStartIndex = -1
            lastHitIndex = -1
            viewModel.endDragSelection()
        },
        onDragCancel = {
            autoScrollJob?.cancel()
            autoScrollJob = null
            currentDragPosition = null
            dragStartIndex = -1
            lastHitIndex = -1
            viewModel.endDragSelection()
        }
    )
}
private fun findItemAtOffset(lazyGridState: LazyGridState, offset: Offset): Int? {
    val layoutInfo = lazyGridState.layoutInfo
    val visibleItems = layoutInfo.visibleItemsInfo
    if (visibleItems.isEmpty()) return null

    val adjustedY = offset.y - layoutInfo.beforeContentPadding
    val adjustedX = offset.x

    // Exact bounding box test
    for (item in visibleItems) {
        val itemOffset = item.offset
        val itemSize = item.size
        if (adjustedX >= itemOffset.x && adjustedX <= itemOffset.x + itemSize.width &&
            adjustedY >= itemOffset.y && adjustedY <= itemOffset.y + itemSize.height
        ) {
            return item.index
        }
    }

    // Row-aligned fallback test
    val matchingRow = visibleItems.filter { item ->
        adjustedY >= item.offset.y && adjustedY <= item.offset.y + item.size.height
    }
    if (matchingRow.isNotEmpty()) {
        return matchingRow.minByOrNull { item ->
            val centerX = item.offset.x + item.size.width / 2f
            kotlin.math.abs(adjustedX - centerX)
        }?.index
    }

    return null
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

/**
 * Composite display model for Production-grade Editorial Mosaic layout.
 * Eliminates Compose LazyVerticalGrid row-span limitations and prevents empty/negative space
 * by grouping companion items into matching-height blocks.
 */
sealed class MosaicDisplayItem {
    abstract val key: String
    abstract val uris: List<String>
    abstract val sourceIndices: List<Int>

    data class HeaderItem(
        val header: GalleryListItem.Header,
        val sourceIndex: Int
    ) : MosaicDisplayItem() {
        override val key: String get() = "mosaic_header_${header.id}"
        override val uris: List<String> get() = emptyList()
        override val sourceIndices: List<Int> get() = listOf(sourceIndex)
    }

    data class BigTileItem(
        val item: GalleryItem,
        val span: Int,
        val aspectRatio: Float,
        val sourceIndex: Int
    ) : MosaicDisplayItem() {
        override val key: String get() = "mosaic_big_${item.id}_$span"
        override val uris: List<String> get() = listOf(item.uri.toString())
        override val sourceIndices: List<Int> get() = listOf(sourceIndex)
    }

    data class QuadTileItem(
        val items: List<GalleryItem>,
        override val sourceIndices: List<Int>
    ) : MosaicDisplayItem() {
        override val key: String = "mosaic_quad_${items.joinToString("_") { it.id }}"
        override val uris: List<String> get() = items.map { it.uriString }
    }

    data class PairTileItem(
        val items: List<GalleryItem>,
        override val sourceIndices: List<Int>
    ) : MosaicDisplayItem() {
        override val key: String = "mosaic_pair_${items.joinToString("_") { it.id }}"
        override val uris: List<String> get() = items.map { it.uriString }
    }

    data class SingleItem(
        val item: GalleryItem,
        val sourceIndex: Int
    ) : MosaicDisplayItem() {
        override val key: String get() = "mosaic_single_${item.id}"
        override val uris: List<String> get() = listOf(item.uriString)
        override val sourceIndices: List<Int> get() = listOf(sourceIndex)
    }
}

internal fun mosaicCellTargetPxOverride(item: MosaicDisplayItem): Int? =
    if (item is MosaicDisplayItem.BigTileItem) 720 else null

internal fun isScreenshotLikeItem(item: GalleryItem): Boolean {
    val bucket = item.bucketName
    if (bucket.contains("screenshot", ignoreCase = true) ||
        bucket.contains("screencap", ignoreCase = true) ||
        bucket.contains("screen_cap", ignoreCase = true) ||
        bucket.contains("screen record", ignoreCase = true) ||
        bucket.contains("screenrecord", ignoreCase = true)
    ) {
        return true
    }
    val name = item.name
    if (name.startsWith("screenshot", ignoreCase = true) ||
        name.startsWith("screen_", ignoreCase = true) ||
        name.startsWith("screen-", ignoreCase = true) ||
        name.startsWith("screenrecord", ignoreCase = true)
    ) {
        return true
    }
    return item.path.contains("/screenshots/", ignoreCase = true) ||
        item.path.contains("/screenrecord", ignoreCase = true)
}

internal fun scoreMosaicHeroCandidate(
    item: GalleryItem,
    isFavorite: Boolean,
    faceQuality: Float?
): Float {
    if (isScreenshotLikeItem(item)) return -100f
    var score = if (item.isVideo) 4f else 10f
    if (isFavorite) score += 100f
    if (faceQuality != null) {
        score += 40f + 20f * faceQuality.coerceIn(0f, 1f)
    }
    return score
}

private fun buildMosaicDisplayItems(
    pagedMedia: LazyPagingItems<GalleryListItem>,
    columns: Int,
    favoriteIds: Set<String>,
    faceQualityByMediaId: Map<String, Float>
): List<MosaicDisplayItem> = buildDateGridHeroItems(
    totalCount = pagedMedia.itemCount,
    itemAt = { idx -> pagedMedia.peek(idx) },
    columns = columns,
    favoriteIds = favoriteIds,
    faceQualityByMediaId = faceQualityByMediaId
)

internal fun buildDateGridHeroItems(
    totalCount: Int,
    itemAt: (Int) -> GalleryListItem?,
    columns: Int,
    favoriteIds: Set<String> = emptySet(),
    faceQualityByMediaId: Map<String, Float> = emptyMap()
): List<MosaicDisplayItem> {
    val cols = columns.coerceIn(2, 8)
    val heroBlockSize = when (cols) {
        2 -> 1
        3 -> 3
        4 -> 5
        5 -> 7
        6 -> 9
        7 -> 11
        else -> 13
    }
    val calmQuota = cols * 2
    val result = ArrayList<MosaicDisplayItem>(totalCount)
    val buffer = ArrayList<Pair<Int, GalleryItem>>(heroBlockSize + cols)
    var heroBlockIndex = 0
    var calmRemaining = 0
    var rowCursor = 0

    fun emitSingleFromFront() {
        val (srcIdx, item) = buffer.removeAt(0)
        result.add(MosaicDisplayItem.SingleItem(item, srcIdx))
        rowCursor = (rowCursor + 1) % cols
    }

    fun drainBuffer(flushAll: Boolean) {
        while (buffer.isNotEmpty()) {
            if (rowCursor != 0) {
                emitSingleFromFront()
                if (calmRemaining > 0) calmRemaining--
                continue
            }

            if (calmRemaining > 0) {
                emitSingleFromFront()
                calmRemaining--
                continue
            }

            if (buffer.size >= heroBlockSize) {
                when (cols) {
                    2 -> {
                        val candidate = buffer[0]
                        val score = scoreMosaicHeroCandidate(
                            item = candidate.second,
                            isFavorite = favoriteIds.contains(candidate.second.id),
                            faceQuality = faceQualityByMediaId[candidate.second.id]
                        )
                        if (score < 0f) {
                            emitSingleFromFront()
                            continue
                        }
                        val (srcIdx, item) = buffer.removeAt(0)
                        result.add(
                            MosaicDisplayItem.BigTileItem(
                                item = item,
                                span = 2,
                                aspectRatio = 1.0f,
                                sourceIndex = srcIdx
                            )
                        )
                        repeat((cols - 6).coerceAtLeast(0)) {
                            if (buffer.size >= 2) {
                                val top = buffer.removeAt(0)
                                val bot = buffer.removeAt(0)
                                result.add(
                                    MosaicDisplayItem.PairTileItem(
                                        items = listOf(top.second, bot.second),
                                        sourceIndices = listOf(top.first, bot.first)
                                    )
                                )
                            }
                        }
                        rowCursor = 0
                        heroBlockIndex++
                        calmRemaining = calmQuota
                        continue
                    }

                    3 -> {
                        // 3 columns: 1:1 squares only.
                        // Row 1: Col 0, Col 1, Col 2. Row 2: Col 0, Col 1, Col 2.
                        val p0 = buffer[0]
                        val p1 = buffer[1]
                        val p2 = buffer[2]
                        val s0 = scoreMosaicHeroCandidate(p0.second, favoriteIds.contains(p0.second.id), faceQualityByMediaId[p0.second.id])
                        val s1 = scoreMosaicHeroCandidate(p1.second, favoriteIds.contains(p1.second.id), faceQualityByMediaId[p1.second.id])
                        val s2 = scoreMosaicHeroCandidate(p2.second, favoriteIds.contains(p2.second.id), faceQualityByMediaId[p2.second.id])

                        if (s0 < 0f && s1 < 0f && s2 < 0f) {
                            val emitCount = minOf(cols, buffer.size)
                            repeat(emitCount) { emitSingleFromFront() }
                            continue
                        }

                        val valid0 = if (s0 >= 0f) s0 else -1f
                        val valid1 = if (s1 >= 0f) s1 else -1f

                        val chooseRight = when {
                            valid1 > valid0 -> true
                            valid0 > valid1 -> false
                            else -> ((((p0.second.id.hashCode() * 31) xor (heroBlockIndex * 17)) and Int.MAX_VALUE) % 2 != 0)
                        }

                        buffer.subList(0, 3).clear()
                        if (chooseRight) {
                            // Right Hero (Cols 1-2):
                            // Row 1: Col 0 = p0, Cols 1-2 = p1 (Hero)
                            // Row 2: Col 0 = p2, Cols 1-2 = p1 (Hero cont)
                            // Reading & chronological order: p0, p1, p2
                            result.add(
                                MosaicDisplayItem.PairTileItem(
                                    items = listOf(p0.second, p2.second),
                                    sourceIndices = listOf(p0.first, p2.first)
                                )
                            )
                            result.add(
                                MosaicDisplayItem.BigTileItem(
                                    item = p1.second,
                                    span = 2,
                                    aspectRatio = 1.0f,
                                    sourceIndex = p1.first
                                )
                            )
                        } else {
                            // Left Hero (Cols 0-1):
                            // Row 1: Cols 0-1 = p0 (Hero), Col 2 = p1
                            // Row 2: Cols 0-1 = p0 (Hero cont), Col 2 = p2
                            // Reading & chronological order: p0, p1, p2
                            result.add(
                                MosaicDisplayItem.BigTileItem(
                                    item = p0.second,
                                    span = 2,
                                    aspectRatio = 1.0f,
                                    sourceIndex = p0.first
                                )
                            )
                            result.add(
                                MosaicDisplayItem.PairTileItem(
                                    items = listOf(p1.second, p2.second),
                                    sourceIndices = listOf(p1.first, p2.first)
                                )
                            )
                        }
                        repeat((cols - 6).coerceAtLeast(0)) {
                            if (buffer.size >= 2) {
                                val top = buffer.removeAt(0)
                                val bot = buffer.removeAt(0)
                                result.add(
                                    MosaicDisplayItem.PairTileItem(
                                        items = listOf(top.second, bot.second),
                                        sourceIndices = listOf(top.first, bot.first)
                                    )
                                )
                            }
                        }
                        rowCursor = 0
                        heroBlockIndex++
                        calmRemaining = calmQuota
                        continue
                    }

                    4 -> {
                        // 4 columns: 1:1 squares only.
                        val p0 = buffer[0]
                        val p1 = buffer[1]
                        val p2 = buffer[2]
                        val p3 = buffer[3]
                        val p4 = buffer[4]
                        val s0 = scoreMosaicHeroCandidate(p0.second, favoriteIds.contains(p0.second.id), faceQualityByMediaId[p0.second.id])
                        val s1 = scoreMosaicHeroCandidate(p1.second, favoriteIds.contains(p1.second.id), faceQualityByMediaId[p1.second.id])
                        val s2 = scoreMosaicHeroCandidate(p2.second, favoriteIds.contains(p2.second.id), faceQualityByMediaId[p2.second.id])
                        val s3 = scoreMosaicHeroCandidate(p3.second, favoriteIds.contains(p3.second.id), faceQualityByMediaId[p3.second.id])
                        val s4 = scoreMosaicHeroCandidate(p4.second, favoriteIds.contains(p4.second.id), faceQualityByMediaId[p4.second.id])

                        if (s0 < 0f && s1 < 0f && s2 < 0f && s3 < 0f && s4 < 0f) {
                            val emitCount = minOf(cols, buffer.size)
                            repeat(emitCount) { emitSingleFromFront() }
                            continue
                        }

                        // Twin Heroes: both p0 and p1 are standout highlights
                        val isTwin = (s0 >= 100f && s1 >= 100f) || (s0 >= 50f && s1 >= 50f)
                        if (isTwin) {
                            buffer.subList(0, 2).clear()
                            result.add(
                                MosaicDisplayItem.BigTileItem(
                                    item = p0.second,
                                    span = 2,
                                    aspectRatio = 1.0f,
                                    sourceIndex = p0.first
                                )
                            )
                            result.add(
                                MosaicDisplayItem.BigTileItem(
                                    item = p1.second,
                                    span = 2,
                                    aspectRatio = 1.0f,
                                    sourceIndex = p1.first
                                )
                            )
                            rowCursor = 0
                            heroBlockIndex++
                            calmRemaining = calmQuota
                            continue
                        }

                        val valid0 = if (s0 >= 0f) s0 else -1f
                        val valid1 = if (s1 >= 0f) s1 else -1f
                        val valid2 = if (s2 >= 0f) s2 else -1f

                        val pattern = when {
                            valid0 > valid1 && valid0 > valid2 -> 0 // Left Hero
                            valid1 > valid0 && valid1 > valid2 -> 1 // Center Hero
                            valid2 > valid0 && valid2 > valid1 -> 2 // Right Hero
                            else -> when ((((p0.second.id.hashCode() * 31) xor (heroBlockIndex * 17)) and Int.MAX_VALUE) % 3) {
                                0 -> if (valid0 >= 0f) 0 else if (valid2 >= 0f) 2 else 1
                                1 -> if (valid2 >= 0f) 2 else if (valid0 >= 0f) 0 else 1
                                else -> if (valid1 >= 0f) 1 else if (valid0 >= 0f) 0 else 2
                            }
                        }

                        buffer.subList(0, 5).clear()
                        when (pattern) {
                            0 -> {
                                // Left Hero (Cols 0-1):
                                // Row 1: Cols 0-1 = p0 (Hero), Col 2 = p1, Col 3 = p2
                                // Row 2: Cols 0-1 = p0 (Hero cont), Col 2 = p3, Col 3 = p4
                                // Reading & chronological order: p0, p1, p2, p3, p4
                                result.add(
                                    MosaicDisplayItem.BigTileItem(
                                        item = p0.second,
                                        span = 2,
                                        aspectRatio = 1.0f,
                                        sourceIndex = p0.first
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.QuadTileItem(
                                        items = listOf(p1.second, p2.second, p3.second, p4.second),
                                        sourceIndices = listOf(p1.first, p2.first, p3.first, p4.first)
                                    )
                                )
                            }
                            1 -> {
                                // Center Hero (Cols 1-2):
                                // Row 1: Col 0 = p0, Cols 1-2 = p1 (Hero), Col 3 = p2
                                // Row 2: Col 0 = p3, Cols 1-2 = p1 (Hero cont), Col 3 = p4
                                // Reading & chronological order: p0, p1, p2, p3, p4
                                result.add(
                                    MosaicDisplayItem.PairTileItem(
                                        items = listOf(p0.second, p3.second),
                                        sourceIndices = listOf(p0.first, p3.first)
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.BigTileItem(
                                        item = p1.second,
                                        span = 2,
                                        aspectRatio = 1.0f,
                                        sourceIndex = p1.first
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.PairTileItem(
                                        items = listOf(p2.second, p4.second),
                                        sourceIndices = listOf(p2.first, p4.first)
                                    )
                                )
                            }
                            else -> {
                                // Right Hero (Cols 2-3):
                                // Row 1: Col 0 = p0, Col 1 = p1, Cols 2-3 = p2 (Hero)
                                // Row 2: Col 0 = p3, Col 1 = p4, Cols 2-3 = p2 (Hero cont)
                                // Reading & chronological order: p0, p1, p2, p3, p4
                                result.add(
                                    MosaicDisplayItem.QuadTileItem(
                                        items = listOf(p0.second, p1.second, p3.second, p4.second),
                                        sourceIndices = listOf(p0.first, p1.first, p3.first, p4.first)
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.BigTileItem(
                                        item = p2.second,
                                        span = 2,
                                        aspectRatio = 1.0f,
                                        sourceIndex = p2.first
                                    )
                                )
                            }
                        }
                        repeat((cols - 6).coerceAtLeast(0)) {
                            if (buffer.size >= 2) {
                                val top = buffer.removeAt(0)
                                val bot = buffer.removeAt(0)
                                result.add(
                                    MosaicDisplayItem.PairTileItem(
                                        items = listOf(top.second, bot.second),
                                        sourceIndices = listOf(top.first, bot.first)
                                    )
                                )
                            }
                        }
                        rowCursor = 0
                        heroBlockIndex++
                        calmRemaining = calmQuota
                        continue
                    }

                    5 -> {
                        // 5 columns: 1:1 squares only.
                        val p = (0..6).map { buffer[it] }
                        val s = p.map { scoreMosaicHeroCandidate(it.second, favoriteIds.contains(it.second.id), faceQualityByMediaId[it.second.id]) }
                        if (s.all { it < 0f }) {
                            val emitCount = minOf(cols, buffer.size)
                            repeat(emitCount) { emitSingleFromFront() }
                            continue
                        }
                        val valid0 = if (s[0] >= 0f) s[0] else -1f
                        val valid1 = if (s[1] >= 0f) s[1] else -1f
                        val valid3 = if (s[3] >= 0f) s[3] else -1f

                        val pattern = when {
                            valid0 > valid1 && valid0 > valid3 -> 0 // Left Hero
                            valid3 > valid0 && valid3 > valid1 -> 1 // Right Hero
                            valid1 > valid0 && valid1 > valid3 -> 2 // Center Hero
                            else -> when ((((buffer[0].second.id.hashCode() * 31) xor (heroBlockIndex * 17)) and Int.MAX_VALUE) % 3) {
                                0 -> if (valid0 >= 0f) 0 else if (valid3 >= 0f) 1 else 2
                                1 -> if (valid3 >= 0f) 1 else if (valid0 >= 0f) 0 else 2
                                else -> if (valid1 >= 0f) 2 else if (valid0 >= 0f) 0 else 1
                            }
                        }

                        buffer.subList(0, 7).clear()
                        when (pattern) {
                            0 -> {
                                // Left Hero (Cols 0-1):
                                // Row 1: Cols 0-1 = p0, Col 2 = p1, Col 3 = p2, Col 4 = p3
                                // Row 2: Cols 0-1 = p0 cont, Col 2 = p4, Col 3 = p5, Col 4 = p6
                                result.add(
                                    MosaicDisplayItem.BigTileItem(
                                        item = p[0].second,
                                        span = 2,
                                        aspectRatio = 1.0f,
                                        sourceIndex = p[0].first
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.QuadTileItem(
                                        items = listOf(p[1].second, p[2].second, p[4].second, p[5].second),
                                        sourceIndices = listOf(p[1].first, p[2].first, p[4].first, p[5].first)
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.PairTileItem(
                                        items = listOf(p[3].second, p[6].second),
                                        sourceIndices = listOf(p[3].first, p[6].first)
                                    )
                                )
                            }
                            1 -> {
                                // Right Hero (Cols 3-4):
                                // Row 1: Col 0 = p0, Col 1 = p1, Col 2 = p2, Cols 3-4 = p3 (Hero)
                                // Row 2: Col 0 = p4, Col 1 = p5, Col 2 = p6, Cols 3-4 = p3 cont
                                result.add(
                                    MosaicDisplayItem.PairTileItem(
                                        items = listOf(p[0].second, p[4].second),
                                        sourceIndices = listOf(p[0].first, p[4].first)
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.QuadTileItem(
                                        items = listOf(p[1].second, p[2].second, p[5].second, p[6].second),
                                        sourceIndices = listOf(p[1].first, p[2].first, p[5].first, p[6].first)
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.BigTileItem(
                                        item = p[3].second,
                                        span = 2,
                                        aspectRatio = 1.0f,
                                        sourceIndex = p[3].first
                                    )
                                )
                            }
                            else -> {
                                // Center Hero (Cols 1-2):
                                // Row 1: Col 0 = p0, Cols 1-2 = p1 (Hero), Col 3 = p2, Col 4 = p3
                                // Row 2: Col 0 = p4, Cols 1-2 = p1 cont, Col 3 = p5, Col 4 = p6
                                result.add(
                                    MosaicDisplayItem.PairTileItem(
                                        items = listOf(p[0].second, p[4].second),
                                        sourceIndices = listOf(p[0].first, p[4].first)
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.BigTileItem(
                                        item = p[1].second,
                                        span = 2,
                                        aspectRatio = 1.0f,
                                        sourceIndex = p[1].first
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.QuadTileItem(
                                        items = listOf(p[2].second, p[3].second, p[5].second, p[6].second),
                                        sourceIndices = listOf(p[2].first, p[3].first, p[5].first, p[6].first)
                                    )
                                )
                            }
                        }
                        repeat((cols - 6).coerceAtLeast(0)) {
                            if (buffer.size >= 2) {
                                val top = buffer.removeAt(0)
                                val bot = buffer.removeAt(0)
                                result.add(
                                    MosaicDisplayItem.PairTileItem(
                                        items = listOf(top.second, bot.second),
                                        sourceIndices = listOf(top.first, bot.first)
                                    )
                                )
                            }
                        }
                        rowCursor = 0
                        heroBlockIndex++
                        calmRemaining = calmQuota
                        continue
                    }

                    else -> { // cols == 6
                        // 6 columns: 1:1 squares only.
                        val p = (0..8).map { buffer[it] }
                        val s = p.map { scoreMosaicHeroCandidate(it.second, favoriteIds.contains(it.second.id), faceQualityByMediaId[it.second.id]) }
                        if (s.all { it < 0f }) {
                            val emitCount = minOf(cols, buffer.size)
                            repeat(emitCount) { emitSingleFromFront() }
                            continue
                        }
                        val valid0 = if (s[0] >= 0f) s[0] else -1f
                        val valid2 = if (s[2] >= 0f) s[2] else -1f
                        val valid4 = if (s[4] >= 0f) s[4] else -1f

                        val pattern = when {
                            valid0 > valid2 && valid0 > valid4 -> 0 // Left Hero
                            valid4 > valid0 && valid4 > valid2 -> 1 // Right Hero
                            valid2 > valid0 && valid2 > valid4 -> 2 // Center Hero
                            else -> when ((((buffer[0].second.id.hashCode() * 31) xor (heroBlockIndex * 17)) and Int.MAX_VALUE) % 3) {
                                0 -> if (valid0 >= 0f) 0 else if (valid4 >= 0f) 1 else 2
                                1 -> if (valid4 >= 0f) 1 else if (valid0 >= 0f) 0 else 2
                                else -> if (valid2 >= 0f) 2 else if (valid0 >= 0f) 0 else 1
                            }
                        }

                        buffer.subList(0, 9).clear()
                        when (pattern) {
                            0 -> {
                                // Left Hero (Cols 0-1):
                                // Row 1: Cols 0-1 = p0, Col 2 = p1, Col 3 = p2, Col 4 = p3, Col 5 = p4
                                // Row 2: Cols 0-1 = p0 cont, Col 2 = p5, Col 3 = p6, Col 4 = p7, Col 5 = p8
                                result.add(
                                    MosaicDisplayItem.BigTileItem(
                                        item = p[0].second,
                                        span = 2,
                                        aspectRatio = 1.0f,
                                        sourceIndex = p[0].first
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.QuadTileItem(
                                        items = listOf(p[1].second, p[2].second, p[5].second, p[6].second),
                                        sourceIndices = listOf(p[1].first, p[2].first, p[5].first, p[6].first)
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.QuadTileItem(
                                        items = listOf(p[3].second, p[4].second, p[7].second, p[8].second),
                                        sourceIndices = listOf(p[3].first, p[4].first, p[7].first, p[8].first)
                                    )
                                )
                            }
                            1 -> {
                                // Right Hero (Cols 4-5):
                                // Row 1: Col 0 = p0, Col 1 = p1, Col 2 = p2, Col 3 = p3, Cols 4-5 = p4 (Hero)
                                // Row 2: Col 0 = p5, Col 1 = p6, Col 2 = p7, Col 3 = p8, Cols 4-5 = p4 cont
                                result.add(
                                    MosaicDisplayItem.QuadTileItem(
                                        items = listOf(p[0].second, p[1].second, p[5].second, p[6].second),
                                        sourceIndices = listOf(p[0].first, p[1].first, p[5].first, p[6].first)
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.QuadTileItem(
                                        items = listOf(p[2].second, p[3].second, p[7].second, p[8].second),
                                        sourceIndices = listOf(p[2].first, p[3].first, p[7].first, p[8].first)
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.BigTileItem(
                                        item = p[4].second,
                                        span = 2,
                                        aspectRatio = 1.0f,
                                        sourceIndex = p[4].first
                                    )
                                )
                            }
                            else -> {
                                // Center Hero (Cols 2-3):
                                // Row 1: Col 0 = p0, Col 1 = p1, Cols 2-3 = p2 (Hero), Col 4 = p3, Col 5 = p4
                                // Row 2: Col 0 = p5, Col 1 = p6, Cols 2-3 = p2 cont, Col 4 = p7, Col 5 = p8
                                result.add(
                                    MosaicDisplayItem.QuadTileItem(
                                        items = listOf(p[0].second, p[1].second, p[5].second, p[6].second),
                                        sourceIndices = listOf(p[0].first, p[1].first, p[5].first, p[6].first)
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.BigTileItem(
                                        item = p[2].second,
                                        span = 2,
                                        aspectRatio = 1.0f,
                                        sourceIndex = p[2].first
                                    )
                                )
                                result.add(
                                    MosaicDisplayItem.QuadTileItem(
                                        items = listOf(p[3].second, p[4].second, p[7].second, p[8].second),
                                        sourceIndices = listOf(p[3].first, p[4].first, p[7].first, p[8].first)
                                    )
                                )
                            }
                        }
                        repeat((cols - 6).coerceAtLeast(0)) {
                            if (buffer.size >= 2) {
                                val top = buffer.removeAt(0)
                                val bot = buffer.removeAt(0)
                                result.add(
                                    MosaicDisplayItem.PairTileItem(
                                        items = listOf(top.second, bot.second),
                                        sourceIndices = listOf(top.first, bot.first)
                                    )
                                )
                            }
                        }
                        rowCursor = 0
                        heroBlockIndex++
                        calmRemaining = calmQuota
                        continue
                    }
                }
            }

            if (flushAll) {
                while (buffer.isNotEmpty()) {
                    emitSingleFromFront()
                }
            }
            break
        }
    }

    for (i in 0 until totalCount) {
        when (val listItem = itemAt(i)) {
            is GalleryListItem.Header -> {
                drainBuffer(flushAll = true)
                heroBlockIndex = 0
                calmRemaining = 0
                rowCursor = 0
                result.add(MosaicDisplayItem.HeaderItem(listItem, i))
            }
            is GalleryListItem.Item -> {
                buffer.add(Pair(i, listItem.galleryItem))
                if (buffer.size >= heroBlockSize) {
                    drainBuffer(flushAll = false)
                }
            }
            null -> drainBuffer(flushAll = true)
        }
    }
    drainBuffer(flushAll = true)
    return result
}

