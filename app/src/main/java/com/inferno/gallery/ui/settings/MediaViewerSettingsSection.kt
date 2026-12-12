package com.inferno.gallery.ui.settings

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.ui.SettingsGroupCard
import com.inferno.gallery.ui.SettingsViewModel
import com.inferno.gallery.ui.SwitchSettingItem
import com.inferno.gallery.ui.settings.AiEngineOverflowModalSheet
import com.inferno.gallery.ui.settings.AiEngineSettingsCard
import com.inferno.gallery.ui.settings.AiEngineSheetSpec
import com.inferno.gallery.ui.settings.AiEngineSheetType
import com.inferno.gallery.ui.settings.AiPrivacyModalSheet
import com.inferno.gallery.ui.settings.CustomizeToolbarsScreen
import com.inferno.gallery.ui.settings.DockSettingsSection
import com.inferno.gallery.ui.settings.LookAndFeelSettingsSection
import com.inferno.gallery.ui.settings.ModelLinkItem
import com.inferno.gallery.ui.utils.UltraHdrHelper

@Composable
internal fun MediaViewerSettingsSection(
    viewModel: SettingsViewModel
) {
    val viewerBlurEffect by viewModel.viewerBlurEffect.collectAsState()
    val viewerZoomMinimapEnabled by viewModel.viewerZoomMinimapEnabled.collectAsState()
    val maxBrightnessEnabled by viewModel.maxBrightnessEnabled.collectAsState()
    val hdrDisplayEnabled by viewModel.hdrDisplayEnabled.collectAsState()
    val autoplayWithSound by viewModel.autoplayWithSoundEnabled.collectAsState()
    val context = LocalContext.current
    val isHdrSupported = remember(context) { UltraHdrHelper.isHdrSupported(context) }
    // ── Card 1: Media Viewer & Playback ──
    SettingsGroupCard(
        title = stringResource(R.string.setting_media_viewer_playback_title),
        items = listOf(
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_blur_viewer_bg_title),
                    subtitle = stringResource(R.string.setting_blur_viewer_bg_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_image),
                    checked = viewerBlurEffect,
                    onCheckedChange = { viewModel.setViewerBlurEffect(it) }
                )
            },
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_zoom_navigator_title),
                    subtitle = stringResource(R.string.setting_zoom_navigator_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_center_focus_strong),
                    checked = viewerZoomMinimapEnabled,
                    onCheckedChange = { viewModel.setViewerZoomMinimapEnabled(it) }
                )
            },
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_max_brightness_title),
                    subtitle = stringResource(R.string.setting_max_brightness_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_light_mode),
                    checked = maxBrightnessEnabled,
                    onCheckedChange = { viewModel.setMaxBrightnessEnabled(it) }
                )
            },
            {
                SwitchSettingItem(
                    title = stringResource(R.string.settings_ultra_hdr_title),
                    subtitle = stringResource(R.string.settings_ultra_hdr_desc),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_hdr_on),
                    checked = hdrDisplayEnabled,
                    onCheckedChange = { viewModel.setHdrDisplayEnabled(it) },
                    enabled = isHdrSupported
                )
            },
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_video_autoplay),
                    subtitle = stringResource(R.string.setting_video_autoplay_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_volume_up),
                    checked = autoplayWithSound,
                    onCheckedChange = { viewModel.setAutoplayWithSoundEnabled(it) }
                )
            }
        )
    )
}
