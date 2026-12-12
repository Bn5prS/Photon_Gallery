package com.inferno.gallery.ui
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.R
import com.inferno.gallery.data.MediaUriUtils
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.ui.components.LayeredToolPill
import com.inferno.gallery.ui.components.LayeredToolPillDefaults
import com.inferno.gallery.ui.components.LayeredToolTile
import com.inferno.gallery.ui.components.PhotonDialog
import com.inferno.gallery.ui.components.TrashSessionOptions
import com.inferno.gallery.ui.people.PeopleViewModel
import com.inferno.gallery.ui.theme.LocalHarmonizedColors
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.utils.ShareUtils
import com.inferno.gallery.ui.utils.isWideScreen
import com.inferno.gallery.ui.utils.popBackStackSafely
import com.inferno.gallery.workers.MediaSyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val settingsViewModel: SettingsViewModel = viewModel(
        viewModelStoreOwner = LocalContext.current as ViewModelStoreOwner
    )
    val peopleViewModel: PeopleViewModel = run {
        var cur = LocalContext.current
        while (cur is android.content.ContextWrapper) {
            if (cur is ViewModelStoreOwner) break
            cur = cur.baseContext
        }
        viewModel(
            viewModelStoreOwner = cur as ViewModelStoreOwner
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
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current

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
                (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
                    )
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun checkVideosPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
                    )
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
        val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "MediaSyncWorker",
            ExistingWorkPolicy.REPLACE,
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
                        ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_MEDIA_IMAGES) ||
                            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_MEDIA_VIDEO)
                    } else {
                        ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_EXTERNAL_STORAGE)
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
                    lastScrollDelta > 8f -> 0f

                    // User dragged down -> expand
                    lastScrollDelta < -8f -> -topBarHeightPx

                    // User dragged up -> collapse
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
            MainTopBar(
                isMainScreen = isMainScreen,
                isAlbumScreen = isAlbumScreen,
                isSelectionMode = isSelectionMode,
                isDragSelecting = isDragSelecting,
                selectedUris = selectedUris,
                albumNameArg = albumNameArg,
                currentRoute = currentRoute,
                isCollapsibleTopBarActive = isCollapsibleTopBarActive,
                topBarOffsetY = topBarOffsetY,
                topBarHeightPx = topBarHeightPx,
                showAlbumOptionsMenu = showAlbumOptionsMenu,
                viewModel = viewModel,
                onBackFromAlbum = { nestedNavController.popBackStackSafely() },
                onOpenSettings = {
                    nestedNavController.navigate("settings") {
                        launchSingleTop = true
                    }
                },
                onCreateAlbum = { showCreateAlbumDialog = true },
                onOpenDisplaySort = { showDisplaySortSheet = true },
                onTopBarHeightChanged = { topBarHeightPx = it },
                onShowAlbumOptionsMenuChange = { showAlbumOptionsMenu = it },
                onEmptyTrash = { showEmptyTrashConfirmDialog = true },
                onOpenAlbumFilter = { showFilterAlbumSheet = true },
                onRenameAlbum = { showRenameAlbumDialog = true },
            )
        },
        bottomBar = {
            MainBottomBar(
                isMainScreen = isMainScreen,
                isSelectionMode = isSelectionMode,
                currentRoute = currentRoute,
                dockStyle = dockStyle,
                dockPosition = dockPosition,
                wideScreen = wideScreen,
                showVideosInDock = showVideosInDock,
                pillLabelMode = pillLabelMode,
                viewModel = viewModel,
                navController = nestedNavController
            )
        },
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
        MainNavHost(
            nestedNavController = nestedNavController,
            viewModel = viewModel,
            settingsViewModel = settingsViewModel,
            peopleViewModel = peopleViewModel,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
            topBarOffsetY = topBarOffsetY,
            isCollapsibleTopBarActive = isCollapsibleTopBarActive,
            topBarHeightPx = topBarHeightPx,
            initialStartDestination = initialStartDestination,
            contentPadding = effectivePadding,
            navigateToSettingsSection = navigateToSettingsSection,
            onPhotoClick = onPhotoClick,
            onCreateCollage = onCreateCollage,
            onCreateStitch = onCreateStitch,
            onOpenEditor = onOpenEditor,
            onNavigateToVault = onNavigateToVault
        )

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

                SelectionVaultPinHost(
                    pendingVaultHideAction = pendingVaultHideAction,
                    onClearPending = { pendingVaultHideAction = null },
                    vaultAuthManager = viewModel.vaultAuthManager
                )
                var showCopySheet by remember { mutableStateOf(false) }

                var showMultiDeleteConfirmDialog by remember { mutableStateOf(false) }
                val confirmDeleteEnabled by viewModel.settingsRepository.confirmDeleteEnabledFlow.collectAsState(initial = true)

                SelectionMoveCopySheets(
                    showMoveSheet = showMoveSheet,
                    onDismissMove = { showMoveSheet = false },
                    showCopySheet = showCopySheet,
                    onDismissCopy = { showCopySheet = false },
                    selectedUris = selectedUris,
                    viewModel = viewModel
                )

                val arePhotoStacksCollapsed = isHomeScreen &&
                    photoStacksEnabled &&
                    selectedFilterIndex == 0 &&
                    !photoStackIndex.isEmpty
                val selectionStackSummary = remember(selectedUris, photoStackIndex, arePhotoStacksCollapsed) {
                    viewModel.summarizeSelectionForStacks(selectedUris, arePhotoStacksCollapsed)
                }

                val launchMultiDelete: (Boolean) -> Unit = { isPermanent ->
                    launchSelectionDelete(
                        isPermanent = isPermanent,
                        selectedUris = selectedUris,
                        arePhotoStacksCollapsed = arePhotoStacksCollapsed,
                        viewModel = viewModel,
                        coroutineScope = coroutineScope,
                        context = context,
                        resources = resources,
                        onPendingTrashUris = { pendingTrashUris = it },
                        permanentDeleteLauncher = permanentDeleteLauncher,
                        trashLauncher = trashLauncher
                    )
                }

                if (showMultiDeleteConfirmDialog) {
                    var dialogSkipConfirm by remember { mutableStateOf(viewModel.sessionSkipDeleteConfirmation) }
                    var dialogSkipRecycleBin by remember { mutableStateOf(viewModel.sessionSkipRecycleBin) }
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

                    PhotonDialog(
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
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                        confirmText = stringResource(
                            if (isPermanent) R.string.action_delete_forever else R.string.stack_keep_best_confirm_action
                        ),
                        isDanger = isPermanent,
                        onConfirm = {
                            showMultiDeleteConfirmDialog = false
                            viewModel.setTrashSessionOptions(dialogSkipConfirm, dialogSkipRecycleBin)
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
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_burst_mode),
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
                                TrashSessionOptions(
                                    skipConfirm = dialogSkipConfirm,
                                    onSkipConfirmChange = { dialogSkipConfirm = it },
                                    skipRecycleBin = dialogSkipRecycleBin,
                                    onSkipRecycleBinChange = { dialogSkipRecycleBin = it }
                                )
                            }
                        }
                    )
                }

                val isTrashPage = currentRoute == "album/{bucketName}" && albumNameArg == "Trash"
                if (isTrashPage) {
                    if (showTrashRestoreConfirmDialog) {
                        PhotonDialog(
                            onDismissRequest = { showTrashRestoreConfirmDialog = false },
                            title = stringResource(R.string.dialog_restore_items_title),
                            subtitle = stringResource(R.string.dialog_restore_items_msg, selectedUris.size),
                            icon = ImageVector.vectorResource(R.drawable.ic_ms_refresh),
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
                                            val request = IntentSenderRequest.Builder(restoreIntent.intentSender).build()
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
                        PhotonDialog(
                            onDismissRequest = { showTrashDeleteConfirmDialog = false },
                            title = stringResource(R.string.dialog_delete_perm_title),
                            subtitle = stringResource(R.string.dialog_delete_perm_msg, selectedUris.size),
                            icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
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
                                            val request = IntentSenderRequest.Builder(deleteIntent.intentSender).build()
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

                    LayeredToolPill(
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .fillMaxWidth()
                            .widthIn(max = 340.dp)
                    ) {
                        LayeredToolTile(
                            icon = ImageVector.vectorResource(R.drawable.ic_ms_refresh),
                            contentDescription = stringResource(R.string.action_restore),
                            label = stringResource(R.string.action_restore),
                            onClick = { showTrashRestoreConfirmDialog = true },
                            tileShape = LayeredToolPillDefaults.segmentShape(0, 2),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        LayeredToolTile(
                            icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                            contentDescription = stringResource(R.string.cd_perm_delete),
                            label = stringResource(R.string.action_delete),
                            onClick = { showTrashDeleteConfirmDialog = true },
                            tileShape = LayeredToolPillDefaults.segmentShape(1, 2),
                            tint = LocalHarmonizedColors.current.error,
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
                                ShareUtils.shareMedia(context, selectedUris.map { android.net.Uri.parse(it) }, strip)
                            }
                        }
                        Unit
                    }

                    val onVaultSelectedAction = {
                        val urisSnapshot = selectedUris.mapNotNull { runCatching { android.net.Uri.parse(it) }.getOrNull() }
                        val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                            .filterIsInstance<FragmentActivity>()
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
                    LayeredToolPill(
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .fillMaxWidth()
                            .widthIn(max = 380.dp)
                    ) {
                        selectionDockActions.forEachIndexed { index, actionId ->
                            val tileShape = LayeredToolPillDefaults.segmentShape(index, dockTotal)
                            when (actionId) {
                                "share" -> LayeredToolTile(
                                    icon = ImageVector.vectorResource(R.drawable.ic_ms_share),
                                    contentDescription = stringResource(R.string.detail_share),
                                    onClick = onShareSelectedAction,
                                    tileShape = tileShape,
                                    modifier = Modifier.weight(1f)
                                )

                                "copy" -> LayeredToolTile(
                                    icon = ImageVector.vectorResource(R.drawable.ic_ms_folder_copy),
                                    contentDescription = stringResource(R.string.action_copy_to_album),
                                    onClick = { showCopySheet = true },
                                    tileShape = tileShape,
                                    modifier = Modifier.weight(1f)
                                )

                                "move" -> LayeredToolTile(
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
                                    LayeredToolTile(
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

                                "delete" -> LayeredToolTile(
                                    icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                                    contentDescription = stringResource(R.string.detail_delete),
                                    tint = LocalHarmonizedColors.current.error,
                                    onClick = onDeleteSelectedAction,
                                    tileShape = tileShape,
                                    modifier = Modifier.weight(1f)
                                )

                                "vault" -> LayeredToolTile(
                                    icon = ImageVector.vectorResource(R.drawable.ic_ms_visibility_off),
                                    contentDescription = stringResource(R.string.action_hide),
                                    onClick = onVaultSelectedAction,
                                    tileShape = tileShape,
                                    modifier = Modifier.weight(1f)
                                )

                                "selectAll" -> LayeredToolTile(
                                    icon = ImageVector.vectorResource(R.drawable.ic_ms_select_all),
                                    contentDescription = stringResource(R.string.action_select_all),
                                    onClick = { viewModel.toggleSelectAll() },
                                    tileShape = tileShape,
                                    modifier = Modifier.weight(1f)
                                )

                                "collage" -> LayeredToolTile(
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

                                "stitch" -> LayeredToolTile(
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
                            LayeredToolTile(
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_more_vert),
                                contentDescription = stringResource(R.string.detail_more),
                                onClick = { moreMenuExpanded = true },
                                tileShape = LayeredToolPillDefaults.segmentShape(dockTotal - 1, dockTotal),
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
            PhotonDialog(
                onDismissRequest = {
                    showCreateAlbumDialog = false
                    newAlbumName = ""
                },
                title = stringResource(R.string.new_album),
                icon = ImageVector.vectorResource(R.drawable.ic_ms_create_new_folder),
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
                    OutlinedTextField(
                        value = newAlbumName,
                        onValueChange = { newAlbumName = it },
                        label = { Text(stringResource(R.string.album_name_label)) },
                        placeholder = { Text(stringResource(R.string.album_name_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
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

        MainAppDialogs(
            showDisplaySortSheet = showDisplaySortSheet,
            onDismissDisplaySort = { showDisplaySortSheet = false },
            currentRoute = currentRoute,
            viewMode = viewMode,
            timelineGroupBy = timelineGroupBy,
            albumLayoutMode = albumLayoutMode,
            sortOrder = sortOrder,
            albumSortOrder = albumSortOrder,
            viewModel = viewModel,
            showRenameAlbumDialog = showRenameAlbumDialog,
            albumNameArg = albumNameArg,
            onDismissRename = { showRenameAlbumDialog = false },
            navController = nestedNavController,
            showEmptyTrashConfirmDialog = showEmptyTrashConfirmDialog,
            trashCount = trashCount,
            onDismissEmptyTrash = { showEmptyTrashConfirmDialog = false },
            coroutineScope = coroutineScope,
            onPendingTrashUris = { pendingTrashUris = it },
            permanentDeleteLauncher = permanentDeleteLauncher,
            showFilterAlbumSheet = showFilterAlbumSheet,
            onDismissFilter = { showFilterAlbumSheet = false },
            albumMediaFilter = albumMediaFilter
        )
    }
}
