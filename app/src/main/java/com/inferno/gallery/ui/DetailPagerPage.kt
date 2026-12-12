package com.inferno.gallery.ui

import android.content.Context
import android.content.res.Resources
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.inferno.gallery.R
import com.inferno.gallery.data.MediaStoreThumbnailFetcher
import com.inferno.gallery.data.MotionPhotoInfo
import com.inferno.gallery.ui.components.MediaTransitionRegistry
import com.inferno.gallery.ui.components.SelectableOcrWord
import com.inferno.gallery.ui.components.thumbnailMemoryKey
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeFull
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope

@Composable
internal fun DetailPagerPage(
    page: Int,
    galleryItems: List<GalleryItem>,
    pagerState: PagerState,
    targetRotationMap: MutableMap<String, Float>,
    animRotationMap: MutableMap<String, Animatable<Float, AnimationVector1D>>,
    viewModel: GalleryViewModel,
    showUi: Boolean,
    onShowUiChange: (Boolean) -> Unit,
    showInfoCard: Boolean,
    onShowInfoCardChange: (Boolean) -> Unit,
    isFilmstripOverview: Boolean,
    onFilmstripOverviewChange: (Boolean) -> Unit,
    launchBounds: MediaTransitionRegistry.LaunchBounds?,
    transitionProgress: Float,
    placeholderSizePx: Int,
    sharedVideoPlayerHolder: SharedVideoPlayerHolder,
    settledVideoPage: Int,
    currentScale: Float,
    onCurrentScaleChange: (Float) -> Unit,
    isVideoScrubbing: Boolean,
    onVideoScrubbingChange: (Boolean) -> Unit,
    isMotionPlaying: Boolean,
    onMotionPlayingChange: (Boolean) -> Unit,
    isMotionLooping: Boolean,
    onMotionLoopingChange: (Boolean) -> Unit,
    motionPhotoInfo: MotionPhotoInfo?,
    extractedMotionVideo: File?,
    textSelectionModeActive: Boolean,
    onTextSelectionModeChange: (Boolean) -> Unit,
    textSelectionRange: IntRange?,
    onTextSelectionRangeChange: (IntRange?) -> Unit,
    isDraggingTextSelection: Boolean,
    onDraggingTextSelectionChange: (Boolean) -> Unit,
    textSelectionOwnerMediaId: String?,
    onTextSelectionOwnerMediaIdChange: (String?) -> Unit,
    selectableOcrWords: List<SelectableOcrWord>,
    onSelectableOcrWordsChange: (List<SelectableOcrWord>) -> Unit,
    selectableOcrImageSize: Size?,
    onSelectableOcrImageSizeChange: (Size?) -> Unit,
    activeHighlight: String?,
    onActiveHighlightChange: (String?) -> Unit,
    highlightOverlayVisible: Boolean,
    onHighlightOverlayVisibleChange: (Boolean) -> Unit,
    highlightSpotlightVisible: Boolean,
    onHighlightSpotlightVisibleChange: (Boolean) -> Unit,
    highlightRects: List<android.graphics.Rect>,
    highlightImageSize: Size?,
    highlightOwnerMediaId: String?,
    ultraHdrMap: SnapshotStateMap<String, Boolean>,
    viewerZoomMinimapEnabled: Boolean,
    overviewProgress: Float,
    context: Context,
    resources: Resources,
    coroutineScope: CoroutineScope,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    val item = galleryItems.getOrNull(page) ?: return
    val resolvedUri by produceState(initialValue = item.uri, key1 = item) {
        value = item.uri
    }

    val request: coil3.request.ImageRequest = remember(resolvedUri, item.id, item.dateModified, placeholderSizePx) {
        ImageRequest.Builder(context)
            .data(resolvedUri)
            .size(2560, 2560)
            .precision(coil3.size.Precision.INEXACT)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCacheKey("$resolvedUri@${item.dateModified}")
            .diskCacheKey("$resolvedUri@${item.dateModified}")
            // Reuse the exact thumbnail the grid already has cached for this column
            // count, so the tap-to-detail hand-off shows the image immediately.
            .placeholderMemoryCacheKey(thumbnailMemoryKey(item.id, placeholderSizePx, item.dateModified))
            .crossfade(false)
            .build()
    }

    val zoom = remember(item.id) { DetailZoomState() }
    val currentTargetRot = targetRotationMap[item.id] ?: 0f
    val animRotation = remember(item.id) { Animatable(currentTargetRot) }
    DisposableEffect(item.id) {
        animRotationMap[item.id] = animRotation
        onDispose { animRotationMap.remove(item.id) }
    }

    LaunchedEffect(pagerState.currentPage, item.id) {
        if (pagerState.currentPage != page) {
            zoom.scale.floatValue = 1f
            zoom.offsetX.floatValue = 0f
            zoom.offsetY.floatValue = 0f
            onMotionPlayingChange(false)
        } else {
            onCurrentScaleChange(zoom.scale.floatValue)
            viewModel.recordMediaView(item.id)
        }
    }

    val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
    val absoluteOffset = kotlin.math.abs(pageOffset)
    // Normal (non-overview) subtle transform
    val normalPagerScale = 1f - (absoluteOffset.coerceIn(0f, 1f) * 0.05f)
    val normalPagerAlpha = 1f - (absoluteOffset.coerceIn(0f, 1f) * 0.5f)
    // Overview-mode transform: center card 1.0 scale; neighbors 0.88; lerp by overviewProgress
    val overviewCardScale = if (absoluteOffset < 0.5f)
        lerp(normalPagerScale, 0.95f, overviewProgress)
    else
        lerp(normalPagerScale, 0.88f, overviewProgress)
    val overviewCardAlpha = if (absoluteOffset < 0.5f)
        1f
    else
        lerp(normalPagerAlpha, 0.70f, overviewProgress)
    val pagerScale = overviewCardScale
    val pagerAlpha = overviewCardAlpha
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = pagerScale
                scaleY = pagerScale
                alpha = pagerAlpha
            }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val parentWidth = constraints.maxWidth.toFloat()
            val parentHeight = constraints.maxHeight.toFloat()
            if (item.isVideo) {
                DetailVideoPage(
                    item = item,
                    page = page,
                    resolvedUri = resolvedUri,
                    settledVideoPage = settledVideoPage,
                    pagerState = pagerState,
                    showUi = showUi,
                    showInfoCard = showInfoCard,
                    isFilmstripOverview = isFilmstripOverview,
                    launchBounds = launchBounds,
                    transitionProgress = transitionProgress,
                    placeholderSizePx = placeholderSizePx,
                    sharedVideoPlayerHolder = sharedVideoPlayerHolder,
                    currentScale = currentScale,
                    coroutineScope = coroutineScope,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onVideoScrubbingChange = onVideoScrubbingChange,
                    onCurrentScaleChange = onCurrentScaleChange,
                    onFilmstripOverviewChange = onFilmstripOverviewChange,
                    onShowUiChange = onShowUiChange,
                    onShowInfoCardChange = onShowInfoCardChange
                )
            } else {
                DetailImagePage(
                    item = item,
                    page = page,
                    parentWidth = parentWidth,
                    parentHeight = parentHeight,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    request = request,
                    zoom = zoom,
                    pagerState = pagerState,
                    showUi = showUi,
                    onShowUiChange = onShowUiChange,
                    showInfoCard = showInfoCard,
                    onShowInfoCardChange = onShowInfoCardChange,
                    isFilmstripOverview = isFilmstripOverview,
                    onFilmstripOverviewChange = onFilmstripOverviewChange,
                    isMotionPlaying = isMotionPlaying,
                    onMotionPlayingChange = onMotionPlayingChange,
                    isMotionLooping = isMotionLooping,
                    onMotionLoopingChange = onMotionLoopingChange,
                    currentScale = currentScale,
                    onCurrentScaleChange = onCurrentScaleChange,
                    motionPhotoInfo = motionPhotoInfo,
                    extractedMotionVideo = extractedMotionVideo,
                    textSelectionModeActive = textSelectionModeActive,
                    onTextSelectionModeChange = onTextSelectionModeChange,
                    textSelectionRange = textSelectionRange,
                    onTextSelectionRangeChange = onTextSelectionRangeChange,
                    isDraggingTextSelection = isDraggingTextSelection,
                    onDraggingTextSelectionChange = onDraggingTextSelectionChange,
                    textSelectionOwnerMediaId = textSelectionOwnerMediaId,
                    onTextSelectionOwnerMediaIdChange = onTextSelectionOwnerMediaIdChange,
                    selectableOcrWords = selectableOcrWords,
                    onSelectableOcrWordsChange = onSelectableOcrWordsChange,
                    selectableOcrImageSize = selectableOcrImageSize,
                    onSelectableOcrImageSizeChange = onSelectableOcrImageSizeChange,
                    activeHighlight = activeHighlight,
                    onActiveHighlightChange = onActiveHighlightChange,
                    highlightOverlayVisible = highlightOverlayVisible,
                    onHighlightOverlayVisibleChange = onHighlightOverlayVisibleChange,
                    highlightSpotlightVisible = highlightSpotlightVisible,
                    onHighlightSpotlightVisibleChange = onHighlightSpotlightVisibleChange,
                    highlightRects = highlightRects,
                    highlightImageSize = highlightImageSize,
                    highlightOwnerMediaId = highlightOwnerMediaId,
                    ultraHdrMap = ultraHdrMap,
                    pagerScale = pagerScale,
                    pagerAlpha = pagerAlpha,
                    animRotation = animRotation,
                    coroutineScope = coroutineScope,
                    context = context,
                    resources = resources
                )
            }

            // Minimap Overlay — top-right corner
            AnimatedVisibility(
                visible = viewerZoomMinimapEnabled && zoom.scale.floatValue >= 10f,
                enter = fadeIn(MotionTokens.gentleSpring()),
                exit = fadeOut(MotionTokens.gentleSpring()),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 8.dp, end = 16.dp)
            ) {
                val (thumbnailWidthDp, thumbnailHeightDp) = remember(zoom.imageAspectRatio) {
                    computeZoomMinimapBoxDp(imageAspectRatio = zoom.imageAspectRatio)
                }
                val thumbnailWidth = thumbnailWidthDp.dp
                val thumbnailHeight = thumbnailHeightDp.dp

                Box(
                    modifier = Modifier
                        .size(thumbnailWidth, thumbnailHeight)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(0.5.dp, Color.White.copy(alpha = 0.5f))
                ) {
                    val minimapRequest = remember(resolvedUri, item.dateModified) {
                        ImageRequest.Builder(context)
                            .data(resolvedUri)
                            .size(240, 360)
                            .memoryCacheKey("$resolvedUri@${item.dateModified}#minimap")
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .apply {
                                extras[MediaStoreThumbnailFetcher.EXTRA_PRESERVE_FULL_ASPECT] = true
                            }
                            .build()
                    }
                    AsyncImage(
                        model = minimapRequest,
                        contentDescription = stringResource(R.string.cd_minimap),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Draw the Viewport Indicator Map (safe for extreme tall screenshots & ultra-wide panoramas)
                    Canvas(modifier = Modifier.matchParentSize()) {
                        if (size.width <= 0f || size.height <= 0f) return@Canvas
                        val rect = computeMinimapViewportRect(
                            canvasWidth = size.width,
                            canvasHeight = size.height,
                            imageAspectRatio = zoom.imageAspectRatio,
                            parentWidth = parentWidth,
                            parentHeight = parentHeight,
                            scale = zoom.scale.floatValue,
                            offsetX = zoom.offsetX.floatValue,
                            offsetY = zoom.offsetY.floatValue,
                            minIndicatorPx = 10.dp.toPx()
                        )

                        drawRect(
                            color = Color.White,
                            topLeft = Offset(rect.left, rect.top),
                            size = Size(rect.width, rect.height),
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }

                    // Zoom value badge at bottom center
                    val currentZoom = zoom.scale.floatValue
                    val zoomText = if (currentZoom >= 100f) {
                        "${currentZoom.toInt()}x"
                    } else {
                        val rounded = kotlin.math.round(currentZoom * 10f) / 10f
                        if (rounded % 1f == 0f) {
                            "${rounded.toInt()}x"
                        } else {
                            String.format(Locale.US, "%.1fx", rounded)
                        }
                    }

                    Surface(
                        shape = ShapeFull,
                        color = Color.Black.copy(alpha = 0.65f),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 3.dp)
                    ) {
                        Text(
                            text = zoomText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.sp
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            } // end BoxWithConstraints
        } // end wrapper Box
    }
}
