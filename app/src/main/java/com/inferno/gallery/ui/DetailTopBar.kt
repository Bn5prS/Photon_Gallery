package com.inferno.gallery.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.MotionPhotoHelper
import com.inferno.gallery.data.MotionPhotoInfo
import com.inferno.gallery.data.PhotoStack
import com.inferno.gallery.ui.components.MediaTransitionRegistry
import com.inferno.gallery.ui.components.ViewerTopTextIconButton
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.utils.ClipboardImageHelper
import com.inferno.gallery.ui.utils.PhotoPrintHelper
import com.inferno.gallery.ui.utils.resolveDisplayDateSeconds
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val detailTopBarFormatterCache = ConcurrentHashMap<String, DateTimeFormatter>()

private fun detailTopBarFormatter(pattern: String): DateTimeFormatter {
    val locale = Locale.getDefault()
    return detailTopBarFormatterCache.getOrPut("$pattern|${locale.toLanguageTag()}") {
        DateTimeFormatter.ofPattern(pattern, locale)
    }
}

@Composable
internal fun BoxScope.DetailTopBar(
    showUi: Boolean,
    hasNavigatedBack: Boolean,
    isPredictiveBacking: Boolean,
    launchBounds: MediaTransitionRegistry.LaunchBounds?,
    transitionProgress: Float,
    bgAlpha: Float,
    currentItem: GalleryItem?,
    isCurrentItemUltraHdr: Boolean,
    viewerTextSelectionEnabled: Boolean,
    isOcrSupported: Boolean,
    motionPhotoInfo: MotionPhotoInfo?,
    isFavorite: Boolean,
    showMoreMenu: Boolean,
    onShowMoreMenuChange: (Boolean) -> Unit,
    restorablePhotoStack: PhotoStack?,
    lastUnstackedStack: PhotoStack?,
    onClearLastUnstacked: () -> Unit,
    viewerToolbarActions: List<String>,
    resolvedCurrentUri: android.net.Uri?,
    textSelectionModeActive: Boolean,
    textSelectionOwnerMediaId: String?,
    isOcrRecognizing: Boolean,
    runViewerTextRecognition: () -> Unit,
    flushPendingRotation: () -> Unit,
    onBack: () -> Unit,
    onOpenInfo: () -> Unit,
    onCustomizeToolbars: () -> Unit,
    onUserInteraction: () -> Unit,
    onShowCopySheet: () -> Unit,
    onShowMoveSheet: () -> Unit,
    onShowRenameDialog: () -> Unit,
    onDeleteAction: () -> Unit,
    onEditAction: () -> Unit,
    onFavoriteAction: () -> Unit,
    onLensAction: () -> Unit,
    onRotateAction: () -> Unit,
    onShareAction: () -> Unit,
    onVaultAction: () -> Unit,
    onWallpaperAction: () -> Unit,
    onNavigateToFrameExtractor: (android.net.Uri) -> Unit,
    onNavigateToVideoTrimmer: (android.net.Uri) -> Unit,
    viewModel: GalleryViewModel,
    coroutineScope: CoroutineScope
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    AnimatedVisibility(
        visible = showUi && !hasNavigatedBack && !isPredictiveBacking && (launchBounds == null || transitionProgress > 0.65f),
        enter = fadeIn(MotionTokens.gentleSpring()) +
            slideInVertically(MotionTokens.gentleSpring()) { -it },
        exit = fadeOut(MotionTokens.fastEffectsSpec()) +
            slideOutVertically(MotionTokens.fastEffectsSpec()) { -it },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .graphicsLayer { alpha = bgAlpha }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.56f),
                            Color.Transparent
                        )
                    )
                )
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        onUserInteraction()
                    }
                }
        ) {
            val showTopTextIcon = viewerTextSelectionEnabled &&
                isOcrSupported &&
                currentItem != null &&
                !currentItem.isVideo &&
                currentItem.localExists

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 12.dp)
            ) {
                // Left Island: Circular back button
                FilledTonalIconButton(
                    onClick = onBack,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(40.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_arrow_back),
                        contentDescription = stringResource(R.string.cd_back),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Center Island: Mathematically dead-center tappable date/time & capability pill (opens EXIF)
                if (currentItem != null) {
                    val timestamp = remember(currentItem) {
                        val raw = resolveDisplayDateSeconds(currentItem.dateAdded, currentItem.dateModified)
                        if (raw > 1_000_000_000_000L) raw else raw * 1000L
                    }
                    val formattedDateOnly = remember(timestamp) {
                        Instant.ofEpochMilli(timestamp)
                            .atZone(ZoneId.systemDefault())
                            .format(detailTopBarFormatter("MMMM d, yyyy"))
                    }
                    val formattedTimeOnly = remember(timestamp) {
                        Instant.ofEpochMilli(timestamp)
                            .atZone(ZoneId.systemDefault())
                            .format(detailTopBarFormatter("h:mm a"))
                    }
                    val extUpper = remember(currentItem.name) {
                        currentItem.name.substringAfterLast(".", "").uppercase(Locale.US)
                    }
                    val highlightTag = when {
                        isCurrentItemUltraHdr -> stringResource(R.string.badge_ultra_hdr)
                        !currentItem.isVideo && extUpper in setOf("DNG", "RAW", "CR2", "NEF", "ARW") -> "RAW"
                        motionPhotoInfo?.isMotionPhoto == true -> stringResource(R.string.badge_live_photo)
                        else -> null
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = if (showTopTextIcon) 96.dp else 54.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            onClick = { onOpenInfo() },
                            shape = ShapeFull,
                            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            tonalElevation = 0.dp,
                            shadowElevation = 0.dp,
                            border = null
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = formattedDateOnly,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.5.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = formattedTimeOnly,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Normal,
                                            fontSize = 11.5.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    if (highlightTag != null) {
                                        Text(
                                            text = "·",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        )
                                        Text(
                                            text = highlightTag,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.sp
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Right Island: Optional 40dp Text Recognition circle + Circular more button & menu
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showTopTextIcon) {
                        val isActiveForCurrent = textSelectionModeActive &&
                            textSelectionOwnerMediaId == currentItem?.id
                        ViewerTopTextIconButton(
                            isRecognizing = isOcrRecognizing,
                            isActive = isActiveForCurrent,
                            onClick = {
                                onUserInteraction()
                                runViewerTextRecognition()
                            }
                        )
                    }

                    Box {
                        FilledTonalIconButton(
                            onClick = { onShowMoreMenuChange(true) },
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_more_horiz),
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = {
                                onShowMoreMenuChange(false)
                                flushPendingRotation()
                            },
                            offset = DpOffset(0.dp, 12.dp),
                            shape = RoundedCornerShape(22.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .widthIn(min = 244.dp)
                                .heightIn(max = 520.dp)
                        ) {
                            val showQuickRotate = currentItem != null && !currentItem.isVideo && "rotate" !in viewerToolbarActions
                            val showQuickCopyClip = currentItem != null && !currentItem.isVideo && "copy_clipboard" !in viewerToolbarActions
                            val showQuickLens = currentItem != null && !currentItem.isVideo
                            val quickStripCount = listOf(showQuickRotate, showQuickCopyClip, showQuickLens).count { it }

                            if (currentItem != null && quickStripCount >= 2) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (showQuickRotate) {
                                        ViewerMenuQuickTile(
                                            iconRes = R.drawable.ic_ms_rotate_right,
                                            label = stringResource(R.string.action_rotate),
                                            enabled = currentItem.localExists,
                                            onClick = { onRotateAction() },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (showQuickCopyClip) {
                                        ViewerMenuQuickTile(
                                            iconRes = R.drawable.ic_ms_content_copy,
                                            label = stringResource(R.string.viewer_quick_copy),
                                            enabled = currentItem.localExists,
                                            onClick = {
                                                onShowMoreMenuChange(false)
                                                val uri = resolvedCurrentUri ?: currentItem.uri
                                                coroutineScope.launch {
                                                    ClipboardImageHelper.copyImageToClipboard(
                                                        context = context,
                                                        uri = uri
                                                    )
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (showQuickLens) {
                                        ViewerMenuQuickTile(
                                            iconRes = R.drawable.ic_ms_google_lens,
                                            label = stringResource(R.string.viewer_quick_lens),
                                            enabled = currentItem.localExists,
                                            onClick = {
                                                onShowMoreMenuChange(false)
                                                onLensAction()
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                )
                            } else {
                                if (showQuickLens) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.google_lens_title)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_google_lens), contentDescription = null) },
                                        enabled = currentItem.localExists,
                                        onClick = {
                                            onShowMoreMenuChange(false)
                                            onLensAction()
                                        }
                                    )
                                }
                                if (showQuickRotate) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_rotate)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_rotate_right), contentDescription = null) },
                                        enabled = currentItem.localExists,
                                        onClick = { onRotateAction() }
                                    )
                                }
                                if (showQuickCopyClip) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_copy_to_clipboard)) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_content_copy), contentDescription = null) },
                                        enabled = currentItem.localExists,
                                        onClick = {
                                            onShowMoreMenuChange(false)
                                            val uri = resolvedCurrentUri ?: currentItem.uri
                                            coroutineScope.launch {
                                                ClipboardImageHelper.copyImageToClipboard(
                                                    context = context,
                                                    uri = uri
                                                )
                                            }
                                        }
                                    )
                                }
                            }

                            // ── Group 1: Organize ─────────────────────────
                            val hasOrganizeItems = currentItem != null && (
                                "move" !in viewerToolbarActions ||
                                    "copy" !in viewerToolbarActions ||
                                    "rename" !in viewerToolbarActions ||
                                    "vault" !in viewerToolbarActions ||
                                    (!currentItem.isVideo && restorablePhotoStack != null)
                                )
                            if (currentItem != null && "move" !in viewerToolbarActions) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_move), fontWeight = FontWeight.Medium) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_drive_file_move), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        onShowMoveSheet()
                                    }
                                )
                            }
                            if (currentItem != null && "copy" !in viewerToolbarActions) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_copy_to_album), fontWeight = FontWeight.Medium) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_folder_copy), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        onShowCopySheet()
                                    }
                                )
                            }
                            if (currentItem != null && "rename" !in viewerToolbarActions) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_rename), fontWeight = FontWeight.Medium) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_edit), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        onShowRenameDialog()
                                    }
                                )
                            }
                            if (currentItem != null && "vault" !in viewerToolbarActions) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.detail_move_vault), fontWeight = FontWeight.Medium) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_visibility_off), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        onVaultAction()
                                    }
                                )
                            }
                            if (currentItem != null && !currentItem.isVideo && restorablePhotoStack != null) {
                                val currentIdLong = currentItem.id.toLongOrNull()
                                if (currentIdLong != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.stack_restack_similar, restorablePhotoStack.count), fontWeight = FontWeight.Medium) },
                                        leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_burst_mode), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                        onClick = {
                                            onShowMoreMenuChange(false)
                                            onClearLastUnstacked()
                                            viewModel.restackPhotoWithSimilar(currentIdLong) { count ->
                                                if (count >= 2) {
                                                    Toast.makeText(
                                                        context,
                                                        resources.getString(R.string.stack_restacked_toast, count),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            if (hasOrganizeItems) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                )
                            }

                            // ── Group 2: Media & External ─────────────────
                            if (currentItem != null && motionPhotoInfo?.isMotionPhoto == true) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_export_motion_mp4)) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_movie), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        coroutineScope.launch {
                                            val exported = MotionPhotoHelper.exportMotionVideo(context, currentItem, motionPhotoInfo!!)
                                            if (exported != null) {
                                                Toast.makeText(context, resources.getString(R.string.toast_motion_saved), Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, resources.getString(R.string.toast_motion_failed), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                )
                            }
                            if (currentItem != null && !currentItem.isVideo && "wallpaper" !in viewerToolbarActions) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.detail_set_wallpaper)) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_image), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        onWallpaperAction()
                                    }
                                )
                            }
                            if (currentItem != null && !currentItem.isVideo && "print" !in viewerToolbarActions) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_print)) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_print), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        val uri = resolvedCurrentUri ?: currentItem.uri
                                        PhotoPrintHelper.printPhoto(
                                            context = context,
                                            uri = uri,
                                            jobName = currentItem.name
                                        )
                                    }
                                )
                            }
                            if (currentItem != null && currentItem.isVideo) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_trim_video)) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_movie), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        val uri = resolvedCurrentUri ?: currentItem.uri
                                        onNavigateToVideoTrimmer(uri)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_extract_frame)) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_photo_camera), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        val uri = resolvedCurrentUri ?: currentItem.uri
                                        onNavigateToFrameExtractor(uri)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_open_external_editor)) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_open_in_new), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        val uri = resolvedCurrentUri ?: currentItem.uri
                                        val editIntent = Intent(Intent.ACTION_EDIT).apply {
                                            setDataAndType(uri, "video/*")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                                        }
                                        try {
                                            context.startActivity(Intent.createChooser(editIntent, resources.getString(R.string.chooser_edit_media)))
                                        } catch (_: Exception) {
                                            android.widget.Toast.makeText(context, resources.getString(R.string.toast_no_editor), android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                            if (currentItem != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_open_with)) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_open_in_new), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        val uri = resolvedCurrentUri ?: currentItem.uri
                                        val mimeType = context.contentResolver.getType(uri) ?: if (currentItem.isVideo) "video/*" else "image/*"
                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, mimeType)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        try {
                                            context.startActivity(Intent.createChooser(viewIntent, resources.getString(R.string.action_open_with)))
                                        } catch (e: Exception) {
                                            Toast.makeText(context, resources.getString(R.string.toast_no_app_open), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }

                            // ── Hidden core toolbar actions (if customized off dock) ──
                            if (currentItem != null && "share" !in viewerToolbarActions) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.detail_share)) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_share), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        onShareAction()
                                    }
                                )
                            }
                            if (currentItem != null && "favorite" !in viewerToolbarActions) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (isFavorite) R.string.detail_unfavorite else R.string.detail_favorite)) },
                                    leadingIcon = { Icon(if (isFavorite) ImageVector.vectorResource(R.drawable.ic_ms_favorite_filled) else ImageVector.vectorResource(R.drawable.ic_ms_favorite), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        onFavoriteAction()
                                    }
                                )
                            }
                            if (currentItem != null && "edit" !in viewerToolbarActions) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (currentItem.isVideo) R.string.action_edit else R.string.detail_edit)) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(if (currentItem.isVideo) R.drawable.ic_ms_edit else R.drawable.ic_ms_tune), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    enabled = currentItem.localExists,
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        onEditAction()
                                    }
                                )
                            }
                            if (currentItem != null && "info" !in viewerToolbarActions) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.detail_details)) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_info), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        onOpenInfo()
                                    }
                                )
                            }
                            if (currentItem != null && "delete" !in viewerToolbarActions) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.detail_delete), color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_delete), contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        onShowMoreMenuChange(false)
                                        onDeleteAction()
                                    }
                                )
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(R.string.customize_toolbars_title),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        ImageVector.vectorResource(R.drawable.ic_ms_settings),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    onShowMoreMenuChange(false)
                                    onCustomizeToolbars()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
