@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.inferno.gallery.ui.components

import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.ColorInt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil3.imageLoader
import com.inferno.gallery.data.NativeTimelineItem
import com.inferno.gallery.data.ThumbnailScrollThrottle
import com.inferno.gallery.ui.GalleryItem
import com.inferno.gallery.ui.GalleryListItem
import com.inferno.gallery.ui.GalleryViewModel
import com.inferno.gallery.ui.StableUriSet
import kotlinx.coroutines.flow.Flow

internal const val VIEW_TYPE_COMPOSE_HEADER = -1
internal const val VIEW_TYPE_HEADER = 0
internal const val VIEW_TYPE_MEDIA = 1

internal const val PAYLOAD_LOAD_THUMBNAIL = 1
internal const val PAYLOAD_SELECTION_ONLY = 2
internal const val PAYLOAD_FAVORITE_ONLY = 3
internal const val PAYLOAD_SPAN_COUNT = 4
internal const val PAYLOAD_CORNER_RADIUS = 5

/**
 * Extension mapper to convert [NativeTimelineItem.Media] to standard [GalleryItem].
 */
fun NativeTimelineItem.Media.toGalleryItem(): GalleryItem = GalleryItem(
    id = id,
    uri = uri,
    bucketName = bucketName,
    dateAdded = dateAdded,
    size = size,
    name = path.substringAfterLast('/').ifEmpty { id },
    dateModified = dateModified,
    path = path,
    isVideo = isVideo,
    durationMs = durationMs,
    localExists = true,
    resolvedUri = uri,
    uriString = uriString.ifEmpty { uri.toString() }
)

/**
 * Extension mapper to convert [GalleryItem] to [NativeTimelineItem.Media].
 */
fun GalleryItem.toNativeTimelineItem(): NativeTimelineItem.Media = NativeTimelineItem.Media(
    id = id,
    uri = uri,
    uriString = uriString,
    path = path,
    dateAdded = dateAdded,
    dateModified = dateModified,
    isVideo = isVideo,
    durationMs = durationMs,
    bucketName = bucketName,
    size = size
)

/**
 * Extension mapper to convert [GalleryListItem] to [NativeTimelineItem].
 */
fun GalleryListItem.toNativeTimelineItem(): NativeTimelineItem = when (this) {
    is GalleryListItem.Header -> NativeTimelineItem.Header(
        id = id,
        title = title,
        timestamp = 0L
    )

    is GalleryListItem.Item -> galleryItem.toNativeTimelineItem()
}

/**
 * Dynamic Material 3 color container passed to programmatic ViewHolders.
 */
data class GridColorScheme(
    @ColorInt val surface: Int,
    @ColorInt val surfaceContainer: Int,
    @ColorInt val onSurface: Int,
    @ColorInt val onSurfaceVariant: Int,
    @ColorInt val primary: Int,
    @ColorInt val onPrimary: Int
)

/**
 * Ultra-high performance native Android [RecyclerView] embedded via Compose [AndroidView].
 *
 * Implements 120 FPS fluid scrolling:
 * - Hosted within [NativeFastScroller] with RenderThread translation and instant date bubble.
 * - Dedicated [RecyclerView.RecycledViewPool] for media cells and timeline headers.
 * - 100ms fling throttle: skips image decodes during high-velocity flings,
 *   displaying clean [surfaceContainer] tiles until scroll motion settles.
 * - Dynamic span counts (1 to 8 columns) with pinch-to-zoom [ScaleGestureDetector].
 * - Zero outlines or borders, respecting Material 3 Expressive guidelines.
 * - Hardware-accelerated corner clipping without memory leaks.
 */
@Composable
fun NativePhotonGrid(
    items: List<NativeTimelineItem>,
    modifier: Modifier = Modifier,
    gridCellsCount: Int = 3,
    onGridCountChange: (Int) -> Unit = {},
    isSelectionMode: Boolean = false,
    selectedUris: Set<String> = emptySet(),
    favoriteIds: Set<String> = emptySet(),
    onMediaClick: (GalleryItem) -> Unit = {},
    onToggleSelection: ((NativeTimelineItem.Media) -> Unit)? = null,
    onToggleDateGroup: ((List<String>) -> Unit)? = null,
    onMediaLongClick: ((NativeTimelineItem.Media) -> Unit)? = null,
    onStartDragSelection: ((initialUri: String, isSelecting: Boolean) -> Unit)? = null,
    onUpdateDragSelection: ((uris: Set<String>) -> Unit)? = null,
    onEndDragSelection: (() -> Unit)? = null,
    thumbnailCornerRadius: Float = 0f,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    headerContent: (@Composable () -> Unit)? = null,
    scrollToTopTrigger: Flow<Unit>? = null,
    scrollToTopKey: Any? = null,
    onScrolledAwayFromTop: ((Boolean) -> Unit)? = null,
    initialFirstVisibleItemIndex: Int = 0,
    initialFirstVisibleItemScrollOffset: Int = 0,
    onSaveScrollPosition: ((Int, Int) -> Unit)? = null,
    onScrollDateStateChanged: ((visible: Boolean, dateText: String) -> Unit)? = null,
    showFastScroller: Boolean = true,
    showFastScrollerDateBubble: Boolean = true,
    onFastScrollStateChanged: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { context.imageLoader }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val colorScheme = MaterialTheme.colorScheme
    val currentColorScheme = remember(colorScheme) {
        GridColorScheme(
            surface = colorScheme.surface.toArgb(),
            surfaceContainer = colorScheme.surfaceContainer.toArgb(),
            onSurface = colorScheme.onSurface.toArgb(),
            onSurfaceVariant = colorScheme.onSurfaceVariant.toArgb(),
            primary = colorScheme.primary.toArgb(),
            onPrimary = colorScheme.onPrimary.toArgb()
        )
    }

    val leftPaddingPx = remember(contentPadding, density, layoutDirection) {
        with(density) { contentPadding.calculateLeftPadding(layoutDirection).roundToPx() }
    }
    val topPaddingPx = remember(contentPadding, density) {
        with(density) { contentPadding.calculateTopPadding().roundToPx() }
    }
    val rightPaddingPx = remember(contentPadding, density, layoutDirection) {
        with(density) { contentPadding.calculateRightPadding(layoutDirection).roundToPx() }
    }
    val bottomPaddingPx = remember(contentPadding, density) {
        with(density) { contentPadding.calculateBottomPadding().roundToPx() }
    }

    val currentOnGridCountChange by rememberUpdatedState(onGridCountChange)
    val currentSelectedUris by rememberUpdatedState(selectedUris)
    val currentOnMediaClick by rememberUpdatedState(onMediaClick)
    val currentOnToggleSelection by rememberUpdatedState(onToggleSelection)
    val currentOnToggleDateGroup by rememberUpdatedState(onToggleDateGroup)
    val currentOnMediaLongClick by rememberUpdatedState(onMediaLongClick)
    val currentOnStartDragSelection by rememberUpdatedState(onStartDragSelection)
    val currentOnUpdateDragSelection by rememberUpdatedState(onUpdateDragSelection)
    val currentOnEndDragSelection by rememberUpdatedState(onEndDragSelection)
    val currentOnScrolledAwayFromTop by rememberUpdatedState(onScrolledAwayFromTop)
    val currentOnSaveScrollPosition by rememberUpdatedState(onSaveScrollPosition)
    val currentOnScrollDateStateChanged by rememberUpdatedState(onScrollDateStateChanged)
    val currentOnFastScrollStateChanged by rememberUpdatedState(onFastScrollStateChanged)

    val dragSelectHelper = remember {
        NativeGridDragSelectHelper(
            selectedUrisProvider = { currentSelectedUris },
            onStartDragSelection = { uri, isSelecting ->
                currentOnStartDragSelection?.invoke(uri, isSelecting)
            },
            onUpdateDragSelection = { uris ->
                currentOnUpdateDragSelection?.invoke(uris)
            },
            onEndDragSelection = {
                currentOnEndDragSelection?.invoke()
            },
            density = density.density
        )
    }

    val safeSpanCount = gridCellsCount.coerceIn(1, 8)

    val recycledViewPool = remember {
        RecyclerView.RecycledViewPool().apply {
            setMaxRecycledViews(VIEW_TYPE_MEDIA, 40)
            setMaxRecycledViews(VIEW_TYPE_HEADER, 10)
        }
    }

    var targetRecyclerView by remember { mutableStateOf<RecyclerView?>(null) }
    var hasRestoredScroll by remember(scrollToTopKey) { mutableStateOf(initialFirstVisibleItemIndex <= 0) }
    val isPinnedToTop = remember { booleanArrayOf(initialFirstVisibleItemIndex <= 0 && initialFirstVisibleItemScrollOffset >= -4) }
    var lastScrollToTopKey by remember { mutableStateOf(scrollToTopKey) }
    var lastSubmittedKey by remember { mutableStateOf(scrollToTopKey) }
    var lastSubmittedItems by remember { mutableStateOf<List<NativeTimelineItem>?>(null) }

    if (scrollToTopTrigger != null) {
        LaunchedEffect(scrollToTopTrigger) {
            scrollToTopTrigger.collect {
                hasRestoredScroll = true
                isPinnedToTop[0] = true
                (targetRecyclerView?.layoutManager as? GridLayoutManager)?.scrollToPositionWithOffset(0, 0)
                    ?: targetRecyclerView?.scrollToPosition(0)
                currentOnScrolledAwayFromTop?.invoke(false)
                currentOnSaveScrollPosition?.invoke(0, 0)
            }
        }
    }

    LaunchedEffect(scrollToTopKey) {
        if (scrollToTopKey != null && lastScrollToTopKey != scrollToTopKey) {
            android.util.Log.d("NativePhotonGrid", "scrollToTopKey changed: $lastScrollToTopKey -> $scrollToTopKey, resetting scroll to 0")
            lastScrollToTopKey = scrollToTopKey
            hasRestoredScroll = true
            isPinnedToTop[0] = true
            (targetRecyclerView?.layoutManager as? GridLayoutManager)?.scrollToPositionWithOffset(0, 0)
                ?: targetRecyclerView?.scrollToPosition(0)
            currentOnScrolledAwayFromTop?.invoke(false)
            currentOnSaveScrollPosition?.invoke(0, 0)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            ThumbnailScrollThrottle.isFastScrolling = false
            currentOnFastScrollStateChanged?.invoke(false)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val scroller = NativeFastScroller(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }

                val rv = RecyclerView(ctx).apply {
                    id = View.generateViewId()
                    setHasFixedSize(true)
                    isNestedScrollingEnabled = true
                    setItemViewCacheSize(20)
                    @Suppress("DEPRECATION")
                    isDrawingCacheEnabled = false
                    clipToPadding = false
                    itemAnimator = null // Maximum scroll throughput without layout animator hitches
                    setRecycledViewPool(recycledViewPool)

                    val gridLayoutManager = SafeGridLayoutManager(ctx, safeSpanCount).apply {
                        isItemPrefetchEnabled = true
                        initialPrefetchItemCount = safeSpanCount * 2
                    }
                    layoutManager = gridLayoutManager

                    if (!hasRestoredScroll && initialFirstVisibleItemIndex > 0) {
                        gridLayoutManager.scrollToPositionWithOffset(
                            initialFirstVisibleItemIndex,
                            initialFirstVisibleItemScrollOffset
                        )
                    }

                    val adapter = NativePhotonAdapter(
                        context = ctx,
                        imageLoader = imageLoader,
                        colorSchemeProvider = { currentColorScheme },
                        currentSpanCount = safeSpanCount,
                        thumbnailCornerRadius = thumbnailCornerRadius,
                        isSelectionMode = isSelectionMode,
                        initialSelectedUris = selectedUris,
                        initialFavoriteIds = favoriteIds,
                        onMediaClick = { media ->
                            val lm = gridLayoutManager
                            val firstPos = lm.findFirstVisibleItemPosition()
                            if (firstPos != RecyclerView.NO_POSITION && firstPos >= 0) {
                                val firstView = lm.findViewByPosition(firstPos)
                                val topOffset = (firstView?.top ?: topPaddingPx) - topPaddingPx
                                currentOnSaveScrollPosition?.invoke(firstPos, topOffset)
                            }
                            currentOnMediaClick(media.toGalleryItem())
                        },
                        onToggleSelection = { media -> currentOnToggleSelection?.invoke(media) },
                        onToggleDateGroup = { uris -> currentOnToggleDateGroup?.invoke(uris) },
                        onMediaLongClick = { position, media ->
                            if (currentOnStartDragSelection != null) {
                                dragSelectHelper.startDragSelect(position)
                            } else if (currentOnMediaLongClick != null) {
                                currentOnMediaLongClick?.invoke(media)
                            } else {
                                currentOnToggleSelection?.invoke(media)
                            }
                        }
                    )
                    this.adapter = adapter
                    dragSelectHelper.attach(this, adapter)
                    addOnItemTouchListener(dragSelectHelper)

                    // SpanSizeLookup: Header & Compose Header = spanCount, Media = 1
                    gridLayoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                        override fun getSpanSize(position: Int): Int {
                            if (position < 0 || position >= adapter.itemCount) return 1
                            return when (adapter.getItemViewType(position)) {
                                VIEW_TYPE_HEADER, VIEW_TYPE_COMPOSE_HEADER -> gridLayoutManager.spanCount
                                VIEW_TYPE_MEDIA -> 1
                                else -> 1
                            }
                        }
                    }
                    gridLayoutManager.spanSizeLookup.isSpanIndexCacheEnabled = true

                    // Clean 2dp on phones, 5dp breathable spacing on tablets/wide screens
                    val targetSpacingDp = if (ctx.resources.configuration.screenWidthDp >= 600) 5f else 2f
                    val spacingPx = (targetSpacingDp * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(1)
                    addItemDecoration(GridSpacingItemDecoration(spacingPx) { gridLayoutManager.spanCount })

                    // Scroll state and position tracking
                    var lastEmittedDate = ""
                    var lastEmittedVisible = false
                    var lastPillFirstPos = -1
                    var lastEmittedScrolledAway: Boolean? = null
                    var hideDatePillRunnable: Runnable? = null
                    fun emitScrolledAway(scrolled: Boolean) {
                        if (lastEmittedScrolledAway != scrolled) {
                            lastEmittedScrolledAway = scrolled
                            currentOnScrolledAwayFromTop?.invoke(scrolled)
                        }
                    }
                    fun updateDatePill(rv: RecyclerView, visible: Boolean) {
                        val callback = currentOnScrollDateStateChanged ?: return
                        if (!visible) {
                            if (lastEmittedVisible) {
                                lastEmittedVisible = false
                                lastPillFirstPos = -1
                                callback(false, lastEmittedDate)
                            }
                            return
                        }
                        val lm = rv.layoutManager as? GridLayoutManager ?: return
                        val adapterRef = rv.adapter as? NativePhotonAdapter ?: return
                        val firstPos = lm.findFirstVisibleItemPosition()
                        if (firstPos != RecyclerView.NO_POSITION && firstPos >= 0) {
                            val firstItem = adapterRef.getItem(firstPos)
                            // Only hide when scrolled back to the very top / compose header area.
                            // Do NOT hide on inline date headers during scroll/fling — that causes
                            // the floating pill to constantly fade out, go transparent, vanish, and
                            // reappear at every date boundary.
                            val atTopArea = adapterRef.getItemViewType(firstPos) == VIEW_TYPE_COMPOSE_HEADER ||
                                firstItem == null ||
                                (firstPos <= 0 && !rv.canScrollVertically(-1))
                            if (atTopArea) {
                                if (lastEmittedVisible) {
                                    lastEmittedVisible = false
                                    lastPillFirstPos = -1
                                    callback(false, lastEmittedDate)
                                }
                                return
                            }
                            if (lastEmittedVisible && firstPos == lastPillFirstPos) return
                            lastPillFirstPos = firstPos
                            val date = when (firstItem) {
                                is NativeTimelineItem.Header -> firstItem.title
                                is NativeTimelineItem.Media -> GalleryViewModel.formatGroupHeader(firstItem.dateAdded)
                                else -> ""
                            }
                            if (date.isNotEmpty() && (!lastEmittedVisible || date != lastEmittedDate)) {
                                lastEmittedVisible = true
                                lastEmittedDate = date
                                callback(true, date)
                            }
                        }
                    }

                    var userInitiatedScroll = false
                    addOnScrollListener(object : RecyclerView.OnScrollListener() {
                        override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                            super.onScrollStateChanged(recyclerView, newState)
                            if (newState == RecyclerView.SCROLL_STATE_DRAGGING || newState == RecyclerView.SCROLL_STATE_SETTLING) {
                                userInitiatedScroll = true
                                hideDatePillRunnable?.let { recyclerView.removeCallbacks(it) }
                                updateDatePill(recyclerView, true)
                            } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                                if (userInitiatedScroll) {
                                    val lm = recyclerView.layoutManager as? GridLayoutManager
                                    val firstPos = lm?.findFirstVisibleItemPosition() ?: 0
                                    val firstView = if (firstPos == 0) lm?.findViewByPosition(0) else null
                                    isPinnedToTop[0] = firstPos <= 0 &&
                                        !recyclerView.canScrollVertically(-1) &&
                                        (firstView == null || firstView.top >= recyclerView.paddingTop - 4)
                                    userInitiatedScroll = false
                                }
                                hideDatePillRunnable?.let { recyclerView.removeCallbacks(it) }
                                val r = Runnable { updateDatePill(recyclerView, false) }
                                hideDatePillRunnable = r
                                recyclerView.postDelayed(r, 900L)
                            }
                            if (hasRestoredScroll && (newState == RecyclerView.SCROLL_STATE_IDLE || newState == RecyclerView.SCROLL_STATE_DRAGGING)) {
                                val lm = recyclerView.layoutManager as? GridLayoutManager
                                if (lm != null) {
                                    val firstPos = lm.findFirstVisibleItemPosition()
                                    if (firstPos != RecyclerView.NO_POSITION && firstPos >= 0) {
                                        val firstView = lm.findViewByPosition(firstPos)
                                        val topOffset = (firstView?.top ?: recyclerView.paddingTop) - recyclerView.paddingTop
                                        currentOnSaveScrollPosition?.invoke(firstPos, topOffset)
                                    }
                                }
                            }
                        }

                        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                            super.onScrolled(recyclerView, dx, dy)
                            val lm = recyclerView.layoutManager as? GridLayoutManager ?: return
                            if (recyclerView.scrollState != RecyclerView.SCROLL_STATE_IDLE) {
                                val firstPos = lm.findFirstVisibleItemPosition()
                                val firstView = if (firstPos == 0) lm.findViewByPosition(0) else null
                                isPinnedToTop[0] = firstPos <= 0 &&
                                    !recyclerView.canScrollVertically(-1) &&
                                    (firstView == null || firstView.top >= recyclerView.paddingTop - 4)
                            } else if (isPinnedToTop[0]) {
                                // Ignore synthetic layout-shift scroll callbacks while pinned at the top
                                emitScrolledAway(false)
                                return
                            }
                            val isScrolled = lm.findFirstVisibleItemPosition() > 0 || recyclerView.computeVerticalScrollOffset() > 32
                            emitScrolledAway(isScrolled)
                            if (recyclerView.scrollState != RecyclerView.SCROLL_STATE_IDLE) {
                                updateDatePill(recyclerView, true)
                            }
                        }
                    })

                    // Pinch-to-zoom ScaleGestureDetector (2..8 columns)
                    var cumulativeScale = 1.0f
                    val scaleGestureDetector = ScaleGestureDetector(
                        ctx,
                        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                                cumulativeScale = 1.0f
                                return true
                            }

                            override fun onScale(detector: ScaleGestureDetector): Boolean {
                                cumulativeScale *= detector.scaleFactor
                                val currentSpan = gridLayoutManager.spanCount
                                if (cumulativeScale > 1.25f) {
                                    val nextSpan = (currentSpan - 1).coerceIn(2, 8)
                                    if (nextSpan != currentSpan) {
                                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        currentOnGridCountChange(nextSpan)
                                        cumulativeScale = 1.0f
                                    }
                                } else if (cumulativeScale < 0.80f) {
                                    val nextSpan = (currentSpan + 1).coerceIn(2, 8)
                                    if (nextSpan != currentSpan) {
                                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        currentOnGridCountChange(nextSpan)
                                        cumulativeScale = 1.0f
                                    }
                                }
                                return true
                            }

                            override fun onScaleEnd(detector: ScaleGestureDetector) {
                                cumulativeScale = 1.0f
                            }
                        }
                    )

                    addOnItemTouchListener(object : RecyclerView.OnItemTouchListener {
                        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                            scaleGestureDetector.onTouchEvent(e)
                            return scaleGestureDetector.isInProgress
                        }

                        override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
                            scaleGestureDetector.onTouchEvent(e)
                        }

                        override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {}
                    })

                    setPadding(leftPaddingPx, topPaddingPx, rightPaddingPx, bottomPaddingPx)
                }

                scroller.addView(rv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                scroller.isFastScrollEnabled = showFastScroller
                scroller.showDateBubble = showFastScrollerDateBubble
                scroller.onFastScrollStateChanged = { active ->
                    currentOnFastScrollStateChanged?.invoke(active)
                }
                scroller.attachRecyclerView(rv)
                scroller.setTrackPadding(topPaddingPx, bottomPaddingPx)
                scroller.onFastScrollSettled = { firstPos, topOffset ->
                    currentOnSaveScrollPosition?.invoke(firstPos, topOffset)
                }

                targetRecyclerView = rv
                scroller
            },
            update = { scroller ->
                val recyclerView = scroller.attachedRecyclerView ?: return@AndroidView
                val adapter = recyclerView.adapter as? NativePhotonAdapter ?: return@AndroidView
                val layoutManager = recyclerView.layoutManager as? GridLayoutManager ?: return@AndroidView

                targetRecyclerView = recyclerView

                scroller.isFastScrollEnabled = showFastScroller
                scroller.showDateBubble = showFastScrollerDateBubble
                scroller.onFastScrollStateChanged = { active ->
                    currentOnFastScrollStateChanged?.invoke(active)
                }
                scroller.timelineItems = items
                scroller.dateLookup = { pos ->
                    when (val item = adapter.getItem(pos)) {
                        is NativeTimelineItem.Header -> item.title
                        is NativeTimelineItem.Media -> GalleryViewModel.formatGroupHeader(item.dateAdded)
                        null -> null
                    }
                }
                scroller.onFastScrollSettled = { firstPos, topOffset ->
                    currentOnSaveScrollPosition?.invoke(firstPos, topOffset)
                }
                scroller.setThemeColors(
                    primary = currentColorScheme.primary,
                    onPrimary = currentColorScheme.onPrimary,
                    surfaceContainerHighest = currentColorScheme.surfaceContainer,
                    onSurface = currentColorScheme.onSurface
                )

                // Header content
                adapter.setHeaderContent(headerContent)

                // Update span count with smooth FLIP shuffle/resize animation
                if (layoutManager.spanCount != safeSpanCount) {
                    data class ChildBounds(val left: Int, val top: Int, val width: Int, val height: Int)
                    val previousBounds = HashMap<String, ChildBounds>(recyclerView.childCount * 2)
                    for (i in 0 until recyclerView.childCount) {
                        val child = recyclerView.getChildAt(i) ?: continue
                        child.animate().cancel()
                        child.translationX = 0f
                        child.translationY = 0f
                        child.scaleX = 1f
                        child.scaleY = 1f
                        child.alpha = 1f
                        val pos = recyclerView.getChildAdapterPosition(child)
                        if (pos != RecyclerView.NO_POSITION) {
                            val key = when (val item = adapter.getItem(pos)) {
                                is NativeTimelineItem.Media -> "M_${item.id}"
                                is NativeTimelineItem.Header -> "H_${item.id}"
                                null -> if (adapter.getItemViewType(pos) == VIEW_TYPE_COMPOSE_HEADER) "COMPOSE_HEADER" else null
                            }
                            if (key != null && child.width > 0 && child.height > 0) {
                                previousBounds[key] = ChildBounds(child.left, child.top, child.width, child.height)
                            }
                        }
                    }

                    layoutManager.spanCount = safeSpanCount
                    layoutManager.spanSizeLookup.invalidateSpanIndexCache()
                    adapter.currentSpanCount = safeSpanCount
                    recyclerView.invalidateItemDecorations()
                    adapter.notifyItemRangeChanged(0, adapter.itemCount, PAYLOAD_SPAN_COUNT)

                    val interpolator = android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)
                    val vto = recyclerView.viewTreeObserver
                    if (vto.isAlive && previousBounds.isNotEmpty()) {
                        vto.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                            override fun onPreDraw(): Boolean {
                                if (recyclerView.viewTreeObserver.isAlive) {
                                    recyclerView.viewTreeObserver.removeOnPreDrawListener(this)
                                }
                                for (i in 0 until recyclerView.childCount) {
                                    val child = recyclerView.getChildAt(i) ?: continue
                                    val pos = recyclerView.getChildAdapterPosition(child)
                                    if (pos == RecyclerView.NO_POSITION) continue
                                    val key = when (val item = adapter.getItem(pos)) {
                                        is NativeTimelineItem.Media -> "M_${item.id}"
                                        is NativeTimelineItem.Header -> "H_${item.id}"
                                        null -> if (adapter.getItemViewType(pos) == VIEW_TYPE_COMPOSE_HEADER) "COMPOSE_HEADER" else null
                                    } ?: continue

                                    val prev = previousBounds[key]
                                    if (prev != null && child.width > 0 && child.height > 0) {
                                        val dx = (prev.left - child.left).toFloat()
                                        val dy = (prev.top - child.top).toFloat()
                                        val sx = prev.width.toFloat() / child.width.toFloat()
                                        val sy = prev.height.toFloat() / child.height.toFloat()
                                        child.pivotX = 0f
                                        child.pivotY = 0f
                                        child.translationX = dx
                                        child.translationY = dy
                                        child.scaleX = sx
                                        child.scaleY = sy
                                        child.animate()
                                            .translationX(0f)
                                            .translationY(0f)
                                            .scaleX(1f)
                                            .scaleY(1f)
                                            .setDuration(260L)
                                            .setInterpolator(interpolator)
                                            .withEndAction {
                                                child.pivotX = child.width * 0.5f
                                                child.pivotY = child.height * 0.5f
                                            }
                                            .start()
                                    } else if (child.width > 0 && child.height > 0) {
                                        child.alpha = 0f
                                        child.scaleX = 0.88f
                                        child.scaleY = 0.88f
                                        child.animate()
                                            .alpha(1f)
                                            .scaleX(1f)
                                            .scaleY(1f)
                                            .setDuration(260L)
                                            .setInterpolator(interpolator)
                                            .start()
                                    }
                                }
                                return true
                            }
                        })
                    }
                }

                // Update corner radius
                if (adapter.thumbnailCornerRadius != thumbnailCornerRadius) {
                    adapter.thumbnailCornerRadius = thumbnailCornerRadius
                    adapter.notifyItemRangeChanged(0, adapter.itemCount, PAYLOAD_CORNER_RADIUS)
                }

                // Update selection & favorites
                adapter.updateSelectionMode(isSelectionMode)
                adapter.updateSelection(selectedUris)
                adapter.updateFavorites(favoriteIds)

                val isKeyChanged = (lastSubmittedKey != scrollToTopKey)
                if (isKeyChanged) {
                    lastSubmittedKey = scrollToTopKey
                }

                // Update items only when the list reference or dataset key actually changed
                val listChanged = (items !== lastSubmittedItems) || isKeyChanged
                if (listChanged) {
                    lastSubmittedItems = items
                    if (!hasRestoredScroll && initialFirstVisibleItemIndex > 0 && items.isNotEmpty()) {
                        isPinnedToTop[0] = false
                        adapter.submitList(items, isFullReset = isKeyChanged) {
                            layoutManager.spanSizeLookup.invalidateSpanIndexCache()
                            recyclerView.invalidateItemDecorations()
                            val targetPos = initialFirstVisibleItemIndex.coerceAtMost((adapter.itemCount - 1).coerceAtLeast(0))
                            layoutManager.scrollToPositionWithOffset(targetPos, initialFirstVisibleItemScrollOffset)
                            hasRestoredScroll = true
                        }
                        recyclerView.post {
                            if (!hasRestoredScroll && initialFirstVisibleItemIndex > 0 && adapter.itemCount > 0) {
                                val targetPos = initialFirstVisibleItemIndex.coerceAtMost((adapter.itemCount - 1).coerceAtLeast(0))
                                layoutManager.scrollToPositionWithOffset(targetPos, initialFirstVisibleItemScrollOffset)
                                hasRestoredScroll = true
                            }
                        }
                    } else {
                        val shouldPinTop = isPinnedToTop[0] && recyclerView.scrollState == RecyclerView.SCROLL_STATE_IDLE
                        adapter.submitList(items, isFullReset = isKeyChanged) {
                            layoutManager.spanSizeLookup.invalidateSpanIndexCache()
                            recyclerView.invalidateItemDecorations()
                            if (shouldPinTop && isPinnedToTop[0] && recyclerView.scrollState == RecyclerView.SCROLL_STATE_IDLE && adapter.itemCount > 0) {
                                layoutManager.scrollToPositionWithOffset(0, 0)
                                currentOnScrolledAwayFromTop?.invoke(false)
                                recyclerView.post {
                                    if (isPinnedToTop[0] && recyclerView.scrollState == RecyclerView.SCROLL_STATE_IDLE && adapter.itemCount > 0) {
                                        layoutManager.scrollToPositionWithOffset(0, 0)
                                        currentOnScrolledAwayFromTop?.invoke(false)
                                    }
                                }
                            }
                        }
                    }
                }

                // Update padding only when changed to avoid redundant layout passes
                if (recyclerView.paddingLeft != leftPaddingPx ||
                    recyclerView.paddingTop != topPaddingPx ||
                    recyclerView.paddingRight != rightPaddingPx ||
                    recyclerView.paddingBottom != bottomPaddingPx
                ) {
                    recyclerView.setPadding(leftPaddingPx, topPaddingPx, rightPaddingPx, bottomPaddingPx)
                    scroller.setTrackPadding(topPaddingPx, bottomPaddingPx)
                }
            },
            onRelease = { scroller ->
                dragSelectHelper.detach()
                val rv = scroller.attachedRecyclerView
                if (hasRestoredScroll) {
                    val lm = rv?.layoutManager as? GridLayoutManager
                    if (lm != null) {
                        val firstPos = lm.findFirstVisibleItemPosition()
                        if (firstPos != RecyclerView.NO_POSITION && firstPos >= 0) {
                            val firstView = lm.findViewByPosition(firstPos)
                            val topOffset = (firstView?.top ?: rv.paddingTop) - rv.paddingTop
                            currentOnSaveScrollPosition?.invoke(firstPos, topOffset)
                        }
                    }
                }
                rv?.adapter = null
                scroller.detachRecyclerView()
                targetRecyclerView = null
                recycledViewPool.clear()
                ThumbnailScrollThrottle.isFastScrolling = false
                currentOnFastScrollStateChanged?.invoke(false)
            }
        )

        DisposableEffect(targetRecyclerView) {
            val rv = targetRecyclerView
            if (rv != null) {
                val resolver: (String) -> ComposeRect? = { mediaKey ->
                    var found: ComposeRect? = null
                    for (i in 0 until rv.childCount) {
                        val child = rv.getChildAt(i) ?: continue
                        val holder = rv.getChildViewHolder(child) as? MediaViewHolder
                        if (holder?.boundMediaKey == mediaKey && child.width > 0 && child.height > 0) {
                            val loc = IntArray(2)
                            child.getLocationInWindow(loc)
                            found = ComposeRect(
                                loc[0].toFloat(),
                                loc[1].toFloat(),
                                (loc[0] + child.width).toFloat(),
                                (loc[1] + child.height).toFloat()
                            )
                            break
                        }
                    }
                    found
                }
                MediaTransitionRegistry.registerResolver(resolver)
                onDispose {
                    MediaTransitionRegistry.unregisterResolver(resolver)
                }
            } else {
                onDispose {}
            }
        }
    }
}

/**
 * Convenient overload accepting [StableUriSet] for selection.
 */
@Composable
fun NativePhotonGrid(
    items: List<NativeTimelineItem>,
    modifier: Modifier = Modifier,
    gridCellsCount: Int = 3,
    onGridCountChange: (Int) -> Unit = {},
    isSelectionMode: Boolean = false,
    selectedUris: StableUriSet,
    favoriteIds: Set<String> = emptySet(),
    onMediaClick: (GalleryItem) -> Unit = {},
    onToggleSelection: ((NativeTimelineItem.Media) -> Unit)? = null,
    onToggleDateGroup: ((List<String>) -> Unit)? = null,
    onMediaLongClick: ((NativeTimelineItem.Media) -> Unit)? = null,
    onStartDragSelection: ((initialUri: String, isSelecting: Boolean) -> Unit)? = null,
    onUpdateDragSelection: ((uris: Set<String>) -> Unit)? = null,
    onEndDragSelection: (() -> Unit)? = null,
    thumbnailCornerRadius: Float = 0f,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    headerContent: (@Composable () -> Unit)? = null,
    scrollToTopTrigger: Flow<Unit>? = null,
    scrollToTopKey: Any? = null,
    onScrolledAwayFromTop: ((Boolean) -> Unit)? = null,
    initialFirstVisibleItemIndex: Int = 0,
    initialFirstVisibleItemScrollOffset: Int = 0,
    onSaveScrollPosition: ((Int, Int) -> Unit)? = null,
    onScrollDateStateChanged: ((visible: Boolean, dateText: String) -> Unit)? = null,
    showFastScroller: Boolean = true,
    showFastScrollerDateBubble: Boolean = true,
    onFastScrollStateChanged: ((Boolean) -> Unit)? = null
) = NativePhotonGrid(
    items = items,
    modifier = modifier,
    gridCellsCount = gridCellsCount,
    onGridCountChange = onGridCountChange,
    isSelectionMode = isSelectionMode,
    selectedUris = selectedUris.uris,
    favoriteIds = favoriteIds,
    onMediaClick = onMediaClick,
    onToggleSelection = onToggleSelection,
    onToggleDateGroup = onToggleDateGroup,
    onMediaLongClick = onMediaLongClick,
    onStartDragSelection = onStartDragSelection,
    onUpdateDragSelection = onUpdateDragSelection,
    onEndDragSelection = onEndDragSelection,
    thumbnailCornerRadius = thumbnailCornerRadius,
    contentPadding = contentPadding,
    headerContent = headerContent,
    scrollToTopTrigger = scrollToTopTrigger,
    scrollToTopKey = scrollToTopKey,
    onScrolledAwayFromTop = onScrolledAwayFromTop,
    initialFirstVisibleItemIndex = initialFirstVisibleItemIndex,
    initialFirstVisibleItemScrollOffset = initialFirstVisibleItemScrollOffset,
    onSaveScrollPosition = onSaveScrollPosition,
    onScrollDateStateChanged = onScrollDateStateChanged,
    showFastScroller = showFastScroller,
    showFastScrollerDateBubble = showFastScrollerDateBubble,
    onFastScrollStateChanged = onFastScrollStateChanged
)

/**
 * Defensive GridLayoutManager that intercepts RecyclerView inconsistency exceptions
 * during rapid dataset swaps or tab transitions.
 */
