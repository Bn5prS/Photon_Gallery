package com.inferno.gallery.ui.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.MemoriesCarouselStyle
import com.inferno.gallery.data.PinnedAlbumsStyle
import com.inferno.gallery.data.TimelineLayoutMode
import com.inferno.gallery.ui.ClickableSettingItem
import com.inferno.gallery.ui.GalleryViewModel
import com.inferno.gallery.ui.SegmentedTextRow
import com.inferno.gallery.ui.SettingsGroupCard
import com.inferno.gallery.ui.SettingsViewModel
import com.inferno.gallery.ui.SwitchSettingItem
import com.inferno.gallery.ui.TimelineLayoutPreviewCard
import com.inferno.gallery.ui.restoreAllUnstackedPhotos
import com.inferno.gallery.ui.setGridCellsCount
import com.inferno.gallery.ui.setPhotoStacksEnabled
import com.inferno.gallery.ui.settings.AiEngineOverflowModalSheet
import com.inferno.gallery.ui.settings.AiEngineSettingsCard
import com.inferno.gallery.ui.settings.AiEngineSheetSpec
import com.inferno.gallery.ui.settings.AiEngineSheetType
import com.inferno.gallery.ui.settings.AiPrivacyModalSheet
import com.inferno.gallery.ui.settings.CustomizeToolbarsScreen
import com.inferno.gallery.ui.settings.DockSettingsSection
import com.inferno.gallery.ui.settings.GeneralSettingsSection
import com.inferno.gallery.ui.settings.LookAndFeelSettingsSection
import com.inferno.gallery.ui.settings.MediaViewerSettingsSection
import com.inferno.gallery.ui.settings.ModelLinkItem
import com.inferno.gallery.ui.settings.PrivacySecuritySettingsSection
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.theme.getSegmentShape
import com.inferno.gallery.ui.toggleMemoriesExcludedFolder
import com.inferno.gallery.ui.utils.pressScale
import com.inferno.gallery.ui.utils.tick
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimelineAlbumsSettingsSection(
    viewModel: SettingsViewModel,
    galleryViewModel: GalleryViewModel
) {
    val timelineLayoutMode by viewModel.timelineLayoutMode.collectAsState()
    val gridCellsCount by galleryViewModel.gridCellsCount.collectAsState()
    val thumbnailCornerRadius by viewModel.thumbnailCornerRadius.collectAsState()
    val photoStacksEnabled by viewModel.photoStacksEnabled.collectAsState()
    val restorableStackCount by galleryViewModel.restorableStackCount.collectAsState()
    val showMemories by viewModel.showMemories.collectAsState()
    val memoriesCarouselStyle by viewModel.memoriesCarouselStyle.collectAsState()
    val pinnedAlbumsStyle by viewModel.pinnedAlbumsStyle.collectAsState()
    val memoriesDismissed by viewModel.memoriesDismissed.collectAsState()
    val showAlbumSize by viewModel.showAlbumSize.collectAsState()
    val showHiddenAlbums by viewModel.showHiddenAlbums.collectAsState()
    val showEmptyAlbums by viewModel.showEmptyAlbums.collectAsState()
    val localCtx = androidx.compose.ui.platform.LocalContext.current
    val localRes = androidx.compose.ui.platform.LocalResources.current
    val haptic = LocalHapticFeedback.current
    // ── Card 1: Timeline Layout & Grid (Clean Live Stage + Borderless Toggle + One-Tap Chips) ──
    SettingsGroupCard(
        title = stringResource(R.string.setting_timeline_grid_title),
        items = listOf<@Composable () -> Unit>(
            {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TimelineLayoutPreviewCard(
                        layoutMode = timelineLayoutMode,
                        columns = gridCellsCount,
                        cornerRadius = thumbnailCornerRadius
                    )

                    // Borderless Material 3 Expressive connected tray (Standard vs Editorial Mosaic)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val modes = listOf(
                                Triple(
                                    TimelineLayoutMode.STANDARD_GRID,
                                    R.drawable.ic_ms_grid_view,
                                    R.string.layout_standard
                                ),
                                Triple(
                                    TimelineLayoutMode.EDITORIAL_MOSAIC,
                                    R.drawable.ic_ms_dashboard,
                                    R.string.layout_editorial_mosaic
                                )
                            )
                            modes.forEach { (mode, iconRes, labelRes) ->
                                val isSelected = timelineLayoutMode == mode
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .pressScale()
                                        .clickable {
                                            haptic.tick()
                                            viewModel.setTimelineLayoutMode(mode)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(iconRes),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(labelRes),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                            ),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            {
                // Connected discrete columns selector (2..8)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.setting_grid_items_per_row),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.setting_tap_to_set),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val colCounts = (2..8).toList()
                    val activeCols = gridCellsCount.coerceIn(2, 8)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        colCounts.forEachIndexed { index, count ->
                            val isSelected = activeCols == count
                            val chipShape = getSegmentShape(
                                index = index,
                                total = colCounts.size,
                                outerCorner = 14.dp,
                                innerCorner = 6.dp
                            )
                            Surface(
                                shape = chipShape,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(chipShape)
                                    .pressScale()
                                    .clickable {
                                        haptic.tick()
                                        galleryViewModel.setGridCellsCount(count)
                                    }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            },
            {
                // Full 0..16 dp thumbnail corner radius slider + 1dp steppers + quick presets (#94)
                val currentRadiusDp = thumbnailCornerRadius.coerceIn(0f, 16f).roundToInt()
                val presets = listOf(0, 4, 8, 12, 16)
                val descriptor = when {
                    currentRadiusDp == 0 -> stringResource(R.string.setting_corner_sharp)
                    currentRadiusDp <= 4 -> stringResource(R.string.setting_corner_subtle)
                    currentRadiusDp <= 8 -> stringResource(R.string.setting_corner_balanced)
                    currentRadiusDp <= 12 -> stringResource(R.string.setting_corner_rounded)
                    else -> stringResource(R.string.setting_corner_soft)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.setting_thumbnail_corner_radius),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$descriptor · ${stringResource(R.string.setting_corner_radius_dp, currentRadiusDp)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .pressScale()
                                .clickable(enabled = currentRadiusDp > 0) {
                                    haptic.tick()
                                    viewModel.setThumbnailCornerRadius((currentRadiusDp - 1).coerceAtLeast(0).toFloat())
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "−",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (currentRadiusDp > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                            }
                        }
                        Slider(
                            value = currentRadiusDp.toFloat(),
                            onValueChange = { raw ->
                                val snapped = raw.roundToInt().coerceIn(0, 16)
                                if (snapped != currentRadiusDp) {
                                    haptic.tick()
                                    viewModel.setThumbnailCornerRadius(snapped.toFloat())
                                }
                            },
                            valueRange = 0f..16f,
                            steps = 15,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .pressScale()
                                .clickable(enabled = currentRadiusDp < 16) {
                                    haptic.tick()
                                    viewModel.setThumbnailCornerRadius((currentRadiusDp + 1).coerceAtMost(16).toFloat())
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "+",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (currentRadiusDp < 16) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        presets.forEachIndexed { index, presetDp ->
                            val isSelected = currentRadiusDp == presetDp
                            val chipShape = getSegmentShape(
                                index = index,
                                total = presets.size,
                                outerCorner = 14.dp,
                                innerCorner = 6.dp
                            )
                            Surface(
                                shape = chipShape,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(chipShape)
                                    .pressScale()
                                    .clickable {
                                        haptic.tick()
                                        viewModel.setThumbnailCornerRadius(presetDp.toFloat())
                                    }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Text(
                                        text = "${presetDp}dp",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        )
    )

    // ── Card 2: Feed Organization (Stacks & Memories) ──
    SettingsGroupCard(
        title = stringResource(R.string.setting_feed_organization_title),
        items = buildList<@Composable () -> Unit> {
            add {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_photo_stacks),
                    subtitle = stringResource(R.string.setting_photo_stacks_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_burst_mode),
                    checked = photoStacksEnabled,
                    onCheckedChange = { viewModel.setPhotoStacksEnabled(it) }
                )
            }
            if (photoStacksEnabled && restorableStackCount > 0) {
                add {
                    val localCtx = LocalContext.current
                    val localRes = LocalResources.current
                    ClickableSettingItem(
                        title = stringResource(R.string.stack_restore_unstacked_title),
                        subtitle = stringResource(R.string.stack_restore_unstacked_sub, restorableStackCount),
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_burst_mode),
                        onClick = {
                            galleryViewModel.restoreAllUnstackedPhotos { restoredCount ->
                                if (restoredCount > 0) {
                                    android.widget.Toast.makeText(
                                        localCtx,
                                        localRes.getString(R.string.stack_restored_all_toast, restoredCount),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    )
                }
            }
            add {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_memories),
                    subtitle = stringResource(R.string.setting_memories_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_history),
                    checked = showMemories,
                    onCheckedChange = { viewModel.setShowMemories(it) }
                )
            }
            if (showMemories) {
                add {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.setting_memories_style_title),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        SegmentedTextRow(
                            options = MemoriesCarouselStyle.entries.map { style ->
                                style to when (style) {
                                    MemoriesCarouselStyle.STORIES -> stringResource(R.string.setting_memories_style_stories)
                                    MemoriesCarouselStyle.SPOTLIGHT -> stringResource(R.string.setting_memories_style_spotlight)
                                }
                            },
                            selected = memoriesCarouselStyle,
                            onSelect = viewModel::setMemoriesCarouselStyle
                        )

                        val desc = when (memoriesCarouselStyle) {
                            MemoriesCarouselStyle.STORIES -> stringResource(R.string.setting_memories_style_stories_desc)
                            MemoriesCarouselStyle.SPOTLIGHT -> stringResource(R.string.setting_memories_style_spotlight_desc)
                        }
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (showMemories) {
                add {
                    val allFolders by galleryViewModel.allBucketNames.collectAsState()
                    val memExcluded by galleryViewModel.memoriesExcludedFolders.collectAsState()
                    var showMemoriesFilterSheet by remember { mutableStateOf(false) }

                    ClickableSettingItem(
                        title = stringResource(R.string.setting_memories_excluded_folders),
                        subtitle = when (memExcluded.size) {
                            0 -> stringResource(R.string.setting_memories_excluded_all)
                            1 -> stringResource(R.string.setting_memories_excluded_count_one)
                            else -> stringResource(R.string.setting_memories_excluded_count_many, memExcluded.size)
                        },
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                        onClick = { showMemoriesFilterSheet = true }
                    )

                    if (showMemoriesFilterSheet) {
                        ModalBottomSheet(
                            onDismissRequest = { showMemoriesFilterSheet = false }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = 24.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.setting_memories_excluded_folders),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.setting_memories_excluded_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                allFolders.forEach { folderName ->
                                    val included = folderName !in memExcluded
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = folderName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(
                                            checked = included,
                                            onCheckedChange = { galleryViewModel.toggleMemoriesExcludedFolder(folderName) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (showMemories && memoriesDismissed) {
                add {
                    ClickableSettingItem(
                        title = stringResource(R.string.setting_restore_spotlight_title),
                        subtitle = stringResource(R.string.setting_restore_spotlight_sub),
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_auto_fix_high),
                        onClick = { viewModel.restoreMemoriesBanner() }
                    )
                }
            }
        }
    )

    // ── Card 2: Albums & Collections ──
    SettingsGroupCard(
        title = stringResource(R.string.setting_albums_library_title),
        items = listOf(
            {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.L, vertical = SpacingTokens.M),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                ) {
                    Text(
                        text = stringResource(R.string.setting_pinned_albums_style_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    SegmentedTextRow(
                        options = PinnedAlbumsStyle.entries.map { style ->
                            style to when (style) {
                                PinnedAlbumsStyle.DEFAULT -> stringResource(R.string.setting_pinned_albums_style_default)
                                PinnedAlbumsStyle.PORTRAIT -> stringResource(R.string.setting_pinned_albums_style_portrait)
                                PinnedAlbumsStyle.SPOTLIGHT -> stringResource(R.string.setting_pinned_albums_style_spotlight)
                            }
                        },
                        selected = pinnedAlbumsStyle,
                        onSelect = viewModel::setPinnedAlbumsStyle
                    )

                    val desc = when (pinnedAlbumsStyle) {
                        PinnedAlbumsStyle.DEFAULT -> stringResource(R.string.setting_pinned_albums_style_default_desc)
                        PinnedAlbumsStyle.PORTRAIT -> stringResource(R.string.setting_pinned_albums_style_portrait_desc)
                        PinnedAlbumsStyle.SPOTLIGHT -> stringResource(R.string.setting_pinned_albums_style_spotlight_desc)
                    }
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_show_album_size),
                    subtitle = stringResource(R.string.setting_show_album_size_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                    checked = showAlbumSize,
                    onCheckedChange = { viewModel.setShowAlbumSize(it) }
                )
            },
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_show_hidden),
                    subtitle = stringResource(R.string.setting_show_hidden_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_visibility),
                    checked = showHiddenAlbums,
                    onCheckedChange = { viewModel.setShowHiddenAlbums(it) }
                )
            },
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_show_empty),
                    subtitle = stringResource(R.string.setting_show_empty_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                    checked = showEmptyAlbums,
                    onCheckedChange = { viewModel.setShowEmptyAlbums(it) }
                )
            }
        )
    )
}
