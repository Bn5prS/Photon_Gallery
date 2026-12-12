package com.inferno.gallery.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.data.cloud.CloudAlbumRuleEntity
import com.inferno.gallery.data.cloud.CloudSettings
import com.inferno.gallery.data.cloud.CloudSyncLogEntry
import com.inferno.gallery.data.cloud.CloudUriContract
import com.inferno.gallery.ui.components.PhotonConnectedCardGroup
import com.inferno.gallery.ui.components.PhotonConnectedCardWrapper
import com.inferno.gallery.ui.theme.ShapeLarge

@Composable
internal fun CloudActivityLogsSection(
    activityLogs: List<CloudSyncLogEntry>,
    onClearLogs: () -> Unit
) {
    CloudSectionTitle("Sync Activity & Logs")
    CloudCardGroup(
        items = listOf {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (activityLogs.isEmpty()) "No recent runs recorded yet" else "Last ${activityLogs.size} runs",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (activityLogs.isNotEmpty()) {
                        TextButton(onClick = onClearLogs) {
                            Text("Clear")
                        }
                    }
                }

                if (activityLogs.isEmpty()) {
                    Text(
                        text = "Sync, remote scan, and cleanup runs will appear here with timestamps, duration, and transfer stats.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val timeFmt = remember {
                        java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.getDefault())
                    }
                    activityLogs.take(15).forEachIndexed { idx, entry ->
                        if (idx > 0) HorizontalDivider()
                        val durLabel = when {
                            entry.durationMs < 1000L -> "${entry.durationMs}ms"
                            entry.durationMs < 60_000L -> "%.1fs".format(entry.durationMs / 1000.0)
                            else -> "${entry.durationMs / 60_000L}m ${(entry.durationMs % 60_000L) / 1000L}s"
                        }
                        val envTags = buildList {
                            if (entry.onCharger) add("Charger")
                            if (entry.onWifi) add("Wi-Fi")
                            if (entry.bytesTransferred > 0L) add(CloudSettingsViewModel.formatBytes(entry.bytesTransferred))
                        }.joinToString(" · ")
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.operation + if (!entry.success) " (Failed)" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (entry.success) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "${timeFmt.format(java.util.Date(entry.timestampMs))} · $durLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (entry.summary.isNotBlank()) {
                                Text(
                                    text = entry.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (envTags.isNotBlank()) {
                                Text(
                                    text = envTags,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    )
}

@Composable
internal fun CloudSelectedAlbumsDialog(
    availableAlbums: List<String>,
    selectedAlbums: Set<String>,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var tempSelection by remember(selectedAlbums) { mutableStateOf(selectedAlbums) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Albums to Sync") },
        text = {
            Column {
                Text(
                    text = "Leave all unchecked to sync every non-excluded album.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(availableAlbums) { album ->
                        val checked = album in tempSelection
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    tempSelection = if (isChecked) tempSelection + album else tempSelection - album
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(album, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(tempSelection) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun CloudAlbumRulesDialog(
    availableAlbums: List<String>,
    albumRules: List<CloudAlbumRuleEntity>,
    settings: CloudSettings,
    onUpsertRule: (CloudAlbumRuleEntity) -> Unit,
    onDoneAndSync: () -> Unit,
    onDismiss: () -> Unit
) {
    val rulesByBucket = remember(albumRules) { albumRules.associateBy { it.bucketName } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Synced Albums & Remote Folders") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enable any album to back it up to your cloud server. Each album syncs to its own folder by default, or you can set a custom remote folder path.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(availableAlbums) { album ->
                        val existingRule = rulesByBucket[album]
                        val defaultSyncEnabled = if (settings.selectedAlbums.isEmpty()) true else album in settings.selectedAlbums
                        val rule = existingRule ?: CloudAlbumRuleEntity(
                            bucketName = album,
                            syncEnabled = defaultSyncEnabled
                        )
                        val defaultRemoteDir = CloudUriContract.resolveAlbumRemoteDir(
                            settings.remoteBaseDir, album
                        )
                        var folderInput by remember(album, rule.remoteFolderOverride) {
                            mutableStateOf(rule.remoteFolderOverride ?: "")
                        }
                        Surface(
                            shape = ShapeLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(album, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Include in cloud backup", style = MaterialTheme.typography.bodySmall)
                                    Switch(
                                        checked = rule.syncEnabled,
                                        onCheckedChange = { enabled ->
                                            onUpsertRule(rule.copy(syncEnabled = enabled))
                                        }
                                    )
                                }
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Pin entire album offline", style = MaterialTheme.typography.bodySmall)
                                    Switch(
                                        checked = rule.isPinnedOffline,
                                        onCheckedChange = { pinned ->
                                            onUpsertRule(rule.copy(isPinnedOffline = pinned))
                                        }
                                    )
                                }
                                if (rule.syncEnabled) {
                                    OutlinedTextField(
                                        value = folderInput,
                                        onValueChange = {
                                            folderInput = it
                                            onUpsertRule(
                                                rule.copy(remoteFolderOverride = it.trim().takeIf { s -> s.isNotBlank() })
                                            )
                                        },
                                        label = { Text("Remote folder path") },
                                        placeholder = { Text(defaultRemoteDir) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Ascii,
                                            autoCorrectEnabled = false,
                                            capitalization = KeyboardCapitalization.None
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDoneAndSync) { Text("Done & Sync") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
internal fun CloudCardGroup(items: List<@Composable () -> Unit>) {
    PhotonConnectedCardGroup(modifier = Modifier.fillMaxWidth()) {
        items.forEachIndexed { idx, itemContent ->
            PhotonConnectedCardWrapper(
                index = idx,
                count = items.size
            ) {
                itemContent()
            }
        }
    }
}

@Composable
internal fun CloudSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp)
    )
}

@Composable
internal fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
internal fun CloudInfoHintButton(
    title: String,
    hint: String
) {
    var showDialog by remember { mutableStateOf(false) }
    IconButton(
        onClick = { showDialog = true },
        modifier = Modifier.size(28.dp)
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_info),
            contentDescription = "Info about $title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
    }
    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(title, style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) { Text("Got it") }
            }
        )
    }
}

@Composable
internal fun AdvancedSettingsHeaderCard(
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        onClick = onToggle,
        shape = ShapeLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_tune),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Advanced Settings",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (expanded) "Hide preview, cache, sync tuning & logs" else "Previews, cache limits, sync tuning & logs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = ImageVector.vectorResource(
                    if (expanded) R.drawable.ic_ms_keyboard_arrow_up else R.drawable.ic_ms_keyboard_arrow_down
                ),
                contentDescription = if (expanded) "Collapse advanced settings" else "Expand advanced settings",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
internal fun SwitchSettingRow(
    title: String,
    subtitle: String? = null,
    infoHint: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!infoHint.isNullOrBlank()) {
                    Spacer(Modifier.width(4.dp))
                    CloudInfoHintButton(title = title, hint = infoHint)
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun SliderSettingRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    infoHint: String? = null,
    onValueChangeFinished: (Float) -> Unit
) {
    var localValue by remember(value) { mutableStateOf(value) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!infoHint.isNullOrBlank()) {
                    Spacer(Modifier.width(4.dp))
                    CloudInfoHintButton(title = title, hint = infoHint)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = localValue,
            onValueChange = { localValue = it },
            onValueChangeFinished = { onValueChangeFinished(localValue) },
            valueRange = valueRange,
            steps = steps
        )
    }
}
