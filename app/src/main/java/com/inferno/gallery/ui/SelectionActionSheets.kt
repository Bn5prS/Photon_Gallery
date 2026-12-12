package com.inferno.gallery.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.MediaUriUtils
import com.inferno.gallery.data.VaultAuthManager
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
    context: android.content.Context,
    resources: android.content.res.Resources,
    onPendingTrashUris: (List<String>) -> Unit,
    permanentDeleteLauncher: androidx.activity.result.ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>,
    trashLauncher: androidx.activity.result.ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>
) {
    val rawSelected = selectedUris.toList()
    if (rawSelected.isNotEmpty()) {
        coroutineScope.launch(Dispatchers.IO) {
            var resolvedTargetStrings = rawSelected
            try {
                resolvedTargetStrings = viewModel.resolveDeletionUris(rawSelected, arePhotoStacksCollapsed)
                val parsedUris = resolvedTargetStrings.map { Uri.parse(it) }
                val partition = MediaUriUtils.partitionUrisForAction(context, parsedUris)
                if (partition.ghostUris.isNotEmpty()) {
                    val ghostStrings = partition.ghostUris.flatMap {
                        listOf(it.toString(), MediaUriUtils.normalizeUriString(it.toString()))
                    }.distinct()
                    viewModel.deleteSelectedMediaFromDb(ghostStrings)
                }
                if (isPermanent && partition.directFileEntries.isNotEmpty()) {
                    val directDeleted = MediaUriUtils.deleteDirectEntries(context, partition.directFileEntries)
                    if (directDeleted.isNotEmpty()) {
                        viewModel.deleteSelectedMediaFromDb(directDeleted)
                    }
                }

                val validUris = partition.mediaStoreRequestUris
                if (validUris.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        viewModel.clearSelection()
                        android.widget.Toast.makeText(context, resources.getString(R.string.toast_items_missing), android.widget.Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                onPendingTrashUris(partition.requestDbUriStrings.ifEmpty { validUris.map { it.toString() } })
                val intentSender = if (isPermanent) {
                    android.provider.MediaStore.createDeleteRequest(
                        context.contentResolver,
                        validUris
                    ).intentSender
                } else {
                    android.provider.MediaStore.createTrashRequest(
                        context.contentResolver,
                        validUris,
                        true
                    ).intentSender
                }
                val request = IntentSenderRequest.Builder(intentSender).build()
                withContext(Dispatchers.Main) {
                    if (isPermanent) {
                        permanentDeleteLauncher.launch(request)
                    } else {
                        trashLauncher.launch(request)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (e is IllegalArgumentException && e.message?.contains("Invalid Uri") == true) {
                        viewModel.deleteSelectedMediaFromDb(resolvedTargetStrings)
                        viewModel.clearSelection()
                        android.widget.Toast.makeText(context, resources.getString(R.string.toast_removed_invalid_items), android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        android.widget.Toast.makeText(context, resources.getString(R.string.toast_error_msg, e.message ?: ""), android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}
