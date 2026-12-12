@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.inferno.gallery.ui.vault

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.inferno.gallery.R
import com.inferno.gallery.data.db.VaultMediaEntity
import com.inferno.gallery.ui.GalleryViewModel
import com.inferno.gallery.ui.ViewMode
import com.inferno.gallery.ui.components.ExpressiveScrollBar
import com.inferno.gallery.ui.components.LayeredToolPill
import com.inferno.gallery.ui.components.LayeredToolPillDefaults
import com.inferno.gallery.ui.components.LayeredToolTile
import com.inferno.gallery.ui.components.PhotonEmptyState
import com.inferno.gallery.ui.components.SecurityPinKeypad
import com.inferno.gallery.ui.components.TimelineSectionHeader
import com.inferno.gallery.ui.components.thumbnailTargetPx
import com.inferno.gallery.ui.deleteFromVault
import com.inferno.gallery.ui.getViewableVaultFile
import com.inferno.gallery.ui.hideMedia
import com.inferno.gallery.ui.lockVault
import com.inferno.gallery.ui.setGridCellsCount
import com.inferno.gallery.ui.syncVaultOnUnlock
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.unhideMedia
import com.inferno.gallery.ui.utils.ResponsiveLayoutHelper
import com.inferno.gallery.ui.utils.formatMediaDuration
import com.inferno.gallery.ui.utils.rememberScreenWidthDp
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class PinSetupStage {
    VERIFY_CURRENT_PIN,
    ENTER_NEW_PIN,
    CONFIRM_NEW_PIN
}

internal sealed interface VaultGridEntry {
    val key: String

    data class Header(val id: String, val title: String) : VaultGridEntry {
        override val key: String get() = "vault_header_$id"
    }

    data class Media(val entity: VaultMediaEntity) : VaultGridEntry {
        override val key: String get() = "vault_media_${entity.id}"
    }
}

@Composable
fun PrivateSpaceScreen(
    viewModel: GalleryViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val activity = context as? FragmentActivity

    val isUnlocked by viewModel.isVaultUnlocked.collectAsState()
    val vaultItems by viewModel.vaultItems.collectAsState()
    val gridCellsCount by viewModel.gridCellsCount.collectAsState()
    val thumbnailCornerRadius by viewModel.thumbnailCornerRadius.collectAsState()
    val viewMode by viewModel.viewMode.collectAsState()
    val timelineGroupBy by viewModel.timelineGroupBy.collectAsState()
    val lazyGridState = rememberLazyGridState()
    LaunchedEffect(isUnlocked) {
        if (isUnlocked) {
            viewModel.syncVaultOnUnlock()
        }
    }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()

    // PIN & Auth State
    var isPinConfigured by remember { mutableStateOf(viewModel.vaultAuthManager.isPinConfigured(context)) }
    var enteredPin by remember { mutableStateOf("") }
    var setupStage by remember { mutableStateOf(PinSetupStage.ENTER_NEW_PIN) }
    var firstEnteredPin by remember { mutableStateOf("") }
    var isChangingPinMode by remember { mutableStateOf(false) }
    var pinErrorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutSeconds by remember { mutableIntStateOf(viewModel.vaultAuthManager.getRemainingLockoutSeconds(context)) }
    var hasPromptedBiometric by remember { mutableStateOf(false) }
    var isPickingMedia by remember { mutableStateOf(false) }
    var pendingDeleteIds by remember { mutableStateOf<List<Long>?>(null) }

    val canUseBiometrics = remember(context) {
        viewModel.vaultAuthManager.canAuthenticateWithBiometrics(context)
    }

    val shakeOffset = remember { Animatable(0f) }
    var showOptionsMenu by remember { mutableStateOf(false) }
    var viewingItem by remember { mutableStateOf<VaultMediaEntity?>(null) }

    val hideMediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        isPickingMedia = false
        if (uris.isNotEmpty()) {
            viewModel.hideMedia(uris, lockAfter = false)
        }
    }

    val isLockedOut = lockoutSeconds > 0
    LaunchedEffect(isLockedOut) {
        if (isLockedOut) {
            while (lockoutSeconds > 0) {
                delay(500L)
                lockoutSeconds = viewModel.vaultAuthManager.getRemainingLockoutSeconds(context)
            }
            pinErrorMessage = null
        }
    }

    fun checkAllFilesAccess(): Boolean {
        return android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R ||
            android.os.Environment.isExternalStorageManager()
    }
    var hasAllFilesAccess by remember { mutableStateOf(checkAllFilesAccess()) }

    val openAllFilesPermission: () -> Unit = {
        val packageUri = android.net.Uri.parse("package:${context.packageName}")
        val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            android.content.Intent(
                android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                packageUri
            )
        } else {
            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                )
            } catch (_: Exception) {}
        }
    }

    // ── Session Invalidation & Auto-Biometric Prompt ────────────────────────
    val lifecycleOwner = LocalLifecycleOwner.current
    fun triggerVaultBiometricsIfReady() {
        if (!isUnlocked && isPinConfigured && !isChangingPinMode && canUseBiometrics &&
            activity != null && !hasPromptedBiometric &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            hasPromptedBiometric = true
            viewModel.vaultAuthManager.authenticateWithBiometrics(
                activity = activity,
                negativeButtonText = resources.getString(R.string.action_cancel),
                onSuccess = {
                    enteredPin = ""
                    pinErrorMessage = null
                },
                onNegativeButton = {},
                onFailure = {}
            )
        }
    }

    LaunchedEffect(isUnlocked, isPinConfigured, isChangingPinMode, canUseBiometrics) {
        if (!isUnlocked) {
            triggerVaultBiometricsIfReady()
        } else {
            hasPromptedBiometric = false
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAllFilesAccess = checkAllFilesAccess()
                triggerVaultBiometricsIfReady()
            } else if ((event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_PAUSE) && !isPickingMedia) {
                viewingItem = null
                viewModel.lockVault()
                selectedIds = emptySet()
                enteredPin = ""
                pinErrorMessage = null
                hasPromptedBiometric = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewingItem = null
            viewModel.lockVault()
            selectedIds = emptySet()
            enteredPin = ""
        }
    }

    BackHandler(enabled = viewingItem != null || isSelectionMode || (!isUnlocked && isChangingPinMode)) {
        if (viewingItem != null) {
            viewingItem = null
        } else if (isSelectionMode) {
            selectedIds = emptySet()
        } else if (!isUnlocked && isChangingPinMode) {
            isChangingPinMode = false
            setupStage = PinSetupStage.ENTER_NEW_PIN
            firstEnteredPin = ""
            enteredPin = ""
            pinErrorMessage = null
        }
    }

    // ── Permanent Delete Confirmation Dialog ─────────────────────────────────
    pendingDeleteIds?.let { idsToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteIds = null },
            shape = ShapeExtraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = if (idsToDelete.size == 1) stringResource(R.string.vault_delete_confirm_title_one)
                    else stringResource(R.string.vault_delete_confirm_title_many, idsToDelete.size),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium)
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.vault_delete_confirm_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteIds = null
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (viewingItem != null && idsToDelete.contains(viewingItem?.id) && vaultItems.size <= idsToDelete.size) {
                            viewingItem = null
                        }
                        viewModel.deleteFromVault(idsToDelete)
                        selectedIds = selectedIds - idsToDelete.toSet()
                        Toast.makeText(context, resources.getString(R.string.toast_vault_deleted), Toast.LENGTH_SHORT).show()
                    },
                    shape = ShapeFull,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(
                        text = stringResource(R.string.action_delete_forever),
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteIds = null },
                    shape = ShapeFull
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                if (isSelectionMode) {
                                    selectedIds = emptySet()
                                } else if (!isUnlocked && isChangingPinMode) {
                                    isChangingPinMode = false
                                    setupStage = PinSetupStage.ENTER_NEW_PIN
                                    firstEnteredPin = ""
                                    enteredPin = ""
                                    pinErrorMessage = null
                                } else {
                                    viewingItem = null
                                    viewModel.lockVault()
                                    selectedIds = emptySet()
                                    enteredPin = ""
                                    onNavigateBack()
                                }
                            },
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_arrow_back),
                                contentDescription = stringResource(R.string.cd_back),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        if (isUnlocked) {
                            AnimatedContent(
                                targetState = isSelectionMode to selectedIds.size,
                                transitionSpec = {
                                    (slideInVertically(MotionTokens.snappySpring()) { -it } + fadeIn(MotionTokens.snappySpring())) togetherWith
                                        (slideOutVertically(MotionTokens.snappySpring()) { it } + fadeOut(MotionTokens.snappySpring()))
                                },
                                label = "vaultTitle"
                            ) { (selecting, count) ->
                                Column {
                                    Text(
                                        text = if (selecting) stringResource(R.string.selected_count, count) else stringResource(R.string.vault_title),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!selecting) {
                                        Text(
                                            text = if (vaultItems.isEmpty()) stringResource(R.string.vault_protected_subtitle)
                                            else if (vaultItems.size == 1) stringResource(R.string.vault_items_count_one)
                                            else stringResource(R.string.vault_items_count_many, vaultItems.size),
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isUnlocked && isSelectionMode && vaultItems.isNotEmpty()) {
                        val allSelected = selectedIds.size == vaultItems.size
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIds = if (allSelected) emptySet() else vaultItems.map { it.id }.toSet()
                            },
                            shape = ShapeFull,
                            color = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                            contentColor = if (allSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_select_all),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(if (allSelected) R.string.action_deselect_all else R.string.action_select_all),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1
                                )
                            }
                        }
                    } else if (isUnlocked && !isSelectionMode) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 1-tap quick lock button
                            FilledTonalIconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewingItem = null
                                    viewModel.lockVault()
                                    enteredPin = ""
                                    pinErrorMessage = null
                                    selectedIds = emptySet()
                                    hasPromptedBiometric = true
                                },
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_lock),
                                    contentDescription = stringResource(R.string.vault_lock_now),
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            Box {
                                FilledTonalIconButton(
                                    onClick = { showOptionsMenu = true },
                                    shape = CircleShape,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_more_vert),
                                        contentDescription = stringResource(R.string.action_options),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                DropdownMenu(
                                    expanded = showOptionsMenu,
                                    onDismissRequest = { showOptionsMenu = false },
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.vault_change_pin), fontWeight = FontWeight.Medium) },
                                        leadingIcon = {
                                            Icon(
                                                ImageVector.vectorResource(R.drawable.ic_ms_key),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        onClick = {
                                            showOptionsMenu = false
                                            viewModel.vaultAuthManager.lock()
                                            selectedIds = emptySet()
                                            isChangingPinMode = true
                                            isPinConfigured = true
                                            setupStage = PinSetupStage.VERIFY_CURRENT_PIN
                                            enteredPin = ""
                                            firstEnteredPin = ""
                                            pinErrorMessage = null
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = isUnlocked && !isSelectionMode && vaultItems.isNotEmpty(),
                    enter = fadeIn(MotionTokens.gentleSpring()) + scaleIn(MotionTokens.gentleSpring(), initialScale = 0.85f),
                    exit = fadeOut(MotionTokens.fastEffectsSpec()) + scaleOut(MotionTokens.fastEffectsSpec(), targetScale = 0.85f)
                ) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isPickingMedia = true
                            hideMediaPickerLauncher.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                )
                            )
                        },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        icon = {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_add),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.vault_hide_action),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                            )
                        }
                    )
                }
            },
            bottomBar = {
                // ── Floating Multi-Selection Action Pill ──────────────────
                AnimatedVisibility(
                    visible = isSelectionMode,
                    enter = slideInVertically(MotionTokens.gentleSpring()) { it } + fadeIn(MotionTokens.gentleSpring()),
                    exit = slideOutVertically(MotionTokens.gentleSpring()) { it } + fadeOut(MotionTokens.gentleSpring())
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LayeredToolPill(
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 340.dp)
                        ) {
                            LayeredToolTile(
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_visibility),
                                contentDescription = stringResource(R.string.vault_unhide),
                                label = stringResource(R.string.vault_unhide_count, selectedIds.size),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.unhideMedia(selectedIds.toList())
                                    selectedIds = emptySet()
                                    Toast.makeText(context, resources.getString(R.string.toast_vault_restored), Toast.LENGTH_SHORT).show()
                                },
                                tileShape = LayeredToolPillDefaults.segmentShape(0, 2),
                                modifier = Modifier.weight(1f)
                            )

                            LayeredToolTile(
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                                contentDescription = stringResource(R.string.action_delete),
                                label = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error,
                                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    pendingDeleteIds = selectedIds.toList()
                                },
                                tileShape = LayeredToolPillDefaults.segmentShape(1, 2),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                AnimatedContent(
                    targetState = isUnlocked,
                    transitionSpec = {
                        fadeIn(MotionTokens.gentleSpring()) togetherWith fadeOut(MotionTokens.gentleSpring())
                    },
                    label = "vaultContent"
                ) { unlocked ->
                    if (!unlocked) {
                        // ── Locked State: Shared Calm SecurityPinKeypad ────────
                        val isSetup = !isPinConfigured || (isChangingPinMode && setupStage != PinSetupStage.VERIFY_CURRENT_PIN)

                        val headerTitle = when {
                            isChangingPinMode && setupStage == PinSetupStage.VERIFY_CURRENT_PIN -> stringResource(R.string.applock_verify_current_title)

                            isSetup && setupStage == PinSetupStage.ENTER_NEW_PIN -> stringResource(
                                if (isChangingPinMode) R.string.applock_enter_new_title else R.string.vault_create_pin_title
                            )

                            isSetup && setupStage == PinSetupStage.CONFIRM_NEW_PIN -> stringResource(R.string.applock_confirm_pin_title)

                            else -> stringResource(R.string.vault_title)
                        }

                        val headerSubtitle = when {
                            !isSetup && lockoutSeconds > 0 -> stringResource(R.string.vault_lockout_wait, lockoutSeconds)
                            pinErrorMessage != null -> pinErrorMessage!!
                            isChangingPinMode && setupStage == PinSetupStage.VERIFY_CURRENT_PIN -> stringResource(R.string.vault_verify_current_pin_sub)
                            isSetup && setupStage == PinSetupStage.ENTER_NEW_PIN -> stringResource(R.string.vault_enter_master_pin_sub)
                            isSetup && setupStage == PinSetupStage.CONFIRM_NEW_PIN -> stringResource(R.string.applock_reenter_sub)
                            canUseBiometrics -> stringResource(R.string.applock_prompt_pin_biometric)
                            else -> stringResource(R.string.applock_prompt_pin_only)
                        }

                        val stepLabelText = if (isSetup) {
                            stringResource(
                                if (setupStage == PinSetupStage.ENTER_NEW_PIN) R.string.vault_step_1_create else R.string.vault_step_2_confirm
                            )
                        } else null

                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            SecurityPinKeypad(
                                title = headerTitle,
                                subtitle = headerSubtitle,
                                isErrorSubtitle = pinErrorMessage != null || (!isSetup && lockoutSeconds > 0),
                                stepLabel = stepLabelText,
                                securityNote = if (isSetup && !isChangingPinMode) stringResource(R.string.vault_backup_security_note) else null,
                                enteredPin = enteredPin,
                                showBiometricKey = !isSetup && !isChangingPinMode && canUseBiometrics,
                                shakeOffset = shakeOffset.value,
                                onDigitPress = { digit ->
                                    if (!isSetup && lockoutSeconds > 0) return@SecurityPinKeypad
                                    if (enteredPin.length < 4) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        pinErrorMessage = null
                                        val newPin = enteredPin + digit
                                        enteredPin = newPin

                                        if (newPin.length == 4) {
                                            if (isSetup) {
                                                if (setupStage == PinSetupStage.ENTER_NEW_PIN) {
                                                    firstEnteredPin = newPin
                                                    setupStage = PinSetupStage.CONFIRM_NEW_PIN
                                                    enteredPin = ""
                                                } else if (newPin == firstEnteredPin) {
                                                    viewModel.vaultAuthManager.savePin(context, newPin)
                                                    isPinConfigured = true
                                                    isChangingPinMode = false
                                                    setupStage = PinSetupStage.ENTER_NEW_PIN
                                                    firstEnteredPin = ""
                                                    pinErrorMessage = null
                                                    viewModel.vaultAuthManager.unlock()
                                                    enteredPin = ""
                                                    Toast.makeText(context, resources.getString(R.string.toast_pin_success), Toast.LENGTH_SHORT).show()
                                                } else {
                                                    coroutineScope.launch {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        shakeOffset.animateTo(20f, spring(stiffness = Spring.StiffnessHigh))
                                                        shakeOffset.animateTo(-20f, spring(stiffness = Spring.StiffnessHigh))
                                                        shakeOffset.animateTo(10f, spring(stiffness = Spring.StiffnessHigh))
                                                        shakeOffset.animateTo(0f, spring(stiffness = Spring.StiffnessHigh))
                                                        setupStage = PinSetupStage.ENTER_NEW_PIN
                                                        firstEnteredPin = ""
                                                        enteredPin = ""
                                                        pinErrorMessage = resources.getString(R.string.toast_pin_mismatch)
                                                    }
                                                }
                                            } else {
                                                val lockoutSec = viewModel.vaultAuthManager.getRemainingLockoutSeconds(context)
                                                if (lockoutSec > 0) {
                                                    lockoutSeconds = lockoutSec
                                                    enteredPin = ""
                                                } else if (viewModel.vaultAuthManager.verifyPin(context, newPin)) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    pinErrorMessage = null
                                                    if (isChangingPinMode && setupStage == PinSetupStage.VERIFY_CURRENT_PIN) {
                                                        setupStage = PinSetupStage.ENTER_NEW_PIN
                                                        firstEnteredPin = ""
                                                        enteredPin = ""
                                                    } else {
                                                        viewModel.vaultAuthManager.unlock()
                                                        enteredPin = ""
                                                    }
                                                } else {
                                                    coroutineScope.launch {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        shakeOffset.animateTo(20f, spring(stiffness = Spring.StiffnessHigh))
                                                        shakeOffset.animateTo(-20f, spring(stiffness = Spring.StiffnessHigh))
                                                        shakeOffset.animateTo(10f, spring(stiffness = Spring.StiffnessHigh))
                                                        shakeOffset.animateTo(0f, spring(stiffness = Spring.StiffnessHigh))
                                                        enteredPin = ""
                                                        val newLockout = viewModel.vaultAuthManager.getRemainingLockoutSeconds(context)
                                                        if (newLockout > 0) {
                                                            lockoutSeconds = newLockout
                                                        } else {
                                                            pinErrorMessage = resources.getString(R.string.toast_pin_incorrect)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                onBackspace = {
                                    if (enteredPin.isNotEmpty()) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        enteredPin = enteredPin.dropLast(1)
                                    }
                                },
                                onBiometricPress = {
                                    activity?.let {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.vaultAuthManager.authenticateWithBiometrics(
                                            activity = it,
                                            negativeButtonText = resources.getString(R.string.action_cancel),
                                            onSuccess = {
                                                enteredPin = ""
                                                pinErrorMessage = null
                                            },
                                            onNegativeButton = {},
                                            onFailure = {}
                                        )
                                    }
                                }
                            )
                        }
                    } else if (vaultItems.isEmpty()) {
                        // ── Empty Vault State with Direct "+ Hide photos" CTA ────
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (!hasAllFilesAccess) {
                                VaultPersistenceBanner(
                                    onEnableClick = openAllFilesPermission,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                PhotonEmptyState(
                                    icon = ImageVector.vectorResource(R.drawable.ic_ms_lock),
                                    title = stringResource(R.string.vault_empty_title),
                                    subtitle = stringResource(R.string.vault_empty_instruction),
                                    shape = RoundedCornerShape(24.dp),
                                    action = {
                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                isPickingMedia = true
                                                hideMediaPickerLauncher.launch(
                                                    PickVisualMediaRequest(
                                                        ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                                    )
                                                )
                                            },
                                            shape = ShapeFull
                                        ) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_add),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.vault_hide_photos_cta),
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        // ── Encrypted Media Grid (Edge-to-Edge 2dp + Pinch-Zoom + Drag-Select) ──
                        val vaultGridEntries = remember<List<VaultGridEntry>>(vaultItems, viewMode, timelineGroupBy) {
                            if (viewMode == ViewMode.Immersive) {
                                vaultItems.map { VaultGridEntry.Media(it) }
                            } else {
                                buildList<VaultGridEntry>(vaultItems.size + (vaultItems.size / 4).coerceAtLeast(4)) {
                                    var lastHeaderTitle: String? = null
                                    for (item in vaultItems) {
                                        val dateSeconds = item.dateAdded.takeIf { it > 0L } ?: (item.dateHidden / 1000L)
                                        val title = GalleryViewModel.formatGroupHeader(dateSeconds, timelineGroupBy)
                                        if (title != lastHeaderTitle) {
                                            lastHeaderTitle = title
                                            add(VaultGridEntry.Header(id = "${item.id}_$title", title = title))
                                        }
                                        add(VaultGridEntry.Media(item))
                                    }
                                }
                            }
                        }

                        val screenWidthDp = rememberScreenWidthDp()
                        val effectiveVaultCols = remember(gridCellsCount, screenWidthDp) {
                            ResponsiveLayoutHelper.adaptiveMediaGridColumns(gridCellsCount, screenWidthDp)
                        }
                        val vaultColumnBoost = effectiveVaultCols - gridCellsCount
                        val livePinchScaleAnim = remember { Animatable(1f) }
                        val pinchScaleScope = rememberCoroutineScope()
                        val targetThumbPx = remember(effectiveVaultCols) { thumbnailTargetPx(effectiveVaultCols) }
                        val cellShape = remember(thumbnailCornerRadius) {
                            if (thumbnailCornerRadius > 0f) RoundedCornerShape(thumbnailCornerRadius.dp)
                            else RectangleShape
                        }
                        val bannerHeaderOffset = if (!hasAllFilesAccess) 1 else 0

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .vaultGridPinchZoom(
                                    gridCellsCount = effectiveVaultCols,
                                    onGridCountChange = { count -> viewModel.setGridCellsCount((count - vaultColumnBoost).coerceIn(2, 8)) },
                                    isSelectionMode = isSelectionMode,
                                    haptic = haptic,
                                    onPinchScaleChange = { scale, _ ->
                                        pinchScaleScope.launch {
                                            livePinchScaleAnim.snapTo(scale.coerceIn(0.84f, 1.20f))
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
                                        }
                                    }
                                )
                                .graphicsLayer {
                                    val s = livePinchScaleAnim.value
                                    scaleX = s
                                    scaleY = s
                                    transformOrigin = TransformOrigin.Center
                                }
                        ) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(effectiveVaultCols),
                                state = lazyGridState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 2.dp)
                                    .vaultGridDragSelectGesture(
                                        lazyGridState = lazyGridState,
                                        entries = vaultGridEntries,
                                        headerOffset = bannerHeaderOffset,
                                        selectedIds = selectedIds,
                                        onSelectionChange = { updated -> selectedIds = updated },
                                        haptic = haptic,
                                        coroutineScope = coroutineScope
                                    ),
                                contentPadding = PaddingValues(top = 6.dp, bottom = 80.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (!hasAllFilesAccess) {
                                    item(
                                        key = "vault_all_files_banner",
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = "vault_banner"
                                    ) {
                                        VaultPersistenceBanner(
                                            onEnableClick = openAllFilesPermission,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                items(
                                    items = vaultGridEntries,
                                    key = { it.key },
                                    contentType = { entry ->
                                        when (entry) {
                                            is VaultGridEntry.Header -> "vault_header"
                                            is VaultGridEntry.Media -> "vault_media"
                                        }
                                    },
                                    span = { entry ->
                                        when (entry) {
                                            is VaultGridEntry.Header -> GridItemSpan(maxLineSpan)
                                            is VaultGridEntry.Media -> GridItemSpan(1)
                                        }
                                    }
                                ) { entry ->
                                    when (entry) {
                                        is VaultGridEntry.Header -> {
                                            TimelineSectionHeader(
                                                title = entry.title
                                            )
                                        }

                                        is VaultGridEntry.Media -> {
                                            val item = entry.entity
                                            val isSelected = selectedIds.contains(item.id)
                                            val viewableFile by produceState<File?>(initialValue = null, item.vaultFileName, isUnlocked) {
                                                value = viewModel.getViewableVaultFile(item)
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .aspectRatio(1f)
                                                    .clip(cellShape)
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                    .border(
                                                        width = if (isSelected) 2.5.dp else 0.dp,
                                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                        shape = cellShape
                                                    )
                                                    .clickable {
                                                        if (isSelectionMode) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                                        } else {
                                                            viewingItem = item
                                                        }
                                                    }
                                            ) {
                                                viewableFile?.let { resolvedFile ->
                                                    val request = remember(resolvedFile, item.vaultFileName, targetThumbPx) {
                                                        ImageRequest.Builder(context)
                                                            .data(resolvedFile)
                                                            .size(targetThumbPx)
                                                            .crossfade(true)
                                                            .build()
                                                    }
                                                    AsyncImage(
                                                        model = request,
                                                        contentDescription = item.fileName,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }

                                                // Selection overlay badge with solid white contrast border
                                                if (isSelected) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                                        border = BorderStroke(2.dp, Color.White),
                                                        shadowElevation = 3.dp,
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .padding(6.dp)
                                                            .size(24.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                                                                contentDescription = stringResource(R.string.cd_selected),
                                                                modifier = Modifier.size(15.dp)
                                                            )
                                                        }
                                                    }
                                                }

                                                // Video Duration Badge (no background, outlined icon + text)
                                                if (item.isVideo && item.durationMs != null) {
                                                    Row(
                                                        modifier = Modifier
                                                            .align(Alignment.BottomEnd)
                                                            .padding(6.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_videocam),
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Text(
                                                            text = formatMediaDuration(item.durationMs),
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontWeight = FontWeight.SemiBold,
                                                                shadow = Shadow(
                                                                    color = Color.Black.copy(alpha = 0.85f),
                                                                    offset = Offset(0f, 1f),
                                                                    blurRadius = 4f
                                                                )
                                                            ),
                                                            color = Color.White,
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            val vaultTodayLabel = stringResource(R.string.today)
                            val vaultYesterdayLabel = stringResource(R.string.yesterday)
                            ExpressiveScrollBar(
                                gridState = lazyGridState,
                                totalItemsCount = vaultGridEntries.size + bannerHeaderOffset,
                                labelProvider = { index ->
                                    val entry = vaultGridEntries.getOrNull((index - bannerHeaderOffset).coerceAtLeast(0))
                                    val raw = when (entry) {
                                        is VaultGridEntry.Header -> entry.title

                                        is VaultGridEntry.Media -> {
                                            val dateSeconds = entry.entity.dateAdded.takeIf { it > 0L }
                                                ?: (entry.entity.dateHidden / 1000L)
                                            GalleryViewModel.formatGroupHeader(dateSeconds, timelineGroupBy)
                                        }

                                        null -> null
                                    }
                                    when (raw) {
                                        "Today" -> vaultTodayLabel
                                        "Yesterday" -> vaultYesterdayLabel
                                        else -> raw
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(top = 6.dp, bottom = 80.dp)
                            )
                        }
                    }
                }
            }
        }

        val activeViewerItem = viewingItem
        if (activeViewerItem != null && isUnlocked && vaultItems.isNotEmpty()) {
            VaultMediaViewerDialog(
                items = vaultItems,
                initialItem = activeViewerItem,
                viewModel = viewModel,
                onDismiss = { viewingItem = null },
                onUnhide = { target ->
                    if (vaultItems.size <= 1) viewingItem = null
                    viewModel.unhideMedia(listOf(target.id))
                },
                onDelete = { target ->
                    pendingDeleteIds = listOf(target.id)
                }
            )
        }
    }
}
