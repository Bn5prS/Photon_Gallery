package com.inferno.gallery.ui

import android.content.Context
import android.content.res.Resources
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.inferno.gallery.R
import com.inferno.gallery.data.MediaUriUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class DetailDeleteActions(
    val restore: () -> Unit,
    val permanentDelete: () -> Unit,
    val delete: () -> Unit
)

@Composable
internal fun rememberDetailDeleteActions(
    currentItem: GalleryItem?,
    currentPage: Int,
    context: Context,
    resources: Resources,
    coroutineScope: CoroutineScope,
    viewModel: GalleryViewModel,
    restoreLauncher: ActivityResultLauncher<IntentSenderRequest>,
    deleteLauncher: ActivityResultLauncher<IntentSenderRequest>,
    confirmDeleteEnabled: Boolean,
    onPendingDelete: (GalleryItem, Int, Boolean) -> Unit,
    onShowDeleteConfirm: () -> Unit
): DetailDeleteActions = remember(currentItem, currentPage, confirmDeleteEnabled) {
    fun launchTrash(permanent: Boolean) {
        val item = currentItem ?: return
        if (!item.uri.toString().startsWith("content://")) {
            Toast.makeText(context, resources.getString(R.string.toast_cannot_delete), Toast.LENGTH_SHORT).show()
            return
        }
        onPendingDelete(item, currentPage, permanent)
        if (!permanent && (viewModel.sessionSkipDeleteConfirmation || !confirmDeleteEnabled)) {
            // handled below
        }
        coroutineScope.launch(Dispatchers.IO) {
            try {
                val normUri = MediaUriUtils.normalizeMediaUri(item.uri)
                val intentSender = if (permanent) {
                    MediaStore.createDeleteRequest(context.contentResolver, listOf(normUri)).intentSender
                } else {
                    MediaStore.createTrashRequest(context.contentResolver, listOf(normUri), true).intentSender
                }
                val request = IntentSenderRequest.Builder(intentSender).build()
                withContext(Dispatchers.Main) {
                    if (permanent) deleteLauncher.launch(request) else deleteLauncher.launch(request)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (e is IllegalArgumentException && e.message?.contains("Invalid Uri") == true) {
                        viewModel.deleteMediaPermanentlyOptimistically(item.uri.toString())
                        Toast.makeText(context, resources.getString(R.string.toast_item_missing), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(
                            context,
                            resources.getString(if (permanent) R.string.toast_unable_delete else R.string.toast_unable_trash, e.message ?: ""),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    DetailDeleteActions(
        restore = {
            val item = currentItem
            if (item != null && item.uri.toString().startsWith("content://")) {
                onPendingDelete(item, currentPage, false)
                coroutineScope.launch(Dispatchers.IO) {
                    try {
                        val normUri = MediaUriUtils.normalizeMediaUri(item.uri)
                        val restoreIntent = MediaStore.createTrashRequest(context.contentResolver, listOf(normUri), false)
                        val request = IntentSenderRequest.Builder(restoreIntent.intentSender).build()
                        withContext(Dispatchers.Main) { restoreLauncher.launch(request) }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, resources.getString(R.string.toast_unable_restore, e.message ?: ""), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        },
        permanentDelete = { launchTrash(permanent = true) },
        delete = {
            val item = currentItem
            if (item != null) {
                if (!item.uri.toString().startsWith("content://")) {
                    Toast.makeText(context, resources.getString(R.string.toast_cannot_delete), Toast.LENGTH_SHORT).show()
                } else if (!viewModel.sessionSkipDeleteConfirmation && confirmDeleteEnabled) {
                    onShowDeleteConfirm()
                } else {
                    launchTrash(permanent = viewModel.sessionSkipRecycleBin)
                }
            }
        }
    )
}
