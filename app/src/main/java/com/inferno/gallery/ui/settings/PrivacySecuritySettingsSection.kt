package com.inferno.gallery.ui.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.AppLockAuthManager
import com.inferno.gallery.data.model.ExifStripAction
import com.inferno.gallery.ui.ClickableSettingItem
import com.inferno.gallery.ui.SettingsGroupCard
import com.inferno.gallery.ui.SettingsViewModel
import com.inferno.gallery.ui.SwitchSettingItem
import com.inferno.gallery.ui.components.AppLockDialogMode
import com.inferno.gallery.ui.components.AppLockPinFlowDialog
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

@Composable
internal fun PrivacySecuritySettingsSection(
    viewModel: SettingsViewModel,
    appLockAuthManager: AppLockAuthManager,
    onOpenExcludedFolders: () -> Unit
) {
    val appLockEnabled by viewModel.appLockEnabled.collectAsState()
    val appLockBiometricEnabled by viewModel.appLockBiometricEnabled.collectAsState()
    val appLockTimeoutSeconds by viewModel.appLockTimeoutSeconds.collectAsState()
    val secureRecentsEnabled by viewModel.secureRecentsEnabled.collectAsState()
    val stripMetadataOnShare by viewModel.stripMetadataOnShare.collectAsState()
    val exifStripAction by viewModel.exifStripAction.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    var activeAppLockDialogMode by remember { mutableStateOf<AppLockDialogMode?>(null) }
    var showAppLockTimeoutDialog by remember { mutableStateOf(false) }
    var showExifStripActionDialog by remember { mutableStateOf(false) }
    val appLockItems = mutableListOf<@Composable () -> Unit>(
        {
            SwitchSettingItem(
                title = stringResource(R.string.applock_title),
                subtitle = stringResource(R.string.applock_sub),
                icon = ImageVector.vectorResource(R.drawable.ic_ms_lock),
                checked = appLockEnabled,
                onCheckedChange = { enable ->
                    if (enable) {
                        if (appLockAuthManager.isPinConfigured(context)) {
                            viewModel.setAppLockEnabled(true)
                        } else {
                            activeAppLockDialogMode = AppLockDialogMode.SETUP
                        }
                    } else {
                        if (appLockAuthManager.isPinConfigured(context)) {
                            activeAppLockDialogMode = AppLockDialogMode.VERIFY_TO_DISABLE
                        } else {
                            viewModel.setAppLockEnabled(false)
                        }
                    }
                }
            )
        }
    )

    if (appLockEnabled) {
        val biometricsAvailable = appLockAuthManager.canAuthenticateWithBiometrics(context)
        appLockItems.add {
            SwitchSettingItem(
                title = stringResource(R.string.applock_biometric_title),
                subtitle = stringResource(R.string.applock_biometric_sub),
                icon = ImageVector.vectorResource(R.drawable.ic_ms_fingerprint),
                checked = appLockBiometricEnabled && biometricsAvailable,
                onCheckedChange = { enable ->
                    if (enable && !biometricsAvailable) {
                        android.widget.Toast.makeText(
                            context,
                            resources.getString(R.string.applock_no_biometrics_toast),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    } else if (appLockAuthManager.isPinConfigured(context)) {
                        activeAppLockDialogMode = if (enable) {
                            AppLockDialogMode.VERIFY_TO_ENABLE_BIOMETRIC
                        } else {
                            AppLockDialogMode.VERIFY_TO_DISABLE_BIOMETRIC
                        }
                    } else {
                        viewModel.setAppLockBiometricEnabled(enable)
                    }
                }
            )
        }
        appLockItems.add {
            ClickableSettingItem(
                title = stringResource(R.string.applock_timeout_title),
                subtitle = formatAppLockTimeoutLabel(appLockTimeoutSeconds),
                icon = ImageVector.vectorResource(R.drawable.ic_ms_schedule),
                onClick = { showAppLockTimeoutDialog = true }
            )
        }
        appLockItems.add {
            ClickableSettingItem(
                title = stringResource(R.string.applock_change_pin_title),
                subtitle = stringResource(R.string.applock_change_pin_sub),
                icon = ImageVector.vectorResource(R.drawable.ic_ms_key),
                onClick = {
                    activeAppLockDialogMode = AppLockDialogMode.CHANGE_PIN
                }
            )
        }
    }

    SettingsGroupCard(
        title = stringResource(R.string.applock_title),
        items = appLockItems
    )

    SettingsGroupCard(
        title = stringResource(R.string.setting_recents_security_title),
        items = listOf(
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_hide_recents),
                    subtitle = stringResource(R.string.setting_hide_recents_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_shield_lock),
                    checked = secureRecentsEnabled,
                    onCheckedChange = { viewModel.setSecureRecentsEnabled(it) }
                )
            }
        )
    )

    SettingsGroupCard(
        title = stringResource(R.string.setting_metadata_privacy_title),
        items = listOf(
            {
                SwitchSettingItem(
                    title = stringResource(R.string.setting_strip_metadata_title),
                    subtitle = stringResource(R.string.setting_strip_metadata_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_verified_user),
                    checked = stripMetadataOnShare,
                    onCheckedChange = { viewModel.setStripMetadataOnShare(it) }
                )
            },
            {
                val actionSubtitle = when (exifStripAction) {
                    ExifStripAction.ASK_EVERY_TIME -> stringResource(R.string.setting_exif_strip_action_ask)
                    ExifStripAction.SAVE_AS_COPY -> stringResource(R.string.setting_exif_strip_action_copy)
                    ExifStripAction.OVERWRITE_ORIGINAL -> stringResource(R.string.setting_exif_strip_action_overwrite)
                }
                ClickableSettingItem(
                    title = stringResource(R.string.setting_exif_strip_action_title),
                    subtitle = actionSubtitle,
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_cleaning_services),
                    onClick = { showExifStripActionDialog = true }
                )
            }
        )
    )

    SettingsGroupCard(
        title = stringResource(R.string.setting_folder_visibility_title),
        items = listOf(
            {
                ClickableSettingItem(
                    title = stringResource(R.string.setting_excluded_folders_category),
                    subtitle = stringResource(R.string.setting_excluded_folders_category_sub),
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_folder_off),
                    onClick = { onOpenExcludedFolders() }
                )
            }
        )
    )

    if (showExifStripActionDialog) {
        AlertDialog(
            onDismissRequest = { showExifStripActionDialog = false },
            title = { Text(stringResource(R.string.setting_exif_strip_action_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.setting_exif_strip_action_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ExifStripAction.entries.forEach { action ->
                        val label = when (action) {
                            ExifStripAction.ASK_EVERY_TIME -> stringResource(R.string.setting_exif_strip_action_ask)
                            ExifStripAction.SAVE_AS_COPY -> stringResource(R.string.setting_exif_strip_action_copy)
                            ExifStripAction.OVERWRITE_ORIGINAL -> stringResource(R.string.setting_exif_strip_action_overwrite)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.setExifStripAction(action)
                                    showExifStripActionDialog = false
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = (exifStripAction == action),
                                onClick = {
                                    viewModel.setExifStripAction(action)
                                    showExifStripActionDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExifStripActionDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    activeAppLockDialogMode?.let { dialogMode ->
        AppLockPinFlowDialog(
            mode = dialogMode,
            authManager = appLockAuthManager,
            onSuccess = {
                when (dialogMode) {
                    AppLockDialogMode.SETUP -> {
                        viewModel.setAppLockEnabled(true)
                    }

                    AppLockDialogMode.CHANGE_PIN -> {
                        // PIN saved inside dialog
                    }

                    AppLockDialogMode.VERIFY_TO_DISABLE -> {
                        viewModel.setAppLockEnabled(false)
                    }

                    AppLockDialogMode.VERIFY_TO_ENABLE_BIOMETRIC -> {
                        viewModel.setAppLockBiometricEnabled(true)
                    }

                    AppLockDialogMode.VERIFY_TO_DISABLE_BIOMETRIC -> {
                        viewModel.setAppLockBiometricEnabled(false)
                    }
                }
                activeAppLockDialogMode = null
            },
            onDismiss = {
                activeAppLockDialogMode = null
            }
        )
    }

    if (showAppLockTimeoutDialog) {
        val timeoutOptions = listOf(
            0 to stringResource(R.string.applock_timeout_immediate),
            20 to stringResource(R.string.applock_timeout_20s),
            60 to stringResource(R.string.applock_timeout_1m),
            300 to stringResource(R.string.applock_timeout_5m),
            900 to stringResource(R.string.applock_timeout_15m)
        )
        AlertDialog(
            onDismissRequest = { showAppLockTimeoutDialog = false },
            title = { Text(stringResource(R.string.applock_timeout_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    timeoutOptions.forEach { (seconds, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.setAppLockTimeoutSeconds(seconds)
                                    showAppLockTimeoutDialog = false
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = appLockTimeoutSeconds == seconds,
                                onClick = {
                                    viewModel.setAppLockTimeoutSeconds(seconds)
                                    showAppLockTimeoutDialog = false
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppLockTimeoutDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun formatAppLockTimeoutLabel(seconds: Int): String = when (seconds) {
    0 -> stringResource(R.string.applock_timeout_immediate)

    20 -> stringResource(R.string.applock_timeout_20s)

    60 -> stringResource(R.string.applock_timeout_1m)

    300 -> stringResource(R.string.applock_timeout_5m)

    900 -> stringResource(R.string.applock_timeout_15m)

    else -> if (seconds < 60) {
        stringResource(R.string.applock_timeout_seconds, seconds)
    } else {
        stringResource(R.string.applock_timeout_minutes, seconds / 60)
    }
}
