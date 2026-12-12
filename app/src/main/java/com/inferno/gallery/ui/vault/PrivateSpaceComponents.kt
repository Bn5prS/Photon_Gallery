package com.inferno.gallery.ui.vault

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.inferno.gallery.R
import com.inferno.gallery.data.VaultAuthManager
import com.inferno.gallery.data.db.VaultMediaEntity
import com.inferno.gallery.data.viewerBlurEffectFlow
import com.inferno.gallery.ui.GalleryViewModel
import com.inferno.gallery.ui.VideoPlayerItem
import com.inferno.gallery.ui.components.findItemAtOffset
import com.inferno.gallery.ui.components.runGridDragAutoScrollLoop
import com.inferno.gallery.ui.getViewableVaultFile
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun VaultMediaViewerDialog(
    items: List<VaultMediaEntity>,
    initialItem: VaultMediaEntity,
    viewModel: GalleryViewModel,
    onDismiss: () -> Unit,
    onUnhide: (VaultMediaEntity) -> Unit,
    onDelete: (VaultMediaEntity) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val initialIndex = remember(initialItem.id, items) {
        items.indexOfFirst { it.id == initialItem.id }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { items.size }
    )
    LaunchedEffect(items.size) {
        if (items.isEmpty()) {
            onDismiss()
        } else if (pagerState.currentPage >= items.size) {
            pagerState.scrollToPage(items.size - 1)
        }
    }

    var showUi by remember { mutableStateOf(true) }
    var currentScale by remember { mutableFloatStateOf(1f) }
    var pendingActionItemId by remember { mutableStateOf<Long?>(null) }
    val dismissOffsetY = remember { Animatable(0f) }
    val dismissProgress = (kotlin.math.abs(dismissOffsetY.value) / 600f).coerceIn(0f, 1f)
    val bgAlpha = (1f - dismissProgress).coerceIn(0f, 1f)
    val viewerBlurEffect by viewModel.settingsRepository.viewerBlurEffectFlow.collectAsState(initial = false)
    val clampedPage = pagerState.currentPage.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val currentItem = items.getOrNull(clampedPage) ?: initialItem

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.setFlags(
                android.view.WindowManager.LayoutParams.FLAG_SECURE,
                android.view.WindowManager.LayoutParams.FLAG_SECURE
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = bgAlpha))
        ) {
            if (viewerBlurEffect) {
                val blurFile by produceState<File?>(initialValue = null, currentItem.vaultFileName) {
                    value = viewModel.getViewableVaultFile(currentItem)
                }
                blurFile?.let { file ->
                    val blurRequest = remember(file, currentItem.id) {
                        ImageRequest.Builder(context)
                            .data(file)
                            .size(96, 96)
                            .crossfade(true)
                            .build()
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        AsyncImage(
                            model = blurRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = 1.28f
                                    scaleY = 1.28f
                                }
                                .blur(72.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                                .alpha(0.90f * bgAlpha)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.62f * bgAlpha),
                                        0.28f to Color.Black.copy(alpha = 0.44f * bgAlpha),
                                        0.72f to Color.Black.copy(alpha = 0.44f * bgAlpha),
                                        1f to Color.Black.copy(alpha = 0.64f * bgAlpha)
                                    )
                                )
                        )
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                userScrollEnabled = currentScale <= 1.05f && kotlin.math.abs(dismissOffsetY.value) < 4f,
                key = { page -> items.getOrNull(page)?.id ?: page },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = 1f - dismissProgress * 0.15f
                        translationY = dismissOffsetY.value
                        scaleX = s
                        scaleY = s
                    }
                    .pointerInput(currentScale) {
                        if (currentScale > 1.05f) return@pointerInput
                        val velocityTracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = { velocityTracker.resetTracking() },
                            onDragEnd = {
                                val velocity = velocityTracker.calculateVelocity().y
                                coroutineScope.launch {
                                    if (kotlin.math.abs(dismissOffsetY.value) > 200f || kotlin.math.abs(velocity) > 800f) {
                                        onDismiss()
                                    } else {
                                        dismissOffsetY.animateTo(0f, MotionTokens.snappySpring())
                                    }
                                }
                            },
                            onDragCancel = {
                                coroutineScope.launch {
                                    dismissOffsetY.animateTo(0f, MotionTokens.snappySpring())
                                }
                            }
                        ) { change, dragAmount ->
                            velocityTracker.addPointerInputChange(change)
                            coroutineScope.launch {
                                dismissOffsetY.snapTo(dismissOffsetY.value + dragAmount)
                            }
                        }
                    }
            ) { page ->
                val pageItem = items.getOrNull(page) ?: return@HorizontalPager
                val viewableResult by produceState<Pair<Boolean, File?>>(
                    initialValue = false to null,
                    pageItem.vaultFileName
                ) {
                    value = true to viewModel.getViewableVaultFile(pageItem)
                }

                val scale = remember(pageItem.id) { mutableFloatStateOf(1f) }
                val offsetX = remember(pageItem.id) { mutableFloatStateOf(0f) }
                val offsetY = remember(pageItem.id) { mutableFloatStateOf(0f) }
                val animJob = remember(pageItem.id) { mutableStateOf<Job?>(null) }

                LaunchedEffect(pagerState.currentPage, pageItem.id) {
                    if (pagerState.currentPage != page) {
                        scale.floatValue = 1f
                        offsetX.floatValue = 0f
                        offsetY.floatValue = 0f
                    } else {
                        currentScale = scale.floatValue
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    val (hasLoaded, file) = viewableResult
                    if (!hasLoaded) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else if (file == null) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_lock),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = stringResource(R.string.vault_decrypt_failed),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    } else if (pageItem.isVideo) {
                        VideoPlayerItem(
                            uri = Uri.fromFile(file),
                            isCurrentPage = page == pagerState.currentPage,
                            showControls = showUi,
                            onTap = { showUi = !showUi },
                            onScaleChanged = { newScale ->
                                if (page == pagerState.currentPage) {
                                    currentScale = newScale
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        var imageAspectRatio by remember(pageItem.id) { mutableFloatStateOf(1f) }
                        var containerSize by remember { mutableStateOf(IntSize.Zero) }
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(file)
                                .crossfade(true)
                                .build(),
                            contentDescription = pageItem.fileName,
                            contentScale = ContentScale.Fit,
                            onSuccess = { state ->
                                val s = state.painter.intrinsicSize
                                if (s.width > 0f && s.height > 0f && s.width.isFinite() && s.height.isFinite()) {
                                    imageAspectRatio = s.width / s.height
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .align(Alignment.Center)
                                .onSizeChanged { containerSize = it }
                                .pointerInput(pageItem.id) {
                                    detectTapGestures(
                                        onTap = { showUi = !showUi },
                                        onDoubleTap = { centroid ->
                                            animJob.value?.cancel()
                                            animJob.value = coroutineScope.launch {
                                                val cw = size.width.toFloat()
                                                val ch = size.height.toFloat()
                                                if (scale.floatValue > 1.05f) {
                                                    launch {
                                                        animate(
                                                            initialValue = scale.floatValue,
                                                            targetValue = 1f,
                                                            animationSpec = MotionTokens.sharedElementSpring()
                                                        ) { v, _ ->
                                                            val c = v.coerceAtLeast(1f)
                                                            scale.floatValue = c
                                                            if (page == pagerState.currentPage) currentScale = c
                                                        }
                                                    }
                                                    launch { animate(offsetX.floatValue, 0f, animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> offsetX.floatValue = v } }
                                                    launch { animate(offsetY.floatValue, 0f, animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> offsetY.floatValue = v } }
                                                } else {
                                                    val targetScale = 3.0f
                                                    val imgW = if (imageAspectRatio > 0f) minOf(cw, ch * imageAspectRatio) else cw
                                                    val imgH = if (imageAspectRatio > 0f && imageAspectRatio.isFinite()) imgW / imageAspectRatio else ch
                                                    val maxX = maxOf(0f, (imgW * targetScale - cw) / 2f)
                                                    val maxY = maxOf(0f, (imgH * targetScale - ch) / 2f)
                                                    val targetX = -(centroid.x - cw / 2f) * (targetScale - 1f)
                                                    val targetY = -(centroid.y - ch / 2f) * (targetScale - 1f)
                                                    launch {
                                                        animate(
                                                            initialValue = scale.floatValue,
                                                            targetValue = targetScale,
                                                            animationSpec = MotionTokens.sharedElementSpring()
                                                        ) { v, _ ->
                                                            val c = v.coerceAtLeast(0.05f)
                                                            scale.floatValue = c
                                                            if (page == pagerState.currentPage) currentScale = c
                                                        }
                                                    }
                                                    launch { animate(offsetX.floatValue, targetX.coerceIn(-maxX, maxX), animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> offsetX.floatValue = v } }
                                                    launch { animate(offsetY.floatValue, targetY.coerceIn(-maxY, maxY), animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> offsetY.floatValue = v } }
                                                }
                                            }
                                        }
                                    )
                                }
                                .pointerInput(pageItem.id) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        var accumulatedZoom = 1f
                                        var accumulatedPan = Offset.Zero
                                        var pastTouchSlop = false
                                        val touchSlop = viewConfiguration.touchSlop
                                        val velocityTracker = VelocityTracker()
                                        val cw = size.width.toFloat()
                                        val ch = size.height.toFloat()

                                        do {
                                            val event = awaitPointerEvent()
                                            val pressedCount = event.changes.count { it.pressed }
                                            if (pressedCount == 1) {
                                                event.changes.firstOrNull { it.pressed }?.let { velocityTracker.addPointerInputChange(it) }
                                            }
                                            val isZoomed = scale.floatValue > 1.02f
                                            val isMultiTouch = pressedCount >= 2
                                            val zoomChange = event.calculateZoom()
                                            val panChange = event.calculatePan()

                                            if (!pastTouchSlop) {
                                                accumulatedZoom *= zoomChange
                                                accumulatedPan += panChange
                                                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                                val zoomMotion = kotlin.math.abs(1f - accumulatedZoom) * centroidSize
                                                val panMotion = accumulatedPan.getDistance()
                                                if (zoomMotion > touchSlop || (isZoomed && panMotion > touchSlop) || isMultiTouch) {
                                                    pastTouchSlop = true
                                                }
                                            }

                                            if (pastTouchSlop && (zoomChange != 1f || panChange != Offset.Zero || isMultiTouch)) {
                                                val centroid = event.calculateCentroid(useCurrent = false)
                                                animJob.value?.cancel()
                                                val oldScale = scale.floatValue
                                                val newScale = (oldScale * zoomChange).coerceIn(1f, 10f)
                                                val ratio = if (oldScale > 0f) newScale / oldScale else 1f
                                                val imgW = if (imageAspectRatio > 0f) minOf(cw, ch * imageAspectRatio) else cw
                                                val imgH = if (imageAspectRatio > 0f && imageAspectRatio.isFinite()) imgW / imageAspectRatio else ch
                                                val maxX = maxOf(0f, (imgW * newScale - cw) / 2f)
                                                val maxY = maxOf(0f, (imgH * newScale - ch) / 2f)

                                                val cx = centroid.x - cw / 2f
                                                val cy = centroid.y - ch / 2f
                                                val nextX = if (newScale > 1f) ((offsetX.floatValue - cx) * ratio + cx + panChange.x).coerceIn(-maxX, maxX) else 0f
                                                val nextY = if (newScale > 1f) ((offsetY.floatValue - cy) * ratio + cy + panChange.y).coerceIn(-maxY, maxY) else 0f

                                                scale.floatValue = newScale
                                                offsetX.floatValue = nextX
                                                offsetY.floatValue = nextY
                                                if (page == pagerState.currentPage) currentScale = newScale

                                                if (isMultiTouch || isZoomed) {
                                                    event.changes.forEach { it.consume() }
                                                }
                                            }
                                        } while (event.changes.any { it.pressed })

                                        if (scale.floatValue > 1.05f && pastTouchSlop) {
                                            val velocity = velocityTracker.calculateVelocity()
                                            val imgW = if (imageAspectRatio > 0f) minOf(cw, ch * imageAspectRatio) else cw
                                            val imgH = if (imageAspectRatio > 0f && imageAspectRatio.isFinite()) imgW / imageAspectRatio else ch
                                            val maxX = maxOf(0f, (imgW * scale.floatValue - cw) / 2f)
                                            val maxY = maxOf(0f, (imgH * scale.floatValue - ch) / 2f)
                                            val targetFlingX = (offsetX.floatValue + velocity.x * 0.35f).coerceIn(-maxX, maxX)
                                            val targetFlingY = (offsetY.floatValue + velocity.y * 0.35f).coerceIn(-maxY, maxY)
                                            animJob.value?.cancel()
                                            animJob.value = coroutineScope.launch {
                                                launch {
                                                    animate(
                                                        offsetX.floatValue, targetFlingX,
                                                        initialVelocity = velocity.x,
                                                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessVeryLow)
                                                    ) { v, _ -> offsetX.floatValue = v }
                                                }
                                                launch {
                                                    animate(
                                                        offsetY.floatValue, targetFlingY,
                                                        initialVelocity = velocity.y,
                                                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessVeryLow)
                                                    ) { v, _ -> offsetY.floatValue = v }
                                                }
                                            }
                                        } else if (scale.floatValue in 1.0f..1.05f && (offsetX.floatValue != 0f || offsetY.floatValue != 0f || scale.floatValue != 1f)) {
                                            animJob.value?.cancel()
                                            animJob.value = coroutineScope.launch {
                                                launch {
                                                    animate(scale.floatValue, 1f, animationSpec = MotionTokens.sharedElementSpring()) { v, _ ->
                                                        val c = v.coerceAtLeast(1f)
                                                        scale.floatValue = c
                                                        if (page == pagerState.currentPage) currentScale = c
                                                    }
                                                }
                                                launch { animate(offsetX.floatValue, 0f, animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> offsetX.floatValue = v } }
                                                launch { animate(offsetY.floatValue, 0f, animationSpec = MotionTokens.sharedElementSpring()) { v, _ -> offsetY.floatValue = v } }
                                            }
                                        }
                                    }
                                }
                                .graphicsLayer {
                                    val safeScale = scale.floatValue.coerceAtLeast(0.05f)
                                    scaleX = safeScale
                                    scaleY = safeScale
                                    translationX = offsetX.floatValue
                                    translationY = offsetY.floatValue
                                }
                        )
                    }
                }
            }

            // Top overlay bar
            AnimatedVisibility(
                visible = showUi,
                enter = fadeIn(MotionTokens.fastEffectsSpec()),
                exit = fadeOut(MotionTokens.fastEffectsSpec()),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        FilledTonalIconButton(
                            onClick = onDismiss,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.6f),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(ImageVector.vectorResource(R.drawable.ic_ms_arrow_back), contentDescription = stringResource(R.string.cd_close))
                        }
                        if (items.size > 1) {
                            Surface(
                                shape = ShapeFull,
                                color = Color.Black.copy(alpha = 0.55f),
                                contentColor = Color.White
                            ) {
                                Text(
                                    text = "${pagerState.currentPage + 1} / ${items.size}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val isActionBusy = pendingActionItemId == currentItem.id
                        FilledTonalIconButton(
                            enabled = !isActionBusy,
                            onClick = {
                                pendingActionItemId = currentItem.id
                                onUnhide(currentItem)
                            },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.6f),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(ImageVector.vectorResource(R.drawable.ic_ms_visibility), contentDescription = stringResource(R.string.vault_unhide))
                        }
                        FilledTonalIconButton(
                            enabled = !isActionBusy,
                            onClick = {
                                onDelete(currentItem)
                            },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.6f),
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(ImageVector.vectorResource(R.drawable.ic_ms_delete), contentDescription = stringResource(R.string.action_delete))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VaultPinVerifyDialog(
    vaultAuthManager: VaultAuthManager,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val attemptVerify = {
        if (pin.length == 4) {
            val lockout = vaultAuthManager.getRemainingLockoutSeconds(context)
            if (lockout > 0) {
                errorMsg = resources.getString(R.string.vault_lockout_wait, lockout)
            } else if (vaultAuthManager.verifyPin(context, pin)) {
                onVerified()
            } else {
                val rem = vaultAuthManager.getRemainingLockoutSeconds(context)
                errorMsg = if (rem > 0) resources.getString(R.string.vault_lockout_wait, rem) else resources.getString(R.string.toast_pin_incorrect)
                pin = ""
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ShapeExtraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                stringResource(R.string.vault_enter_pin_dialog_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.vault_enter_pin_dialog_msg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        if (input.length <= 4 && input.all { it.isDigit() }) {
                            pin = input
                            errorMsg = null
                        }
                    },
                    singleLine = true,
                    shape = ShapeLarge,
                    label = { Text(stringResource(R.string.vault_4_digit_pin_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { attemptVerify() }
                    ),
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = pin.length == 4,
                shape = ShapeFull,
                onClick = attemptVerify
            ) {
                Text(stringResource(R.string.action_verify), fontWeight = FontWeight.Medium)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = ShapeFull) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

internal fun Modifier.vaultGridDragSelectGesture(
    lazyGridState: LazyGridState,
    entries: List<VaultGridEntry>,
    headerOffset: Int,
    selectedIds: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    haptic: HapticFeedback,
    coroutineScope: CoroutineScope
): Modifier = composed {
    val currentEntries by rememberUpdatedState(entries)
    val currentHeaderOffset by rememberUpdatedState(headerOffset)
    val currentSelectedIds by rememberUpdatedState(selectedIds)
    val currentOnSelectionChange by rememberUpdatedState(onSelectionChange)

    Modifier.pointerInput(lazyGridState) {
        var dragStartIndex = -1
        var lastHitIndex = -1
        var baseSelectedIds = emptySet<Long>()
        var isSelecting = true
        var currentDragPosition: Offset? = null
        var autoScrollJob: Job? = null

        val autoScrollThresholdPx = with(density) { 72.dp.toPx() }
        val maxScrollSpeedPx = with(density) { 24.dp.toPx() }

        fun applySelectionForIndex(targetIndex: Int) {
            if (dragStartIndex == -1 || targetIndex == -1) return
            val adjustedStart = dragStartIndex - currentHeaderOffset
            val adjustedTarget = targetIndex - currentHeaderOffset
            if (adjustedStart < 0 || adjustedTarget < 0) return

            val list = currentEntries
            if (list.isEmpty()) return
            val start = minOf(adjustedStart, adjustedTarget).coerceIn(0, list.lastIndex)
            val end = maxOf(adjustedStart, adjustedTarget).coerceIn(0, list.lastIndex)

            val rangeIds = mutableSetOf<Long>()
            for (i in start..end) {
                val entry = list[i]
                if (entry is VaultGridEntry.Media) {
                    rangeIds.add(entry.entity.id)
                }
            }
            val updated = if (isSelecting) baseSelectedIds + rangeIds else baseSelectedIds - rangeIds
            currentOnSelectionChange(updated)
        }

        fun startAutoScrollIfNeeded() {
            if (autoScrollJob?.isActive == true) return
            autoScrollJob = coroutineScope.launch {
                runGridDragAutoScrollLoop(
                    lazyGridState = lazyGridState,
                    autoScrollThresholdPx = autoScrollThresholdPx,
                    maxScrollSpeedPx = maxScrollSpeedPx,
                    shouldContinue = { dragStartIndex != -1 },
                    currentPosition = { currentDragPosition },
                    onScrolledHit = { newHit ->
                        if (newHit != lastHitIndex) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastHitIndex = newHit
                            applySelectionForIndex(newHit)
                        }
                    }
                )
            }
        }

        detectDragGesturesAfterLongPress(
            onDragStart = { offset ->
                val rawHit = findItemAtOffset(lazyGridState, offset) ?: return@detectDragGesturesAfterLongPress
                val hitIdx = rawHit - currentHeaderOffset
                val hitEntry = currentEntries.getOrNull(hitIdx) as? VaultGridEntry.Media ?: return@detectDragGesturesAfterLongPress
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                baseSelectedIds = currentSelectedIds
                isSelecting = !baseSelectedIds.contains(hitEntry.entity.id)
                dragStartIndex = rawHit
                lastHitIndex = rawHit
                currentDragPosition = offset
                applySelectionForIndex(rawHit)
                startAutoScrollIfNeeded()
            },
            onDrag = { change, _ ->
                change.consume()
                val pos = change.position
                currentDragPosition = pos
                val currentHit = findItemAtOffset(lazyGridState, pos)
                if (currentHit != null && currentHit != lastHitIndex && dragStartIndex != -1) {
                    if (currentHit - currentHeaderOffset >= 0) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        lastHitIndex = currentHit
                        applySelectionForIndex(currentHit)
                    }
                }
                startAutoScrollIfNeeded()
            },
            onDragEnd = {
                autoScrollJob?.cancel()
                autoScrollJob = null
                currentDragPosition = null
                dragStartIndex = -1
                lastHitIndex = -1
            },
            onDragCancel = {
                autoScrollJob?.cancel()
                autoScrollJob = null
                currentDragPosition = null
                dragStartIndex = -1
                lastHitIndex = -1
            }
        )
    }
}
