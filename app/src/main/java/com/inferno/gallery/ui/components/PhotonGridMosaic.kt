package com.inferno.gallery.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import com.inferno.gallery.ui.GalleryItem
import com.inferno.gallery.ui.GalleryListItem
import com.inferno.gallery.ui.GalleryViewModel
import com.inferno.gallery.ui.endDragSelection
import com.inferno.gallery.ui.startDragSelection
import com.inferno.gallery.ui.updateDragSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal fun Modifier.smoothGridPinchZoom(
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

internal class GridPinchScaleState(
    private val scaleAnim: Animatable<Float, AnimationVector1D>,
    private val scope: CoroutineScope,
    private val minScale: Float,
    private val maxScale: Float
) {
    var isPinching by mutableStateOf(false)
        internal set

    val scale: Float get() = scaleAnim.value

    fun onPinchScaleChange(rawScale: Float) {
        isPinching = true
        scope.launch {
            scaleAnim.snapTo(rawScale.coerceIn(minScale, maxScale))
        }
    }

    fun onPinchEnd() {
        scope.launch {
            try {
                scaleAnim.animateTo(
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
}

@Composable
internal fun rememberGridPinchScaleState(
    minScale: Float = 0.75f,
    maxScale: Float = 1.30f
): GridPinchScaleState {
    val scaleAnim = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    return remember(scaleAnim, scope, minScale, maxScale) {
        GridPinchScaleState(
            scaleAnim = scaleAnim,
            scope = scope,
            minScale = minScale,
            maxScale = maxScale
        )
    }
}

/**
 * Shared accumulated-scale pinch-to-zoom column count modifier used by Albums and People grids.
 */
internal fun Modifier.gridColumnPinchZoom(
    gridCellsCount: Int,
    minCols: Int,
    maxCols: Int,
    enabled: Boolean,
    haptic: HapticFeedback,
    onGridCountChange: (Int) -> Unit,
    onPinchScaleChange: (scale: Float) -> Unit,
    onPinchEnd: () -> Unit,
    requireTouchSlop: Boolean = true
): Modifier = composed {
    val currentGridCount by rememberUpdatedState(gridCellsCount)
    val currentOnGridCountChange by rememberUpdatedState(onGridCountChange)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnPinchScaleChange by rememberUpdatedState(onPinchScaleChange)
    val currentOnPinchEnd by rememberUpdatedState(onPinchEnd)

    Modifier.pointerInput(Unit) {
        val touchSlop = viewConfiguration.touchSlop

        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!currentEnabled) return@awaitEachGesture

            var initialDistance = -1f
            var pinchActive = false
            var pinchEverActivated = false
            var accumulatedScale = 1.0f
            var lastChangeTime = 0L

            try {
                do {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val changes = event.changes
                    if (changes.size < 2 && !pinchEverActivated) continue

                    val pressedChanges = changes.filter { it.pressed }
                    if (pressedChanges.size >= 2) {
                        val p1 = pressedChanges[0]
                        val p2 = pressedChanges[1]
                        val currDist = kotlin.math.hypot(p1.position.x - p2.position.x, p1.position.y - p2.position.y)

                        if (!pinchActive) {
                            if (!requireTouchSlop) {
                                pinchActive = true
                                pinchEverActivated = true
                            } else if (initialDistance <= 0f) {
                                initialDistance = currDist
                            } else {
                                val distDiff = kotlin.math.abs(currDist - initialDistance)
                                val rawScale = currDist / initialDistance
                                if (distDiff > touchSlop * 1.25f && (rawScale > 1.05f || rawScale < 0.95f)) {
                                    pinchActive = true
                                    pinchEverActivated = true
                                }
                            }
                        }

                        if (pinchActive) {
                            event.changes.forEach { it.consume() }
                            if (p1.previousPressed && p2.previousPressed) {
                                val prevDist = kotlin.math.hypot(
                                    p1.previousPosition.x - p2.previousPosition.x,
                                    p1.previousPosition.y - p2.previousPosition.y
                                )
                                if (prevDist > 1f && currDist > 1f) {
                                    val zoomDelta = currDist / prevDist
                                    if (zoomDelta in 0.6f..1.6f) {
                                        accumulatedScale *= zoomDelta
                                        currentOnPinchScaleChange(accumulatedScale)

                                        val now = System.currentTimeMillis()
                                        if (accumulatedScale >= 1.15f && now - lastChangeTime > 240L) {
                                            val currentCols = currentGridCount
                                            if (currentCols > minCols) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                currentOnGridCountChange(currentCols - 1)
                                                lastChangeTime = now
                                                accumulatedScale = 1.0f
                                                initialDistance = currDist
                                                currentOnPinchScaleChange(1.0f)
                                            }
                                        } else if (accumulatedScale <= 0.85f && now - lastChangeTime > 240L) {
                                            val currentCols = currentGridCount
                                            if (currentCols < maxCols) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                currentOnGridCountChange(currentCols + 1)
                                                lastChangeTime = now
                                                accumulatedScale = 1.0f
                                                initialDistance = currDist
                                                currentOnPinchScaleChange(1.0f)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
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
internal fun Modifier.gridDragSelectGesture(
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
            runGridDragAutoScrollLoop(
                lazyGridState = lazyGridState,
                autoScrollThresholdPx = autoScrollThresholdPx,
                maxScrollSpeedPx = maxScrollSpeedPx,
                shouldContinue = { dragStartIndex != -1 },
                currentPosition = { currentDragPosition },
                onScrolledHit = { newHit ->
                    if (newHit != lastHitIndex) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        lastHitIndex = newHit
                        updateSelectionForIndex(newHit)
                    }
                }
            )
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
internal fun findItemAtOffset(lazyGridState: LazyGridState, offset: Offset): Int? {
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

internal suspend fun runGridDragAutoScrollLoop(
    lazyGridState: LazyGridState,
    autoScrollThresholdPx: Float,
    maxScrollSpeedPx: Float,
    shouldContinue: () -> Boolean,
    currentPosition: () -> Offset?,
    onScrolledHit: (Int) -> Unit
) {
    while (kotlinx.coroutines.currentCoroutineContext().isActive && shouldContinue()) {
        val pos = currentPosition() ?: break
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
            if (newHit != null) {
                onScrolledHit(newHit)
            }
            delay(16L)
        } else {
            delay(32L)
        }
    }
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

internal fun buildMosaicDisplayItems(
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
                            valid0 > valid1 && valid0 > valid2 -> 0

                            // Left Hero
                            valid1 > valid0 && valid1 > valid2 -> 1

                            // Center Hero
                            valid2 > valid0 && valid2 > valid1 -> 2

                            // Right Hero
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
                            valid0 > valid1 && valid0 > valid3 -> 0

                            // Left Hero
                            valid3 > valid0 && valid3 > valid1 -> 1

                            // Right Hero
                            valid1 > valid0 && valid1 > valid3 -> 2

                            // Center Hero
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
                            valid0 > valid2 && valid0 > valid4 -> 0

                            // Left Hero
                            valid4 > valid0 && valid4 > valid2 -> 1

                            // Right Hero
                            valid2 > valid0 && valid2 > valid4 -> 2

                            // Center Hero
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
