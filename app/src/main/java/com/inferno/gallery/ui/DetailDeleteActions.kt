package com.inferno.gallery.ui

import android.content.Context
import android.content.res.Resources
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.inferno.gallery.R
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.media.MediaOpResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class DetailDeleteActions(
    val restore: () -> Unit,
    val permanentDelete: () -> Unit,
    val delete: () -> Unit
)

internal fun launchDetailTrashOrDelete(
    item: GalleryItem,
    permanent: Boolean,
    context: Context,
    resources: Resources,
    coroutineScope: CoroutineScope,
    viewModel: GalleryViewModel,
    launcher: ActivityResultLauncher<IntentSenderRequest>,
    onClearPending: () -> Unit
) {
    coroutineScope.launch(Dispatchers.IO) {
        val result = if (permanent) {
            viewModel.mediaOps.deletePermanently(listOf(item.uri))
        } else {
            viewModel.mediaOps.trash(listOf(item.uri), trashed = true)
        }
        withContext(Dispatchers.Main) {
            when (result) {
                is MediaOpResult.Completed -> {
                    if (permanent || item.bucketName == BucketNames.TRASH) {
                        viewModel.deleteMediaPermanentlyOptimistically(item.uri.toString())
                    } else {
                        viewModel.removeMediaOptimistically(item.uri.toString())
                    }
                    onClearPending()
                }

                is MediaOpResult.NeedsConsent -> {
                    launcher.launch(IntentSenderRequest.Builder(result.intentSender).build())
                }

                is MediaOpResult.NothingToDo -> {
                    viewModel.deleteMediaPermanentlyOptimistically(item.uri.toString())
                    Toast.makeText(context, resources.getString(R.string.toast_item_missing), Toast.LENGTH_SHORT).show()
                    onClearPending()
                }

                is MediaOpResult.Failed -> {
                    onClearPending()
                    Toast.makeText(
                        context,
                        resources.getString(
                            if (permanent) R.string.toast_unable_delete else R.string.toast_unable_trash,
                            result.message
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }
}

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
    onClearPending: () -> Unit,
    onShowDeleteConfirm: () -> Unit
): DetailDeleteActions = remember(currentItem, currentPage, confirmDeleteEnabled) {
    fun launchTrash(permanent: Boolean) {
        val item = currentItem ?: return
        if (!item.uri.toString().startsWith("content://")) {
            Toast.makeText(context, resources.getString(R.string.toast_cannot_delete), Toast.LENGTH_SHORT).show()
            return
        }
        onPendingDelete(item, currentPage, permanent)
        launchDetailTrashOrDelete(
            item = item,
            permanent = permanent,
            context = context,
            resources = resources,
            coroutineScope = coroutineScope,
            viewModel = viewModel,
            launcher = deleteLauncher,
            onClearPending = onClearPending
        )
    }

    DetailDeleteActions(
        restore = {
            val item = currentItem
            if (item != null && item.uri.toString().startsWith("content://")) {
                onPendingDelete(item, currentPage, false)
                coroutineScope.launch(Dispatchers.IO) {
                    val result = viewModel.mediaOps.trash(listOf(item.uri), trashed = false)
                    withContext(Dispatchers.Main) {
                        when (result) {
                            is MediaOpResult.Completed -> {
                                viewModel.restoreMediaOptimistically(item.uri.toString())
                                onClearPending()
                            }

                            is MediaOpResult.NeedsConsent -> {
                                restoreLauncher.launch(IntentSenderRequest.Builder(result.intentSender).build())
                            }

                            is MediaOpResult.NothingToDo -> {
                                viewModel.deleteMediaPermanentlyOptimistically(item.uri.toString())
                                Toast.makeText(context, resources.getString(R.string.toast_item_missing), Toast.LENGTH_SHORT).show()
                                onClearPending()
                            }

                            is MediaOpResult.Failed -> {
                                onClearPending()
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.toast_unable_restore, result.message),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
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
                    onPendingDelete(item, currentPage, viewModel.sessionSkipRecycleBin)
                    onShowDeleteConfirm()
                } else {
                    launchTrash(permanent = viewModel.sessionSkipRecycleBin)
                }
            }
        }
    )
}
