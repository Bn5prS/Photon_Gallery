package com.inferno.gallery.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.ui.FontScaleSettingItem
import com.inferno.gallery.ui.SettingsGroupCard
import com.inferno.gallery.ui.SettingsViewModel
import com.inferno.gallery.ui.SwitchSettingItem
import com.inferno.gallery.ui.ThemeMode
import com.inferno.gallery.ui.settings.AiEngineOverflowModalSheet
import com.inferno.gallery.ui.settings.AiEngineSettingsCard
import com.inferno.gallery.ui.settings.AiEngineSheetSpec
import com.inferno.gallery.ui.settings.AiEngineSheetType
import com.inferno.gallery.ui.settings.AiPrivacyModalSheet
import com.inferno.gallery.ui.settings.CustomizeToolbarsScreen
import com.inferno.gallery.ui.settings.ModelLinkItem
import com.inferno.gallery.ui.theme.ThemePalettes

@Composable
internal fun LookAndFeelSettingsSection(
    viewModel: SettingsViewModel,
    onOpenCustomColor: () -> Unit,
    onOpenCuratedPalettes: () -> Unit
) {
    val themeMode by viewModel.themeMode.collectAsState()
    val useMaterialYou by viewModel.useMaterialYou.collectAsState()
    val colorPresetName by viewModel.colorPresetName.collectAsState()
    val appSeedColor by viewModel.appSeedColor.collectAsState()
    val useAmoledBlack by viewModel.useAmoledBlack.collectAsState()
    val useSystemFont by viewModel.useSystemFont.collectAsState()
    val fontScale by viewModel.fontScale.collectAsState()
    val isSystemDark = isSystemInDarkTheme()
    val isCurrentlyDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    // ── Card 1: Theme & Colors ──
    SettingsGroupCard(
        title = stringResource(R.string.setting_theme_mode),
        items = listOf(
            {
                Column(modifier = Modifier.padding(16.dp)) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                            onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                            selected = themeMode == ThemeMode.SYSTEM,
                            icon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_wb_twilight), contentDescription = null) },
                            label = { Text(stringResource(R.string.setting_theme_system), style = MaterialTheme.typography.labelMedium) }
                        )
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                            onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                            selected = themeMode == ThemeMode.LIGHT,
                            icon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_light_mode), contentDescription = null) },
                            label = { Text(stringResource(R.string.setting_theme_light), style = MaterialTheme.typography.labelMedium) }
                        )
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                            onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                            selected = themeMode == ThemeMode.DARK,
                            icon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_dark_mode), contentDescription = null) },
                            label = { Text(stringResource(R.string.setting_theme_dark), style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            },
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_amoled_black),
                    subtitle = stringResource(R.string.setting_amoled_black_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_contrast),
                    checked = useAmoledBlack,
                    onCheckedChange = { viewModel.setUseAmoledBlack(it) },
                    enabled = isCurrentlyDark
                )
            },
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_material_you),
                    subtitle = stringResource(R.string.setting_material_you_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_palette),
                    checked = useMaterialYou || colorPresetName == "dynamic",
                    onCheckedChange = { viewModel.setUseMaterialYou(it) }
                )
            },
            {
                val isPresetActive = !useMaterialYou && colorPresetName != "dynamic" && colorPresetName != "custom"
                val activePalette = if (isPresetActive) ThemePalettes.getById(colorPresetName) else null
                val paletteSubtitle = when {
                    isPresetActive && activePalette != null -> stringResource(activePalette.nameRes)
                    useMaterialYou || colorPresetName == "dynamic" -> stringResource(R.string.setting_palette_material_you)
                    colorPresetName == "custom" -> stringResource(R.string.setting_palette_custom_active)
                    else -> stringResource(R.string.setting_color_palette_sub)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenCuratedPalettes() }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (activePalette != null) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(36.dp)) {
                                    val hw = size.width / 2f
                                    val hh = size.height / 2f
                                    val qSize = Size(hw, hh)
                                    drawRect(activePalette.quadrantColors[0], Offset.Zero, qSize)
                                    drawRect(activePalette.quadrantColors[1], Offset(hw, 0f), qSize)
                                    drawRect(activePalette.quadrantColors[2], Offset(0f, hh), qSize)
                                    drawRect(activePalette.quadrantColors[3], Offset(hw, hh), qSize)
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_palette),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column {
                            Text(
                                text = stringResource(R.string.setting_color_palette),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = paletteSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = { onOpenCuratedPalettes() },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_choose),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            },
            {
                val isCustomActive = !useMaterialYou && colorPresetName == "custom"
                val effectiveColorInt = if (colorPresetName == "custom" && appSeedColor != -1) appSeedColor else 0xFF4285F4.toInt()
                val effectiveColor = Color(effectiveColorInt)
                val hexCode = String.format("#%06X", (0xFFFFFF and effectiveColorInt))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.setUseMaterialYou(false)
                            viewModel.setColorPresetName("custom")
                            onOpenCustomColor()
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(effectiveColor)
                                .border(
                                    width = if (isCustomActive) 2.5.dp else 1.dp,
                                    color = if (isCustomActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCustomActive) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (ColorUtils.calculateLuminance(effectiveColorInt) > 0.5) Color.Black else Color.White)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.setting_custom_color_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isCustomActive) hexCode else stringResource(R.string.setting_custom_color_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            viewModel.setUseMaterialYou(false)
                            viewModel.setColorPresetName("custom")
                            onOpenCustomColor()
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_customize),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        )
    )

    // ── Card 2: Typography ──
    SettingsGroupCard(
        title = stringResource(R.string.setting_typography_title),
        items = listOf(
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_use_system_font_title),
                    subtitle = stringResource(R.string.setting_use_system_font_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_text_fields),
                    checked = useSystemFont,
                    onCheckedChange = { viewModel.setUseSystemFont(it) }
                )
            },
            {
                FontScaleSettingItem(
                    fontScale = fontScale,
                    onFontScaleChange = { viewModel.setFontScale(it) },
                    onReset = { viewModel.setFontScale(1.0f) }
                )
            }
        )
    )
}
