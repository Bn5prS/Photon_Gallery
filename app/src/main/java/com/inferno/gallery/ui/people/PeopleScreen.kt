@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class
)

package com.inferno.gallery.ui.people

import androidx.compose.ui.res.stringResource

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.inferno.gallery.R
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.ui.components.ExpressiveFilledIconButton
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.theme.WavyProgressTokens
import com.inferno.gallery.ui.utils.pressScale

import java.io.File
import kotlinx.coroutines.launch

@Composable
fun PeopleScreen(
    onBack: () -> Unit,
    onPersonClick: (Long) -> Unit,
    onStartScan: () -> Unit,
    onNavigateToSettings: (() -> Unit)? = null,
    viewModel: PeopleViewModel = run {
        val context = androidx.compose.ui.platform.LocalContext.current
        var cur = context
        while (cur is android.content.ContextWrapper) {
            if (cur is androidx.lifecycle.ViewModelStoreOwner) break
            cur = cur.baseContext
        }
        androidx.lifecycle.viewmodel.compose.viewModel(
            viewModelStoreOwner = cur as androidx.lifecycle.ViewModelStoreOwner
        )
    },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val requestNotificationPermission =
        com.inferno.gallery.ui.components.rememberNotificationPermissionRequest()
    val resources = androidx.compose.ui.platform.LocalResources.current
    val promotedPeople by viewModel.promotedPersons.collectAsState()
    val allPeople by viewModel.allPersons.collectAsState()
    val isInitialLoading by viewModel.isInitialLoading.collectAsState()
    val pendingSuggestions by viewModel.pendingMergeSuggestions.collectAsState()
    val faceProgressState by viewModel.faceProgress.collectAsState()
    val faceIndexWorkInfo by viewModel.faceIndexWorkInfo.collectAsState()
    val unindexedFacesCount by viewModel.unindexedFacesCount.collectAsState()
    val totalPhotosCount by viewModel.totalPhotosCount.collectAsState()

    val isWorkRunning = faceIndexWorkInfo?.state == androidx.work.WorkInfo.State.RUNNING
    val isWorkQueued = faceIndexWorkInfo?.state == androidx.work.WorkInfo.State.ENQUEUED
    val isWorkTerminal = faceIndexWorkInfo?.state == androidx.work.WorkInfo.State.FAILED ||
            faceIndexWorkInfo?.state == androidx.work.WorkInfo.State.CANCELLED ||
            faceIndexWorkInfo?.state == androidx.work.WorkInfo.State.SUCCEEDED
    val isScanningActive = isWorkRunning || (faceProgressState.isIndexing && !isWorkTerminal)
    val isScanQueued = !isScanningActive && isWorkQueued
    val isScanning = isScanningActive || isScanQueued

    val scanTotal = if (isScanningActive && faceProgressState.total > 0) {
        faceProgressState.total
    } else {
        totalPhotosCount
    }
    val scanProcessed = if (isScanningActive && faceProgressState.total > 0) {
        faceProgressState.progress.coerceAtMost(scanTotal)
    } else {
        (totalPhotosCount - unindexedFacesCount).coerceAtLeast(0)
    }
    val scanPending = if (isScanningActive) {
        (scanTotal - scanProcessed).coerceAtLeast(0)
    } else {
        unindexedFacesCount.coerceAtLeast(0)
    }
    val scanProgressFloat = if (scanTotal > 0) (scanProcessed.toFloat() / scanTotal.toFloat()).coerceIn(0f, 1f) else 0f

    val isModelDownloaded by viewModel.isFaceModelDownloaded.collectAsState()
    val faceModelDownloadWorkInfo by viewModel.faceModelDownloadWorkInfo.collectAsState()
    val isDownloadingModel = faceModelDownloadWorkInfo?.state == androidx.work.WorkInfo.State.RUNNING ||
            faceModelDownloadWorkInfo?.state == androidx.work.WorkInfo.State.ENQUEUED
    val modelDownloadProgress = faceModelDownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0
    var wasDownloading by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(isDownloadingModel, isModelDownloaded) {
        if (isDownloadingModel) {
            wasDownloading = true
        } else if (wasDownloading && isModelDownloaded) {
            wasDownloading = false
            onStartScan()
        }
    }

    var minPhotosThreshold by rememberSaveable { mutableIntStateOf(1) }
    var showFilterSheet by remember { mutableStateOf(false) }
    val isFindingMoreMatches by viewModel.isFindingMoreMatches.collectAsState()

    val displayPeople = remember(allPeople, minPhotosThreshold) {
        allPeople.filter { person ->
            person.faceCount > 0 && (
                minPhotosThreshold <= 1 ||
                person.faceCount >= minPhotosThreshold ||
                !person.name.isNullOrBlank() ||
                person.isFavorite
            )
        }
    }

    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedIds by viewModel.selectedPersonIds.collectAsState()
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    val ignoredFacesCount by viewModel.ignoredFacesCount.collectAsState()
    val allPersonsIncludingHidden by viewModel.allPersonsIncludingHidden.collectAsState()
    val haptic = LocalHapticFeedback.current
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

    var mergeDialogPair by remember { mutableStateOf<Pair<PersonEntity, PersonEntity>?>(null) }
    var batchMergeList by remember { mutableStateOf<List<PersonEntity>?>(null) }
    var namingPerson by remember { mutableStateOf<PersonEntity?>(null) }
    var collisionPair by remember { mutableStateOf<Pair<PersonEntity, PersonEntity>?>(null) }
    var showHideShowSheet by remember { mutableStateOf(false) }
    var showNotFaceConfirmDialog by remember { mutableStateOf(false) }
    var showResetIgnoredDialog by remember { mutableStateOf(false) }
    val isMergeCardDismissedByUser by viewModel.isMergeCardDismissed.collectAsState()
    val screenWidthDp = com.inferno.gallery.ui.utils.rememberScreenWidthDp()
    val savedGridCols by viewModel.peopleGridCellsCount.collectAsState()
    var gridCols by rememberSaveable(savedGridCols) { mutableIntStateOf(savedGridCols) }
    LaunchedEffect(savedGridCols) {
        gridCols = savedGridCols
    }
    val effectiveGridCols = remember(gridCols, screenWidthDp) {
        com.inferno.gallery.ui.utils.ResponsiveLayoutHelper.adaptivePeopleGridColumns(gridCols, screenWidthDp)
    }
    val peopleColumnBoost = effectiveGridCols - gridCols
    var isPinching by remember { mutableStateOf(false) }
    val livePinchScaleAnim = remember { Animatable(1f) }
    val pinchScaleScope = rememberCoroutineScope()

    androidx.activity.compose.BackHandler(enabled = isSelectionMode) {
        viewModel.clearSelection()
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.updateSearchQuery("")
            viewModel.clearSelection()
        }
    }

    if (namingPerson != null) {
        val target = namingPerson!!
        NamePersonDialog(
            initialName = target.name,
            onDismissRequest = { namingPerson = null },
            onConfirm = { newName ->
                coroutineScope.launch {
                    val collision = viewModel.checkNameCollision(target.id, newName)
                    if (collision != null) {
                        collisionPair = Pair(target, collision)
                    } else {
                        viewModel.setPersonName(target.id, newName)
                    }
                    namingPerson = null
                }
            }
        )
    }

    if (collisionPair != null) {
        val (source, target) = collisionPair!!
        val targetName = target.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed)
        SamePersonCollisionDialog(
            existingPersonName = targetName,
            onDismissRequest = { collisionPair = null },
            onConfirmMerge = {
                viewModel.mergePersons(sourcePersonId = source.id, targetPersonId = target.id) { success ->
                    if (success) {
                        Toast.makeText(context, resources.getString(R.string.toast_merged_into, targetName), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, resources.getString(R.string.toast_merge_failed), Toast.LENGTH_SHORT).show()
                    }
                }
                collisionPair = null
            }
        )
    }

    if (mergeDialogPair != null) {
        val (p1, p2) = mergeDialogPair!!
        val (target, source) = if (!p1.name.isNullOrBlank() || p1.faceCount >= p2.faceCount) {
            Pair(p1, p2)
        } else {
            Pair(p2, p1)
        }
        val sourceName = source.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed)
        val targetName = target.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed)
        MergePersonDialog(
            sourceName = sourceName,
            targetName = targetName,
            onDismissRequest = { mergeDialogPair = null },
            onConfirm = {
                viewModel.mergePersons(sourcePersonId = source.id, targetPersonId = target.id) { success ->
                    if (success) {
                        Toast.makeText(context, resources.getString(R.string.toast_merged_into, targetName), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, resources.getString(R.string.toast_merge_failed), Toast.LENGTH_SHORT).show()
                    }
                }
                mergeDialogPair = null
            }
        )
    }

    if (batchMergeList != null) {
        val list = batchMergeList!!
        val target = list.firstOrNull { !it.name.isNullOrBlank() }
            ?: list.maxByOrNull { it.faceCount }
            ?: list[0]
        val sources = list.filter { it.id != target.id }
        val targetName = target.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed)

        BatchMergePersonDialog(
            selectedCount = list.size,
            targetName = targetName,
            onDismissRequest = { batchMergeList = null },
            onConfirm = {
                viewModel.mergeMultiplePersons(sourcePersonIds = sources.map { it.id }, targetPersonId = target.id) { success ->
                    if (success) {
                        Toast.makeText(context, resources.getString(R.string.toast_merged_into, targetName), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, resources.getString(R.string.toast_merge_failed), Toast.LENGTH_SHORT).show()
                    }
                }
                batchMergeList = null
            }
        )
    }

    if (showFilterSheet) {
        FilterCountSheet(
            currentThreshold = minPhotosThreshold,
            allPeople = allPeople,
            onDismissRequest = { showFilterSheet = false },
            onApplyThreshold = { newThreshold ->
                minPhotosThreshold = newThreshold
            }
        )
    }

    if (showHideShowSheet) {
        HideShowFacesSheet(
            people = allPersonsIncludingHidden,
            onDismissRequest = { showHideShowSheet = false },
            onToggleVisibility = { personId, isHidden ->
                if (isHidden) viewModel.unhidePerson(personId)
                else viewModel.hidePerson(personId)
            }
        )
    }

    if (showNotFaceConfirmDialog && selectedIds.isNotEmpty()) {
        val idsSnapshot = selectedIds.toList()
        val count = idsSnapshot.size
        AlertDialog(
            onDismissRequest = { showNotFaceConfirmDialog = false },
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
                        showNotFaceConfirmDialog = false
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
                    onClick = { showNotFaceConfirmDialog = false },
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

    if (showResetIgnoredDialog && ignoredFacesCount > 0) {
        val currentIgnoredCount = ignoredFacesCount
        AlertDialog(
            onDismissRequest = { showResetIgnoredDialog = false },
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
                        showResetIgnoredDialog = false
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
                    onClick = { showResetIgnoredDialog = false },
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

    Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = when {
                                isSelectionMode && selectedIds.isEmpty() -> stringResource(R.string.people_select_title)
                                isSelectionMode -> stringResource(R.string.selected_count, selectedIds.size)
                                else -> stringResource(R.string.people_title)
                            },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!isSelectionMode && displayPeople.isNotEmpty()) {
                            Text(
                                text = if (displayPeople.size == 1) {
                                    stringResource(R.string.people_count_one)
                                } else {
                                    stringResource(R.string.people_count_many, displayPeople.size)
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                navigationIcon = {
                    ExpressiveFilledIconButton(
                        onClick = {
                            if (isSelectionMode) {
                                viewModel.clearSelection()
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
                        if (displayPeople.isNotEmpty()) {
                            val allSelected = displayPeople.all { selectedIds.contains(it.id) }
                            TextButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (allSelected) {
                                        viewModel.clearSelection()
                                    } else {
                                        viewModel.selectPeople(displayPeople.map { it.id })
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
                        }
                    } else {
                        var showMenu by remember { mutableStateOf(false) }
                        if (pendingSuggestions.isNotEmpty()) {
                            Box(modifier = Modifier.padding(end = 4.dp)) {
                                ExpressiveFilledIconButton(
                                    onClick = {
                                        viewModel.setMergeCardDismissed(!isMergeCardDismissedByUser)
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        contentColor = if (!isMergeCardDismissedByUser) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_face),
                                        contentDescription = stringResource(
                                            if (isMergeCardDismissedByUser) R.string.people_cd_show_suggestions else R.string.people_cd_hide_suggestions
                                        ),
                                        modifier = Modifier.size(IconSizeTokens.L)
                                    )
                                }
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = (-2).dp, y = 2.dp)
                                ) {
                                    Text(
                                        text = "${pendingSuggestions.size}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                            }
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
                                if (displayPeople.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.people_select_action),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            viewModel.enterSelectionMode()
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check_circle),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    )
                                }
                                if (pendingSuggestions.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isMergeCardDismissedByUser) {
                                                    stringResource(R.string.people_menu_show_suggestions, pendingSuggestions.size)
                                                } else {
                                                    stringResource(R.string.people_menu_hide_suggestions)
                                                },
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            viewModel.setMergeCardDismissed(!isMergeCardDismissedByUser)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_face),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.people_find_more_matches),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    },
                                    enabled = !isFindingMoreMatches,
                                    onClick = {
                                        showMenu = false
                                        viewModel.findMoreMergeSuggestions { addedCount ->
                                            val message = if (addedCount > 0) {
                                                resources.getString(R.string.people_more_matches_found, addedCount)
                                            } else {
                                                resources.getString(R.string.people_no_more_matches)
                                            }
                                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_merge),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (minPhotosThreshold > 1) {
                                                stringResource(R.string.people_filter_count_active, minPhotosThreshold)
                                            } else {
                                                stringResource(R.string.people_filter_count)
                                            },
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        showFilterSheet = true
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_tune),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.people_hide_show_faces),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        showHideShowSheet = true
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_visibility),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                )
                                if (ignoredFacesCount > 0) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.people_reset_ignored_menu, ignoredFacesCount),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            showResetIgnoredDialog = true
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_refresh),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Borderless Filled Tonal Search Pill
            if (displayPeople.isNotEmpty() || searchQuery.isNotBlank()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.people_search_by_name_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_search),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = ShapeFull,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.Transparent
                    )
                )
            }

            // Proactive Merge Suggestions Hero Card
            AnimatedVisibility(
                visible = pendingSuggestions.isNotEmpty() && !isSelectionMode && !isMergeCardDismissedByUser,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                MergeSuggestionHeroCard(
                    suggestions = pendingSuggestions,
                    onMerge = { suggestion ->
                        viewModel.acceptMergeSuggestion(suggestion)
                    },
                    onDismiss = { suggestion ->
                        viewModel.dismissMergeSuggestion(suggestion)
                    },
                    onCloseCard = {
                        viewModel.setMergeCardDismissed(true)
                    }
                )
            }

            AnimatedVisibility(
                visible = isFindingMoreMatches && !isSelectionMode,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = ShapeFull,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.L, vertical = SpacingTokens.XS)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = SpacingTokens.M, vertical = SpacingTokens.S),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.people_finding_more_matches),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (allPeople.isEmpty() && isScanning) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = ShapeFull,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.L, vertical = SpacingTokens.XS)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = SpacingTokens.M, vertical = SpacingTokens.S),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                    ) {
                        if (isScanningActive) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_schedule),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val currentImageName = faceProgressState.currentImageName
                        val progressText = if (isScanningActive) {
                            if (!currentImageName.isNullOrBlank()) {
                                stringResource(
                                    R.string.people_scan_banner_named,
                                    currentImageName,
                                    scanProcessed,
                                    scanTotal,
                                    scanPending
                                )
                            } else {
                                stringResource(
                                    R.string.people_scan_banner_counts,
                                    scanProcessed,
                                    scanTotal,
                                    scanPending
                                )
                            }
                        } else {
                            stringResource(R.string.people_scan_banner_scheduled, scanPending)
                        }
                        Text(
                            text = progressText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isInitialLoading && displayPeople.isEmpty()) {
                // Initial load in progress - keep layout calm with centered loader instead of flashing empty state
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SpacingTokens.XXL),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(40.dp),
                        strokeWidth = 3.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else if (displayPeople.isEmpty() && isScanning) {
                // Active scanning state when no people are visible yet
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SpacingTokens.XXL),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.L)
                    ) {
                        androidx.compose.material3.ContainedLoadingIndicator(
                            modifier = Modifier.size(56.dp)
                        )

                        if (isScanningActive) {
                            Text(
                                text = stringResource(R.string.people_scanning_title),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )

                            val scanSub = if (scanTotal > 0) {
                                stringResource(
                                    R.string.people_scanning_sub_counts,
                                    scanProcessed,
                                    scanTotal,
                                    scanPending
                                )
                            } else {
                                stringResource(R.string.people_scanning_sub_idle)
                            }
                            Text(
                                text = scanSub,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = SpacingTokens.L)
                            )

                            LinearWavyProgressIndicator(
                                progress = { scanProgressFloat },
                                wavelength = WavyProgressTokens.LinearWavelength,
                                waveSpeed = WavyProgressTokens.CalmWaveSpeed,
                                modifier = Modifier
                                    .fillMaxWidth(0.7f)
                                    .height(10.dp)
                            )

                            if (scanTotal > 0) {
                                Text(
                                    text = stringResource(
                                        R.string.people_scan_progress_pct,
                                        scanProcessed,
                                        scanTotal,
                                        (scanProgressFloat * 100).toInt()
                                    ),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.people_scan_scheduled_title),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )

                            Text(
                                text = stringResource(R.string.people_scan_scheduled_sub, scanPending),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = SpacingTokens.L)
                            )

                            LinearWavyProgressIndicator(
                                progress = { scanProgressFloat },
                                wavelength = WavyProgressTokens.LinearWavelength,
                                waveSpeed = WavyProgressTokens.IdleWaveSpeed,
                                modifier = Modifier
                                    .fillMaxWidth(0.7f)
                                    .height(10.dp)
                            )

                            Text(
                                text = stringResource(
                                    R.string.people_scanned_pct,
                                    scanProcessed,
                                    scanTotal,
                                    (scanProgressFloat * 100).toInt()
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            FilledTonalButton(
                                onClick = {
                                    requestNotificationPermission()
                                    viewModel.startFaceIndexing(forceRescan = false)
                                },
                                shape = ShapeFull
                            ) {
                                Text(stringResource(R.string.ai_btn_scan_faces_now))
                            }
                        }
                    }
                }
            } else if (displayPeople.isEmpty() && searchQuery.isBlank() && !isScanning) {
                if (allPeople.isNotEmpty() && minPhotosThreshold > 1) {
                    // Filter empty state
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(SpacingTokens.XXL),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.L)
                        ) {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(80.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_tune),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(IconSizeTokens.XL)
                                    )
                                }
                            }

                            Text(
                                text = stringResource(R.string.people_no_threshold_title, minPhotosThreshold),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )

                            Text(
                                text = stringResource(R.string.people_no_threshold_sub, allPeople.size, minPhotosThreshold),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = SpacingTokens.L)
                            )

                            FilledTonalButton(
                                onClick = { minPhotosThreshold = 1 },
                                shape = ShapeFull
                            ) {
                                Text(
                                    text = stringResource(R.string.people_show_all_faces, allPeople.size),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                } else {
                // Empty State
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SpacingTokens.XXL),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.L),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (!isModelDownloaded) {
                            if (isDownloadingModel) {
                                Surface(
                                    shape = ShapeFull,
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    modifier = Modifier.size(80.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(IconSizeTokens.XL)
                                        )
                                    }
                                }

                                Text(
                                    text = stringResource(R.string.people_downloading_model_title),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )

                                Text(
                                    text = stringResource(R.string.people_downloading_model_sub),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = SpacingTokens.L)
                                )

                                LinearWavyProgressIndicator(
                                    progress = { (modelDownloadProgress / 100f).coerceIn(0f, 1f) },
                                    wavelength = WavyProgressTokens.LinearWavelength,
                                    waveSpeed = WavyProgressTokens.CalmWaveSpeed,
                                    modifier = Modifier
                                        .fillMaxWidth(0.7f)
                                        .height(10.dp)
                                )

                                Text(
                                    text = "$modelDownloadProgress%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )

                                TextButton(
                                    onClick = { viewModel.cancelFaceModelDownload() },
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    )
                                ) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                            } else {
                                Surface(
                                    shape = ShapeFull,
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    modifier = Modifier.size(80.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(IconSizeTokens.XL)
                                        )
                                    }
                                }

                                Text(
                                    text = stringResource(R.string.people_model_required_title),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )

                                Text(
                                    text = stringResource(R.string.people_model_required_sub),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = SpacingTokens.L)
                                )

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                                ) {
                                    FilledTonalButton(
                                        onClick = { viewModel.startFaceModelDownload() },
                                        shape = ShapeFull,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                                            contentDescription = null,
                                            modifier = Modifier.size(IconSizeTokens.M)
                                        )
                                        Spacer(modifier = Modifier.width(SpacingTokens.S))
                                        Text(
                                            text = stringResource(R.string.onboarding_face_download_btn),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }

                                    if (onNavigateToSettings != null) {
                                        OutlinedButton(
                                            onClick = onNavigateToSettings,
                                            shape = ShapeFull,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.primary
                                            )
                                        ) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_settings),
                                                contentDescription = null,
                                                modifier = Modifier.size(IconSizeTokens.M)
                                            )
                                            Spacer(modifier = Modifier.width(SpacingTokens.S))
                                            Text(
                                                text = stringResource(R.string.people_download_in_settings),
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(80.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(IconSizeTokens.XL)
                                    )
                                }
                            }

                            Text(
                                text = stringResource(R.string.people_empty_title),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )

                            Text(
                                text = stringResource(R.string.people_empty_sub),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = SpacingTokens.L)
                            )

                            FilledTonalButton(
                                onClick = {
                                    requestNotificationPermission()
                                    onStartScan()
                                },
                                shape = ShapeFull,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_refresh),
                                    contentDescription = null,
                                    modifier = Modifier.size(IconSizeTokens.M)
                                )
                                Spacer(modifier = Modifier.width(SpacingTokens.S))
                                Text(
                                    text = stringResource(R.string.ai_btn_scan_faces_now),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // People Grid with Pinch-to-Zoom
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .peopleGridPinchZoom(
                            gridCellsCount = effectiveGridCols,
                            onGridCountChange = { newCols ->
                                val clamped = (newCols - peopleColumnBoost).coerceIn(2, 5)
                                gridCols = clamped
                                viewModel.updatePeopleGridCellsCount(clamped)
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
                    val (edgePadF, colGapF) = computePersonGridSpacingDp(effectiveGridCols)
                    val edgePad = edgePadF.dp
                    val colGap = colGapF.dp
                    val rowGap = if (effectiveGridCols <= 3) 18.dp else 14.dp
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(effectiveGridCols),
                        contentPadding = PaddingValues(
                            start = edgePad,
                            end = edgePad,
                            top = 12.dp,
                            bottom = if (isSelectionMode) 104.dp else 24.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(colGap),
                        verticalArrangement = Arrangement.spacedBy(rowGap),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = livePinchScaleAnim.value
                                scaleY = livePinchScaleAnim.value
                                transformOrigin = TransformOrigin.Center
                            }
                    ) {
                        items(
                            items = displayPeople,
                            key = { "person_grid_${it.id}" }
                        ) { person ->
                            val isSelected = selectedIds.contains(person.id)

                            PersonGridCard(
                                person = person,
                                gridCols = effectiveGridCols,
                                isSelected = isSelected,
                                isSelectionMode = isSelectionMode,
                                onClick = {
                                    if (isSelectionMode) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.toggleSelectPerson(person.id)
                                    } else {
                                        onPersonClick(person.id)
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleSelectPerson(person.id)
                                },
                                onAddName = {
                                    namingPerson = person
                                }
                            )
                        }
                    }

                    com.inferno.gallery.ui.components.ExpressiveScrollBar(
                        gridState = gridState,
                        totalItemsCount = displayPeople.size,
                        labelProvider = { index ->
                            displayPeople.getOrNull(index)?.name?.takeIf { it.isNotBlank() }
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(vertical = SpacingTokens.S)
                    )
                }
            }
        }
    }

    // Floating Multi-Select Action Dock for People (Merge / Favorite / Hide / Not a face)
    val selectedPeopleList = remember(displayPeople, selectedIds) {
        displayPeople.filter { selectedIds.contains(it.id) }
    }
    AnimatedVisibility(
        visible = isSelectionMode && selectedPeopleList.isNotEmpty(),
        enter = slideInVertically(tween(200)) { it } + fadeIn(tween(160)),
        exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(140)),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp)
    ) {
        val canMerge = selectedPeopleList.size >= 2
        val anyNotFav = selectedPeopleList.any { !it.isFavorite }

        Surface(
            shape = ShapeFull,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
            shadowElevation = 2.dp,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .widthIn(max = 400.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PeopleSelectionDockAction(
                    iconRes = R.drawable.ic_ms_merge,
                    label = stringResource(R.string.people_merge_action),
                    enabled = canMerge,
                    tint = if (canMerge) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (selectedPeopleList.size == 2) {
                            mergeDialogPair = Pair(selectedPeopleList[0], selectedPeopleList[1])
                        } else if (selectedPeopleList.size > 2) {
                            batchMergeList = selectedPeopleList
                        }
                    },
                    modifier = Modifier.weight(1f)
                )

                PeopleSelectionDockAction(
                    iconRes = if (anyNotFav) R.drawable.ic_ms_star else R.drawable.ic_ms_star_filled,
                    label = stringResource(
                        if (anyNotFav) R.string.people_favorite_action else R.string.people_unfavorite_action
                    ),
                    tint = if (!anyNotFav) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        selectedPeopleList.forEach { p ->
                            if (p.isFavorite != anyNotFav) {
                                viewModel.toggleFavorite(p)
                            }
                        }
                        viewModel.clearSelection()
                    },
                    modifier = Modifier.weight(1f)
                )

                PeopleSelectionDockAction(
                    iconRes = R.drawable.ic_ms_visibility_off,
                    label = stringResource(R.string.people_hide_action),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedIds.forEach { viewModel.hidePerson(it) }
                        viewModel.clearSelection()
                    },
                    modifier = Modifier.weight(1f)
                )

                PeopleSelectionDockAction(
                    iconRes = R.drawable.ic_ms_delete,
                    label = stringResource(R.string.people_not_a_face),
                    tint = MaterialTheme.colorScheme.error,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showNotFaceConfirmDialog = true
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
    }
}

@Composable
private fun PeopleSelectionDockAction(
    iconRes: Int,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Column(
        modifier = modifier
            .clip(ShapeFull)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(iconRes),
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PersonGridCard(
    person: PersonEntity,
    gridCols: Int,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAddName: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val selectedScale by animateFloatAsState(
        targetValue = if (isSelected) 0.94f else 1f,
        animationSpec = tween(durationMillis = 160),
        label = "personCardScale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = selectedScale
                scaleY = selectedScale
            }
            .pressScale(pressedScale = 0.96f, interactionSource = interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = if (isSelected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val coverFile = person.coverCropPath?.let { File(it) }
                    if (coverFile != null && coverFile.exists()) {
                        AsyncImage(
                            model = coverFile,
                            contentDescription = person.name ?: stringResource(R.string.person_fallback),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!person.name.isNullOrBlank()) {
                                Text(
                                    text = person.name.take(1).uppercase(),
                                    style = if (gridCols <= 3) MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium)
                                    else MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(if (gridCols <= 3) IconSizeTokens.XL else IconSizeTokens.L)
                                )
                            }
                        }
                    }

                    // Subtle neutral dim when selected
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.24f))
                        )
                    }
                }
            }

            // Bottom-end favorite star badge nestled on the circle rim
            if (person.isFavorite && !isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (gridCols <= 3) 2.dp else 0.dp)
                        .size(if (gridCols <= 3) 24.dp else 20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_star_filled),
                        contentDescription = stringResource(R.string.cd_favorite),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(if (gridCols <= 3) 13.dp else 11.dp)
                    )
                }
            }

            // Top-end selection check / ring in selection mode
            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(if (gridCols <= 3) 2.dp else 0.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
                        )
                        .border(
                            width = 1.5.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                            contentDescription = stringResource(R.string.cd_selected),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (gridCols <= 3) 8.dp else 6.dp))

        if (!person.name.isNullOrBlank()) {
            Text(
                text = person.name,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = if (gridCols <= 3) 13.5.sp else 11.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
            )
        } else {
            Surface(
                shape = ShapeFull,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(ShapeFull)
                    .clickable {
                        if (isSelectionMode) onClick() else onAddName()
                    }
            ) {
                Text(
                    text = stringResource(R.string.people_name_short),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (gridCols <= 3) 11.5.sp else 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(
                        horizontal = if (gridCols <= 3) 10.dp else 8.dp,
                        vertical = if (gridCols <= 3) 3.dp else 2.dp
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        PersonPhotoCountText(
            count = person.faceCount,
            baseFontSizeSp = initialPhotoCountFontSp(gridCols)
        )
    }
}

/**
 * Smooth two-finger pinch-to-zoom gesture detector for People grid.
 * Spreading fingers decreases columns (zooms in: 5 -> 4 -> 3 -> 2),
 * pinching fingers increases columns (zooms out: 2 -> 3 -> 4 -> 5).
 */
internal fun Modifier.peopleGridPinchZoom(
    gridCellsCount: Int,
    onGridCountChange: (Int) -> Unit,
    isSelectionMode: Boolean,
    haptic: HapticFeedback,
    onPinchScaleChange: (scale: Float) -> Unit,
    onPinchEnd: () -> Unit
): Modifier = composed {
    val currentGridCount by rememberUpdatedState(gridCellsCount)
    val currentOnGridCountChange by rememberUpdatedState(onGridCountChange)
    val currentIsSelectionMode by rememberUpdatedState(isSelectionMode)
    val currentOnPinchScaleChange by rememberUpdatedState(onPinchScaleChange)
    val currentOnPinchEnd by rememberUpdatedState(onPinchEnd)

    Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)

            if (currentIsSelectionMode) return@awaitEachGesture

            var pinchActive = false
            var accumulatedScale = 1.0f
            var lastChangeTime = 0L

            try {
                do {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val pressedChanges = event.changes.filter { it.pressed }

                    if (pressedChanges.size >= 2) {
                        pinchActive = true
                        // Intercept immediately so LazyVerticalGrid scroll and card clicks don't fire
                        event.changes.forEach { it.consume() }

                        val p1 = pressedChanges[0]
                        val p2 = pressedChanges[1]

                        if (p1.previousPressed && p2.previousPressed) {
                            val currDist = kotlin.math.hypot(p1.position.x - p2.position.x, p1.position.y - p2.position.y)
                            val prevDist = kotlin.math.hypot(p1.previousPosition.x - p2.previousPosition.x, p1.previousPosition.y - p2.previousPosition.y)

                            if (prevDist > 1f && currDist > 1f) {
                                val zoomDelta = currDist / prevDist
                                if (zoomDelta in 0.6f..1.6f) {
                                    accumulatedScale *= zoomDelta
                                    currentOnPinchScaleChange(accumulatedScale)

                                    val now = System.currentTimeMillis()
                                    // Spreading fingers -> fewer columns (zooms in: e.g. 5 -> 4 -> 3 -> 2)
                                    if (accumulatedScale >= 1.15f && now - lastChangeTime > 240L) {
                                        val currentCols = currentGridCount
                                        if (currentCols > 2) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            currentOnGridCountChange(currentCols - 1)
                                            lastChangeTime = now
                                            accumulatedScale = 1.0f
                                            currentOnPinchScaleChange(1.0f)
                                        }
                                    }
                                    // Pinching fingers together -> more columns (zooms out: e.g. 2 -> 3 -> 4 -> 5)
                                    else if (accumulatedScale <= 0.85f && now - lastChangeTime > 240L) {
                                        val currentCols = currentGridCount
                                        if (currentCols < 5) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            currentOnGridCountChange(currentCols + 1)
                                            lastChangeTime = now
                                            accumulatedScale = 1.0f
                                            currentOnPinchScaleChange(1.0f)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (pinchActive) {
                        // While lifting fingers after pinch, consume until all fingers are up to prevent flinging
                        event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            } finally {
                if (pinchActive) {
                    currentOnPinchEnd()
                }
            }
        }
    }
}

@Composable
private fun FilterCountSheet(
    currentThreshold: Int,
    allPeople: List<PersonEntity>,
    onDismissRequest: () -> Unit,
    onApplyThreshold: (Int) -> Unit
) {
    val presets = listOf(1, 2, 3, 5, 10)
    var tempThreshold by remember { mutableIntStateOf(currentThreshold) }
    val matchedCount = remember(allPeople, tempThreshold) {
        allPeople.count {
            it.faceCount > 0 && (
                tempThreshold <= 1 ||
                it.faceCount >= tempThreshold ||
                !it.name.isNullOrBlank() ||
                it.isFavorite
            )
        }
    }
    val hiddenCount = (allPeople.size - matchedCount).coerceAtLeast(0)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.people_filter_sheet_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (tempThreshold <= 1) {
                            stringResource(R.string.people_filter_showing_all, allPeople.size)
                        } else {
                            stringResource(R.string.people_filter_showing_matched, matchedCount, hiddenCount)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalIconButton(
                    onClick = onDismissRequest,
                    modifier = Modifier.size(36.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                        contentDescription = stringResource(R.string.cd_close),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Single crisp M3E preset selector row (replaces redundant 20-dot slider + info box + clipped chips)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    val selected = tempThreshold == preset
                    Surface(
                        onClick = { tempThreshold = preset },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (preset == 1) {
                                    stringResource(R.string.people_filter_preset_all)
                                } else {
                                    stringResource(R.string.people_filter_preset_n, preset)
                                },
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.people_filter_named_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = {
                    onApplyThreshold(tempThreshold)
                    onDismissRequest()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = ShapeFull,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = if (tempThreshold <= 1) {
                        stringResource(R.string.people_show_all_faces, allPeople.size)
                    } else {
                        stringResource(R.string.people_filter_apply_n, tempThreshold, matchedCount)
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}

