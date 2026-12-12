package com.inferno.gallery.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.DockPosition
import com.inferno.gallery.data.DockStyle
import com.inferno.gallery.data.PillLabelMode
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.ui.ClickableSettingItem
import com.inferno.gallery.ui.FloatingNavigationPill
import com.inferno.gallery.ui.FullWidthNavigationBar
import com.inferno.gallery.ui.SegmentedTextRow
import com.inferno.gallery.ui.SettingsGroupCard
import com.inferno.gallery.ui.SettingsViewModel
import com.inferno.gallery.ui.SwitchSettingItem
import com.inferno.gallery.ui.settings.AiEngineOverflowModalSheet
import com.inferno.gallery.ui.settings.AiEngineSettingsCard
import com.inferno.gallery.ui.settings.AiEngineSheetSpec
import com.inferno.gallery.ui.settings.AiEngineSheetType
import com.inferno.gallery.ui.settings.AiPrivacyModalSheet
import com.inferno.gallery.ui.settings.CustomizeToolbarsScreen
import com.inferno.gallery.ui.settings.LookAndFeelSettingsSection
import com.inferno.gallery.ui.settings.ModelLinkItem
import com.inferno.gallery.ui.utils.isWideScreen
import com.inferno.gallery.ui.utils.tick

@Composable
internal fun DockSettingsSection(
    viewModel: SettingsViewModel,
    onOpenCustomizeToolbars: () -> Unit
) {
    val showVideosInDock by viewModel.showVideosInDock.collectAsState()
    val dockStyle by viewModel.dockStyle.collectAsState()
    val dockPosition by viewModel.dockPosition.collectAsState()
    val pillLabelMode by viewModel.pillLabelMode.collectAsState()
    val defaultStartupTab by viewModel.defaultStartupTab.collectAsState()
    val wideScreen = isWideScreen()
    val haptic = LocalHapticFeedback.current
    // ── Card 1: Navigation Dock ──
    SettingsGroupCard(
        title = stringResource(R.string.setting_dock_navigation_title),
        items = buildList<@Composable () -> Unit> {
            add {
                var previewRoute by remember(showVideosInDock) { mutableStateOf("photos") }
                val isDockFullWidth = dockStyle == DockStyle.FULL_WIDTH
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                top = 12.dp,
                                bottom = if (isDockFullWidth) 0.dp else 14.dp
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.setting_dock_preview_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isDockFullWidth) {
                            FullWidthNavigationBar(
                                currentRoute = previewRoute,
                                showVideosTab = showVideosInDock,
                                onNavigateToPhotos = { previewRoute = "photos" },
                                onNavigateToVideos = { previewRoute = "videos" },
                                onNavigateToAlbums = { previewRoute = "albums" },
                                onNavigateToCollections = { previewRoute = "collections" },
                                onNavigateToSearch = { previewRoute = "search" },
                                barHeight = 56.dp,
                                applyNavigationInsets = false
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                FloatingNavigationPill(
                                    currentRoute = previewRoute,
                                    showVideosTab = showVideosInDock,
                                    labelMode = pillLabelMode,
                                    onNavigateToPhotos = { previewRoute = "photos" },
                                    onNavigateToVideos = { previewRoute = "videos" },
                                    onNavigateToAlbums = { previewRoute = "albums" },
                                    onNavigateToCollections = { previewRoute = "collections" },
                                    onNavigateToSearch = { previewRoute = "search" }
                                )
                            }
                        }
                    }
                }
            }
            add {
                val isDockFullWidth = dockStyle == DockStyle.FULL_WIDTH
                SwitchSettingItem(
                    title = stringResource(R.string.setting_dock_classic),
                    subtitle = stringResource(R.string.setting_dock_classic_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_list),
                    checked = isDockFullWidth,
                    onCheckedChange = { isChecked ->
                        viewModel.setDockStyle(if (isChecked) DockStyle.FULL_WIDTH else DockStyle.PILL)
                    }
                )
            }
            if (dockStyle == DockStyle.PILL) {
                add {
                    val labelOptions = listOf(
                        PillLabelMode.ICONS_ONLY to stringResource(R.string.setting_dock_label_icons),
                        PillLabelMode.ACTIVE_LABEL to stringResource(R.string.setting_dock_label_active),
                        PillLabelMode.ALL_LABELS to stringResource(R.string.setting_dock_label_all)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.setting_dock_label_style),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        SegmentedTextRow(
                            options = labelOptions,
                            selected = pillLabelMode,
                            onSelect = {
                                haptic.tick()
                                viewModel.setPillLabelMode(it)
                            },
                            textHorizontalPadding = 6.dp
                        )
                        Text(
                            text = stringResource(R.string.setting_dock_label_active_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (wideScreen) {
                    add {
                        val positionOptions = listOf(
                            DockPosition.BOTTOM_LEFT to stringResource(R.string.dock_position_left),
                            DockPosition.BOTTOM_CENTER to stringResource(R.string.dock_position_center),
                            DockPosition.BOTTOM_RIGHT to stringResource(R.string.dock_position_right)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.setting_dock_position),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            SegmentedTextRow(
                                options = positionOptions,
                                selected = dockPosition,
                                onSelect = viewModel::setDockPosition,
                                textHorizontalPadding = 8.dp
                            )
                            Text(
                                text = stringResource(R.string.setting_dock_position_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            add {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_dock_videos),
                    subtitle = stringResource(R.string.setting_dock_videos_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_play_arrow),
                    checked = showVideosInDock,
                    onCheckedChange = { viewModel.setShowVideosInDock(it) }
                )
            }
            add {
                val tabOptions = buildList {
                    add("photos" to stringResource(R.string.nav_photos))
                    if (showVideosInDock) {
                        add("videos" to stringResource(R.string.album_videos))
                    }
                    add("albums" to stringResource(R.string.nav_albums))
                    add("collections" to stringResource(R.string.nav_collections))
                }
                val activeStartupTab = SettingsRepository.sanitizeStartupTab(
                    defaultStartupTab,
                    showVideosInDock
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.setting_default_startup_tab),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SegmentedTextRow(
                        options = tabOptions,
                        selected = activeStartupTab,
                        onSelect = viewModel::setDefaultStartupTab,
                        textHorizontalPadding = 4.dp
                    )
                    Text(
                        text = stringResource(R.string.setting_default_startup_tab_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    )

    // ── Card 2: Customize Toolbars ──
    SettingsGroupCard(
        title = stringResource(R.string.customize_toolbars_title),
        items = listOf(
            {
                ClickableSettingItem(
                    title = stringResource(R.string.customize_toolbars_title),
                    subtitle = stringResource(R.string.customize_toolbars_subtitle),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_tune),
                    onClick = { onOpenCustomizeToolbars() }
                )
            }
        )
    )
}
