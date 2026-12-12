package com.inferno.gallery.ui

import android.content.Context
import android.content.res.Resources
import android.net.Uri
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.inferno.gallery.R
import com.inferno.gallery.data.VaultAuthManager
import com.inferno.gallery.data.media.MediaOpResult
import com.inferno.gallery.ui.components.AlbumPickerSheet
import com.inferno.gallery.ui.vault.VaultPinVerifyDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SelectionMoveCopySheets(
    showMoveSheet: Boolean,
    onDismissMove: () -> Unit,
    showCopySheet: Boolean,
    onDismissCopy: () -> Unit,
    selectedUris: Set<String>,
    viewModel: GalleryViewModel
) {
    if (showMoveSheet) {
        val albums by viewModel.allAlbums.collectAsState()
        AlbumPickerSheet(
            title = stringResource(R.string.sheet_move_to_album),
            itemCount = selectedUris.size,
            albums = albums,
            confirmPathButtonText = stringResource(R.string.sheet_move_here),
            onDismissRequest = { onDismissMove() },
            onSelectAlbum = { album ->
                onDismissMove()
                viewModel.moveSelectedMedia(album)
            },
            onSelectPath = { path ->
                onDismissMove()
                viewModel.moveSelectedMediaToPath(path)
            }
        )
    }

    if (showCopySheet) {
        val albums by viewModel.allAlbums.collectAsState()
        AlbumPickerSheet(
            title = stringResource(R.string.sheet_copy_to_album),
            itemCount = selectedUris.size,
            albums = albums,
            confirmPathButtonText = stringResource(R.string.sheet_copy_here),
            onDismissRequest = { onDismissCopy() },
            onSelectAlbum = { album ->
                onDismissCopy()
                viewModel.copySelectedMedia(album)
            },
            onSelectPath = { path ->
                onDismissCopy()
                viewModel.copySelectedMediaToPath(path)
            }
        )
    }
}

@Composable
internal fun SelectionVaultPinHost(
    pendingVaultHideAction: (() -> Unit)?,
    onClearPending: () -> Unit,
    vaultAuthManager: VaultAuthManager
) {
    pendingVaultHideAction?.let { action ->
        VaultPinVerifyDialog(
            vaultAuthManager = vaultAuthManager,
            onVerified = {
                onClearPending()
                action()
            },
            onDismiss = onClearPending
        )
    }
}

internal fun launchSelectionDelete(
    isPermanent: Boolean,
    selectedUris: Set<String>,
    arePhotoStacksCollapsed: Boolean,
    viewModel: GalleryViewModel,
    coroutineScope: CoroutineScope,
    context: Context,
    resources: Resources,
    onPendingTrashUris: (List<String>) -> Unit,
    permanentDeleteLauncher: ActivityResultLauncher<IntentSenderRequest>,
    trashLauncher: ActivityResultLauncher<IntentSenderRequest>
) {
    val rawSelected = selectedUris.toList()
    if (rawSelected.isEmpty()) return
    coroutineScope.launch(Dispatchers.IO) {
        val resolvedTargetStrings = viewModel.resolveDeletionUris(rawSelected, arePhotoStacksCollapsed)
        val parsedUris = resolvedTargetStrings.map { Uri.parse(it) }
        val result = if (isPermanent) {
            viewModel.mediaOps.deletePermanently(parsedUris)
        } else {
            viewModel.mediaOps.trash(parsedUris, trashed = true)
        }
        withContext(Dispatchers.Main) {
            when (result) {
                is MediaOpResult.Completed -> {
                    if (result.dbCleanupUris.isNotEmpty()) {
                        viewModel.deleteSelectedMediaFromDb(result.dbCleanupUris)
                    }
                    val targetStrings = result.affectedUris.map { it.toString() }.ifEmpty { resolvedTargetStrings }
                    if (isPermanent) {
                        viewModel.deleteSelectedMediaFromDb(targetStrings)
                    } else {
                        viewModel.trashSelectedMedia(targetStrings)
                    }
                    viewModel.clearSelection()
                }

                is MediaOpResult.NeedsConsent -> {
                    if (result.dbCleanupUris.isNotEmpty()) {
                        viewModel.deleteSelectedMediaFromDb(result.dbCleanupUris)
                    }
                    onPendingTrashUris(result.pendingDbUris)
                    val request = IntentSenderRequest.Builder(result.intentSender).build()
                    if (isPermanent) {
                        permanentDeleteLauncher.launch(request)
                    } else {
                        trashLauncher.launch(request)
                    }
                }

                is MediaOpResult.NothingToDo -> {
                    if (result.dbCleanupUris.isNotEmpty()) {
                        viewModel.deleteSelectedMediaFromDb(result.dbCleanupUris)
                    }
                    viewModel.clearSelection()
                    Toast.makeText(context, resources.getString(R.string.toast_items_missing), Toast.LENGTH_SHORT).show()
                }

                is MediaOpResult.Failed -> {
                    Toast.makeText(context, resources.getString(R.string.toast_error_msg, result.message), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
