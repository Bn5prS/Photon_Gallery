package com.inferno.gallery.ui

import android.content.Context
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.data.MotionPhotoInfo
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.dismissTip
import com.inferno.gallery.data.tipMotionPhotoDismissedFlow
import com.inferno.gallery.ui.components.DetailedExifData
import com.inferno.gallery.ui.components.ExifDetailsSheet
import com.inferno.gallery.ui.components.FloatingTipCard
import com.inferno.gallery.ui.components.extractDetailedExif
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun BoxScope.DetailInfoHost(
    showInfoCard: Boolean,
    onDismissInfo: () -> Unit,
    galleryItems: List<GalleryItem>,
    pagerState: PagerState,
    currentExif: DetailedExifData?,
    onExifChanged: (DetailedExifData?) -> Unit,
    isCurrentItemUltraHdr: Boolean,
    onNavigateToPerson: ((Long) -> Unit)?,
    context: Context,
    coroutineScope: CoroutineScope,
    settingsRepo: SettingsRepository,
    motionPhotoInfo: MotionPhotoInfo?,
    showUi: Boolean,
    viewerFilmstripEnabled: Boolean
) {
    ExifDetailsSheet(
        isOpen = showInfoCard,
        onDismiss = onDismissInfo,
        galleryItem = galleryItems.getOrNull(pagerState.currentPage),
        exifData = currentExif,
        isUltraHdr = isCurrentItemUltraHdr,
        onPersonClick = onNavigateToPerson,
        onStripComplete = { _, isCopy ->
            if (!isCopy) {
                coroutineScope.launch {
                    galleryItems.getOrNull(pagerState.currentPage)?.let { item ->
                        onExifChanged(extractDetailedExif(context, item))
                    }
                }
            }
        }
    )

    val tipMotionDismissed by settingsRepo.tipMotionPhotoDismissedFlow.collectAsState(initial = true)
    if (!tipMotionDismissed && motionPhotoInfo?.isMotionPhoto == true && showUi) {
        FloatingTipCard(
            title = stringResource(R.string.quick_tip),
            message = stringResource(R.string.tip_motion_photo),
            iconResId = R.drawable.ic_ms_motion_photos_on,
            onDismiss = {
                coroutineScope.launch {
                    settingsRepo.dismissTip(SettingsRepository.TIP_MOTION_PHOTO)
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (viewerFilmstripEnabled && galleryItems.size > 1) 180.dp else 130.dp)
        )
    }
}
