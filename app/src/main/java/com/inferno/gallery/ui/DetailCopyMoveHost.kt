package com.inferno.gallery.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import com.inferno.gallery.R
import com.inferno.gallery.ui.components.AlbumPickerSheet
import com.inferno.gallery.ui.vault.VaultPinVerifyDialog

@Composable
internal fun DetailCopyMoveHost(
    currentItem: GalleryItem?,
    showCopySheet: Boolean,
    showMoveSheet: Boolean,
    viewModel: GalleryViewModel,
    context: Context,
    pendingVaultHideAction: (() -> Unit)?,
    onDismissCopy: () -> Unit,
    onDismissMove: () -> Unit,
    onRequirePin: ((() -> Unit)?) -> Unit,
    onBack: () -> Unit
) {
    if (showCopySheet && currentItem != null) {
        val allAlbumsList by viewModel.allAlbums.collectAsState()
        AlbumPickerSheet(
            title = stringResource(R.string.sheet_copy_to_album),
            itemCount = 1,
            albums = allAlbumsList,
            showPrivateSpaceOption = false,
            onDismissRequest = { onDismissCopy() },
            onSelectAlbum = { bucket ->
                onDismissCopy()
                viewModel.copyMedia(listOf(currentItem.uri), bucket)
            },
            onSelectTreeUri = { treeUri ->
                onDismissCopy()
                viewModel.copyMediaToTreeUri(listOf(currentItem.uri), treeUri)
            }
        )
    }

    if (showMoveSheet && currentItem != null) {
        val allAlbumsList by viewModel.allAlbums.collectAsState()
        AlbumPickerSheet(
            title = stringResource(R.string.sheet_move_to_album),
            itemCount = 1,
            albums = allAlbumsList,
            showPrivateSpaceOption = true,
            onDismissRequest = { onDismissMove() },
            onSelectAlbum = { bucket ->
                onDismissMove()
                viewModel.moveMedia(listOf(currentItem.uri), bucket)
            },
            onSelectTreeUri = { treeUri ->
                onDismissMove()
                viewModel.moveMediaToTreeUri(listOf(currentItem.uri), treeUri)
            },
            onSelectPrivateSpace = {
                onDismissMove()
                val activity = context as? FragmentActivity
                if (activity != null) {
                    viewModel.vaultAuthManager.authenticateForHide(
                        activity = activity,
                        itemCount = 1,
                        onAuthenticated = {
                            viewModel.hideMedia(listOf(currentItem.uri), lockAfter = true)
                            onBack()
                        },
                        onRequirePinDialog = { onRequirePin(it) }
                    )
                }
            }
        )
    }

    pendingVaultHideAction?.let { action ->
        VaultPinVerifyDialog(
            vaultAuthManager = viewModel.vaultAuthManager,
            onVerified = {
                onRequirePin(null)
                action()
            },
            onDismiss = { onRequirePin(null) }
        )
    }
}
