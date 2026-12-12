package com.inferno.gallery.ui

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.BitmapImage
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.toBitmap
import com.inferno.gallery.R
import com.inferno.gallery.data.MotionPhotoInfo
import com.inferno.gallery.ui.components.MotionPhotoPlayerOverlay
import com.inferno.gallery.ui.components.SelectableOcrWord
import com.inferno.gallery.ui.components.SelectableTextBox
import com.inferno.gallery.ui.components.TileBasedDeepZoomOverlay
import com.inferno.gallery.ui.components.ViewerTextSelectionOverlay
import com.inferno.gallery.ui.components.computeOcrStageProjection
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.utils.UltraHdrHelper
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun DetailImagePage(
    item: GalleryItem,
    page: Int,
    parentWidth: Float,
    parentHeight: Float,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    request: ImageRequest,
    zoom: DetailZoomState,
    pagerState: PagerState,
    showUi: Boolean,
    onShowUiChange: (Boolean) -> Unit,
    showInfoCard: Boolean,
    onShowInfoCardChange: (Boolean) -> Unit,
    isFilmstripOverview: Boolean,
    onFilmstripOverviewChange: (Boolean) -> Unit,
    isMotionPlaying: Boolean,
    onMotionPlayingChange: (Boolean) -> Unit,
    isMotionLooping: Boolean,
    onMotionLoopingChange: (Boolean) -> Unit,
    currentScale: Float,
    onCurrentScaleChange: (Float) -> Unit,
    motionPhotoInfo: MotionPhotoInfo?,
    extractedMotionVideo: java.io.File?,
    textSelectionModeActive: Boolean,
    onTextSelectionModeChange: (Boolean) -> Unit,
    textSelectionRange: IntRange?,
    onTextSelectionRangeChange: (IntRange?) -> Unit,
    isDraggingTextSelection: Boolean,
    onDraggingTextSelectionChange: (Boolean) -> Unit,
    textSelectionOwnerMediaId: String?,
    onTextSelectionOwnerMediaIdChange: (String?) -> Unit,
    selectableOcrWords: List<com.inferno.gallery.ui.components.SelectableOcrWord>,
    onSelectableOcrWordsChange: (List<com.inferno.gallery.ui.components.SelectableOcrWord>) -> Unit,
    selectableOcrImageSize: androidx.compose.ui.geometry.Size?,
    onSelectableOcrImageSizeChange: (androidx.compose.ui.geometry.Size?) -> Unit,
    activeHighlight: String?,
    onActiveHighlightChange: (String?) -> Unit,
    highlightOverlayVisible: Boolean,
    onHighlightOverlayVisibleChange: (Boolean) -> Unit,
    highlightSpotlightVisible: Boolean,
    onHighlightSpotlightVisibleChange: (Boolean) -> Unit,
    highlightRects: List<android.graphics.Rect>,
    highlightImageSize: androidx.compose.ui.geometry.Size?,
    highlightOwnerMediaId: String?,
    ultraHdrMap: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Boolean>,
    pagerScale: Float,
    pagerAlpha: Float,
    animRotation: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    coroutineScope: CoroutineScope,
    context: Context,
    resources: Resources
) {
    val textOverlayHaptic = LocalHapticFeedback.current
    val latestTextSelectionActive by rememberUpdatedState(
        textSelectionModeActive && textSelectionOwnerMediaId == item.id && page == pagerState.currentPage
    )
    val latestOcrWords by rememberUpdatedState(selectableOcrWords)
    val latestOcrImgSize by rememberUpdatedState(selectableOcrImageSize)
    val latestTextRange by rememberUpdatedState(textSelectionRange)

    with(sharedTransitionScope) {
        AsyncImage(
            model = request,
            contentDescription = stringResource(R.string.cd_fullscreen_photo),
            contentScale = ContentScale.Fit,
            filterQuality = if (zoom.scale.floatValue >= 30f) FilterQuality.None else FilterQuality.Low,
            onSuccess = { state ->
                val size = state.painter.intrinsicSize
                if (size.width > 0f && size.height > 0f && size.width.isFinite() && size.height.isFinite()) {
                    zoom.imageAspectRatio = size.width / size.height
                }
                if (!item.isVideo) {
                    val bitmap = (state.result.image as? BitmapImage)?.bitmap
                        ?: (try { state.result.image.toBitmap() } catch (_: Throwable) { null })
                    if (UltraHdrHelper.hasGainmap(bitmap)) {
                        ultraHdrMap[item.uri.toString()] = true
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .sharedBounds(
                    sharedContentState = rememberSharedContentState(key = "photo_${item.uri}"),
                    animatedVisibilityScope = animatedVisibilityScope,
                    enter = fadeIn(MotionTokens.fastEffectsSpec()),
                    exit = fadeOut(MotionTokens.fastEffectsSpec()),
                    resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(),
                    clipInOverlayDuringTransition = OverlayClip(ShapeLarge),
                    boundsTransform = { _, _ -> MotionTokens.sharedElementSpring() }
                )
                // IMPORTANT: pointerInput MUST be before graphicsLayer.
                // When pointerInput is placed after graphicsLayer, Compose
                // inverse-transforms all pointer coordinates through the layer's
                // scale matrix (divides by scaleX/Y). At 5x zoom that makes
                // calculatePan() return 1/5 of the actual finger delta, causing
                // pan to be 5x slower than the finger. With pointerInput first
                // (outer), events arrive in screen/layout space — 1:1 with finger.
                .pointerInput(page, motionPhotoInfo, extractedMotionVideo, isMotionLooping) {
                    detailTapGestures(
                        page = page,
                        pagerState = pagerState,
                        motionPhotoInfo = motionPhotoInfo,
                        extractedMotionVideo = extractedMotionVideo,
                        zoom = zoom,
                        isFilmstripOverview = isFilmstripOverview,
                        onFilmstripOverviewChange = onFilmstripOverviewChange,
                        showUi = showUi,
                        onShowUiChange = onShowUiChange,
                        showInfoCard = showInfoCard,
                        onShowInfoCardChange = onShowInfoCardChange,
                        isMotionPlaying = isMotionPlaying,
                        onMotionPlayingChange = onMotionPlayingChange,
                        isMotionLooping = isMotionLooping,
                        textSelectionModeActive = textSelectionModeActive,
                        onTextSelectionModeChange = onTextSelectionModeChange,
                        textSelectionRange = textSelectionRange,
                        onTextSelectionRangeChange = onTextSelectionRangeChange,
                        isDraggingTextSelection = isDraggingTextSelection,
                        onDraggingTextSelectionChange = onDraggingTextSelectionChange,
                        currentScale = currentScale,
                        onCurrentScaleChange = onCurrentScaleChange,
                        latestTextSelectionActive = latestTextSelectionActive,
                        latestOcrImgSize = latestOcrImgSize,
                        latestOcrWords = latestOcrWords,
                        latestTextRange = latestTextRange,
                        highlightOverlayVisible = highlightOverlayVisible,
                        onHighlightOverlayVisibleChange = { onHighlightOverlayVisibleChange(it) },
                        onActiveHighlightChange = { onActiveHighlightChange(it) },
                        onHighlightSpotlightVisibleChange = { onHighlightSpotlightVisibleChange(it) },
                        textOverlayHaptic = textOverlayHaptic,
                        coroutineScope = coroutineScope
                    )
                }
                .pointerInput(item.id) {
                    // Unified gesture handler: pinch-zoom, pan
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        var accumulatedZoom = 1f
                        var accumulatedPan = Offset.Zero
                        var pastTouchSlop = false
                        val touchSlop = viewConfiguration.touchSlop
                        val composableW = size.width.toFloat()
                        val composableH = size.height.toFloat()
                        val velocityTracker = VelocityTracker()
                        var maxPointerCount = 0

                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            maxPointerCount = maxOf(maxPointerCount, pressedCount)

                            if (pressedCount == 1) {
                                event.changes.firstOrNull { it.pressed }?.let { velocityTracker.addPointerInputChange(it) }
                            }

                            val isZoomed = zoom.scale.floatValue > 1.02f
                            val isMultiTouch = pressedCount >= 2

                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()

                            if (!pastTouchSlop) {
                                accumulatedZoom *= zoomChange
                                accumulatedPan += panChange
                                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                val zoomMotion = kotlin.math.abs(1 - accumulatedZoom) * centroidSize
                                val panMotion = accumulatedPan.getDistance()
                                if (zoomMotion > touchSlop || (isZoomed && panMotion > touchSlop) || isMultiTouch) {
                                    pastTouchSlop = true
                                }
                            }

                            if (pastTouchSlop && (zoomChange != 1f || panChange != Offset.Zero || isMultiTouch)) {
                                val centroid = event.calculateCentroid(useCurrent = false)
                                zoom.animJob?.cancel()
                                val oldScale = zoom.scale.floatValue
                                // Keep tracking accumulated zoom after slop
                                if (isMultiTouch) accumulatedZoom *= zoomChange
                                val zoomFactor = if (oldScale > 30f) {
                                    1f + (zoomChange - 1f) * (30f / oldScale).coerceIn(0.25f, 1f)
                                } else {
                                    zoomChange
                                }
                                val newScale = (oldScale * zoomFactor).coerceIn(1f, 200f)
                                // Pinch-in past threshold while at normal scale → enter filmstrip overview
                                if (isMultiTouch && !isFilmstripOverview &&
                                    oldScale <= 1.05f && accumulatedZoom < 0.82f
                                ) {
                                    onFilmstripOverviewChange(true)
                                    onShowUiChange(false)
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                                // Pinch-out while in overview → exit overview
                                if (isMultiTouch && isFilmstripOverview &&
                                    accumulatedZoom > 1.25f
                                ) {
                                    onFilmstripOverviewChange(false)
                                    onShowUiChange(true)
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }

                                if (isFilmstripOverview) {
                                    // eat gesture events in overview — pager handles horizontal scroll
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                } else if (newScale > 1.02f) {
                                    onShowUiChange(false)
                                } else if (latestTextSelectionActive) {
                                    onShowUiChange(true)
                                }

                                val imageW = if (zoom.imageAspectRatio > 0f) minOf(composableW, composableH * zoom.imageAspectRatio) else composableW
                                val imageH = if (zoom.imageAspectRatio > 0f && zoom.imageAspectRatio.isFinite()) imageW / zoom.imageAspectRatio else composableH
                                val maxX = maxOf(0f, (imageW * newScale - composableW) / 2f)
                                val maxY = maxOf(0f, (imageH * newScale - composableH) / 2f)

                                val focalX = centroid.x - composableW / 2f
                                val focalY = centroid.y - composableH / 2f
                                val effectiveZoom = if (oldScale > 0f) newScale / oldScale else 1f
                                var newOffsetX = (zoom.offsetX.floatValue - focalX) * effectiveZoom + focalX + panChange.x
                                var newOffsetY = (zoom.offsetY.floatValue - focalY) * effectiveZoom + focalY + panChange.y

                                newOffsetX = newOffsetX.coerceIn(-maxX, maxX)
                                newOffsetY = newOffsetY.coerceIn(-maxY, maxY)

                                zoom.scale.floatValue = newScale
                                zoom.offsetX.floatValue = newOffsetX
                                zoom.offsetY.floatValue = newOffsetY
                                onCurrentScaleChange(newScale)

                                val isAtLeftBoundary = newOffsetX >= maxX && panChange.x > 0
                                val isAtRightBoundary = newOffsetX <= -maxX && panChange.x < 0
                                val allowPagerSwipe = !isMultiTouch && (isAtLeftBoundary || isAtRightBoundary)

                                if (!allowPagerSwipe) {
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (pastTouchSlop && zoom.scale.floatValue > 1.05f && maxPointerCount == 1) {
                            val velocity = velocityTracker.calculateVelocity()
                            val imageW = if (zoom.imageAspectRatio > 0f) minOf(composableW, composableH * zoom.imageAspectRatio) else composableW
                            val imageH = if (zoom.imageAspectRatio > 0f && zoom.imageAspectRatio.isFinite()) imageW / zoom.imageAspectRatio else composableH
                            val currentMaxX = maxOf(0f, (imageW * zoom.scale.floatValue - composableW) / 2f)
                            val currentMaxY = maxOf(0f, (imageH * zoom.scale.floatValue - composableH) / 2f)
                            val flingFactor = 0.35f
                            val targetFlingX = (zoom.offsetX.floatValue + velocity.x * flingFactor).coerceIn(-currentMaxX, currentMaxX)
                            val targetFlingY = (zoom.offsetY.floatValue + velocity.y * flingFactor).coerceIn(-currentMaxY, currentMaxY)
                            zoom.animJob?.cancel()
                            zoom.animJob = coroutineScope.launch {
                                launch {
                                    animate(
                                        initialValue = zoom.offsetX.floatValue,
                                        targetValue = targetFlingX,
                                        initialVelocity = velocity.x,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessVeryLow
                                        )
                                    ) { v, _ -> zoom.offsetX.floatValue = v }
                                }
                                launch {
                                    animate(
                                        initialValue = zoom.offsetY.floatValue,
                                        targetValue = targetFlingY,
                                        initialVelocity = velocity.y,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessVeryLow
                                        )
                                    ) { v, _ -> zoom.offsetY.floatValue = v }
                                }
                            }
                        } else if (zoom.scale.floatValue in 1.0f..1.05f && (zoom.offsetX.floatValue != 0f || zoom.offsetY.floatValue != 0f || zoom.scale.floatValue != 1f)) {
                            zoom.animJob?.cancel()
                            zoom.animJob = coroutineScope.launch {
                                launch {
                                    animate(zoom.scale.floatValue, 1f, animationSpec = MotionTokens.sharedElementSpring()) { v, _ ->
                                        val clamped = v.coerceAtLeast(1f)
                                        zoom.scale.floatValue = clamped
                                        onCurrentScaleChange(clamped)
                                    }
                                }
                                launch { animate(zoom.offsetX.floatValue, 0f, animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> zoom.offsetX.floatValue = v } }
                                launch { animate(zoom.offsetY.floatValue, 0f, animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> zoom.offsetY.floatValue = v } }
                            }
                        }
                    }
                }
                .graphicsLayer {
                    val rotZ = animRotation.value
                    val theta = Math.toRadians(rotZ.toDouble())
                    val sinSq = (kotlin.math.sin(theta) * kotlin.math.sin(theta)).toFloat()
                    val composableW = parentWidth
                    val composableH = parentHeight
                    val imgW = if (zoom.imageAspectRatio > 0f) minOf(composableW, composableH * zoom.imageAspectRatio) else composableW
                    val imgH = if (zoom.imageAspectRatio > 0f && zoom.imageAspectRatio.isFinite()) imgW / zoom.imageAspectRatio else composableH
                    val fitScale = if (imgW > 0f && imgH > 0f && composableW > 0f && composableH > 0f) {
                        val targetRotScale = minOf(composableW / imgH, composableH / imgW)
                        1f + (targetRotScale - 1f) * sinSq
                    } else {
                        1f
                    }
                    val safeScale = zoom.scale.floatValue.coerceAtLeast(0.05f)
                    scaleX = safeScale * fitScale
                    scaleY = safeScale * fitScale
                    translationX = zoom.offsetX.floatValue
                    translationY = zoom.offsetY.floatValue
                    rotationZ = rotZ
                }
        )

        if (page == pagerState.currentPage && motionPhotoInfo?.isMotionPhoto == true) {
            MotionPhotoPlayerOverlay(
                videoFile = extractedMotionVideo,
                videoUri = motionPhotoInfo?.pairedVideoUri,
                isPlaying = isMotionPlaying,
                isLooping = isMotionLooping,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val rotZ = animRotation.value
                        val theta = Math.toRadians(rotZ.toDouble())
                        val sinSq = (kotlin.math.sin(theta) * kotlin.math.sin(theta)).toFloat()
                        val composableW = parentWidth
                        val composableH = parentHeight
                        val imgW = if (zoom.imageAspectRatio > 0f) minOf(composableW, composableH * zoom.imageAspectRatio) else composableW
                        val imgH = if (zoom.imageAspectRatio > 0f && zoom.imageAspectRatio.isFinite()) imgW / zoom.imageAspectRatio else composableH
                        val targetRotScale = if (imgW > 0f && imgH > 0f && composableW > 0f && composableH > 0f) {
                            minOf(composableW / imgH, composableH / imgW)
                        } else {
                            1f
                        }
                        val fitScale = 1f + (targetRotScale - 1f) * sinSq
                        scaleX = zoom.scale.floatValue * fitScale
                        scaleY = zoom.scale.floatValue * fitScale
                        translationX = zoom.offsetX.floatValue
                        translationY = zoom.offsetY.floatValue
                        rotationZ = rotZ
                    },
                onPlaybackEnded = {
                    if (!isMotionLooping) onMotionPlayingChange(false)
                }
            )
        }

        val isExtremeAspect = zoom.imageAspectRatio.isFinite() && zoom.imageAspectRatio > 0f &&
            (zoom.imageAspectRatio < 0.35f || zoom.imageAspectRatio > 2.85f)
        val deepZoomActivationScale = if (isExtremeAspect) 1.35f else 3.0f
        if (page == pagerState.currentPage && !item.isVideo && zoom.scale.floatValue >= deepZoomActivationScale && !isMotionPlaying) {
            TileBasedDeepZoomOverlay(
                item = item,
                scale = zoom.scale.floatValue,
                offsetX = zoom.offsetX.floatValue,
                offsetY = zoom.offsetY.floatValue,
                pagerScale = 1f,
                pagerAlpha = 1f,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (activeHighlight != null &&
            highlightOwnerMediaId == item.id &&
            highlightRects.isNotEmpty() &&
            highlightImageSize != null
        ) {
            val highlightAlpha by animateFloatAsState(
                targetValue = if (highlightOverlayVisible) 1f else 0f,
                animationSpec = MotionTokens.fastEffectsSpec(),
                label = "ocr_search_highlight_alpha"
            )
            val spotlightAlpha by animateFloatAsState(
                targetValue = if (highlightSpotlightVisible && highlightOverlayVisible) 1f else 0f,
                animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                label = "ocr_search_spotlight_alpha"
            )
            if (highlightAlpha > 0.01f) {
                val highlightColor = MaterialTheme.colorScheme.primary
                val iSize = highlightImageSize!!
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val effectiveAlpha = highlightAlpha * pagerAlpha
                    if (effectiveAlpha <= 0.01f) return@Canvas
                    val proj = computeOcrStageProjection(
                        stageWidth = size.width,
                        stageHeight = size.height,
                        imageWidth = iSize.width,
                        imageHeight = iSize.height,
                        zoomScale = zoom.scale.floatValue * pagerScale,
                        offsetX = zoom.offsetX.floatValue,
                        offsetY = zoom.offsetY.floatValue
                    ) ?: return@Canvas

                    val screenBoxes = highlightRects.map { rect ->
                        proj.imageToScreen(
                            SelectableTextBox(
                                left = rect.left.toFloat(),
                                top = rect.top.toFloat(),
                                right = rect.right.toFloat(),
                                bottom = rect.bottom.toFloat()
                            )
                        )
                    }

                    // Brief 1.6s spotlight scrim on the rest of the image (cuts out matched words cleanly)
                    val effectiveSpotlight = spotlightAlpha * pagerAlpha
                    if (effectiveSpotlight > 0.01f) {
                        val holeHPadPx = 8.dp.toPx()
                        val holeVPadPx = 5.dp.toPx()
                        val holeCornerPx = 10.dp.toPx()
                        val cutoutPath = Path()
                        val singleHole = Path()
                        screenBoxes.forEachIndexed { index, b ->
                            val holeRect = RoundRect(
                                left = b.left - holeHPadPx,
                                top = b.top - holeVPadPx,
                                right = b.right + holeHPadPx,
                                bottom = b.bottom + holeVPadPx,
                                cornerRadius = CornerRadius(holeCornerPx, holeCornerPx)
                            )
                            if (index == 0) {
                                cutoutPath.addRoundRect(holeRect)
                            } else {
                                singleHole.reset()
                                singleHole.addRoundRect(holeRect)
                                cutoutPath.op(cutoutPath, singleHole, PathOperation.Union)
                            }
                        }
                        clipPath(cutoutPath, clipOp = ClipOp.Difference) {
                            drawRect(Color.Black.copy(alpha = 0.36f * effectiveSpotlight))
                        }
                    }

                    val hPadPx = 3.5.dp.toPx()
                    val vPadPx = 2.dp.toPx()
                    val cornerPx = 6.dp.toPx()
                    val ribbonColor = highlightColor.copy(alpha = 0.34f * effectiveAlpha)

                    for (b in screenBoxes) {
                        drawRoundRect(
                            color = ribbonColor,
                            topLeft = Offset(b.left - hPadPx, b.top - vPadPx),
                            size = Size(
                                width = b.width + hPadPx * 2f,
                                height = b.height + vPadPx * 2f
                            ),
                            cornerRadius = CornerRadius(cornerPx, cornerPx)
                        )
                    }
                }
            }
        }

        if (page == pagerState.currentPage &&
            textSelectionModeActive &&
            textSelectionOwnerMediaId == item.id &&
            selectableOcrWords.isNotEmpty() &&
            selectableOcrImageSize != null
        ) {
            val ocrImgSize = selectableOcrImageSize!!
            ViewerTextSelectionOverlay(
                words = selectableOcrWords,
                imageWidth = ocrImgSize.width,
                imageHeight = ocrImgSize.height,
                zoomScale = zoom.scale.floatValue,
                offsetX = zoom.offsetX.floatValue,
                offsetY = zoom.offsetY.floatValue,
                selectionRange = textSelectionRange,
                bottomBarVisible = showUi,
                onSelectionChange = { onTextSelectionRangeChange(it) },
                onDraggingChanged = { onDraggingTextSelectionChange(it) },
                onCopySelection = { selectedText ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    clipboard?.setPrimaryClip(
                        android.content.ClipData.newPlainText("Recognized text", selectedText)
                    )
                    Toast.makeText(
                        context,
                        resources.getString(R.string.viewer_ocr_copied),
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onShareSelection = { selectedText ->
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, selectedText)
                    }
                    runCatching {
                        context.startActivity(
                            Intent.createChooser(
                                shareIntent,
                                resources.getString(R.string.viewer_ocr_action_share)
                            )
                        )
                    }
                },
                onSelectAll = {
                    onTextSelectionRangeChange(0..selectableOcrWords.lastIndex)
                }
            )
        }
    }
}
