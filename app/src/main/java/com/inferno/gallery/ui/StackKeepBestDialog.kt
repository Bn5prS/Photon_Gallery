package com.inferno.gallery.ui

import android.content.Context
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.MediaUriUtils
import com.inferno.gallery.data.PhotoStack
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeFull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun StackKeepBestDialog(
    pending: Pair<Long, List<GalleryItem>>?,
    activePhotoStack: PhotoStack?,
    viewModel: GalleryViewModel,
    coroutineScope: CoroutineScope,
    context: android.content.Context,
    resources: android.content.res.Resources,
    keepBestTrashLauncher: androidx.activity.result.ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>,
    onDismiss: () -> Unit,
    onPendingBest: (Long?) -> Unit,
    onPendingTrashUris: (List<String>) -> Unit
) {
    pending?.let { (bestShotId, extras) ->
        val count = extras.size
        val reclaimableBytes = remember(extras) { extras.sumOf { it.size.coerceAtLeast(0L) } }
        val sizeSuffix = remember(reclaimableBytes) {
            if (reclaimableBytes > 0L) {
                " (${android.text.format.Formatter.formatShortFileSize(context, reclaimableBytes)})"
            } else ""
        }
        val bodyText = if (count == 1) {
            stringResource(R.string.stack_keep_this_confirm_body_one) + sizeSuffix
        } else {
            stringResource(R.string.stack_keep_this_confirm_body_many, count) + sizeSuffix
        }

        AlertDialog(
            onDismissRequest = { onDismiss() },
            shape = ShapeExtraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            icon = {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.stack_keep_this_confirm_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = bodyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismiss()
                        val currentStack = activePhotoStack
                        if (currentStack != null && bestShotId != currentStack.bestShotId) {
                            viewModel.setPhotoStackBestShot(currentStack, bestShotId)
                        }
                        val contentUris = extras.mapNotNull { item ->
                            if (item.uri.toString().startsWith("content://")) {
                                MediaUriUtils.normalizeMediaUri(item.uri)
                            } else null
                        }
                        if (contentUris.isNotEmpty()) {
                            onPendingBest(bestShotId)
                            onPendingTrashUris(extras.map { it.uri.toString() })
                            coroutineScope.launch(Dispatchers.IO) {
                                try {
                                    val trashIntent = MediaStore.createTrashRequest(
                                        context.contentResolver,
                                        contentUris,
                                        true
                                    )
                                    val request = IntentSenderRequest.Builder(trashIntent.intentSender).build()
                                    withContext(Dispatchers.Main) {
                                        keepBestTrashLauncher.launch(request)
                                    }
                                } catch (e: Exception) {
                                    withContext(Dispatchers.Main) {
                                        onPendingTrashUris(emptyList())
                                        onPendingBest(null)
                                        Toast.makeText(
                                            context,
                                            resources.getString(R.string.toast_unable_trash_extras, e.message ?: ""),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        }
                    },
                    shape = ShapeFull,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.stack_keep_best_confirm_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { onDismiss() },
                    shape = ShapeFull
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
