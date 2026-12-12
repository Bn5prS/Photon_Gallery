@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.inferno.gallery.ui

import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.inferno.gallery.R
import com.inferno.gallery.data.ExcludedFolderMatcher
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.ui.editor.components.EditorRulerSlider
import com.inferno.gallery.ui.studios.StudioStyleCard
import com.inferno.gallery.ui.studios.StudioUndoRedoControls
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.PhotonStudioTheme
import com.inferno.gallery.ui.theme.ShapeFull
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ── Data classes & Studio Models ──────────────────────────────────────────────

data class CollageLayout(
    @param:StringRes val nameRes: Int,
    val bounds: List<Rect>
)

data class SlotState(
    val uri: Uri,
    val rotation: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val isCropFill: Boolean = true
)

enum class CollageStyle(
    @param:StringRes val labelRes: Int,
    @param:StringRes val subtitleRes: Int,
    val defaultGap: Float,
    val defaultMargin: Float,
    val defaultCorner: Float,
    val defaultBorderWidth: Float
) {
    MODERN(R.string.collage_style_bento, R.string.collage_style_bento_sub, 5f, 10f, 16f, 0f),
    POLAROID(R.string.collage_style_polaroid, R.string.collage_style_polaroid_sub, 8f, 14f, 6f, 6f),
    FILM(R.string.collage_style_film, R.string.collage_style_film_sub, 6f, 18f, 4f, 0f),
    SCRAPBOOK(R.string.collage_style_scrapbook, R.string.collage_style_scrapbook_sub, 10f, 16f, 10f, 4f),
    ARCH(R.string.collage_style_arch, R.string.collage_style_arch_sub, 6f, 12f, 16f, 0f),
    CAPSULE(R.string.collage_style_capsule, R.string.collage_style_capsule_sub, 6f, 12f, 28f, 2f),
    DIAMOND(R.string.collage_style_geometric, R.string.collage_style_geometric_sub, 6f, 12f, 12f, 0f)
}

enum class FrameParameter(
    @param:StringRes val labelRes: Int,
    val min: Float,
    val max: Float,
    val defaultVal: Float
) {
    GAP(R.string.studio_param_gap, 0f, 28f, 5f),
    MARGIN(R.string.studio_param_margin, 0f, 32f, 10f),
    CORNERS(R.string.studio_param_corners, 0f, 32f, 16f),
    BORDER(R.string.studio_param_border, 0f, 12f, 0f)
}

sealed class CollageBackground(val label: String) {
    data class Solid(val color: Color, val name: String) : CollageBackground(name)
    data class Gradient(val start: Color, val end: Color, val name: String) : CollageBackground(name)
    data class Pattern(val baseColor: Color, val dotColor: Color, val isGrid: Boolean, val name: String) : CollageBackground(name)
}

private data class CollageSnapshot(
    val slots: List<SlotState>,
    val layoutIndex: Int,
    val style: CollageStyle
)

private enum class ChooserMode { REPLACE_SLOT, ADD_PHOTOS }

// ── CollageScreen ─────────────────────────────────────────────────────────────

@Composable
fun CollageScreen(
    initialUris: List<String>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var slotStates by remember { mutableStateOf(initialUris.map { SlotState(Uri.parse(it)) }) }
    val presets = remember(slotStates.size) { getLayoutPresets(slotStates.size) }

    var selectedStyle by remember { mutableStateOf(CollageStyle.MODERN) }
    var selectedLayoutIndex by remember { mutableIntStateOf(0) }
    val safeLayoutIndex = selectedLayoutIndex.coerceIn(0, (presets.size - 1).coerceAtLeast(0))

    var selectedSlotIndex by remember { mutableIntStateOf(-1) }
    var swapSourceIndex by remember { mutableIntStateOf(-1) }
    val undoStack = remember { mutableStateListOf<CollageSnapshot>() }
    val redoStack = remember { mutableStateListOf<CollageSnapshot>() }

    fun pushUndo() {
        undoStack.add(CollageSnapshot(slotStates.map { it.copy() }, safeLayoutIndex, selectedStyle))
        if (undoStack.size > 20) undoStack.removeAt(0)
        redoStack.clear()
    }

    var innerGap by remember { mutableFloatStateOf(CollageStyle.MODERN.defaultGap) }
    var outerMargin by remember { mutableFloatStateOf(CollageStyle.MODERN.defaultMargin) }
    var cornerRadius by remember { mutableFloatStateOf(CollageStyle.MODERN.defaultCorner) }
    var borderWidth by remember { mutableFloatStateOf(CollageStyle.MODERN.defaultBorderWidth) }
    var activeFrameParam by remember { mutableStateOf(FrameParameter.GAP) }

    val defaultBg = remember { CollageBackground.Solid(Color(0xFFF6F2EA), "Paper") }
    var selectedBackground by remember { mutableStateOf<CollageBackground>(defaultBg) }

    var selectedRatioLabel by remember { mutableStateOf("1:1") }
    var ratioValue by remember { mutableFloatStateOf(1f) }
    var activeTab by remember { mutableStateOf(CollageEditTab.STYLE) }
    var isSaving by remember { mutableStateOf(false) }
    var chooserMode by remember { mutableStateOf<ChooserMode?>(null) }

    fun applyStylePreset(style: CollageStyle) {
        pushUndo()
        selectedStyle = style
        innerGap = style.defaultGap
        outerMargin = style.defaultMargin
        cornerRadius = style.defaultCorner
        borderWidth = style.defaultBorderWidth
        selectedBackground = when (style) {
            CollageStyle.FILM -> CollageBackground.Solid(Color(0xFF101113), "Cinema")
            CollageStyle.POLAROID -> CollageBackground.Solid(Color(0xFFF4EFE6), "Warm Paper")
            CollageStyle.SCRAPBOOK -> CollageBackground.Pattern(Color(0xFFF7F3EB), Color(0x26000000), false, "Dot Grid")
            else -> selectedBackground
        }
    }

    val animatedRatio by animateFloatAsState(
        targetValue = ratioValue,
        animationSpec = MotionTokens.gentleSpring(),
        label = "collageRatioAnim"
    )
    val animatedGap by animateDpAsState(
        targetValue = innerGap.dp,
        animationSpec = MotionTokens.snappySpring(),
        label = "collageGapAnim"
    )
    val animatedMargin by animateDpAsState(
        targetValue = outerMargin.dp,
        animationSpec = MotionTokens.snappySpring(),
        label = "collageMarginAnim"
    )
    val animatedCorner by animateDpAsState(
        targetValue = cornerRadius.dp,
        animationSpec = MotionTokens.snappySpring(),
        label = "collageCornerAnim"
    )

    val database = remember { DatabaseProvider.getDatabase(context) }
    val settingsRepo = remember { SettingsRepository.getInstance(context) }
    val allMediaList by remember { database.mediaDao().observeAllMedia() }.collectAsState(initial = emptyList())
    val excludedFolders by remember { settingsRepo.excludedFoldersFlow }.collectAsState(initial = emptySet())
    val excludedPathRules by remember { settingsRepo.excludedPathRulesFlow }.collectAsState(initial = emptyList())
    val imageMedia = remember(allMediaList, excludedFolders, excludedPathRules) {
        allMediaList.filter {
            !it.isVideo &&
                it.bucketName != "Trash" &&
                it.bucketName !in excludedFolders &&
                !ExcludedFolderMatcher.matchesFilePath(it.filePath, excludedPathRules)
        }
    }

    BackHandler {
        when {
            chooserMode != null -> chooserMode = null
            swapSourceIndex != -1 -> swapSourceIndex = -1
            selectedSlotIndex != -1 -> selectedSlotIndex = -1
            else -> onBack()
        }
    }

    PhotonStudioTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // ── Top Studio Bar (Matches PhotonEditorScreen) ──────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(56.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Left: Close circle + Connected Undo / Redo M3 Expressive pills + Shuffle
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_ms_thin_close),
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        StudioUndoRedoControls(
                            canUndo = undoStack.isNotEmpty(),
                            canRedo = redoStack.isNotEmpty(),
                            onUndo = {
                                if (undoStack.isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    redoStack.add(CollageSnapshot(slotStates.map { it.copy() }, safeLayoutIndex, selectedStyle))
                                    val prev = undoStack.removeAt(undoStack.lastIndex)
                                    slotStates = prev.slots
                                    selectedLayoutIndex = prev.layoutIndex
                                    selectedStyle = prev.style
                                    selectedSlotIndex = -1
                                    swapSourceIndex = -1
                                }
                            },
                            onRedo = {
                                if (redoStack.isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    undoStack.add(CollageSnapshot(slotStates.map { it.copy() }, safeLayoutIndex, selectedStyle))
                                    val next = redoStack.removeAt(redoStack.lastIndex)
                                    slotStates = next.slots
                                    selectedLayoutIndex = next.layoutIndex
                                    selectedStyle = next.style
                                    selectedSlotIndex = -1
                                    swapSourceIndex = -1
                                }
                            }
                        )

                        if (slotStates.size > 1) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    pushUndo()
                                    slotStates = slotStates.shuffled()
                                    selectedSlotIndex = -1
                                    swapSourceIndex = -1
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_ms_thin_refresh),
                                    contentDescription = stringResource(R.string.collage_cd_shuffle),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Right: + Add Photo & Prominent Save Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (slotStates.size < 9) {
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    chooserMode = ChooserMode.ADD_PHOTOS
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.height(40.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_add),
                                        contentDescription = stringResource(R.string.collage_cd_add_photo),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "${slotStates.size}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = {
                                if (isSaving) return@Surface
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isSaving = true
                                coroutineScope.launch(Dispatchers.IO) {
                                    try {
                                        val currentLayout = presets.getOrNull(safeLayoutIndex) ?: presets[0]
                                        saveCollageToDevice(
                                            context = context,
                                            slotStates = slotStates,
                                            layout = currentLayout,
                                            style = selectedStyle,
                                            ratio = ratioValue,
                                            innerGapDp = innerGap,
                                            outerMarginDp = outerMargin,
                                            cornerRadiusDp = cornerRadius,
                                            borderWidthDp = borderWidth,
                                            background = selectedBackground
                                        )
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(context, resources.getString(R.string.toast_collage_saved), Toast.LENGTH_SHORT).show()
                                            isSaving = false
                                            onBack()
                                        }
                                    } catch (e: Exception) {
                                        Log.e("CollageScreen", "Failed to save the collage", e)
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(context, resources.getString(R.string.collage_error_saving, e.message ?: ""), Toast.LENGTH_SHORT).show()
                                            isSaving = false
                                        }
                                    }
                                }
                            },
                            enabled = !isSaving,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.height(40.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_ms_thin_save),
                                    contentDescription = stringResource(R.string.action_save),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_save),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // ── Collage Canvas Stage ─────────────────────────────────────
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSaving) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            ContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                            Text(
                                text = stringResource(R.string.collage_rendering),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else {
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            val parentWidth = maxWidth
                            val parentHeight = maxHeight
                            val parentRatio = parentWidth.value / parentHeight.value.coerceAtLeast(1f)
                            val (canvasWidth, canvasHeight) = if (parentRatio > animatedRatio) {
                                Pair(parentHeight * animatedRatio, parentHeight)
                            } else {
                                Pair(parentWidth, parentWidth / animatedRatio)
                            }

                            val safeMargin = animatedMargin.coerceAtLeast(0.dp)
                            val safeGap = animatedGap.coerceAtLeast(0.dp)
                            val safeCorner = animatedCorner.coerceAtLeast(0.dp)

                            Box(
                                modifier = Modifier
                                    .size(width = canvasWidth, height = canvasHeight)
                                    .shadow(elevation = 8.dp, shape = RoundedCornerShape(14.dp), clip = false)
                                    .clip(RoundedCornerShape(14.dp))
                            ) {
                                // Backdrop Layer (Solid / Gradient / Pattern / 35mm Film Sprockets)
                                CollageBackdropCanvas(
                                    background = selectedBackground,
                                    isFilmStyle = selectedStyle == CollageStyle.FILM,
                                    modifier = Modifier.fillMaxSize()
                                )

                                val currentLayout = presets.getOrNull(safeLayoutIndex) ?: presets.firstOrNull()
                                val extraFilmPad = if (selectedStyle == CollageStyle.FILM) 12.dp else 0.dp
                                if (currentLayout != null) {
                                    BoxWithConstraints(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(
                                                start = safeMargin,
                                                end = safeMargin,
                                                top = safeMargin + extraFilmPad,
                                                bottom = safeMargin + extraFilmPad
                                            )
                                    ) {
                                        val innerWidth = maxWidth
                                        val innerHeight = maxHeight
                                        val density = LocalDensity.current
                                        val cornerPx = with(density) { safeCorner.toPx() }
                                        val slotShape = remember(selectedStyle, cornerPx) {
                                            buildSlotShape(selectedStyle, cornerPx)
                                        }

                                        currentLayout.bounds.forEachIndexed { index, rect ->
                                            val slot = slotStates.getOrNull(index) ?: return@forEachIndexed
                                            val left = innerWidth * rect.left
                                            val top = innerHeight * rect.top
                                            val width = innerWidth * (rect.right - rect.left)
                                            val height = innerHeight * (rect.bottom - rect.top)
                                            val isSlotSelected = selectedSlotIndex == index
                                            val isSwapSource = swapSourceIndex == index
                                            val tiltDeg = if (selectedStyle == CollageStyle.SCRAPBOOK) scrapbookTiltForIndex(index) else 0f
                                            val isPolaroid = selectedStyle == CollageStyle.POLAROID

                                            Box(
                                                modifier = Modifier
                                                    .offset(x = left, y = top)
                                                    .size(width = width, height = height)
                                                    .padding(safeGap / 2)
                                                    .graphicsLayer { rotationZ = tiltDeg }
                                                    .then(
                                                        if (isPolaroid || selectedStyle == CollageStyle.SCRAPBOOK) {
                                                            Modifier
                                                                .shadow(4.dp, RoundedCornerShape(safeCorner), clip = false)
                                                                .background(Color.White, RoundedCornerShape(safeCorner))
                                                                .padding(
                                                                    start = borderWidth.coerceAtLeast(3f).dp,
                                                                    top = borderWidth.coerceAtLeast(3f).dp,
                                                                    end = borderWidth.coerceAtLeast(3f).dp,
                                                                    bottom = if (isPolaroid) (borderWidth.coerceAtLeast(4f) * 2.8f).dp else borderWidth.coerceAtLeast(3f).dp
                                                                )
                                                        } else {
                                                            Modifier
                                                        }
                                                    )
                                                    .clip(slotShape)
                                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                                    .then(
                                                        if (!isPolaroid && selectedStyle != CollageStyle.SCRAPBOOK && borderWidth > 0.2f) {
                                                            Modifier.border(borderWidth.dp, Color.White, slotShape)
                                                        } else {
                                                            Modifier
                                                        }
                                                    )
                                                    .border(
                                                        width = when {
                                                            isSwapSource -> 3.dp
                                                            isSlotSelected -> 2.5.dp
                                                            else -> 0.dp
                                                        },
                                                        color = when {
                                                            isSwapSource -> MaterialTheme.colorScheme.tertiary
                                                            isSlotSelected -> MaterialTheme.colorScheme.primary
                                                            else -> Color.Transparent
                                                        },
                                                        shape = slotShape
                                                    )
                                                    .clickable {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        if (swapSourceIndex != -1) {
                                                            if (swapSourceIndex != index) {
                                                                pushUndo()
                                                                val updated = slotStates.toMutableList()
                                                                val a = updated[swapSourceIndex]
                                                                updated[swapSourceIndex] = updated[index]
                                                                updated[index] = a
                                                                slotStates = updated
                                                                selectedSlotIndex = index
                                                            }
                                                            swapSourceIndex = -1
                                                        } else {
                                                            selectedSlotIndex = if (isSlotSelected) -1 else index
                                                        }
                                                    }
                                            ) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(LocalContext.current)
                                                        .data(slot.uri)
                                                        .build(),
                                                    contentDescription = null,
                                                    contentScale = if (slot.isCropFill) ContentScale.Crop else ContentScale.Fit,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .run {
                                                            if (isSlotSelected && swapSourceIndex == -1) {
                                                                pointerInput(index, slot.uri) {
                                                                    detectTransformGestures { _, pan, zoom, _ ->
                                                                        val updated = slotStates.toMutableList()
                                                                        val curr = updated.getOrNull(index) ?: return@detectTransformGestures
                                                                        val newScale = (curr.scale * zoom).coerceIn(1f, 8f)
                                                                        val newOffsetX = curr.offsetX + (pan.x / size.width.toFloat().coerceAtLeast(1f))
                                                                        val newOffsetY = curr.offsetY + (pan.y / size.height.toFloat().coerceAtLeast(1f))
                                                                        updated[index] = curr.copy(
                                                                            scale = newScale,
                                                                            offsetX = newOffsetX,
                                                                            offsetY = newOffsetY
                                                                        )
                                                                        slotStates = updated
                                                                    }
                                                                }
                                                            } else {
                                                                this
                                                            }
                                                        }
                                                        .graphicsLayer {
                                                            rotationZ = slot.rotation.toFloat()
                                                            scaleX = (if (slot.flipHorizontal) -1f else 1f) * slot.scale
                                                            scaleY = (if (slot.flipVertical) -1f else 1f) * slot.scale
                                                            translationX = slot.offsetX * size.width
                                                            translationY = slot.offsetY * size.height
                                                        }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ── Swap Mode Prompt Pill ─────────────────────────────────
                        androidx.compose.animation.AnimatedVisibility(
                            visible = swapSourceIndex != -1,
                            enter = fadeIn() + slideInVertically { -it / 2 },
                            exit = fadeOut() + slideOutVertically { -it / 2 },
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
                        ) {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_swap_horiz),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.collage_tap_to_swap),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    IconButton(onClick = { swapSourceIndex = -1 }, modifier = Modifier.size(28.dp)) {
                                        Icon(ImageVector.vectorResource(R.drawable.ic_ms_close), contentDescription = stringResource(R.string.action_cancel), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        // ── Floating Slot Action Pill ─────────────────────────────
                        androidx.compose.animation.AnimatedVisibility(
                            visible = selectedSlotIndex in slotStates.indices && swapSourceIndex == -1,
                            enter = fadeIn(MotionTokens.snappySpring()) + slideInVertically(MotionTokens.snappySpring()) { it / 2 },
                            exit = fadeOut(MotionTokens.snappySpring()) + slideOutVertically(MotionTokens.snappySpring()) { it / 2 },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 6.dp)
                        ) {
                            val activeSlot = slotStates.getOrNull(selectedSlotIndex)
                            if (activeSlot != null) {
                                Surface(
                                    shape = ShapeFull,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    tonalElevation = 4.dp
                                ) {
                                    LazyRow(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        item {
                                            IconButton(onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pushUndo()
                                                val updated = slotStates.toMutableList()
                                                updated[selectedSlotIndex] = activeSlot.copy(rotation = (activeSlot.rotation + 90) % 360)
                                                slotStates = updated
                                            }) {
                                                Icon(painter = painterResource(R.drawable.ic_ms_thin_rotate_right), contentDescription = stringResource(R.string.collage_cd_rotate), modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        item {
                                            IconButton(onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pushUndo()
                                                val updated = slotStates.toMutableList()
                                                updated[selectedSlotIndex] = activeSlot.copy(flipHorizontal = !activeSlot.flipHorizontal)
                                                slotStates = updated
                                            }) {
                                                Icon(painter = painterResource(R.drawable.ic_ms_thin_flip), contentDescription = stringResource(R.string.collage_cd_flip), modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        item {
                                            IconButton(onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pushUndo()
                                                val updated = slotStates.toMutableList()
                                                updated[selectedSlotIndex] = activeSlot.copy(isCropFill = !activeSlot.isCropFill, scale = 1f, offsetX = 0f, offsetY = 0f)
                                                slotStates = updated
                                            }) {
                                                Icon(
                                                    painter = painterResource(if (activeSlot.isCropFill) R.drawable.ic_ms_thin_crop else R.drawable.ic_ms_thin_open_in_full),
                                                    contentDescription = stringResource(R.string.collage_cd_fit_fill),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        if (slotStates.size > 1) {
                                            item {
                                                IconButton(onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    swapSourceIndex = selectedSlotIndex
                                                }) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_ms_thin_unfold_more),
                                                        contentDescription = stringResource(R.string.collage_cd_swap),
                                                        modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = 90f }
                                                    )
                                                }
                                            }
                                        }
                                        item {
                                            IconButton(onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                pushUndo()
                                                val updated = slotStates.toMutableList()
                                                updated[selectedSlotIndex] = activeSlot.copy(scale = 1f, offsetX = 0f, offsetY = 0f)
                                                slotStates = updated
                                            }) {
                                                Icon(painter = painterResource(R.drawable.ic_ms_thin_refresh), contentDescription = stringResource(R.string.collage_cd_reset_pan), modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        item {
                                            IconButton(onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                chooserMode = ChooserMode.REPLACE_SLOT
                                            }) {
                                                Icon(ImageVector.vectorResource(R.drawable.ic_ms_image), contentDescription = stringResource(R.string.action_replace), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        if (slotStates.size > 2) {
                                            item {
                                                IconButton(onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    pushUndo()
                                                    val updated = slotStates.toMutableList()
                                                    updated.removeAt(selectedSlotIndex)
                                                    slotStates = updated
                                                    selectedSlotIndex = -1
                                                    selectedLayoutIndex = 0
                                                }) {
                                                    Icon(painter = painterResource(R.drawable.ic_ms_thin_delete), contentDescription = stringResource(R.string.action_remove), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                                }
                                            }
                                        }
                                        item {
                                            IconButton(onClick = { selectedSlotIndex = -1 }) {
                                                Icon(painter = painterResource(R.drawable.ic_ms_thin_close), contentDescription = stringResource(R.string.action_done), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Studio Tool Deck + M3 Expressive Darkroom Tab Dock ──
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .navigationBarsPadding()
                ) {
                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = {
                            (slideInVertically(MotionTokens.snappySpring()) { it / 3 } + fadeIn(MotionTokens.snappySpring())) togetherWith
                                (slideOutVertically(MotionTokens.snappySpring()) { -it / 3 } + fadeOut(MotionTokens.snappySpring()))
                        },
                        label = "collageStudioDeck"
                    ) { tab ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(126.dp)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when (tab) {
                                CollageEditTab.STYLE -> {
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        items(CollageStyle.entries) { style ->
                                            val isSelected = selectedStyle == style
                                            StudioStyleCard(
                                                labelRes = style.labelRes,
                                                subtitleRes = style.subtitleRes,
                                                isSelected = isSelected,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    applyStylePreset(style)
                                                }
                                            ) {
                                                StyleMiniPreview(style = style, isSelected = isSelected, modifier = Modifier.size(44.dp))
                                            }
                                        }
                                    }
                                }

                                CollageEditTab.LAYOUT -> {
                                    LazyRow(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        itemsIndexed(presets) { idx, layout ->
                                            val isSelected = safeLayoutIndex == idx
                                            val bg by animateColorAsState(
                                                if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                label = "layoutTileBg"
                                            )
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (safeLayoutIndex != idx) {
                                                        pushUndo()
                                                        selectedLayoutIndex = idx
                                                    }
                                                    selectedSlotIndex = -1
                                                }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(66.dp)
                                                        .clip(RoundedCornerShape(18.dp))
                                                        .background(bg)
                                                        .border(
                                                            width = if (isSelected) 2.dp else 1.dp,
                                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                                            shape = RoundedCornerShape(18.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    LayoutPreviewIcon(layout = layout, isSelected = isSelected)
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = if (layout.nameRes != 0) stringResource(layout.nameRes) else "1-2-3",
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                CollageEditTab.FRAME -> {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        // Parameter Sub-Tool Pills
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            FrameParameter.entries.forEach { param ->
                                                val isSelected = activeFrameParam == param
                                                val curVal = when (param) {
                                                    FrameParameter.GAP -> innerGap
                                                    FrameParameter.MARGIN -> outerMargin
                                                    FrameParameter.CORNERS -> cornerRadius
                                                    FrameParameter.BORDER -> borderWidth
                                                }
                                                Surface(
                                                    onClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        activeFrameParam = param
                                                    },
                                                    shape = CircleShape,
                                                    color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = stringResource(param.labelRes),
                                                            style = MaterialTheme.typography.labelMedium.copy(
                                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                            ),
                                                            color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                        Text(
                                                            text = "${curVal.roundToInt()}",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Signature Tactile Ruler Wheel Slider (from PhotonEditorScreen)
                                        val activeValue = when (activeFrameParam) {
                                            FrameParameter.GAP -> innerGap
                                            FrameParameter.MARGIN -> outerMargin
                                            FrameParameter.CORNERS -> cornerRadius
                                            FrameParameter.BORDER -> borderWidth
                                        }
                                        EditorRulerSlider(
                                            value = activeValue,
                                            onValueChange = { v ->
                                                when (activeFrameParam) {
                                                    FrameParameter.GAP -> innerGap = v
                                                    FrameParameter.MARGIN -> outerMargin = v
                                                    FrameParameter.CORNERS -> cornerRadius = v
                                                    FrameParameter.BORDER -> borderWidth = v
                                                }
                                            },
                                            range = activeFrameParam.min..activeFrameParam.max,
                                            step = 1f,
                                            defaultValue = activeFrameParam.defaultVal,
                                            valueFormatter = { "${it.roundToInt()}dp" },
                                            showDoneButton = false
                                        )
                                    }
                                }

                                CollageEditTab.BACKGROUND -> {
                                    val bgOptions = listOf(
                                        CollageBackground.Solid(Color(0xFFF6F2EA), "Paper"),
                                        CollageBackground.Solid(Color.White, "White"),
                                        CollageBackground.Solid(Color(0xFF101113), "Cinema"),
                                        CollageBackground.Solid(Color.Black, "Black"),
                                        CollageBackground.Pattern(Color(0xFFF7F3EB), Color(0x28000000), false, "Dots"),
                                        CollageBackground.Pattern(Color(0xFF181A1F), Color(0x28FFFFFF), true, "Blueprint"),
                                        CollageBackground.Solid(MaterialTheme.colorScheme.primaryContainer, "Primary"),
                                        CollageBackground.Solid(MaterialTheme.colorScheme.secondaryContainer, "Tonal"),
                                        CollageBackground.Solid(MaterialTheme.colorScheme.tertiaryContainer, "Accent"),
                                        CollageBackground.Gradient(Color(0xFFFF8A65), Color(0xFFFFD54F), "Sunset"),
                                        CollageBackground.Gradient(Color(0xFF4FC3F7), Color(0xFF81C784), "Lagoon"),
                                        CollageBackground.Gradient(Color(0xFFCE93D8), Color(0xFF90CAF9), "Aurora"),
                                        CollageBackground.Gradient(Color(0xFF1A237E), Color(0xFF4A148C), "Cosmic"),
                                        CollageBackground.Gradient(Color(0xFF2E7D32), Color(0xFF80CBC4), "Moss")
                                    )
                                    LazyRow(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        itemsIndexed(bgOptions) { _, bg ->
                                            val isSelected = selectedBackground == bg
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedBackground = bg
                                                }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(52.dp)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .border(
                                                            width = if (isSelected) 2.5.dp else 1.dp,
                                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                            shape = RoundedCornerShape(16.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    CollageBackdropCanvas(background = bg, isFilmStyle = false, modifier = Modifier.fillMaxSize())
                                                    if (isSelected) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                                            modifier = Modifier.size(22.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    painter = painterResource(R.drawable.ic_ms_thin_check),
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(14.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = bg.localizedLabel(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                CollageEditTab.RATIO -> {
                                    val ratios = listOf(
                                        "1:1" to 1f,
                                        "4:5" to 4f / 5f,
                                        "4:3" to 4f / 3f,
                                        "3:4" to 3f / 4f,
                                        "3:2" to 3f / 2f,
                                        "2:3" to 2f / 3f,
                                        "16:9" to 16f / 9f,
                                        "9:16" to 9f / 16f
                                    )
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        itemsIndexed(ratios) { _, (label, value) ->
                                            val isSelected = selectedRatioLabel == label
                                            Surface(
                                                shape = RoundedCornerShape(18.dp),
                                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                                border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedRatioLabel = label
                                                    ratioValue = value
                                                }
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                                ) {
                                                    val boxW = if (value >= 1f) 22.dp else (22f * value).coerceAtLeast(10f).dp
                                                    val boxH = if (value <= 1f) 22.dp else (22f / value).coerceAtLeast(10f).dp
                                                    Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(width = boxW, height = boxH)
                                                                .border(
                                                                    width = 1.6.dp,
                                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    shape = RoundedCornerShape(3.dp)
                                                                )
                                                        )
                                                    }
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                        ),
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ── Google Photos Pitch-Black Tab Dock ─────────────────────
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(CollageEditTab.entries) { tab ->
                                val isSelected = tab == activeTab
                                val containerColor by animateColorAsState(
                                    targetValue = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                                    label = "collageTabBg"
                                )
                                val contentColor by animateColorAsState(
                                    targetValue = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                                    label = "collageTabFg"
                                )

                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        activeTab = tab
                                    },
                                    shape = CircleShape,
                                    color = containerColor
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(id = tab.iconRes),
                                            contentDescription = null,
                                            tint = contentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(tab.labelRes),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = contentColor,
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

            // ── Local Gallery Chooser overlay ────────────────────────────────────
            AnimatedVisibility(
                visible = chooserMode != null,
                enter = fadeIn(MotionTokens.gentleSpring()) + slideInVertically(MotionTokens.gentleSpring()) { it },
                exit = fadeOut(MotionTokens.gentleSpring()) + slideOutVertically(MotionTokens.gentleSpring()) { it }
            ) {
                val isAddMode = chooserMode == ChooserMode.ADD_PHOTOS
                val maxPick = if (isAddMode) (9 - slotStates.size).coerceAtLeast(1) else slotStates.size
                LocalGalleryChooser(
                    mediaList = imageMedia,
                    maxSelection = maxPick,
                    confirmLabelPrefix = stringResource(if (isAddMode) R.string.action_add else R.string.action_replace),
                    onDismiss = { chooserMode = null },
                    onConfirm = { chosenUris: List<Uri> ->
                        pushUndo()
                        if (isAddMode) {
                            slotStates = slotStates + chosenUris.map { SlotState(uri = it) }
                            selectedLayoutIndex = 0
                        } else {
                            val updated = slotStates.toMutableList()
                            chosenUris.forEachIndexed { index: Int, uri: Uri ->
                                val targetIndex = (selectedSlotIndex.coerceAtLeast(0) + index) % updated.size
                                updated[targetIndex] = SlotState(uri = uri)
                            }
                            slotStates = updated
                        }
                        selectedSlotIndex = -1
                        chooserMode = null
                    }
                )
            }
        }
    }
}

// ── Backdrop & Style Mini Previews ───────────────────────────────────────────
