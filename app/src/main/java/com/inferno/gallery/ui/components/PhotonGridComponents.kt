package com.inferno.gallery.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inferno.gallery.R
import com.inferno.gallery.ui.GalleryItem
import com.inferno.gallery.ui.theme.LocalHarmonizedColors
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeNone
import com.inferno.gallery.ui.theme.TimelineDateHeaderStyle

@Composable
fun TimelineSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = 14.dp,
                end = 14.dp,
                top = 14.dp,
                bottom = 8.dp
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        val displayTitle = when (title) {
            "Today" -> stringResource(R.string.today)
            "Yesterday" -> stringResource(R.string.yesterday)
            else -> title
        }
        Text(
            text = displayTitle,
            style = TimelineDateHeaderStyle,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Start
        )
    }
}

internal val SelectionBorderStroke = BorderStroke(2.5.dp, Color.White)

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
fun OptimizedThumbnailCell(
    item: GalleryItem,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onClick: (GalleryItem) -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: ((GalleryItem) -> Unit)? = null,
    isSelected: Boolean = false,
    gridCellsCount: Int = 3,
    thumbnailCornerRadius: Float = 0f,
    aspectRatio: Float = 1.0f,
    videoIconVector: ImageVector = ImageVector.vectorResource(R.drawable.ic_ms_videocam),
    checkIconVector: ImageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
    favoriteIconVector: ImageVector = ImageVector.vectorResource(R.drawable.ic_ms_favorite_filled),
    isFavorite: Boolean = false,
    showMatchBadge: Boolean = false,
    targetPxOverride: Int? = null,
    useContainerTransform: Boolean = false,
    recordLaunchBounds: Boolean = true,
    onBoundsChanged: ((String, Rect) -> Unit)? = null,
    onBoundsDisposed: ((String) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    var cellBounds by remember { mutableStateOf<Rect?>(null) }

    // Hoisted click handlers. PhotonGrid passes no onLongClick (long-press there is owned by
    // gridDragSelectGesture on the grid itself, so cells stay on plain clickable and don't add
    // a second long-press detector competing for the pointer stream). SearchScreen, which has
    // no grid-level drag-select, does supply one.
    val clickHandler = remember(item, onClick, useContainerTransform, recordLaunchBounds, thumbnailCornerRadius) {
        {
            if (useContainerTransform && recordLaunchBounds) {
                cellBounds?.let { rect ->
                    MediaTransitionRegistry.setLaunchBounds(
                        mediaKey = item.uriString,
                        rect = rect,
                        cornerRadiusDp = thumbnailCornerRadius
                    )
                }
            }
            onClick(item)
        }
    }
    val longClickHandler = remember(item, onLongClick) {
        if (onLongClick != null) {
            {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick(item)
            }
        } else null
    }

    val cellShape = remember(thumbnailCornerRadius) {
        if (thumbnailCornerRadius > 0f) RoundedCornerShape(thumbnailCornerRadius.dp) else null
    }
    val sharedContentKey = remember(item.uriString) { "photo_${item.uriString}" }

    val boundsModifier = if (useContainerTransform) {
        Modifier.onGloballyPositioned { coords ->
            if (coords.isAttached) {
                val rect = coords.boundsInWindow()
                cellBounds = rect
                onBoundsChanged?.invoke(item.uriString, rect)
            }
        }
    } else {
        Modifier
    }

    if (useContainerTransform && onBoundsDisposed != null) {
        DisposableEffect(item.uriString) {
            onDispose { onBoundsDisposed(item.uriString) }
        }
    }

    // Shared bounds transition is active for standard grid densities (1-5 columns)
    val sharedTransitionModifier = if (!useContainerTransform && gridCellsCount <= 5) {
        with(sharedTransitionScope) {
            val overlayClip = remember(cellShape) { OverlayClip(cellShape ?: ShapeNone) }
            Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key = sharedContentKey),
                animatedVisibilityScope = animatedVisibilityScope,
                enter = CellEnterFade,
                exit = CellExitFade,
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(),
                clipInOverlayDuringTransition = overlayClip,
                boundsTransform = SharedBoundsTransform
            )
        }
    } else {
        Modifier
    }

    val cellInteractionSource = remember { MutableInteractionSource() }
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = cellInteractionSource,
            indication = null,
            onClick = clickHandler,
            onLongClick = longClickHandler
        )
    } else {
        Modifier.clickable(
            interactionSource = cellInteractionSource,
            indication = null,
            onClick = clickHandler
        )
    }

    val selectionModifier = if (isSelected) {
        Modifier.graphicsLayer {
            scaleX = 0.88f
            scaleY = 0.88f
        }
    } else {
        Modifier
    }

    // Single unified Box — provides the M3 surfaceContainer skeleton canvas tile
    // ensuring the grid cell skeleton is always visible before and during thumbnail loading.
    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .then(selectionModifier)
            .then(boundsModifier)
            .then(sharedTransitionModifier)
            .run { if (cellShape != null) clip(cellShape) else this }
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(clickModifier)
    ) {
        PhotonGridThumbnail(
            item = item,
            gridCellsCount = gridCellsCount,
            videoIconVector = videoIconVector,
            isFavorite = isFavorite,
            targetPxOverride = targetPxOverride
        )

        // ── Search Match Reason Badge & Snippet Overlay ───────────────────────
        if (showMatchBadge && item.matchType != null) {
            SearchMatchBadge(
                matchType = item.matchType,
                matchSnippet = item.matchSnippet,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
            )

            if (!item.matchSnippet.isNullOrBlank() && item.matchType in setOf("OCR", "SEMANTIC", "LOCATION")) {
                val snippetModifier = if (item.isVideo) {
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 2.dp, start = 3.dp)
                        .fillMaxWidth(0.6f)
                } else {
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                }
                SearchSnippetOverlay(
                    snippet = item.matchSnippet,
                    modifier = snippetModifier
                )
            }
        }

        // Photo Stack burst badge (Top-End) using Material Symbols burst_mode
        if (item.stackCount > 1 && !isSelected) {
            val badgePadding = when {
                gridCellsCount <= 4 -> 5.dp
                else -> 3.dp
            }
            val iconSize = when {
                gridCellsCount <= 3 -> 13.dp
                gridCellsCount <= 5 -> 11.dp
                else -> 9.dp
            }
            val fontSizeSp = when {
                gridCellsCount <= 3 -> 10.sp
                gridCellsCount <= 5 -> 9.sp
                else -> 8.sp
            }
            Surface(
                shape = ShapeFull,
                color = Color(0xBC0F0F14),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(badgePadding)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_burst_mode),
                        contentDescription = stringResource(R.string.stack_popup_title),
                        tint = Color.White,
                        modifier = Modifier.size(iconSize)
                    )
                    if (gridCellsCount < 7) {
                        Text(
                            text = "${item.stackCount}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = fontSizeSp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = fontSizeSp
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Selection overlay checkmark badge with solid white contrast border
        if (isSelected) {
            val checkPadding = when {
                gridCellsCount <= 4 -> 6.dp
                gridCellsCount <= 6 -> 4.dp
                else -> 2.dp
            }
            val checkBadgeSize = when {
                gridCellsCount <= 3 -> 24.dp
                gridCellsCount <= 5 -> 20.dp
                gridCellsCount == 6 -> 17.dp
                else -> 14.dp
            }
            val checkIconSize = when {
                gridCellsCount <= 3 -> 15.dp
                gridCellsCount <= 5 -> 12.dp
                gridCellsCount == 6 -> 10.dp
                else -> 8.5.dp
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(checkPadding)
                    .size(checkBadgeSize)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .border(SelectionBorderStroke, CircleShape)
            ) {
                Icon(
                    imageVector = checkIconVector,
                    contentDescription = stringResource(R.string.cd_selected),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(checkIconSize)
                )
            }
        }

        // Favorite heart badge on Bottom-Start in subtle translucent contrast circle (unified with NativePhotonGrid)
        if (isFavorite) {
            val badgePadding = when {
                gridCellsCount <= 3 -> 6.dp
                gridCellsCount <= 5 -> 4.dp
                else -> 2.dp
            }
            val badgeSize = when {
                gridCellsCount <= 3 -> 22.dp
                gridCellsCount <= 5 -> 18.dp
                gridCellsCount == 6 -> 15.dp
                else -> 12.dp
            }
            val heartSize = when {
                gridCellsCount <= 3 -> 14.dp
                gridCellsCount <= 5 -> 11.dp
                gridCellsCount == 6 -> 9.dp
                else -> 8.dp
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(badgePadding)
                    .size(badgeSize)
                    .background(
                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.38f),
                        shape = CircleShape
                    )
            ) {
                Icon(
                    imageVector = favoriteIconVector,
                    contentDescription = stringResource(R.string.cd_favorite),
                    tint = LocalHarmonizedColors.current.favorite,
                    modifier = Modifier.size(heartSize)
                )
            }
        }
    }
}

internal data class MatchBadgeConfig(
    val iconRes: Int,
    val label: String,
    val containerColor: Color,
    val contentColor: Color
)

@Composable
fun SearchMatchBadge(
    matchType: String,
    matchSnippet: String? = null,
    modifier: Modifier = Modifier
) {
    val config = when (matchType) {
        "OCR" -> MatchBadgeConfig(
            R.drawable.ic_ms_text_fields,
            stringResource(R.string.match_badge_ocr),
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )

        "NAME" -> MatchBadgeConfig(
            R.drawable.ic_ms_description,
            stringResource(R.string.match_badge_name),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )

        "FORMAT" -> MatchBadgeConfig(
            R.drawable.ic_ms_image,
            matchSnippet?.take(8) ?: stringResource(R.string.match_badge_format),
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurface
        )

        "SEMANTIC" -> MatchBadgeConfig(
            R.drawable.ic_ms_auto_fix_high,
            stringResource(R.string.match_badge_semantic),
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )

        "ALBUM" -> MatchBadgeConfig(
            R.drawable.ic_ms_photo_album,
            stringResource(R.string.match_badge_album),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )

        "LOCATION" -> MatchBadgeConfig(
            R.drawable.ic_ms_location_on,
            stringResource(R.string.match_badge_location),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )

        "DATE" -> MatchBadgeConfig(
            R.drawable.ic_ms_calendar_month,
            stringResource(R.string.match_badge_date),
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurface
        )

        else -> MatchBadgeConfig(
            R.drawable.ic_ms_search,
            matchType,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurface
        )
    }

    Surface(
        shape = ShapeFull,
        color = config.containerColor.copy(alpha = 0.92f),
        contentColor = config.contentColor,
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(config.iconRes),
                contentDescription = null,
                modifier = Modifier.size(10.dp),
                tint = config.contentColor
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = config.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp
                ),
                color = config.contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SearchSnippetOverlay(
    snippet: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.78f)
                    )
                )
            )
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(
            text = snippet,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ── Shared thumbnail cache key ────────────────────────────────────────────────

/**
 * Size-qualified on purpose. An unqualified key lets a bitmap decoded for one column count
 * satisfy a request for another, and because the key matched Coil would not re-request — the
 * cell stays permanently soft at the larger size. Qualifying also stops screens that do not
 * pass a column count (e.g. SearchScreen) from poisoning the main grid's entries.
 */
fun thumbnailMemoryKey(id: String, sizePx: Int, dateModified: Long = 0L): String =
    if (dateModified > 0L) "t2_${id}_$dateModified@$sizePx" else "t2_$id@$sizePx"

/**
 * Shared thumbnail resolution buckets, derived from column count. Used by the grid cells, the
 * scroll-ahead prefetcher and the detail-screen placeholder so their cache keys always agree.
 */
fun thumbnailTargetPx(gridCellsCount: Int): Int = when {
    gridCellsCount <= 2 -> 576
    gridCellsCount == 3 -> 384
    gridCellsCount == 4 -> 288
    gridCellsCount == 5 -> 224
    gridCellsCount == 6 -> 192
    else -> 160
}

// Shared-element fade specs & springs — hoisted so cells don't allocate them per composition
internal val CellEnterFade = fadeIn(animationSpec = MotionTokens.fastEffectsSpec())
internal val CellExitFade = fadeOut(animationSpec = MotionTokens.fastEffectsSpec())
internal val SharedElementSpringSpec = MotionTokens.sharedElementSpring<Rect>()
internal val SharedBoundsTransform = BoundsTransform { _, _ -> SharedElementSpringSpec }

// ── Gestures ──────────────────────────────────────────────────────────────────

/**
 * Non-conflicting, smooth two-finger pinch-to-zoom gesture detector for Photon Gallery grids.
 *
 * Never blocks or delays single-finger scrolling, fast flings, or drag-selection.
 * Only engages when two fingers deliberately move apart (zoom in) or together (zoom out)
 * beyond the touch slop threshold.
 */
