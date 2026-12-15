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
        val backdropAlpha by animateFloatAsState(
            targetValue = if (result != null) 0.54f else 0.08f,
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

                // Option B2: Velvet Pastel Rim (1450ms) + Soft 1-shot Inner Bloom
                val innerBloomProgress = remember(result) { Animatable(0f) }
                val edgeDrawProgress = remember(result) { Animatable(0f) }
                LaunchedEffect(result) {
                    edgeDrawProgress.snapTo(0f)
                    innerBloomProgress.snapTo(0f)
                    edgeDrawProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 1450,
                            easing = CubicBezierEasing(0.45f, 0.05f, 0.55f, 0.95f)
                        )
                    )
                    innerBloomProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 650,
                            easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
                        )
                    )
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

                // Velvet Pastel Rim (soft outer aura + rounded inner stroke) tracing point-to-point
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
                        val path = Path()
                        if (screenPts.size >= 3) {
                            val n = screenPts.size
                            val startMid = Offset(
                                (screenPts[n - 1].x + screenPts[0].x) * 0.5f,
                                (screenPts[n - 1].y + screenPts[0].y) * 0.5f
                            )
                            path.moveTo(startMid.x, startMid.y)
                            for (i in 0 until n) {
                                val curr = screenPts[i]
                                val next = screenPts[(i + 1) % n]
                                val midX = (curr.x + next.x) * 0.5f
                                val midY = (curr.y + next.y) * 0.5f
                                path.quadraticTo(curr.x, curr.y, midX, midY)
                            }
                            path.close()
                        }

                        val progress = edgeDrawProgress.value.coerceIn(0f, 1f)
                        val drawTarget = if (progress >= 0.999f) {
                            path
                        } else if (progress > 0f) {
                            val measure = PathMeasure()
                            measure.setPath(path, forceClosed = true)
                            val totalLen = measure.length
                            if (totalLen > 1f) {
                                Path().also { measure.getSegment(0f, totalLen * progress, it, startWithMoveTo = true) }
                            } else null
                        } else null

                        if (drawTarget != null) {
                            // Soft outer diffused halo
                            drawPath(
                                path = drawTarget,
                                color = Color(0x55C4B5FD),
                                style = Stroke(
                                    width = 6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                            // Velvet pastel core
                            drawPath(
                                path = drawTarget,
                                color = Color(0xE0C4B5FD),
                                style = Stroke(
                                    width = 2.8.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }

                // Option B Bottom Thumb Dock: Segmented Cutout | Sticker switch + Copy / Sticker / Share
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Surface(
                        shape = ShapeFull,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = ShapeFull,
                                color = if (!whiteStickerBorder) MaterialTheme.colorScheme.inverseSurface else Color.Transparent,
                                modifier = Modifier.clickable { if (whiteStickerBorder) onToggleWhiteBorder() }
                            ) {
                                Text(
                                    text = stringResource(R.string.viewer_cutout_mode_cutout),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (!whiteStickerBorder) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                shape = ShapeFull,
                                color = if (whiteStickerBorder) MaterialTheme.colorScheme.inverseSurface else Color.Transparent,
                                modifier = Modifier.clickable { if (!whiteStickerBorder) onToggleWhiteBorder() }
                            ) {
                                Text(
                                    text = stringResource(R.string.viewer_cutout_sticker),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (whiteStickerBorder) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
                        shadowElevation = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onCopy,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = stringResource(R.string.viewer_cutout_copy),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Button(
                                onClick = onMakeSticker,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = stringResource(R.string.viewer_cutout_save),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Button(
                                onClick = onShare,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = stringResource(R.string.viewer_cutout_share),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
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
