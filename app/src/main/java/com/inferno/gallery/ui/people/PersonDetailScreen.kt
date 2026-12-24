@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class
)

package com.inferno.gallery.ui.people

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.inferno.gallery.data.media.MediaOpResult
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.utils.ShareUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext


import androidx.compose.ui.res.stringResource

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.inferno.gallery.ui.GalleryViewModel
import com.inferno.gallery.ui.components.AlbumPickerSheet
import com.inferno.gallery.ui.components.ExpressiveFilledIconButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.inferno.gallery.R
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.theme.SpacingTokens
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PersonDetailScreen(
    personId: Long,
    onBack: () -> Unit,
    onMediaClick: (CoreMediaEntity) -> Unit,
    viewModel: PeopleViewModel = viewModel(),
    galleryViewModel: GalleryViewModel = viewModel(),
    onCreateCollage: ((List<String>) -> Unit)? = null,
    onCreateStitch: ((List<String>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val coroutineScope = rememberCoroutineScope()
    val person by viewModel.observePerson(personId).collectAsState(initial = null)
    val mediaList by viewModel.observeMediaForPerson(personId).collectAsState(initial = emptyList())
    val allPeople by viewModel.allPersons.collectAsState()
    val haptic = LocalHapticFeedback.current

    var selectedMediaIds by remember { mutableStateOf(setOf<Long>()) }
    val isSelectionMode = selectedMediaIds.isNotEmpty()
    val selectedMedia = remember(selectedMediaIds, mediaList) {
        mediaList.filter { it.id in selectedMediaIds }
    }

    val screenWidthDp = com.inferno.gallery.ui.utils.rememberScreenWidthDp()
    val savedGridCols by viewModel.personDetailGridCellsCount.collectAsState()
    var gridCols by rememberSaveable(savedGridCols) { mutableIntStateOf(savedGridCols) }
    LaunchedEffect(savedGridCols) {
        gridCols = savedGridCols
    }
    val effectiveGridCols = remember(gridCols, screenWidthDp) {
        com.inferno.gallery.ui.utils.ResponsiveLayoutHelper.adaptiveMediaGridColumns(gridCols, screenWidthDp)
    }
    val personDetailColumnBoost = effectiveGridCols - gridCols
    var isPinching by remember { mutableStateOf(false) }
    val livePinchScaleAnim = remember { Animatable(1f) }
    val pinchScaleScope = rememberCoroutineScope()

    var showMultiDeleteConfirmDialog by remember { mutableStateOf(false) }
    val confirmDeleteEnabled by viewModel.settingsRepository.confirmDeleteEnabledFlow.collectAsState(initial = true)
    var showCopySheet by remember { mutableStateOf(false) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var pendingVaultHideAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    pendingVaultHideAction?.let { action ->
        com.inferno.gallery.ui.vault.VaultPinVerifyDialog(
            vaultAuthManager = galleryViewModel.vaultAuthManager,
            onVerified = {
                pendingVaultHideAction = null
                action()
            },
            onDismiss = { pendingVaultHideAction = null }
        )
    }
    var createMenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    val trashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            selectedMediaIds = emptySet()
        }
    }

    val performTrash: () -> Unit = {
        val uris = selectedMedia.map { Uri.parse(it.uriString) }
        if (uris.isNotEmpty()) {
            coroutineScope.launch(Dispatchers.IO) {
                when (val result = galleryViewModel.mediaOps.trash(uris, trashed = true)) {
                    is MediaOpResult.Completed -> {
                        galleryViewModel.trashSelectedMedia(uris.map { it.toString() })
                        withContext(Dispatchers.Main) { selectedMediaIds = emptySet() }
                    }

                    is MediaOpResult.NeedsConsent -> {
                        val request = androidx.activity.result.IntentSenderRequest.Builder(result.intentSender).build()
                        withContext(Dispatchers.Main) { trashLauncher.launch(request) }
                    }

                    is MediaOpResult.NothingToDo -> {
                        withContext(Dispatchers.Main) { selectedMediaIds = emptySet() }
                    }

                    is MediaOpResult.Failed -> {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, resources.getString(R.string.toast_error_msg, result.message), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    BackHandler(enabled = isSelectionMode) {
        selectedMediaIds = emptySet()
    }

    var showMenu by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showMergePicker by remember { mutableStateOf(false) }
    var showFeaturePhotoPicker by remember { mutableStateOf(false) }
    var showMovePhotosPicker by remember { mutableStateOf(false) }
    var showRemovePhotosDialog by remember { mutableStateOf(false) }
    var showNotFaceClusterDialog by remember { mutableStateOf(false) }
    var mergeCandidate by remember { mutableStateOf<PersonEntity?>(null) }
    var collisionTarget by remember { mutableStateOf<PersonEntity?>(null) }
    var isMerging by remember { mutableStateOf(false) }

    if (showFeaturePhotoPicker && person != null) {
        FeaturePhotoPickerSheet(
            person = person!!,
            photos = mediaList,
            onDismissRequest = { showFeaturePhotoPicker = false },
            onPhotoSelected = { media ->
                viewModel.setMediaAsCover(personId, media.id)
                Toast.makeText(context, resources.getString(R.string.toast_feature_photo_updated), Toast.LENGTH_SHORT).show()
                showFeaturePhotoPicker = false
            }
        )
    }

    if (showNameDialog && person != null) {
        NamePersonDialog(
            initialName = person?.name,
            onDismissRequest = { showNameDialog = false },
            onConfirm = { newName ->
                coroutineScope.launch {
                    val collision = viewModel.checkNameCollision(personId, newName)
                    if (collision != null) {
                        collisionTarget = collision
                    } else {
                        viewModel.setPersonName(personId, newName)
                    }
                    showNameDialog = false
                }
            }
        )
    }

    if (isMerging) {
        Dialog(
            onDismissRequest = { /* prevent cancel while merging */ },
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
        ) {
            Surface(
                shape = ShapeLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.padding(SpacingTokens.L)
            ) {
                Row(
                    modifier = Modifier.padding(SpacingTokens.XL),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.L)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp
                    )
                    Text(
                        text = stringResource(R.string.people_merging_groups),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    val currentCollision = collisionTarget
    if (currentCollision != null) {
        val targetName = currentCollision.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed)
        SamePersonCollisionDialog(
            existingPersonName = targetName,
            onDismissRequest = { if (!isMerging) collisionTarget = null },
            onConfirmMerge = {
                isMerging = true
                viewModel.mergePersons(sourcePersonId = personId, targetPersonId = currentCollision.id) { success ->
                    isMerging = false
                    collisionTarget = null
                    if (success) {
                        Toast.makeText(context, resources.getString(R.string.toast_merged_into, targetName), Toast.LENGTH_SHORT).show()
                        onBack()
                    } else {
                        Toast.makeText(context, resources.getString(R.string.toast_merge_failed), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showMergePicker) {
        var similarityScores by remember(personId) { mutableStateOf<Map<Long, Float>>(emptyMap()) }
        LaunchedEffect(personId) {
            similarityScores = viewModel.getSimilarityScoresForPerson(personId)
        }
        MergePersonPickerSheet(
            people = allPeople,
            currentPersonId = personId,
            similarityScores = similarityScores,
            onDismissRequest = { showMergePicker = false },
            onSelectTargetPerson = { target ->
                showMergePicker = false
                mergeCandidate = target
            }
        )
    }

    val currentCandidate = mergeCandidate
    if (currentCandidate != null) {
        val sourceName = person?.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed)
        val targetName = currentCandidate.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed)
        MergePersonDialog(
            sourceName = sourceName,
            targetName = targetName,
            onDismissRequest = { if (!isMerging) mergeCandidate = null },
            onConfirm = {
                isMerging = true
                viewModel.mergePersons(sourcePersonId = personId, targetPersonId = currentCandidate.id) { success ->
                    isMerging = false
                    mergeCandidate = null
                    if (success) {
                        Toast.makeText(context, resources.getString(R.string.toast_merged_into, targetName), Toast.LENGTH_SHORT).show()
                        onBack()
                    } else {
                        Toast.makeText(context, resources.getString(R.string.toast_merge_failed), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showMovePhotosPicker) {
        MergePersonPickerSheet(
            people = allPeople,
            currentPersonId = personId,
            title = stringResource(R.string.people_move_photos_title),
            subtitle = stringResource(R.string.people_move_photos_desc, selectedMediaIds.size),
            onDismissRequest = { showMovePhotosPicker = false },
            onSelectTargetPerson = { target ->
                showMovePhotosPicker = false
                val count = selectedMediaIds.size
                val targetName = target.name?.takeIf { it.isNotBlank() } ?: resources.getString(R.string.people_unnamed)
                viewModel.moveMediaToPerson(
                    sourcePersonId = personId,
                    targetPersonId = target.id,
                    mediaIds = selectedMediaIds.toList()
                ) { success ->
                    if (success) {
                        val msg = if (count == 1) {
                            resources.getString(R.string.toast_moved_photos_to_person_one, targetName)
                        } else {
                            resources.getString(R.string.toast_moved_photos_to_person_many, count, targetName)
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        selectedMediaIds = emptySet()
                    } else {
                        Toast.makeText(context, resources.getString(R.string.toast_move_photos_failed), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onCreateNewPerson = { newName ->
                showMovePhotosPicker = false
                val count = selectedMediaIds.size
                viewModel.createPersonAndMoveMedia(
                    sourcePersonId = personId,
                    name = newName,
                    mediaIds = selectedMediaIds.toList()
                ) { success ->
                    if (success) {
                        val msg = if (count == 1) {
                            resources.getString(R.string.toast_moved_photos_to_person_one, newName)
                        } else {
                            resources.getString(R.string.toast_moved_photos_to_person_many, count, newName)
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        selectedMediaIds = emptySet()
                    } else {
                        Toast.makeText(context, resources.getString(R.string.toast_move_photos_failed), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showMultiDeleteConfirmDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showMultiDeleteConfirmDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = stringResource(R.string.dialog_move_to_trash_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, fontWeight = FontWeight.Medium)
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_multi_trash_msg, selectedMediaIds.size),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMultiDeleteConfirmDialog = false
                        performTrash()
                    },
                    shape = ShapeFull,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(
                        text = stringResource(R.string.dialog_move_to_trash_confirm),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMultiDeleteConfirmDialog = false },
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

    if (showRemovePhotosDialog && selectedMediaIds.isNotEmpty()) {
        val idsSnapshot = selectedMediaIds.toList()
        val count = idsSnapshot.size
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showRemovePhotosDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = stringResource(R.string.person_remove_photos_title, count),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Surface(
                        onClick = {
                            showRemovePhotosDialog = false
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.dismissMediaAsNotFaces(personId, idsSnapshot) { removed, stillExists ->
                                selectedMediaIds = emptySet()
                                if (removed > 0) {
                                    Toast.makeText(
                                        context,
                                        resources.getString(R.string.person_removed_not_a_face_toast, removed),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                if (!stillExists) {
                                    onBack()
                                }
                            }
                        },
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.person_remove_not_a_face_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.person_remove_not_a_face_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            showRemovePhotosDialog = false
                            viewModel.removeMediaFromPerson(personId, idsSnapshot)
                            val msg = if (count == 1) {
                                resources.getString(R.string.toast_removed_from_cluster_one)
                            } else {
                                resources.getString(R.string.toast_removed_from_cluster_many, count)
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            selectedMediaIds = emptySet()
                        },
                        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_remove),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.person_remove_wrong_person_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.person_remove_wrong_person_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showRemovePhotosDialog = false },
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

    if (showNotFaceClusterDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showNotFaceClusterDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = stringResource(R.string.people_not_a_face_confirm_title_one),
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
                        showNotFaceClusterDialog = false
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.dismissPersonsAsNotFaces(listOf(personId)) { removed ->
                            if (removed > 0) {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.people_removed_not_faces_toast_one),
                                    Toast.LENGTH_SHORT
                                ).show()
                                onBack()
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
                    onClick = { showNotFaceClusterDialog = false },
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

    if (showCopySheet && selectedMedia.isNotEmpty()) {
        val allAlbumsList by galleryViewModel.allAlbums.collectAsState()
        val uris = remember(selectedMedia) { selectedMedia.map { Uri.parse(it.uriString) } }
        AlbumPickerSheet(
            title = stringResource(R.string.sheet_copy_to_album),
            itemCount = uris.size,
            albums = allAlbumsList,
            showPrivateSpaceOption = false,
            onDismissRequest = { showCopySheet = false },
            onSelectAlbum = { bucket ->
                showCopySheet = false
                galleryViewModel.copyMedia(uris, bucket) {
                    selectedMediaIds = emptySet()
                }
            },
            onSelectTreeUri = { treeUri ->
                showCopySheet = false
                galleryViewModel.copyMediaToTreeUri(uris, treeUri) {
                    selectedMediaIds = emptySet()
                }
            }
        )
    }

    if (showMoveSheet && selectedMedia.isNotEmpty()) {
        val allAlbumsList by galleryViewModel.allAlbums.collectAsState()
        val uris = remember(selectedMedia) { selectedMedia.map { Uri.parse(it.uriString) } }
        AlbumPickerSheet(
            title = stringResource(R.string.sheet_move_to_album),
            itemCount = uris.size,
            albums = allAlbumsList,
            showPrivateSpaceOption = false,
            onDismissRequest = { showMoveSheet = false },
            onSelectAlbum = { bucket ->
                showMoveSheet = false
                galleryViewModel.moveMedia(uris, bucket) {
                    selectedMediaIds = emptySet()
                }
            },
            onSelectTreeUri = { treeUri ->
                showMoveSheet = false
                galleryViewModel.moveMediaToTreeUri(uris, treeUri) {
                    selectedMediaIds = emptySet()
                }
            },
            onSelectPrivateSpace = {
                showMoveSheet = false
                val activity = context as? androidx.fragment.app.FragmentActivity
                if (activity != null) {
                    galleryViewModel.vaultAuthManager.authenticateForHide(
                        activity = activity,
                        itemCount = uris.size,
                        onAuthenticated = {
                            galleryViewModel.hideMedia(uris, lockAfter = true)
                            selectedMediaIds = emptySet()
                        },
                        onRequirePinDialog = { pendingVaultHideAction = it }
                    )
                }
            }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    if (isSelectionMode) {
                        Text(
                            text = stringResource(R.string.selected_count, selectedMediaIds.size),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                navigationIcon = {
                    ExpressiveFilledIconButton(
                        onClick = {
                            if (isSelectionMode) {
                                selectedMediaIds = emptySet()
                            } else {
                                onBack()
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(
                                if (isSelectionMode) R.drawable.ic_ms_close else R.drawable.ic_ms_arrow_back
                            ),
                            contentDescription = stringResource(
                                if (isSelectionMode) R.string.cd_clear_selection else R.string.cd_back
                            ),
                            modifier = Modifier.size(IconSizeTokens.L)
                        )
                    }
                },
                actions = {
                    if (isSelectionMode) {
                        // Move to different cluster
                        IconButton(
                            onClick = { showMovePhotosPicker = true }
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_swap_horiz),
                                contentDescription = stringResource(R.string.people_cd_move_cluster),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(IconSizeTokens.L)
                            )
                        }

                        // Remove from cluster / Not a face
                        IconButton(
                            onClick = { showRemovePhotosDialog = true }
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_remove),
                                contentDescription = stringResource(R.string.people_cd_remove_cluster),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(IconSizeTokens.L)
                            )
                        }

                        // Select or Deselect All (quiet text action)
                        val allSelected = mediaList.isNotEmpty() && selectedMediaIds.size == mediaList.size
                        TextButton(
                            onClick = {
                                selectedMediaIds = if (allSelected) {
                                    emptySet()
                                } else {
                                    mediaList.map { it.id }.toSet()
                                }
                            },
                            shape = ShapeFull,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (allSelected) R.string.action_deselect_all else R.string.action_select_all
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1
                            )
                        }
                    } else {
                        person?.let { p ->
                            ExpressiveFilledIconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleFavorite(p)
                                },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = if (p.isFavorite) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(
                                        if (p.isFavorite) R.drawable.ic_ms_star_filled else R.drawable.ic_ms_star
                                    ),
                                    contentDescription = stringResource(
                                        if (p.isFavorite) R.string.people_cd_remove_favorite else R.string.people_cd_add_favorite
                                    ),
                                    modifier = Modifier.size(IconSizeTokens.L)
                                )
                            }

                            Box {
                                ExpressiveFilledIconButton(
                                    onClick = { showMenu = true },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_more_vert),
                                        contentDescription = stringResource(R.string.cd_more_options),
                                        modifier = Modifier.size(IconSizeTokens.L)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false },
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(
                                                    if (p.name.isNullOrBlank()) R.string.people_add_name else R.string.people_rename
                                                ),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_edit),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            showNameDialog = true
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.people_change_feature_photo),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_photo_camera),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            showFeaturePhotoPicker = true
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.people_merge_with_another),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_merge),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            showMergePicker = true
                                        }
                                    )

                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.people_hide_from_people),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_visibility_off),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            viewModel.hidePerson(personId)
                                            onBack()
                                        }
                                    )

                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                    )

                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.people_not_a_face),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            showNotFaceClusterDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .peopleGridPinchZoom(
                    gridCellsCount = effectiveGridCols,
                    onGridCountChange = { newCols ->
                        val clamped = (newCols - personDetailColumnBoost).coerceIn(2, 5)
                        gridCols = clamped
                        viewModel.updatePersonDetailGridCellsCount(clamped)
                    },
                    isSelectionMode = isSelectionMode,
                    haptic = haptic,
                    onPinchScaleChange = { scale ->
                        isPinching = true
                        pinchScaleScope.launch {
                            livePinchScaleAnim.snapTo(scale.coerceIn(0.75f, 1.30f))
                        }
                    },
                    onPinchEnd = {
                        pinchScaleScope.launch {
                            livePinchScaleAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.80f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                            isPinching = false
                        }
                    }
                )
        ) {
            val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            val visibleCellBounds = remember { mutableMapOf<String, androidx.compose.ui.geometry.Rect>() }
            val onCellBoundsChanged = remember {
                { key: String, rect: androidx.compose.ui.geometry.Rect ->
                    visibleCellBounds[key] = rect
                }
            }
            val onCellBoundsDisposed = remember {
                { key: String ->
                    visibleCellBounds.remove(key)
                    Unit
                }
            }
            DisposableEffect(Unit) {
                val resolver: (String) -> androidx.compose.ui.geometry.Rect? = { key -> visibleCellBounds[key] }
                com.inferno.gallery.ui.components.MediaTransitionRegistry.registerResolver(resolver)
                onDispose {
                    com.inferno.gallery.ui.components.MediaTransitionRegistry.unregisterResolver(resolver)
                }
            }
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(effectiveGridCols),
                contentPadding = PaddingValues(
                    start = 0.dp,
                    end = 0.dp,
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding() + SpacingTokens.XXL + (if (isSelectionMode) 72.dp else 0.dp)
                ),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = livePinchScaleAnim.value
                        scaleY = livePinchScaleAnim.value
                    }
            ) {
                // Compact Editorial Horizontal Hero Header
                item(span = { GridItemSpan(effectiveGridCols) }) {
                    val photoCountText = if (mediaList.size == 1) {
                        stringResource(R.string.photo_count_single, mediaList.size)
                    } else {
                        stringResource(R.string.photo_count_multiple, mediaList.size)
                    }
                    val folderSummary = remember(mediaList) {
                        mediaList.asSequence()
                            .map { it.bucketName }
                            .filter { it.isNotBlank() }
                            .distinct()
                            .take(2)
                            .joinToString(" & ")
                    }
                    val subtitleText = if (folderSummary.isNotBlank()) {
                        "$photoCountText · $folderSummary"
                    } else {
                        photoCountText
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .clickable { showFeaturePhotoPicker = true }
                        ) {
                            val coverFile = person?.coverCropPath?.let { File(it) }
                            if (coverFile != null && coverFile.exists()) {
                                AsyncImage(
                                    model = coverFile,
                                    contentDescription = person?.name ?: stringResource(R.string.person_fallback),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!person?.name.isNullOrBlank()) {
                                        Text(
                                            text = person?.name!!.take(1).uppercase(),
                                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(IconSizeTokens.XL)
                                        )
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!person?.name.isNullOrBlank()) {
                                Text(
                                    text = person!!.name!!,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { showNameDialog = true }
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showNameDialog = true }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.people_add_name),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_edit),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

            // Media Photos
            items(
                items = mediaList,
                key = { "person_media_${it.id}" }
            ) { media ->
                val isSelected = selectedMediaIds.contains(media.id)
                PersonMediaTile(
                    media = media,
                    isSelected = isSelected,
                    isSelectionMode = isSelectionMode,
                    onBoundsChanged = onCellBoundsChanged,
                    onBoundsDisposed = onCellBoundsDisposed,
                    onClick = { rect ->
                        if (isSelectionMode) {
                            selectedMediaIds = if (isSelected) selectedMediaIds - media.id else selectedMediaIds + media.id
                        } else {
                            if (rect != null && rect.width > 0f && rect.height > 0f) {
                                com.inferno.gallery.ui.components.MediaTransitionRegistry.setLaunchBounds(
                                    mediaKey = media.uriString,
                                    rect = rect,
                                    cornerRadiusDp = 0f
                                )
                            }
                            onMediaClick(media)
                        }
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        selectedMediaIds = if (isSelected) selectedMediaIds - media.id else selectedMediaIds + media.id
                    }
                )
            }
        }

        val todayLabel = stringResource(R.string.today)
        val yesterdayLabel = stringResource(R.string.yesterday)
        com.inferno.gallery.ui.components.ExpressiveScrollBar(
            gridState = gridState,
            totalItemsCount = mediaList.size + 1,
            labelProvider = { index ->
                val media = mediaList.getOrNull((index - 1).coerceAtLeast(0))
                media?.let {
                    when (val raw = com.inferno.gallery.ui.GalleryViewModel.formatGroupHeader(it.dateAdded)) {
                        "Today" -> todayLabel
                        "Yesterday" -> yesterdayLabel
                        else -> raw
                    }
                }
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding() + (if (isSelectionMode) 72.dp else 0.dp)
                )
        )

        AnimatedVisibility(
            visible = isPinching,
            enter = fadeIn(MotionTokens.fastEffectsSpec()) + scaleIn(MotionTokens.bouncySpring()),
            exit = fadeOut(MotionTokens.fastEffectsSpec()) + scaleOut(MotionTokens.fastEffectsSpec()),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 64.dp)
        ) {
            Surface(
                shape = ShapeFull,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                tonalElevation = 6.dp,
                shadowElevation = 8.dp
            ) {
                Text(
                    text = stringResource(R.string.columns_count, gridCols),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
    }

    // Floating Selection Tools Dock
    AnimatedVisibility(
        visible = isSelectionMode,
        enter = slideInVertically(MotionTokens.gentleSpring()) { it } + fadeIn(MotionTokens.gentleSpring()),
        exit = slideOutVertically(MotionTokens.gentleSpring()) { it } + fadeOut(MotionTokens.gentleSpring()),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp)
    ) {
        val isCreateEnabled = selectedMediaIds.size in 1..8
        val isStitchEnabled = selectedMediaIds.size in 2..10

        com.inferno.gallery.ui.components.LayeredToolPill(
            shadowElevation = 3.dp,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .widthIn(max = 380.dp)
        ) {
            // Share
            com.inferno.gallery.ui.components.LayeredToolTile(
                icon = ImageVector.vectorResource(R.drawable.ic_ms_share),
                contentDescription = stringResource(R.string.action_share),
                onClick = {
                    if (selectedMedia.isNotEmpty()) {
                        coroutineScope.launch {
                            val strip = viewModel.settingsRepository.stripMetadataOnShareFlow.first()
                            val uris = selectedMedia.map { Uri.parse(it.uriString) }
                            ShareUtils.shareMedia(context, uris, strip)
                        }
                    }
                },
                tileShape = com.inferno.gallery.ui.components.LayeredToolPillDefaults.segmentShape(0, 6),
                modifier = Modifier.weight(1f)
            )

            // Copy
            com.inferno.gallery.ui.components.LayeredToolTile(
                icon = ImageVector.vectorResource(R.drawable.ic_ms_content_copy),
                contentDescription = stringResource(R.string.action_copy),
                onClick = { showCopySheet = true },
                tileShape = com.inferno.gallery.ui.components.LayeredToolPillDefaults.segmentShape(1, 6),
                modifier = Modifier.weight(1f)
            )

            // Move
            com.inferno.gallery.ui.components.LayeredToolTile(
                icon = ImageVector.vectorResource(R.drawable.ic_ms_drive_file_move),
                contentDescription = stringResource(R.string.action_move),
                onClick = { showMoveSheet = true },
                tileShape = com.inferno.gallery.ui.components.LayeredToolPillDefaults.segmentShape(2, 6),
                modifier = Modifier.weight(1f)
            )

            // Create (Collage/Stitch)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                com.inferno.gallery.ui.components.LayeredToolTile(
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_add),
                    contentDescription = stringResource(R.string.action_create),
                    onClick = { createMenuExpanded = true },
                    tileShape = com.inferno.gallery.ui.components.LayeredToolPillDefaults.segmentShape(3, 6),
                    modifier = Modifier.fillMaxSize()
                )
                DropdownMenu(
                    expanded = createMenuExpanded,
                    onDismissRequest = { createMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_collage)) },
                        leadingIcon = {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_grid_view),
                                contentDescription = null
                            )
                        },
                        onClick = {
                            createMenuExpanded = false
                            if (isCreateEnabled) {
                                val uris = selectedMedia.map { it.uriString }
                                onCreateCollage?.invoke(uris)
                            } else {
                                Toast.makeText(context, resources.getString(R.string.toast_collage_max_8), Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_stitch)) },
                        leadingIcon = {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_sort),
                                contentDescription = null
                            )
                        },
                        onClick = {
                            createMenuExpanded = false
                            if (isStitchEnabled) {
                                val uris = selectedMedia.map { it.uriString }
                                onCreateStitch?.invoke(uris)
                            } else {
                                Toast.makeText(context, resources.getString(R.string.toast_stitch_range_2_10), Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }

            // Delete
            com.inferno.gallery.ui.components.LayeredToolTile(
                icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                contentDescription = stringResource(R.string.action_delete),
                tint = com.inferno.gallery.ui.theme.LocalHarmonizedColors.current.error,
                onClick = {
                    if (confirmDeleteEnabled) {
                        showMultiDeleteConfirmDialog = true
                    } else {
                        performTrash()
                    }
                },
                tileShape = com.inferno.gallery.ui.components.LayeredToolPillDefaults.segmentShape(4, 6),
                modifier = Modifier.weight(1f)
            )

            // More options
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                com.inferno.gallery.ui.components.LayeredToolTile(
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_more_vert),
                    contentDescription = stringResource(R.string.cd_more),
                    onClick = { moreMenuExpanded = true },
                    tileShape = com.inferno.gallery.ui.components.LayeredToolPillDefaults.segmentShape(5, 6),
                    modifier = Modifier.fillMaxSize()
                )
                DropdownMenu(
                        expanded = moreMenuExpanded,
                        onDismissRequest = { moreMenuExpanded = false }
                    ) {
                        // Private Space
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_hide)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_visibility_off),
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                moreMenuExpanded = false
                                val urisSnapshot = selectedMedia.map { Uri.parse(it.uriString) }
                                val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                                    .filterIsInstance<androidx.fragment.app.FragmentActivity>()
                                    .firstOrNull()
                                if (activity != null && urisSnapshot.isNotEmpty()) {
                                    galleryViewModel.vaultAuthManager.authenticateForHide(
                                        activity = activity,
                                        itemCount = urisSnapshot.size,
                                        onAuthenticated = {
                                            galleryViewModel.hideMedia(urisSnapshot, lockAfter = true)
                                            selectedMediaIds = emptySet()
                                        },
                                        onRequirePinDialog = { pendingVaultHideAction = it }
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersonMediaTile(
    media: CoreMediaEntity,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onBoundsChanged: (String, androidx.compose.ui.geometry.Rect) -> Unit,
    onBoundsDisposed: (String) -> Unit,
    onClick: (androidx.compose.ui.geometry.Rect?) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tileRect by remember(media.uriString) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    DisposableEffect(media.uriString) {
        onDispose {
            onBoundsDisposed(media.uriString)
        }
    }

    Surface(
        shape = RectangleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .aspectRatio(1f)
            .onGloballyPositioned { coords ->
                val rect = coords.boundsInWindow()
                if (rect.width > 0f && rect.height > 0f) {
                    tileRect = rect
                    onBoundsChanged(media.uriString, rect)
                }
            }
            .combinedClickable(
                onClick = { onClick(tileRect) },
                onLongClick = onLongClick
            )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = Uri.parse(media.uriString),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.30f))
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                        contentDescription = stringResource(R.string.cd_selected),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            } else if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.30f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.80f), CircleShape)
                )
            }

            if (media.isVideo) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(ShapeFull)
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_play_arrow),
                        contentDescription = stringResource(R.string.cd_video),
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
