package com.inferno.gallery.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.inferno.gallery.ui.components.MediaTransitionRegistry
import com.inferno.gallery.ui.components.thumbnailMemoryKey
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeLarge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun DetailVideoPage(
    item: GalleryItem,
    page: Int,
    resolvedUri: Uri,
    settledVideoPage: Int,
    pagerState: PagerState,
    showUi: Boolean,
    showInfoCard: Boolean,
    isFilmstripOverview: Boolean,
    launchBounds: MediaTransitionRegistry.LaunchBounds?,
    transitionProgress: Float,
    placeholderSizePx: Int,
    sharedVideoPlayerHolder: SharedVideoPlayerHolder,
    currentScale: Float,
    coroutineScope: CoroutineScope,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onVideoScrubbingChange: (Boolean) -> Unit,
    onCurrentScaleChange: (Float) -> Unit,
    onFilmstripOverviewChange: (Boolean) -> Unit,
    onShowUiChange: (Boolean) -> Unit,
    onShowInfoCardChange: (Boolean) -> Unit
) {
    with(sharedTransitionScope) {
        Box(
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
        ) {
            VideoPlayerItem(
                uri = resolvedUri,
                isCurrentPage = page == settledVideoPage,
                showControls = showUi && !isFilmstripOverview && (launchBounds == null || transitionProgress > 0.65f),
                modifier = Modifier.fillMaxSize(),
                isFilmstripOverview = isFilmstripOverview,
                placeholderCacheKey = thumbnailMemoryKey(item.id, placeholderSizePx, item.dateModified),
                sharedPlayerHolder = sharedVideoPlayerHolder,
                onScrubbingChanged = { onVideoScrubbingChange(it) },
                onScaleChanged = { newScale ->
                    if (page == pagerState.currentPage) {
                        onCurrentScaleChange(newScale)
                    }
                },
                onTap = {
                    if (isFilmstripOverview) {
                        coroutineScope.launch {
                            if (page != pagerState.currentPage) {
                                pagerState.animateScrollToPage(page)
                            }
                            onFilmstripOverviewChange(false)
                            onShowUiChange(true)
                        }
                    } else {
                        if (showInfoCard || showUi) {
                            onShowInfoCardChange(false)
                            onShowUiChange(false)
                        } else {
                            onShowUiChange(true)
                        }
                    }
                },
                onPinchOverview = {
                    onFilmstripOverviewChange(true)
                    onShowUiChange(false)
                },
                onPinchExpand = {
                    if (isFilmstripOverview) {
                        onFilmstripOverviewChange(false)
                        onShowUiChange(true)
                    }
                }
            )
        }
    }
}
