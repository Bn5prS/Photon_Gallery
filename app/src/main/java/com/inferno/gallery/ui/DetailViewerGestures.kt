package com.inferno.gallery.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.dp
import com.inferno.gallery.data.MotionPhotoInfo
import com.inferno.gallery.ui.components.SelectableOcrWord
import com.inferno.gallery.ui.components.computeOcrStageProjection
import com.inferno.gallery.ui.components.findHitWordIndex
import com.inferno.gallery.ui.components.findLineWordRange
import com.inferno.gallery.ui.computeDoubleTapTargetScale
import com.inferno.gallery.ui.theme.MotionTokens
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal suspend fun PointerInputScope.detailTapGestures(
    page: Int,
    pagerState: PagerState,
    motionPhotoInfo: MotionPhotoInfo?,
    extractedMotionVideo: File?,
    zoom: DetailZoomState,
    isFilmstripOverview: Boolean,
    onFilmstripOverviewChange: (Boolean) -> Unit,
    showUi: Boolean,
    onShowUiChange: (Boolean) -> Unit,
    showInfoCard: Boolean,
    onShowInfoCardChange: (Boolean) -> Unit,
    isMotionPlaying: Boolean,
    onMotionPlayingChange: (Boolean) -> Unit,
    isMotionLooping: Boolean,
    textSelectionModeActive: Boolean,
    onTextSelectionModeChange: (Boolean) -> Unit,
    textSelectionRange: IntRange?,
    onTextSelectionRangeChange: (IntRange?) -> Unit,
    isDraggingTextSelection: Boolean,
    onDraggingTextSelectionChange: (Boolean) -> Unit,
    currentScale: Float,
    onCurrentScaleChange: (Float) -> Unit,
    latestTextSelectionActive: Boolean,
    latestOcrImgSize: Size?,
    latestOcrWords: List<SelectableOcrWord>,
    latestTextRange: IntRange?,
    highlightOverlayVisible: Boolean,
    onHighlightOverlayVisibleChange: (Boolean) -> Unit,
    onActiveHighlightChange: (String?) -> Unit,
    onHighlightSpotlightVisibleChange: (Boolean) -> Unit,
    textOverlayHaptic: HapticFeedback,
    coroutineScope: CoroutineScope
) {
    detectTapGestures(
        onPress = {
            val isMotion = page == pagerState.currentPage && motionPhotoInfo?.isMotionPhoto == true && (extractedMotionVideo != null || motionPhotoInfo?.pairedVideoUri != null)
            if (isMotion) {
                var isHeld = false
                try {
                    val released = withTimeoutOrNull(260) {
                        tryAwaitRelease()
                    }
                    if (released == null) {
                        isHeld = true
                        textOverlayHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onMotionPlayingChange(true)
                        tryAwaitRelease()
                    }
                } finally {
                    if (isHeld && !isMotionLooping) {
                        onMotionPlayingChange(false)
                    }
                }
            }
        },
        onTap = { tapOffset ->
            if (isFilmstripOverview) {
                // Tap in overview: navigate to this page if not current, then exit overview
                coroutineScope.launch {
                    if (page != pagerState.currentPage) {
                        pagerState.animateScrollToPage(page)
                    }
                    onFilmstripOverviewChange(false)
                    onShowUiChange(true)
                }
            } else if (latestTextSelectionActive) {
                val imgSize = latestOcrImgSize
                val words = latestOcrWords
                val proj = if (imgSize != null && words.isNotEmpty()) {
                    computeOcrStageProjection(
                        stageWidth = size.width.toFloat(),
                        stageHeight = size.height.toFloat(),
                        imageWidth = imgSize.width,
                        imageHeight = imgSize.height,
                        zoomScale = zoom.scale.floatValue,
                        offsetX = zoom.offsetX.floatValue,
                        offsetY = zoom.offsetY.floatValue
                    )
                } else null
                val hitWord = if (proj != null) {
                    val imgPt = proj.screenToImage(tapOffset.x, tapOffset.y)
                    val tapPadImgPx = 4.dp.toPx() / (proj.fitScale * proj.zoomScale).coerceAtLeast(0.01f)
                    findHitWordIndex(
                        words = words,
                        imageX = imgPt.x,
                        imageY = imgPt.y,
                        paddingImagePx = tapPadImgPx
                    )
                } else -1

                if (hitWord >= 0) {
                    onTextSelectionRangeChange(hitWord..hitWord)
                    onDraggingTextSelectionChange(false)
                    textOverlayHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else if (latestTextRange != null) {
                    onTextSelectionRangeChange(null)
                    onDraggingTextSelectionChange(false)
                } else {
                    onTextSelectionModeChange(false)
                    onDraggingTextSelectionChange(false)
                    onShowUiChange(true)
                }
            } else {
                if (highlightOverlayVisible) {
                    onActiveHighlightChange(null)
                    onHighlightOverlayVisibleChange(false)
                    onHighlightSpotlightVisibleChange(false)
                }
                if (showInfoCard || showUi) {
                    onShowInfoCardChange(false)
                    onShowUiChange(false)
                } else {
                    onShowUiChange(true)
                }
            }
        },
        onLongPress = { pressOffset ->
            if (!isFilmstripOverview && latestTextSelectionActive) {
                val imgSize = latestOcrImgSize
                val words = latestOcrWords
                val proj = if (imgSize != null && words.isNotEmpty()) {
                    computeOcrStageProjection(
                        stageWidth = size.width.toFloat(),
                        stageHeight = size.height.toFloat(),
                        imageWidth = imgSize.width,
                        imageHeight = imgSize.height,
                        zoomScale = zoom.scale.floatValue,
                        offsetX = zoom.offsetX.floatValue,
                        offsetY = zoom.offsetY.floatValue
                    )
                } else null
                if (proj != null) {
                    val imgPt = proj.screenToImage(pressOffset.x, pressOffset.y)
                    val padImgPx = 6.dp.toPx() / (proj.fitScale * proj.zoomScale).coerceAtLeast(0.01f)
                    val hitWord = findHitWordIndex(
                        words = words,
                        imageX = imgPt.x,
                        imageY = imgPt.y,
                        paddingImagePx = padImgPx
                    )
                    if (hitWord >= 0) {
                        onTextSelectionRangeChange(findLineWordRange(words, hitWord))
                        onDraggingTextSelectionChange(false)
                        textOverlayHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
            }
        },
        onDoubleTap = { centroid ->
            zoom.animJob?.cancel()
            zoom.animJob = coroutineScope.launch {
                val composableW = size.width.toFloat()
                val composableH = size.height.toFloat()
                if (zoom.scale.floatValue > 1f) {
                    // Zoom out to fit (critically damped — no bounce or negative-scale flip)
                    launch {
                        animate(
                            initialValue = zoom.scale.floatValue,
                            targetValue = 1f,
                            animationSpec = MotionTokens.sharedElementSpring()
                        ) { v, _ ->
                            val clamped = v.coerceAtLeast(1f)
                            zoom.scale.floatValue = clamped
                            onCurrentScaleChange(clamped)
                        }
                        if (latestTextSelectionActive) {
                            onShowUiChange(true)
                        }
                    }
                    launch { animate(zoom.offsetX.floatValue, 0f, animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> zoom.offsetX.floatValue = v } }
                    launch { animate(zoom.offsetY.floatValue, 0f, animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> zoom.offsetY.floatValue = v } }
                } else {
                    // Zoom in to tapped point (fit readable width on extreme-aspect long screenshots/panoramas)
                    val targetScale = computeDoubleTapTargetScale(
                        composableW = composableW,
                        composableH = composableH,
                        imageAspectRatio = zoom.imageAspectRatio
                    )
                    val imageW = if (zoom.imageAspectRatio > 0f) minOf(composableW, composableH * zoom.imageAspectRatio) else composableW
                    val imageH = if (zoom.imageAspectRatio > 0f && zoom.imageAspectRatio.isFinite()) imageW / zoom.imageAspectRatio else composableH
                    val maxX = maxOf(0f, (imageW * targetScale - composableW) / 2f)
                    val maxY = maxOf(0f, (imageH * targetScale - composableH) / 2f)

                    val targetX = -(centroid.x - composableW / 2f) * (targetScale - 1)
                    val targetY = -(centroid.y - composableH / 2f) * (targetScale - 1)
                    if (targetScale > 1.02f) {
                        onShowUiChange(false)
                    }
                    launch {
                        animate(
                            initialValue = zoom.scale.floatValue,
                            targetValue = targetScale,
                            animationSpec = MotionTokens.sharedElementSpring()
                        ) { v, _ ->
                            val clamped = v.coerceAtLeast(0.05f)
                            zoom.scale.floatValue = clamped
                            onCurrentScaleChange(clamped)
                        }
                    }
                    launch { animate(zoom.offsetX.floatValue, targetX.coerceIn(-maxX, maxX), animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> zoom.offsetX.floatValue = v } }
                    launch { animate(zoom.offsetY.floatValue, targetY.coerceIn(-maxY, maxY), animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> zoom.offsetY.floatValue = v } }
                }
            }
        }
    )
}
