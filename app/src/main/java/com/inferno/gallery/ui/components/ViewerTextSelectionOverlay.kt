package com.inferno.gallery.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inferno.gallery.R
import com.inferno.gallery.data.ai.OcrResult
import com.inferno.gallery.ui.theme.MotionTokens
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin axis-aligned bounding box in upright OCR image pixel space so word layout,
 * hit-testing, and text reconstruction remain 100% JVM unit-testable without `android.graphics.Rect`.
 */
data class SelectableTextBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

data class SelectableOcrWord(
    val id: Int,
    val lineIndex: Int,
    val text: String,
    val box: SelectableTextBox
)

/**
 * Flattens [OcrResult.lines] into reading-order [SelectableOcrWord] items for on-image selection.
 * Falls back cleanly to a single line-level word if [OcrTextLine.words] is empty.
 */
fun flattenSelectableOcrWords(result: OcrResult): List<SelectableOcrWord> {
    if (result.lines.isEmpty()) return emptyList()
    val out = ArrayList<SelectableOcrWord>()
    var nextId = 0
    result.lines.forEachIndexed { lineIdx, line ->
        if (line.text.isBlank()) return@forEachIndexed
        val rawWords = line.words
        if (rawWords.isEmpty()) {
            val r = line.boundingBox
            out.add(
                SelectableOcrWord(
                    id = nextId++,
                    lineIndex = lineIdx,
                    text = line.text.trim(),
                    box = SelectableTextBox(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
                )
            )
        } else {
            for (word in rawWords) {
                val trimmed = word.text.trim()
                if (trimmed.isEmpty()) continue
                val r = word.boundingBox
                out.add(
                    SelectableOcrWord(
                        id = nextId++,
                        lineIndex = lineIdx,
                        text = trimmed,
                        box = SelectableTextBox(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
                    )
                )
            }
        }
    }
    return out
}

/**
 * Reconstructs clipboard/share text across [startIndex]..[endIndex] inclusive, preserving line
 * breaks across different [SelectableOcrWord.lineIndex] values and spacing within a line.
 */
fun buildSelectedOcrText(
    words: List<SelectableOcrWord>,
    startIndex: Int,
    endIndex: Int
): String {
    if (words.isEmpty() || startIndex < 0 || endIndex < 0) return ""
    val lo = min(startIndex, endIndex).coerceIn(0, words.lastIndex)
    val hi = max(startIndex, endIndex).coerceIn(0, words.lastIndex)
    val sb = StringBuilder()
    var prevLine = -1
    for (i in lo..hi) {
        val word = words[i]
        if (prevLine != -1) {
            sb.append(if (word.lineIndex != prevLine) '\n' else ' ')
        }
        sb.append(word.text)
        prevLine = word.lineIndex
    }
    return sb.toString()
}

/**
 * Returns the index range covering the entire line containing [wordIndex], or `null` if invalid.
 */
fun findLineWordRange(words: List<SelectableOcrWord>, wordIndex: Int): IntRange? {
    val target = words.getOrNull(wordIndex) ?: return null
    val lineIdx = target.lineIndex
    var start = wordIndex
    var end = wordIndex
    while (start > 0 && words[start - 1].lineIndex == lineIdx) start--
    while (end < words.lastIndex && words[end + 1].lineIndex == lineIdx) end++
    return start..end
}

/**
 * Hit-tests recognized words with optional padding; returns `-1` when nothing matches.
 */
fun findHitWordIndex(
    words: List<SelectableOcrWord>,
    imageX: Float,
    imageY: Float,
    paddingImagePx: Float = 0f
): Int {
    for (i in words.indices) {
        val b = words[i].box
        if (imageX >= b.left - paddingImagePx &&
            imageX <= b.right + paddingImagePx &&
            imageY >= b.top - paddingImagePx &&
            imageY <= b.bottom + paddingImagePx
        ) {
            return i
        }
    }
    return -1
}

/**
 * Returns the nearest word index to ([imageX], [imageY]) using vertical-weighted distance so
 * dragging handles across multi-line blocks stays predictable.
 */
fun findNearestSelectableWordIndex(
    words: List<SelectableOcrWord>,
    imageX: Float,
    imageY: Float
): Int {
    if (words.isEmpty()) return -1
    val exact = findHitWordIndex(words, imageX, imageY, paddingImagePx = 0f)
    if (exact >= 0) return exact

    var bestIdx = 0
    var bestScore = Float.POSITIVE_INFINITY
    for (i in words.indices) {
        val b = words[i].box
        val cx = imageX.coerceIn(b.left, max(b.left, b.right))
        val cy = imageY.coerceIn(b.top, max(b.top, b.bottom))
        val dx = imageX - cx
        val dy = imageY - cy
        val score = dy * dy * 4f + dx * dx
        if (score < bestScore) {
            bestScore = score
            bestIdx = i
        }
    }
    return bestIdx
}

/**
 * Merges consecutive words sharing the same [SelectableOcrWord.lineIndex] inside [range]
 * (or all words if `range == null`) into smooth single-ribbon line bounding boxes.
 */
fun mergeSelectableBoxesByLine(
    words: List<SelectableOcrWord>,
    range: IntRange? = null
): List<SelectableTextBox> {
    if (words.isEmpty()) return emptyList()
    val lo = range?.first?.coerceIn(0, words.lastIndex) ?: 0
    val hi = range?.last?.coerceIn(0, words.lastIndex) ?: words.lastIndex
    if (lo > hi) return emptyList()

    val merged = ArrayList<SelectableTextBox>()
    var curLine = words[lo].lineIndex
    var left = words[lo].box.left
    var top = words[lo].box.top
    var right = words[lo].box.right
    var bottom = words[lo].box.bottom

    for (i in (lo + 1)..hi) {
        val w = words[i]
        if (w.lineIndex == curLine) {
            left = min(left, w.box.left)
            top = min(top, w.box.top)
            right = max(right, w.box.right)
            bottom = max(bottom, w.box.bottom)
        } else {
            merged.add(SelectableTextBox(left, top, right, bottom))
            curLine = w.lineIndex
            left = w.box.left
            top = w.box.top
            right = w.box.right
            bottom = w.box.bottom
        }
    }
    merged.add(SelectableTextBox(left, top, right, bottom))
    return merged
}

internal data class OcrStageProjection(
    val fitScale: Float,
    val dx: Float,
    val dy: Float,
    val centerX: Float,
    val centerY: Float,
    val zoomScale: Float,
    val offsetX: Float,
    val offsetY: Float
) {
    fun imageToScreen(box: SelectableTextBox): SelectableTextBox {
        val bLeft = dx + box.left * fitScale
        val bTop = dy + box.top * fitScale
        val bRight = dx + box.right * fitScale
        val bBottom = dy + box.bottom * fitScale
        return SelectableTextBox(
            left = centerX + (bLeft - centerX) * zoomScale + offsetX,
            top = centerY + (bTop - centerY) * zoomScale + offsetY,
            right = centerX + (bRight - centerX) * zoomScale + offsetX,
            bottom = centerY + (bBottom - centerY) * zoomScale + offsetY
        )
    }

    fun screenToImage(screenX: Float, screenY: Float): Offset {
        val safeZoom = zoomScale.coerceAtLeast(0.01f)
        val safeFit = fitScale.coerceAtLeast(0.0001f)
        val baseX = centerX + (screenX - offsetX - centerX) / safeZoom
        val baseY = centerY + (screenY - offsetY - centerY) / safeZoom
        return Offset((baseX - dx) / safeFit, (baseY - dy) / safeFit)
    }
}

internal fun computeOcrStageProjection(
    stageWidth: Float,
    stageHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
    zoomScale: Float,
    offsetX: Float,
    offsetY: Float
): OcrStageProjection? {
    if (stageWidth <= 0f || stageHeight <= 0f || imageWidth <= 0f || imageHeight <= 0f) return null
    val fit = min(stageWidth / imageWidth, stageHeight / imageHeight)
    return OcrStageProjection(
        fitScale = fit,
        dx = (stageWidth - imageWidth * fit) / 2f,
        dy = (stageHeight - imageHeight * fit) / 2f,
        centerX = stageWidth / 2f,
        centerY = stageHeight / 2f,
        zoomScale = zoomScale,
        offsetX = offsetX,
        offsetY = offsetY
    )
}

/**
 * Interactive on-image OCR word selection overlay rendered in viewer stage screen space so
 * highlights stay pixel-locked during zoom/pan while teardrop drag handles and the contextual
 * floating action bar remain crisp at screen density.
 *
 * Intentionally does NOT attach a fullscreen pointerInput so pinch-to-zoom, double-tap zoom,
 * 1-finger panned scrolling, and dense tiny-word selection work together seamlessly.
 */
@Composable
fun ViewerTextSelectionOverlay(
    words: List<SelectableOcrWord>,
    imageWidth: Float,
    imageHeight: Float,
    zoomScale: Float,
    offsetX: Float,
    offsetY: Float,
    selectionRange: IntRange?,
    bottomBarVisible: Boolean = true,
    onSelectionChange: (IntRange?) -> Unit,
    onDraggingChanged: (Boolean) -> Unit,
    onCopySelection: (String) -> Unit,
    onShareSelection: (String) -> Unit,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (words.isEmpty() || imageWidth <= 0f || imageHeight <= 0f) return

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainerColor = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainerColor = MaterialTheme.colorScheme.onPrimaryContainer
    val pillBgColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val pillBorderColor = MaterialTheme.colorScheme.outlineVariant
    val pillTextColor = MaterialTheme.colorScheme.onSurface

    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var pillSize by remember { mutableStateOf(IntSize.Zero) }
    var isDragging by remember { mutableStateOf(false) }

    val lineRibbons = remember(words) {
        mergeSelectableBoxesByLine(words, range = null)
    }
    val selectedRibbons = remember(words, selectionRange) {
        if (selectionRange == null) emptyList() else mergeSelectableBoxesByLine(words, selectionRange)
    }

    val projection = remember(stageSize, imageWidth, imageHeight, zoomScale, offsetX, offsetY) {
        computeOcrStageProjection(
            stageWidth = stageSize.width.toFloat(),
            stageHeight = stageSize.height.toFloat(),
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            zoomScale = zoomScale,
            offsetX = offsetX,
            offsetY = offsetY
        )
    }

    val handleVisualSize = 20.dp
    val handleTouchSize = 44.dp
    val handleSizePx = with(density) { handleVisualSize.toPx() }
    val handleTouchPadPx = with(density) { ((handleTouchSize - handleVisualSize) / 2f).toPx() }
    val handleTopOffsetPx = with(density) { 2.dp.toPx() }
    val ribbonHPadPx = with(density) { 3.5.dp.toPx() }
    val ribbonVPadPx = with(density) { 2.dp.toPx() }
    val wordPadPx = with(density) { 2.5.dp.toPx() }
    val ribbonCornerPx = with(density) { 6.dp.toPx() }
    val accentBarStrokePx = with(density) { 1.8.dp.toPx() }
    val accentBarInsetPx = with(density) { 3.dp.toPx() }
    val handleFingerLiftPx = with(density) { 16.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { stageSize = it }
    ) {
        // 1. Visibility A: gentle 14% contrast veil + 24% merged line ribbons with 1.8dp bottom
        //    accent rule, plus high-contrast continuous selection band on active words.
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(Color.Black.copy(alpha = 0.14f))
            val proj = projection ?: return@Canvas

            for (lineBox in lineRibbons) {
                val b = proj.imageToScreen(lineBox)
                val left = b.left - ribbonHPadPx
                val top = b.top - ribbonVPadPx
                val width = b.width + ribbonHPadPx * 2f
                val height = b.height + ribbonVPadPx * 2f
                drawRoundRect(
                    color = primaryColor.copy(alpha = 0.24f),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(ribbonCornerPx, ribbonCornerPx)
                )
                val barStartX = left + accentBarInsetPx
                val barEndX = left + width - accentBarInsetPx
                if (barEndX > barStartX) {
                    val barY = top + height - accentBarStrokePx * 0.5f
                    drawLine(
                        color = primaryColor.copy(alpha = 0.80f),
                        start = Offset(barStartX, barY),
                        end = Offset(barEndX, barY),
                        strokeWidth = accentBarStrokePx,
                        cap = StrokeCap.Round
                    )
                }
            }

            for (selBox in selectedRibbons) {
                val b = proj.imageToScreen(selBox)
                drawRoundRect(
                    color = primaryColor.copy(alpha = 0.42f),
                    topLeft = Offset(b.left - ribbonHPadPx, b.top - ribbonVPadPx),
                    size = Size(b.width + ribbonHPadPx * 2f, b.height + ribbonVPadPx * 2f),
                    cornerRadius = CornerRadius(ribbonCornerPx, ribbonCornerPx)
                )
            }
        }

        // 2. Localized 44dp Teardrop Handle Drag Targets + Floating Copy / Share / Select all Capsule
        if (projection != null && selectionRange != null && stageSize.width > 0 && stageSize.height > 0) {
            val lo = selectionRange.first.coerceIn(0, words.lastIndex)
            val hi = selectionRange.last.coerceIn(0, words.lastIndex)
            val startBox = projection.imageToScreen(words[lo].box)
            val endBox = projection.imageToScreen(words[hi].box)

            val startBoxOrigin = Offset(
                x = startBox.left - wordPadPx - handleSizePx - handleTouchPadPx,
                y = startBox.bottom + wordPadPx + handleTopOffsetPx - handleTouchPadPx
            )
            val endBoxOrigin = Offset(
                x = endBox.right + wordPadPx - handleTouchPadPx,
                y = endBox.bottom + wordPadPx + handleTopOffsetPx - handleTouchPadPx
            )

            SelectionTeardropHandle(
                isStart = true,
                boxOrigin = startBoxOrigin,
                touchSize = handleTouchSize,
                visualSize = handleVisualSize,
                color = primaryColor,
                words = words,
                projection = projection,
                selectionRange = selectionRange,
                fingerLiftPx = handleFingerLiftPx,
                onDragActiveChange = { active ->
                    isDragging = active
                    onDraggingChanged(active)
                },
                onSelectionChange = onSelectionChange,
                onHapticTick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            )

            SelectionTeardropHandle(
                isStart = false,
                boxOrigin = endBoxOrigin,
                touchSize = handleTouchSize,
                visualSize = handleVisualSize,
                color = primaryColor,
                words = words,
                projection = projection,
                selectionRange = selectionRange,
                fingerLiftPx = handleFingerLiftPx,
                onDragActiveChange = { active ->
                    isDragging = active
                    onDraggingChanged(active)
                },
                onSelectionChange = onSelectionChange,
                onHapticTick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            )

            // Bounding box across selected words for floating toolbar placement
            var minScreenX = Float.POSITIVE_INFINITY
            var maxScreenX = Float.NEGATIVE_INFINITY
            var minScreenY = Float.POSITIVE_INFINITY
            var maxScreenY = Float.NEGATIVE_INFINITY
            for (i in lo..hi) {
                val sb = projection.imageToScreen(words[i].box)
                if (sb.left < minScreenX) minScreenX = sb.left
                if (sb.right > maxScreenX) maxScreenX = sb.right
                if (sb.top < minScreenY) minScreenY = sb.top
                if (sb.bottom > maxScreenY) maxScreenY = sb.bottom
            }

            val edgePadPx = with(density) { 16.dp.toPx() }
            val topSafePx = with(density) { (if (bottomBarVisible) 108.dp else 44.dp).toPx() }
            val bottomSafePx = stageSize.height - with(density) { (if (bottomBarVisible) 150.dp else 36.dp).toPx() }
            val gapAbovePx = with(density) { 14.dp.toPx() }
            val gapBelowPx = with(density) { 30.dp.toPx() }

            val pillW = pillSize.width.toFloat().coerceAtLeast(1f)
            val pillH = pillSize.height.toFloat().coerceAtLeast(1f)
            val desiredX = ((minScreenX + maxScreenX) * 0.5f) - (pillW * 0.5f)
            val clampedX = desiredX.coerceIn(
                edgePadPx,
                max(edgePadPx, stageSize.width - edgePadPx - pillW)
            )
            val preferredAboveY = minScreenY - pillH - gapAbovePx
            val clampedY = if (preferredAboveY >= topSafePx && preferredAboveY + pillH <= bottomSafePx) {
                preferredAboveY
            } else if (maxScreenY + gapBelowPx + pillH <= bottomSafePx) {
                max(topSafePx, maxScreenY + gapBelowPx)
            } else {
                topSafePx.coerceAtMost(max(topSafePx, bottomSafePx - pillH))
            }

            AnimatedVisibility(
                visible = !isDragging,
                enter = fadeIn(MotionTokens.fastEffectsSpec()) + scaleIn(
                    initialScale = 0.92f,
                    animationSpec = MotionTokens.snappySpring()
                ),
                exit = fadeOut(MotionTokens.fastEffectsSpec()) + scaleOut(targetScale = 0.92f),
                modifier = Modifier
                    .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                    .onSizeChanged { pillSize = it }
            ) {
                val selectedText = remember(words, lo, hi) {
                    buildSelectedOcrText(words, lo, hi)
                }

                Surface(
                    shape = CircleShape,
                    color = pillBgColor,
                    contentColor = pillTextColor,
                    border = BorderStroke(1.dp, pillBorderColor.copy(alpha = 0.45f)),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Copy (primary highlighted action matching prototype)
                        SelectionFloatingActionButton(
                            icon = ImageVector.vectorResource(R.drawable.ic_ms_content_copy),
                            label = stringResource(R.string.viewer_ocr_action_copy),
                            containerColor = primaryContainerColor,
                            contentColor = onPrimaryContainerColor,
                            onClick = { onCopySelection(selectedText) }
                        )
                        // Share
                        SelectionFloatingActionButton(
                            icon = ImageVector.vectorResource(R.drawable.ic_ms_share),
                            label = stringResource(R.string.viewer_ocr_action_share),
                            containerColor = Color.Transparent,
                            contentColor = pillTextColor,
                            onClick = { onShareSelection(selectedText) }
                        )
                        // Select all
                        SelectionFloatingActionButton(
                            icon = ImageVector.vectorResource(R.drawable.ic_ms_select_all),
                            label = stringResource(R.string.viewer_ocr_action_select_all),
                            containerColor = Color.Transparent,
                            contentColor = pillTextColor,
                            onClick = onSelectAll
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionTeardropHandle(
    isStart: Boolean,
    boxOrigin: Offset,
    touchSize: androidx.compose.ui.unit.Dp,
    visualSize: androidx.compose.ui.unit.Dp,
    color: Color,
    words: List<SelectableOcrWord>,
    projection: OcrStageProjection,
    selectionRange: IntRange,
    fingerLiftPx: Float,
    onDragActiveChange: (Boolean) -> Unit,
    onSelectionChange: (IntRange?) -> Unit,
    onHapticTick: () -> Unit
) {
    val latestOrigin by rememberUpdatedState(boxOrigin)
    val latestWords by rememberUpdatedState(words)
    val latestProj by rememberUpdatedState(projection)
    val latestRange by rememberUpdatedState(selectionRange)
    val latestOnDragActiveChange by rememberUpdatedState(onDragActiveChange)
    val latestOnSelectionChange by rememberUpdatedState(onSelectionChange)
    val latestOnHapticTick by rememberUpdatedState(onHapticTick)

    val teardropShape = if (isStart) {
        RoundedCornerShape(topStartPercent = 50, topEndPercent = 0, bottomEndPercent = 50, bottomStartPercent = 50)
    } else {
        RoundedCornerShape(topStartPercent = 0, topEndPercent = 50, bottomEndPercent = 50, bottomStartPercent = 50)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { IntOffset(boxOrigin.x.roundToInt(), boxOrigin.y.roundToInt()) }
            .size(touchSize)
            .pointerInput(isStart) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val anchorId = if (isStart) latestRange.last else latestRange.first
                    var latestWordId = if (isStart) latestRange.first else latestRange.last
                    latestOnDragActiveChange(true)
                    latestOnHapticTick()

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            latestOnDragActiveChange(false)
                            break
                        }
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            change?.consume()
                            latestOnDragActiveChange(false)
                            break
                        }
                        if (change.positionChanged()) {
                            change.consume()
                            val stagePos = latestOrigin + change.position
                            val imgPt = latestProj.screenToImage(stagePos.x, stagePos.y - fingerLiftPx)
                            val nearest = findNearestSelectableWordIndex(latestWords, imgPt.x, imgPt.y)
                            if (nearest >= 0 && nearest != latestWordId) {
                                latestWordId = nearest
                                val lo = min(anchorId, nearest)
                                val hi = max(anchorId, nearest)
                                latestOnSelectionChange(lo..hi)
                            }
                        } else {
                            change.consume()
                        }
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .shadow(4.dp, teardropShape)
                .clip(teardropShape)
                .background(color)
        )
    }
}

@Composable
private fun SelectionFloatingActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .height(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                ),
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Quiet 40dp circular top-bar trigger matching Back & Overflow controls in `DetailScreen`.
 * Morphs cleanly from idle -> recognizing spinner -> `primaryContainer` completed checkmark.
 */
@Composable
fun ViewerTopTextIconButton(
    isRecognizing: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = when {
            isActive -> MaterialTheme.colorScheme.primaryContainer
            isRecognizing -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
        },
        animationSpec = MotionTokens.fastEffectsSpec(),
        label = "ocrTopBtnBg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isActive -> MaterialTheme.colorScheme.onPrimaryContainer
            isRecognizing -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = MotionTokens.fastEffectsSpec(),
        label = "ocrTopBtnFg"
    )

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier.size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            when {
                isRecognizing -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = contentColor,
                    strokeWidth = 2.dp
                )
                isActive -> Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                    contentDescription = stringResource(R.string.viewer_ocr_active),
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                else -> Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_text_fields),
                    contentDescription = stringResource(R.string.viewer_ocr_select_text),
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Calm Material 3 Expressive bottom sheet offering 1-tap offline PP-OCRv5 Mobile download
 * if the user invokes viewer text selection before the model is present on device.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OcrModelDownloadSheet(
    isDownloading: Boolean,
    progress: Float,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_text_fields),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.viewer_ocr_sheet_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = stringResource(R.string.viewer_ocr_sheet_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OcrModelSpecRow(
                        label = stringResource(R.string.viewer_ocr_sheet_engine_label),
                        value = stringResource(R.string.viewer_ocr_sheet_engine_value)
                    )
                    OcrModelSpecRow(
                        label = stringResource(R.string.viewer_ocr_sheet_scripts_label),
                        value = stringResource(R.string.viewer_ocr_sheet_scripts_value)
                    )
                    OcrModelSpecRow(
                        label = stringResource(R.string.viewer_ocr_sheet_storage_label),
                        value = stringResource(R.string.viewer_ocr_sheet_storage_value)
                    )
                }
            }

            if (isDownloading) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.viewer_ocr_sheet_downloading),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (progress > 0f) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = if (isDownloading) onCancelDownload else onDismiss,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Text(
                        text = stringResource(if (isDownloading) R.string.action_cancel else R.string.viewer_ocr_sheet_not_now),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (!isDownloading) {
                    Button(
                        onClick = onStartDownload,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1.45f)
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.viewer_ocr_sheet_download),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OcrModelSpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
