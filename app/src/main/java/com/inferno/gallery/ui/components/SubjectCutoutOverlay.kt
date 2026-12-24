package com.inferno.gallery.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.data.ai.SubjectCutoutResult
import com.inferno.gallery.ui.theme.ShapeFull
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SubjectCutoutOverlay(
    isSegmenting: Boolean,
    result: SubjectCutoutResult?,
    sourceWidth: Int,
    sourceHeight: Int,
    zoomScale: Float,
    offsetX: Float,
    offsetY: Float,
    whiteStickerBorder: Boolean,
    onToggleWhiteBorder: () -> Unit,
    onCopy: () -> Unit,
    onMakeSticker: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    tapPoint: Offset? = null
) {
    val active = isSegmenting || result != null
    AnimatedVisibility(
        visible = active,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
        modifier = modifier
    ) {
        val targetBackdrop = if (result != null) 0.54f else 0.08f
        val backdropAlpha by animateFloatAsState(
            targetValue = targetBackdrop,
            animationSpec = tween(200),
            label = "cutout_backdrop"
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = backdropAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            val density = LocalDensity.current
            val stageW = with(density) { maxWidth.toPx() }
            val stageH = with(density) { maxHeight.toPx() }

            if (result != null && sourceWidth > 0 && sourceHeight > 0) {
                val proj = remember(stageW, stageH, sourceWidth, sourceHeight, zoomScale, offsetX, offsetY) {
                    computeOcrStageProjection(
                        stageWidth = stageW,
                        stageHeight = stageH,
                        imageWidth = sourceWidth.toFloat(),
                        imageHeight = sourceHeight.toFloat(),
                        zoomScale = zoomScale,
                        offsetX = offsetX,
                        offsetY = offsetY
                    )
                } ?: return@BoxWithConstraints

                val screenBox = proj.imageToScreen(
                    SelectableTextBox(
                        left = result.boundsInSource.left.toFloat(),
                        top = result.boundsInSource.top.toFloat(),
                        right = result.boundsInSource.right.toFloat(),
                        bottom = result.boundsInSource.bottom.toFloat()
                    )
                )
                val leftPx = screenBox.left
                val topPx = screenBox.top
                val widthPx = (screenBox.right - screenBox.left).coerceAtLeast(1f)
                val heightPx = (screenBox.bottom - screenBox.top).coerceAtLeast(1f)

                val liftScale by animateFloatAsState(
                    targetValue = 1.05f,
                    animationSpec = tween(280, easing = CubicBezierEasing(0.2f, 0.9f, 0.2f, 1f)),
                    label = "cutoutLiftScale"
                )

                // Two-way bottom-to-top traveling edge sparks (1650ms) -> fade off (420ms) + subtle edge hairline
                val edgeDrawProgress = remember(result) { Animatable(0f) }
                val edgeFadeAlpha = remember(result) { Animatable(1f) }
                val innerBloomProgress = remember(result) { Animatable(0f) }
                LaunchedEffect(result) {
                    edgeDrawProgress.snapTo(0f)
                    edgeFadeAlpha.snapTo(1f)
                    innerBloomProgress.snapTo(0f)
                    kotlinx.coroutines.coroutineScope {
                        val drawJob = launch {
                            edgeDrawProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = 1650,
                                    easing = CubicBezierEasing(0.45f, 0.05f, 0.55f, 0.95f)
                                )
                            )
                        }
                        launch {
                            kotlinx.coroutines.delay(1500L)
                            edgeFadeAlpha.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(
                                    durationMillis = 420,
                                    easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
                                )
                            )
                        }
                        launch {
                            kotlinx.coroutines.delay(1500L)
                            innerBloomProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = 520,
                                    easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
                                )
                            )
                        }
                        drawJob.join()
                    }
                    Unit
                }

                val imageBitmap = remember(result.cutoutBitmap) {
                    result.cutoutBitmap.asImageBitmap()
                }

                // Lifted cutout bitmap + subject-masked 1-shot velvet inner bloom
                Box(
                    modifier = Modifier
                        .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                        .size(
                            width = with(density) { widthPx.toDp() },
                            height = with(density) { heightPx.toDp() }
                        )
                        .graphicsLayer {
                            scaleX = liftScale
                            scaleY = liftScale
                            shadowElevation = 24f
                        }
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.Offscreen
                            }
                    ) {
                        drawImage(
                            image = imageBitmap,
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                        )
                        val bp = innerBloomProgress.value
                        if (bp in 0.01f..0.99f) {
                            val bloomAlpha = kotlin.math.sin(bp * Math.PI.toFloat()) * 0.42f
                            drawRect(
                                color = Color.White.copy(alpha = bloomAlpha),
                                blendMode = BlendMode.SrcAtop
                            )
                        }
                    }
                }

                // Subtle edge separation hairline + two-way bottom-to-top traveling sparks that fade off
                if (result.normalizedContour.size >= 6) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val centerX = leftPx + widthPx * 0.5f
                        val centerY = topPx + heightPx * 0.5f
                        val screenPts = result.normalizedContour.map { (nx, ny) ->
                            val pt = proj.imageToScreen(
                                SelectableTextBox(
                                    left = nx * sourceWidth,
                                    top = ny * sourceHeight,
                                    right = nx * sourceWidth,
                                    bottom = ny * sourceHeight
                                )
                            )
                            Offset(
                                x = centerX + (pt.left - centerX) * liftScale,
                                y = centerY + (pt.top - centerY) * liftScale
                            )
                        }

                        val fadeAlpha = edgeFadeAlpha.value.coerceIn(0f, 1f)
                        val progress = edgeDrawProgress.value.coerceIn(0f, 1f)
                        if (fadeAlpha > 0.005f && progress > 0f && screenPts.size >= 3) {
                            val n = screenPts.size
                            val bottomIdx = screenPts.indices.maxByOrNull { screenPts[it].y } ?: 0
                            val topIdx = screenPts.indices.minByOrNull { screenPts[it].y } ?: (n / 2)

                            fun buildHalfPath(step: Int): Path {
                                val pts = ArrayList<Offset>(n)
                                var idx = bottomIdx
                                var guard = 0
                                pts.add(screenPts[idx])
                                while (idx != topIdx && guard < n) {
                                    idx = (idx + step + n) % n
                                    pts.add(screenPts[idx])
                                    guard++
                                }
                                val p = Path()
                                if (pts.size >= 2) {
                                    p.moveTo(pts[0].x, pts[0].y)
                                    for (i in 1 until pts.size - 1) {
                                        val midX = (pts[i].x + pts[i + 1].x) * 0.5f
                                        val midY = (pts[i].y + pts[i + 1].y) * 0.5f
                                        p.quadraticTo(pts[i].x, pts[i].y, midX, midY)
                                    }
                                    p.lineTo(pts.last().x, pts.last().y)
                                }
                                return p
                            }

                            val measure = PathMeasure()
                            for (halfPath in arrayOf(buildHalfPath(1), buildHalfPath(-1))) {
                                measure.setPath(halfPath, forceClosed = false)
                                val totalLen = measure.length
                                if (totalLen > 1f) {
                                    val segLen = (totalLen * 0.22f).coerceAtLeast(22.dp.toPx())
                                    val head = (totalLen * progress).coerceIn(0f, totalLen)
                                    val tail = (head - segLen).coerceAtLeast(0f)
                                    if (head > tail) {
                                        val sparkPath = Path()
                                        if (measure.getSegment(tail, head, sparkPath, startWithMoveTo = true)) {
                                            drawPath(
                                                path = sparkPath,
                                                color = Color(0xFFC4B5FD).copy(alpha = 0.34f * fadeAlpha),
                                                style = Stroke(
                                                    width = 6.dp.toPx(),
                                                    cap = StrokeCap.Round,
                                                    join = StrokeJoin.Round
                                                )
                                            )
                                            drawPath(
                                                path = sparkPath,
                                                color = Color(0xFFC4B5FD).copy(alpha = 0.88f * fadeAlpha),
                                                style = Stroke(
                                                    width = 2.8.dp.toPx(),
                                                    cap = StrokeCap.Round,
                                                    join = StrokeJoin.Round
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Separate Vertical Pills (Copy / Save / Share) next to the cutout
                val densityLocal = androidx.compose.ui.platform.LocalDensity.current
                val contourXs = result.normalizedContour.map {
                    val pt = proj.imageToScreen(
                        SelectableTextBox(
                            left = it.first * sourceWidth,
                            top = it.second * sourceHeight,
                            right = it.first * sourceWidth,
                            bottom = it.second * sourceHeight
                        )
                    )
                    pt.left
                }
                val contourYs = result.normalizedContour.map {
                    val pt = proj.imageToScreen(
                        SelectableTextBox(
                            left = it.first * sourceWidth,
                            top = it.second * sourceHeight,
                            right = it.first * sourceWidth,
                            bottom = it.second * sourceHeight
                        )
                    )
                    pt.top
                }
                val cutoutLeft = contourXs.minOrNull() ?: leftPx
                val cutoutRight = contourXs.maxOrNull() ?: (leftPx + widthPx)
                val cutoutTop = contourYs.minOrNull() ?: topPx
                val cutoutBottom = contourYs.maxOrNull() ?: (topPx + heightPx)

                val gapPx = with(densityLocal) { 10.dp.toPx() }
                val marginPx = with(densityLocal) { 16.dp.toPx() }
                val pillColW = with(densityLocal) { 96.dp.toPx() }
                val pillColH = with(densityLocal) { 128.dp.toPx() }
                val topSafePx = with(densityLocal) { 72.dp.toPx() }
                val bottomSafePx = stageH - with(densityLocal) { 72.dp.toPx() }

                val targetX = when {
                    cutoutRight + gapPx + pillColW <= stageW - marginPx -> cutoutRight + gapPx
                    cutoutLeft - gapPx - pillColW >= marginPx -> cutoutLeft - gapPx - pillColW
                    else -> (stageW - pillColW - marginPx).coerceAtLeast(marginPx)
                }
                val targetY = (((cutoutTop + cutoutBottom) * 0.5f) - pillColH * 0.5f)
                    .coerceIn(topSafePx, (bottomSafePx - pillColH).coerceAtLeast(topSafePx))

                val pillActions = listOf(
                    Triple(R.drawable.ic_ms_content_copy, R.string.viewer_cutout_copy, onCopy),
                    Triple(R.drawable.ic_ms_download, R.string.viewer_cutout_save, onMakeSticker),
                    Triple(R.drawable.ic_ms_share, R.string.viewer_cutout_share, onShare)
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier
                        .offset {
                            androidx.compose.ui.unit.IntOffset(
                                x = targetX.toInt(),
                                y = targetY.toInt()
                            )
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    pillActions.forEach { (iconRes, labelRes, action) ->
                        Surface(
                            onClick = action,
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            tonalElevation = 4.dp,
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }
                }
            } else if (isSegmenting) {
                CutoutWaitRipple(
                    center = tapPoint ?: Offset(stageW / 2f, stageH / 2f),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun CutoutWaitRipple(
    center: Offset,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val infiniteTransition = rememberInfiniteTransition(label = "cutout_wait_anim")
    val p1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = CubicBezierEasing(0.18f, 0.85f, 0.35f, 1f)),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple1"
    )
    val p2 = (p1 + 0.38f) % 1f
    Canvas(modifier = modifier) {
        val minR = 14.dp.toPx()
        val maxR = 138.dp.toPx()
        for (p in floatArrayOf(p1, p2)) {
            val r = minR + (maxR - minR) * p
            val alpha = (1f - p).coerceIn(0f, 1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.28f * alpha),
                        Color.Transparent
                    ),
                    center = center,
                    radius = r
                ),
                radius = r,
                center = center
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f * alpha),
                radius = r,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectCutoutDownloadSheet(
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
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_auto_fix_high),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = stringResource(R.string.viewer_cutout_sheet_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.viewer_cutout_sheet_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isDownloading) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.viewer_cutout_sheet_downloading),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${(progress * 100f).roundToInt().coerceIn(0, 100)}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        strokeCap = StrokeCap.Round
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onCancelDownload) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.viewer_ocr_sheet_not_now))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onStartDownload,
                        shape = ShapeFull
                    ) {
                        Text(stringResource(R.string.viewer_cutout_sheet_download))
                    }
                }
            }
        }
    }
}
