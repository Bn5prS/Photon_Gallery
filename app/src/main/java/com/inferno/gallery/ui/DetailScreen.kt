package com.inferno.gallery.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.inferno.gallery.R
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.MotionPhotoHelper
import com.inferno.gallery.data.MotionPhotoInfo
import com.inferno.gallery.data.NoMediaUtils
import com.inferno.gallery.data.PhotoStack
import com.inferno.gallery.data.ai.OcrEngine
import com.inferno.gallery.data.hdrDisplayEnabledFlow
import com.inferno.gallery.data.viewerBlurEffectFlow
import com.inferno.gallery.data.viewerTextSelectionEnabledFlow
import com.inferno.gallery.data.viewerZoomMinimapEnabledFlow
import com.inferno.gallery.ui.components.DetailedExifData
import com.inferno.gallery.ui.components.MediaTransitionRegistry
import com.inferno.gallery.ui.components.extractDetailedExif
import com.inferno.gallery.ui.components.thumbnailTargetPx
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.utils.UltraHdrHelper
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@ExperimentalMaterial3Api
@Composable
fun DetailScreen(
    mediaId: String,
    bucketName: String?,
    highlightText: String? = null,
    useFullScreenGlobal: Boolean = false,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    viewModel: GalleryViewModel = viewModel(),
    onBack: () -> Unit,
    onNavigateToEditor: (android.net.Uri) -> Unit = {},
    onNavigateToFrameExtractor: (android.net.Uri) -> Unit = {},
    onNavigateToVideoTrimmer: (android.net.Uri) -> Unit = {},
    onNavigateToPerson: ((Long) -> Unit)? = null,
    onNavigateToCustomizeToolbars: (() -> Unit)? = null
) {
    LaunchedEffect(bucketName) {
        viewModel.setBucket(bucketName)
    }

    val viewerToolbarActions by viewModel.viewerToolbarActions.collectAsState()

    val context = LocalContext.current
    val resources = LocalResources.current
    val settingsRepo = viewModel.settingsRepository
    // Matches the size bucket the grid used for this item, so the placeholder key resolves.
    val placeholderSizePx = remember(viewModel) {
        derivedStateOf {
            thumbnailTargetPx(viewModel.gridCellsCount.value)
        }
    }.value
    val confirmDeleteEnabled by settingsRepo.confirmDeleteEnabledFlow.collectAsState(initial = true)
    val activity = remember(context) { UltraHdrHelper.findActivity(context) ?: (context as? android.app.Activity) }
    val window = activity?.window
    val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
    val coroutineScope = rememberCoroutineScope()

    var pendingRotateItem by remember { mutableStateOf<GalleryItem?>(null) }
    var pendingRotateDelta by remember { mutableIntStateOf(0) }
    var pendingRotateJob by remember { mutableStateOf<Job?>(null) }

    val animRotationMap = remember { mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>() }
    val targetRotationMap = remember { mutableStateMapOf<String, Float>() }

    val rotateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val item = pendingRotateItem
            val delta = if (pendingRotateDelta != 0) pendingRotateDelta else 90
            if (item != null) {
                pendingRotateDelta = 0
                viewModel.rotateMedia(context, item, delta, onSecurityException = {}) {
                    // Success callback
                }
            }
        }
        pendingRotateItem = null
    }

    val flushPendingRotation: () -> Unit = {
        val delta = pendingRotateDelta
        val item = pendingRotateItem
        if (delta != 0 && item != null) {
            pendingRotateDelta = 0
            pendingRotateJob?.cancel()
            viewModel.rotateMedia(
                context = context,
                item = item,
                degrees = delta,
                onSecurityException = { pendingIntent ->
                    pendingRotateItem = item
                    rotateLauncher.launch(
                        IntentSenderRequest.Builder(pendingIntent).build()
                    )
                }
            )
        }
    }

    val launchBounds = remember { MediaTransitionRegistry.activeLaunchBounds }
    DisposableEffect(launchBounds) {
        onDispose {
            flushPendingRotation()
            if (MediaTransitionRegistry.activeLaunchBounds === launchBounds) {
                MediaTransitionRegistry.clear()
            }
        }
    }
    val containerProgress = remember {
        Animatable(if (launchBounds != null) 0f else 1f)
    }
    var closingTargetRect by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(launchBounds) {
        if (launchBounds != null) {
            containerProgress.animateTo(1f, MotionTokens.sharedElementSpring())
        }
    }

    var hasNavigatedBack by remember { mutableStateOf(false) }
    var safeOnBackDelegate: (() -> Unit)? = null
    val safeOnBack: () -> Unit = { safeOnBackDelegate?.invoke() }
    val rawGalleryItems by viewModel.detailMedia.collectAsState()
    val initialDetailItem by viewModel.initialDetailItem.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()

    val externalItem = remember(mediaId) {
        if (mediaId.startsWith("content://") || mediaId.startsWith("file://") || mediaId.startsWith("http://") || mediaId.startsWith("https://")) {
            val parsedUri = android.net.Uri.parse(mediaId)
            val isVid = try {
                val mime = context.contentResolver.getType(parsedUri)
                mime?.startsWith("video/") == true ||
                    parsedUri.lastPathSegment?.lowercase()?.let {
                        it.endsWith(".mp4") || it.endsWith(".mkv") || it.endsWith(".mov") || it.endsWith(".webm") || it.endsWith(".avi") || it.endsWith(".3gp")
                    } == true
            } catch (_: Exception) {
                false
            }
            val fileName = try {
                var name: String? = null
                if (parsedUri.scheme == "content") {
                    context.contentResolver.query(parsedUri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) name = cursor.getString(nameIdx)
                        }
                    }
                }
                name ?: parsedUri.lastPathSegment ?: "Media"
            } catch (_: Exception) {
                parsedUri.lastPathSegment ?: "Media"
            }
            GalleryItem(
                id = mediaId,
                uri = parsedUri,
                bucketName = "External",
                dateAdded = System.currentTimeMillis() / 1000L,
                size = 0L,
                name = fileName,
                dateModified = System.currentTimeMillis() / 1000L,
                path = if (parsedUri.scheme == "file") (parsedUri.path ?: "") else "",
                isVideo = isVid,
                localExists = true
            )
        } else {
            null
        }
    }

    val galleryItems = remember(rawGalleryItems, initialDetailItem, externalItem) {
        if (externalItem != null) {
            val existingIndex = rawGalleryItems.indexOfFirst {
                it.id == mediaId || it.uri.toString() == mediaId || it.path == mediaId || it.uri == externalItem.uri
            }
            if (existingIndex >= 0) {
                rawGalleryItems
            } else {
                listOf(externalItem)
            }
        } else if (rawGalleryItems.isNotEmpty()) {
            rawGalleryItems
        } else if (initialDetailItem != null) {
            listOf(initialDetailItem!!)
        } else {
            emptyList()
        }
    }

    val maxBrightnessEnabled by settingsRepo.maxBrightnessEnabledFlow.collectAsState(initial = false)
    val viewerBlurEffect by settingsRepo.viewerBlurEffectFlow.collectAsState(initial = false)
    val viewerZoomMinimapEnabled by settingsRepo.viewerZoomMinimapEnabledFlow.collectAsState(initial = true)
    val viewerTextSelectionEnabled by settingsRepo.viewerTextSelectionEnabledFlow.collectAsState(initial = true)
    val isOcrSupported = remember { OcrEngine.isSupported() }
    val viewerFilmstripEnabled = false // Feature backed up: re-bind to settingsRepo.viewerFilmstripEnabledFlow when requested

    // Overrides screen brightness to maximum in fullscreen and restores it when leaving
    DisposableEffect(maxBrightnessEnabled) {
        if (maxBrightnessEnabled) {
            val layoutParams = window?.attributes
            if (layoutParams != null) {
                val originalBrightness = layoutParams.screenBrightness
                layoutParams.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
                window.attributes = layoutParams

                onDispose {
                    val currentParams = window.attributes
                    if (currentParams != null) {
                        currentParams.screenBrightness = originalBrightness
                        window.attributes = currentParams
                    }
                }
            } else {
                onDispose {}
            }
        } else {
            onDispose {}
        }
    }

    // Auto-navigate back safely when list is empty
    LaunchedEffect(galleryItems.isEmpty()) {
        if (galleryItems.isEmpty()) {
            safeOnBack()
        }
    }

    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val baseCanvasColor = MaterialTheme.colorScheme.surface

    // Guard against an empty item list.
    if (galleryItems.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().background(baseCanvasColor))
        return
    }

    val initialPage = remember(mediaId, galleryItems) {
        val index = galleryItems.indexOfFirst {
            it.id == mediaId || it.uri.toString() == mediaId || it.path == mediaId || (externalItem != null && it.uri == externalItem.uri)
        }
        if (index >= 0) index else 0
    }

    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { galleryItems.size }
    )

    val sharedVideoPlayerHolder = remember(context) {
        SharedVideoPlayerHolder(context.applicationContext)
    }
    DisposableEffect(sharedVideoPlayerHolder) {
        onDispose {
            sharedVideoPlayerHolder.release()
        }
    }

    var settledVideoPage by remember(mediaId) {
        mutableIntStateOf(initialPage)
    }
    LaunchedEffect(pagerState) {
        var wasScrolling = false
        snapshotFlow {
            Triple(pagerState.isScrollInProgress, pagerState.currentPage, galleryItems.size)
        }.collect { (scrolling, current, size) ->
            if (scrolling) {
                if (!wasScrolling) {
                    wasScrolling = true
                    sharedVideoPlayerHolder.onScrollStarted()
                }
            } else {
                val target = current.coerceIn(0, (size - 1).coerceAtLeast(0))
                if (wasScrolling && settledVideoPage == target) {
                    sharedVideoPlayerHolder.onScrollSettledOnSameVideo()
                }
                wasScrolling = false
                settledVideoPage = target
            }
        }
    }

    LaunchedEffect(galleryItems) {
        if (externalItem != null && galleryItems.size > 1) {
            val targetIndex = galleryItems.indexOfFirst {
                it.id == mediaId || it.uri.toString() == mediaId || it.path == mediaId || it.uri == externalItem.uri
            }
            if (targetIndex >= 0 && targetIndex != pagerState.currentPage) {
                pagerState.scrollToPage(targetIndex)
            }
        }
    }

    LaunchedEffect(pagerState.currentPage, galleryItems.size) {
        val imageLoader = context.imageLoader
        for (offset in -2..2) {
            if (offset == 0) continue
            val prefetchItem = galleryItems.getOrNull(pagerState.currentPage + offset) ?: continue
            val prefetchUri = prefetchItem.uri
            val req = if (prefetchItem.isVideo) {
                coil3.request.ImageRequest.Builder(context)
                    .data(prefetchUri)
                    .size(720, 720)
                    .precision(coil3.size.Precision.INEXACT)
                    .memoryCacheKey("video_poster_$prefetchUri@720")
                    .diskCacheKey("video_poster_$prefetchUri@720")
                    .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                    .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                    .build()
            } else {
                coil3.request.ImageRequest.Builder(context)
                    .data(prefetchUri)
                    .size(2048, 2048)
                    .precision(coil3.size.Precision.INEXACT)
                    .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                    .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                    .build()
            }
            imageLoader.enqueue(req)
        }
    }

    val currentItem = galleryItems.getOrNull(pagerState.currentPage)
    LaunchedEffect(currentItem?.id) {
        val item = currentItem
        if (item != null) {
            viewModel.syncGridScrollToMedia(bucketName, item.id)
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    val isTrashItemExists: suspend (GalleryItem) -> Boolean = { item ->
        if (bucketName == "Trash" || item.bucketName == "Trash") {
            try {
                context.contentResolver.openFileDescriptor(item.uri, "r")?.use { true } ?: false
            } catch (_: FileNotFoundException) {
                false
            } catch (_: Exception) {
                true
            }
        } else if (bucketName == "External" || item.bucketName == "External" || externalItem != null || item.uri.scheme == "content") {
            if (item.path.isNotBlank() && File(item.path).exists()) {
                val showHidden = settingsRepo.showHiddenAlbumsFlow.first()
                val isHidden = !showHidden && NoMediaUtils.isPathHiddenByNoMedia(item.path)
                !isHidden
            } else if (item.uri.scheme == "content") {
                try {
                    context.contentResolver.openAssetFileDescriptor(item.uri, "r")?.use { true }
                        ?: context.contentResolver.openInputStream(item.uri)?.use { true }
                        ?: false
                } catch (_: FileNotFoundException) {
                    false
                } catch (_: SecurityException) {
                    true
                } catch (_: Exception) {
                    true
                }
            } else if (item.uri.scheme == "file") {
                val filePath = item.path.ifBlank { item.uri.path ?: "" }
                if (filePath.isNotBlank()) File(filePath).exists() else true
            } else {
                true
            }
        } else if (item.path.isNotBlank()) {
            val file = File(item.path)
            val showHidden = settingsRepo.showHiddenAlbumsFlow.first()
            val isHidden = !showHidden && NoMediaUtils.isPathHiddenByNoMedia(item.path)
            file.exists() && !isHidden
        } else {
            true
        }
    }

    DisposableEffect(lifecycleOwner, currentItem) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val item = currentItem
                if (item != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        if (!isTrashItemExists(item)) {
                            if (item.path.isNotBlank() && bucketName != "Trash" && item.bucketName != "Trash" && item.bucketName != "External" && bucketName != "External") {
                                try {
                                    android.media.MediaScannerConnection.scanFile(
                                        context.applicationContext,
                                        arrayOf(item.path),
                                        null,
                                        null
                                    )
                                } catch (_: Exception) {}
                            }
                            withContext(Dispatchers.Main) {
                                viewModel.notifyExternalMediaModifiedOrDeleted(item.uri.toString())
                                if (galleryItems.size <= 1) {
                                    safeOnBack()
                                }
                            }
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(currentItem) {
        val item = currentItem
        if (item != null) {
            withContext(Dispatchers.IO) {
                if (!isTrashItemExists(item)) {
                    if (item.path.isNotBlank() && bucketName != "Trash" && item.bucketName != "Trash" && item.bucketName != "External" && bucketName != "External") {
                        try {
                            android.media.MediaScannerConnection.scanFile(
                                context.applicationContext,
                                arrayOf(item.path),
                                null,
                                null
                            )
                        } catch (_: Exception) {}
                    }
                    withContext(Dispatchers.Main) {
                        viewModel.notifyExternalMediaModifiedOrDeleted(item.uri.toString())
                        if (galleryItems.size <= 1) {
                            safeOnBack()
                        }
                    }
                }
            }
        }
    }

    val photoStacksEnabled by viewModel.photoStacksEnabled.collectAsState()
    val photoStackIndex by viewModel.photoStackIndex.collectAsState()
    val restorableStacksByMemberId by viewModel.restorableStacksByMemberId.collectAsState()
    val activePhotoStack = remember(photoStacksEnabled, photoStackIndex, currentItem?.id, bucketName) {
        if (!photoStacksEnabled || bucketName == "Trash") null
        else currentItem?.id?.toLongOrNull()?.let { photoStackIndex.stackForMedia(it) }
    }
    val restorablePhotoStack = remember(photoStacksEnabled, activePhotoStack, restorableStacksByMemberId, currentItem?.id, bucketName) {
        if (!photoStacksEnabled || activePhotoStack != null || bucketName == "Trash") null
        else currentItem?.id?.toLongOrNull()?.let { restorableStacksByMemberId[it] }
    }
    var lastUnstackedStack by remember { mutableStateOf<PhotoStack?>(null) }
    LaunchedEffect(lastUnstackedStack) {
        if (lastUnstackedStack != null) {
            delay(6500L)
            lastUnstackedStack = null
        }
    }
    LaunchedEffect(currentItem?.id, activePhotoStack) {
        val snap = lastUnstackedStack
        val curId = currentItem?.id?.toLongOrNull()
        if (activePhotoStack != null || (snap != null && (curId == null || curId !in snap.memberIds))) {
            lastUnstackedStack = null
        }
    }
    val activeStackMembers by produceState<List<GalleryItem>>(
        initialValue = emptyList(),
        key1 = activePhotoStack?.memberIds,
        key2 = galleryItems.size
    ) {
        val stack = activePhotoStack
        if (stack == null || stack.memberIds.size < 2) {
            value = emptyList()
        } else {
            val byId = galleryItems.associateBy { it.id.toLongOrNull() }
            val resolvedFromPager = stack.memberIds.mapNotNull { byId[it] }
            value = if (resolvedFromPager.size == stack.memberIds.size) {
                resolvedFromPager
            } else {
                viewModel.getStackMemberItems(stack.memberIds)
            }
        }
    }
    var pendingKeepBestConfirm by remember { mutableStateOf<Pair<Long, List<GalleryItem>>?>(null) }
    var pendingKeepBestBestId by remember { mutableStateOf<Long?>(null) }
    var pendingKeepBestTrashUris by remember { mutableStateOf<List<String>>(emptyList()) }
    val keepBestTrashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val urisToRemove = pendingKeepBestTrashUris
        val keptBestId = pendingKeepBestBestId
        pendingKeepBestTrashUris = emptyList()
        pendingKeepBestBestId = null
        if (result.resultCode == android.app.Activity.RESULT_OK && urisToRemove.isNotEmpty()) {
            urisToRemove.forEach { viewModel.removeMediaOptimistically(it) }
            if (keptBestId != null) {
                val keptIdStr = keptBestId.toString()
                val keptIdx = galleryItems
                    .filterNot { it.uri.toString() in urisToRemove }
                    .indexOfFirst { it.id == keptIdStr }
                if (keptIdx >= 0) {
                    coroutineScope.launch {
                        runCatching { pagerState.scrollToPage(keptIdx) }
                    }
                }
            }
            Toast.makeText(
                context,
                resources.getString(R.string.stack_kept_best_toast, urisToRemove.size),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val resolvedCurrentUri by produceState<Uri?>(initialValue = currentItem?.uri, key1 = currentItem) {
        val uri = currentItem?.uri
        value = uri
    }

    val ocr = remember(mediaId, highlightText) {
        DetailOcrViewerState(
            context = context,
            resources = resources,
            viewModel = viewModel,
            settingsRepo = settingsRepo,
            coroutineScope = coroutineScope,
            pagerState = pagerState
        )
    }
    ocr.BindEffects(
        galleryItems = galleryItems,
        rawGalleryItems = rawGalleryItems,
        currentItem = currentItem,
        mediaId = mediaId,
        highlightText = highlightText,
        resolvedCurrentUri = resolvedCurrentUri,
        isOcrSupported = isOcrSupported,
        viewerTextSelectionEnabled = viewerTextSelectionEnabled
    )

    val screenWidth = context.resources.displayMetrics.widthPixels.toFloat()
    val screenHeight = context.resources.displayMetrics.heightPixels.toFloat()

    val isFromSearch = bucketName == BucketNames.SEARCH_TEXT ||
        bucketName == BucketNames.SEARCH_SMART ||
        bucketName == "search_text" ||
        bucketName == "search_smart" ||
        !highlightText.isNullOrBlank()

    var showUi by remember { mutableStateOf(!isFromSearch) }
    var isFilmstripOverview by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showInfoCard by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showCopySheet by remember { mutableStateOf(false) }
    var showMoveSheet by remember { mutableStateOf(false) }
    var isMotionPlaying by remember { mutableStateOf(false) }
    var isMotionLooping by remember { mutableStateOf(false) }
    var isVideoScrubbing by remember { mutableStateOf(false) }
    var isFilmstripScrolling by remember { mutableStateOf(false) }
    var isStackMenuOpen by remember { mutableStateOf(false) }
    var userInteractionTrigger by remember { mutableLongStateOf(0L) }

    val isAnyToolOrMenuOpen = showMoreMenu ||
        showInfoCard ||
        showRenameDialog ||
        showDeleteConfirmDialog ||
        showCopySheet ||
        showMoveSheet ||
        isFilmstripOverview ||
        isMotionPlaying ||
        isMotionLooping ||
        isVideoScrubbing ||
        isFilmstripScrolling ||
        isStackMenuOpen ||
        ocr.textSelectionModeActive ||
        ocr.isOcrRecognizing ||
        ocr.showOcrModelDownloadSheet ||
        pendingKeepBestConfirm != null

    val hdrDisplayEnabled by settingsRepo.hdrDisplayEnabledFlow.collectAsState(initial = true)
    val ultraHdrMap = remember { mutableStateMapOf<String, Boolean>() }
    val isCurrentItemUltraHdr = currentItem?.let { ultraHdrMap[it.uri.toString()] } == true
    val isHdrSupported = remember(context) { UltraHdrHelper.isHdrSupported(context) }
    val shouldEnableHdr = isCurrentItemUltraHdr && hdrDisplayEnabled && !isFilmstripOverview && isHdrSupported

    // Dynamically manages Window HDR color mode for Ultra HDR photos per Android 14+ guidance
    DisposableEffect(shouldEnableHdr, window) {
        if (shouldEnableHdr) {
            UltraHdrHelper.setWindowHdrMode(window, true)
            onDispose {
                UltraHdrHelper.setWindowHdrMode(window, false)
            }
        } else {
            UltraHdrHelper.setWindowHdrMode(window, false)
            onDispose {}
        }
    }

    val overviewProgress by animateFloatAsState(
        targetValue = if (isFilmstripOverview) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "overviewProgress"
    )

    // Exit overview mode on hardware/gesture back with predictive back
    PredictiveBackHandler(enabled = isFilmstripOverview) { progressFlow ->
        try {
            progressFlow.collect { }
            isFilmstripOverview = false
            showUi = true
        } catch (e: CancellationException) {
            // Keep overview open if cancelled
        }
    }

    // Auto hide UI after 4 seconds of inactivity — never hide if user is using any tools or opened 3-dot menu
    LaunchedEffect(
        showUi,
        pagerState.isScrollInProgress,
        pagerState.currentPage,
        isAnyToolOrMenuOpen,
        userInteractionTrigger
    ) {
        if (showUi && !isAnyToolOrMenuOpen) {
            delay(4000)
            showUi = false
        }
    }

    LaunchedEffect(isAnyToolOrMenuOpen) {
        if (isAnyToolOrMenuOpen) {
            showUi = true
        }
    }

    var currentScale by remember { mutableStateOf(1f) }
    var pendingDeleteItem by remember { mutableStateOf<GalleryItem?>(null) }
    var pendingDeletePage by remember { mutableStateOf<Int?>(null) }
    var pendingDeleteWasPermanent by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val itemToDelete = pendingDeleteItem
            val deletedUri = itemToDelete?.uri?.toString()
            if (deletedUri != null) {
                if (pendingDeleteWasPermanent || bucketName == "Trash" || itemToDelete?.bucketName == "Trash") {
                    viewModel.deleteMediaPermanentlyOptimistically(deletedUri)
                } else {
                    viewModel.removeMediaOptimistically(deletedUri)
                }
            }
        }
        pendingDeletePage = null
        pendingDeleteItem = null
        pendingDeleteWasPermanent = false
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val itemToRestore = pendingDeleteItem
            val restoredUri = itemToRestore?.uri?.toString()
            if (restoredUri != null) {
                viewModel.restoreMediaOptimistically(restoredUri)
            }
        }
        pendingDeletePage = null
        pendingDeleteItem = null
    }

    // Auto-navigate after delete: if list becomes empty, go back; clamp if at the end
    LaunchedEffect(galleryItems.size) {
        if (galleryItems.isEmpty()) {
            safeOnBack()
        } else if (pagerState.currentPage >= galleryItems.size) {
            pagerState.scrollToPage(galleryItems.size - 1)
        }
    }

    var pendingRenameItem by remember { mutableStateOf<GalleryItem?>(null) }
    var pendingRenameNewName by remember { mutableStateOf("") }

    val renameLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val item = pendingRenameItem
            val name = pendingRenameNewName
            if (item != null && name.isNotBlank()) {
                viewModel.renameMedia(context, item, name) {
                    // Fallback
                }
            }
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        flushPendingRotation()
    }

    // Single-tap immersive mode: system bars follow the viewer chrome toggle.
    // Skipped when the global full-screen setting already keeps system bars hidden,
    // and never hide system bars while closing so underlying top/bottom bars don't jump/blink.

    var pendingVaultHideAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    DetailSystemBarsEffects(
        window = window,
        insetsController = insetsController,
        useFullScreenGlobal = useFullScreenGlobal,
        isDarkTheme = isDarkTheme,
        showUi = showUi,
        hasNavigatedBack = hasNavigatedBack
    )

    DetailCopyMoveHost(
        currentItem = currentItem,
        showCopySheet = showCopySheet,
        showMoveSheet = showMoveSheet,
        viewModel = viewModel,
        context = context,
        pendingVaultHideAction = pendingVaultHideAction,
        onDismissCopy = { showCopySheet = false },
        onDismissMove = { showMoveSheet = false },
        onRequirePin = { pendingVaultHideAction = it },
        onBack = safeOnBack
    )

    var currentExif by remember { mutableStateOf<DetailedExifData?>(null) }

    var motionPhotoInfo by remember { mutableStateOf<MotionPhotoInfo?>(null) }
    var extractedMotionVideo by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(currentItem) {
        isMotionPlaying = false
        isMotionLooping = false
        extractedMotionVideo = null
        motionPhotoInfo = null
        if (currentItem != null && !currentItem.isVideo) {
            val info = MotionPhotoHelper.getMotionPhotoInfo(context, currentItem)
            motionPhotoInfo = info
            if (info.isMotionPhoto) {
                extractedMotionVideo = MotionPhotoHelper.getOrExtractMotionVideo(context, currentItem, info)
            }
        }
    }

    LaunchedEffect(currentItem, showInfoCard) {
        if (showInfoCard && currentItem != null) {
            currentExif = extractDetailedExif(context, currentItem)
        }
    }

    // Vertical drag offset (px). When the user drags the image downward at
    // 1× zoom, this translates the pager and fades the black scrim.
    val dismissOffsetY = remember { Animatable(0f) }
    val dismissProgress = (dismissOffsetY.value.coerceAtLeast(0f) / 600f).coerceIn(0f, 1f)
    var isPredictiveBacking by remember { mutableStateOf(false) }
    var predictiveProgress by remember { mutableFloatStateOf(0f) }
    var predictiveOffsetX by remember { mutableFloatStateOf(0f) }
    val predictiveOffsetYAnim = remember { Animatable(0f) }
    val transitionProgress = containerProgress.value.coerceIn(0f, 1f)
    val predictiveFade = if (launchBounds == null) (1f - predictiveProgress * 0.42f) else 1f
    val bgAlpha = ((1f - dismissProgress) * transitionProgress * predictiveFade).coerceIn(0f, 1f)
    val dismissScale = (1f - dismissProgress * 0.15f) * (if (launchBounds == null) (1f - predictiveProgress * 0.14f) else 1f)

    val latestActiveUri by rememberUpdatedState(currentItem?.uri?.toString())

    val safeOnBackImpl: () -> Unit = remember(onBack, launchBounds) {
        {
            if (!hasNavigatedBack) {
                hasNavigatedBack = true
                showUi = false
                sharedVideoPlayerHolder.pause()
                flushPendingRotation()
                if (launchBounds != null) {
                    coroutineScope.launch {
                        val activeUri = latestActiveUri
                        val resolved = activeUri?.let {
                            MediaTransitionRegistry.resolveBounds(it)
                        } ?: launchBounds.rect
                        closingTargetRect = resolved
                        launch {
                            if (dismissOffsetY.value != 0f) {
                                dismissOffsetY.animateTo(0f, MotionTokens.sharedElementSpring())
                            }
                        }
                        containerProgress.animateTo(0f, MotionTokens.sharedElementSpring())
                        onBack()
                    }
                } else {
                    onBack()
                }
            }
        }
    }
    safeOnBackDelegate = safeOnBackImpl

    val density = LocalDensity.current
    val edgeNudgePx = with(density) { 40.dp.toPx() }
    val verticalNudgePx = with(density) { 18.dp.toPx() }

    BackHandler(enabled = ocr.textSelectionModeActive && !isFilmstripOverview && !hasNavigatedBack) {
        if (ocr.textSelectionRange != null) {
            ocr.textSelectionRange = null
            ocr.isDraggingTextSelection = false
        } else {
            ocr.textSelectionModeActive = false
            ocr.isDraggingTextSelection = false
        }
    }

    PredictiveBackHandler(enabled = !isFilmstripOverview && !hasNavigatedBack && !ocr.textSelectionModeActive) { progressFlow ->
        isPredictiveBacking = true
        predictiveProgress = 0f
        if (launchBounds != null) {
            val activeUri = latestActiveUri
            closingTargetRect = activeUri?.let {
                MediaTransitionRegistry.resolveBounds(it)
            } ?: launchBounds.rect
        }
        try {
            progressFlow.collect { backEvent ->
                val p = backEvent.progress.coerceIn(0f, 1f)
                predictiveProgress = p
                if (launchBounds != null) {
                    containerProgress.snapTo((1f - p * 0.48f).coerceIn(0.48f, 1f))
                } else {
                    val dir = if (backEvent.swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                    predictiveOffsetX = dir * p * edgeNudgePx
                    predictiveOffsetYAnim.snapTo(p * verticalNudgePx)
                }
            }
            isPredictiveBacking = false
            predictiveProgress = 0f
            predictiveOffsetX = 0f
            coroutineScope.launch { predictiveOffsetYAnim.snapTo(0f) }
            safeOnBack()
        } catch (e: CancellationException) {
            closingTargetRect = null
            val startP = predictiveProgress
            val startX = predictiveOffsetX
            // Launch on coroutineScope so the cancelled PredictiveBackHandler job does not abort animateTo.
            coroutineScope.launch {
                launch {
                    animate(
                        initialValue = startP,
                        targetValue = 0f,
                        animationSpec = MotionTokens.snappySpring()
                    ) { v, _ -> predictiveProgress = v }
                }
                launch {
                    animate(
                        initialValue = startX,
                        targetValue = 0f,
                        animationSpec = MotionTokens.snappySpring()
                    ) { v, _ -> predictiveOffsetX = v }
                }
                if (launchBounds != null) {
                    launch { containerProgress.animateTo(1f, MotionTokens.sharedElementSpring()) }
                } else {
                    launch { predictiveOffsetYAnim.animateTo(0f, MotionTokens.snappySpring()) }
                }
            }
        } finally {
            isPredictiveBacking = false
        }
    }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .background(baseCanvasColor.copy(alpha = bgAlpha)),
        contentAlignment = Alignment.Center
    ) {
        if (viewerBlurEffect && currentItem != null) {
            DetailBlurBackdrop(
                item = currentItem,
                context = context,
                isDarkTheme = isDarkTheme,
                bgAlpha = bgAlpha,
                baseCanvasColor = baseCanvasColor,
                placeholderSizePx = placeholderSizePx
            )
        }

        // NOTE: geometry is computed from the layer/shape's own draw-time `size`, NOT from
        // `containerSize` (which is only known after the first layout pass via onSizeChanged).
        // Depending on containerSize caused a one-frame full-screen "blink" before the morph began.
        val isContainerMorphing = launchBounds != null && transitionProgress < 0.999f

        val containerClipModifier = detailContainerClipModifier(
            isContainerMorphing = isContainerMorphing,
            launchBounds = launchBounds,
            closingTargetRect = closingTargetRect,
            transitionProgress = transitionProgress,
            predictiveProgress = predictiveProgress,
            dismissProgress = dismissProgress,
            predictiveOffsetX = predictiveOffsetX,
            dismissOffsetY = dismissOffsetY,
            predictiveOffsetYAnim = predictiveOffsetYAnim,
            density = density
        )

        val pagerTransformModifier = detailPagerTransformModifier(
            isContainerMorphing = isContainerMorphing,
            launchBounds = launchBounds,
            closingTargetRect = closingTargetRect,
            transitionProgress = transitionProgress,
            predictiveOffsetX = predictiveOffsetX,
            dismissOffsetY = dismissOffsetY,
            predictiveOffsetYAnim = predictiveOffsetYAnim,
            dismissScale = dismissScale
        )

        Box(modifier = Modifier.fillMaxSize().then(containerClipModifier)) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = ((currentScale <= 1.05f && kotlin.math.abs(dismissOffsetY.value) < 4f) || isFilmstripOverview) && !ocr.isDraggingTextSelection,
                modifier = Modifier
                    .fillMaxSize()
                    .then(pagerTransformModifier)
                    .detailSwipeDismiss(
                        enabled = currentScale <= 1.05f && !ocr.textSelectionModeActive && !ocr.isDraggingTextSelection,
                        offsetY = dismissOffsetY,
                        coroutineScope = coroutineScope,
                        onDismiss = safeOnBack,
                        onShowInfoCard = { showInfoCard = true }
                    ),
                key = { page -> galleryItems.getOrNull(page)?.id ?: page.toString() },
                contentPadding = PaddingValues(horizontal = (72.dp * overviewProgress.coerceIn(0f, 1f))),
                pageSpacing = (12.dp * overviewProgress.coerceIn(0f, 1f)),
            ) { page ->
                DetailPagerPage(
                    page = page,
                    galleryItems = galleryItems,
                    pagerState = pagerState,
                    targetRotationMap = targetRotationMap,
                    animRotationMap = animRotationMap,
                    viewModel = viewModel,
                    showUi = showUi,
                    onShowUiChange = { showUi = it },
                    showInfoCard = showInfoCard,
                    onShowInfoCardChange = { showInfoCard = it },
                    isFilmstripOverview = isFilmstripOverview,
                    onFilmstripOverviewChange = { isFilmstripOverview = it },
                    launchBounds = launchBounds,
                    transitionProgress = transitionProgress,
                    placeholderSizePx = placeholderSizePx,
                    sharedVideoPlayerHolder = sharedVideoPlayerHolder,
                    settledVideoPage = settledVideoPage,
                    currentScale = currentScale,
                    onCurrentScaleChange = { currentScale = it },
                    isVideoScrubbing = isVideoScrubbing,
                    onVideoScrubbingChange = { isVideoScrubbing = it },
                    isMotionPlaying = isMotionPlaying,
                    onMotionPlayingChange = { isMotionPlaying = it },
                    isMotionLooping = isMotionLooping,
                    onMotionLoopingChange = { isMotionLooping = it },
                    motionPhotoInfo = motionPhotoInfo,
                    extractedMotionVideo = extractedMotionVideo,
                    textSelectionModeActive = ocr.textSelectionModeActive,
                    onTextSelectionModeChange = { ocr.textSelectionModeActive = it },
                    textSelectionRange = ocr.textSelectionRange,
                    onTextSelectionRangeChange = { ocr.textSelectionRange = it },
                    isDraggingTextSelection = ocr.isDraggingTextSelection,
                    onDraggingTextSelectionChange = { ocr.isDraggingTextSelection = it },
                    textSelectionOwnerMediaId = ocr.textSelectionOwnerMediaId,
                    onTextSelectionOwnerMediaIdChange = { ocr.textSelectionOwnerMediaId = it },
                    selectableOcrWords = ocr.selectableOcrWords,
                    onSelectableOcrWordsChange = { ocr.selectableOcrWords = it },
                    selectableOcrImageSize = ocr.selectableOcrImageSize,
                    onSelectableOcrImageSizeChange = { ocr.selectableOcrImageSize = it },
                    activeHighlight = ocr.activeHighlight,
                    onActiveHighlightChange = { ocr.activeHighlight = it },
                    highlightOverlayVisible = ocr.highlightOverlayVisible,
                    onHighlightOverlayVisibleChange = { ocr.highlightOverlayVisible = it },
                    highlightSpotlightVisible = ocr.highlightSpotlightVisible,
                    onHighlightSpotlightVisibleChange = { ocr.highlightSpotlightVisible = it },
                    highlightRects = ocr.highlightRects,
                    highlightImageSize = ocr.highlightImageSize,
                    highlightOwnerMediaId = ocr.highlightOwnerMediaId,
                    ultraHdrMap = ultraHdrMap,
                    viewerZoomMinimapEnabled = viewerZoomMinimapEnabled,
                    overviewProgress = overviewProgress,
                    context = context,
                    resources = resources,
                    coroutineScope = coroutineScope,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope
                )
            }
        } // end containerClipModifier Box

        val isFavorite = currentItem?.id?.let { favoriteIds.contains(it) } ?: false
        val heartView = LocalView.current

        val simpleActions = rememberDetailSimpleActions(
            currentItem = currentItem,
            resolvedCurrentUri = resolvedCurrentUri,
            viewModel = viewModel,
            context = context,
            resources = resources,
            coroutineScope = coroutineScope,
            heartView = heartView,
            flushPendingRotation = flushPendingRotation,
            onNavigateToEditor = onNavigateToEditor,
            onNavigateToVideoTrimmer = onNavigateToVideoTrimmer
        )
        val deleteActions = rememberDetailDeleteActions(
            currentItem = currentItem,
            currentPage = pagerState.currentPage,
            context = context,
            resources = resources,
            coroutineScope = coroutineScope,
            viewModel = viewModel,
            restoreLauncher = restoreLauncher,
            deleteLauncher = launcher,
            confirmDeleteEnabled = confirmDeleteEnabled,
            onPendingDelete = { item, page, permanent ->
                pendingDeleteItem = item
                pendingDeletePage = page
                pendingDeleteWasPermanent = permanent
            },
            onShowDeleteConfirm = { showDeleteConfirmDialog = true }
        )
        val onRestoreAction = deleteActions.restore
        val onPermanentDeleteAction = deleteActions.permanentDelete
        val onDeleteAction = deleteActions.delete

        val onShareAction = simpleActions.share
        val onEditAction = simpleActions.edit
        val onFavoriteAction = simpleActions.favorite
        val onWallpaperAction = simpleActions.wallpaper
        val onLensAction = simpleActions.lens

        val onRotateAction = rememberDetailRotateAction(
            currentItem = currentItem,
            textSelectionModeActive = ocr.textSelectionModeActive,
            onClearTextSelection = {
                ocr.textSelectionModeActive = false
                ocr.textSelectionRange = null
                ocr.isDraggingTextSelection = false
            },
            targetRotationMap = targetRotationMap,
            animRotationMap = animRotationMap,
            pendingRotateDelta = pendingRotateDelta,
            onPendingRotate = { item, delta ->
                pendingRotateItem = item
                pendingRotateDelta = delta
            },
            pendingRotateJob = pendingRotateJob,
            onPendingRotateJob = { pendingRotateJob = it },
            coroutineScope = coroutineScope,
            flushPendingRotation = flushPendingRotation
        )

        val onVaultAction = {
            if (currentItem != null) {
                val act = context as? FragmentActivity
                if (act != null) {
                    viewModel.vaultAuthManager.authenticateForHide(
                        activity = act,
                        itemCount = 1,
                        onAuthenticated = {
                            viewModel.hideMedia(listOf(currentItem.uri), lockAfter = true)
                            safeOnBack()
                        },
                        onRequirePinDialog = { pendingVaultHideAction = it }
                    )
                }
            }
        }

        DetailTopBar(
            showUi = showUi,
            hasNavigatedBack = hasNavigatedBack,
            isPredictiveBacking = isPredictiveBacking,
            launchBounds = launchBounds,
            transitionProgress = transitionProgress,
            bgAlpha = bgAlpha,
            currentItem = currentItem,
            isCurrentItemUltraHdr = isCurrentItemUltraHdr,
            viewerTextSelectionEnabled = viewerTextSelectionEnabled,
            isOcrSupported = isOcrSupported,
            motionPhotoInfo = motionPhotoInfo,
            isFavorite = isFavorite,
            showMoreMenu = showMoreMenu,
            onShowMoreMenuChange = { showMoreMenu = it },
            restorablePhotoStack = restorablePhotoStack,
            lastUnstackedStack = lastUnstackedStack,
            onClearLastUnstacked = { lastUnstackedStack = null },
            viewerToolbarActions = viewerToolbarActions,
            resolvedCurrentUri = resolvedCurrentUri,
            textSelectionModeActive = ocr.textSelectionModeActive,
            textSelectionOwnerMediaId = ocr.textSelectionOwnerMediaId,
            isOcrRecognizing = ocr.isOcrRecognizing,
            runViewerTextRecognition = ocr.runViewerTextRecognition,
            flushPendingRotation = flushPendingRotation,
            onShowCopySheet = { showCopySheet = true },
            onShowMoveSheet = { showMoveSheet = true },
            onShowRenameDialog = { showRenameDialog = true },
            onDeleteAction = onDeleteAction,
            onEditAction = onEditAction,
            onFavoriteAction = onFavoriteAction,
            onLensAction = onLensAction,
            onRotateAction = onRotateAction,
            onShareAction = onShareAction,
            onVaultAction = onVaultAction,
            onWallpaperAction = onWallpaperAction,
            onNavigateToFrameExtractor = onNavigateToFrameExtractor,
            onNavigateToVideoTrimmer = onNavigateToVideoTrimmer,
            onBack = safeOnBack,
            onOpenInfo = { showInfoCard = true },
            onCustomizeToolbars = { onNavigateToCustomizeToolbars?.invoke() },
            onUserInteraction = { userInteractionTrigger++ },
            viewModel = viewModel,
            coroutineScope = coroutineScope
        )

        DetailInfoHost(
            showInfoCard = showInfoCard,
            onDismissInfo = { showInfoCard = false },
            galleryItems = galleryItems,
            pagerState = pagerState,
            currentExif = currentExif,
            onExifChanged = { currentExif = it },
            isCurrentItemUltraHdr = isCurrentItemUltraHdr,
            onNavigateToPerson = onNavigateToPerson,
            context = context,
            coroutineScope = coroutineScope,
            settingsRepo = settingsRepo,
            motionPhotoInfo = motionPhotoInfo,
            showUi = showUi,
            viewerFilmstripEnabled = viewerFilmstripEnabled
        )

        // ── Floating Action Dock & Motion Photo Control ──
        DetailDock(
            showUi = showUi,
            hasNavigatedBack = hasNavigatedBack,
            isPredictiveBacking = isPredictiveBacking,
            launchBounds = launchBounds,
            transitionProgress = transitionProgress,
            bgAlpha = bgAlpha,
            activePhotoStack = activePhotoStack,
            activeStackMembers = activeStackMembers,
            currentItem = currentItem,
            galleryItems = galleryItems,
            pagerState = pagerState,
            viewModel = viewModel,
            coroutineScope = coroutineScope,
            isFavorite = isFavorite,
            viewerToolbarActions = viewerToolbarActions,
            motionPhotoInfo = motionPhotoInfo,
            isMotionPlaying = isMotionPlaying,
            isMotionLooping = isMotionLooping,
            isStackMenuOpen = isStackMenuOpen,
            isFilmstripScrolling = isFilmstripScrolling,
            lastUnstackedStack = lastUnstackedStack,
            bucketName = bucketName,
            resolvedCurrentUri = resolvedCurrentUri,
            pendingKeepBestConfirm = pendingKeepBestConfirm,
            onToggleMotion = {
                isMotionLooping = !isMotionLooping
                isMotionPlaying = isMotionLooping
            },
            onFilmstripScrollingChange = { isFilmstripScrolling = it },
            onStackMenuOpenChange = { isStackMenuOpen = it },
            onClearLastUnstacked = { lastUnstackedStack = null },
            onSetLastUnstacked = { lastUnstackedStack = it },
            onPendingKeepBest = { pendingKeepBestConfirm = it },
            onShowInfo = { showInfoCard = true },
            onShowMove = { showMoveSheet = true },
            onShowCopy = { showCopySheet = true },
            onShowRename = { showRenameDialog = true },
            onUserInteraction = { userInteractionTrigger++ },
            onRestoreAction = onRestoreAction,
            onPermanentDeleteAction = onPermanentDeleteAction,
            onShareAction = onShareAction,
            onEditAction = onEditAction,
            onFavoriteAction = onFavoriteAction,
            onDeleteAction = onDeleteAction,
            onVaultAction = onVaultAction,
            onWallpaperAction = onWallpaperAction,
            onRotateAction = onRotateAction
        )
    }

    DeleteMediaConfirmDialog(
        pendingDeleteItem = if (showDeleteConfirmDialog) pendingDeleteItem else null,
        viewModel = viewModel,
        context = context,
        resources = resources,
        coroutineScope = coroutineScope,
        launcher = launcher,
        onDismiss = { showDeleteConfirmDialog = false },
        onPendingPermanent = { pendingDeleteWasPermanent = it }
    )

    RenameMediaDialogHost(
        currentItem = if (showRenameDialog) currentItem else null,
        viewModel = viewModel,
        context = context,
        onDismiss = { showRenameDialog = false },
        onPendingRename = { item, newName, intent ->
            pendingRenameItem = item
            pendingRenameNewName = newName
            renameLauncher.launch(IntentSenderRequest.Builder(intent).build())
        }
    )

    StackKeepBestDialog(
        pending = pendingKeepBestConfirm,
        activePhotoStack = activePhotoStack,
        viewModel = viewModel,
        coroutineScope = coroutineScope,
        context = context,
        resources = resources,
        keepBestTrashLauncher = keepBestTrashLauncher,
        onDismiss = { pendingKeepBestConfirm = null },
        onPendingBest = { pendingKeepBestBestId = it },
        onPendingTrashUris = { pendingKeepBestTrashUris = it }
    )

    DetailOcrModelDownloadHost(
        isOpen = ocr.showOcrModelDownloadSheet,
        isDownloading = ocr.isOcrDownloading,
        progress = ocr.ocrDownloadProgress,
        context = context,
        onDismiss = { ocr.showOcrModelDownloadSheet = false },
        onAutoRunChange = { ocr.autoRunOcrAfterDownload = it }
    )
}
