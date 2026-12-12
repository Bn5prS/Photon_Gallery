package com.inferno.gallery.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.ui.ClickableSettingItem
import com.inferno.gallery.ui.SettingsGroupCard
import com.inferno.gallery.ui.SettingsViewModel
import com.inferno.gallery.ui.SwitchSettingItem
import com.inferno.gallery.ui.components.getActiveLanguage
import com.inferno.gallery.ui.settings.AiEngineOverflowModalSheet
import com.inferno.gallery.ui.settings.AiEngineSettingsCard
import com.inferno.gallery.ui.settings.AiEngineSheetSpec
import com.inferno.gallery.ui.settings.AiEngineSheetType
import com.inferno.gallery.ui.settings.AiPrivacyModalSheet
import com.inferno.gallery.ui.settings.CustomizeToolbarsScreen
import com.inferno.gallery.ui.settings.DockSettingsSection
import com.inferno.gallery.ui.settings.LookAndFeelSettingsSection
import com.inferno.gallery.ui.settings.MediaViewerSettingsSection
import com.inferno.gallery.ui.settings.ModelLinkItem

@Composable
internal fun GeneralSettingsSection(
    viewModel: SettingsViewModel,
    currentLanguageTag: String,
    onOpenLanguage: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit
) {
    val confirmDelete by viewModel.confirmDeleteEnabled.collectAsState()
    val autoCleanTrash by viewModel.autoCleanTrashEnabled.collectAsState()
    val autoCleanDays by viewModel.autoCleanTrashDays.collectAsState()
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsState()
    val hapticsStrength by viewModel.hapticsStrength.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    // ── Card 1: Recycle Bin ──
    val recycleBinItems = mutableListOf<@Composable () -> Unit>(
        {
            SwitchSettingItem(
                title = stringResource(R.string.setting_confirm_delete),
                subtitle = stringResource(R.string.setting_confirm_delete_sub),
                icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                checked = confirmDelete,
                onCheckedChange = { viewModel.setConfirmDeleteEnabled(it) }
            )
        },
        {
            SwitchSettingItem(
                title = stringResource(R.string.auto_clean_trash),
                subtitle = stringResource(R.string.auto_clean_trash_desc),
                icon = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                checked = autoCleanTrash,
                onCheckedChange = { viewModel.setAutoCleanTrashEnabled(it) }
            )
        }
    )

    if (autoCleanTrash) {
        recycleBinItems.add {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(R.string.setting_retention_period), style = MaterialTheme.typography.bodyLarge)
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.days_count, autoCleanDays),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                        onClick = { viewModel.setAutoCleanTrashDays(7) },
                        selected = autoCleanDays == 7,
                        label = { Text(stringResource(R.string.days_count, 7)) }
                    )
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                        onClick = { viewModel.setAutoCleanTrashDays(14) },
                        selected = autoCleanDays == 14,
                        label = { Text(stringResource(R.string.days_count, 14)) }
                    )
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                        onClick = { viewModel.setAutoCleanTrashDays(30) },
                        selected = autoCleanDays == 30,
                        label = { Text(stringResource(R.string.days_count, 30)) }
                    )
                }
            }
        }
    }

    SettingsGroupCard(
        title = stringResource(R.string.setting_recycle_bin_title),
        items = recycleBinItems
    )

    // ── Card 3: Haptics ──
    val hapticsItems = mutableListOf<@Composable () -> Unit>(
        {
            SwitchSettingItem(
                title = stringResource(R.string.setting_haptics),
                subtitle = stringResource(R.string.setting_haptics_sub),
                icon = ImageVector.vectorResource(R.drawable.ic_ms_touch_app),
                checked = hapticsEnabled,
                onCheckedChange = { viewModel.setHapticsEnabled(it) }
            )
        }
    )

    if (hapticsEnabled) {
        hapticsItems.add {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(R.string.setting_haptic_strength), style = MaterialTheme.typography.bodyLarge)
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${(hapticsStrength * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Slider(
                    value = hapticsStrength,
                    onValueChange = { viewModel.setHapticsStrength(it) },
                    valueRange = 0f..1f,
                    steps = 9
                )
            }
        }
    }

    SettingsGroupCard(
        title = stringResource(R.string.setting_haptics_title),
        items = hapticsItems
    )

    // ── Card 4: Language ──
    val activeLang = getActiveLanguage(context, currentLanguageTag)
    val langSubtitle = if (currentLanguageTag.isEmpty()) {
        "${stringResource(R.string.language_system_default)} (${activeLang.displayName})"
    } else {
        "${activeLang.flagEmoji} ${activeLang.displayName}"
    }

    SettingsGroupCard(
        title = stringResource(R.string.select_language),
        items = listOf(
            {
                ClickableSettingItem(
                    title = stringResource(R.string.select_language),
                    subtitle = langSubtitle,
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_menu_book),
                    onClick = {
                        onOpenLanguage()
                    }
                )
            }
        )
    )

    // ── Card 5: Backup & Restore ──
    SettingsGroupCard(
        title = stringResource(R.string.setting_backup_restore_title),
        items = listOf(
            {
                ClickableSettingItem(
                    title = stringResource(R.string.setting_backup_title),
                    subtitle = stringResource(R.string.setting_backup_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_save),
                    onClick = {
                        onBackup()
                    }
                )
            },
            {
                ClickableSettingItem(
                    title = stringResource(R.string.setting_restore_title),
                    subtitle = stringResource(R.string.setting_restore_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_download),
                    onClick = {
                        onRestore()
                    }
                )
            }
        )
    )
}
