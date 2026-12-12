package com.inferno.gallery.ui

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.view.View
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.inferno.gallery.R
import com.inferno.gallery.ui.utils.GoogleLensUtils
import com.inferno.gallery.ui.utils.ShareUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal data class DetailSimpleActions(
    val share: () -> Unit,
    val edit: () -> Unit,
    val favorite: () -> Unit,
    val wallpaper: () -> Unit,
    val lens: () -> Unit
)

@Composable
internal fun rememberDetailSimpleActions(
    currentItem: GalleryItem?,
    resolvedCurrentUri: Uri?,
    viewModel: GalleryViewModel,
    context: Context,
    resources: Resources,
    coroutineScope: CoroutineScope,
    heartView: View,
    flushPendingRotation: () -> Unit,
    onNavigateToEditor: (Uri) -> Unit,
    onNavigateToVideoTrimmer: (Uri) -> Unit
): DetailSimpleActions = remember(currentItem, resolvedCurrentUri) {
    DetailSimpleActions(
        share = {
            val item = currentItem
            if (item != null) {
                coroutineScope.launch {
                    val strip = viewModel.settingsRepository.stripMetadataOnShareFlow.first()
                    ShareUtils.shareMedia(context, listOf(item.uri), strip)
                }
            }
        },
        edit = {
            if (currentItem != null) {
                flushPendingRotation()
                val uri = resolvedCurrentUri ?: currentItem.uri
                if (!currentItem.isVideo) onNavigateToEditor(uri) else onNavigateToVideoTrimmer(uri)
            }
        },
        favorite = {
            if (currentItem != null) {
                heartView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                viewModel.toggleFavorite(currentItem.id)
            }
        },
        wallpaper = {
            if (currentItem != null) {
                val intent = Intent(Intent.ACTION_ATTACH_DATA).apply {
                    setDataAndType(resolvedCurrentUri ?: currentItem.uri, "image/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    putExtra("mimeType", "image/*")
                }
                try {
                    context.startActivity(Intent.createChooser(intent, resources.getString(R.string.chooser_set_as)))
                } catch (e: Exception) {
                    Toast.makeText(context, resources.getString(R.string.toast_no_app_wallpaper), Toast.LENGTH_SHORT).show()
                }
            }
        },
        lens = {
            if (currentItem != null) {
                GoogleLensUtils.launch(context, resolvedCurrentUri ?: currentItem.uri)
            }
        }
    )
}
