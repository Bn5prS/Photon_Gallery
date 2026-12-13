package com.inferno.gallery.ui
import com.inferno.gallery.data.MediaUriUtils
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.ButtonDefaults
import com.inferno.gallery.ui.theme.ShapeEdgeTop
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.components.DisplayAndSortBottomSheet
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.utils.popBackStackSafely

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.animate
import kotlinx.coroutines.Job
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.inferno.gallery.data.AlbumLayoutMode
import com.inferno.gallery.data.DockStyle
import com.inferno.gallery.data.DockPosition
import com.inferno.gallery.ui.utils.isWideScreen
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import com.inferno.gallery.ui.theme.EditorialPunchyHeadline
import com.inferno.gallery.ui.theme.mainScreenTitleStyle

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.os.Environment
import android.os.Build
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.compose.material3.TextButton
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Button
import com.inferno.gallery.ui.components.ExpressiveButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.runtime.LaunchedEffect
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.components.ExpressiveFilledIconButton
import com.inferno.gallery.ui.components.PhotonHeaderIconButton
import com.inferno.gallery.ui.components.PhotonBackButton
import com.inferno.gallery.ui.components.PhotonCloseButton
import com.inferno.gallery.ui.components.PhotonOverflowMenuButton
import androidx.compose.ui.input.pointer.pointerInput
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import java.io.File
import androidx.compose.runtime.rememberCoroutineScope
import com.inferno.gallery.data.SettingsRepository
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.stringResource
import com.inferno.gallery.R


@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainAppLayout(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onPhotoClick: (String, String?, String?) -> Unit,
    onCreateCollage: (List<String>) -> Unit = {},
    onCreateStitch: (List<String>) -> Unit = {},
    onOpenEditor: (String) -> Unit = {},
    onNavigateToVault: () -> Unit = {},
    onNavigateToCustomizeToolbars: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: GalleryViewModel = viewModel()
) {
    val settingsViewModel: SettingsViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        viewModelStoreOwner = LocalContext.current as androidx.lifecycle.ViewModelStoreOwner
    )
    val peopleViewModel: com.inferno.gallery.ui.people.PeopleViewModel = run {
        var cur = LocalContext.current
        while (cur is android.content.ContextWrapper) {
            if (cur is androidx.lifecycle.ViewModelStoreOwner) break
            cur = cur.baseContext
        }
        androidx.lifecycle.viewmodel.compose.viewModel(
            viewModelStoreOwner = cur as androidx.lifecycle.ViewModelStoreOwner
        )
    }
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    val selectedUris by viewModel.selectedUris.collectAsState()
    val photoStacksEnabled by viewModel.photoStacksEnabled.collectAsState()
    val photoStackIndex by viewModel.photoStackIndex.collectAsState()
    val selectedFilterIndex by viewModel.selectedFilterIndex.collectAsState()
    val selectionDockActions by viewModel.selectionDockActions.collectAsState()
    val isDragSelecting by viewModel.isDragSelecting.collectAsState()
    val viewMode by viewModel.viewMode.collectAsState()
    val timelineGroupBy by viewModel.timelineGroupBy.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val albumSortOrder by viewModel.albumSortOrder.collectAsState()
    val albumLayoutMode by viewModel.albumLayoutMode.collectAsState()
    val dockStyle by viewModel.dockStyle.collectAsState()
    val dockPosition by viewModel.dockPosition.collectAsState()
    val wideScreen = isWideScreen()
    val showVideosInDock by viewModel.showVideosInDock.collectAsState()
    val pillLabelMode by viewModel.pillLabelMode.collectAsState()
    val defaultStartupTab by settingsViewModel.defaultStartupTab.collectAsState()
    val initialStartDestination = remember {
        SettingsRepository.sanitizeStartupTab(defaultStartupTab, showVideosInDock)
    }
    val nestedNavController = rememberNavController()

    var showMenu by remember { mutableStateOf(false) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var showDisplaySortSheet by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }
    val navBackStackEntry by nestedNavController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: initialStartDestination

    LaunchedEffect(currentRoute) {
        viewModel.setTopBarCollapsed(false)
    }


    val rawAlbumName = navBackStackEntry?.arguments?.getString("bucketName")
    val albumNameArg = remember(rawAlbumName) { rawAlbumName?.let { try { android.net.Uri.decode(it) } catch (e: Exception) { it } } }
    var showAlbumOptionsMenu by remember { mutableStateOf(false) }
    var showRenameAlbumDialog by remember { mutableStateOf(false) }
    var showFilterAlbumSheet by remember { mutableStateOf(false) }
    val albumMediaFilter by viewModel.albumMediaFilter.collectAsState()
    val trashCount by viewModel.trashCount.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    var selectedUrisToDelete by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var showTrashRestoreConfirmDialog by remember { mutableStateOf(false) }
    var showTrashDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showEmptyTrashConfirmDialog by remember { mutableStateOf(false) }

    // Collect toast events from ViewModel
    LaunchedEffect(Unit) {
        viewModel.toastEvent.collect { message ->
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val onboardingV210Completed by viewModel.onboardingV210Completed.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    fun checkPhotosPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
             ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun checkVideosPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
             ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun checkAllFilesPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    var photosGranted by remember { mutableStateOf(checkPhotosPermission()) }
    var videosGranted by remember { mutableStateOf(checkVideosPermission()) }
    var allFilesGranted by remember { mutableStateOf(checkAllFilesPermission()) }
    var hasRequestedMediaOnce by remember { mutableStateOf(false) }

    val triggerSync = {
        viewModel.runFastInitialSync()
        val syncWorkRequest = OneTimeWorkRequestBuilder<com.inferno.gallery.workers.MediaSyncWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "MediaSyncWorker",
            androidx.work.ExistingWorkPolicy.REPLACE,
            syncWorkRequest
        )
    }

    fun updatePermissionStates() {
        val wasMediaGranted = photosGranted
        photosGranted = checkPhotosPermission()
        videosGranted = checkVideosPermission()
        allFilesGranted = checkAllFilesPermission()
        if (!wasMediaGranted && photosGranted) {
            viewModel.runFastInitialSync()
            triggerSync()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                updatePermissionStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val intentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        updatePermissionStates()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        updatePermissionStates()
    }

    var pendingTrashUris by remember { mutableStateOf<List<String>>(emptyList()) }

    val trashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val selected = pendingTrashUris.ifEmpty { viewModel.selectedUris.value.toList() }
            viewModel.trashSelectedMedia(selected)
            viewModel.clearSelection()
        }
        pendingTrashUris = emptyList()
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val selected = pendingTrashUris.ifEmpty { viewModel.selectedUris.value.toList() }
            viewModel.restoreSelectedMedia(selected)
            viewModel.clearSelection()
        }
        pendingTrashUris = emptyList()
    }

    val permanentDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val selected = pendingTrashUris.ifEmpty { viewModel.selectedUris.value.toList() }
            viewModel.deleteSelectedMediaFromDb(selected)
            viewModel.clearSelection()
        }
        pendingTrashUris = emptyList()
    }

    val hasRequiredPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        photosGranted && videosGranted
    } else {
        photosGranted
    }
    
    if (onboardingV210Completed == null) {
        Box(modifier = modifier.fillMaxSize().background(Color.Black))
        return
    }

    var onboardingFinishedLocally by rememberSaveable { mutableStateOf(false) }
    val showOnboardingFlow = (onboardingV210Completed == false && !onboardingFinishedLocally)

    if (showOnboardingFlow || !hasRequiredPermissions) {
        val initialStep = if (hasRequiredPermissions && showOnboardingFlow) 1 else 0
        PermissionOnboardingScreen(
            photosGranted = photosGranted,
            videosGranted = videosGranted,
            allFilesGranted = allFilesGranted,
            initialStep = initialStep,
            onGrantMediaClick = {
                val activity = context as? android.app.Activity
                val showRationale = activity?.let {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_MEDIA_IMAGES) ||
                        androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_MEDIA_VIDEO)
                    } else {
                        androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                } ?: true

                if (hasRequestedMediaOnce && !photosGranted && !showRationale) {
                    Toast.makeText(context, resources.getString(R.string.toast_perms_denied_settings), Toast.LENGTH_LONG).show()
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    intentLauncher.launch(intent)
                } else {
                    hasRequestedMediaOnce = true
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_MEDIA_IMAGES,
                                Manifest.permission.READ_MEDIA_VIDEO,
                                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                            )
                        )
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_MEDIA_IMAGES,
                                Manifest.permission.READ_MEDIA_VIDEO
                            )
                        )
                    } else {
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                        )
                    }
                }
            },
            onGrantAllFilesClick = {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                intentLauncher.launch(intent)
            },
            onContinueClick = {
                onboardingFinishedLocally = true
                viewModel.completeOnboarding()
                viewModel.runFastInitialSync()
                triggerSync()
            },
            settingsViewModel = settingsViewModel,
            modifier = modifier
        )
        return
    }

    val isHomeScreen = currentRoute == "photos" || currentRoute == null
    val isCollapsibleTopBarActive = isHomeScreen && !isSelectionMode

    var topBarOffsetY by remember { mutableFloatStateOf(0f) }
    var topBarHeightPx by remember { mutableFloatStateOf(0f) }
    var topBarAnimationJob by remember { mutableStateOf<Job?>(null) }
    var lastScrollDelta by remember { mutableFloatStateOf(0f) }

    val nestedScrollConnection = remember(isCollapsibleTopBarActive, topBarHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!isCollapsibleTopBarActive || topBarHeightPx <= 0f) return Offset.Zero

                val delta = available.y

                // Only cancel animation and track offset when the user is actively dragging
                if (source == NestedScrollSource.UserInput) {
                    topBarAnimationJob?.cancel()
                    topBarAnimationJob = null
                    lastScrollDelta = delta

                    val prevOffset = topBarOffsetY
                    val newOffset = (prevOffset + delta).coerceIn(-topBarHeightPx, 0f)
                    topBarOffsetY = newOffset

                    // Consume the delta used to collapse or expand the top bar
                    val consumedY = newOffset - prevOffset
                    return Offset(0f, consumedY)
                }

                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!isCollapsibleTopBarActive || topBarHeightPx <= 0f) return Offset.Zero
                // If user drags down when at top of list or overscrolling, expand top bar
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    lastScrollDelta = available.y
                    val prevOffset = topBarOffsetY
                    val newOffset = (prevOffset + available.y).coerceIn(-topBarHeightPx, 0f)
                    topBarOffsetY = newOffset
                    return Offset(0f, newOffset - prevOffset)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!isCollapsibleTopBarActive || topBarHeightPx <= 0f) return Velocity.Zero

                val velocityY = available.y
                val targetOffset = when {
                    // Swiping down (positive velocity) -> bring top bar back!
                    velocityY > 150f -> 0f
                    // Swiping up (negative velocity) -> hide top bar!
                    velocityY < -150f -> -topBarHeightPx
                    // Moderate drag direction
                    lastScrollDelta > 8f -> 0f // User dragged down -> expand
                    lastScrollDelta < -8f -> -topBarHeightPx // User dragged up -> collapse
                    // Low velocity or micro-drag release: snap to nearest state
                    topBarOffsetY > -topBarHeightPx * 0.5f -> 0f
                    else -> -topBarHeightPx
                }

                if (topBarOffsetY != targetOffset) {
                    topBarAnimationJob?.cancel()
                    topBarAnimationJob = coroutineScope.launch {
                        animate(
                            initialValue = topBarOffsetY,
                            targetValue = targetOffset,
                            animationSpec = MotionTokens.snappySpring()
                        ) { value, _ ->
                            topBarOffsetY = value
                        }
                    }
                }
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(isCollapsibleTopBarActive) {
        if (!isCollapsibleTopBarActive && topBarOffsetY != 0f) {
            topBarAnimationJob?.cancel()
            topBarOffsetY = 0f
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.isTopBarCollapsed.collect { collapsed ->
            if (!collapsed && topBarOffsetY != 0f) {
                topBarAnimationJob?.cancel()
                topBarAnimationJob = coroutineScope.launch {
                    animate(
                        initialValue = topBarOffsetY,
                        targetValue = 0f,
                        animationSpec = MotionTokens.snappySpring()
                    ) { value, _ ->
                        topBarOffsetY = value
                    }
                }
            }
        }
    }

    val isMainScreen = currentRoute == "photos" || currentRoute == "videos" || currentRoute == "albums" || currentRoute == "collections" || currentRoute == "search" || currentRoute == null
    val isAlbumScreen = currentRoute == "album/{bucketName}"

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            if (isMainScreen || isAlbumScreen) {
                val isTopBarCollapsed by viewModel.isTopBarCollapsed.collectAsState()
                val topBarColor by animateColorAsState(
                    targetValue = when {
                        isSelectionMode -> MaterialTheme.colorScheme.surfaceContainerHigh
                        isTopBarCollapsed -> MaterialTheme.colorScheme.surfaceContainer
                        else -> MaterialTheme.colorScheme.surface
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "topBarColor"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationY = if (isCollapsibleTopBarActive) topBarOffsetY else 0f
                            alpha = if (isCollapsibleTopBarActive && topBarHeightPx > 0f) {
                                (1f + topBarOffsetY / (topBarHeightPx * 0.7f)).coerceIn(0f, 1f)
                            } else 1f
                        }
                        .background(topBarColor)
                        .statusBarsPadding()
                        .onGloballyPositioned { coords ->
                            if (coords.size.height > 0) {
                                topBarHeightPx = coords.size.height.toFloat()
                            }
                        }
                ) {
                    if (isSelectionMode) {
                        Surface(
                            color = topBarColor,
                            shadowElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PhotonCloseButton(
                                    onClick = { viewModel.clearSelection() },
                                    contentDescription = stringResource(R.string.cd_clear_selection)
                                )
                                val selectionCount = selectedUris.size
                                var lastCountChangeTime by remember { mutableLongStateOf(0L) }
                                var isRapidUpdate by remember { mutableStateOf(false) }

                                LaunchedEffect(selectionCount) {
                                    val now = android.os.SystemClock.uptimeMillis()
                                    isRapidUpdate = (now - lastCountChangeTime) < 180L
                                    lastCountChangeTime = now
                                }

                                Row(
                                    modifier = Modifier
                                        .padding(start = 16.dp)
                                        .weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AnimatedContent(
                                        targetState = selectionCount,
                                        transitionSpec = {
                                            if (isDragSelecting || isRapidUpdate) {
                                                EnterTransition.None togetherWith ExitTransition.None
                                            } else {
                                                val direction = if (targetState > initialState) 1 else -1
                                                (slideInVertically(animationSpec = tween(120, easing = FastOutSlowInEasing)) { (it * 0.35f).toInt() * -direction } +
                                                        fadeIn(animationSpec = tween(100))) togetherWith
                                                        (slideOutVertically(animationSpec = tween(90, easing = FastOutSlowInEasing)) { (it * 0.35f).toInt() * direction } +
                                                                fadeOut(animationSpec = tween(70)))
                                            }
                                        },
                                        label = "selectionCountNumber"
                                    ) { count ->
                                        Text(
                                            text = count.toString(),
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    Text(
                                        text = stringResource(R.string.selection_selected_label),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Surface(
                                    onClick = { viewModel.toggleSelectAll() },
                                    shape = ShapeFull,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_select_all),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.action_select_all),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    } else if (currentRoute == "album/{bucketName}") {
                        Surface(
                            color = topBarColor,
                            shadowElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PhotonBackButton(
                                    onClick = { nestedNavController.popBackStackSafely() }
                                )
                                val friendlyTitle = when {
                                    albumNameArg == "search_text" -> stringResource(R.string.album_title_search_results)
                                    albumNameArg == "search_smart" -> stringResource(R.string.album_title_semantic_matches)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.MEDIA_TYPE_RAW -> stringResource(R.string.mode_raw)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.MEDIA_TYPE_PANORAMAS -> stringResource(R.string.mode_panoramas)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.MEDIA_TYPE_SLOW_MO -> stringResource(R.string.mode_slow_mo)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.MEDIA_TYPE_ANIMATIONS -> stringResource(R.string.mode_animations)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.MEDIA_TYPE_NIGHT -> stringResource(R.string.mode_night)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.MEDIA_TYPE_PHOTO_SPHERE -> stringResource(R.string.mode_photo_sphere)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.MEDIA_TYPE_PORTRAIT -> stringResource(R.string.mode_portrait)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.MEDIA_TYPE_MACRO -> stringResource(R.string.mode_macro)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.MEDIA_TYPE_TIMELAPSE -> stringResource(R.string.mode_timelapse)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.DOC_BOOKS_MAGAZINES -> stringResource(R.string.doc_books_magazines)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.DOC_EVENTS -> stringResource(R.string.doc_events)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.DOC_IDS -> stringResource(R.string.doc_ids)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.DOC_NOTES -> stringResource(R.string.doc_notes)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.DOC_PAYMENTS -> stringResource(R.string.doc_payments)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.DOC_RECEIPTS -> stringResource(R.string.doc_receipts)
                                    albumNameArg == com.inferno.gallery.data.BucketNames.DOC_SOCIAL -> stringResource(R.string.doc_social)
                                    albumNameArg?.startsWith("place:") == true -> albumNameArg.removePrefix("place:")
                                    else -> albumNameArg ?: stringResource(R.string.nav_album_fallback)
                                }
                                Text(
                                    friendlyTitle,
                                    style = MaterialTheme.typography.headlineMedium,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .padding(start = 16.dp, end = 8.dp)
                                        .weight(1f)
                                )

                                val isTrashAlbum = albumNameArg == com.inferno.gallery.data.BucketNames.TRASH
                                val canRenameAlbum = remember(albumNameArg) {
                                    com.inferno.gallery.data.BucketNames.isRenameableAlbum(albumNameArg)
                                }
                                val canFilterAlbum = remember(albumNameArg) {
                                    com.inferno.gallery.data.BucketNames.supportsAlbumMediaFilter(albumNameArg)
                                }

                                if (isTrashAlbum) {
                                    if (trashCount > 0) {
                                        Surface(
                                            onClick = { showEmptyTrashConfirmDialog = true },
                                            shape = ShapeFull,
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(end = 4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = stringResource(R.string.action_empty_trash),
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    // Active filter pill indicator
                                    if (canFilterAlbum && albumMediaFilter != com.inferno.gallery.data.AlbumMediaFilter.ALL) {
                                        Surface(
                                            onClick = { showFilterAlbumSheet = true },
                                            shape = ShapeFull,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier
                                                .padding(end = 4.dp)
                                                .height(28.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(albumMediaFilter.labelRes),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                                )
                                                Icon(
                                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                                    contentDescription = stringResource(R.string.cd_clear_filter),
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable { viewModel.setAlbumMediaFilter(com.inferno.gallery.data.AlbumMediaFilter.ALL) }
                                                )
                                            }
                                        }
                                    }

                                    // 3-dot overflow options menu
                                    if (canRenameAlbum || canFilterAlbum) {
                                        Box {
                                            IconButton(
                                                onClick = { showAlbumOptionsMenu = true },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_more_vert),
                                                    contentDescription = stringResource(R.string.cd_album_options),
                                                    tint = MaterialTheme.colorScheme.onSurface
                                                )
                                            }

                                            DropdownMenu(
                                                expanded = showAlbumOptionsMenu,
                                                onDismissRequest = { showAlbumOptionsMenu = false },
                                                shape = ShapeExtraLarge,
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                            ) {
                                                if (canRenameAlbum) {
                                                    DropdownMenuItem(
                                                        text = { Text(stringResource(R.string.action_rename_album), style = MaterialTheme.typography.bodyMedium) },
                                                        leadingIcon = {
                                                            Icon(
                                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_edit),
                                                                contentDescription = null,
                                                                modifier = Modifier.size(IconSizeTokens.M)
                                                            )
                                                        },
                                                        onClick = {
                                                            showAlbumOptionsMenu = false
                                                            showRenameAlbumDialog = true
                                                        }
                                                    )
                                                    if (canFilterAlbum) {
                                                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                                    }
                                                }

                                                if (canFilterAlbum) {
                                                    DropdownMenuItem(
                                                        text = {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.SpaceBetween
                                                            ) {
                                                                Text(stringResource(R.string.action_filter_album), style = MaterialTheme.typography.bodyMedium)
                                                                if (albumMediaFilter != com.inferno.gallery.data.AlbumMediaFilter.ALL) {
                                                                    Text(
                                                                        text = albumMediaFilter.label,
                                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                                        color = MaterialTheme.colorScheme.primary,
                                                                        modifier = Modifier.padding(start = 8.dp)
                                                                    )
                                                                }
                                                            }
                                                        },
                                                        leadingIcon = {
                                                            Icon(
                                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_tune),
                                                                contentDescription = null,
                                                                modifier = Modifier.size(IconSizeTokens.M)
                                                            )
                                                        },
                                                        onClick = {
                                                            showAlbumOptionsMenu = false
                                                            showFilterAlbumSheet = true
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            color = topBarColor,
                            shadowElevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val titleText = when (currentRoute) {
                                    "photos" -> stringResource(R.string.nav_photos)
                                    "videos" -> stringResource(R.string.album_videos)
                                    "albums" -> stringResource(R.string.nav_albums)
                                    "collections" -> stringResource(R.string.nav_collections)
                                    "search" -> stringResource(R.string.nav_search)
                                    else -> stringResource(R.string.app_name)
                                }
                                Text(
                                    titleText,
                                    style = mainScreenTitleStyle(),
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    if (currentRoute == "albums") {
                                        PhotonHeaderIconButton(
                                            onClick = { showCreateAlbumDialog = true }
                                        ) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_create_new_folder),
                                                contentDescription = stringResource(R.string.new_album),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    if (currentRoute == "photos" || currentRoute == "videos" || currentRoute == "albums" || currentRoute == null) {
                                        PhotonHeaderIconButton(
                                            onClick = { showDisplaySortSheet = true }
                                        ) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_sort),
                                                contentDescription = stringResource(R.string.menu_view_mode) + " & " + stringResource(R.string.menu_sort_order),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    if (currentRoute == "photos" || currentRoute == "videos" || currentRoute == "albums" || currentRoute == "collections" || currentRoute == "search" || currentRoute == null) {
                                        PhotonHeaderIconButton(
                                            onClick = {
                                                nestedNavController.navigate("settings") {
                                                    launchSingleTop = true
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_settings),
                                                contentDescription = stringResource(R.string.settings_title),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            val isFastScrolling by viewModel.isFastScrolling.collectAsState()
            val isDockVisible = isMainScreen && !isSelectionMode && !isFastScrolling
            AnimatedVisibility(
                visible = isDockVisible,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it })
            ) {
                val onNavigateToPhotos = {
                    if (nestedNavController.currentDestination?.route == "photos") {
                        viewModel.triggerPhotosScrollToTop()
                    } else {
                        nestedNavController.navigate("photos") {
                            popUpTo(nestedNavController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
                val onNavigateToVideos = {
                    if (nestedNavController.currentDestination?.route == "videos") {
                        viewModel.triggerVideosScrollToTop()
                    } else {
                        nestedNavController.navigate("videos") {
                            popUpTo(nestedNavController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
                val onNavigateToAlbums = {
                    if (nestedNavController.currentDestination?.route == "albums") {
                        viewModel.triggerAlbumsScrollToTop()
                    } else {
                        nestedNavController.navigate("albums") {
                            popUpTo(nestedNavController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
                val onNavigateToCollections = {
                    if (nestedNavController.currentDestination?.route == "collections") {
                        viewModel.triggerCollectionsScrollToTop()
                    } else {
                        nestedNavController.navigate("collections") {
                            popUpTo(nestedNavController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
                val onNavigateToSearch = {
                    nestedNavController.navigate("search") {
                        popUpTo(nestedNavController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                if (dockStyle == DockStyle.PILL) {
                    val effectivePos = if (wideScreen) dockPosition else DockPosition.BOTTOM_CENTER
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(
                                start = if (effectivePos == DockPosition.BOTTOM_LEFT) 24.dp else 16.dp,
                                end = if (effectivePos == DockPosition.BOTTOM_RIGHT) 24.dp else 16.dp,
                                bottom = 14.dp
                            ),
                        contentAlignment = when (effectivePos) {
                            DockPosition.BOTTOM_LEFT -> Alignment.BottomStart
                            DockPosition.BOTTOM_CENTER -> Alignment.BottomCenter
                            DockPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                        }
                    ) {
                        FloatingNavigationPill(
                            currentRoute = currentRoute,
                            showVideosTab = showVideosInDock,
                            labelMode = pillLabelMode,
                            pillAlignment = when (effectivePos) {
                                DockPosition.BOTTOM_LEFT -> Alignment.CenterStart
                                DockPosition.BOTTOM_CENTER -> Alignment.Center
                                DockPosition.BOTTOM_RIGHT -> Alignment.CenterEnd
                            },
                            onNavigateToPhotos = onNavigateToPhotos,
                            onNavigateToVideos = onNavigateToVideos,
                            onNavigateToAlbums = onNavigateToAlbums,
                            onNavigateToCollections = onNavigateToCollections,
                            onNavigateToSearch = onNavigateToSearch
                        )
                    }
                } else {
                    FullWidthNavigationBar(
                        currentRoute = currentRoute,
                        showVideosTab = showVideosInDock,
                        onNavigateToPhotos = onNavigateToPhotos,
                        onNavigateToVideos = onNavigateToVideos,
                        onNavigateToAlbums = onNavigateToAlbums,
                        onNavigateToCollections = onNavigateToCollections,
                        onNavigateToSearch = onNavigateToSearch
                    )
                }
            }
        }
    ) { innerPadding ->
        val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val targetBottomPadding = if (isSelectionMode) {
            76.dp + navBarBottomInset
        } else {
            innerPadding.calculateBottomPadding()
        }
        val animatedBottomPadding by animateDpAsState(
            targetValue = targetBottomPadding.coerceAtLeast(0.dp),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "scaffoldBottomPadding"
        )
        val layoutDirection = LocalLayoutDirection.current
        val effectivePadding = PaddingValues(
            start = innerPadding.calculateStartPadding(layoutDirection).coerceAtLeast(0.dp),
            top = innerPadding.calculateTopPadding().coerceAtLeast(0.dp),
            end = innerPadding.calculateEndPadding(layoutDirection).coerceAtLeast(0.dp),
            bottom = animatedBottomPadding.coerceAtLeast(0.dp)
        )
        val navigateToSettingsSection: (String) -> Unit = { nextSection ->
            val currentSection = nestedNavController.currentBackStackEntry
                ?.arguments
                ?.getString("section")
                ?.let { raw -> try { android.net.Uri.decode(raw) } catch (_: Exception) { raw } }
            if (currentSection != nextSection) {
                nestedNavController.navigate("settings/${android.net.Uri.encode(nextSection)}")
            }
        }
        NavHost(
            navController = nestedNavController,
            startDestination = initialStartDestination,
            enterTransition = { getEnterTransition(initialState.destination.route, targetState.destination.route) },
            exitTransition = { getExitTransition(initialState.destination.route, targetState.destination.route) },
            popEnterTransition = { getEnterTransition(initialState.destination.route, targetState.destination.route) },
            popExitTransition = { getExitTransition(initialState.destination.route, targetState.destination.route) }
        ) {
            composable("photos") {
                GalleryScreen(
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onPhotoClick = onPhotoClick,
                    viewModel = viewModel,
                    contentPadding = effectivePadding,
                    isMainTab = true,
                    topBarCollapseFractionProvider = {
                        if (isCollapsibleTopBarActive && topBarHeightPx > 0f) {
                            (-topBarOffsetY / topBarHeightPx).coerceIn(0f, 1f)
                        } else 0f
                    },
                    onNavigateToSettings = {
                        nestedNavController.navigate("settings") {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable("videos") {
                GalleryScreen(
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onPhotoClick = onPhotoClick,
                    viewModel = viewModel,
                    contentPadding = effectivePadding,
                    bucketName = com.inferno.gallery.data.BucketNames.VIDEOS,
                    isMainTab = true,
                    topBarCollapseFractionProvider = {
                        if (isCollapsibleTopBarActive && topBarHeightPx > 0f) {
                            (-topBarOffsetY / topBarHeightPx).coerceIn(0f, 1f)
                        } else 0f
                    },
                    onNavigateToSettings = {
                        nestedNavController.navigate("settings") {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(
                route = "albums",
                enterTransition = {
                    when {
                        initialState.destination.route?.startsWith("album/") == true -> albumClosePopEnterTransition()
                        initialState.destination.route == "all_albums" || initialState.destination.route == "pinned_albums" -> subScreenPopEnterTransition()
                        else -> getEnterTransition(initialState.destination.route, targetState.destination.route)
                    }
                },
                exitTransition = {
                    when {
                        targetState.destination.route?.startsWith("album/") == true -> albumOpenExitTransition()
                        targetState.destination.route == "all_albums" || targetState.destination.route == "pinned_albums" -> subScreenExitTransition()
                        else -> getExitTransition(initialState.destination.route, targetState.destination.route)
                    }
                },
                popEnterTransition = {
                    when {
                        initialState.destination.route?.startsWith("album/") == true -> albumClosePopEnterTransition()
                        initialState.destination.route == "all_albums" || initialState.destination.route == "pinned_albums" -> subScreenPopEnterTransition()
                        else -> getEnterTransition(initialState.destination.route, targetState.destination.route)
                    }
                },
                popExitTransition = {
                    when {
                        targetState.destination.route?.startsWith("album/") == true -> albumOpenExitTransition()
                        targetState.destination.route == "all_albums" || targetState.destination.route == "pinned_albums" -> subScreenExitTransition()
                        else -> getExitTransition(initialState.destination.route, targetState.destination.route)
                    }
                }
            ) {
                var pendingCoverAlbumName by remember { mutableStateOf<String?>(null) }
                val pickCoverLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        val albumName = pendingCoverAlbumName
                        if (albumName != null) {
                            viewModel.setAlbumCustomCover(albumName, uri.toString())
                        }
                    }
                    pendingCoverAlbumName = null
                }

                AlbumsScreen(
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = this,
                    viewModel = viewModel,
                    contentPadding = effectivePadding,
                    onAlbumClick = { bucketName -> 
                        viewModel.resetGridScrollPosition(bucketName)
                        viewModel.setBucket(bucketName)
                        val encoded = android.net.Uri.encode(bucketName)
                        nestedNavController.navigate("album/$encoded")
                    },
                    onNavigateToVault = onNavigateToVault,
                    onNavigateToDuplicateCleaner = { nestedNavController.navigate("duplicate_cleaner") },
                    onNavigateToPhotoMap = { nestedNavController.navigate("photo_map") },
                    onNavigateToPlacesList = { nestedNavController.navigate("places_list") },
                    onNavigateToPeople = { nestedNavController.navigate("people_list") },
                    onPersonClick = { personId -> nestedNavController.navigate("person_detail/$personId") },
                    onNavigateToAllAlbums = { nestedNavController.navigate("all_albums") },
                    onNavigateToPinnedAlbums = { nestedNavController.navigate("pinned_albums") },
                    onCreateCollage = onCreateCollage,
                    onCreateStitch = onCreateStitch,
                    onOpenEditor = onOpenEditor,
                    onChangeCover = { albumName ->
                        pendingCoverAlbumName = albumName
                        pickCoverLauncher.launch(
                            androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onDeleteCover = { albumName ->
                        viewModel.removeAlbumCustomCover(albumName)
                    }
                )
            }

            composable(
                route = "collections",
                enterTransition = {
                    val from = initialState.destination.route
                    if (from in listOf("places_list", "photo_map", "duplicate_cleaner", "people_list", "people") ||
                        from?.startsWith("person") == true ||
                        from?.startsWith("album/") == true
                    ) {
                        collectionsSubScreenPopEnterTransition()
                    } else {
                        getEnterTransition(from, targetState.destination.route)
                    }
                },
                exitTransition = {
                    val to = targetState.destination.route
                    if (to in listOf("places_list", "photo_map", "duplicate_cleaner", "people_list", "people") ||
                        to?.startsWith("person") == true ||
                        to?.startsWith("album/") == true
                    ) {
                        collectionsSubScreenExitTransition()
                    } else {
                        getExitTransition(initialState.destination.route, to)
                    }
                },
                popEnterTransition = {
                    val from = initialState.destination.route
                    if (from in listOf("places_list", "photo_map", "duplicate_cleaner", "people_list", "people") ||
                        from?.startsWith("person") == true ||
                        from?.startsWith("album/") == true
                    ) {
                        collectionsSubScreenPopEnterTransition()
                    } else {
                        getEnterTransition(from, targetState.destination.route)
                    }
                },
                popExitTransition = {
                    val to = targetState.destination.route
                    if (to in listOf("places_list", "photo_map", "duplicate_cleaner", "people_list", "people") ||
                        to?.startsWith("person") == true ||
                        to?.startsWith("album/") == true
                    ) {
                        collectionsSubScreenExitTransition()
                    } else {
                        getExitTransition(initialState.destination.route, to)
                    }
                }
            ) {
                CollectionsScreen(
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = this,
                    viewModel = viewModel,
                    contentPadding = effectivePadding,
                    onAlbumClick = { bucketName ->
                        viewModel.resetGridScrollPosition(bucketName)
                        viewModel.setBucket(bucketName)
                        val encoded = android.net.Uri.encode(bucketName)
                        nestedNavController.navigate("album/$encoded")
                    },
                    onPersonClick = { personId -> nestedNavController.navigate("person_detail/$personId") },
                    onNavigateToVault = onNavigateToVault,
                    onNavigateToDuplicateCleaner = { nestedNavController.navigate("duplicate_cleaner") },
                    onNavigateToPhotoMap = { nestedNavController.navigate("photo_map") },
                    onNavigateToPlacesList = { nestedNavController.navigate("places_list") },
                    onNavigateToPeople = { nestedNavController.navigate("people_list") },
                    onCreateCollage = onCreateCollage,
                    onCreateStitch = onCreateStitch,
                    onOpenEditor = onOpenEditor
                )
            }
            
            composable(
                route = "places_list",
                enterTransition = {
                    if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                    else subScreenEnterTransition()
                },
                exitTransition = { subScreenExitTransition() },
                popEnterTransition = { subScreenPopEnterTransition() },
                popExitTransition = {
                    if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                    else subScreenPopExitTransition()
                }
            ) {
                PlacesListScreen(
                    viewModel = viewModel,
                    onNavigateUp = { nestedNavController.popBackStackSafely() },
                    onNavigateToMap = { nestedNavController.navigate("photo_map") },
                    onPlaceClick = { placeName ->
                        val target = if (placeName.startsWith("place:")) placeName else "place:$placeName"
                        val encoded = android.net.Uri.encode(target)
                        nestedNavController.navigate("album/$encoded")
                    }
                )
            }

            composable(
                route = "duplicate_cleaner",
                enterTransition = {
                    if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                    else subScreenEnterTransition()
                },
                exitTransition = { subScreenExitTransition() },
                popEnterTransition = { subScreenPopEnterTransition() },
                popExitTransition = {
                    if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                    else subScreenPopExitTransition()
                }
            ) {
                DuplicateCleanerScreen(
                    viewModel = viewModel,
                    onNavigateBack = { nestedNavController.popBackStackSafely() }
                )
            }

            composable(
                route = "people_list",
                enterTransition = {
                    if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                    else subScreenEnterTransition()
                },
                exitTransition = { subScreenExitTransition() },
                popEnterTransition = { subScreenPopEnterTransition() },
                popExitTransition = {
                    if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                    else subScreenPopExitTransition()
                }
            ) {
                com.inferno.gallery.ui.people.PeopleScreen(
                    onBack = { nestedNavController.popBackStackSafely() },
                    onPersonClick = { personId -> nestedNavController.navigate("person_detail/$personId") },
                    onStartScan = { settingsViewModel.startFaceIndexing() },
                    onNavigateToSettings = {
                        navigateToSettingsSection("Smart Search & OCR")
                    },
                    viewModel = peopleViewModel
                )
            }

            composable(
                route = "people",
                enterTransition = {
                    if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                    else subScreenEnterTransition()
                },
                exitTransition = { subScreenExitTransition() },
                popEnterTransition = { subScreenPopEnterTransition() },
                popExitTransition = {
                    if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                    else subScreenPopExitTransition()
                }
            ) {
                com.inferno.gallery.ui.people.PeopleScreen(
                    onBack = { nestedNavController.popBackStackSafely() },
                    onPersonClick = { personId -> nestedNavController.navigate("person_detail/$personId") },
                    onStartScan = { settingsViewModel.startFaceIndexing() },
                    onNavigateToSettings = {
                        navigateToSettingsSection("Smart Search & OCR")
                    },
                    viewModel = peopleViewModel
                )
            }

            composable(
                route = "person_detail/{personId}",
                arguments = listOf(
                    androidx.navigation.navArgument("personId") { type = androidx.navigation.NavType.LongType }
                ),
                enterTransition = {
                    if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                    else subScreenEnterTransition()
                },
                exitTransition = { subScreenExitTransition() },
                popEnterTransition = { subScreenPopEnterTransition() },
                popExitTransition = {
                    if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                    else subScreenPopExitTransition()
                }
            ) { backStackEntry ->
                val personId = backStackEntry.arguments?.getLong("personId") ?: return@composable
                com.inferno.gallery.ui.people.PersonDetailScreen(
                    personId = personId,
                    onBack = { nestedNavController.popBackStackSafely(backStackEntry) },
                    onMediaClick = { media -> onPhotoClick(media.id.toString(), "person:$personId", null) },
                    onCreateCollage = onCreateCollage,
                    onCreateStitch = onCreateStitch
                )
            }

            composable(
                route = "person/{personId}",
                arguments = listOf(
                    androidx.navigation.navArgument("personId") { type = androidx.navigation.NavType.LongType }
                ),
                enterTransition = {
                    if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                    else subScreenEnterTransition()
                },
                exitTransition = { subScreenExitTransition() },
                popEnterTransition = { subScreenPopEnterTransition() },
                popExitTransition = {
                    if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                    else subScreenPopExitTransition()
                }
            ) { backStackEntry ->
                val personId = backStackEntry.arguments?.getLong("personId") ?: return@composable
                com.inferno.gallery.ui.people.PersonDetailScreen(
                    personId = personId,
                    onBack = { nestedNavController.popBackStackSafely(backStackEntry) },
                    onMediaClick = { media -> onPhotoClick(media.id.toString(), "person:$personId", null) },
                    onCreateCollage = onCreateCollage,
                    onCreateStitch = onCreateStitch
                )
            }

            composable(
                route = "album/{bucketName}",
                enterTransition = {
                    if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                    else albumOpenEnterTransition()
                },
                exitTransition = { albumOpenExitTransition() },
                popEnterTransition = { albumClosePopEnterTransition() },
                popExitTransition = {
                    if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                    else albumClosePopExitTransition()
                }
            ) { backStackEntry ->
                val rawBucketName = backStackEntry.arguments?.getString("bucketName") ?: ""
                val bucketName = try { android.net.Uri.decode(rawBucketName) } catch (e: Exception) { rawBucketName }
                val openedFromCollections = remember(backStackEntry) {
                    nestedNavController.previousBackStackEntry?.destination?.route == "collections"
                }
                androidx.compose.runtime.key(bucketName) {
                    val albumContainerModifier = if (openedFromCollections) {
                        Modifier
                    } else {
                        with(sharedTransitionScope) {
                            Modifier.sharedBounds(
                                sharedContentState = rememberSharedContentState(key = "album_container_$bucketName"),
                                animatedVisibilityScope = this@composable,
                                enter = fadeIn(MotionTokens.fastEffectsSpec()),
                                exit = fadeOut(MotionTokens.fastEffectsSpec()),
                                resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.scaleToBounds(
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    alignment = Alignment.TopCenter
                                ),
                                clipInOverlayDuringTransition = OverlayClip(com.inferno.gallery.ui.theme.ShapeLargeIncreased),
                                boundsTransform = { _, _ -> MotionTokens.sharedElementSpring() }
                            )
                        }
                    }
                    val albumContentPadding = PaddingValues(
                        start = effectivePadding.calculateStartPadding(layoutDirection),
                        top = 0.dp,
                        end = effectivePadding.calculateEndPadding(layoutDirection),
                        bottom = effectivePadding.calculateBottomPadding()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = effectivePadding.calculateTopPadding())
                            .then(albumContainerModifier)
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        GalleryScreen(
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onPhotoClick = onPhotoClick,
                            viewModel = viewModel,
                            contentPadding = albumContentPadding,
                            bucketName = bucketName,
                            topBarCollapseFractionProvider = {
                                if (isCollapsibleTopBarActive && topBarHeightPx > 0f) {
                                    (-topBarOffsetY / topBarHeightPx).coerceIn(0f, 1f)
                                } else 0f
                            }
                        )
                    }
                }
            }
            composable("search") {
                SearchScreen(
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onPhotoClick = onPhotoClick,
                    viewModel = viewModel,
                    contentPadding = effectivePadding,
                    onAlbumClick = { bucketName ->
                        viewModel.resetGridScrollPosition(bucketName)
                        viewModel.setBucket(bucketName)
                        val encoded = android.net.Uri.encode(bucketName)
                        nestedNavController.navigate("album/$encoded")
                    },
                    onPersonClick = { personId ->
                        nestedNavController.navigate("person/$personId")
                    },
                    onOpenSmartSearchSettings = {
                        navigateToSettingsSection("Smart Search & OCR")
                    }
                )
            }
            composable(
                route = "settings",
                enterTransition = { subScreenEnterTransition() },
                exitTransition = { subScreenExitTransition() },
                popEnterTransition = { subScreenPopEnterTransition() },
                popExitTransition = { subScreenPopExitTransition() }
            ) { backStackEntry ->
                SettingsScreen(
                    contentPadding = PaddingValues(0.dp),
                    galleryViewModel = viewModel,
                    onBackClick = { nestedNavController.popBackStackSafely(backStackEntry) },
                    onNavigateToVault = onNavigateToVault,
                    activeSection = null,
                    onActiveSectionChange = { nextSection ->
                        if (nextSection != null) {
                            navigateToSettingsSection(nextSection)
                        }
                    }
                )
            }
            composable(
                route = "settings/{section}",
                arguments = listOf(
                    androidx.navigation.navArgument("section") {
                        type = androidx.navigation.NavType.StringType
                    }
                ),
                enterTransition = { subScreenEnterTransition() },
                exitTransition = { subScreenExitTransition() },
                popEnterTransition = { subScreenPopEnterTransition() },
                popExitTransition = { subScreenPopExitTransition() }
            ) { backStackEntry ->
                val rawSection = backStackEntry.arguments?.getString("section") ?: return@composable
                val decodedSection = try {
                    android.net.Uri.decode(rawSection)
                } catch (_: Exception) {
                    rawSection
                }
                SettingsScreen(
                    contentPadding = PaddingValues(0.dp),
                    galleryViewModel = viewModel,
                    onBackClick = { nestedNavController.popBackStackSafely(backStackEntry) },
                    onNavigateToVault = onNavigateToVault,
                    activeSection = decodedSection,
                    onActiveSectionChange = { nextSection ->
                        if (nextSection == null) {
                            nestedNavController.popBackStackSafely(backStackEntry)
                        } else {
                            navigateToSettingsSection(nextSection)
                        }
                    }
                )
            }


            composable(
                route = "photo_map",
                enterTransition = {
                    if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                    else subScreenEnterTransition()
                },
                exitTransition = { subScreenExitTransition() },
                popEnterTransition = { subScreenPopEnterTransition() },
                popExitTransition = {
                    if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                    else subScreenPopExitTransition()
                }
            ) {
                PhotoMapScreen(
                    galleryViewModel = viewModel,
                    onPhotoClick = onPhotoClick,
                    onBackClick = { nestedNavController.popBackStackSafely() }
                )
            }
            composable(
                route = "all_albums",
                enterTransition = { subScreenEnterTransition() },
                exitTransition = {
                    if (targetState.destination.route?.startsWith("album/") == true) albumOpenExitTransition()
                    else subScreenExitTransition()
                },
                popEnterTransition = {
                    if (initialState.destination.route?.startsWith("album/") == true) albumClosePopEnterTransition()
                    else subScreenPopEnterTransition()
                },
                popExitTransition = { subScreenPopExitTransition() }
            ) {
                var pendingCoverAlbumName by remember { mutableStateOf<String?>(null) }
                val pickCoverLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        val albumName = pendingCoverAlbumName
                        if (albumName != null) {
                            viewModel.setAlbumCustomCover(albumName, uri.toString())
                        }
                    }
                    pendingCoverAlbumName = null
                }
                AllAlbumsScreen(
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = this,
                    galleryViewModel = viewModel,
                    onBackClick = { nestedNavController.popBackStackSafely() },
                    onAlbumClick = { bucketName -> 
                        viewModel.resetGridScrollPosition(bucketName)
                        viewModel.setBucket(bucketName)
                        val encoded = android.net.Uri.encode(bucketName)
                        nestedNavController.navigate("album/$encoded")
                    },
                    onChangeCover = { bucketName -> 
                        pendingCoverAlbumName = bucketName
                        pickCoverLauncher.launch(
                            androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onDeleteCover = { bucketName ->
                        viewModel.removeAlbumCustomCover(bucketName)
                    }
                )
            }
            composable(
                route = "pinned_albums",
                enterTransition = { subScreenEnterTransition() },
                exitTransition = {
                    if (targetState.destination.route?.startsWith("album/") == true) albumOpenExitTransition()
                    else subScreenExitTransition()
                },
                popEnterTransition = {
                    if (initialState.destination.route?.startsWith("album/") == true) albumClosePopEnterTransition()
                    else subScreenPopEnterTransition()
                },
                popExitTransition = { subScreenPopExitTransition() }
            ) {
                var pendingCoverAlbumName by remember { mutableStateOf<String?>(null) }
                val pickCoverLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        val albumName = pendingCoverAlbumName
                        if (albumName != null) {
                            viewModel.setAlbumCustomCover(albumName, uri.toString())
                        }
                    }
                    pendingCoverAlbumName = null
                }
                PinnedAlbumsScreen(
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = this,
                    galleryViewModel = viewModel,
                    onBackClick = { nestedNavController.popBackStackSafely() },
                    onAlbumClick = { bucketName ->
                        viewModel.resetGridScrollPosition(bucketName)
                        viewModel.setBucket(bucketName)
                        val encoded = android.net.Uri.encode(bucketName)
                        nestedNavController.navigate("album/$encoded")
                    },
                    onChangeCover = { bucketName ->
                        pendingCoverAlbumName = bucketName
                        pickCoverLauncher.launch(
                            androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onDeleteCover = { bucketName ->
                        viewModel.removeAlbumCustomCover(bucketName)
                    }
                )
            }
        }

        // Selection Mode SplitButton Overlay
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = slideInVertically(MotionTokens.gentleSpring()) { it } + fadeIn(MotionTokens.gentleSpring()),
                exit = slideOutVertically(MotionTokens.gentleSpring()) { it } + fadeOut(MotionTokens.gentleSpring()),
                modifier = Modifier
                    .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp)
            ) {
            var expanded by remember { mutableStateOf(false) }
            var showMoveSheet by remember { mutableStateOf(false) }
            var pendingVaultHideAction by remember { mutableStateOf<(() -> Unit)?>(null) }

            pendingVaultHideAction?.let { action ->
                com.inferno.gallery.ui.vault.VaultPinVerifyDialog(
                    vaultAuthManager = viewModel.vaultAuthManager,
                    onVerified = {
                        pendingVaultHideAction = null
                        action()
                    },
                    onDismiss = { pendingVaultHideAction = null }
                )
            }
            var showCopySheet by remember { mutableStateOf(false) }

            var showMultiDeleteConfirmDialog by remember { mutableStateOf(false) }
            val confirmDeleteEnabled by viewModel.settingsRepository.confirmDeleteEnabledFlow.collectAsState(initial = true)
            
            if (showMoveSheet) {
                androidx.compose.material3.ModalBottomSheet(
                    onDismissRequest = { showMoveSheet = false },
                    shape = ShapeEdgeTop,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    var isBrowsingStorage by remember { mutableStateOf(false) }
                    val albums by viewModel.allAlbums.collectAsState()

                    if (!isBrowsingStorage) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .padding(bottom = 24.dp)
                        ) {
                            Text(
                                stringResource(R.string.sheet_move_to_album),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            val moveItemsText = if (selectedUris.size == 1) {
                                stringResource(R.string.media_count_single, 1)
                            } else {
                                stringResource(R.string.media_count_multiple, selectedUris.size)
                            }
                            val moveAlbumsText = if (albums.size == 1) {
                                stringResource(R.string.album_count_one)
                            } else {
                                stringResource(R.string.album_count_many, albums.size)
                            }
                            Text(
                                stringResource(R.string.album_picker_subtitle, moveItemsText, moveAlbumsText),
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
                                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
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

                            androidx.compose.foundation.lazy.LazyColumn(
                                modifier = Modifier.heightIn(max = 400.dp)
                            ) {
                                items(albums.size) { index ->
                                    val album = albums[index]
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                showMoveSheet = false
                                                viewModel.moveSelectedMedia(album.bucketName)
                                            }
                                            .padding(vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        coil3.compose.AsyncImage(
                                            model = album.coverUri,
                                            contentDescription = album.bucketName,
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(ShapeMedium)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                album.bucketName,
                                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                                            )
                                            Text(
                                                if (album.itemCount == 1) {
                                                    stringResource(R.string.media_count_single, 1)
                                                } else {
                                                    stringResource(R.string.media_count_multiple, album.itemCount)
                                                },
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
                            val storageRoot = remember { android.os.Environment.getExternalStorageDirectory() }
                            var currentBrowsingDirectory by remember { mutableStateOf(storageRoot) }
                            var subdirectories by remember { mutableStateOf<List<java.io.File>>(emptyList()) }
                            var showCreateFolderDialog by remember { mutableStateOf(false) }
                            var newFolderName by remember { mutableStateOf("") }
                            var refreshTrigger by remember { mutableStateOf(0) }

                            LaunchedEffect(currentBrowsingDirectory, refreshTrigger) {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    subdirectories = currentBrowsingDirectory.listFiles()
                                        ?.filter { it.isDirectory && !it.name.startsWith(".") }
                                        ?.sortedBy { it.name.lowercase() }
                                        ?: emptyList()
                                }
                            }

                            if (showCreateFolderDialog) {
                                com.inferno.gallery.ui.components.PhotonDialog(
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
                                            val newDir = java.io.File(currentBrowsingDirectory, newFolderName.trim())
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
                                        androidx.compose.material3.OutlinedTextField(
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
                                androidx.compose.material3.FilledTonalIconButton(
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
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                                    modifier = Modifier.weight(1f)
                                )
                                androidx.compose.material3.FilledTonalIconButton(
                                    onClick = { showCreateFolderDialog = true }
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_create_new_folder),
                                        contentDescription = stringResource(R.string.dialog_create_folder_title)
                                    )
                                }
                            }

                            val storageRootLabel = stringResource(R.string.internal_storage)
                            val displayPath = remember(currentBrowsingDirectory, storageRootLabel) {
                                val relative = currentBrowsingDirectory.absolutePath
                                    .removePrefix(storageRoot.absolutePath)
                                    .removePrefix("/")
                                if (relative.isEmpty()) storageRootLabel else "$storageRootLabel > " + relative.replace("/", " > ")
                            }
                            Text(
                                text = displayPath,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )

                            androidx.compose.foundation.lazy.LazyColumn(
                                modifier = Modifier.heightIn(max = 300.dp).fillMaxWidth()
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
                                androidx.compose.material3.OutlinedButton(
                                    onClick = { isBrowsingStorage = false },
                                    modifier = Modifier.weight(1f),
                                    shape = ShapeMedium
                                ) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                                ExpressiveButton(
                                    onClick = {
                                        showMoveSheet = false
                                        viewModel.moveSelectedMediaToPath(currentBrowsingDirectory.absolutePath)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = ShapeMedium
                                ) {
                                    Text(stringResource(R.string.sheet_move_here))
                                }
                            }
                        }
                    }
                }
            }
            
            if (showCopySheet) {
                androidx.compose.material3.ModalBottomSheet(
                    onDismissRequest = { showCopySheet = false },
                    shape = ShapeEdgeTop,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    var isBrowsingStorage by remember { mutableStateOf(false) }
                    val albums by viewModel.allAlbums.collectAsState()

                    if (!isBrowsingStorage) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .padding(bottom = 24.dp)
                        ) {
                            Text(
                                stringResource(R.string.sheet_copy_to_album),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            val copyItemsText = if (selectedUris.size == 1) {
                                stringResource(R.string.media_count_single, 1)
                            } else {
                                stringResource(R.string.media_count_multiple, selectedUris.size)
                            }
                            val copyAlbumsText = if (albums.size == 1) {
                                stringResource(R.string.album_count_one)
                            } else {
                                stringResource(R.string.album_count_many, albums.size)
                            }
                            Text(
                                stringResource(R.string.album_picker_subtitle, copyItemsText, copyAlbumsText),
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
                                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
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

                            androidx.compose.foundation.lazy.LazyColumn(
                                modifier = Modifier.heightIn(max = 400.dp)
                            ) {
                                items(albums.size) { index ->
                                    val album = albums[index]
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                showCopySheet = false
                                                viewModel.copySelectedMedia(album.bucketName)
                                            }
                                            .padding(vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        coil3.compose.AsyncImage(
                                            model = album.coverUri,
                                            contentDescription = album.bucketName,
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(ShapeMedium)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                album.bucketName,
                                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                                            )
                                            Text(
                                                if (album.itemCount == 1) {
                                                    stringResource(R.string.media_count_single, 1)
                                                } else {
                                                    stringResource(R.string.media_count_multiple, album.itemCount)
                                                },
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
                        // Directory Tree Selector UI (Copy)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .padding(bottom = 24.dp)
                        ) {
                            val storageRoot = remember { android.os.Environment.getExternalStorageDirectory() }
                            var currentBrowsingDirectory by remember { mutableStateOf(storageRoot) }
                            var subdirectories by remember { mutableStateOf<List<java.io.File>>(emptyList()) }
                            var showCreateFolderDialog by remember { mutableStateOf(false) }
                            var newFolderName by remember { mutableStateOf("") }
                            var refreshTrigger by remember { mutableStateOf(0) }

                            LaunchedEffect(currentBrowsingDirectory, refreshTrigger) {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    subdirectories = currentBrowsingDirectory.listFiles()
                                        ?.filter { it.isDirectory && !it.name.startsWith(".") }
                                        ?.sortedBy { it.name.lowercase() }
                                        ?: emptyList()
                                }
                            }

                            if (showCreateFolderDialog) {
                                com.inferno.gallery.ui.components.PhotonDialog(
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
                                            val newDir = java.io.File(currentBrowsingDirectory, newFolderName.trim())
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
                                        androidx.compose.material3.OutlinedTextField(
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
                                androidx.compose.material3.FilledTonalIconButton(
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
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                                    modifier = Modifier.weight(1f)
                                )
                                androidx.compose.material3.FilledTonalIconButton(
                                    onClick = { showCreateFolderDialog = true }
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_create_new_folder),
                                        contentDescription = stringResource(R.string.dialog_create_folder_title)
                                    )
                                }
                            }

                            val storageRootLabel = stringResource(R.string.internal_storage)
                            val displayPath = remember(currentBrowsingDirectory, storageRootLabel) {
                                val relative = currentBrowsingDirectory.absolutePath
                                    .removePrefix(storageRoot.absolutePath)
                                    .removePrefix("/")
                                if (relative.isEmpty()) storageRootLabel else "$storageRootLabel > " + relative.replace("/", " > ")
                            }
                            Text(
                                text = displayPath,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )

                            androidx.compose.foundation.lazy.LazyColumn(
                                modifier = Modifier.heightIn(max = 300.dp).fillMaxWidth()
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
                                androidx.compose.material3.OutlinedButton(
                                    onClick = { isBrowsingStorage = false },
                                    modifier = Modifier.weight(1f),
                                    shape = ShapeMedium
                                ) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                                ExpressiveButton(
                                    onClick = {
                                        showCopySheet = false
                                        viewModel.copySelectedMediaToPath(currentBrowsingDirectory.absolutePath)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = ShapeMedium
                                ) {
                                    Text(stringResource(R.string.sheet_copy_here))
                                }
                            }
                        }
                    }
                }
            }

            val arePhotoStacksCollapsed = isHomeScreen &&
                photoStacksEnabled &&
                selectedFilterIndex == 0 &&
                !photoStackIndex.isEmpty
            val selectionStackSummary = remember(selectedUris, photoStackIndex, arePhotoStacksCollapsed) {
                viewModel.summarizeSelectionForStacks(selectedUris, arePhotoStacksCollapsed)
            }

            val launchMultiDelete: (Boolean) -> Unit = { isPermanent ->
                val rawSelected = selectedUris.toList()
                val shouldMoveCloudTrash = viewModel.sessionMoveToCloudTrash
                if (rawSelected.isNotEmpty()) {
                    coroutineScope.launch(Dispatchers.IO) {
                        var resolvedTargetStrings = rawSelected
                        try {
                            resolvedTargetStrings = viewModel.resolveDeletionUris(rawSelected, arePhotoStacksCollapsed)
                            val (cloudOnlyStrings, localStrings) = resolvedTargetStrings.partition {
                                com.inferno.gallery.data.cloud.CloudUriContract.isCloudUri(it)
                            }
                            if (shouldMoveCloudTrash) {
                                viewModel.moveItemsToCloudTrash(uriStrings = resolvedTargetStrings)
                            }
                            if (localStrings.isEmpty()) {
                                withContext(Dispatchers.Main) {
                                    viewModel.clearSelection()
                                    android.widget.Toast.makeText(
                                        context,
                                        if (shouldMoveCloudTrash) "Moved ${cloudOnlyStrings.size} item(s) to Cloud Trash (.Trash)"
                                        else "Cloud-only items: enable 'Also move to Cloud Trash' to move on server",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                                return@launch
                            }
                            val parsedUris = localStrings.map { Uri.parse(it) }
                            val partition = MediaUriUtils.partitionUrisForAction(context, parsedUris)
                            if (partition.ghostUris.isNotEmpty()) {
                                val ghostStrings = partition.ghostUris.flatMap {
                                    listOf(it.toString(), MediaUriUtils.normalizeUriString(it.toString()))
                                }.distinct()
                                viewModel.deleteSelectedMediaFromDb(ghostStrings)
                            }
                            if (isPermanent && partition.directFileEntries.isNotEmpty()) {
                                val directDeleted = MediaUriUtils.deleteDirectEntries(context, partition.directFileEntries)
                                if (directDeleted.isNotEmpty()) {
                                    viewModel.deleteSelectedMediaFromDb(directDeleted)
                                }
                            }

                            val validUris = partition.mediaStoreRequestUris
                            if (validUris.isEmpty()) {
                                withContext(Dispatchers.Main) {
                                    viewModel.clearSelection()
                                    android.widget.Toast.makeText(context, resources.getString(R.string.toast_items_missing), android.widget.Toast.LENGTH_SHORT).show()
                                }
                                return@launch
                            }

                            pendingTrashUris = partition.requestDbUriStrings.ifEmpty { validUris.map { it.toString() } }
                            val intentSender = if (isPermanent) {
                                android.provider.MediaStore.createDeleteRequest(
                                    context.contentResolver,
                                    validUris
                                ).intentSender
                            } else {
                                android.provider.MediaStore.createTrashRequest(
                                    context.contentResolver,
                                    validUris,
                                    true
                                ).intentSender
                            }
                            val request = androidx.activity.result.IntentSenderRequest.Builder(intentSender).build()
                            withContext(Dispatchers.Main) {
                                if (isPermanent) {
                                    permanentDeleteLauncher.launch(request)
                                } else {
                                    trashLauncher.launch(request)
                                }
                            }
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main) {
                                if (e is IllegalArgumentException && e.message?.contains("Invalid Uri") == true) {
                                    viewModel.deleteSelectedMediaFromDb(resolvedTargetStrings)
                                    viewModel.clearSelection()
                                    android.widget.Toast.makeText(context, resources.getString(R.string.toast_removed_invalid_items), android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    android.widget.Toast.makeText(context, resources.getString(R.string.toast_error_msg, e.message ?: ""), android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            }

            if (showMultiDeleteConfirmDialog) {
                var dialogSkipConfirm by remember { mutableStateOf(viewModel.sessionSkipDeleteConfirmation) }
                var dialogSkipRecycleBin by remember { mutableStateOf(viewModel.sessionSkipRecycleBin) }
                val isCloudEnabled by viewModel.cloudEnabled.collectAsState()
                val hasCloudOnlySelection = selectedUris.any { com.inferno.gallery.data.cloud.CloudUriContract.isCloudUri(it) }
                var dialogMoveToCloudTrash by remember {
                    mutableStateOf(if (hasCloudOnlySelection) true else viewModel.sessionMoveToCloudTrash)
                }
                val isPermanent = dialogSkipRecycleBin

                val count = if (selectionStackSummary.totalPhotoCount > 0) {
                    selectionStackSummary.totalPhotoCount
                } else {
                    selectedUris.size
                }
                val hasStandaloneWithStacks = selectionStackSummary.standalonePhotoCount + selectionStackSummary.unparsedUriCount > 0
                val stackWarningText = if (selectionStackSummary.hasStacks) {
                    when {
                        selectionStackSummary.selectedStackCount == 1 && !hasStandaloneWithStacks -> {
                            stringResource(
                                if (isPermanent) R.string.stack_delete_warning_single_permanent else R.string.stack_delete_warning_single_trash,
                                selectionStackSummary.stackedPhotoCount
                            )
                        }
                        selectionStackSummary.selectedStackCount == 1 -> {
                            stringResource(
                                if (isPermanent) R.string.stack_delete_warning_single_mixed_permanent else R.string.stack_delete_warning_single_mixed_trash,
                                selectionStackSummary.stackedPhotoCount,
                                count
                            )
                        }
                        !hasStandaloneWithStacks -> {
                            stringResource(
                                if (isPermanent) R.string.stack_delete_warning_multi_permanent else R.string.stack_delete_warning_multi_trash,
                                selectionStackSummary.selectedStackCount,
                                selectionStackSummary.stackedPhotoCount
                            )
                        }
                        else -> {
                            stringResource(
                                if (isPermanent) R.string.stack_delete_warning_multi_mixed_permanent else R.string.stack_delete_warning_multi_mixed_trash,
                                selectionStackSummary.selectedStackCount,
                                selectionStackSummary.stackedPhotoCount,
                                count
                            )
                        }
                    }
                } else {
                    null
                }

                com.inferno.gallery.ui.components.PhotonDialog(
                    onDismissRequest = { showMultiDeleteConfirmDialog = false },
                    title = if (isPermanent) {
                        if (count == 1) stringResource(R.string.dialog_delete_perm_one_title)
                        else stringResource(R.string.dialog_delete_perm_many_title, count)
                    } else {
                        if (count == 1) stringResource(R.string.dialog_move_trash_one_title)
                        else stringResource(R.string.dialog_move_trash_many_title, count)
                    },
                    subtitle = if (isPermanent) {
                        if (count == 1) {
                            stringResource(R.string.dialog_delete_perm_one_sub)
                        } else {
                            stringResource(R.string.dialog_delete_perm_many_sub, count)
                        }
                    } else {
                        stringResource(R.string.dialog_move_trash_30d_sub)
                    },
                    icon = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(R.drawable.ic_ms_delete),
                    confirmText = stringResource(
                        if (isPermanent) R.string.action_delete_forever else R.string.stack_keep_best_confirm_action
                    ),
                    isDanger = isPermanent,
                    onConfirm = {
                        showMultiDeleteConfirmDialog = false
                        viewModel.setTrashSessionOptions(dialogSkipConfirm, dialogSkipRecycleBin, dialogMoveToCloudTrash)
                        if (dialogSkipConfirm) {
                            android.widget.Toast.makeText(
                                context,
                                resources.getString(
                                    if (dialogSkipRecycleBin) R.string.toast_session_direct_delete
                                    else R.string.toast_session_quick_trash
                                ),
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                        launchMultiDelete(isPermanent)
                    },
                    dismissText = stringResource(R.string.action_cancel),
                    content = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (stackWarningText != null) {
                                val warningContainer = if (isPermanent) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                }
                                val warningContent = if (isPermanent) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = warningContainer,
                                    contentColor = warningContent,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(R.drawable.ic_ms_burst_mode),
                                            contentDescription = null,
                                            tint = warningContent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = stackWarningText,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = warningContent,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                            com.inferno.gallery.ui.components.TrashSessionOptions(
                                skipConfirm = dialogSkipConfirm,
                                onSkipConfirmChange = { dialogSkipConfirm = it },
                                skipRecycleBin = dialogSkipRecycleBin,
                                onSkipRecycleBinChange = { dialogSkipRecycleBin = it },
                                showCloudTrashOption = isCloudEnabled,
                                moveToCloudTrash = dialogMoveToCloudTrash,
                                onMoveToCloudTrashChange = { dialogMoveToCloudTrash = it }
                            )
                        }
                    }
                )
            }
            
            val isTrashPage = currentRoute == "album/{bucketName}" && albumNameArg == "Trash"
            if (isTrashPage) {
                if (showTrashRestoreConfirmDialog) {
                    com.inferno.gallery.ui.components.PhotonDialog(
                        onDismissRequest = { showTrashRestoreConfirmDialog = false },
                        title = stringResource(R.string.dialog_restore_items_title),
                        subtitle = stringResource(R.string.dialog_restore_items_msg, selectedUris.size),
                        icon = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(R.drawable.ic_ms_refresh),
                        confirmText = stringResource(R.string.action_restore),
                        onConfirm = {
                            showTrashRestoreConfirmDialog = false
                            val rawSelected = selectedUris.toList()
                            val parsedUris = rawSelected.map { Uri.parse(it) }
                            if (parsedUris.isNotEmpty()) {
                                coroutineScope.launch(Dispatchers.IO) {
                                    try {
                                        val partition = MediaUriUtils.partitionUrisForAction(context, parsedUris)
                                        if (partition.ghostUris.isNotEmpty()) {
                                            val ghostStrings = partition.ghostUris.flatMap {
                                                listOf(it.toString(), MediaUriUtils.normalizeUriString(it.toString()))
                                            }.distinct()
                                            viewModel.deleteSelectedMediaFromDb(ghostStrings)
                                        }
                                        val directRestored = if (partition.directFileEntries.isNotEmpty()) {
                                            MediaUriUtils.restoreDirectEntries(context, partition.directFileEntries).also {
                                                if (it.isNotEmpty()) viewModel.restoreSelectedMedia(it)
                                            }
                                        } else {
                                            emptyList()
                                        }

                                        val validUris = partition.mediaStoreRequestUris
                                        if (validUris.isEmpty()) {
                                            withContext(Dispatchers.Main) {
                                                viewModel.clearSelection()
                                                if (directRestored.isEmpty()) {
                                                    android.widget.Toast.makeText(context, resources.getString(R.string.toast_trash_items_missing), android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            return@launch
                                        }

                                        pendingTrashUris = partition.requestDbUriStrings.ifEmpty { validUris.map { it.toString() } }
                                        val restoreIntent = android.provider.MediaStore.createTrashRequest(
                                            context.contentResolver,
                                            validUris,
                                            false
                                        )
                                        val request = androidx.activity.result.IntentSenderRequest.Builder(restoreIntent.intentSender).build()
                                        withContext(Dispatchers.Main) {
                                            restoreLauncher.launch(request)
                                        }
                                    } catch (e: Exception) {
                                        withContext(Dispatchers.Main) {
                                            android.widget.Toast.makeText(context, resources.getString(R.string.toast_error_restoring, e.message ?: ""), android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        },
                        dismissText = stringResource(R.string.action_cancel)
                    )
                }

                if (showTrashDeleteConfirmDialog) {
                    com.inferno.gallery.ui.components.PhotonDialog(
                        onDismissRequest = { showTrashDeleteConfirmDialog = false },
                        title = stringResource(R.string.dialog_delete_perm_title),
                        subtitle = stringResource(R.string.dialog_delete_perm_msg, selectedUris.size),
                        icon = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(R.drawable.ic_ms_delete),
                        confirmText = stringResource(R.string.action_delete),
                        isDanger = true,
                        onConfirm = {
                            showTrashDeleteConfirmDialog = false
                            val rawSelected = selectedUris.toList()
                            val parsedUris = rawSelected.map { Uri.parse(it) }
                            if (parsedUris.isNotEmpty()) {
                                coroutineScope.launch(Dispatchers.IO) {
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
                                                android.widget.Toast.makeText(context, resources.getString(R.string.toast_cleaned_expired, cleanedCount), android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                            return@launch
                                        }

                                        pendingTrashUris = partition.requestDbUriStrings.ifEmpty { validUris.map { it.toString() } }
                                        val deleteIntent = android.provider.MediaStore.createDeleteRequest(
                                            context.contentResolver,
                                            validUris
                                        )
                                        val request = androidx.activity.result.IntentSenderRequest.Builder(deleteIntent.intentSender).build()
                                        withContext(Dispatchers.Main) {
                                            permanentDeleteLauncher.launch(request)
                                        }
                                    } catch (e: Exception) {
                                        withContext(Dispatchers.Main) {
                                            if (e is IllegalArgumentException && e.message?.contains("Invalid Uri") == true) {
                                                viewModel.deleteSelectedMediaFromDb(rawSelected)
                                                viewModel.clearSelection()
                                                android.widget.Toast.makeText(context, resources.getString(R.string.toast_cleaned_invalid), android.widget.Toast.LENGTH_SHORT).show()
                                            } else {
                                                android.widget.Toast.makeText(context, resources.getString(R.string.toast_unable_delete, e.message ?: ""), android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        dismissText = stringResource(R.string.action_cancel)
                    )
                }

                com.inferno.gallery.ui.components.LayeredToolPill(
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .widthIn(max = 340.dp)
                ) {
                    com.inferno.gallery.ui.components.LayeredToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_refresh),
                        contentDescription = stringResource(R.string.action_restore),
                        label = stringResource(R.string.action_restore),
                        onClick = { showTrashRestoreConfirmDialog = true },
                        tileShape = com.inferno.gallery.ui.components.LayeredToolPillDefaults.segmentShape(0, 2),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    com.inferno.gallery.ui.components.LayeredToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                        contentDescription = stringResource(R.string.cd_perm_delete),
                        label = stringResource(R.string.action_delete),
                        onClick = { showTrashDeleteConfirmDialog = true },
                        tileShape = com.inferno.gallery.ui.components.LayeredToolPillDefaults.segmentShape(1, 2),
                        tint = com.inferno.gallery.ui.theme.LocalHarmonizedColors.current.error,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                val isCreateEnabled = selectedUris.size in 1..8
                val isStitchEnabled = selectedUris.size in 2..10
                var createMenuExpanded by remember { mutableStateOf(false) }
                var moreMenuExpanded by remember { mutableStateOf(false) }

                val onShareSelectedAction = {
                    if (selectedUris.isNotEmpty()) {
                        coroutineScope.launch {
                            val strip = viewModel.settingsRepository.stripMetadataOnShareFlow.first()
                            com.inferno.gallery.ui.utils.ShareUtils.shareMedia(context, selectedUris.map { android.net.Uri.parse(it) }, strip)
                        }
                    }
                    Unit
                }

                val onVaultSelectedAction = {
                    val urisSnapshot = selectedUris.mapNotNull { runCatching { android.net.Uri.parse(it) }.getOrNull() }
                    val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                        .filterIsInstance<androidx.fragment.app.FragmentActivity>()
                        .firstOrNull()
                    if (activity != null && urisSnapshot.isNotEmpty()) {
                        viewModel.vaultAuthManager.authenticateForHide(
                            activity = activity,
                            itemCount = urisSnapshot.size,
                            onAuthenticated = {
                                viewModel.hideMedia(urisSnapshot, lockAfter = true)
                                viewModel.clearSelection()
                            },
                            onRequirePinDialog = { pendingVaultHideAction = it }
                        )
                    }
                    Unit
                }

                val onDeleteSelectedAction = {
                    val isSessionSkipConfirm = viewModel.sessionSkipDeleteConfirmation
                    val isSessionPermanent = viewModel.sessionSkipRecycleBin

                    // Always show the confirmation dialog with a clear multi-photo warning
                    // whenever the selection includes a collapsed Photo Stack.
                    if ((isSessionSkipConfirm || !confirmDeleteEnabled) && !selectionStackSummary.hasStacks) {
                        launchMultiDelete(isSessionPermanent)
                    } else {
                        showMultiDeleteConfirmDialog = true
                    }
                }

                val dockTotal = selectionDockActions.size + 1 // actions + More overflow tile
                com.inferno.gallery.ui.components.LayeredToolPill(
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .widthIn(max = 380.dp)
                ) {
                    selectionDockActions.forEachIndexed { index, actionId ->
                        val tileShape = com.inferno.gallery.ui.components.LayeredToolPillDefaults.segmentShape(index, dockTotal)
                        when (actionId) {
                            "share" -> com.inferno.gallery.ui.components.LayeredToolTile(
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_share),
                                contentDescription = stringResource(R.string.detail_share),
                                onClick = onShareSelectedAction,
                                tileShape = tileShape,
                                modifier = Modifier.weight(1f)
                            )
                            "copy" -> com.inferno.gallery.ui.components.LayeredToolTile(
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_folder_copy),
                                contentDescription = stringResource(R.string.action_copy_to_album),
                                onClick = { showCopySheet = true },
                                tileShape = tileShape,
                                modifier = Modifier.weight(1f)
                            )
                            "move" -> com.inferno.gallery.ui.components.LayeredToolTile(
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_drive_file_move),
                                contentDescription = stringResource(R.string.action_move),
                                onClick = { showMoveSheet = true },
                                tileShape = tileShape,
                                modifier = Modifier.weight(1f)
                            )
                            "create" -> Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                com.inferno.gallery.ui.components.LayeredToolTile(
                                    icon = ImageVector.vectorResource(R.drawable.ic_ms_add),
                                    contentDescription = stringResource(R.string.action_create),
                                    onClick = { createMenuExpanded = true },
                                    tileShape = tileShape,
                                    modifier = Modifier.fillMaxSize()
                                )
                                DropdownMenu(
                                    expanded = createMenuExpanded,
                                    onDismissRequest = { createMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_collage)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_grid_view), contentDescription = null) },
                                        onClick = {
                                            createMenuExpanded = false
                                            if (isCreateEnabled) {
                                                onCreateCollage(selectedUris.toList())
                                            } else {
                                                android.widget.Toast.makeText(context, resources.getString(R.string.toast_collage_max_8), android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_stitch)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_sort), contentDescription = null) },
                                        onClick = {
                                            createMenuExpanded = false
                                            if (isStitchEnabled) {
                                                onCreateStitch(selectedUris.toList())
                                            } else {
                                                android.widget.Toast.makeText(context, resources.getString(R.string.toast_stitch_range_2_10), android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                    if (selectedUris.size >= 2 && currentRoute != "trash") {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_stack_photos)) },
                                            leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_burst_mode), contentDescription = null) },
                                            onClick = {
                                                createMenuExpanded = false
                                                viewModel.stackSelectedUris(selectedUris.toList()) { count ->
                                                    val msg = if (count >= 2) {
                                                        resources.getString(R.string.stack_stacked_toast, count)
                                                    } else {
                                                        resources.getString(R.string.stack_need_two_photos_toast)
                                                    }
                                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                            "delete" -> com.inferno.gallery.ui.components.LayeredToolTile(
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                                contentDescription = stringResource(R.string.detail_delete),
                                tint = com.inferno.gallery.ui.theme.LocalHarmonizedColors.current.error,
                                onClick = onDeleteSelectedAction,
                                tileShape = tileShape,
                                modifier = Modifier.weight(1f)
                            )
                            "vault" -> com.inferno.gallery.ui.components.LayeredToolTile(
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_visibility_off),
                                contentDescription = stringResource(R.string.action_hide),
                                onClick = onVaultSelectedAction,
                                tileShape = tileShape,
                                modifier = Modifier.weight(1f)
                            )
                            "selectAll" -> com.inferno.gallery.ui.components.LayeredToolTile(
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_select_all),
                                contentDescription = stringResource(R.string.action_select_all),
                                onClick = { viewModel.toggleSelectAll() },
                                tileShape = tileShape,
                                modifier = Modifier.weight(1f)
                            )
                            "collage" -> com.inferno.gallery.ui.components.LayeredToolTile(
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_grid_view),
                                contentDescription = stringResource(R.string.action_collage),
                                onClick = {
                                    if (isCreateEnabled) {
                                        onCreateCollage(selectedUris.toList())
                                    } else {
                                        android.widget.Toast.makeText(context, resources.getString(R.string.toast_collage_max_8), android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                tileShape = tileShape,
                                modifier = Modifier.weight(1f)
                            )
                            "stitch" -> com.inferno.gallery.ui.components.LayeredToolTile(
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_sort),
                                contentDescription = stringResource(R.string.action_stitch),
                                onClick = {
                                    if (isStitchEnabled) {
                                        onCreateStitch(selectedUris.toList())
                                    } else {
                                        android.widget.Toast.makeText(context, resources.getString(R.string.toast_stitch_range_2_10), android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                tileShape = tileShape,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // More options overflow tile
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        com.inferno.gallery.ui.components.LayeredToolTile(
                            icon = ImageVector.vectorResource(R.drawable.ic_ms_more_vert),
                            contentDescription = stringResource(R.string.detail_more),
                            onClick = { moreMenuExpanded = true },
                            tileShape = com.inferno.gallery.ui.components.LayeredToolPillDefaults.segmentShape(dockTotal - 1, dockTotal),
                            modifier = Modifier.fillMaxSize()
                        )
                        DropdownMenu(
                                expanded = moreMenuExpanded,
                                onDismissRequest = { moreMenuExpanded = false }
                            ) {
                                if (selectedUris.size >= 2 && currentRoute != "trash") {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_stack_photos)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_burst_mode), contentDescription = null) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            viewModel.stackSelectedUris(selectedUris.toList()) { count ->
                                                val msg = if (count >= 2) {
                                                    resources.getString(R.string.stack_stacked_toast, count)
                                                } else {
                                                    resources.getString(R.string.stack_need_two_photos_toast)
                                                }
                                                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                }
                                if ("share" !in selectionDockActions) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.detail_share)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_share), contentDescription = null) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onShareSelectedAction()
                                        }
                                    )
                                }
                                if ("copy" !in selectionDockActions) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_copy_to_album)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_folder_copy), contentDescription = null) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            showCopySheet = true
                                        }
                                    )
                                }
                                if ("move" !in selectionDockActions) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_move)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_drive_file_move), contentDescription = null) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            showMoveSheet = true
                                        }
                                    )
                                }
                                if ("create" !in selectionDockActions) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_collage)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_grid_view), contentDescription = null) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            if (isCreateEnabled) {
                                                onCreateCollage(selectedUris.toList())
                                            } else {
                                                android.widget.Toast.makeText(context, resources.getString(R.string.toast_collage_max_8), android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_stitch)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_sort), contentDescription = null) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            if (isStitchEnabled) {
                                                onCreateStitch(selectedUris.toList())
                                            } else {
                                                android.widget.Toast.makeText(context, resources.getString(R.string.toast_stitch_range_2_10), android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                }
                                if ("vault" !in selectionDockActions) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_hide)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_visibility_off), contentDescription = null) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onVaultSelectedAction()
                                        }
                                    )
                                }
                                if ("selectAll" !in selectionDockActions) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_select_all)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_select_all), contentDescription = null) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            viewModel.toggleSelectAll()
                                        }
                                    )
                                }
                                if ("delete" !in selectionDockActions) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.detail_delete), color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_delete), contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onDeleteSelectedAction()
                                        }
                                    )
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.customize_toolbars_title)) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_settings), contentDescription = null) },
                                    onClick = {
                                        moreMenuExpanded = false
                                        onNavigateToCustomizeToolbars?.invoke()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

    if (showCreateAlbumDialog) {
        com.inferno.gallery.ui.components.PhotonDialog(
            onDismissRequest = {
                showCreateAlbumDialog = false
                newAlbumName = ""
            },
            title = stringResource(R.string.new_album),
            icon = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(R.drawable.ic_ms_create_new_folder),
            confirmText = stringResource(R.string.action_create),
            isConfirmEnabled = newAlbumName.isNotBlank(),
            onConfirm = {
                if (newAlbumName.isNotBlank()) {
                    val albumToCreate = newAlbumName.trim()
                    viewModel.createAlbum(
                        albumName = albumToCreate,
                        onSuccess = {
                            showCreateAlbumDialog = false
                            newAlbumName = ""
                            android.widget.Toast.makeText(context, resources.getString(R.string.toast_album_created, albumToCreate), android.widget.Toast.LENGTH_SHORT).show()
                            triggerSync()
                        },
                        onError = { errorMsg ->
                            android.widget.Toast.makeText(context, resources.getString(R.string.toast_error_msg, errorMsg), android.widget.Toast.LENGTH_LONG).show()
                        }
                    )
                }
            },
            dismissText = stringResource(R.string.action_cancel),
            content = {
                androidx.compose.material3.OutlinedTextField(
                    value = newAlbumName,
                    onValueChange = { newAlbumName = it },
                    label = { Text(stringResource(R.string.album_name_label)) },
                    placeholder = { Text(stringResource(R.string.album_name_hint)) },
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
            onDismissRequest = { showDisplaySortSheet = false }
        )
    }

    if (showRenameAlbumDialog && albumNameArg != null) {
        com.inferno.gallery.ui.components.RenameAlbumDialog(
            currentName = albumNameArg,
            onDismissRequest = { showRenameAlbumDialog = false },
            onConfirm = { newName ->
                viewModel.renameAlbum(albumNameArg, newName) { success, finalName ->
                    if (success && finalName != null) {
                        val encoded = android.net.Uri.encode(finalName)
                        nestedNavController.popBackStack()
                        nestedNavController.navigate("album/$encoded")
                    }
                }
            }
        )
    }

    if (showEmptyTrashConfirmDialog) {
        com.inferno.gallery.ui.components.PhotonDialog(
            onDismissRequest = { showEmptyTrashConfirmDialog = false },
            title = stringResource(R.string.dialog_empty_trash_title),
            subtitle = stringResource(R.string.dialog_empty_trash_msg, trashCount),
            icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
            confirmText = stringResource(R.string.action_empty_trash),
            isDanger = true,
            onConfirm = {
                showEmptyTrashConfirmDialog = false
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

                        pendingTrashUris = partition.requestDbUriStrings.ifEmpty { validUris.map { it.toString() } }
                        val deleteIntent = android.provider.MediaStore.createDeleteRequest(
                            context.contentResolver,
                            validUris
                        )
                        val request = androidx.activity.result.IntentSenderRequest.Builder(deleteIntent.intentSender).build()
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
        com.inferno.gallery.ui.components.AlbumFilterBottomSheet(
            selectedFilter = albumMediaFilter,
            onFilterSelected = { filter ->
                viewModel.setAlbumMediaFilter(filter)
            },
            onDismissRequest = { showFilterAlbumSheet = false }
        )
    }

}
}
