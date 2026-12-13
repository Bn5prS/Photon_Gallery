package com.inferno.gallery.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.data.cloud.CloudProgressEstimator
import com.inferno.gallery.data.cloud.CloudSyncProgress
import com.inferno.gallery.ui.settings.CloudSettingsViewModel
import com.inferno.gallery.ui.theme.ShapeExtraLarge

/**
 * Compact Material 3 Expressive live sync banner displayed at the top of the `Fotos` timeline
 * (above "Heute") whenever cloud upload or remote library preview download is active.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CloudSyncStatusBanner(
    progress: CloudSyncProgress,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = progress.isRunning || !progress.lastError.isNullOrBlank()
    var showDetailsDialog by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val isError = !progress.isRunning && !progress.lastError.isNullOrBlank()
        val containerColor = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
        val contentColor = if (isError) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }

        Surface(
            onClick = { showDetailsDialog = true },
            shape = ShapeExtraLarge,
            color = containerColor,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(
                            if (progress.isRemoteImport) R.drawable.ic_ms_download else R.drawable.ic_ms_thin_cloud
                        ),
                        contentDescription = null,
                        tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isError) "Cloud sync paused" else progress.phase.ifBlank { "Syncing with cloud…" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val detailLine = buildString {
                            if (isError) {
                                append(progress.lastError.orEmpty())
                            } else {
                                if (!progress.activeAlbum.isNullOrBlank()) {
                                    append(progress.activeAlbum)
                                    append(" · ")
                                }
                                if (!progress.currentFileName.isNullOrBlank()) {
                                    append(progress.currentFileName)
                                }
                            }
                        }
                        if (detailLine.isNotBlank()) {
                            Text(
                                text = detailLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = contentColor.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (progress.isRunning) {
                        IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                contentDescription = "Cancel sync",
                                tint = contentColor.copy(alpha = 0.75f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else if (isError) {
                        TextButton(onClick = onRetry) {
                            Text("Retry")
                        }
                    }
                }

                if (progress.isRunning) {
                    if (progress.totalCount > 0 || progress.totalBytes > 0L) {
                        LinearWavyProgressIndicator(
                            progress = { progress.fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        )
                    } else {
                        LinearWavyProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val countText = if (progress.totalCount > 0) {
                            "${progress.completedCount} / ${progress.totalCount} items"
                        } else {
                            "Preparing…"
                        }
                        val speedText = if (progress.speedBytesPerSec > 0L) {
                            " · ${CloudSettingsViewModel.formatBytes(progress.speedBytesPerSec)}/s"
                        } else ""
                        Text(
                            text = countText + speedText,
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor.copy(alpha = 0.8f)
                        )

                        val etaLabel = CloudProgressEstimator.formatEta(progress.estimatedRemainingSec)
                        if (etaLabel != null) {
                            Text(
                                text = "$etaLabel · Tap for details",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Text(
                                text = "Tap for details",
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor.copy(alpha = 0.65f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDetailsDialog) {
        val etaLabel = CloudProgressEstimator.formatEta(progress.estimatedRemainingSec) ?: "Calculating…"
        AlertDialog(
            onDismissRequest = { showDetailsDialog = false },
            title = {
                Text(
                    text = if (progress.isRemoteImport) "Remote Library Import" else "Cloud Sync",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailRow("Status", progress.phase.ifBlank { if (progress.isRunning) "Syncing…" else "Idle" })
                    progress.activeAlbum?.let { DetailRow("Album", it) }
                    progress.currentFileName?.let { DetailRow("Current file", it) }
                    if (progress.totalCount > 0) {
                        val pct = ((progress.fraction) * 100f).toInt()
                        DetailRow("Progress", "${progress.completedCount} / ${progress.totalCount} items ($pct%)")
                    }
                    if (progress.bytesTransferred > 0L) {
                        val bytesVal = if (progress.totalBytes > 0L) {
                            "${CloudSettingsViewModel.formatBytes(progress.bytesTransferred)} / ${CloudSettingsViewModel.formatBytes(progress.totalBytes)}"
                        } else {
                            CloudSettingsViewModel.formatBytes(progress.bytesTransferred)
                        }
                        DetailRow("Transferred", bytesVal)
                    }
                    if (progress.speedBytesPerSec > 0L) {
                        DetailRow("Speed", "${CloudSettingsViewModel.formatBytes(progress.speedBytesPerSec)}/s")
                    }
                    if (progress.isRunning) {
                        DetailRow("Estimated time", etaLabel)
                    }
                    progress.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                        HorizontalDivider()
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetailsDialog = false }) {
                    Text("Close")
                }
            },
            dismissButton = {
                if (progress.isRunning) {
                    TextButton(onClick = {
                        onCancel()
                        showDetailsDialog = false
                    }) {
                        Text("Cancel Sync", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    TextButton(onClick = {
                        onRetry()
                        showDetailsDialog = false
                    }) {
                        Text("Sync Now")
                    }
                }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.6f)
        )
    }
}
