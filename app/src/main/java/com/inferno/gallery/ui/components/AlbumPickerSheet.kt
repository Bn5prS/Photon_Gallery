package com.inferno.gallery.ui.components

import androidx.compose.ui.res.stringResource

import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.inferno.gallery.R
import com.inferno.gallery.ui.AlbumBucket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

import com.inferno.gallery.ui.theme.ShapeEdgeTop
import com.inferno.gallery.ui.theme.ShapeMedium

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumPickerSheet(
    title: String,
    itemCount: Int,
    albums: List<AlbumBucket>,
    showPrivateSpaceOption: Boolean = false,
    confirmPathButtonText: String,
    onDismissRequest: () -> Unit,
    onSelectAlbum: (String) -> Unit,
    onSelectPath: (String) -> Unit,
    onSelectPrivateSpace: (() -> Unit)? = null
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        shape = ShapeEdgeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        var isBrowsingStorage by remember { mutableStateOf(false) }

        if (!isBrowsingStorage) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                val pickerItemText = if (itemCount == 1) {
                    stringResource(R.string.media_count_single, 1)
                } else {
                    stringResource(R.string.media_count_multiple, itemCount)
                }
                val pickerAlbumText = if (albums.size == 1) {
                    stringResource(R.string.album_count_one)
                } else {
                    stringResource(R.string.album_count_many, albums.size)
                }
                Text(
                    text = stringResource(R.string.album_picker_subtitle, pickerItemText, pickerAlbumText),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // Tonal button at the top to browse system storage tree
                ExpressiveButton(
                    onClick = { isBrowsingStorage = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    shape = ShapeMedium
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.album_picker_browse_other),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.heightIn(max = 400.dp)
                ) {
                    if (showPrivateSpaceOption && onSelectPrivateSpace != null) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectPrivateSpace() }
                                    .padding(vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.tertiaryContainer,
                                            shape = ShapeMedium
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_shield),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.album_vault),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                                    )
                                    Text(
                                        text = stringResource(R.string.vault_picker_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_visibility_off),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            )
                        }
                    }

                    items(albums.size) { index ->
                        val album = albums[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (album.directoryPath.isNotEmpty()) {
                                        onSelectPath(album.directoryPath)
                                    } else {
                                        onSelectAlbum(album.bucketName)
                                    }
                                }
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            AsyncImage(
                                model = album.coverUri,
                                contentDescription = album.bucketName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(ShapeMedium)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = album.bucketName,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                                )
                                val countLabel = if (album.itemCount == 1) {
                                    stringResource(R.string.media_count_single, 1)
                                } else {
                                    stringResource(R.string.media_count_multiple, album.itemCount)
                                }
                                val subtitleText = if (!album.parentLabel.isNullOrBlank()) {
                                    "${album.parentLabel} • $countLabel"
                                } else {
                                    countLabel
                                }
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (index < albums.size - 1) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                modifier = Modifier.padding(start = 56.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // Directory Tree Selector UI
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp)
            ) {
                val storageRoot = remember { Environment.getExternalStorageDirectory() }
                var currentBrowsingDirectory by remember { mutableStateOf(storageRoot) }
                var subdirectories by remember { mutableStateOf<List<File>>(emptyList()) }
                var showCreateFolderDialog by remember { mutableStateOf(false) }
                var newFolderName by remember { mutableStateOf("") }
                var refreshTrigger by remember { mutableStateOf(0) }

                LaunchedEffect(currentBrowsingDirectory, refreshTrigger) {
                    withContext(Dispatchers.IO) {
                        subdirectories = currentBrowsingDirectory.listFiles()
                            ?.filter { it.isDirectory && !it.name.startsWith(".") }
                            ?.sortedBy { it.name.lowercase() }
                            ?: emptyList()
                    }
                }

                if (showCreateFolderDialog) {
                    PhotonDialog(
                        onDismissRequest = {
                            showCreateFolderDialog = false
                            newFolderName = ""
                        },
                        title = stringResource(R.string.dialog_create_folder_title),
                        subtitle = currentBrowsingDirectory.name,
                        icon = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(R.drawable.ic_ms_create_new_folder),
                        confirmText = stringResource(R.string.action_create),
                        isConfirmEnabled = newFolderName.isNotBlank(),
                        onConfirm = {
                            if (newFolderName.isNotBlank()) {
                                val newDir = File(currentBrowsingDirectory, newFolderName.trim())
                                if (!newDir.exists()) {
                                    newDir.mkdirs()
                                    refreshTrigger++
                                }
                                showCreateFolderDialog = false
                                newFolderName = ""
                            }
                        },
                        dismissText = stringResource(R.string.action_cancel),
                        content = {
                            OutlinedTextField(
                                value = newFolderName,
                                onValueChange = { newFolderName = it },
                                label = { Text(stringResource(R.string.dialog_folder_name_label)) },
                                singleLine = true,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            val parent = currentBrowsingDirectory.parentFile
                            if (parent != null && parent.absolutePath.startsWith(storageRoot.absolutePath)) {
                                currentBrowsingDirectory = parent
                            } else {
                                isBrowsingStorage = false
                            }
                        }
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_arrow_back),
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                    Text(
                        text = stringResource(R.string.browse_storage_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                    FilledTonalIconButton(
                        onClick = { showCreateFolderDialog = true }
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_create_new_folder),
                            contentDescription = stringResource(R.string.dialog_create_folder_title)
                        )
                    }
                }

                val internalStorageLabel = stringResource(R.string.internal_storage)
                val displayPath = remember(currentBrowsingDirectory, internalStorageLabel) {
                    val relative = currentBrowsingDirectory.absolutePath
                        .removePrefix(storageRoot.absolutePath)
                        .removePrefix("/")
                    if (relative.isEmpty()) internalStorageLabel else "$internalStorageLabel > " + relative.replace("/", " > ")
                }
                Text(
                    text = displayPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 12.dp, top = 4.dp)
                )

                LazyColumn(
                    modifier = Modifier
                        .heightIn(max = 300.dp)
                        .fillMaxWidth()
                ) {
                    if (subdirectories.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.no_subfolders_found),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(subdirectories.size) { index ->
                            val folder = subdirectories[index]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        currentBrowsingDirectory = folder
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (index < subdirectories.size - 1) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                                    modifier = Modifier.padding(start = 40.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { isBrowsingStorage = false },
                        modifier = Modifier.weight(1f),
                        shape = ShapeMedium
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    ExpressiveButton(
                        onClick = {
                            onSelectPath(currentBrowsingDirectory.absolutePath)
                        },
                        modifier = Modifier.weight(1f),
                        shape = ShapeMedium
                    ) {
                        Text(confirmPathButtonText)
                    }
                }
            }
        }
    }
}
