package com.inferno.gallery.ui.people

import android.content.Context
import android.content.res.Resources
import android.widget.Toast
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inferno.gallery.R
import com.inferno.gallery.ui.theme.ShapeFull

@Composable
internal fun PeopleNotFaceConfirmDialog(
    selectedIds: Set<Long>,
    viewModel: PeopleViewModel,
    context: Context,
    resources: Resources,
    haptic: HapticFeedback,
    onDismissNotFace: () -> Unit
) {
    if (selectedIds.isNotEmpty()) {
        val idsSnapshot = selectedIds.toList()
        val count = idsSnapshot.size
        AlertDialog(
            onDismissRequest = { onDismissNotFace() },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = if (count == 1) {
                        stringResource(R.string.people_not_a_face_confirm_title_one)
                    } else {
                        stringResource(R.string.people_not_a_face_confirm_title_many, count)
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, fontWeight = FontWeight.Medium)
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.people_not_a_face_confirm_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissNotFace()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.dismissPersonsAsNotFaces(idsSnapshot) { removed ->
                            if (removed > 0) {
                                val msg = if (removed == 1) {
                                    resources.getString(R.string.people_removed_not_faces_toast_one)
                                } else {
                                    resources.getString(R.string.people_removed_not_faces_toast_many, removed)
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    shape = ShapeFull,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(
                        text = stringResource(R.string.people_not_a_face_confirm_action),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { onDismissNotFace() },
                    shape = ShapeFull
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }
}

@Composable
internal fun PeopleResetIgnoredDialog(
    ignoredFacesCount: Int,
    viewModel: PeopleViewModel,
    context: Context,
    resources: Resources,
    onDismissResetIgnored: () -> Unit
) {
    if (ignoredFacesCount > 0) {
        val currentIgnoredCount = ignoredFacesCount
        AlertDialog(
            onDismissRequest = { onDismissResetIgnored() },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = stringResource(R.string.people_reset_ignored_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, fontWeight = FontWeight.Medium)
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.people_reset_ignored_body, currentIgnoredCount),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissResetIgnored()
                        viewModel.clearIgnoredFaces {
                            Toast.makeText(
                                context,
                                resources.getString(R.string.people_reset_ignored_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    shape = ShapeFull
                ) {
                    Text(
                        text = stringResource(R.string.people_reset_ignored_confirm),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { onDismissResetIgnored() },
                    shape = ShapeFull
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }
}
