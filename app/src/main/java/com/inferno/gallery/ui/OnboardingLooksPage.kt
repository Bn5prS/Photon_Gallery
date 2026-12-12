package com.inferno.gallery.ui

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.ui.components.FourQuadrantColorSwatch
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.theme.ThemePalettes

@Composable
internal fun SetupLooksFeelPage(
    settingsViewModel: SettingsViewModel?,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    val currentThemeMode = settingsViewModel?.themeMode?.collectAsState()?.value ?: ThemeMode.DARK
    val useMaterialYou = settingsViewModel?.useMaterialYou?.collectAsState()?.value
        ?: (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
    val colorPresetName = settingsViewModel?.colorPresetName?.collectAsState()?.value
        ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "dynamic" else "default_blue"
    val useAmoledBlack = settingsViewModel?.useAmoledBlack?.collectAsState()?.value ?: true
    val isSystemDark = isSystemInDarkTheme()
    val isCurrentlyDark = when (currentThemeMode) {
        ThemeMode.SYSTEM -> isSystemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpacingTokens.XL, vertical = SpacingTokens.M),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.Start
        ) {
            Spacer(modifier = Modifier.height(SpacingTokens.S))

            Text(
                text = stringResource(R.string.onboarding_look_title),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(SpacingTokens.XS))

            Text(
                text = stringResource(R.string.onboarding_look_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(SpacingTokens.L))

            // Interactive Live Theme Preview Card
            OnboardingLiveThemePreview(
                isCurrentlyDark = isCurrentlyDark,
                useAmoledBlack = useAmoledBlack
            )

            Spacer(modifier = Modifier.height(SpacingTokens.L))

            // Two-layer segmented tonal Look & Feel Tray (Theme Mode + AMOLED + Curated Palettes)
            val lookTileColor = onboardingInnerTileColor()
            val lookTileShadow = onboardingInnerTileShadowElevation()
            val activeThemeLabel = when (currentThemeMode) {
                ThemeMode.SYSTEM -> stringResource(R.string.onboarding_theme_follow_device)
                ThemeMode.LIGHT -> stringResource(R.string.theme_mode_light)
                ThemeMode.DARK -> stringResource(R.string.theme_mode_dark)
            }
            val activePaletteName = when {
                useMaterialYou || colorPresetName == "dynamic" -> stringResource(R.string.material_you)
                else -> stringResource(ThemePalettes.getById(colorPresetName).nameRes)
            }
            val curatedOnboardingPalettes = remember {
                listOf(
                    ThemePalettes.SageForest,
                    ThemePalettes.DefaultPhotonBlue,
                    ThemePalettes.AquaTurquoise,
                    ThemePalettes.RoyalAmethyst,
                    ThemePalettes.DesertPeach,
                    ThemePalettes.SilverSlate
                )
            }

            OnboardingCausticTray(phaseOffset = 2.7f) {
                // Segment 0: Theme Mode Selector (System, Light, Dark)
                Surface(
                    shape = onboardingSegmentedTileShape(0, 3),
                    color = lookTileColor,
                    shadowElevation = lookTileShadow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.theme_mode),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = activeThemeLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Surface(
                            shape = ShapeFull,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val themeOptions = listOf(
                                    Triple(ThemeMode.SYSTEM, R.drawable.ic_ms_wb_twilight, stringResource(R.string.theme_mode_system)),
                                    Triple(ThemeMode.LIGHT, R.drawable.ic_ms_light_mode, stringResource(R.string.theme_mode_light)),
                                    Triple(ThemeMode.DARK, R.drawable.ic_ms_dark_mode, stringResource(R.string.theme_mode_dark))
                                )
                                themeOptions.forEach { (mode, iconRes, label) ->
                                    val selected = currentThemeMode == mode
                                    Surface(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            settingsViewModel?.setThemeMode(mode)
                                        },
                                        shape = ShapeFull,
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        shadowElevation = 0.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(iconRes),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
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

                // Segment 1: Pure AMOLED Black Switch
                Surface(
                    shape = onboardingSegmentedTileShape(1, 3),
                    color = lookTileColor,
                    shadowElevation = lookTileShadow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = isCurrentlyDark) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                settingsViewModel?.setUseAmoledBlack(!useAmoledBlack)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_contrast),
                            contentDescription = null,
                            tint = if (useAmoledBlack && isCurrentlyDark) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.onboarding_amoled_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = if (isCurrentlyDark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(
                                    if (isCurrentlyDark) R.string.onboarding_amoled_sub_dark
                                    else R.string.onboarding_amoled_sub_light
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(SpacingTokens.S))

                        Switch(
                            checked = useAmoledBlack,
                            onCheckedChange = { checked ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                settingsViewModel?.setUseAmoledBlack(checked)
                            },
                            enabled = isCurrentlyDark,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                uncheckedBorderColor = Color.Transparent,
                                disabledUncheckedBorderColor = Color.Transparent
                            )
                        )
                    }
                }

                // Segment 2: Curated Color Palette Selector
                Surface(
                    shape = onboardingSegmentedTileShape(2, 3),
                    color = lookTileColor,
                    shadowElevation = lookTileShadow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_accent_palette),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary,
                                shadowElevation = 0.dp
                            ) {
                                Text(
                                    text = activePaletteName,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }

                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Dynamic Material You Swatch (Android 12+)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                item {
                                    ColorSwatchItem(
                                        title = stringResource(R.string.material_you),
                                        color = MaterialTheme.colorScheme.primary,
                                        isSelected = useMaterialYou || colorPresetName == "dynamic",
                                        isDynamic = true,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            settingsViewModel?.setUseMaterialYou(true)
                                            settingsViewModel?.setColorPresetName("dynamic")
                                        }
                                    )
                                }
                            }

                            // Curated 6 Onboarding Palettes (rest available in Settings)
                            items(curatedOnboardingPalettes) { palette ->
                                FourQuadrantColorSwatch(
                                    palette = palette,
                                    isSelected = !useMaterialYou && colorPresetName != "dynamic" && (colorPresetName == palette.id),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        settingsViewModel?.setUseMaterialYou(false)
                                        settingsViewModel?.setColorPresetName(palette.id)
                                    }
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.onboarding_more_palettes_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.XL))
        }

        // Bottom Action Dock: Back & Next Buttons
        OnboardingNavigationDock(
            onBack = onBack,
            onNext = onContinue,
            nextText = stringResource(R.string.onboarding_action_next),
            nextIconRes = R.drawable.ic_ms_chevron_right
        )
    }
}
