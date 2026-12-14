package com.inferno.gallery.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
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
    modifier: Modifier = Modifier
) {
    val active = isSegmenting || result != null
    AnimatedVisibility(
        visible = active,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
        modifier = modifier
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.54f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            val density = LocalDensity.current
            val stageW = with(density) { maxWidth.toPx() }
            val stageH = with(density) { maxHeight.toPx() }

            // Edge-to-edge scanning beam while EdgeSAM runs or right on cutout reveal
            val sweepTransition = rememberInfiniteTransition(label = "edgeToEdgeSweep")
            val sweepProgress by sweepTransition.animateFloat(
                initialValue = -0.35f,
                targetValue = 1.35f,
                animationSpec = infiniteRepeatable(
                    animation = tween(850, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "edgeSweepProgress"
            )
            if (isSegmenting && result == null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val beamW = size.width * 0.45f
                    val startX = size.width * sweepProgress - beamW * 0.5f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0x2867E8F9),
                                Color(0x88FFFFFF),
                                Color(0x33C4B5FD),
                                Color.Transparent
                            ),
                            start = Offset(startX, 0f),
                            end = Offset(startX + beamW, size.height * 0.28f)
                        )
                    )
                }
            }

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
                    targetValue = 1.055f,
                    animationSpec = tween(260),
                    label = "cutoutLiftScale"
                )

                val cometTransition = rememberInfiniteTransition(label = "cutoutComet")
                val cometPhase by cometTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1700, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "cutoutCometPhase"
                )

                val imageBitmap = remember(result.cutoutBitmap) {
                    result.cutoutBitmap.asImageBitmap()
                }

                // Lifted cutout bitmap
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
                            shadowElevation = 22f
                        }
                ) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Thin continuous gapless gradient outline + orbiting comet highlight
                if (result.normalizedContour.size >= 6) {
                    val baseBrush = remember(leftPx, topPx, widthPx, heightPx) {
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF67E8F9),
                                Color(0xFFA8C7FA),
                                Color(0xFFC4B5FD),
                                Color(0xFF67E8F9)
                            ),
                            start = Offset(leftPx, topPx),
                            end = Offset(leftPx + widthPx, topPx + heightPx),
                            tileMode = TileMode.Clamp
                        )
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val path = Path()
                        result.normalizedContour.forEachIndexed { idx, (nx, ny) ->
                            val pt = proj.imageToScreen(
                                SelectableTextBox(
                                    left = nx * sourceWidth,
                                    top = ny * sourceHeight,
                                    right = nx * sourceWidth,
                                    bottom = ny * sourceHeight
                                )
                            )
                            val sx = pt.left
                            val sy = pt.top
                            if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
                        }
                        path.close()

                        // Continuous 1.6dp gradient stroke (no gaps)
                        drawPath(
                            path = path,
                            brush = baseBrush,
                            style = Stroke(
                                width = 1.6.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )

                        // Traveling bright highlight pulse orbiting along the perimeter
                        val measure = PathMeasure()
                        measure.setPath(path, forceClosed = true)
                        val totalLen = measure.length
                        if (totalLen > 1f) {
                            val segLen = totalLen * 0.22f
                            val startD = cometPhase * totalLen
                            val endD = startD + segLen
                            val pulsePath = Path()
                            if (endD <= totalLen) {
                                measure.getSegment(startD, endD, pulsePath, startWithMoveTo = true)
                            } else {
                                measure.getSegment(startD, totalLen, pulsePath, startWithMoveTo = true)
                                measure.getSegment(0f, endD - totalLen, pulsePath, startWithMoveTo = false)
                            }
                            drawPath(
                                path = pulsePath,
                                color = Color.White.copy(alpha = 0.92f),
                                style = Stroke(
                                    width = 2.1.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }

                // Floating Action Pill (anchored above or below the cutout)
                val pillTopPx = if (topPx > with(density) { 128.dp.toPx() }) {
                    (topPx - with(density) { 72.dp.toPx() }).coerceAtLeast(with(density) { 48.dp.toPx() })
                } else {
                    (topPx + heightPx + with(density) { 14.dp.toPx() }).coerceAtMost(stageH - with(density) { 120.dp.toPx() })
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset { IntOffset(0, pillTopPx.roundToInt()) }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Surface(
                        shape = ShapeFull,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shadowElevation = 8.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onCopy,
                                shape = ShapeFull,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text(
                                    text = stringResource(R.string.viewer_cutout_copy),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            TextButton(
                                onClick = onMakeSticker,
                                shape = ShapeFull,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.viewer_cutout_sticker),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TextButton(
                                onClick = onShare,
                                shape = ShapeFull,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.viewer_cutout_share),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    FilterChip(
                        selected = whiteStickerBorder,
                        onClick = onToggleWhiteBorder,
                        shape = ShapeFull,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        label = {
                            Text(
                                text = stringResource(R.string.viewer_cutout_sticker_border),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }
            }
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
