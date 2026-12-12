package com.inferno.gallery.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.utils.formatTrimTime
import com.inferno.gallery.ui.video.VideoCropRect
import com.inferno.gallery.ui.video.VideoTrimMath
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
internal fun CompactActionChip(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = ShapeFull,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .alpha(if (enabled) 1f else 0.42f)
            .clip(ShapeFull)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp)
        )
    }
}

@Composable
internal fun CompactNudgeChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = ShapeFull,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.42f)
            .clip(ShapeFull)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp)
        )
    }
}

@Composable
internal fun SelectableToolPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        label = "pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface,
        label = "pill_fg"
    )
    Surface(
        shape = ShapeFull,
        color = bg,
        contentColor = fg,
        modifier = modifier
            .height(40.dp)
            .alpha(if (enabled) 1f else 0.36f)
            .clip(ShapeFull)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun TransformActionPill(
    iconRes: Int,
    label: String,
    selected: Boolean,
    iconRotation: Float = 0f,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        label = "transform_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface,
        label = "transform_fg"
    )
    Surface(
        shape = ShapeFull,
        color = bg,
        contentColor = fg,
        modifier = modifier
            .height(40.dp)
            .clip(ShapeFull)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(iconRes),
                contentDescription = null,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = iconRotation }
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun EditorTabPill(
    label: String,
    iconRes: Int,
    selected: Boolean,
    hasActiveEdit: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        label = "tab_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tab_fg"
    )
    val pillShape = RoundedCornerShape(18.dp)
    Surface(
        shape = pillShape,
        color = bg,
        contentColor = fg,
        modifier = modifier
            .clip(pillShape)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box {
                Icon(
                    imageVector = ImageVector.vectorResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                if (hasActiveEdit) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 4.dp, y = (-2).dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun TrimRangeFilmstripBar(
    filmstripBitmaps: List<Bitmap>,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    playheadMs: Long,
    onStartChanged: (Long) -> Unit,
    onEndChanged: (Long) -> Unit,
    onPlayheadScrub: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val handleWidthDp = 18.dp
    val barHeightDp = 56.dp

    val safeDuration = durationMs.coerceAtLeast(1L)
    val startFraction = (startMs.toFloat() / safeDuration).coerceIn(0f, 1f)
    val endFraction = (endMs.toFloat() / safeDuration).coerceIn(startFraction, 1f)
    val playheadFraction = (playheadMs.toFloat() / safeDuration).coerceIn(startFraction, endFraction)

    var latestStartMs by remember { mutableLongStateOf(startMs) }
    var latestEndMs by remember { mutableLongStateOf(endMs) }
    var latestPlayheadMs by remember { mutableLongStateOf(playheadMs) }
    latestStartMs = startMs
    latestEndMs = endMs
    latestPlayheadMs = playheadMs

    var activeTarget by remember { mutableStateOf<ActiveTrimDragTarget?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Active scrub timecode badge (visible while dragging a handle or playhead)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeightDp)
        ) {
            val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val handleWidthPx = with(density) { handleWidthDp.toPx() }
            val usableWidthPx = (totalWidthPx - handleWidthPx * 2f).coerceAtLeast(1f)

            val startLeftPx = handleWidthPx + startFraction * usableWidthPx
            val endRightPx = handleWidthPx + endFraction * usableWidthPx
            val playheadPx = handleWidthPx + playheadFraction * usableWidthPx

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(durationMs) {
                        detectTapGestures { offset ->
                            if (durationMs <= 0L) return@detectTapGestures
                            val rel = ((offset.x - handleWidthPx) / usableWidthPx).coerceIn(0f, 1f)
                            val tappedMs = (rel * durationMs).toLong().coerceIn(latestStartMs, latestEndMs)
                            onPlayheadScrub(tappedMs)
                            onScrubFinished(tappedMs)
                        }
                    }
                    .pointerInput(durationMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                if (durationMs <= 0L) return@detectHorizontalDragGestures
                                val currentStartX = handleWidthPx + (latestStartMs.toFloat() / safeDuration) * usableWidthPx
                                val currentEndX = handleWidthPx + (latestEndMs.toFloat() / safeDuration) * usableWidthPx
                                val touchSlopPx = handleWidthPx * 1.9f
                                val distStart = abs(offset.x - currentStartX)
                                val distEnd = abs(offset.x - currentEndX)
                                activeTarget = when {
                                    distStart <= touchSlopPx && distStart <= distEnd -> ActiveTrimDragTarget.START
                                    distEnd <= touchSlopPx -> ActiveTrimDragTarget.END
                                    else -> ActiveTrimDragTarget.PLAYHEAD
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragEnd = {
                                val finalMs = when (activeTarget) {
                                    ActiveTrimDragTarget.START -> latestStartMs
                                    ActiveTrimDragTarget.END -> latestEndMs
                                    ActiveTrimDragTarget.PLAYHEAD -> latestPlayheadMs
                                    null -> latestPlayheadMs
                                }
                                activeTarget = null
                                onScrubFinished(finalMs)
                            },
                            onDragCancel = {
                                activeTarget = null
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                if (durationMs <= 0L) return@detectHorizontalDragGestures
                                val deltaMs = ((dragAmount / usableWidthPx) * durationMs).toLong()
                                when (activeTarget) {
                                    ActiveTrimDragTarget.START -> {
                                        val next = VideoTrimMath.dragStartHandle(
                                            newStartMs = latestStartMs + deltaMs,
                                            currentEndMs = latestEndMs,
                                            totalDurationMs = durationMs
                                        )
                                        if (next != latestStartMs) {
                                            latestStartMs = next
                                            onStartChanged(next)
                                        }
                                    }

                                    ActiveTrimDragTarget.END -> {
                                        val next = VideoTrimMath.dragEndHandle(
                                            currentStartMs = latestStartMs,
                                            newEndMs = latestEndMs + deltaMs,
                                            totalDurationMs = durationMs
                                        )
                                        if (next != latestEndMs) {
                                            latestEndMs = next
                                            onEndChanged(next)
                                        }
                                    }

                                    ActiveTrimDragTarget.PLAYHEAD -> {
                                        val next = (latestPlayheadMs + deltaMs).coerceIn(latestStartMs, latestEndMs)
                                        if (next != latestPlayheadMs) {
                                            latestPlayheadMs = next
                                            onPlayheadScrub(next)
                                        }
                                    }

                                    null -> Unit
                                }
                            }
                        )
                    }
            ) {
                // Filmstrip thumbnail strip inset by handleWidthDp on both sides
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = handleWidthDp, vertical = 4.dp)
                        .clip(ShapeMedium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (filmstripBitmaps.isNotEmpty()) {
                            filmstripBitmaps.forEach { bmp ->
                                if (!bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }

                    // Excluded left scrim
                    if (startFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(startFraction)
                                .align(Alignment.CenterStart)
                                .background(Color.Black.copy(alpha = 0.62f))
                        )
                    }

                    // Excluded right scrim
                    if (endFraction < 1f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth((1f - endFraction).coerceIn(0f, 1f))
                                .align(Alignment.CenterEnd)
                                .background(Color.Black.copy(alpha = 0.62f))
                        )
                    }
                }

                // Active selection top/bottom border bracket
                val bracketWidthDp = with(density) { (endRightPx - startLeftPx).coerceAtLeast(0f).toDp() }
                Box(
                    modifier = Modifier
                        .offset { IntOffset(startLeftPx.roundToInt(), 0) }
                        .width(bracketWidthDp)
                        .fillMaxHeight()
                        .padding(vertical = 2.dp)
                        .border(
                            width = 3.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(4.dp)
                        )
                )

                // Playhead vertical line
                Box(
                    modifier = Modifier
                        .offset { IntOffset((playheadPx - with(density) { 1.5.dp.toPx() }).roundToInt(), 0) }
                        .width(3.dp)
                        .fillMaxHeight()
                        .padding(vertical = 2.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )

                // Start drag handle (left pill)
                Surface(
                    shape = RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp, topEnd = 3.dp, bottomEnd = 3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .offset { IntOffset((startLeftPx - handleWidthPx).roundToInt(), 0) }
                        .width(handleWidthDp)
                        .fillMaxHeight()
                        .padding(vertical = 2.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onPrimary)
                        )
                    }
                }

                // End drag handle (right pill)
                Surface(
                    shape = RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 10.dp, bottomEnd = 10.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .offset { IntOffset(endRightPx.roundToInt(), 0) }
                        .width(handleWidthDp)
                        .fillMaxHeight()
                        .padding(vertical = 2.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onPrimary)
                        )
                    }
                }
            }
        }
    }
}

private enum class CropDragHandle {
    NONE, MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, LEFT, TOP, RIGHT, BOTTOM
}

internal fun fitCropToAspectRatio(targetAspect: Float, frameAspect: Float): VideoCropRect {
    if (targetAspect <= 0f || frameAspect <= 0f) return VideoCropRect()
    // Normalized width/height ratio relative to frame: (wNorm * frameAspect) / hNorm = targetAspect
    val rel = targetAspect / frameAspect
    val w: Float
    val h: Float
    if (rel >= 1f) {
        w = 1f
        h = (1f / rel).coerceIn(0.15f, 1f)
    } else {
        h = 1f
        w = rel.coerceIn(0.15f, 1f)
    }
    val l = (1f - w) / 2f
    val t = (1f - h) / 2f
    return VideoCropRect(l, t, l + w, t + h).normalized()
}

@Composable
internal fun VideoCropOverlay(
    crop: VideoCropRect,
    interactive: Boolean,
    lockedAspectRatio: Float?,
    frameAspectRatio: Float,
    onCropChanged: (VideoCropRect) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestCrop by rememberUpdatedState(crop)
    val latestLocked by rememberUpdatedState(lockedAspectRatio)
    val latestFrameAspect by rememberUpdatedState(frameAspectRatio)
    val latestOnChanged by rememberUpdatedState(onCropChanged)

    var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier.then(
            if (interactive) {
                Modifier.pointerInput(Unit) {
                    val touchSlopPx = 32.dp.toPx()
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val c = latestCrop.normalized()
                            val lPx = c.left * w
                            val tPx = c.top * h
                            val rPx = c.right * w
                            val bPx = c.bottom * h

                            val nearL = abs(start.x - lPx) <= touchSlopPx
                            val nearR = abs(start.x - rPx) <= touchSlopPx
                            val nearT = abs(start.y - tPx) <= touchSlopPx
                            val nearB = abs(start.y - bPx) <= touchSlopPx
                            val insideX = start.x in (lPx - touchSlopPx)..(rPx + touchSlopPx)
                            val insideY = start.y in (tPx - touchSlopPx)..(bPx + touchSlopPx)

                            activeHandle = when {
                                nearL && nearT -> CropDragHandle.TOP_LEFT
                                nearR && nearT -> CropDragHandle.TOP_RIGHT
                                nearL && nearB -> CropDragHandle.BOTTOM_LEFT
                                nearR && nearB -> CropDragHandle.BOTTOM_RIGHT
                                nearL && insideY -> CropDragHandle.LEFT
                                nearR && insideY -> CropDragHandle.RIGHT
                                nearT && insideX -> CropDragHandle.TOP
                                nearB && insideX -> CropDragHandle.BOTTOM
                                start.x in lPx..rPx && start.y in tPx..bPx -> CropDragHandle.MOVE
                                else -> CropDragHandle.NONE
                            }
                        },
                        onDragEnd = { activeHandle = CropDragHandle.NONE },
                        onDragCancel = { activeHandle = CropDragHandle.NONE }
                    ) { change, dragAmount ->
                        if (activeHandle == CropDragHandle.NONE) return@detectDragGestures
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val dx = dragAmount.x / w
                        val dy = dragAmount.y / h
                        val c = latestCrop.normalized()
                        val minSpan = 0.15f

                        var l = c.left
                        var t = c.top
                        var r = c.right
                        var b = c.bottom

                        when (activeHandle) {
                            CropDragHandle.MOVE -> {
                                val spanW = r - l
                                val spanH = b - t
                                l = (l + dx).coerceIn(0f, 1f - spanW)
                                t = (t + dy).coerceIn(0f, 1f - spanH)
                                r = l + spanW
                                b = t + spanH
                            }

                            CropDragHandle.LEFT -> l = (l + dx).coerceIn(0f, r - minSpan)

                            CropDragHandle.RIGHT -> r = (r + dx).coerceIn(l + minSpan, 1f)

                            CropDragHandle.TOP -> t = (t + dy).coerceIn(0f, b - minSpan)

                            CropDragHandle.BOTTOM -> b = (b + dy).coerceIn(t + minSpan, 1f)

                            CropDragHandle.TOP_LEFT -> {
                                l = (l + dx).coerceIn(0f, r - minSpan)
                                t = (t + dy).coerceIn(0f, b - minSpan)
                            }

                            CropDragHandle.TOP_RIGHT -> {
                                r = (r + dx).coerceIn(l + minSpan, 1f)
                                t = (t + dy).coerceIn(0f, b - minSpan)
                            }

                            CropDragHandle.BOTTOM_LEFT -> {
                                l = (l + dx).coerceIn(0f, r - minSpan)
                                b = (b + dy).coerceIn(t + minSpan, 1f)
                            }

                            CropDragHandle.BOTTOM_RIGHT -> {
                                r = (r + dx).coerceIn(l + minSpan, 1f)
                                b = (b + dy).coerceIn(t + minSpan, 1f)
                            }

                            CropDragHandle.NONE -> {}
                        }

                        val locked = latestLocked
                        if (locked != null && activeHandle != CropDragHandle.MOVE) {
                            val rel = locked / latestFrameAspect.coerceAtLeast(0.1f)
                            val newW = (r - l).coerceAtLeast(minSpan)
                            val targetH = (newW / rel).coerceIn(minSpan, 1f)
                            if (activeHandle == CropDragHandle.TOP || activeHandle == CropDragHandle.TOP_LEFT || activeHandle == CropDragHandle.TOP_RIGHT) {
                                t = (b - targetH).coerceAtLeast(0f)
                            } else {
                                b = (t + targetH).coerceAtMost(1f)
                            }
                            val finalH = (b - t).coerceAtLeast(minSpan)
                            val adjustedW = (finalH * rel).coerceIn(minSpan, 1f)
                            if (activeHandle == CropDragHandle.LEFT || activeHandle == CropDragHandle.TOP_LEFT || activeHandle == CropDragHandle.BOTTOM_LEFT) {
                                l = (r - adjustedW).coerceAtLeast(0f)
                            } else {
                                r = (l + adjustedW).coerceAtMost(1f)
                            }
                        }

                        latestOnChanged(VideoCropRect(l, t, r, b).normalized(minSpan))
                    }
                }
            } else Modifier
        )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = crop.normalized()
            val l = c.left * size.width
            val t = c.top * size.height
            val r = c.right * size.width
            val b = c.bottom * size.height
            val cw = (r - l).coerceAtLeast(1f)
            val ch = (b - t).coerceAtLeast(1f)

            val scrimColor = Color.Black.copy(alpha = if (interactive) 0.56f else 0.72f)
            // Top, Bottom, Left, Right outside scrims
            drawRect(scrimColor, Offset.Zero, Size(size.width, t))
            drawRect(scrimColor, Offset(0f, b), Size(size.width, size.height - b))
            drawRect(scrimColor, Offset(0f, t), Size(l, ch))
            drawRect(scrimColor, Offset(r, t), Size(size.width - r, ch))

            // Crop frame border
            val borderColor = if (interactive) Color.White else primaryColor.copy(alpha = 0.85f)
            drawRect(
                color = borderColor,
                topLeft = Offset(l, t),
                size = Size(cw, ch),
                style = Stroke(width = 2.dp.toPx())
            )

            if (interactive) {
                // Rule-of-thirds gridlines
                val gridColor = Color.White.copy(alpha = 0.35f)
                val stroke = 1.dp.toPx()
                for (i in 1..2) {
                    val x = l + cw * (i / 3f)
                    val y = t + ch * (i / 3f)
                    drawLine(gridColor, Offset(x, t), Offset(x, b), strokeWidth = stroke)
                    drawLine(gridColor, Offset(l, y), Offset(r, y), strokeWidth = stroke)
                }

                // Corner L-handles
                val handleLen = min(20.dp.toPx(), min(cw, ch) * 0.35f)
                val handleStroke = 3.5.dp.toPx()
                val hc = primaryColor
                // Top-left
                drawLine(hc, Offset(l, t), Offset(l + handleLen, t), handleStroke)
                drawLine(hc, Offset(l, t), Offset(l, t + handleLen), handleStroke)
                // Top-right
                drawLine(hc, Offset(r - handleLen, t), Offset(r, t), handleStroke)
                drawLine(hc, Offset(r, t), Offset(r, t + handleLen), handleStroke)
                // Bottom-left
                drawLine(hc, Offset(l, b - handleLen), Offset(l, b), handleStroke)
                drawLine(hc, Offset(l, b), Offset(l + handleLen, b), handleStroke)
                // Bottom-right
                drawLine(hc, Offset(r - handleLen, b), Offset(r, b), handleStroke)
                drawLine(hc, Offset(r, b - handleLen), Offset(r, b), handleStroke)
            }
        }
    }
}

@Composable
internal fun VideoTrimmerTopBar(
    isTrimming: Boolean,
    subtitleText: String?,
    durationMs: Long,
    isModified: Boolean,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalIconButton(
            onClick = { if (!isTrimming) onBack() },
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_arrow_back),
                contentDescription = stringResource(R.string.cd_back)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.video_trim_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitleText != null) {
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        ElevatedButton(
            onClick = onSave,
            enabled = durationMs > 0L && !isTrimming && isModified,
            shape = ShapeFull,
            colors = ButtonDefaults.elevatedButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_save),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.action_save),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun VideoTrimmerTransportBar(
    durationMs: Long,
    isTrimming: Boolean,
    isPlaying: Boolean,
    currentPosMs: Long,
    activeEditSummary: List<String>,
    isModified: Boolean,
    onTogglePlayPause: () -> Unit,
    onResetEdits: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = ShapeFull,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .clip(ShapeFull)
                .clickable(enabled = durationMs > 0L && !isTrimming) { onTogglePlayPause() }
        ) {
            Row(
                modifier = Modifier.padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(
                            if (isPlaying) R.drawable.ic_ms_pause else R.drawable.ic_ms_play_arrow
                        ),
                        contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = formatTrimTime(currentPosMs),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isTrimming) {
                activeEditSummary.forEach { badge ->
                    Surface(
                        shape = ShapeFull,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isModified && !isTrimming,
            enter = fadeIn(MotionTokens.fastEffectsSpec()),
            exit = fadeOut(MotionTokens.fastEffectsSpec())
        ) {
            Surface(
                shape = ShapeFull,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .clip(ShapeFull)
                    .clickable { onResetEdits() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_refresh),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.video_trim_reset),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}
