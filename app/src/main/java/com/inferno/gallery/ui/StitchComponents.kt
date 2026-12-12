@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.inferno.gallery.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.exifinterface.media.ExifInterface
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.inferno.gallery.R
import com.inferno.gallery.ui.components.PhotonAsyncImage
import com.inferno.gallery.ui.studios.StudioBackdropCanvas
import com.inferno.gallery.ui.studios.StudioBackdropOrientation
import com.inferno.gallery.ui.studios.StudioBackdropPaint
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeEdgeTop
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun readExifOrientedDimensions(context: Context, uri: Uri): Pair<Int, Int>? {
    return try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
        val rawW = opts.outWidth
        val rawH = opts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        val exifOrientation = context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_TRANSVERSE -> Pair(rawH, rawW)

            else -> Pair(rawW, rawH)
        }
    } catch (_: Exception) {
        null
    }
}

// ── StitchPreview ─────────────────────────────────────────────────────────────

@Composable
internal fun StitchPreview(
    items: List<StitchItem>,
    orientation: StitchOrientation,
    style: StitchStyle,
    spacingDp: Float,
    outerMarginDp: Float,
    cornerRadiusDp: Float,
    borderWidthDp: Float,
    background: StitchBackground,
    alignment: StitchAlignment,
    scaleMode: StitchScaleMode,
    selectedClipIndex: Int,
    onSelectClip: (Int) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    // Decode EXIF-corrected natural dimensions for every URI
    val itemBaseDims = remember { mutableStateMapOf<Uri, Pair<Int, Int>>() }
    LaunchedEffect(items) {
        withContext(Dispatchers.IO) {
            items.forEach { item ->
                if (!itemBaseDims.containsKey(item.uri)) {
                    itemBaseDims[item.uri] = readExifOrientedDimensions(context, item.uri) ?: Pair(1000, 1000)
                }
            }
        }
    }

    val safeGap by animateDpAsState(spacingDp.dp, MotionTokens.snappySpring(), label = "stitchGap")
    val safeMargin by animateDpAsState(outerMarginDp.dp, MotionTokens.snappySpring(), label = "stitchMargin")
    val safeCorner by animateDpAsState(cornerRadiusDp.dp, MotionTokens.snappySpring(), label = "stitchCorner")

    var contentWidthPx by remember { mutableFloatStateOf(0f) }
    var contentHeightPx by remember { mutableFloatStateOf(0f) }
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }

    val fitMarginPx = with(density) { 24.dp.toPx() }
    val availW = (viewportWidthPx - fitMarginPx).coerceAtLeast(10f)
    val availH = (viewportHeightPx - fitMarginPx).coerceAtLeast(10f)

    val fitScale = remember(contentWidthPx, contentHeightPx, availW, availH) {
        if (contentWidthPx > 0f && contentHeightPx > 0f) {
            minOf(availW / contentWidthPx, availH / contentHeightPx, 1.0f)
        } else 1.0f
    }

    val minAllowedScale = minOf(fitScale * 0.4f, 0.05f)
    val maxAllowedScale = 5.0f

    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var hasInitializedFit by remember { mutableStateOf(false) }

    val animScope = rememberCoroutineScope()
    var animJob by remember { mutableStateOf<Job?>(null) }

    fun animateTo(targetScale: Float, targetX: Float = 0f, targetY: Float = 0f) {
        animJob?.cancel()
        animJob = animScope.launch {
            launch {
                animate(
                    initialValue = scale,
                    targetValue = targetScale,
                    animationSpec = MotionTokens.gentleSpring()
                ) { v, _ -> scale = v }
            }
            launch {
                animate(
                    initialValue = offsetX,
                    targetValue = targetX,
                    animationSpec = MotionTokens.gentleSpring()
                ) { v, _ -> offsetX = v }
            }
            launch {
                animate(
                    initialValue = offsetY,
                    targetValue = targetY,
                    animationSpec = MotionTokens.gentleSpring()
                ) { v, _ -> offsetY = v }
            }
        }
    }

    LaunchedEffect(fitScale, orientation, items.size) {
        if (fitScale > 0.001f && fitScale < 1.0f) {
            if (!hasInitializedFit || abs(scale - fitScale) < 0.05f) {
                scale = fitScale
                offsetX = 0f
                offsetY = 0f
                hasInitializedFit = true
            }
        } else if (!hasInitializedFit && fitScale >= 1.0f) {
            hasInitializedFit = true
        }
    }

    // Precompute effective rotated dimensions per clip for FIT scaling
    val effectiveDims = remember(items, itemBaseDims.toMap()) {
        items.map { item ->
            val (bw, bh) = itemBaseDims[item.uri] ?: Pair(1000, 1000)
            if (item.rotation % 180 != 0) Pair(bh, bw) else Pair(bw, bh)
        }
    }
    val maxCrossDim = remember(effectiveDims, orientation) {
        if (orientation == StitchOrientation.VERTICAL) {
            (effectiveDims.maxOfOrNull { it.first } ?: 1000).coerceAtLeast(1)
        } else {
            (effectiveDims.maxOfOrNull { it.second } ?: 1000).coerceAtLeast(1)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .pointerInput(items, orientation, fitScale) {
                detectTapGestures(
                    onDoubleTap = { centroid ->
                        val isNearFit = abs(scale - fitScale) < 0.05f
                        if (isNearFit || scale < 0.95f) {
                            val targetScale = 1.0f
                            val focalX = centroid.x - viewportWidthPx / 2f
                            val focalY = centroid.y - viewportHeightPx / 2f
                            val effectiveZoom = if (scale > 0f) targetScale / scale else 1f
                            val targetX = (offsetX - focalX) * effectiveZoom + focalX
                            val targetY = (offsetY - focalY) * effectiveZoom + focalY

                            val scaledW = contentWidthPx * targetScale
                            val scaledH = contentHeightPx * targetScale
                            val maxX = maxOf(0f, (scaledW - viewportWidthPx) / 2f)
                            val maxY = maxOf(0f, (scaledH - viewportHeightPx) / 2f)

                            animateTo(
                                targetScale,
                                if (scaledW <= viewportWidthPx) 0f else targetX.coerceIn(-maxX, maxX),
                                if (scaledH <= viewportHeightPx) 0f else targetY.coerceIn(-maxY, maxY)
                            )
                        } else {
                            animateTo(fitScale, 0f, 0f)
                        }
                    }
                )
            }
            .pointerInput(items, orientation, fitScale, contentWidthPx, contentHeightPx) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var accumulatedZoom = 1f
                    var accumulatedPan = Offset.Zero
                    val touchSlop = viewConfiguration.touchSlop
                    var pastTouchSlop = false
                    val velocityTracker = VelocityTracker()
                    var pointerCount = 0

                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        pointerCount = maxOf(pointerCount, pressed.size)

                        if (pressed.size == 1) {
                            velocityTracker.addPointerInputChange(pressed[0])
                        }

                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (!pastTouchSlop) {
                            accumulatedZoom *= zoomChange
                            accumulatedPan += panChange
                            val centroidSize = event.calculateCentroidSize(useCurrent = false)
                            val zoomMotion = abs(1 - accumulatedZoom) * centroidSize
                            val panMotion = accumulatedPan.getDistance()
                            if (zoomMotion > touchSlop || panMotion > touchSlop || pressed.size >= 2) {
                                pastTouchSlop = true
                            }
                        }

                        if (pastTouchSlop && (zoomChange != 1f || panChange != Offset.Zero || pressed.size >= 2)) {
                            animJob?.cancel()
                            val centroid = event.calculateCentroid(useCurrent = false)
                            val oldScale = scale
                            val newScale = (oldScale * zoomChange).coerceIn(minAllowedScale, maxAllowedScale)
                            val effectiveZoom = if (oldScale > 0f) newScale / oldScale else 1f

                            val focalX = centroid.x - viewportWidthPx / 2f
                            val focalY = centroid.y - viewportHeightPx / 2f

                            val newX = (offsetX - focalX) * effectiveZoom + focalX + panChange.x
                            val newY = (offsetY - focalY) * effectiveZoom + focalY + panChange.y

                            val scaledW = contentWidthPx * newScale
                            val scaledH = contentHeightPx * newScale
                            val maxX = maxOf(0f, (scaledW - viewportWidthPx) / 2f)
                            val maxY = maxOf(0f, (scaledH - viewportHeightPx) / 2f)

                            scale = newScale
                            offsetX = if (scaledW <= viewportWidthPx) 0f else newX.coerceIn(-maxX - 80f, maxX + 80f)
                            offsetY = if (scaledH <= viewportHeightPx) 0f else newY.coerceIn(-maxY - 80f, maxY + 80f)

                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })

                    if (scale < fitScale * 0.98f) {
                        animateTo(fitScale, 0f, 0f)
                    } else if (scale > maxAllowedScale) {
                        animateTo(maxAllowedScale, offsetX, offsetY)
                    } else {
                        val scaledW = contentWidthPx * scale
                        val scaledH = contentHeightPx * scale
                        val maxX = maxOf(0f, (scaledW - viewportWidthPx) / 2f)
                        val maxY = maxOf(0f, (scaledH - viewportHeightPx) / 2f)

                        if (pointerCount == 1 && (scaledW > viewportWidthPx || scaledH > viewportHeightPx)) {
                            val velocity = velocityTracker.calculateVelocity()
                            val flingFactor = 0.25f
                            animateTo(
                                scale,
                                (offsetX + velocity.x * flingFactor).coerceIn(-maxX, maxX),
                                (offsetY + velocity.y * flingFactor).coerceIn(-maxY, maxY)
                            )
                        } else {
                            val clampedX = if (scaledW <= viewportWidthPx) 0f else offsetX.coerceIn(-maxX, maxX)
                            val clampedY = if (scaledH <= viewportHeightPx) 0f else offsetY.coerceIn(-maxY, maxY)
                            if (clampedX != offsetX || clampedY != offsetY) {
                                animateTo(scale, clampedX, clampedY)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        viewportWidthPx = with(density) { maxWidth.toPx() }
        viewportHeightPx = with(density) { maxHeight.toPx() }

        val filmSidePad = if (style == StitchStyle.FILM && orientation == StitchOrientation.VERTICAL) 16.dp else 0.dp
        val filmVertPad = if (style == StitchStyle.FILM && orientation == StitchOrientation.HORIZONTAL) 16.dp else 0.dp
        val clampedGap = safeGap.coerceAtLeast(0.dp)
        val clampedMargin = safeMargin.coerceAtLeast(0.dp)
        val clampedCorner = safeCorner.coerceAtLeast(0.dp)

        val artboardBaseModifier = Modifier
            .align(Alignment.Center)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offsetX
                translationY = offsetY
            }
            .let { mod ->
                if (orientation == StitchOrientation.VERTICAL) {
                    mod.width(maxWidth).wrapContentHeight(unbounded = true)
                } else {
                    mod.height(maxHeight).wrapContentWidth(unbounded = true)
                }
            }
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .onSizeChanged {
                if (it.width > 0) contentWidthPx = it.width.toFloat()
                if (it.height > 0) contentHeightPx = it.height.toFloat()
            }

        Box(modifier = artboardBaseModifier) {
            StitchBackdropCanvas(
                background = background,
                isFilmStyle = style == StitchStyle.FILM,
                orientation = orientation,
                modifier = Modifier.matchParentSize()
            )

            val contentPadding = PaddingValues(
                start = clampedMargin + filmSidePad,
                end = clampedMargin + filmSidePad,
                top = clampedMargin + filmVertPad,
                bottom = clampedMargin + filmVertPad
            )

            if (orientation == StitchOrientation.VERTICAL) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(contentPadding),
                    verticalArrangement = Arrangement.spacedBy(clampedGap),
                    horizontalAlignment = when (alignment) {
                        StitchAlignment.START -> Alignment.Start
                        StitchAlignment.CENTER -> Alignment.CenterHorizontally
                        StitchAlignment.END -> Alignment.End
                    }
                ) {
                    items.forEachIndexed { idx, item ->
                        val (effW, effH) = effectiveDims[idx]
                        val crossFraction = if (scaleMode == StitchScaleMode.FIT) {
                            (effW.toFloat() / maxCrossDim.toFloat()).coerceIn(0.25f, 1f)
                        } else 1f
                        StitchPreviewClipCard(
                            item = item,
                            effWidth = effW,
                            effHeight = effH,
                            orientation = orientation,
                            style = style,
                            cornerRadiusDp = clampedCorner,
                            borderWidthDp = borderWidthDp,
                            isSelected = idx == selectedClipIndex,
                            onClick = { onSelectClip(idx) },
                            modifier = Modifier.fillMaxWidth(crossFraction)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxHeight().padding(contentPadding),
                    horizontalArrangement = Arrangement.spacedBy(clampedGap),
                    verticalAlignment = when (alignment) {
                        StitchAlignment.START -> Alignment.Top
                        StitchAlignment.CENTER -> Alignment.CenterVertically
                        StitchAlignment.END -> Alignment.Bottom
                    }
                ) {
                    items.forEachIndexed { idx, item ->
                        val (effW, effH) = effectiveDims[idx]
                        val crossFraction = if (scaleMode == StitchScaleMode.FIT) {
                            (effH.toFloat() / maxCrossDim.toFloat()).coerceIn(0.25f, 1f)
                        } else 1f
                        StitchPreviewClipCard(
                            item = item,
                            effWidth = effW,
                            effHeight = effH,
                            orientation = orientation,
                            style = style,
                            cornerRadiusDp = clampedCorner,
                            borderWidthDp = borderWidthDp,
                            isSelected = idx == selectedClipIndex,
                            onClick = { onSelectClip(idx) },
                            modifier = Modifier.fillMaxHeight(crossFraction)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun StitchPreviewClipCard(
    item: StitchItem,
    effWidth: Int,
    effHeight: Int,
    orientation: StitchOrientation,
    style: StitchStyle,
    cornerRadiusDp: Dp,
    borderWidthDp: Float,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(cornerRadiusDp)
    val keepFrac = (1f - item.trimStart - item.trimEnd).coerceIn(0.4f, 1f)
    val rotRatio = effWidth.toFloat() / effHeight.coerceAtLeast(1).toFloat()
    val trimmedRatio = if (orientation == StitchOrientation.VERTICAL) {
        (rotRatio / keepFrac).coerceAtLeast(0.1f)
    } else {
        (rotRatio * keepFrac).coerceAtLeast(0.1f)
    }

    val isPolaroid = style == StitchStyle.POLAROID
    val isElevated = style == StitchStyle.SHADOW_CARDS

    val outerMod = modifier
        .then(
            if (isElevated || isPolaroid) {
                Modifier
                    .shadow(if (isElevated) 8.dp else 4.dp, shape, clip = false)
                    .background(Color.White, shape)
                    .padding(
                        start = borderWidthDp.coerceAtLeast(if (isPolaroid) 4f else 0f).dp,
                        top = borderWidthDp.coerceAtLeast(if (isPolaroid) 4f else 0f).dp,
                        end = borderWidthDp.coerceAtLeast(if (isPolaroid) 4f else 0f).dp,
                        bottom = if (isPolaroid) (borderWidthDp.coerceAtLeast(4f) * 2.8f).dp else borderWidthDp.coerceAtLeast(0f).dp
                    )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .then(
            if (!isPolaroid && !isElevated && borderWidthDp > 0.2f) {
                Modifier.border(borderWidthDp.dp, Color.White, shape)
            } else Modifier
        )
        .border(
            width = if (isSelected) 2.5.dp else 0.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
            shape = shape
        )
        .clickable(onClick = onClick)

    Box(
        modifier = outerMod.then(
            if (orientation == StitchOrientation.VERTICAL) {
                Modifier.aspectRatio(trimmedRatio)
            } else {
                Modifier.aspectRatio(trimmedRatio, matchHeightConstraintsFirst = true)
            }
        ),
        contentAlignment = Alignment.Center
    ) {
        val trimShiftFraction = (item.trimEnd - item.trimStart) * 0.5f
        val scaleForTrim = 1f / keepFrac
        val swapsAxes = (item.rotation % 180) != 0

        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(item.uri)
                .size(1200, 2400)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .layout { measurable, constraints ->
                    val w = constraints.maxWidth
                    val h = constraints.maxHeight
                    val untrimmedW = if (orientation == StitchOrientation.HORIZONTAL) (w * scaleForTrim).roundToInt() else w
                    val untrimmedH = if (orientation == StitchOrientation.VERTICAL) (h * scaleForTrim).roundToInt() else h
                    val childW = if (swapsAxes) untrimmedH else untrimmedW
                    val childH = if (swapsAxes) untrimmedW else untrimmedH
                    val placeable = measurable.measure(Constraints.fixed(childW.coerceAtLeast(1), childH.coerceAtLeast(1)))
                    layout(w, h) {
                        val shiftX = if (orientation == StitchOrientation.HORIZONTAL) (trimShiftFraction * untrimmedW) else 0f
                        val shiftY = if (orientation == StitchOrientation.VERTICAL) (trimShiftFraction * untrimmedH) else 0f
                        placeable.placeRelativeWithLayer(
                            x = (w - placeable.width) / 2,
                            y = (h - placeable.height) / 2
                        ) {
                            rotationZ = item.rotation.toFloat()
                            scaleX = if (item.flipHorizontal) -1f else 1f
                            translationX = shiftX
                            translationY = shiftY
                        }
                    }
                }
        )
    }
}

// ── Backdrop & Style Mini-Preview Canvases ────────────────────────────────────

@Composable
internal fun StitchBackdropCanvas(
    background: StitchBackground,
    isFilmStyle: Boolean,
    orientation: StitchOrientation,
    modifier: Modifier = Modifier
) {
    StudioBackdropCanvas(
        paint = background.toStudioPaint(),
        isFilmStyle = isFilmStyle,
        orientation = if (orientation == StitchOrientation.VERTICAL) {
            StudioBackdropOrientation.VERTICAL
        } else {
            StudioBackdropOrientation.HORIZONTAL
        },
        modifier = modifier
    )
}

internal fun StitchBackground.toStudioPaint(): StudioBackdropPaint = when (this) {
    is StitchBackground.Solid -> StudioBackdropPaint.Solid(color)
    is StitchBackground.Gradient -> StudioBackdropPaint.Gradient(start, end)
    is StitchBackground.Pattern -> StudioBackdropPaint.Pattern(baseColor, dotColor, isGrid)
}

@Composable
internal fun StitchStyleMiniPreview(
    style: StitchStyle,
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    val fg = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.8.dp.toPx())
        when (style) {
            StitchStyle.SEAMLESS -> {
                drawRect(fg, Offset(w * 0.25f, 3f), Size(w * 0.5f, h - 6f), style = stroke)
                drawLine(fg.copy(alpha = 0.5f), Offset(w * 0.25f, h * 0.5f), Offset(w * 0.75f, h * 0.5f), strokeWidth = 1.4.dp.toPx())
            }

            StitchStyle.MODERN -> {
                drawRoundRect(fg, Offset(w * 0.22f, 2f), Size(w * 0.56f, h * 0.42f), CornerRadius(7f, 7f), style = stroke)
                drawRoundRect(fg, Offset(w * 0.22f, h * 0.54f), Size(w * 0.56f, h * 0.42f), CornerRadius(7f, 7f), style = stroke)
            }

            StitchStyle.FILM -> {
                drawRoundRect(fg, Offset(4f, 2f), Size(w - 8f, h - 4f), CornerRadius(4f, 4f), style = stroke)
                for (i in 0..3) {
                    val y = 8f + i * ((h - 16f) / 3.2f)
                    drawCircle(fg, radius = 2f, center = Offset(9f, y))
                    drawCircle(fg, radius = 2f, center = Offset(w - 9f, y))
                }
            }

            StitchStyle.POLAROID -> {
                drawRoundRect(fg, Offset(w * 0.2f, 2f), Size(w * 0.6f, h - 4f), CornerRadius(5f, 5f), style = stroke)
                drawRect(fg.copy(alpha = 0.35f), Offset(w * 0.28f, h * 0.14f), Size(w * 0.44f, h * 0.28f))
                drawRect(fg.copy(alpha = 0.35f), Offset(w * 0.28f, h * 0.52f), Size(w * 0.44f, h * 0.28f))
            }

            StitchStyle.SHADOW_CARDS -> {
                drawRoundRect(fg.copy(alpha = 0.35f), Offset(w * 0.24f + 4f, 6f), Size(w * 0.52f, h * 0.38f), CornerRadius(8f, 8f), style = stroke)
                drawRoundRect(fg, Offset(w * 0.22f, 3f), Size(w * 0.52f, h * 0.38f), CornerRadius(8f, 8f), style = stroke)
                drawRoundRect(fg, Offset(w * 0.22f, h * 0.54f), Size(w * 0.52f, h * 0.38f), CornerRadius(8f, 8f), style = stroke)
            }
        }
    }
}

// ── ReorderableThumbnailStrip ─────────────────────────────────────────────────

@Composable
internal fun ReorderableThumbnailStrip(
    items: List<StitchItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onReorder: (from: Int, to: Int) -> Unit,
    onRemove: (index: Int) -> Unit,
    onAddMore: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var targetIndex by remember { mutableIntStateOf(0) }

    val itemCentersX = remember { mutableStateMapOf<Int, Float>() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val isDragging = draggingIndex == index
            val isSelected = index == selectedIndex

            val liftElevation by animateDpAsState(
                targetValue = if (isDragging) 10.dp else 0.dp,
                animationSpec = MotionTokens.snappySpring(),
                label = "stitchThumbElevation"
            )
            val liftScale by animateFloatAsState(
                targetValue = if (isDragging) 1.1f else 1f,
                animationSpec = MotionTokens.snappySpring(),
                label = "stitchThumbScale"
            )
            val removeBadgeAlpha by animateFloatAsState(
                targetValue = if (isDragging) 0f else 1f,
                animationSpec = MotionTokens.snappySpring(),
                label = "removeBadgeAlpha"
            )

            Box(
                modifier = Modifier
                    .size(72.dp)
                    .onGloballyPositioned { coords ->
                        itemCentersX[index] = coords.positionInRoot().x + coords.size.width / 2f
                    }
                    .graphicsLayer {
                        scaleX = liftScale
                        scaleY = liftScale
                        translationX = if (isDragging) dragOffsetX else 0f
                        shadowElevation = liftElevation.toPx()
                    }
                    .zIndex(if (isDragging) 10f else 0f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        width = if (isDragging || isSelected) 2.5.dp else 0.dp,
                        color = if (isDragging || isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable(enabled = !isDragging) { onSelect(index) }
                    .pointerInput(index, items.size) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { _ ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                draggingIndex = index
                                dragOffsetX = 0f
                                targetIndex = index
                            },
                            onDrag = { _, delta ->
                                dragOffsetX += delta.x
                                val currentCentreX = (itemCentersX[index] ?: 0f) + dragOffsetX
                                val newTarget = itemCentersX.entries
                                    .minByOrNull { abs(it.value - currentCentreX) }
                                    ?.key ?: index
                                if (newTarget != targetIndex) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    targetIndex = newTarget
                                }
                            },
                            onDragEnd = {
                                val from = draggingIndex
                                draggingIndex = null
                                dragOffsetX = 0f
                                if (from != null) {
                                    val to = targetIndex.coerceIn(0, items.size - 1)
                                    if (from != to) onReorder(from, to)
                                }
                            },
                            onDragCancel = {
                                draggingIndex = null
                                dragOffsetX = 0f
                            }
                        )
                    }
            ) {
                PhotonAsyncImage(
                    data = item.uri,
                    contentDescription = stringResource(R.string.stitch_clip_index, index + 1),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    width = 160,
                    height = 160
                )

                Surface(
                    modifier = Modifier
                        .padding(start = 4.dp, top = 4.dp)
                        .size(20.dp)
                        .align(Alignment.TopStart),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 4.dp, top = 4.dp)
                        .size(20.dp)
                        .graphicsLayer { alpha = removeBadgeAlpha }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f))
                        .clickable(enabled = !isDragging) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRemove(index)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                        contentDescription = stringResource(R.string.action_remove),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAddMore()
                }
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_add),
                    contentDescription = stringResource(R.string.stitch_cd_add_photos),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.action_add),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

// ── Layout Control Pills ──────────────────────────────────────────────────────

@Composable
internal fun StitchPillOption(
    selected: Boolean,
    label: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        shape = ShapeFull,
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.height(34.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun StitchIconPillOption(
    selected: Boolean,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        shape = ShapeFull,
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.height(32.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(imageVector = icon, contentDescription = contentDescription, modifier = Modifier.size(18.dp))
        }
    }
}

// ── SaveOptionsSheet ──────────────────────────────────────────────────────────

@Composable
internal fun SaveOptionsSheet(
    onDismiss: () -> Unit,
    onSave: (format: String) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = ShapeEdgeTop,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.stitch_export_sheet_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.stitch_export_sheet_sub),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            SaveFormatCard(
                label = "JPEG",
                description = stringResource(R.string.stitch_export_jpg_desc),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSave("JPEG")
                }
            )
            SaveFormatCard(
                label = "PNG",
                description = stringResource(R.string.stitch_export_png_desc),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSave("PNG")
                }
            )
            SaveFormatCard(
                label = "PDF",
                description = stringResource(R.string.stitch_export_pdf_desc),
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSave("PDF")
                }
            )
        }
    }
}

@Composable
internal fun SaveFormatCard(
    label: String,
    description: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = ShapeLarge,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .scale(if (isPressed) 0.96f else 1f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

// ── EXIF-Aware Decode + Clip Transform & Render Export ────────────────────────

internal fun decodeTransformedClipBitmap(
    context: Context,
    item: StitchItem,
    reqWidth: Int,
    reqHeight: Int,
    orientation: StitchOrientation
): Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(item.uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
        val origW = options.outWidth
        val origH = options.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sample = 1
        while (origW / (sample * 2) >= reqWidth && origH / (sample * 2) >= reqHeight) {
            sample *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = context.contentResolver.openInputStream(item.uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        val exifOrientation = context.contentResolver.openInputStream(item.uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix()
        when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        if (item.rotation != 0) {
            matrix.postRotate(item.rotation.toFloat())
        }
        if (item.flipHorizontal) {
            matrix.postScale(-1f, 1f)
        }

        val oriented = if (!matrix.isIdentity) {
            val bmp = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (bmp != raw) raw.recycle()
            bmp
        } else raw

        // Apply start/end screenshot bar trim
        val hasTrim = item.trimStart > 0.002f || item.trimEnd > 0.002f
        if (!hasTrim) return oriented

        val w = oriented.width
        val h = oriented.height
        val cropRect = if (orientation == StitchOrientation.VERTICAL) {
            val topPx = (h * item.trimStart).roundToInt().coerceIn(0, h - 10)
            val botPx = (h * (1f - item.trimEnd)).roundToInt().coerceIn(topPx + 10, h)
            Bitmap.createBitmap(oriented, 0, topPx, w, (botPx - topPx).coerceAtLeast(1))
        } else {
            val leftPx = (w * item.trimStart).roundToInt().coerceIn(0, w - 10)
            val rightPx = (w * (1f - item.trimEnd)).roundToInt().coerceIn(leftPx + 10, w)
            Bitmap.createBitmap(oriented, leftPx, 0, (rightPx - leftPx).coerceAtLeast(1), h)
        }
        if (cropRect != oriented) oriented.recycle()
        cropRect
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Log.e("StitchScreen", "Failed to decode a clip bitmap", e)
        null
    }
}
