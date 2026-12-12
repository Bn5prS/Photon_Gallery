package com.inferno.gallery.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.AlbumLayoutMode
import com.inferno.gallery.data.AlbumMediaFilter
import com.inferno.gallery.data.MediaUriUtils
import com.inferno.gallery.ui.components.AlbumFilterBottomSheet
import com.inferno.gallery.ui.components.DisplayAndSortBottomSheet
import com.inferno.gallery.ui.components.PhotonDialog
import com.inferno.gallery.ui.components.RenameAlbumDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MainAppDialogs(
    showDisplaySortSheet: Boolean,
    onDismissDisplaySort: () -> Unit,
    currentRoute: String,
    viewMode: ViewMode,
    timelineGroupBy: TimelineGroupBy,
    albumLayoutMode: AlbumLayoutMode,
    sortOrder: SortOrder,
    albumSortOrder: SortOrder,
    viewModel: GalleryViewModel,
    showRenameAlbumDialog: Boolean,
    albumNameArg: String?,
    onDismissRename: () -> Unit,
    navController: androidx.navigation.NavHostController,
    showEmptyTrashConfirmDialog: Boolean,
    trashCount: Int,
    onDismissEmptyTrash: () -> Unit,
    coroutineScope: kotlinx.coroutines.CoroutineScope,
    onPendingTrashUris: (List<String>) -> Unit,
    permanentDeleteLauncher: androidx.activity.result.ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>,
    showFilterAlbumSheet: Boolean,
    onDismissFilter: () -> Unit,
    albumMediaFilter: AlbumMediaFilter
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    if (showDisplaySortSheet) {
        DisplayAndSortBottomSheet(
            isAlbumsScreen = (currentRoute == "albums" || currentRoute == "all_albums" || currentRoute == "pinned_albums"),
            viewMode = viewMode,
            onViewModeChange = { viewModel.setViewMode(it) },
            groupBy = timelineGroupBy,
            onGroupByChange = { viewModel.setTimelineGroupBy(it) },
            albumLayoutMode = albumLayoutMode,
            onAlbumLayoutModeChange = { viewModel.setAlbumLayoutMode(it) },
            sortOrder = sortOrder,
            onSortOrderChange = { viewModel.setSortOrder(it) },
            albumSortOrder = albumSortOrder,
            onAlbumSortOrderChange = { viewModel.setAlbumSortOrder(it) },
            onDismissRequest = { onDismissDisplaySort() }
        )
    }

    if (showRenameAlbumDialog && albumNameArg != null) {
        RenameAlbumDialog(
            currentName = albumNameArg,
            onDismissRequest = { onDismissRename() },
            onConfirm = { newName ->
                viewModel.renameAlbum(albumNameArg, newName) { success, finalName ->
                    if (success && finalName != null) {
                        val encoded = android.net.Uri.encode(finalName)
                        navController.popBackStack()
                        navController.navigate("album/$encoded")
                    }
                }
            }
        )
    }

    if (showEmptyTrashConfirmDialog) {
        PhotonDialog(
            onDismissRequest = { onDismissEmptyTrash() },
            title = stringResource(R.string.dialog_empty_trash_title),
            subtitle = stringResource(R.string.dialog_empty_trash_msg, trashCount),
            icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
            confirmText = stringResource(R.string.action_empty_trash),
            isDanger = true,
            onConfirm = {
                onDismissEmptyTrash()
                coroutineScope.launch(Dispatchers.IO) {
                    val rawTrashUris = viewModel.getAllTrashUris()
                    if (rawTrashUris.isEmpty()) return@launch
                    val parsedUris = rawTrashUris.map { Uri.parse(it) }
                    try {
                        val partition = MediaUriUtils.partitionUrisForAction(context, parsedUris)
                        val dbCleanup = LinkedHashSet<String>()
                        for (ghost in partition.ghostUris) {
                            dbCleanup.add(ghost.toString())
                            dbCleanup.add(MediaUriUtils.normalizeUriString(ghost.toString()))
                        }
                        if (partition.directFileEntries.isNotEmpty()) {
                            dbCleanup.addAll(MediaUriUtils.deleteDirectEntries(context, partition.directFileEntries))
                            for (entry in partition.directFileEntries) {
                                dbCleanup.add(entry.originalUri.toString())
                                dbCleanup.add(MediaUriUtils.normalizeUriString(entry.originalUri.toString()))
                            }
                        }
                        if (dbCleanup.isNotEmpty()) {
                            viewModel.deleteSelectedMediaFromDb(dbCleanup.toList())
                        }

                        val validUris = partition.mediaStoreRequestUris
                        if (validUris.isEmpty()) {
                            val cleanedCount = partition.ghostUris.size + partition.directFileEntries.size
                            withContext(Dispatchers.Main) {
                                viewModel.clearSelection()
                                android.widget.Toast.makeText(
                                    context,
                                    resources.getString(R.string.toast_cleaned_expired, cleanedCount),
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                            return@launch
                        }

                        onPendingTrashUris(partition.requestDbUriStrings.ifEmpty { validUris.map { it.toString() } })
                        val deleteIntent = android.provider.MediaStore.createDeleteRequest(
                            context.contentResolver,
                            validUris
                        )
                        val request = IntentSenderRequest.Builder(deleteIntent.intentSender).build()
                        withContext(Dispatchers.Main) {
                            permanentDeleteLauncher.launch(request)
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            if (e is IllegalArgumentException && e.message?.contains("Invalid Uri") == true) {
                                viewModel.deleteSelectedMediaFromDb(rawTrashUris)
                                viewModel.clearSelection()
                                android.widget.Toast.makeText(context, resources.getString(R.string.toast_cleaned_invalid), android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                android.widget.Toast.makeText(context, resources.getString(R.string.toast_unable_delete, e.message ?: ""), android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            },
            dismissText = stringResource(R.string.action_cancel)
        )
    }

    if (showFilterAlbumSheet) {
        AlbumFilterBottomSheet(
            selectedFilter = albumMediaFilter,
            onFilterSelected = { filter ->
                viewModel.setAlbumMediaFilter(filter)
            },
            onDismissRequest = { onDismissFilter() }
        )
    }
}
