package com.inferno.gallery.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inferno.gallery.R
import com.inferno.gallery.ui.components.LayeredToolPill
import com.inferno.gallery.ui.components.LayeredToolTile
import com.inferno.gallery.ui.model.ViewerToolbarAction
import com.inferno.gallery.ui.theme.LocalHarmonizedColors
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.getSegmentShape

@Composable
internal fun ViewerActionButtonsRow(
    currentItem: GalleryItem?,
    isTrash: Boolean,
    isFavorite: Boolean,
    actions: List<String> = ViewerToolbarAction.DEFAULTS,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
    onInfo: () -> Unit,
    onMove: () -> Unit = {},
    onVault: () -> Unit = {},
    onWallpaper: () -> Unit = {},
    onRotate: () -> Unit = {},
    onCopy: () -> Unit = {},
    onCopyClipboard: () -> Unit = {},
    onRename: () -> Unit = {},
    onPrint: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    LayeredToolPill(
        modifier = modifier
    ) {
        if (isTrash) {
            // 1. Restore
            ViewerToolTile(
                icon = ImageVector.vectorResource(R.drawable.ic_ms_refresh),
                contentDescription = stringResource(R.string.action_restore),
                onClick = onRestore,
                tileShape = getViewerSegmentShape(index = 0, total = 2),
                modifier = Modifier.weight(1f)
            )

            // 2. Permanently Delete
            ViewerToolTile(
                icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                contentDescription = stringResource(R.string.cd_perm_delete),
                onClick = onPermanentDelete,
                tileShape = getViewerSegmentShape(index = 1, total = 2),
                modifier = Modifier.weight(1f)
            )
        } else {
            val total = actions.size
            actions.forEachIndexed { index, actionId ->
                val tileShape = getViewerSegmentShape(index = index, total = total)
                when (actionId) {
                    "share" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_share),
                        contentDescription = stringResource(R.string.detail_share),
                        enabled = currentItem?.localExists == true,
                        onClick = onShare,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )

                    "favorite" -> {
                        val favoriteHarmonized = LocalHarmonizedColors.current.favorite
                        var heartBounce by remember { mutableStateOf(false) }
                        val heartScale by animateFloatAsState(
                            targetValue = if (heartBounce) 1.45f else 1f,
                            animationSpec = MotionTokens.bouncySpring(),
                            label = "heartScale",
                            finishedListener = { if (heartBounce) heartBounce = false }
                        )
                        ViewerToolTile(
                            icon = if (isFavorite) ImageVector.vectorResource(R.drawable.ic_ms_favorite_filled) else ImageVector.vectorResource(R.drawable.ic_ms_favorite),
                            contentDescription = stringResource(R.string.detail_favorite),
                            tint = if (isFavorite) favoriteHarmonized else MaterialTheme.colorScheme.onSurface,
                            iconModifier = Modifier.graphicsLayer {
                                scaleX = heartScale
                                scaleY = heartScale
                            },
                            onClick = {
                                heartBounce = true
                                onFavorite()
                            },
                            tileShape = tileShape,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    "edit" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(if (currentItem?.isVideo == true) R.drawable.ic_ms_edit else R.drawable.ic_ms_tune),
                        contentDescription = stringResource(if (currentItem?.isVideo == true) R.string.action_edit else R.string.detail_edit),
                        enabled = currentItem?.localExists == true,
                        onClick = onEdit,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )

                    "info" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_info),
                        contentDescription = stringResource(R.string.detail_details),
                        onClick = onInfo,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )

                    "delete" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                        contentDescription = stringResource(R.string.detail_delete),
                        tint = MaterialTheme.colorScheme.error,
                        onClick = onDelete,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )

                    "move" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_drive_file_move),
                        contentDescription = stringResource(R.string.action_move),
                        enabled = currentItem?.localExists == true,
                        onClick = onMove,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )

                    "vault" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_visibility_off),
                        contentDescription = stringResource(R.string.detail_move_vault),
                        enabled = currentItem?.localExists == true,
                        onClick = onVault,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )

                    "wallpaper" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_image),
                        contentDescription = stringResource(R.string.detail_set_wallpaper),
                        enabled = currentItem?.localExists == true && currentItem?.isVideo != true,
                        onClick = onWallpaper,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )

                    "rotate" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_rotate_right),
                        contentDescription = stringResource(R.string.action_rotate),
                        enabled = currentItem?.localExists == true && currentItem?.isVideo != true,
                        onClick = onRotate,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )

                    "copy" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_folder_copy),
                        contentDescription = stringResource(R.string.action_copy_to_album),
                        enabled = currentItem?.localExists == true,
                        onClick = onCopy,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )

                    "copy_clipboard" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_content_copy),
                        contentDescription = stringResource(R.string.action_copy_to_clipboard),
                        enabled = currentItem?.localExists == true && currentItem?.isVideo != true,
                        onClick = onCopyClipboard,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )

                    "rename" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_edit),
                        contentDescription = stringResource(R.string.action_rename),
                        enabled = currentItem?.localExists == true,
                        onClick = onRename,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )

                    "print" -> ViewerToolTile(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_print),
                        contentDescription = stringResource(R.string.action_print),
                        enabled = currentItem?.localExists == true && currentItem?.isVideo != true,
                        onClick = onPrint,
                        tileShape = tileShape,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

internal fun getViewerSegmentShape(index: Int, total: Int, outerCorner: Dp = 26.dp, innerCorner: Dp = 6.dp): Shape =
    getSegmentShape(index, total, outerCorner, innerCorner)

@Composable
internal fun ViewerToolTile(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    iconModifier: Modifier = Modifier,
    tileShape: Shape = RoundedCornerShape(6.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest
) {
    LayeredToolTile(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        tint = tint,
        iconModifier = iconModifier,
        tileShape = tileShape,
        containerColor = containerColor
    )
}

@Composable
internal fun ViewerMenuQuickTile(
    iconRes: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(iconRes),
                contentDescription = label,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp
                ),
                color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal data class MinimapViewportRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
)

/**
 * Computes minimap box dimensions in dp, enforcing safe minimum bounds so extreme-aspect
 * long screenshots (e.g. 1080x26359) and ultra-wide panoramas never collapse into unreadable
 * slivers or violate viewport indicator coercion ranges.
 */
internal fun computeZoomMinimapBoxDp(
    imageAspectRatio: Float,
    maxWidthDp: Float = 80f,
    maxHeightDp: Float = 120f,
    minWidthDp: Float = 36f,
    minHeightDp: Float = 36f
): Pair<Float, Float> {
    val safeAspect = if (imageAspectRatio.isFinite() && imageAspectRatio > 0f) imageAspectRatio else 1f
    val boxAspect = maxWidthDp / maxHeightDp
    val rawW = if (safeAspect > boxAspect) maxWidthDp else maxHeightDp * safeAspect
    val rawH = if (safeAspect > boxAspect) maxWidthDp / safeAspect else maxHeightDp
    return rawW.coerceIn(minWidthDp, maxWidthDp) to rawH.coerceIn(minHeightDp, maxHeightDp)
}

/**
 * Computes the viewport indicator rectangle inside the zoom minimap safely for any aspect ratio
 * and canvas size (never passing `max < min` to `coerceIn`).
 */
internal fun computeMinimapViewportRect(
    canvasWidth: Float,
    canvasHeight: Float,
    imageAspectRatio: Float,
    parentWidth: Float,
    parentHeight: Float,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    minIndicatorPx: Float
): MinimapViewportRect {
    val safeCanvasW = canvasWidth.coerceAtLeast(1f)
    val safeCanvasH = canvasHeight.coerceAtLeast(1f)
    val safeParentW = parentWidth.coerceAtLeast(1f)
    val safeParentH = parentHeight.coerceAtLeast(1f)
    val safeAspect = if (imageAspectRatio.isFinite() && imageAspectRatio > 0f) imageAspectRatio else 1f
    val safeScale = if (scale.isFinite()) scale.coerceAtLeast(1f) else 1f
    val safeMinIndicator = minIndicatorPx.coerceAtLeast(1f)

    val imgW = minOf(safeParentW, safeParentH * safeAspect).coerceAtLeast(1f)
    val imgH = (imgW / safeAspect).coerceAtLeast(1f)

    val visibleFractionX = minOf(1f, safeParentW / maxOf(1f, imgW * safeScale))
    val visibleFractionY = minOf(1f, safeParentH / maxOf(1f, imgH * safeScale))

    // Map indicator along the fitted content area inside the minimap, with a visible floor
    val fitW = minOf(safeCanvasW, safeCanvasH * safeAspect)
    val fitH = minOf(safeCanvasH, safeCanvasW / safeAspect)
    val trackMinW = minOf(safeMinIndicator, safeCanvasW)
    val trackMinH = minOf(safeMinIndicator, safeCanvasH)
    val trackW = fitW.coerceIn(trackMinW, safeCanvasW)
    val trackH = fitH.coerceIn(trackMinH, safeCanvasH)
    val trackLeft = (safeCanvasW - trackW) / 2f
    val trackTop = (safeCanvasH - trackH) / 2f

    val safeMinW = minOf(safeMinIndicator, trackW)
    val safeMinH = minOf(safeMinIndicator, trackH)
    val viewportWidth = (trackW * visibleFractionX).coerceIn(safeMinW, trackW)
    val viewportHeight = (trackH * visibleFractionY).coerceIn(safeMinH, trackH)

    val maxPanX = maxOf(0.001f, (imgW * safeScale - safeParentW) / 2f)
    val maxPanY = maxOf(0.001f, (imgH * safeScale - safeParentH) / 2f)

    val panFractionX = (-offsetX / maxPanX).coerceIn(-1f, 1f)
    val panFractionY = (-offsetY / maxPanY).coerceIn(-1f, 1f)

    val maxTravelX = maxOf(0f, trackW - viewportWidth)
    val maxTravelY = maxOf(0f, trackH - viewportHeight)

    val rectX = trackLeft + (maxTravelX / 2f * (1f + panFractionX)).coerceIn(0f, maxTravelX)
    val rectY = trackTop + (maxTravelY / 2f * (1f + panFractionY)).coerceIn(0f, maxTravelY)

    return MinimapViewportRect(
        left = rectX,
        top = rectY,
        width = viewportWidth,
        height = viewportHeight
    )
}

/**
 * Returns 3.0x for standard photos, or the readable width/height fill scale (capped at 24x)
 * when double-tapping an extreme-aspect long screenshot or ultra-wide panorama.
 */
internal fun computeDoubleTapTargetScale(
    composableW: Float,
    composableH: Float,
    imageAspectRatio: Float,
    defaultScale: Float = 3.0f,
    maxFillScale: Float = 24f
): Float {
    if (composableW <= 0f || composableH <= 0f || !imageAspectRatio.isFinite() || imageAspectRatio <= 0f) {
        return defaultScale
    }
    val imageW = minOf(composableW, composableH * imageAspectRatio).coerceAtLeast(1f)
    val imageH = (imageW / imageAspectRatio).coerceAtLeast(1f)
    val fillScale = maxOf(composableW / imageW, composableH / imageH)
    return if (fillScale > defaultScale) fillScale.coerceAtMost(maxFillScale) else defaultScale
}
