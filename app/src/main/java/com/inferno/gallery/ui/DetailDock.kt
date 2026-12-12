package com.inferno.gallery.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.MotionPhotoInfo
import com.inferno.gallery.data.PhotoStack
import com.inferno.gallery.ui.components.MediaTransitionRegistry
import com.inferno.gallery.ui.components.PhotoStackUnstackedUndoPill
import com.inferno.gallery.ui.components.PhotoStackViewerStrip
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.utils.ClipboardImageHelper
import com.inferno.gallery.ui.utils.PhotoPrintHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun BoxScope.DetailDock(
    showUi: Boolean,
    hasNavigatedBack: Boolean,
    isPredictiveBacking: Boolean,
    launchBounds: MediaTransitionRegistry.LaunchBounds?,
    transitionProgress: Float,
    bgAlpha: Float,
    activePhotoStack: PhotoStack?,
    activeStackMembers: List<GalleryItem>,
    currentItem: GalleryItem?,
    galleryItems: List<GalleryItem>,
    pagerState: PagerState,
    viewModel: GalleryViewModel,
    coroutineScope: CoroutineScope,
    isFavorite: Boolean,
    viewerToolbarActions: List<String>,
    motionPhotoInfo: MotionPhotoInfo?,
    isMotionPlaying: Boolean,
    isMotionLooping: Boolean,
    isStackMenuOpen: Boolean,
    isFilmstripScrolling: Boolean,
    lastUnstackedStack: PhotoStack?,
    bucketName: String?,
    resolvedCurrentUri: android.net.Uri?,
    pendingKeepBestConfirm: Pair<Long, List<GalleryItem>>?,
    onToggleMotion: () -> Unit,
    onFilmstripScrollingChange: (Boolean) -> Unit,
    onStackMenuOpenChange: (Boolean) -> Unit,
    onClearLastUnstacked: () -> Unit,
    onSetLastUnstacked: (PhotoStack) -> Unit,
    onPendingKeepBest: (Pair<Long, List<GalleryItem>>) -> Unit,
    onShowInfo: () -> Unit,
    onShowMove: () -> Unit,
    onShowCopy: () -> Unit,
    onShowRename: () -> Unit,
    onUserInteraction: () -> Unit,
    onRestoreAction: () -> Unit,
    onPermanentDeleteAction: () -> Unit,
    onShareAction: () -> Unit,
    onEditAction: () -> Unit,
    onFavoriteAction: () -> Unit,
    onDeleteAction: () -> Unit,
    onVaultAction: () -> Unit,
    onWallpaperAction: () -> Unit,
    onRotateAction: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    AnimatedVisibility(
        visible = showUi && !hasNavigatedBack && !isPredictiveBacking && (launchBounds == null || transitionProgress > 0.65f),
        enter = fadeIn(MotionTokens.gentleSpring()) +
            slideInVertically(MotionTokens.gentleSpring()) { it } +
            scaleIn(MotionTokens.snappySpring()),
        exit = fadeOut(MotionTokens.fastEffectsSpec()) +
            slideOutVertically(MotionTokens.fastEffectsSpec()) { it } +
            scaleOut(MotionTokens.fastEffectsSpec()),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .graphicsLayer { alpha = bgAlpha }
            .padding(bottom = 16.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (activePhotoStack != null && activeStackMembers.size > 1 && currentItem != null && !currentItem.isVideo) {
                val currentIdLong = currentItem.id.toLongOrNull() ?: -1L
                PhotoStackViewerStrip(
                    stack = activePhotoStack,
                    members = activeStackMembers,
                    activeMediaId = currentIdLong,
                    onSelectMember = { member ->
                        val targetPage = galleryItems.indexOfFirst { it.id == member.id }
                        if (targetPage >= 0 && targetPage != pagerState.currentPage) {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(targetPage)
                            }
                        }
                    },
                    onSetBestShot = { chosen ->
                        chosen.id.toLongOrNull()?.let { chosenId ->
                            viewModel.setPhotoStackBestShot(activePhotoStack, chosenId)
                            Toast.makeText(
                                context,
                                resources.getString(R.string.stack_best_shot_updated),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onRemoveFromStack = { removedItem ->
                        val removedId = removedItem.id.toLongOrNull()
                        if (removedId != null) {
                            if (activePhotoStack.count <= 2) {
                                onSetLastUnstacked(activePhotoStack)
                            } else {
                                val idx = activeStackMembers.indexOfFirst { it.id == removedItem.id }
                                val nextMember = activeStackMembers.getOrNull(idx + 1)
                                    ?: activeStackMembers.getOrNull(idx - 1)
                                val nextPage = nextMember?.let { nm ->
                                    galleryItems.indexOfFirst { it.id == nm.id }
                                } ?: -1
                                if (nextPage >= 0 && nextPage != pagerState.currentPage) {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(nextPage)
                                    }
                                }
                            }
                            viewModel.removePhotoFromStack(activePhotoStack, removedId)
                            Toast.makeText(
                                context,
                                resources.getString(R.string.stack_removed_from_stack_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onKeepThisDeleteRest = { keptItem, extras ->
                        if (extras.isNotEmpty()) {
                            val keptId = keptItem.id.toLongOrNull() ?: activePhotoStack.bestShotId
                            onPendingKeepBest(keptId to extras)
                        }
                    },
                    onUnstack = {
                        onSetLastUnstacked(activePhotoStack)
                        viewModel.unstackPhotoStack(activePhotoStack)
                    },
                    onScrollInProgress = { scrolling ->
                        onFilmstripScrollingChange(scrolling)
                        if (scrolling) onUserInteraction()
                    },
                    onMenuOpenChange = { open ->
                        onStackMenuOpenChange(open)
                        if (open) onUserInteraction()
                    }
                )
            }

            val unstackedSnapshot = lastUnstackedStack
            AnimatedVisibility(
                visible = activePhotoStack == null && unstackedSnapshot != null && currentItem != null && !currentItem.isVideo,
                enter = fadeIn() + slideInVertically { it / 3 },
                exit = fadeOut() + slideOutVertically { it / 3 }
            ) {
                if (unstackedSnapshot != null) {
                    PhotoStackUnstackedUndoPill(
                        onRestack = {
                            viewModel.undoUnstackPhotoStack(unstackedSnapshot)
                            onClearLastUnstacked()
                        }
                    )
                }
            }

            if (motionPhotoInfo?.isMotionPhoto == true) {
                DetailMotionPhotoControl(
                    isMotionPlaying = isMotionPlaying,
                    onToggle = {
                        onToggleMotion()
                    }
                )
            }

            ViewerActionButtonsRow(
                currentItem = currentItem,
                isTrash = bucketName == "Trash",
                isFavorite = isFavorite,
                actions = viewerToolbarActions,
                onRestore = onRestoreAction,
                onPermanentDelete = onPermanentDeleteAction,
                onShare = onShareAction,
                onEdit = onEditAction,
                onFavorite = onFavoriteAction,
                onDelete = onDeleteAction,
                onInfo = { onShowInfo() },
                onMove = { onShowMove() },
                onVault = onVaultAction,
                onWallpaper = onWallpaperAction,
                onRotate = onRotateAction,
                onCopy = { onShowCopy() },
                onCopyClipboard = {
                    val item = currentItem ?: return@ViewerActionButtonsRow
                    val uri = resolvedCurrentUri ?: item.uri
                    coroutineScope.launch {
                        ClipboardImageHelper.copyImageToClipboard(
                            context = context,
                            uri = uri
                        )
                    }
                },
                onRename = { onShowRename() },
                onPrint = {
                    val item = currentItem ?: return@ViewerActionButtonsRow
                    val uri = resolvedCurrentUri ?: item.uri
                    PhotoPrintHelper.printPhoto(
                        context = context,
                        uri = uri,
                        jobName = item.name
                    )
                },
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .widthIn(max = 380.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            onUserInteraction()
                        }
                    }
            )
        }
    }
}
