@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.inferno.gallery.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.AsyncListDiffer
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil3.ImageLoader
import coil3.imageLoader
import coil3.asDrawable
import coil3.request.CachePolicy
import coil3.request.Disposable
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import com.inferno.gallery.R
import com.inferno.gallery.data.NativeTimelineItem
import com.inferno.gallery.data.ThumbnailScrollThrottle
import com.inferno.gallery.ui.GalleryItem
import com.inferno.gallery.ui.GalleryListItem
import com.inferno.gallery.ui.GalleryViewModel
import com.inferno.gallery.ui.StableUriSet
import com.inferno.gallery.ui.formatDuration
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeFull
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

private const val VIEW_TYPE_COMPOSE_HEADER = -1
private const val VIEW_TYPE_HEADER = 0
private const val VIEW_TYPE_MEDIA = 1

private const val PAYLOAD_LOAD_THUMBNAIL = 1
private const val PAYLOAD_SELECTION_ONLY = 2
private const val PAYLOAD_FAVORITE_ONLY = 3
private const val PAYLOAD_SPAN_COUNT = 4
private const val PAYLOAD_CORNER_RADIUS = 5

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
    val surfaceContainerHighestArgb = colorScheme.surfaceContainerHighest.toArgb()
    val outlineVariantArgb = colorScheme.outlineVariant.copy(alpha = 0.35f).toArgb()
    val currentSurfaceContainerHighest by rememberUpdatedState(surfaceContainerHighestArgb)
    val currentOutlineVariant by rememberUpdatedState(outlineVariantArgb)
    val currentShowDatePill by rememberUpdatedState(showFastScrollerDateBubble)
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
            setMaxRecycledViews(VIEW_TYPE_MEDIA, 72)
            setMaxRecycledViews(VIEW_TYPE_HEADER, 16)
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
                    val todayLabel = ctx.getString(com.inferno.gallery.R.string.today)
                    val yesterdayLabel = ctx.getString(com.inferno.gallery.R.string.yesterday)
                    fun updateDatePill(rv: RecyclerView, visible: Boolean) {
                        val callback = currentOnScrollDateStateChanged
                        val pillView = scroller.findViewWithTag<TextView>("native_date_pill")
                        if (!visible || !currentShowDatePill) {
                            if (lastEmittedVisible) {
                                lastEmittedVisible = false
                                lastPillFirstPos = -1
                                callback?.invoke(false, lastEmittedDate)
                                if (callback == null && pillView != null) {
                                    pillView.animate().cancel()
                                    pillView.animate()
                                        .alpha(0f)
                                        .setDuration(140L)
                                        .withEndAction {
                                            if (!lastEmittedVisible) pillView.visibility = View.GONE
                                        }
                                        .start()
                                }
                            }
                            return
                        }
                        val lm = rv.layoutManager as? GridLayoutManager ?: return
                        val adapterRef = rv.adapter as? NativePhotonAdapter ?: return
                        val firstPos = lm.findFirstVisibleItemPosition()
                        if (firstPos != RecyclerView.NO_POSITION && firstPos >= 0) {
                            val firstItem = adapterRef.getItem(firstPos)
                            val atTopArea = adapterRef.getItemViewType(firstPos) == VIEW_TYPE_COMPOSE_HEADER ||
                                firstItem == null ||
                                (firstPos <= 0 && !rv.canScrollVertically(-1))
                            if (atTopArea) {
                                if (lastEmittedVisible) {
                                    lastEmittedVisible = false
                                    lastPillFirstPos = -1
                                    callback?.invoke(false, lastEmittedDate)
                                    if (callback == null && pillView != null) {
                                        pillView.animate().cancel()
                                        pillView.animate()
                                            .alpha(0f)
                                            .setDuration(140L)
                                            .withEndAction {
                                                if (!lastEmittedVisible) pillView.visibility = View.GONE
                                            }
                                            .start()
                                    }
                                }
                                return
                            }
                            if (lastEmittedVisible && firstPos == lastPillFirstPos) return
                            lastPillFirstPos = firstPos
                            val date = when (firstItem) {
                                is NativeTimelineItem.Header -> firstItem.title
                                is NativeTimelineItem.Media -> com.inferno.gallery.ui.GalleryViewModel.formatGroupHeader(firstItem.dateAdded)
                                else -> ""
                            }
                            if (date.isNotEmpty() && (!lastEmittedVisible || date != lastEmittedDate)) {
                                val wasVisible = lastEmittedVisible
                                lastEmittedVisible = true
                                lastEmittedDate = date
                                callback?.invoke(true, date)
                                if (callback == null && pillView != null) {
                                    val displayDate = when (date) {
                                        "Today" -> todayLabel
                                        "Yesterday" -> yesterdayLabel
                                        else -> date
                                    }
                                    if (pillView.text != displayDate) {
                                        pillView.text = displayDate
                                    }
                                    if (!wasVisible || pillView.visibility != View.VISIBLE) {
                                        pillView.animate().cancel()
                                        pillView.visibility = View.VISIBLE
                                        pillView.animate().alpha(1f).setDuration(140L).start()
                                    }
                                }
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
                    val scaleGestureDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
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
                    })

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
                val pillDensity = ctx.resources.displayMetrics.density
                val nativeDatePill = TextView(ctx).apply {
                    tag = "native_date_pill"
                    visibility = View.GONE
                    alpha = 0f
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    val gsFlex = try {
                        androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.google_sans_flex)
                    } catch (_: Exception) {
                        null
                    }
                    if (gsFlex != null) {
                        typeface = gsFlex
                        fontVariationSettings = "'wght' 520, 'opsz' 16, 'ROND' 0, 'GRAD' 0"
                    } else {
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    }
                    letterSpacing = 0.01f
                    setTextColor(currentColorScheme.onSurface)
                    val padH = (10 * pillDensity).toInt()
                    val padV = (6 * pillDensity).toInt()
                    setPadding(padH, padV, padH, padV)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 999f * pillDensity
                        setColor(currentSurfaceContainerHighest)
                        setStroke((0.5f * pillDensity).toInt().coerceAtLeast(1), currentOutlineVariant)
                    }
                }
                val pillLp = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.START
                ).apply {
                    marginStart = (4 * pillDensity).toInt()
                    topMargin = topPaddingPx + (12 * pillDensity).toInt()
                }
                scroller.addView(nativeDatePill, pillLp)
                scroller.isFastScrollEnabled = showFastScroller
                scroller.showDateBubble = showFastScrollerDateBubble
                scroller.onFastScrollStateChanged = { active ->
                    if (active && nativeDatePill.visibility == View.VISIBLE) {
                        nativeDatePill.animate().cancel()
                        nativeDatePill.alpha = 0f
                        nativeDatePill.visibility = View.GONE
                    }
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
                scroller.findViewWithTag<TextView>("native_date_pill")?.let { pill ->
                    pill.setTextColor(currentColorScheme.onSurface)
                    (pill.background as? GradientDrawable)?.apply {
                        setColor(currentSurfaceContainerHighest)
                        setStroke((0.5f * recyclerView.resources.displayMetrics.density).toInt().coerceAtLeast(1), currentOutlineVariant)
                    }
                    val expectedTop = topPaddingPx + (12 * recyclerView.resources.displayMetrics.density).toInt()
                    (pill.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                        if (lp.topMargin != expectedTop) {
                            lp.topMargin = expectedTop
                            pill.layoutParams = lp
                        }
                    }
                    if (!showFastScrollerDateBubble && pill.visibility != View.GONE) {
                        pill.animate().cancel()
                        pill.alpha = 0f
                        pill.visibility = View.GONE
                    }
                }
                scroller.onFastScrollStateChanged = { active ->
                    if (active) {
                        scroller.findViewWithTag<TextView>("native_date_pill")?.let { pill ->
                            if (pill.visibility == View.VISIBLE) {
                                pill.animate().cancel()
                                pill.alpha = 0f
                                pill.visibility = View.GONE
                            }
                        }
                    }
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

        androidx.compose.runtime.DisposableEffect(targetRecyclerView) {
            val rv = targetRecyclerView
            if (rv != null) {
                val resolver: (String) -> androidx.compose.ui.geometry.Rect? = { mediaKey ->
                    var found: androidx.compose.ui.geometry.Rect? = null
                    for (i in 0 until rv.childCount) {
                        val child = rv.getChildAt(i) ?: continue
                        val holder = rv.getChildViewHolder(child) as? MediaViewHolder
                        if (holder?.boundMediaKey == mediaKey && child.width > 0 && child.height > 0) {
                            val loc = IntArray(2)
                            child.getLocationInWindow(loc)
                            found = androidx.compose.ui.geometry.Rect(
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
private class SafeGridLayoutManager(context: Context, spanCount: Int) : GridLayoutManager(context, spanCount) {
    override fun onLayoutChildren(recycler: RecyclerView.Recycler?, state: RecyclerView.State?) {
        try {
            super.onLayoutChildren(recycler, state)
        } catch (e: IndexOutOfBoundsException) {
            android.util.Log.e("SafeGridLayoutManager", "Inconsistency caught in onLayoutChildren: ${e.message}")
        }
    }
}

/**
 * High-performance RecyclerView Adapter for Photon Gallery timeline.
 */
private class NativePhotonAdapter(
    private val context: Context,
    private val imageLoader: ImageLoader,
    val colorSchemeProvider: () -> GridColorScheme,
    var currentSpanCount: Int,
    var thumbnailCornerRadius: Float,
    var isSelectionMode: Boolean,
    initialSelectedUris: Set<String>,
    initialFavoriteIds: Set<String>,
    val onMediaClick: (NativeTimelineItem.Media) -> Unit,
    val onToggleSelection: (NativeTimelineItem.Media) -> Unit,
    val onToggleDateGroup: (List<String>) -> Unit = {},
    val onMediaLongClick: (position: Int, media: NativeTimelineItem.Media) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    var selectedUris: Set<String> = initialSelectedUris
        private set
    var favoriteIds: Set<String> = initialFavoriteIds
        private set

    var headerContent: (@Composable () -> Unit)? = null
        private set
    val hasHeader: Boolean get() = headerContent != null

    fun setHeaderContent(content: (@Composable () -> Unit)?) {
        if (headerContent === content) return
        val hadHeader = headerContent != null
        val nowHasHeader = content != null
        headerContent = content
        if (hadHeader != nowHasHeader) {
            if (nowHasHeader) {
                notifyItemInserted(0)
            } else {
                notifyItemRemoved(0)
            }
        } else if (nowHasHeader) {
            notifyItemChanged(0)
        }
    }

    private var currentDataset: List<NativeTimelineItem> = emptyList()

    private val differ = AsyncListDiffer(this, object : DiffUtil.ItemCallback<NativeTimelineItem>() {
        override fun areItemsTheSame(oldItem: NativeTimelineItem, newItem: NativeTimelineItem): Boolean {
            if (oldItem is NativeTimelineItem.Header && newItem is NativeTimelineItem.Header) {
                return oldItem.title == newItem.title
            }
            return oldItem.key == newItem.key
        }

        override fun areContentsTheSame(oldItem: NativeTimelineItem, newItem: NativeTimelineItem): Boolean {
            if (oldItem is NativeTimelineItem.Header && newItem is NativeTimelineItem.Header) {
                return oldItem.title == newItem.title
            }
            return oldItem == newItem
        }
    })

    fun submitList(list: List<NativeTimelineItem>, isFullReset: Boolean = false, commitCallback: (() -> Unit)? = null) {
        if (isFullReset) {
            currentDataset = list
            differ.submitList(null)
            notifyDataSetChanged()
            commitCallback?.invoke()
        } else {
            currentDataset = emptyList()
            differ.submitList(list, commitCallback)
        }
    }

    private val activeItems: List<NativeTimelineItem>
        get() = if (currentDataset.isNotEmpty()) currentDataset else differ.currentList

    fun getItem(position: Int): NativeTimelineItem? {
        val actualPos = if (hasHeader) position - 1 else position
        val list = activeItems
        return if (actualPos in 0 until list.size) {
            list[actualPos]
        } else null
    }

    override fun getItemCount(): Int = activeItems.size + (if (hasHeader) 1 else 0)

    override fun getItemViewType(position: Int): Int {
        if (hasHeader && position == 0) return VIEW_TYPE_COMPOSE_HEADER
        return when (getItem(position)) {
            is NativeTimelineItem.Header -> VIEW_TYPE_HEADER
            is NativeTimelineItem.Media -> VIEW_TYPE_MEDIA
            null -> VIEW_TYPE_MEDIA
        }
    }

    fun updateSelectionMode(enabled: Boolean) {
        if (isSelectionMode == enabled) return
        isSelectionMode = enabled
        val list = activeItems
        for (i in list.indices) {
            if (list[i] is NativeTimelineItem.Header) {
                val pos = if (hasHeader) i + 1 else i
                notifyItemChanged(pos, PAYLOAD_SELECTION_ONLY)
            }
        }
    }

    private fun getDayMediaUris(adapterPosition: Int): List<String> {
        val listIndex = if (hasHeader) adapterPosition - 1 else adapterPosition
        if (listIndex !in activeItems.indices || activeItems[listIndex] !is NativeTimelineItem.Header) {
            return emptyList()
        }
        val uris = ArrayList<String>()
        var i = listIndex + 1
        while (i < activeItems.size) {
            when (val next = activeItems[i]) {
                is NativeTimelineItem.Header -> break
                is NativeTimelineItem.Media -> uris.add(next.uriString)
            }
            i++
        }
        return uris
    }

    private fun getDaySelectionState(adapterPosition: Int): Int {
        val listIndex = if (hasHeader) adapterPosition - 1 else adapterPosition
        if (listIndex !in activeItems.indices || activeItems[listIndex] !is NativeTimelineItem.Header) {
            return DAY_SELECT_NONE
        }
        var hasSelected = false
        var hasUnselected = false
        var i = listIndex + 1
        while (i < activeItems.size) {
            when (val next = activeItems[i]) {
                is NativeTimelineItem.Header -> break
                is NativeTimelineItem.Media -> {
                    if (selectedUris.contains(next.uriString)) {
                        hasSelected = true
                    } else {
                        hasUnselected = true
                    }
                    if (hasSelected && hasUnselected) {
                        return DAY_SELECT_PARTIAL
                    }
                }
            }
            i++
        }
        return if (hasSelected && !hasUnselected) DAY_SELECT_ALL else DAY_SELECT_NONE
    }

    fun updateSelection(newSelection: Set<String>) {
        if (selectedUris == newSelection) return
        val oldSelection = selectedUris
        selectedUris = newSelection
        val list = activeItems
        val diff = (oldSelection - newSelection) + (newSelection - oldSelection)
        if (diff.size <= 24) {
            val dirtyHeaders = HashSet<Int>()
            var currentHeaderIdx = -1
            for (i in 0 until list.size) {
                val item = list[i]
                if (item is NativeTimelineItem.Header) {
                    currentHeaderIdx = i
                } else if (item is NativeTimelineItem.Media && item.uriString in diff) {
                    val pos = if (hasHeader) i + 1 else i
                    notifyItemChanged(pos, PAYLOAD_SELECTION_ONLY)
                    if (currentHeaderIdx >= 0) {
                        dirtyHeaders.add(currentHeaderIdx)
                    }
                }
            }
            for (headerIdx in dirtyHeaders) {
                val pos = if (hasHeader) headerIdx + 1 else headerIdx
                notifyItemChanged(pos, PAYLOAD_SELECTION_ONLY)
            }
        } else {
            val start = if (hasHeader) 1 else 0
            notifyItemRangeChanged(start, list.size, PAYLOAD_SELECTION_ONLY)
        }
    }

    fun updateFavorites(newFavorites: Set<String>) {
        if (favoriteIds == newFavorites) return
        val oldFavorites = favoriteIds
        favoriteIds = newFavorites
        val list = activeItems
        val diff = (oldFavorites - newFavorites) + (newFavorites - oldFavorites)
        if (diff.size <= 24) {
            for (i in 0 until list.size) {
                val item = list[i]
                if (item is NativeTimelineItem.Media && item.id in diff) {
                    val pos = if (hasHeader) i + 1 else i
                    notifyItemChanged(pos, PAYLOAD_FAVORITE_ONLY)
                }
            }
        } else {
            val start = if (hasHeader) 1 else 0
            notifyItemRangeChanged(start, list.size, PAYLOAD_FAVORITE_ONLY)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_COMPOSE_HEADER -> {
                val composeView = ComposeView(parent.context).apply {
                    setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                ComposeHeaderViewHolder(composeView)
            }
            VIEW_TYPE_HEADER -> {
                val density = parent.resources.displayMetrics.density
                val padH = (14 * density).toInt()
                val padTop = (14 * density).toInt()
                val padBottom = (8 * density).toInt()
                val checkSize = (22 * density).toInt()

                val container = android.widget.LinearLayout(parent.context).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(padH, padTop, padH, padBottom)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                val textView = TextView(parent.context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    val gsFlex = try {
                        androidx.core.content.res.ResourcesCompat.getFont(parent.context, R.font.google_sans_flex)
                    } catch (_: Exception) {
                        null
                    }
                    if (gsFlex != null) {
                        typeface = gsFlex
                        fontVariationSettings = "'wght' 520, 'opsz' 16, 'ROND' 0, 'GRAD' 0"
                    } else {
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    }
                    letterSpacing = 0.01f
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                    )
                }
                val checkView = DaySelectCheckView(parent.context, colorSchemeProvider).apply {
                    visibility = View.GONE
                    layoutParams = android.widget.LinearLayout.LayoutParams(checkSize, checkSize).apply {
                        marginStart = (12 * density).toInt()
                    }
                }
                container.addView(textView)
                container.addView(checkView)
                HeaderViewHolder(
                    container = container,
                    textView = textView,
                    checkView = checkView,
                    colorSchemeProvider = colorSchemeProvider,
                    onToggleDay = { adapterPos ->
                        if (isSelectionMode && adapterPos != RecyclerView.NO_POSITION) {
                            val uris = getDayMediaUris(adapterPos)
                            if (uris.isNotEmpty()) {
                                container.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                onToggleDateGroup(uris)
                            }
                        }
                    }
                )
            }
            VIEW_TYPE_MEDIA -> {
                val components = createMediaViewComponents(parent.context)
                MediaViewHolder(
                    components = components,
                    imageLoader = imageLoader,
                    colorSchemeProvider = colorSchemeProvider,
                    onItemClick = { position, rect, cornerRadiusDp ->
                        val item = getItem(position) as? NativeTimelineItem.Media
                        if (item != null) {
                            if (isSelectionMode) {
                                onToggleSelection(item)
                            } else {
                                if (rect != null) {
                                    MediaTransitionRegistry.setLaunchBounds(
                                        mediaKey = item.uriString,
                                        rect = rect,
                                        cornerRadiusDp = cornerRadiusDp
                                    )
                                }
                                onMediaClick(item)
                            }
                        }
                    },
                    onItemLongClick = { position ->
                        val item = getItem(position) as? NativeTimelineItem.Media
                        if (item != null) {
                            onMediaLongClick(position, item)
                        }
                    }
                )
            }
            else -> error("Unknown viewType: $viewType")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is ComposeHeaderViewHolder) {
            holder.bind(headerContent)
            return
        }

        when (val item = getItem(position)) {
            is NativeTimelineItem.Header -> {
                (holder as? HeaderViewHolder)?.bind(
                    header = item,
                    isSelectionMode = isSelectionMode,
                    selectionState = if (isSelectionMode) getDaySelectionState(position) else DAY_SELECT_NONE
                )
            }
            is NativeTimelineItem.Media -> {
                (holder as? MediaViewHolder)?.bind(
                    item = item,
                    isSelected = selectedUris.contains(item.uriString),
                    isFavorite = favoriteIds.contains(item.id),
                    spanCount = currentSpanCount,
                    thumbnailCornerRadius = thumbnailCornerRadius
                )
            }
            null -> {}
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position)
            return
        }

        if (holder is ComposeHeaderViewHolder) {
            holder.bind(headerContent)
            return
        }

        if (holder is MediaViewHolder) {
            val item = getItem(position) as? NativeTimelineItem.Media ?: return
            var fullRebindNeeded = false
            for (payload in payloads) {
                when (payload) {
                    PAYLOAD_LOAD_THUMBNAIL -> {
                        holder.bindThumbnail(item, spanCount = currentSpanCount)
                    }
                    PAYLOAD_SELECTION_ONLY -> {
                        holder.updateSelection(selectedUris.contains(item.uriString))
                    }
                    PAYLOAD_FAVORITE_ONLY -> {
                        holder.updateFavorite(favoriteIds.contains(item.id))
                    }
                    PAYLOAD_SPAN_COUNT -> {
                        holder.updateSpan(currentSpanCount)
                        holder.bindThumbnail(item, spanCount = currentSpanCount)
                    }
                    PAYLOAD_CORNER_RADIUS -> {
                        holder.applyCornerRadius(thumbnailCornerRadius)
                    }
                    else -> fullRebindNeeded = true
                }
            }
            if (fullRebindNeeded) {
                onBindViewHolder(holder, position)
            }
        } else if (holder is HeaderViewHolder) {
            val item = getItem(position) as? NativeTimelineItem.Header ?: return
            holder.bind(
                header = item,
                isSelectionMode = isSelectionMode,
                selectionState = if (isSelectionMode) getDaySelectionState(position) else DAY_SELECT_NONE
            )
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        super.onViewRecycled(holder)
        holder.itemView.animate().cancel()
        holder.itemView.translationX = 0f
        holder.itemView.translationY = 0f
        holder.itemView.scaleX = 1f
        holder.itemView.scaleY = 1f
        holder.itemView.alpha = 1f
        if (holder is MediaViewHolder) {
            holder.unbind()
        }
    }
}

private class ComposeHeaderViewHolder(
    private val composeView: ComposeView
) : RecyclerView.ViewHolder(composeView) {
    fun bind(content: (@Composable () -> Unit)?) {
        composeView.setContent {
            content?.invoke()
        }
    }
}

/**
 * Header ViewHolder rendering date string with Material 3 typography.
 */
private const val DAY_SELECT_NONE = 0
private const val DAY_SELECT_PARTIAL = 1
private const val DAY_SELECT_ALL = 2

private class DaySelectCheckView(
    context: Context,
    private val colorSchemeProvider: () -> GridColorScheme
) : View(context) {

    var state: Int = DAY_SELECT_NONE
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * context.resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val checkPath = android.graphics.Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val colors = colorSchemeProvider()
        val cx = width / 2f
        val cy = height / 2f
        val strokeHalf = strokePaint.strokeWidth / 2f
        val radius = (minOf(width, height) / 2f) - strokeHalf

        when (state) {
            DAY_SELECT_ALL -> {
                fillPaint.color = colors.primary
                canvas.drawCircle(cx, cy, radius + strokeHalf * 0.5f, fillPaint)
                strokePaint.color = colors.onPrimary
                checkPath.reset()
                checkPath.moveTo(cx - radius * 0.42f, cy + radius * 0.02f)
                checkPath.lineTo(cx - radius * 0.12f, cy + radius * 0.34f)
                checkPath.lineTo(cx + radius * 0.44f, cy - radius * 0.30f)
                canvas.drawPath(checkPath, strokePaint)
            }
            DAY_SELECT_PARTIAL -> {
                val tintBg = androidx.core.graphics.ColorUtils.setAlphaComponent(colors.primary, 56)
                fillPaint.color = tintBg
                canvas.drawCircle(cx, cy, radius, fillPaint)
                strokePaint.color = colors.primary
                canvas.drawCircle(cx, cy, radius, strokePaint)
                canvas.drawLine(
                    cx - radius * 0.40f, cy,
                    cx + radius * 0.40f, cy,
                    strokePaint
                )
            }
            else -> {
                strokePaint.color = androidx.core.graphics.ColorUtils.setAlphaComponent(colors.onSurfaceVariant, 150)
                canvas.drawCircle(cx, cy, radius, strokePaint)
            }
        }
    }
}

private class HeaderViewHolder(
    container: android.widget.LinearLayout,
    private val textView: TextView,
    private val checkView: DaySelectCheckView,
    private val colorSchemeProvider: () -> GridColorScheme,
    private val onToggleDay: (Int) -> Unit
) : RecyclerView.ViewHolder(container) {

    init {
        container.setOnClickListener {
            onToggleDay(bindingAdapterPosition)
        }
    }

    fun bind(
        header: NativeTimelineItem.Header,
        isSelectionMode: Boolean,
        selectionState: Int
    ) {
        val context = itemView.context
        val title = header.title
        val displayTitle = when (title) {
            "Today" -> context.getString(R.string.today)
            "Yesterday" -> context.getString(R.string.yesterday)
            else -> title
        }
        textView.text = displayTitle
        textView.setTextColor(colorSchemeProvider().onSurface)
        textView.gravity = Gravity.START
        if (itemView.isClickable != isSelectionMode) {
            itemView.isClickable = isSelectionMode
        }
        val targetVis = if (isSelectionMode) View.VISIBLE else View.GONE
        if (checkView.visibility != targetVis) {
            checkView.visibility = targetVis
        }
        if (isSelectionMode) {
            checkView.state = selectionState
        }
    }
}

/**
 * Media ViewHolder rendering thumbnail image, badges, and smooth selection state.
 */
private class MediaViewHolder(
    private val components: MediaViewComponents,
    private val imageLoader: ImageLoader,
    private val colorSchemeProvider: () -> GridColorScheme,
    private val onItemClick: (Int, androidx.compose.ui.geometry.Rect?, Float) -> Unit,
    private val onItemLongClick: (Int) -> Unit
) : RecyclerView.ViewHolder(components.container) {

    private var currentDisposable: Disposable? = null
    private var loadedUri: Uri? = null
    private var loadedTargetPx: Int = 0
    var boundMediaKey: String? = null
        private set
    private var boundCornerRadiusDp: Float = 0f

    init {
        itemView.setOnClickListener {
            val pos = bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) {
                val rect = if (itemView.width > 0 && itemView.height > 0) {
                    val loc = IntArray(2)
                    itemView.getLocationInWindow(loc)
                    androidx.compose.ui.geometry.Rect(
                        loc[0].toFloat(),
                        loc[1].toFloat(),
                        (loc[0] + itemView.width).toFloat(),
                        (loc[1] + itemView.height).toFloat()
                    )
                } else null
                onItemClick(pos, rect, boundCornerRadiusDp)
            }
        }
        itemView.setOnLongClickListener {
            val pos = bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) {
                itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onItemLongClick(pos)
                true
            } else {
                false
            }
        }
    }

    private var boundStackCount: Int = 1
    private var appliedColors: GridColorScheme? = null
    private var appliedCornerRadiusDp: Float = Float.NaN
    private var appliedSpanCount: Int = -1

    fun bind(
        item: NativeTimelineItem.Media,
        isSelected: Boolean,
        isFavorite: Boolean,
        spanCount: Int,
        thumbnailCornerRadius: Float
    ) {
        boundMediaKey = item.uriString
        boundCornerRadiusDp = thumbnailCornerRadius
        boundStackCount = item.stackCount
        val currentColors = colorSchemeProvider()
        if (appliedColors != currentColors) {
            appliedColors = currentColors
            updateColors()
        }
        if (appliedCornerRadiusDp != thumbnailCornerRadius) {
            applyCornerRadius(thumbnailCornerRadius)
        }
        if (appliedSpanCount != spanCount) {
            updateSpan(spanCount)
        }

        updateSelection(isSelected)
        updateFavorite(isFavorite)
        updateStackBadge(item.stackCount, isSelected)

        if (item.isVideo) {
            components.videoBadgeContainer.visibility = View.VISIBLE
            components.durationText.text = formatDuration(item.durationMs)
            components.mediaTypeBadgeText.visibility = View.GONE
            components.motionPhotoBadge.visibility = View.GONE
        } else {
            components.videoBadgeContainer.visibility = View.GONE
            when (val badge = detectThumbnailMediaBadge(item.id, item.path, isVideo = false)) {
                ThumbnailMediaBadge.MOTION -> {
                    components.mediaTypeBadgeText.visibility = View.GONE
                    components.motionPhotoBadge.visibility = View.VISIBLE
                }
                ThumbnailMediaBadge.RAW, ThumbnailMediaBadge.GIF, ThumbnailMediaBadge.PANO -> {
                    components.motionPhotoBadge.visibility = View.GONE
                    if (spanCount < 7) {
                        components.mediaTypeBadgeText.text = badge.name
                        components.mediaTypeBadgeText.visibility = View.VISIBLE
                    } else {
                        components.mediaTypeBadgeText.visibility = View.GONE
                    }
                }
                null -> {
                    components.mediaTypeBadgeText.visibility = View.GONE
                    components.motionPhotoBadge.visibility = View.GONE
                }
            }
        }

        bindThumbnail(item, spanCount)
    }

    fun updateStackBadge(stackCount: Int, isSelected: Boolean) {
        boundStackCount = stackCount
        if (stackCount > 1 && !isSelected) {
            components.stackBadgeContainer.visibility = View.VISIBLE
            components.stackCountText.text = stackCount.toString()
        } else {
            components.stackBadgeContainer.visibility = View.GONE
        }
    }

    private fun applySelectionBadgeDrawable(colors: GridColorScheme, spanCount: Int) {
        val density = components.container.resources.displayMetrics.density
        val ringWidthPx = (if (spanCount >= 6) 2f * density else 2.5f * density).toInt().coerceAtLeast(2)
        val outerWhite = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        val innerFill = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(colors.primary)
        }
        val layered = android.graphics.drawable.LayerDrawable(arrayOf(outerWhite, innerFill)).apply {
            setLayerInset(1, ringWidthPx, ringWidthPx, ringWidthPx, ringWidthPx)
        }
        components.selectionBadge.background = layered
        components.selectionBadge.elevation = 2f * density
    }

    fun updateColors() {
        val colors = colorSchemeProvider()
        appliedColors = colors
        components.container.setBackgroundColor(colors.surfaceContainer)
        applySelectionBadgeDrawable(colors, appliedSpanCount)
        components.checkIcon.setColorFilter(colors.onPrimary)
    }

    fun updateSelection(isSelected: Boolean) {
        val targetBadgeVis = if (isSelected) View.VISIBLE else View.GONE
        if (components.selectionBadge.visibility != targetBadgeVis) {
            components.selectionBadge.visibility = targetBadgeVis
        }
        val targetScale = if (isSelected) 0.88f else 1.0f
        if (components.container.scaleX != targetScale) {
            components.container.scaleX = targetScale
            components.container.scaleY = targetScale
        }
        val targetStackVis = if (boundStackCount > 1 && !isSelected) View.VISIBLE else View.GONE
        if (components.stackBadgeContainer.visibility != targetStackVis) {
            components.stackBadgeContainer.visibility = targetStackVis
        }
    }

    fun updateFavorite(isFavorite: Boolean) {
        val targetVis = if (isFavorite) View.VISIBLE else View.GONE
        if (components.favoriteBadgeContainer.visibility != targetVis) {
            components.favoriteBadgeContainer.visibility = targetVis
        }
    }

    fun applyCornerRadius(radiusDp: Float) {
        appliedCornerRadiusDp = radiusDp
        val density = components.container.resources.displayMetrics.density
        val radiusPx = radiusDp * density
        if (radiusPx > 0f) {
            components.container.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                }
            }
            components.container.clipToOutline = true
        } else {
            components.container.outlineProvider = null
            components.container.clipToOutline = false
        }
    }

    fun updateSpan(spanCount: Int) {
        appliedSpanCount = spanCount
        applySelectionBadgeDrawable(appliedColors ?: colorSchemeProvider(), spanCount)
        val density = components.container.resources.displayMetrics.density
        val badgeSizePx = when {
            spanCount <= 3 -> (24 * density).toInt()
            spanCount <= 5 -> (20 * density).toInt()
            spanCount == 6 -> (17 * density).toInt()
            else -> (14 * density).toInt()
        }
        val iconSizePx = when {
            spanCount <= 3 -> (14 * density).toInt()
            spanCount <= 5 -> (12 * density).toInt()
            spanCount == 6 -> (10 * density).toInt()
            else -> (8 * density).toInt()
        }
        val badgeMarginPx = when {
            spanCount <= 4 -> (6 * density).toInt()
            spanCount <= 6 -> (4 * density).toInt()
            else -> (2 * density).toInt()
        }

        val lp = components.selectionBadge.layoutParams as? FrameLayout.LayoutParams
        if (lp != null) {
            lp.width = badgeSizePx
            lp.height = badgeSizePx
            lp.setMargins(0, badgeMarginPx, badgeMarginPx, 0)
            components.selectionBadge.layoutParams = lp
        }

        val checkLp = components.checkIcon.layoutParams as? FrameLayout.LayoutParams
        if (checkLp != null) {
            checkLp.width = iconSizePx
            checkLp.height = iconSizePx
            components.checkIcon.layoutParams = checkLp
        }

        if (spanCount >= 7) {
            components.durationText.visibility = View.GONE
            components.videoIcon.visibility = View.VISIBLE
            components.stackCountText.visibility = View.GONE
        } else {
            components.durationText.visibility = View.VISIBLE
            components.stackCountText.visibility = View.VISIBLE
            val fontSize = when {
                spanCount <= 3 -> 10.5f
                spanCount == 4 -> 9.5f
                spanCount == 5 -> 8.5f
                else -> 8f
            }
            components.durationText.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize)
            components.stackCountText.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize)
        }
        val stackLp = components.stackBadgeContainer.layoutParams as? FrameLayout.LayoutParams
        if (stackLp != null) {
            val m = if (spanCount <= 4) (5 * density).toInt() else (3 * density).toInt()
            stackLp.setMargins(0, m, m, 0)
            components.stackBadgeContainer.layoutParams = stackLp
        }
        val stackIconSizePx = when {
            spanCount <= 3 -> (13 * density).toInt()
            spanCount <= 5 -> (11 * density).toInt()
            else -> (9 * density).toInt()
        }
        val stackIconLp = components.stackIcon.layoutParams as? LinearLayout.LayoutParams
        if (stackIconLp != null) {
            stackIconLp.width = stackIconSizePx
            stackIconLp.height = stackIconSizePx
            components.stackIcon.layoutParams = stackIconLp
        }

        // Scale Favorite circle (Bottom-Start) & Motion Photo / Media-Type badges (Bottom-End) with column density
        val favCircleSizePx = when {
            spanCount <= 3 -> (22 * density).toInt()
            spanCount <= 5 -> (18 * density).toInt()
            spanCount == 6 -> (15 * density).toInt()
            else -> (12 * density).toInt()
        }
        val favIconSizePx = when {
            spanCount <= 3 -> (13 * density).toInt()
            spanCount <= 5 -> (11 * density).toInt()
            spanCount == 6 -> (9 * density).toInt()
            else -> (7.5f * density).toInt()
        }
        val favMarginPx = when {
            spanCount <= 3 -> (6 * density).toInt()
            spanCount <= 5 -> (4 * density).toInt()
            else -> (2 * density).toInt()
        }
        (components.favoriteBadgeContainer.layoutParams as? FrameLayout.LayoutParams)?.let { favLp ->
            favLp.width = favCircleSizePx
            favLp.height = favCircleSizePx
            favLp.setMargins(favMarginPx, 0, 0, favMarginPx)
            components.favoriteBadgeContainer.layoutParams = favLp
        }
        (components.favoriteBadgeView.layoutParams as? FrameLayout.LayoutParams)?.let { favIconLp ->
            favIconLp.width = favIconSizePx
            favIconLp.height = favIconSizePx
            components.favoriteBadgeView.layoutParams = favIconLp
        }

        val motionCirclePx = when {
            spanCount <= 3 -> (20 * density).toInt()
            spanCount <= 5 -> (17 * density).toInt()
            else -> (13 * density).toInt()
        }
        val motionIconPx = when {
            spanCount <= 3 -> (13 * density).toInt()
            spanCount <= 5 -> (11 * density).toInt()
            else -> (8.5f * density).toInt()
        }
        (components.motionPhotoBadge.layoutParams as? FrameLayout.LayoutParams)?.let { mLp ->
            mLp.width = motionCirclePx
            mLp.height = motionCirclePx
            mLp.setMargins(0, 0, favMarginPx, favMarginPx)
            components.motionPhotoBadge.layoutParams = mLp
        }
        (components.motionPhotoIcon.layoutParams as? FrameLayout.LayoutParams)?.let { mIconLp ->
            mIconLp.width = motionIconPx
            mIconLp.height = motionIconPx
            components.motionPhotoIcon.layoutParams = mIconLp
        }

        val typeFontSp = when {
            spanCount <= 3 -> 9f
            spanCount == 4 -> 8f
            spanCount == 5 -> 7.5f
            else -> 6.5f
        }
        components.mediaTypeBadgeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, typeFontSp)
        (components.mediaTypeBadgeText.layoutParams as? FrameLayout.LayoutParams)?.let { tLp ->
            tLp.setMargins(0, 0, favMarginPx, favMarginPx)
            components.mediaTypeBadgeText.layoutParams = tLp
        }
    }

    fun bindThumbnail(item: NativeTimelineItem.Media, spanCount: Int) {
        val targetPx = thumbnailTargetPx(spanCount)
        val cacheKey = thumbnailMemoryKey(item.id, targetPx, item.dateModified)
        val isSameItem = loadedUri == item.uri

        if (isSameItem && loadedTargetPx >= targetPx && components.thumbnailView.drawable != null) {
            return
        }

        // Fast-path 1: Instant synchronous RAM cache hit (0ms latency, zero IPC, zero blanking)
        val memKey = coil3.memory.MemoryCache.Key(cacheKey)
        val cached = imageLoader.memoryCache?.get(memKey)
        if (cached != null) {
            currentDisposable?.dispose()
            currentDisposable = null
            loadedUri = item.uri
            loadedTargetPx = targetPx
            val bitmap = (cached.image as? coil3.BitmapImage)?.bitmap
            if (bitmap != null) {
                components.thumbnailView.setImageBitmap(bitmap)
            } else {
                components.thumbnailView.setImageDrawable(cached.image.asDrawable(itemView.context.resources))
            }
            return
        }

        // Fast-path 2: Rapid continuous streaming background load.
        // Keep the existing drawable visible while upgrading resolution on zoom-in to avoid flicker.
        currentDisposable?.dispose()
        loadedUri = item.uri
        if (!isSameItem) {
            loadedTargetPx = 0
            components.thumbnailView.setImageDrawable(null)
        }

        val loadUri = if (item.uri != Uri.EMPTY) item.uri else Uri.parse("file://${item.path}")
        val req = ImageRequest.Builder(itemView.context)
            .data(loadUri)
            .size(targetPx, targetPx)
            .precision(Precision.INEXACT)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .target(
                onSuccess = { image ->
                    loadedTargetPx = targetPx
                    val bitmap = (image as? coil3.BitmapImage)?.bitmap
                    if (bitmap != null) {
                        components.thumbnailView.setImageBitmap(bitmap)
                    } else {
                        components.thumbnailView.setImageDrawable(image.asDrawable(itemView.context.resources))
                    }
                },
                onError = {
                    if (!isSameItem) {
                        loadedTargetPx = 0
                        components.thumbnailView.setImageDrawable(null)
                    }
                }
            )
            .build()

        currentDisposable = imageLoader.enqueue(req)
    }

    fun unbind() {
        currentDisposable?.dispose()
        currentDisposable = null
        loadedUri = null
        loadedTargetPx = 0
        components.thumbnailView.setImageDrawable(null)
    }
}

/**
 * Custom [FrameLayout] enforcing exact 1:1 square aspect ratio for media cells.
 */
internal class SquareFrameLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, widthMeasureSpec)
    }
}

private data class MediaViewComponents(
    val container: SquareFrameLayout,
    val thumbnailView: ImageView,
    val selectionBadge: FrameLayout,
    val checkIcon: ImageView,
    val videoBadgeContainer: LinearLayout,
    val videoIcon: ImageView,
    val durationText: TextView,
    val favoriteBadgeContainer: FrameLayout,
    val favoriteBadgeView: ImageView,
    val mediaTypeBadgeText: TextView,
    val motionPhotoBadge: FrameLayout,
    val motionPhotoIcon: ImageView,
    val stackBadgeContainer: LinearLayout,
    val stackIcon: ImageView,
    val stackCountText: TextView
)

private fun createMediaViewComponents(context: Context): MediaViewComponents {
    val density = context.resources.displayMetrics.density

    val container = SquareFrameLayout(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    val thumbnailView = ImageView(context).apply {
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        scaleType = ImageView.ScaleType.CENTER_CROP
    }
    container.addView(thumbnailView)

    // Selection Badge (Top-End)
    val selectionBadge = FrameLayout(context).apply {
        val size = (24 * density).toInt()
        val margin = (6 * density).toInt()
        layoutParams = FrameLayout.LayoutParams(size, size).apply {
            gravity = Gravity.TOP or Gravity.END
            setMargins(0, margin, margin, 0)
        }
        visibility = View.GONE
    }
    val checkIcon = ImageView(context).apply {
        val iconSize = (14 * density).toInt()
        layoutParams = FrameLayout.LayoutParams(iconSize, iconSize).apply {
            gravity = Gravity.CENTER
        }
        setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_ms_check))
    }
    selectionBadge.addView(checkIcon)
    container.addView(selectionBadge)

    // Video Badge (Bottom-End)
    val videoBadgeContainer = LinearLayout(context).apply {
        val margin = (4 * density).toInt()
        val padH = (4 * density).toInt()
        val padV = (2 * density).toInt()
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            setMargins(0, 0, margin, margin)
        }
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(padH, padV, padH, padV)
        visibility = View.GONE
    }
    val videoIcon = ImageView(context).apply {
        val iconSize = (12 * density).toInt()
        layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
        setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_ms_videocam))
        setColorFilter(Color.WHITE)
    }
    videoBadgeContainer.addView(videoIcon)

    val durationText = TextView(context).apply {
        val marginStart = (3 * density).toInt()
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(marginStart, 0, 0, 0)
        }
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setTextColor(Color.WHITE)
        setShadowLayer(4f, 0f, 1f, 0xCC000000.toInt())
    }
    videoBadgeContainer.addView(durationText)
    container.addView(videoBadgeContainer)

    // Favorite Badge (Bottom-Start) inside subtle translucent contrast circle (unified with PhotonGrid)
    val favoriteBadgeContainer = FrameLayout(context).apply {
        val size = (20 * density).toInt()
        val margin = (4 * density).toInt()
        layoutParams = FrameLayout.LayoutParams(size, size).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            setMargins(margin, 0, 0, margin)
        }
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x61000000)
        }
        visibility = View.GONE
    }
    val favoriteBadgeView = ImageView(context).apply {
        val size = (12 * density).toInt()
        layoutParams = FrameLayout.LayoutParams(size, size).apply {
            gravity = Gravity.CENTER
        }
        setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_ms_favorite_filled))
        setColorFilter(0xFFE53935.toInt())
    }
    favoriteBadgeContainer.addView(favoriteBadgeView)
    container.addView(favoriteBadgeContainer)

    // Media Type Text Badge (Bottom-End): RAW / GIF / PANO
    val mediaTypeBadgeText = TextView(context).apply {
        val margin = (4 * density).toInt()
        val padH = (4 * density).toInt()
        val padV = (1.5f * density).toInt()
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            setMargins(0, 0, margin, margin)
        }
        setPadding(padH, padV, padH, padV)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setTextColor(Color.WHITE)
        includeFontPadding = false
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 4f * density
            setColor(0xB00F0F14.toInt())
        }
        visibility = View.GONE
    }
    container.addView(mediaTypeBadgeText)

    // Motion Photo Icon Badge (Bottom-End)
    val motionPhotoBadge = FrameLayout(context).apply {
        val size = (18 * density).toInt()
        val margin = (4 * density).toInt()
        layoutParams = FrameLayout.LayoutParams(size, size).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            setMargins(0, 0, margin, margin)
        }
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x7A0F0F14)
        }
        visibility = View.GONE
    }
    val motionPhotoIcon = ImageView(context).apply {
        val iconSize = (11 * density).toInt()
        layoutParams = FrameLayout.LayoutParams(iconSize, iconSize).apply {
            gravity = Gravity.CENTER
        }
        setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_ms_motion_photos_on))
        setColorFilter(Color.WHITE)
    }
    motionPhotoBadge.addView(motionPhotoIcon)
    container.addView(motionPhotoBadge)

    // Photo Stack Burst Badge (Top-End) using Material Symbols burst_mode
    val stackBadgeContainer = LinearLayout(context).apply {
        val margin = (5 * density).toInt()
        val padH = (5 * density).toInt()
        val padV = (2.5f * density).toInt()
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            setMargins(0, margin, margin, 0)
        }
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(padH, padV, padH, padV)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f * density
            setColor(0xBC0F0F14.toInt())
        }
        visibility = View.GONE
    }
    val stackIcon = ImageView(context).apply {
        val iconSize = (12 * density).toInt()
        layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
        setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_ms_burst_mode))
        setColorFilter(Color.WHITE)
    }
    stackBadgeContainer.addView(stackIcon)

    val stackCountText = TextView(context).apply {
        val marginStart = (3 * density).toInt()
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(marginStart, 0, 0, 0)
        }
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setTextColor(Color.WHITE)
        includeFontPadding = false
    }
    stackBadgeContainer.addView(stackCountText)
    container.addView(stackBadgeContainer)

    return MediaViewComponents(
        container = container,
        thumbnailView = thumbnailView,
        selectionBadge = selectionBadge,
        checkIcon = checkIcon,
        videoBadgeContainer = videoBadgeContainer,
        videoIcon = videoIcon,
        durationText = durationText,
        favoriteBadgeContainer = favoriteBadgeContainer,
        favoriteBadgeView = favoriteBadgeView,
        mediaTypeBadgeText = mediaTypeBadgeText,
        motionPhotoBadge = motionPhotoBadge,
        motionPhotoIcon = motionPhotoIcon,
        stackBadgeContainer = stackBadgeContainer,
        stackIcon = stackIcon,
        stackCountText = stackCountText
    )
}

/**
 * Hairline item decoration for mathematically uniform grid spacing.
 */
private class GridSpacingItemDecoration(
    private val spacingPx: Int,
    private val spanCountProvider: () -> Int
) : RecyclerView.ItemDecoration() {
    override fun getItemOffsets(
        outRect: Rect,
        view: View,
        parent: RecyclerView,
        state: RecyclerView.State
    ) {
        val position = parent.getChildAdapterPosition(view)
        if (position == RecyclerView.NO_POSITION) return

        val adapter = parent.adapter ?: return
        val viewType = adapter.getItemViewType(position)
        if (viewType == VIEW_TYPE_HEADER || viewType == VIEW_TYPE_COMPOSE_HEADER) {
            outRect.set(0, 0, 0, 0)
            return
        }

        val spanCount = spanCountProvider().coerceAtLeast(1)
        val lp = view.layoutParams as? GridLayoutManager.LayoutParams
        if (lp != null) {
            val spanIndex = lp.spanIndex
            outRect.left = spanIndex * spacingPx / spanCount
            outRect.right = spacingPx - (spanIndex + 1) * spacingPx / spanCount
            outRect.top = spacingPx
            outRect.bottom = 0
        } else {
            outRect.set(0, spacingPx, 0, 0)
        }
    }
}

/**
 * Fluid, touch-driven drag-to-select controller for [NativePhotonGrid].
 *
 * Implements 120 FPS continuous multi-item selection with edge auto-scrolling
 * and tactile haptic ticks across item boundaries.
 */
private class NativeGridDragSelectHelper(
    private val selectedUrisProvider: () -> Set<String>,
    private val onStartDragSelection: (String, Boolean) -> Unit,
    private val onUpdateDragSelection: (Set<String>) -> Unit,
    private val onEndDragSelection: () -> Unit,
    private val density: Float
) : RecyclerView.OnItemTouchListener {

    private var recyclerView: RecyclerView? = null
    private var adapter: NativePhotonAdapter? = null

    var isDragSelecting = false
        private set

    private var dragStartIndex = RecyclerView.NO_POSITION
    private var lastActiveIndex = RecyclerView.NO_POSITION
    private var isSelectingMode = true

    // Auto-scroll configuration
    private val autoScrollThresholdPx = 70f * density
    private val maxScrollSpeedPx = 28f * density
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var autoScrollActive = false

    private val autoScrollRunnable = object : Runnable {
        override fun run() {
            val rv = recyclerView ?: return
            if (!isDragSelecting) {
                autoScrollActive = false
                return
            }

            val rvHeight = rv.height.toFloat()
            if (rvHeight <= 0f) {
                autoScrollActive = false
                return
            }

            val topPad = rv.paddingTop.toFloat()
            val bottomPad = rv.paddingBottom.toFloat()

            val scrollDelta = when {
                lastTouchY < topPad + autoScrollThresholdPx -> {
                    val factor = ((topPad + autoScrollThresholdPx - lastTouchY) / autoScrollThresholdPx).coerceIn(0f, 1f)
                    -(maxScrollSpeedPx * factor).toInt().coerceAtLeast(1)
                }
                lastTouchY > (rvHeight - bottomPad - autoScrollThresholdPx) -> {
                    val factor = ((lastTouchY - (rvHeight - bottomPad - autoScrollThresholdPx)) / autoScrollThresholdPx).coerceIn(0f, 1f)
                    (maxScrollSpeedPx * factor).toInt().coerceAtLeast(1)
                }
                else -> 0
            }

            if (scrollDelta != 0) {
                rv.scrollBy(0, scrollDelta)
                updateSelectionAtPoint(lastTouchX, lastTouchY)
                rv.postOnAnimation(this)
            } else {
                autoScrollActive = false
            }
        }
    }

    fun attach(rv: RecyclerView, ad: NativePhotonAdapter) {
        this.recyclerView = rv
        this.adapter = ad
    }

    fun detach() {
        finishDragSelect()
        this.recyclerView = null
        this.adapter = null
    }

    fun startDragSelect(position: Int) {
        val rv = recyclerView ?: return
        val ad = adapter ?: return
        if (position < 0 || position >= ad.itemCount) return
        val item = ad.getItem(position) as? NativeTimelineItem.Media ?: return

        isDragSelecting = true
        dragStartIndex = position
        lastActiveIndex = position

        val currentlySelected = selectedUrisProvider().contains(item.uriString)
        isSelectingMode = !currentlySelected

        rv.parent?.requestDisallowInterceptTouchEvent(true)
        rv.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)

        onStartDragSelection(item.uriString, isSelectingMode)
    }

    private fun updateSelectionAtPoint(rawX: Float, rawY: Float) {
        val rv = recyclerView ?: return
        val ad = adapter ?: return
        if (!isDragSelecting || dragStartIndex == RecyclerView.NO_POSITION) return

        val clampedX = rawX.coerceIn(
            rv.paddingLeft.toFloat() + 2f,
            (rv.width - rv.paddingRight).toFloat().coerceAtLeast(rv.paddingLeft + 4f) - 2f
        )
        val clampedY = rawY.coerceIn(
            rv.paddingTop.toFloat() + 2f,
            (rv.height - rv.paddingBottom).toFloat().coerceAtLeast(rv.paddingTop + 4f) - 2f
        )

        val child = rv.findChildViewUnder(clampedX, clampedY) ?: return
        val pos = rv.getChildAdapterPosition(child)
        if (pos == RecyclerView.NO_POSITION || pos < 0 || pos >= ad.itemCount) return
        if (pos == lastActiveIndex) return

        lastActiveIndex = pos
        val start = minOf(dragStartIndex, pos)
        val end = maxOf(dragStartIndex, pos)

        val uris = mutableSetOf<String>()
        for (i in start..end) {
            val it = ad.getItem(i)
            if (it is NativeTimelineItem.Media) {
                uris.add(it.uriString)
            }
        }

        if (uris.isNotEmpty()) {
            rv.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onUpdateDragSelection(uris)
        }
    }

    private fun checkStartAutoScroll() {
        val rv = recyclerView ?: return
        val rvHeight = rv.height.toFloat()
        if (rvHeight <= 0f) return

        val topPad = rv.paddingTop.toFloat()
        val bottomPad = rv.paddingBottom.toFloat()

        val needsScroll = lastTouchY < topPad + autoScrollThresholdPx ||
                lastTouchY > (rvHeight - bottomPad - autoScrollThresholdPx)

        if (needsScroll && !autoScrollActive) {
            autoScrollActive = true
            rv.postOnAnimation(autoScrollRunnable)
        }
    }

    override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
        if (!isDragSelecting) return false

        if (e.pointerCount > 1) {
            finishDragSelect()
            return false
        }

        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                lastTouchX = e.x
                lastTouchY = e.y
                updateSelectionAtPoint(e.x, e.y)
                checkStartAutoScroll()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                finishDragSelect()
                return true
            }
        }
        return true
    }

    override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
        if (!isDragSelecting) return

        if (e.pointerCount > 1) {
            finishDragSelect()
            return
        }

        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                lastTouchX = e.x
                lastTouchY = e.y
                updateSelectionAtPoint(e.x, e.y)
                checkStartAutoScroll()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                finishDragSelect()
            }
        }
    }

    override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (disallowIntercept && isDragSelecting) {
            recyclerView?.parent?.requestDisallowInterceptTouchEvent(true)
        }
    }

    fun finishDragSelect() {
        if (!isDragSelecting) return
        isDragSelecting = false
        autoScrollActive = false
        recyclerView?.removeCallbacks(autoScrollRunnable)
        dragStartIndex = RecyclerView.NO_POSITION
        lastActiveIndex = RecyclerView.NO_POSITION
        recyclerView?.parent?.requestDisallowInterceptTouchEvent(false)
        onEndDragSelection()
    }
}
