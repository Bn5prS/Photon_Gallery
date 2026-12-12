package com.inferno.gallery.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.navigation.NavHostController
import com.inferno.gallery.R
import com.inferno.gallery.data.AlbumLayoutMode
import com.inferno.gallery.data.AlbumMediaFilter
import com.inferno.gallery.data.media.MediaOpResult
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
    navController: NavHostController,
    showEmptyTrashConfirmDialog: Boolean,
    trashCount: Int,
    onDismissEmptyTrash: () -> Unit,
    coroutineScope: CoroutineScope,
    onPendingTrashUris: (List<String>) -> Unit,
    permanentDeleteLauncher: ActivityResultLauncher<IntentSenderRequest>,
    showFilterAlbumSheet: Boolean,
    onDismissFilter: () -> Unit,
    albumMediaFilter: AlbumMediaFilter
) {
    val context = LocalContext.current
    val resources = LocalResources.current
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
                    val result = viewModel.mediaOps.deletePermanently(parsedUris)
                    withContext(Dispatchers.Main) {
                        when (result) {
                            is MediaOpResult.Completed -> {
                                if (result.dbCleanupUris.isNotEmpty()) {
                                    viewModel.deleteSelectedMediaFromDb(result.dbCleanupUris)
                                }
                                viewModel.deleteSelectedMediaFromDb(
                                    result.affectedUris.map { it.toString() }.ifEmpty { rawTrashUris }
                                )
                                viewModel.clearSelection()
                            }

                            is MediaOpResult.NeedsConsent -> {
                                if (result.dbCleanupUris.isNotEmpty()) {
                                    viewModel.deleteSelectedMediaFromDb(result.dbCleanupUris)
                                }
                                onPendingTrashUris(result.pendingDbUris)
                                permanentDeleteLauncher.launch(IntentSenderRequest.Builder(result.intentSender).build())
                            }

                            is MediaOpResult.NothingToDo -> {
                                if (result.dbCleanupUris.isNotEmpty()) {
                                    viewModel.deleteSelectedMediaFromDb(result.dbCleanupUris)
                                }
                                viewModel.clearSelection()
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.toast_cleaned_expired, result.dbCleanupUris.size),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            is MediaOpResult.Failed -> {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.toast_unable_delete, result.message),
                                    Toast.LENGTH_SHORT
                                ).show()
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
