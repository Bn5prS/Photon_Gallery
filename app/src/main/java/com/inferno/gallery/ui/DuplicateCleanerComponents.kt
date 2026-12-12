@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.inferno.gallery.ui

import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.inferno.gallery.R
import com.inferno.gallery.ui.components.PhotonAsyncImage
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeMedium
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun CleanupCategoryCard(
    title: String,
    totalCount: Int,
    previewItems: List<GalleryItem>,
    reclaimableBytes: Long,
    onOpen: () -> Unit,
    onCleanUpNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shown = previewItems.take(4)
    val overflow = (totalCount - shown.size).coerceAtLeast(0)

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = totalCount.toString(),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                shown.forEachIndexed { index, item ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        PhotonAsyncImage(
                            data = item.resolvedUri,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            size = 280
                        )
                        if (index == 3 && overflow > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.52f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+$overflow",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
                repeat((4 - shown.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(
                onClick = onCleanUpNow,
                shape = ShapeFull,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (reclaimableBytes > 0L) {
                        stringResource(
                            R.string.cleaner_clean_up_now_size,
                            Formatter.formatShortFileSize(context, reclaimableBytes)
                        )
                    } else {
                        stringResource(R.string.cleaner_clean_up_now)
                    },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun SimilarGroupSection(
    group: SimilarPhotoGroup,
    selectedItemIds: List<String>,
    onToggleSelection: (GalleryItem) -> Unit,
    onCompareClick: (focusId: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reclaimableBytes = remember(group) {
        group.items.filterNot { it.isBestShot }.sumOf { it.item.size }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (group.isBurst) {
                            stringResource(R.string.cleaner_burst_count, group.items.size)
                        } else {
                            stringResource(R.string.cleaner_similar_count, group.items.size)
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "· ${Formatter.formatShortFileSize(context, reclaimableBytes)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(
                    onClick = { onCompareClick(null) },
                    shape = ShapeFull,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_compare),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.cleaner_action_compare),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2-photo pairs split cleanly 50/50 edge-to-edge; 3+ groups scroll smoothly
            if (group.items.size == 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    group.items.forEach { entry ->
                        SimilarGroupTileItem(
                            entry = entry,
                            isSelected = entry.item.id in selectedItemIds,
                            onToggleSelection = onToggleSelection,
                            onCompareClick = onCompareClick,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(group.items, key = { it.item.id }) { entry ->
                        SimilarGroupTileItem(
                            entry = entry,
                            isSelected = entry.item.id in selectedItemIds,
                            onToggleSelection = onToggleSelection,
                            onCompareClick = onCompareClick,
                            modifier = Modifier.width(148.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SimilarGroupTileItem(
    entry: SimilarPhotoItem,
    isSelected: Boolean,
    onToggleSelection: (GalleryItem) -> Unit,
    onCompareClick: (focusId: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val item = entry.item
    val sharpLabel = formatSharpnessWord(entry.sharpness)
    val mpLabel = formatMegapixels(entry.pixelCount)
    val line1 = listOf(
        Formatter.formatShortFileSize(context, item.size),
        sharpLabel
    ).filter { it.isNotBlank() }.joinToString(" · ")
    val line2 = listOf(mpLabel, item.bucketName.ifBlank { null })
        .filterNotNull()
        .filter { it.isNotBlank() }
        .joinToString(" · ")

    CleanupPhotoColumnTile(
        uri = item.resolvedUri,
        contentDescription = item.name,
        isSelectedForTrash = isSelected,
        topBadge = if (entry.isBestShot && !isSelected) stringResource(R.string.cleaner_badge_best) else null,
        primaryLine = line1,
        secondaryLine = line2,
        onClick = { onToggleSelection(item) },
        onLongClick = { onCompareClick(if (entry.isBestShot) null else item.id) },
        modifier = modifier
    )
}

@Composable
internal fun ExactDuplicateSection(
    group: DuplicateGroup,
    selectedItemIds: List<String>,
    onToggleSelection: (GalleryItem) -> Unit,
    onInspect: (GalleryItem, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reclaimableBytes = remember(group) {
        group.items.drop(1).sumOf { it.size }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cleaner_exact_copies_count, group.items.size),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(
                        R.string.cleaner_free_size,
                        Formatter.formatShortFileSize(context, reclaimableBytes)
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (group.items.size == 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    group.items.forEachIndexed { index, item ->
                        ExactDuplicateTileItem(
                            item = item,
                            isOriginal = index == 0,
                            isSelected = item.id in selectedItemIds,
                            onToggleSelection = onToggleSelection,
                            onInspect = onInspect,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(group.items, key = { it.id }) { item ->
                        ExactDuplicateTileItem(
                            item = item,
                            isOriginal = item == group.items.first(),
                            isSelected = item.id in selectedItemIds,
                            onToggleSelection = onToggleSelection,
                            onInspect = onInspect,
                            modifier = Modifier.width(148.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExactDuplicateTileItem(
    item: GalleryItem,
    isOriginal: Boolean,
    isSelected: Boolean,
    onToggleSelection: (GalleryItem) -> Unit,
    onInspect: (GalleryItem, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val folderLabel = item.bucketName.ifBlank { stringResource(R.string.cleaner_folder_device) }
    val dateLabel = formatShortDate(item.dateAdded)
    val metaLine = listOf(
        Formatter.formatShortFileSize(context, item.size),
        dateLabel
    ).filter { it.isNotBlank() }.joinToString(" · ")

    CleanupPhotoColumnTile(
        uri = item.resolvedUri,
        contentDescription = item.name,
        isSelectedForTrash = isSelected,
        topBadge = if (isOriginal && !isSelected) stringResource(R.string.cleaner_badge_keep) else null,
        primaryLine = folderLabel,
        secondaryLine = metaLine,
        onClick = { onToggleSelection(item) },
        onLongClick = { onInspect(item, isOriginal) },
        modifier = modifier
    )
}

@Composable
internal fun BlurryPhotoRow(
    rowItems: List<BlurryPhotoItem>,
    selectedItemIds: List<String>,
    onToggleSelection: (GalleryItem) -> Unit,
    onInspect: (BlurryPhotoItem) -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rowItems.forEach { entry ->
            val item = entry.item
            val isSelected = item.id in selectedItemIds
            CleanupPhotoColumnTile(
                uri = item.resolvedUri,
                contentDescription = item.name,
                isSelectedForTrash = isSelected,
                topBadge = null,
                primaryLine = Formatter.formatShortFileSize(context, item.size),
                secondaryLine = item.bucketName.ifBlank { formatShortDate(item.dateAdded) },
                aspectRatio = 0.92f,
                onClick = { onToggleSelection(item) },
                onLongClick = { onInspect(entry) },
                modifier = Modifier.weight(1f)
            )
        }
        repeat(3 - rowItems.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

/**
 * Quiet photography-first tile: photo stays clean and readable with a subtle dim + corner check
 * when marked for Bin and a frosted Best/Keep corner tag; metadata sits neatly below.
 */
@Composable
internal fun CleanupPhotoColumnTile(
    uri: android.net.Uri,
    contentDescription: String,
    isSelectedForTrash: Boolean,
    topBadge: String?,
    primaryLine: String,
    secondaryLine: String,
    aspectRatio: Float = 0.88f,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val imageScale by animateFloatAsState(
        targetValue = if (isSelectedForTrash) 0.975f else 1f,
        animationSpec = tween(durationMillis = 160),
        label = "cleanupTileScale"
    )

    Column(
        modifier = modifier
            .clip(ShapeMedium)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .graphicsLayer {
                    scaleX = imageScale
                    scaleY = imageScale
                }
                .clip(ShapeMedium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            PhotonAsyncImage(
                data = uri,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                size = 360
            )

            // Calm neutral dim when marked for Bin (keeps photograph legible without red alarm wash)
            if (isSelectedForTrash) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.34f))
                )
            }

            // Quiet frosted Best / Keep corner tag
            if (topBadge != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xBC0E0E12),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = topBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Clean selection circle (top-end)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelectedForTrash) MaterialTheme.colorScheme.error
                        else Color.Black.copy(alpha = 0.30f)
                    )
                    .border(
                        width = if (isSelectedForTrash) 0.dp else 1.5.dp,
                        color = if (isSelectedForTrash) Color.Transparent else Color.White.copy(alpha = 0.80f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelectedForTrash) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                        contentDescription = stringResource(R.string.cleaner_cd_marked_trash),
                        tint = MaterialTheme.colorScheme.onError,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = primaryLine,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = if (isSelectedForTrash) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (secondaryLine.isNotBlank()) {
                Text(
                    text = secondaryLine,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = if (isSelectedForTrash) 0.78f else 1f
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun SimilarComparisonSheet(
    group: SimilarPhotoGroup,
    initialCandidateId: String?,
    selectedItemIds: List<String>,
    onToggleSelection: (GalleryItem) -> Unit,
    onInspectFull: (SimilarPhotoItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val bestShot = remember(group) { group.items.firstOrNull { it.isBestShot } ?: group.items.first() }
    val others = remember(group) { group.items.filter { it.item.id != bestShot.item.id } }
    var activeCandidate by remember(group, initialCandidateId) {
        mutableStateOf(
            others.firstOrNull { it.item.id == initialCandidateId }
                ?: others.firstOrNull()
                ?: bestShot
        )
    }
    val candidateNumber = remember(others, activeCandidate) {
        (others.indexOfFirst { it.item.id == activeCandidate.item.id }.takeIf { it >= 0 } ?: 0) + 2
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.cleaner_compare_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.cleaner_compare_sub, group.items.size),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    shape = ShapeFull
                ) {
                    Text(
                        text = stringResource(R.string.action_done),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                    )
                }
            }

            // Flat two-column comparison directly on the sheet surface (zero nested-card clutter)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ComparePhotoPanel(
                    entry = bestShot,
                    peer = activeCandidate,
                    label = stringResource(R.string.cleaner_badge_best),
                    isSelectedForTrash = bestShot.item.id in selectedItemIds,
                    onToggleTrash = { onToggleSelection(bestShot.item) },
                    onZoomInspect = { onInspectFull(bestShot) },
                    modifier = Modifier.weight(1f)
                )
                ComparePhotoPanel(
                    entry = activeCandidate,
                    peer = bestShot,
                    label = stringResource(R.string.cleaner_shot_index, candidateNumber),
                    isSelectedForTrash = activeCandidate.item.id in selectedItemIds,
                    onToggleTrash = { onToggleSelection(activeCandidate.item) },
                    onZoomInspect = { onInspectFull(activeCandidate) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Filmstrip when 3+ shots in the group
            if (others.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(others, key = { it.item.id }) { candidate ->
                        val isFocused = candidate.item.id == activeCandidate.item.id
                        val isMarked = candidate.item.id in selectedItemIds
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (isFocused) 2.dp else 1.dp,
                                    color = if (isFocused) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { activeCandidate = candidate }
                        ) {
                            PhotonAsyncImage(
                                data = candidate.item.resolvedUri,
                                contentDescription = candidate.item.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                size = 160
                            )
                            if (isMarked) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.28f))
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.error),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onError,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ComparePhotoPanel(
    entry: SimilarPhotoItem,
    peer: SimilarPhotoItem,
    label: String,
    isSelectedForTrash: Boolean,
    onToggleTrash: () -> Unit,
    onZoomInspect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mpText = formatMegapixels(entry.pixelCount).ifBlank { "—" }
    val sharpnessWord = formatSharpnessWord(entry.sharpness).ifBlank { "—" }
    val isSharper = entry.sharpness > peer.sharpness + 1.5f
    val isHigherRes = entry.pixelCount > peer.pixelCount

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.80f)
                .clip(ShapeMedium)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .clickable(onClick = onZoomInspect)
        ) {
            PhotonAsyncImage(
                data = entry.item.resolvedUri,
                contentDescription = entry.item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                size = 720
            )

            if (isSelectedForTrash) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                )
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xBC0E0E12),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CompareSpecRow(
                key = stringResource(R.string.cleaner_spec_size),
                value = Formatter.formatShortFileSize(context, entry.item.size),
                highlight = false
            )
            CompareSpecRow(
                key = stringResource(R.string.cleaner_spec_detail),
                value = "$mpText · $sharpnessWord",
                highlight = isSharper || isHigherRes
            )
            CompareSpecRow(
                key = stringResource(R.string.cleaner_spec_folder),
                value = entry.item.bucketName.ifBlank { stringResource(R.string.cleaner_folder_device) },
                highlight = false
            )
        }

        FilledTonalButton(
            onClick = onToggleTrash,
            shape = ShapeMedium,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = if (isSelectedForTrash) MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = if (isSelectedForTrash) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(
                    if (isSelectedForTrash) R.drawable.ic_ms_delete else R.drawable.ic_ms_check_circle
                ),
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(if (isSelectedForTrash) R.string.cleaner_action_trash else R.string.cleaner_badge_keep),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun CompareSpecRow(
    key: String,
    value: String,
    highlight: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = key,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (highlight) FontWeight.Medium else FontWeight.Normal,
                fontFeatureSettings = "tnum"
            ),
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Pinch-to-zoom full photo inspection sheet (opened by long-pressing any cleanup tile or tapping
 * a photo inside Compare) so the user can check sharpness, details, and folder before binning.
 */
@Composable
internal fun CleanupInspectSheet(
    target: InspectPhotoTarget,
    isSelectedForTrash: Boolean,
    onToggleTrash: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var zoomScale by remember(target.item.id) { mutableFloatStateOf(1f) }
    var panX by remember(target.item.id) { mutableFloatStateOf(0f) }
    var panY by remember(target.item.id) { mutableFloatStateOf(0f) }

    val folderLabel = target.item.bucketName.ifBlank { stringResource(R.string.cleaner_folder_device) }
    val dateLabel = formatShortDate(target.item.dateAdded)
    val headerTitle = listOf(folderLabel, dateLabel)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
        .ifBlank { target.item.name }
    val headerMeta = buildList {
        add(Formatter.formatShortFileSize(context, target.item.size))
        formatMegapixels(target.pixelCount).takeIf { it.isNotBlank() }?.let { add(it) }
        formatSharpnessWord(target.sharpness).takeIf { it.isNotBlank() }?.let { add(it) }
    }.joinToString(" · ")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (headerMeta.isNotBlank()) {
                        Text(
                            text = headerMeta,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    shape = ShapeFull
                ) {
                    Text(
                        text = stringResource(R.string.action_close),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                    )
                }
            }

            // Pinch-to-zoom preview frame
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.88f)
                    .clip(RoundedCornerShape(16.dp))
                    .clipToBounds()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .pointerInput(target.item.id) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                            zoomScale = nextScale
                            if (nextScale > 1.02f) {
                                val maxX = (size.width * (nextScale - 1f)) / 2f
                                val maxY = (size.height * (nextScale - 1f)) / 2f
                                panX = (panX + pan.x).coerceIn(-maxX, maxX)
                                panY = (panY + pan.y).coerceIn(-maxY, maxY)
                            } else {
                                panX = 0f
                                panY = 0f
                            }
                        }
                    }
                    .pointerInput(target.item.id) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (zoomScale > 1.15f) {
                                    zoomScale = 1f
                                    panX = 0f
                                    panY = 0f
                                } else {
                                    zoomScale = 2.5f
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(target.item.resolvedUri)
                        .size(1440)
                        .build(),
                    contentDescription = target.item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panX
                            translationY = panY
                        }
                )

                if (target.badge != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xBC0E0E12),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = target.badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (zoomScale > 1.05f) {
                    Surface(
                        onClick = {
                            zoomScale = 1f
                            panX = 0f
                            panY = 0f
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xBC0E0E12),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cleaner_zoom_reset, zoomScale),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = onToggleTrash,
                shape = ShapeFull,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (isSelectedForTrash) MaterialTheme.colorScheme.surfaceContainerHighest
                    else MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                    contentColor = if (isSelectedForTrash) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.error
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(
                        if (isSelectedForTrash) R.drawable.ic_ms_check_circle else R.drawable.ic_ms_delete
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (isSelectedForTrash) R.string.cleaner_keep_this_photo else R.string.cleaner_mark_for_trash
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                )
            }
        }
    }
}

internal fun formatMegapixels(pixelCount: Long): String {
    if (pixelCount <= 0L) return ""
    return String.format(Locale.US, "%.1f MP", pixelCount / 1_000_000.0)
}

@Composable
internal fun formatSharpnessWord(sharpness: Float): String = when {
    sharpness >= 32f -> stringResource(R.string.cleaner_sharpness_crisp)
    sharpness >= 16f -> stringResource(R.string.cleaner_sharpness_good)
    sharpness > 0f -> stringResource(R.string.cleaner_sharpness_soft)
    else -> ""
}

internal fun formatShortDate(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return ""
    return try {
        SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(epochSeconds * 1000L))
    } catch (_: Throwable) {
        ""
    }
}
