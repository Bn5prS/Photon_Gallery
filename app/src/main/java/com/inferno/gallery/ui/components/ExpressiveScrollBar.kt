package com.inferno.gallery.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inferno.gallery.ui.theme.ShapeFull
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive

private val FastScrollThumbEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

internal fun calculateScrollProgress(
    gridState: LazyGridState?,
    listState: LazyListState?,
    totalItemsCount: Int?
): Float {
    if (gridState != null) {
        val layoutInfo = gridState.layoutInfo
        val totalItems = maxOf(totalItemsCount ?: layoutInfo.totalItemsCount, layoutInfo.totalItemsCount)
        if (totalItems <= 1) return 0f
        if (!gridState.canScrollBackward) return 0f
        if (!gridState.canScrollForward) return 1f

        val visibleItems = layoutInfo.visibleItemsInfo
        if (visibleItems.isEmpty()) return 0f

        val topItem = visibleItems.first()
        val rowHeight = topItem.size.height.toFloat().coerceAtLeast(1f)
        val scrollOffset = gridState.firstVisibleItemScrollOffset.toFloat()
        val fraction = (scrollOffset / rowHeight).coerceIn(0f, 1f)

        val topRow = topItem.row
        var itemsInTopRow = 0
        for (i in visibleItems.indices) {
            if (visibleItems[i].row == topRow) {
                itemsInTopRow++
            } else {
                break
            }
        }
        if (itemsInTopRow <= 0) itemsInTopRow = 1
        val continuousItem = topItem.index.toFloat() + (fraction * itemsInTopRow.toFloat())
        val maxScrollable = (totalItems - visibleItems.size).coerceAtLeast(1).toFloat()
        return (continuousItem / maxScrollable).coerceIn(0f, 1f)
    } else if (listState != null) {
        val layoutInfo = listState.layoutInfo
        val totalItems = maxOf(totalItemsCount ?: layoutInfo.totalItemsCount, layoutInfo.totalItemsCount)
        if (totalItems <= 1) return 0f
        if (!listState.canScrollBackward) return 0f
        if (!listState.canScrollForward) return 1f

        val visibleItems = layoutInfo.visibleItemsInfo
        if (visibleItems.isEmpty()) return 0f

        val topItem = visibleItems.first()
        val itemHeight = topItem.size.toFloat().coerceAtLeast(1f)
        val fraction = (listState.firstVisibleItemScrollOffset.toFloat() / itemHeight).coerceIn(0f, 1f)

        val continuousItem = topItem.index.toFloat() + fraction
        val maxScrollable = (totalItems - visibleItems.size).coerceAtLeast(1).toFloat()
        return (continuousItem / maxScrollable).coerceIn(0f, 1f)
    }
    return 0f
}

/**
 * Compose fast scrollbar matching the main timeline [NativeFastScroller] handle:
 * - Flush right-edge half-pill (`12dp -> 14dp` left corners, `0dp` right corners)
 * - `22dp x 50dp` at rest -> `30dp x 54dp` while dragging (`180ms` cubic-bezier)
 * - `surfaceContainerHighest` @ 95% alpha with `primary` bold `unfold_more` chevrons at rest,
 *   blending smoothly to solid `primary` with `onPrimary` chevrons while dragging
 * - `5dp` native RenderThread elevation shadow + optional floating M3 pill label bubble
 */
@Composable
fun ExpressiveScrollBar(
    modifier: Modifier = Modifier,
    listState: LazyListState? = null,
    gridState: LazyGridState? = null,
    rowStartIndices: IntArray? = null,
    totalRowsCount: Int? = null,
    totalItemsCount: Int? = null,
    labelProvider: ((index: Int) -> String?)? = null,
    onFastScrollStateChanged: ((Boolean) -> Unit)? = null,
    minHeight: Dp = 50.dp,
    thickness: Dp = 22.dp,
    indicatorExpandedWidth: Dp = 30.dp,
    indicatorExpandedWidthBoost: Dp = 0.dp,
    indicatorRightCornerRadius: Dp = 0.dp,
    paddingEnd: Dp = 0.dp,
    trackGap: Dp = 0.dp
) {
    val canScroll by remember(listState, gridState) {
        derivedStateOf {
            (listState?.canScrollForward == true || listState?.canScrollBackward == true ||
                gridState?.canScrollForward == true || gridState?.canScrollBackward == true)
        }
    }

    val currentLabelProvider by rememberUpdatedState(labelProvider)
    val currentOnFastScrollStateChanged by rememberUpdatedState(onFastScrollStateChanged)

    // Matches NativeFastScroller hit zone: 30dp expanded thumb + 14dp inward touch buffer
    val touchStripWidth = 44.dp + paddingEnd
    var trackHeightPx by remember { mutableFloatStateOf(0f) }

    var isPressed by remember(listState, gridState) { mutableStateOf(false) }
    var isDragging by remember(listState, gridState) { mutableStateOf(false) }
    val isInteracting = isPressed || isDragging

    var dragProgress by remember(listState, gridState) { mutableFloatStateOf(-1f) }
    var pendingScrollIndex by remember(listState, gridState) { mutableIntStateOf(-1) }
    var activeBubbleLabel by remember(listState, gridState) { mutableStateOf<String?>(null) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val surfaceContainerHighestColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val haptic = LocalHapticFeedback.current

    // Auto-hide visibility matching NativeFastScroller (1200ms inactivity timeout)
    var isScrollbarVisible by remember(listState, gridState) { mutableStateOf(false) }

    LaunchedEffect(listState, gridState, isInteracting) {
        snapshotFlow {
            (listState?.isScrollInProgress == true || gridState?.isScrollInProgress == true) || isInteracting
        }
            .distinctUntilChanged()
            .collect { active ->
                if (active) {
                    isScrollbarVisible = true
                } else {
                    kotlinx.coroutines.delay(1200L)
                    isScrollbarVisible = false
                }
            }
    }

    DisposableEffect(Unit) {
        onDispose {
            com.inferno.gallery.data.ThumbnailScrollThrottle.isFastScrolling = false
            currentOnFastScrollStateChanged?.invoke(false)
        }
    }

    val shouldShowHandle = isScrollbarVisible && (canScroll || isInteracting)
    val scrollbarAlpha by animateFloatAsState(
        targetValue = if (shouldShowHandle) 1f else 0f,
        animationSpec = tween(durationMillis = if (shouldShowHandle) 150 else 300),
        label = "ScrollbarAlpha"
    )

    // Matches NativeFastScroller.ThumbView: 180ms PathInterpolator(0.22f, 1f, 0.36f, 1f)
    val interactionProgress by animateFloatAsState(
        targetValue = if (isInteracting) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastScrollThumbEasing),
        label = "ScrollBarInteraction"
    )

    val showBubble = isDragging && !activeBubbleLabel.isNullOrBlank()
    val bubbleAlpha by animateFloatAsState(
        targetValue = if (showBubble) 1f else 0f,
        animationSpec = tween(durationMillis = if (showBubble) 120 else 150),
        label = "ScrollBarBubbleAlpha"
    )

    // Throttled scroll dispatcher (prevents main-thread choking & Coil queue flooding)
    val hostView = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(isDragging) {
        com.inferno.gallery.ui.utils.RefreshRateBoost.setScrolling(hostView, isDragging)
        if (!isDragging) {
            com.inferno.gallery.data.ThumbnailScrollThrottle.isFastScrolling = false
            currentOnFastScrollStateChanged?.invoke(false)
            return@LaunchedEffect
        }
        com.inferno.gallery.data.ThumbnailScrollThrottle.isFastScrolling = true
        currentOnFastScrollStateChanged?.invoke(true)
        var lastScrolledIndex = -1
        while (isDragging) {
            val target = pendingScrollIndex
            if (target >= 0 && target != lastScrolledIndex) {
                lastScrolledIndex = target
                try {
                    gridState?.scrollToItem(target)
                    listState?.scrollToItem(target)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException && !isActive) throw e
                }
            }
            kotlinx.coroutines.delay(16L)
        }
        val finalTarget = pendingScrollIndex
        if (finalTarget >= 0 && finalTarget != lastScrolledIndex) {
            try {
                gridState?.scrollToItem(finalTarget)
                listState?.scrollToItem(finalTarget)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException && !isActive) throw e
            }
        }
    }

    val currentThumbWidth = (22f + 8f * interactionProgress).dp
    val currentThumbHeight = (50f + 4f * interactionProgress).dp
    val leftCornerRadius = (12f + 2f * interactionProgress).dp
    val thumbShape = RoundedCornerShape(
        topStart = leftCornerRadius,
        bottomStart = leftCornerRadius,
        topEnd = indicatorRightCornerRadius,
        bottomEnd = indicatorRightCornerRadius
    )
    val chevronPath = remember { Path() }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(touchStripWidth)
            .onSizeChanged { size ->
                trackHeightPx = size.height.toFloat()
            }
            .pointerInput(listState, gridState, totalItemsCount) {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial
                    )

                    val trackHeight = size.height.toFloat()
                    val currentHandleHeightPx = (50f + 4f * interactionProgress).dp.toPx()
                    val currentScrollableHeight = (trackHeight - currentHandleHeightPx).coerceAtLeast(1f)

                    val currentProgress = if (isDragging && dragProgress >= 0f) {
                        dragProgress
                    } else {
                        calculateScrollProgress(gridState, listState, totalItemsCount)
                    }
                    val handleY = currentProgress * currentScrollableHeight
                    val touchBuffer = 16.dp.toPx()

                    val isTouchOnHandle = down.position.y >= (handleY - touchBuffer) &&
                        down.position.y <= (handleY + currentHandleHeightPx + touchBuffer)

                    // Strictly require touching the visible thumb handle to engage scrubbing.
                    if (!isScrollbarVisible || !isTouchOnHandle) {
                        return@awaitEachGesture
                    }

                    // Watch Initial pass so LazyGrid cannot steal a vertical drag from the
                    // scrollbar, while pure taps pass through untouched.
                    val pointerId = down.id
                    val touchSlop = viewConfiguration.touchSlop
                    var dragStartChange: androidx.compose.ui.input.pointer.PointerInputChange? = null
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) return@awaitEachGesture
                        val dy = kotlin.math.abs(change.position.y - down.position.y)
                        val dx = kotlin.math.abs(change.position.x - down.position.x)
                        if (dy > touchSlop && dy >= dx) {
                            dragStartChange = change
                            break
                        } else if (dx > touchSlop) {
                            return@awaitEachGesture
                        }
                    }
                    val startChange = dragStartChange ?: return@awaitEachGesture
                    startChange.consume()
                    val grabOffset = (down.position.y - handleY).coerceIn(0f, currentHandleHeightPx)

                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    isPressed = true
                    isDragging = true
                    var lastEmittedLabel: String? = null

                    fun updateTouch(touchY: Float) {
                        val activeTrackHeight = size.height.toFloat()
                        val activeHandleHeight = 54.dp.toPx()
                        val activeScrollable = (activeTrackHeight - activeHandleHeight).coerceAtLeast(1f)

                        val targetHandleTop = touchY - grabOffset
                        val newProgress = (targetHandleTop / activeScrollable).coerceIn(0f, 1f)
                        dragProgress = newProgress

                        val visibleCount = gridState?.layoutInfo?.visibleItemsInfo?.size
                            ?: listState?.layoutInfo?.visibleItemsInfo?.size
                            ?: 1
                        val total = maxOf(
                            totalItemsCount ?: 0,
                            gridState?.layoutInfo?.totalItemsCount ?: listState?.layoutInfo?.totalItemsCount ?: 0
                        )

                        if (total <= 0) {
                            pendingScrollIndex = 0
                            activeBubbleLabel = null
                            return
                        }

                        val maxIndex = (total - 1).coerceAtLeast(0)
                        val maxScrollable = (total - visibleCount).coerceAtLeast(1)
                        val rawIndex = (newProgress * maxScrollable).toInt().coerceIn(0, maxIndex)
                        pendingScrollIndex = rawIndex

                        val resolvedLabel = currentLabelProvider?.invoke(rawIndex)
                        activeBubbleLabel = resolvedLabel
                        if (!resolvedLabel.isNullOrBlank() && resolvedLabel != lastEmittedLabel) {
                            if (lastEmittedLabel != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            lastEmittedLabel = resolvedLabel
                        }
                    }

                    updateTouch(startChange.position.y)

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) break
                            change.consume()
                            updateTouch(change.position.y)
                        }
                    } finally {
                        isPressed = false
                        isDragging = false
                        dragProgress = -1f
                        pendingScrollIndex = -1
                        activeBubbleLabel = null
                    }
                }
            }
    ) {
        // 1. Floating M3 Pill Bubble (identical styling to NativeFastScroller.bubbleView)
        val bubbleText = activeBubbleLabel
        if (bubbleAlpha > 0.001f && !bubbleText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .wrapContentWidth(align = Alignment.End, unbounded = true)
                    .widthIn(max = 180.dp)
                    .graphicsLayer {
                        val progress = if (isDragging && dragProgress >= 0f) {
                            dragProgress
                        } else {
                            calculateScrollProgress(gridState, listState, totalItemsCount)
                        }
                        val thumbHeightPx = currentThumbHeight.toPx()
                        val scrollableH = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
                        val handleY = (progress * scrollableH).coerceIn(0f, scrollableH)
                        val desiredY = handleY + (thumbHeightPx - size.height) / 2f
                        val maxBubbleY = (trackHeightPx - size.height).coerceAtLeast(0f)

                        translationX = -(30.dp.toPx() + 12.dp.toPx() + paddingEnd.toPx())
                        translationY = desiredY.coerceIn(0f, maxBubbleY)
                        alpha = bubbleAlpha
                        shadowElevation = 5.dp.toPx() * bubbleAlpha
                        shape = ShapeFull
                        clip = true
                    }
                    .background(surfaceContainerHighestColor)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = bubbleText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    ),
                    color = onSurfaceColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 2. Flush Right-Edge M3 Expressive Thumb Handle (1:1 visual parity with NativeFastScroller.ThumbView)
        if (scrollbarAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = paddingEnd)
                    .size(width = currentThumbWidth, height = currentThumbHeight)
                    .graphicsLayer {
                        val progress = if (isDragging && dragProgress >= 0f) {
                            dragProgress
                        } else {
                            calculateScrollProgress(gridState, listState, totalItemsCount)
                        }
                        val scrollableH = (trackHeightPx - size.height).coerceAtLeast(1f)
                        val handleY = (progress * scrollableH).coerceIn(0f, scrollableH)

                        translationY = handleY
                        alpha = scrollbarAlpha
                        shadowElevation = 5.dp.toPx() * scrollbarAlpha
                        shape = thumbShape
                        clip = true
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Borderless M3 tonal surface at rest (95% alpha) -> 100% solid primary on drag
                    val pillColor = lerp(
                        surfaceContainerHighestColor.copy(alpha = 0.95f),
                        primaryColor,
                        interactionProgress
                    )
                    val chevronColor = lerp(
                        primaryColor,
                        onPrimaryColor,
                        interactionProgress
                    )

                    drawRect(color = pillColor)

                    // Bold Material Symbols Rounded `unfold_more` chevrons (optically centered)
                    val centerX = size.width * 0.54f
                    val centerY = size.height / 2f
                    val halfW = (3.9f + 0.5f * interactionProgress).dp.toPx()
                    val chevH = (3.6f + 0.4f * interactionProgress).dp.toPx()
                    val gap = (4.2f + 0.6f * interactionProgress).dp.toPx()

                    chevronPath.reset()
                    // Upper rounded chevron
                    chevronPath.moveTo(centerX - halfW, centerY - gap)
                    chevronPath.lineTo(centerX, centerY - gap - chevH)
                    chevronPath.lineTo(centerX + halfW, centerY - gap)
                    // Lower rounded chevron
                    chevronPath.moveTo(centerX - halfW, centerY + gap)
                    chevronPath.lineTo(centerX, centerY + gap + chevH)
                    chevronPath.lineTo(centerX + halfW, centerY + gap)

                    drawPath(
                        path = chevronPath,
                        color = chevronColor,
                        style = Stroke(
                            width = 2.35.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }
}
