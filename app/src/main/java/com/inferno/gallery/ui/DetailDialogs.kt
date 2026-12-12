package com.inferno.gallery.ui

import android.app.PendingIntent
import android.content.Context
import android.content.res.Resources
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.MediaUriUtils
import com.inferno.gallery.ui.components.PhotonDialog
import com.inferno.gallery.ui.components.TrashSessionOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DeleteMediaConfirmDialog(
    pendingDeleteItem: GalleryItem?,
    viewModel: GalleryViewModel,
    context: Context,
    resources: Resources,
    coroutineScope: CoroutineScope,
    launcher: ActivityResultLauncher<IntentSenderRequest>,
    onDismiss: () -> Unit,
    onPendingPermanent: (Boolean) -> Unit
) {
    if (pendingDeleteItem == null) return
    val item = pendingDeleteItem
    if (pendingDeleteItem != null) {
        val item = pendingDeleteItem!!
        var dialogSkipConfirm by remember { mutableStateOf(viewModel.sessionSkipDeleteConfirmation) }
        var dialogSkipRecycleBin by remember { mutableStateOf(viewModel.sessionSkipRecycleBin) }
        val isPermanent = dialogSkipRecycleBin

        PhotonDialog(
            onDismissRequest = { onDismiss() },
            title = stringResource(
                if (isPermanent) R.string.dialog_delete_perm_one_title else R.string.dialog_move_trash_one_title
            ),
            subtitle = stringResource(
                if (isPermanent) R.string.dialog_delete_perm_one_sub else R.string.dialog_move_trash_30d_sub
            ),
            icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
            confirmText = stringResource(
                if (isPermanent) R.string.action_delete_forever else R.string.stack_keep_best_confirm_action
            ),
            isDanger = isPermanent,
            onConfirm = {
                onDismiss()
                onPendingPermanent(isPermanent)
                viewModel.setTrashSessionOptions(dialogSkipConfirm, dialogSkipRecycleBin)
                if (dialogSkipConfirm) {
                    Toast.makeText(
                        context,
                        resources.getString(
                            if (dialogSkipRecycleBin) R.string.toast_session_direct_delete
                            else R.string.toast_session_quick_trash
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                coroutineScope.launch(Dispatchers.IO) {
                    try {
                        val normUri = MediaUriUtils.normalizeMediaUri(item.uri)
                        val intentSender = if (isPermanent) {
                            MediaStore.createDeleteRequest(
                                context.contentResolver,
                                listOf(normUri)
                            ).intentSender
                        } else {
                            MediaStore.createTrashRequest(
                                context.contentResolver,
                                listOf(normUri),
                                true
                            ).intentSender
                        }
                        val request = IntentSenderRequest.Builder(intentSender).build()
                        withContext(Dispatchers.Main) {
                            launcher.launch(request)
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            if (e is IllegalArgumentException && e.message?.contains("Invalid Uri") == true) {
                                viewModel.deleteMediaPermanentlyOptimistically(item.uri.toString())
                                Toast.makeText(context, resources.getString(R.string.toast_item_missing), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.toast_unable_delete, e.message ?: ""),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }
            },
            dismissText = stringResource(R.string.action_cancel),
            onDismiss = { onDismiss() },
            content = {
                TrashSessionOptions(
                    skipConfirm = dialogSkipConfirm,
                    onSkipConfirmChange = { dialogSkipConfirm = it },
                    skipRecycleBin = dialogSkipRecycleBin,
                    onSkipRecycleBinChange = { dialogSkipRecycleBin = it }
                )
            }
        )
    }
}

@Composable
internal fun RenameMediaDialogHost(
    currentItem: GalleryItem?,
    viewModel: GalleryViewModel,
    context: Context,
    onDismiss: () -> Unit,
    onPendingRename: (GalleryItem, String, PendingIntent) -> Unit
) {
    if (currentItem == null) return
    if (currentItem != null) {
        var renameText by remember(currentItem) { mutableStateOf(currentItem.name.substringBeforeLast('.')) }
        val ext = remember(currentItem) { currentItem.name.substringAfterLast('.', "") }
        val isChanged = renameText.isNotBlank() && (if (ext.isNotEmpty()) "$renameText.$ext" else renameText) != currentItem.name
        PhotonDialog(
            onDismissRequest = { onDismiss() },
            title = stringResource(R.string.dialog_rename_title),
            subtitle = if (ext.isNotEmpty()) ".$ext" else null,
            icon = ImageVector.vectorResource(R.drawable.ic_ms_edit),
            confirmText = stringResource(R.string.action_save),
            isConfirmEnabled = isChanged,
            onConfirm = {
                val trimmed = renameText.trim()
                if (trimmed.isNotEmpty()) {
                    val finalNewName = if (ext.isNotEmpty()) "$trimmed.$ext" else trimmed
                    if (finalNewName != currentItem.name) {
                        viewModel.renameMedia(context, currentItem, finalNewName) { pendingIntent ->
                            onPendingRename(currentItem, finalNewName, pendingIntent)
                        }
                    }
                }
                onDismiss()
            },
            dismissText = stringResource(R.string.action_cancel),
            onDismiss = { onDismiss() },
            content = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text(stringResource(R.string.dialog_rename_label)) },
                    trailingIcon = if (ext.isNotEmpty()) {
                        {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.padding(end = 8.dp)
                            ) {
                                Text(
                                    text = ".$ext",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    } else null,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        )
    }
}
