@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.inferno.gallery.ui

import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.data.ExcludedFolderMatcher
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.ui.editor.components.EditorRulerSlider
import com.inferno.gallery.ui.studios.StudioStyleCard
import com.inferno.gallery.ui.studios.StudioUndoRedoControls
import com.inferno.gallery.ui.studios.localizedBackgroundLabel
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.PhotonStudioTheme
import com.inferno.gallery.ui.theme.ShapeFull
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ── Studio Data Models ────────────────────────────────────────────────────────

data class StitchItem(
    val uri: Uri,
    val id: String = "${uri}_${System.nanoTime()}",
    val rotation: Int = 0,
    val flipHorizontal: Boolean = false,
    val trimStart: Float = 0f,
    val trimEnd: Float = 0f
)

enum class StitchOrientation { VERTICAL, HORIZONTAL }
enum class StitchScaleMode { FILL, FIT }
enum class StitchAlignment { START, CENTER, END }

enum class StitchStyle(
    @param:StringRes val labelRes: Int,
    @param:StringRes val subtitleRes: Int,
    val defaultGap: Float,
    val defaultMargin: Float,
    val defaultCorner: Float,
    val defaultBorderWidth: Float
) {
    SEAMLESS(R.string.stitch_style_seamless, R.string.stitch_style_seamless_sub, 0f, 0f, 0f, 0f),
    MODERN(R.string.stitch_style_modern, R.string.stitch_style_modern_sub, 6f, 12f, 14f, 0f),
    FILM(R.string.stitch_style_film, R.string.stitch_style_film_sub, 8f, 18f, 4f, 0f),
    POLAROID(R.string.stitch_style_polaroid, R.string.stitch_style_polaroid_sub, 10f, 16f, 6f, 6f),
    SHADOW_CARDS(R.string.stitch_style_elevated, R.string.stitch_style_elevated_sub, 12f, 16f, 16f, 2f)
}

enum class StitchFrameParam(
    @param:StringRes val labelRes: Int,
    val min: Float,
    val max: Float,
    val defaultVal: Float
) {
    GAP(R.string.studio_param_gap, 0f, 40f, 0f),
    MARGIN(R.string.studio_param_margin, 0f, 32f, 0f),
    CORNERS(R.string.studio_param_corners, 0f, 32f, 0f),
    BORDER(R.string.studio_param_border, 0f, 12f, 0f),
    TRIM_BARS(R.string.studio_param_trim_bars, 0f, 25f, 0f)
}

sealed class StitchBackground(val label: String) {
    data class Solid(val color: Color, val name: String) : StitchBackground(name)
    data class Gradient(val start: Color, val end: Color, val name: String) : StitchBackground(name)
    data class Pattern(val baseColor: Color, val dotColor: Color, val isGrid: Boolean, val name: String) : StitchBackground(name)
}

@Composable
private fun StitchBackground.localizedLabel(): String = localizedBackgroundLabel(label)

enum class StitchStudioTab(
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int
) {
    CLIPS(R.string.studio_tab_clips, R.drawable.ic_ms_image),
    STYLE(R.string.studio_tab_style, R.drawable.ic_ms_auto_fix_high),
    LAYOUT(R.string.studio_tab_layout, R.drawable.ic_ms_thin_open_in_full),
    FRAME(R.string.studio_tab_frame, R.drawable.ic_ms_thin_tune),
    BACKDROP(R.string.studio_tab_backdrop, R.drawable.ic_ms_thin_palette)
}

private data class StitchSnapshot(
    val items: List<StitchItem>,
    val orientation: StitchOrientation,
    val spacingDp: Float,
    val outerMarginDp: Float,
    val cornerRadiusDp: Float,
    val borderWidthDp: Float,
    val style: StitchStyle,
    val alignment: StitchAlignment,
    val scaleMode: StitchScaleMode,
    val background: StitchBackground
)

// ── StitchScreen Studio ───────────────────────────────────────────────────────

@Composable
fun StitchScreen(
    initialUris: List<String>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // ── Core editable state ─────────────────────────────────────────────────
    var stitchItems by remember {
        mutableStateOf(initialUris.map { StitchItem(Uri.parse(it)) })
    }
    var orientation by remember { mutableStateOf(StitchOrientation.VERTICAL) }
    var selectedStyle by remember { mutableStateOf(StitchStyle.SEAMLESS) }
    var spacingDp by remember { mutableFloatStateOf(StitchStyle.SEAMLESS.defaultGap) }
    var outerMarginDp by remember { mutableFloatStateOf(StitchStyle.SEAMLESS.defaultMargin) }
    var cornerRadiusDp by remember { mutableFloatStateOf(StitchStyle.SEAMLESS.defaultCorner) }
    var borderWidthDp by remember { mutableFloatStateOf(StitchStyle.SEAMLESS.defaultBorderWidth) }
    var alignment by remember { mutableStateOf(StitchAlignment.CENTER) }
    var scaleMode by remember { mutableStateOf(StitchScaleMode.FILL) }
    var selectedBackground by remember { mutableStateOf<StitchBackground>(StitchBackground.Solid(Color.Black, "Black")) }

    // ── Studio UI & history state ────────────────────────────────────────────
    var activeTab by remember { mutableStateOf(StitchStudioTab.STYLE) }
    var activeFrameParam by remember { mutableStateOf(StitchFrameParam.GAP) }
    var selectedClipIndex by remember { mutableIntStateOf(-1) }
    var isSaving by remember { mutableStateOf(false) }
    var showGalleryPicker by remember { mutableStateOf(false) }
    var showSaveSheet by remember { mutableStateOf(false) }

    val undoStack = remember { mutableStateListOf<StitchSnapshot>() }
    val redoStack = remember { mutableStateListOf<StitchSnapshot>() }

    fun currentSnapshot() = StitchSnapshot(
        items = stitchItems.map { it.copy() },
        orientation = orientation,
        spacingDp = spacingDp,
        outerMarginDp = outerMarginDp,
        cornerRadiusDp = cornerRadiusDp,
        borderWidthDp = borderWidthDp,
        style = selectedStyle,
        alignment = alignment,
        scaleMode = scaleMode,
        background = selectedBackground
    )

    fun restoreSnapshot(s: StitchSnapshot) {
        stitchItems = s.items
        orientation = s.orientation
        spacingDp = s.spacingDp
        outerMarginDp = s.outerMarginDp
        cornerRadiusDp = s.cornerRadiusDp
        borderWidthDp = s.borderWidthDp
        selectedStyle = s.style
        alignment = s.alignment
        scaleMode = s.scaleMode
        selectedBackground = s.background
        if (selectedClipIndex !in stitchItems.indices) selectedClipIndex = -1
    }

    fun pushUndo() {
        undoStack.add(currentSnapshot())
        if (undoStack.size > 20) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun applyStylePreset(style: StitchStyle) {
        pushUndo()
        selectedStyle = style
        spacingDp = style.defaultGap
        outerMarginDp = style.defaultMargin
        cornerRadiusDp = style.defaultCorner
        borderWidthDp = style.defaultBorderWidth
        selectedBackground = when (style) {
            StitchStyle.FILM -> StitchBackground.Solid(Color(0xFF101113), "Cinema")
            StitchStyle.POLAROID -> StitchBackground.Solid(Color(0xFFF4EFE6), "Warm Paper")
            StitchStyle.SHADOW_CARDS -> StitchBackground.Pattern(Color(0xFFF7F3EB), Color(0x26000000), false, "Dot Grid")
            else -> selectedBackground
        }
    }

    val allTrimmed = remember(stitchItems) {
        stitchItems.isNotEmpty() && stitchItems.all { it.trimStart > 0.005f || it.trimEnd > 0.005f }
    }

    // ── Gallery media for Add-more picker ──────────────────────────────────
    val database = remember { DatabaseProvider.getDatabase(context) }
    val settingsRepo = remember { SettingsRepository.getInstance(context) }
    val allMediaList by remember { database.mediaDao().observeAllMedia() }
        .collectAsState(initial = emptyList())
    val excludedFolders by remember { settingsRepo.excludedFoldersFlow }
        .collectAsState(initial = emptySet())
    val excludedPathRules by remember { settingsRepo.excludedPathRulesFlow }
        .collectAsState(initial = emptyList())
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
            showGalleryPicker -> showGalleryPicker = false
            showSaveSheet -> showSaveSheet = false
            selectedClipIndex != -1 -> selectedClipIndex = -1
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
                // ── Top Studio Bar (Matches PhotonEditorScreen & CollageScreen) ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(56.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Left: Close + Connected Undo / Redo + Reverse Order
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
                                    redoStack.add(currentSnapshot())
                                    restoreSnapshot(undoStack.removeAt(undoStack.lastIndex))
                                }
                            },
                            onRedo = {
                                if (redoStack.isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    undoStack.add(currentSnapshot())
                                    restoreSnapshot(redoStack.removeAt(redoStack.lastIndex))
                                }
                            }
                        )

                        if (stitchItems.size > 1) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    pushUndo()
                                    stitchItems = stitchItems.reversed()
                                    if (selectedClipIndex in stitchItems.indices) {
                                        selectedClipIndex = stitchItems.lastIndex - selectedClipIndex
                                    }
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_swap_horiz),
                                    contentDescription = stringResource(R.string.stitch_cd_reverse),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer {
                                            rotationZ = if (orientation == StitchOrientation.VERTICAL) 90f else 0f
                                        }
                                )
                            }
                        }
                    }

                    // Right: +N Add Photo Pill & Export Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showGalleryPicker = true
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
                                    contentDescription = stringResource(R.string.stitch_cd_add_photos),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${stitchItems.size}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                if (!isSaving && stitchItems.size >= 2) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showSaveSheet = true
                                }
                            },
                            enabled = !isSaving && stitchItems.size >= 2,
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
                                    contentDescription = stringResource(R.string.action_export),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_export),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // ── Interactive Stitch Canvas Stage ───────────────────────────
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSaving) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            ContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                            Text(
                                text = stringResource(R.string.stitch_rendering),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else {
                        StitchPreview(
                            items = stitchItems,
                            orientation = orientation,
                            style = selectedStyle,
                            spacingDp = spacingDp,
                            outerMarginDp = outerMarginDp,
                            cornerRadiusDp = cornerRadiusDp,
                            borderWidthDp = borderWidthDp,
                            background = selectedBackground,
                            alignment = alignment,
                            scaleMode = scaleMode,
                            selectedClipIndex = selectedClipIndex,
                            onSelectClip = { idx ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedClipIndex = if (selectedClipIndex == idx) -1 else idx
                            }
                        )

                        // ── Floating Per-Clip Action Pill Toolbar ────────────────
                        androidx.compose.animation.AnimatedVisibility(
                            visible = selectedClipIndex in stitchItems.indices,
                            enter = fadeIn(MotionTokens.snappySpring()) + slideInVertically(MotionTokens.snappySpring()) { it / 2 },
                            exit = fadeOut(MotionTokens.snappySpring()) + slideOutVertically(MotionTokens.snappySpring()) { it / 2 },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                        ) {
                            val clip = stitchItems.getOrNull(selectedClipIndex)
                            if (clip != null) {
                                val isTrimmed = clip.trimStart > 0.005f || clip.trimEnd > 0.005f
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
                                                val updated = stitchItems.toMutableList()
                                                updated[selectedClipIndex] = clip.copy(rotation = (clip.rotation + 90) % 360)
                                                stitchItems = updated
                                            }) {
                                                Icon(painter = painterResource(R.drawable.ic_ms_thin_rotate_right), contentDescription = stringResource(R.string.stitch_cd_rotate_90), modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        item {
                                            IconButton(onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pushUndo()
                                                val updated = stitchItems.toMutableList()
                                                updated[selectedClipIndex] = clip.copy(flipHorizontal = !clip.flipHorizontal)
                                                stitchItems = updated
                                            }) {
                                                Icon(painter = painterResource(R.drawable.ic_ms_thin_flip), contentDescription = stringResource(R.string.stitch_cd_flip_h), modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        item {
                                            IconButton(onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pushUndo()
                                                val updated = stitchItems.toMutableList()
                                                updated[selectedClipIndex] = if (isTrimmed) {
                                                    clip.copy(trimStart = 0f, trimEnd = 0f)
                                                } else {
                                                    clip.copy(trimStart = 0.045f, trimEnd = 0.055f)
                                                }
                                                stitchItems = updated
                                            }) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_ms_thin_crop),
                                                    contentDescription = stringResource(R.string.stitch_cd_trim_bars),
                                                    tint = if (isTrimmed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        if (selectedClipIndex > 0) {
                                            item {
                                                IconButton(onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    pushUndo()
                                                    val updated = stitchItems.toMutableList()
                                                    val moved = updated.removeAt(selectedClipIndex)
                                                    val newIdx = selectedClipIndex - 1
                                                    updated.add(newIdx, moved)
                                                    stitchItems = updated
                                                    selectedClipIndex = newIdx
                                                }) {
                                                    Icon(
                                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_arrow_back),
                                                        contentDescription = stringResource(R.string.stitch_cd_move_earlier),
                                                        modifier = Modifier
                                                            .size(20.dp)
                                                            .graphicsLayer {
                                                                rotationZ = if (orientation == StitchOrientation.VERTICAL) 90f else 0f
                                                            }
                                                    )
                                                }
                                            }
                                        }
                                        if (selectedClipIndex < stitchItems.lastIndex) {
                                            item {
                                                IconButton(onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    pushUndo()
                                                    val updated = stitchItems.toMutableList()
                                                    val moved = updated.removeAt(selectedClipIndex)
                                                    val newIdx = selectedClipIndex + 1
                                                    updated.add(newIdx, moved)
                                                    stitchItems = updated
                                                    selectedClipIndex = newIdx
                                                }) {
                                                    Icon(
                                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
                                                        contentDescription = stringResource(R.string.stitch_cd_move_later),
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .graphicsLayer {
                                                                rotationZ = if (orientation == StitchOrientation.VERTICAL) 90f else 0f
                                                            }
                                                    )
                                                }
                                            }
                                        }
                                        if (stitchItems.size > 2) {
                                            item {
                                                IconButton(onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    pushUndo()
                                                    val updated = stitchItems.toMutableList()
                                                    updated.removeAt(selectedClipIndex)
                                                    stitchItems = updated
                                                    selectedClipIndex = -1
                                                }) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_ms_thin_delete),
                                                        contentDescription = stringResource(R.string.stitch_cd_remove_clip),
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                        item {
                                            IconButton(onClick = { selectedClipIndex = -1 }) {
                                                Icon(painter = painterResource(R.drawable.ic_ms_thin_close), contentDescription = stringResource(R.string.action_done), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Bottom Studio Deck + M3 Expressive Darkroom Tab Dock ─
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
                        label = "stitchStudioDeck"
                    ) { tab ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(126.dp)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when (tab) {
                                StitchStudioTab.CLIPS -> {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(R.string.stitch_clips_hint),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Surface(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    pushUndo()
                                                    stitchItems = if (allTrimmed) {
                                                        stitchItems.map { it.copy(trimStart = 0f, trimEnd = 0f) }
                                                    } else {
                                                        stitchItems.map { it.copy(trimStart = 0.045f, trimEnd = 0.055f) }
                                                    }
                                                },
                                                shape = CircleShape,
                                                color = if (allTrimmed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_ms_thin_crop),
                                                        contentDescription = null,
                                                        tint = if (allTrimmed) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = stringResource(
                                                            if (allTrimmed) R.string.stitch_restore_bars else R.string.stitch_trim_all_bars
                                                        ),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = if (allTrimmed) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }

                                        ReorderableThumbnailStrip(
                                            items = stitchItems,
                                            selectedIndex = selectedClipIndex,
                                            onSelect = { idx ->
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedClipIndex = if (selectedClipIndex == idx) -1 else idx
                                            },
                                            onReorder = { from, to ->
                                                pushUndo()
                                                stitchItems = stitchItems.toMutableList().also {
                                                    it.add(to, it.removeAt(from))
                                                }
                                                selectedClipIndex = to
                                            },
                                            onRemove = { index ->
                                                if (stitchItems.size > 2) {
                                                    pushUndo()
                                                    stitchItems = stitchItems.toMutableList().also { it.removeAt(index) }
                                                    selectedClipIndex = -1
                                                } else {
                                                    Toast.makeText(context, resources.getString(R.string.stitch_need_2_images), Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            onAddMore = { showGalleryPicker = true }
                                        )
                                    }
                                }

                                StitchStudioTab.STYLE -> {
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        items(StitchStyle.entries) { style ->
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
                                                StitchStyleMiniPreview(style = style, isSelected = isSelected, modifier = Modifier.size(44.dp))
                                            }
                                        }
                                    }
                                }

                                StitchStudioTab.LAYOUT -> {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                                        verticalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        // Direction + Scale Row
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = ShapeFull,
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(3.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    StitchPillOption(
                                                        selected = orientation == StitchOrientation.VERTICAL,
                                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_unfold_more),
                                                        label = stringResource(R.string.stitch_orient_vertical),
                                                        onClick = {
                                                            pushUndo()
                                                            orientation = StitchOrientation.VERTICAL
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    StitchPillOption(
                                                        selected = orientation == StitchOrientation.HORIZONTAL,
                                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_swap_horiz),
                                                        label = stringResource(R.string.stitch_orient_horizontal),
                                                        onClick = {
                                                            pushUndo()
                                                            orientation = StitchOrientation.HORIZONTAL
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                            Surface(
                                                shape = ShapeFull,
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.weight(0.78f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(3.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    StitchPillOption(
                                                        selected = scaleMode == StitchScaleMode.FILL,
                                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_crop),
                                                        label = stringResource(R.string.stitch_scale_fill),
                                                        onClick = {
                                                            pushUndo()
                                                            scaleMode = StitchScaleMode.FILL
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    StitchPillOption(
                                                        selected = scaleMode == StitchScaleMode.FIT,
                                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_aspect_ratio),
                                                        label = stringResource(R.string.stitch_scale_fit),
                                                        onClick = {
                                                            pushUndo()
                                                            scaleMode = StitchScaleMode.FIT
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }

                                        // Cross-axis Alignment Row (Active when Fit Original is used)
                                        val alignEnabled = scaleMode == StitchScaleMode.FIT
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .alpha(if (alignEnabled) 1f else 0.45f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    if (alignEnabled) R.string.stitch_align_cross_axis else R.string.stitch_align_fit_only
                                                ),
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Surface(
                                                shape = ShapeFull,
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.width(180.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(3.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    StitchIconPillOption(
                                                        selected = alignment == StitchAlignment.START,
                                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_thin_format_align_left),
                                                        contentDescription = stringResource(R.string.stitch_cd_align_start),
                                                        onClick = {
                                                            if (alignEnabled) {
                                                                pushUndo()
                                                                alignment = StitchAlignment.START
                                                            }
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    StitchIconPillOption(
                                                        selected = alignment == StitchAlignment.CENTER,
                                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_thin_format_align_center),
                                                        contentDescription = stringResource(R.string.stitch_cd_align_center),
                                                        onClick = {
                                                            if (alignEnabled) {
                                                                pushUndo()
                                                                alignment = StitchAlignment.CENTER
                                                            }
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    StitchIconPillOption(
                                                        selected = alignment == StitchAlignment.END,
                                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_thin_format_align_right),
                                                        contentDescription = stringResource(R.string.stitch_cd_align_end),
                                                        onClick = {
                                                            if (alignEnabled) {
                                                                pushUndo()
                                                                alignment = StitchAlignment.END
                                                            }
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                StitchStudioTab.FRAME -> {
                                    val targetIndex = if (selectedClipIndex in stitchItems.indices) selectedClipIndex else -1
                                    val currentTrimPct = if (targetIndex >= 0) {
                                        (stitchItems[targetIndex].trimStart * 100f).roundToInt().toFloat()
                                    } else {
                                        ((stitchItems.firstOrNull()?.trimStart ?: 0f) * 100f).roundToInt().toFloat()
                                    }

                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            items(StitchFrameParam.entries) { param ->
                                                val isSelected = activeFrameParam == param
                                                val displayVal = when (param) {
                                                    StitchFrameParam.GAP -> "${spacingDp.roundToInt()}"
                                                    StitchFrameParam.MARGIN -> "${outerMarginDp.roundToInt()}"
                                                    StitchFrameParam.CORNERS -> "${cornerRadiusDp.roundToInt()}"
                                                    StitchFrameParam.BORDER -> "${borderWidthDp.roundToInt()}"
                                                    StitchFrameParam.TRIM_BARS -> "${currentTrimPct.roundToInt()}%"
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
                                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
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
                                                            text = displayVal,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        val activeVal = when (activeFrameParam) {
                                            StitchFrameParam.GAP -> spacingDp
                                            StitchFrameParam.MARGIN -> outerMarginDp
                                            StitchFrameParam.CORNERS -> cornerRadiusDp
                                            StitchFrameParam.BORDER -> borderWidthDp
                                            StitchFrameParam.TRIM_BARS -> currentTrimPct
                                        }
                                        EditorRulerSlider(
                                            value = activeVal,
                                            onValueChange = { v ->
                                                when (activeFrameParam) {
                                                    StitchFrameParam.GAP -> spacingDp = v

                                                    StitchFrameParam.MARGIN -> outerMarginDp = v

                                                    StitchFrameParam.CORNERS -> cornerRadiusDp = v

                                                    StitchFrameParam.BORDER -> borderWidthDp = v

                                                    StitchFrameParam.TRIM_BARS -> {
                                                        val frac = (v / 100f).coerceIn(0f, 0.25f)
                                                        stitchItems = if (targetIndex >= 0) {
                                                            stitchItems.toMutableList().also {
                                                                it[targetIndex] = it[targetIndex].copy(trimStart = frac, trimEnd = frac)
                                                            }
                                                        } else {
                                                            stitchItems.map { it.copy(trimStart = frac, trimEnd = frac) }
                                                        }
                                                    }
                                                }
                                            },
                                            range = activeFrameParam.min..activeFrameParam.max,
                                            step = 1f,
                                            defaultValue = activeFrameParam.defaultVal,
                                            valueFormatter = { v ->
                                                if (activeFrameParam == StitchFrameParam.TRIM_BARS) "${v.roundToInt()}%" else "${v.roundToInt()}dp"
                                            },
                                            showDoneButton = false
                                        )
                                    }
                                }

                                StitchStudioTab.BACKDROP -> {
                                    val bgOptions = listOf(
                                        StitchBackground.Solid(Color.Black, "Black"),
                                        StitchBackground.Solid(Color.White, "White"),
                                        StitchBackground.Solid(Color(0xFFF6F2EA), "Paper"),
                                        StitchBackground.Solid(Color(0xFF101113), "Cinema"),
                                        StitchBackground.Pattern(Color(0xFFF7F3EB), Color(0x28000000), false, "Dots"),
                                        StitchBackground.Pattern(Color(0xFF181A1F), Color(0x28FFFFFF), true, "Blueprint"),
                                        StitchBackground.Solid(MaterialTheme.colorScheme.primaryContainer, "Primary"),
                                        StitchBackground.Solid(MaterialTheme.colorScheme.secondaryContainer, "Tonal"),
                                        StitchBackground.Solid(MaterialTheme.colorScheme.tertiaryContainer, "Accent"),
                                        StitchBackground.Gradient(Color(0xFFFF8A65), Color(0xFFFFD54F), "Sunset"),
                                        StitchBackground.Gradient(Color(0xFF4FC3F7), Color(0xFF81C784), "Lagoon"),
                                        StitchBackground.Gradient(Color(0xFFCE93D8), Color(0xFF90CAF9), "Aurora"),
                                        StitchBackground.Gradient(Color(0xFF1A237E), Color(0xFF4A148C), "Cosmic"),
                                        StitchBackground.Gradient(Color(0xFF2E7D32), Color(0xFF80CBC4), "Moss")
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
                                                    pushUndo()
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
                                                    StitchBackdropCanvas(
                                                        background = bg,
                                                        isFilmStyle = false,
                                                        orientation = orientation,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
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
                            items(StitchStudioTab.entries) { tab ->
                                val isSelected = tab == activeTab
                                val containerColor by animateColorAsState(
                                    targetValue = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                                    label = "stitchTabBg"
                                )
                                val contentColor by animateColorAsState(
                                    targetValue = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                                    label = "stitchTabFg"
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
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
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

            // ── Save Options Sheet ────────────────────────────────────────────────
            if (showSaveSheet) {
                SaveOptionsSheet(
                    onDismiss = { showSaveSheet = false },
                    onSave = { format ->
                        showSaveSheet = false
                        isSaving = true
                        coroutineScope.launch(Dispatchers.IO) {
                            try {
                                saveStitchedImage(
                                    context = context,
                                    items = stitchItems,
                                    orientation = orientation,
                                    style = selectedStyle,
                                    spacingPx = spacingDp * context.resources.displayMetrics.density,
                                    outerMarginPx = outerMarginDp * context.resources.displayMetrics.density,
                                    cornerRadiusPx = cornerRadiusDp * context.resources.displayMetrics.density,
                                    borderWidthPx = borderWidthDp * resources.displayMetrics.density,
                                    alignment = alignment,
                                    scaleMode = scaleMode,
                                    background = selectedBackground,
                                    format = format
                                )
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, resources.getString(R.string.toast_stitch_saved), Toast.LENGTH_SHORT).show()
                                    isSaving = false
                                    onBack()
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                Log.e("StitchScreen", "Failed to save the stitched image", e)
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        resources.getString(
                                            R.string.collage_error_saving,
                                            e.message ?: resources.getString(R.string.stitch_err_oom)
                                        ),
                                        Toast.LENGTH_LONG
                                    ).show()
                                    isSaving = false
                                }
                            }
                        }
                    }
                )
            }

            // ── Add-More Gallery Chooser ──────────────────────────────────────────
            AnimatedVisibility(
                visible = showGalleryPicker,
                enter = fadeIn(MotionTokens.gentleSpring()) + slideInVertically(MotionTokens.gentleSpring()) { it },
                exit = fadeOut(MotionTokens.gentleSpring()) + slideOutVertically(MotionTokens.gentleSpring()) { it }
            ) {
                LocalGalleryChooser(
                    mediaList = imageMedia,
                    maxSelection = 30,
                    confirmLabelPrefix = stringResource(R.string.action_add),
                    onDismiss = { showGalleryPicker = false },
                    onConfirm = { chosenUris ->
                        pushUndo()
                        stitchItems = stitchItems + chosenUris.map { StitchItem(it) }
                        showGalleryPicker = false
                    }
                )
            }
        }
    }
}

// ── EXIF Dimensions Helper ────────────────────────────────────────────────────
