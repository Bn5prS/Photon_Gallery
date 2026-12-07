package com.inferno.gallery.ui.settings

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.cloud.CloudAlbumRuleEntity
import com.inferno.gallery.data.cloud.MediaOffloadPolicy
import com.inferno.gallery.data.cloud.OriginalDownloadPolicy
import com.inferno.gallery.data.cloud.PreviewCompressionMode
import com.inferno.gallery.ui.components.PhotonConnectedCardGroup
import com.inferno.gallery.ui.components.PhotonConnectedCardWrapper
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.theme.ShapeMedium
import kotlin.math.roundToInt

/**
 * Comprehensive Material 3 Expressive "Cloud & Storage" settings section for optional
 * Copyparty WebDAV synchronization, local WebP previews, LRU original cache, storage
 * optimization, per-album rules, and desktop index export/import.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun CloudStorageSettingsContent(
    cloudViewModel: CloudSettingsViewModel = viewModel()
) {
    val context = LocalContext.current
    val settings by cloudViewModel.settings.collectAsState()
    val credentials by cloudViewModel.credentials.collectAsState()
    val progress by cloudViewModel.syncProgress.collectAsState()
    val stats by cloudViewModel.storageStats.collectAsState()
    val testResult by cloudViewModel.connectionTestResult.collectAsState()
    val isTesting by cloudViewModel.isTestingConnection.collectAsState()
    val statusMessage by cloudViewModel.statusMessage.collectAsState()
    val pendingScopedCleanup by cloudViewModel.pendingScopedCleanup.collectAsState()
    val availableAlbums by cloudViewModel.availableAlbums.collectAsState()
    val albumRules by cloudViewModel.albumRules.collectAsState()
    val activityLogs by cloudViewModel.activityLogs.collectAsState()

    var serverUrlInput by remember(settings.serverUrl) { mutableStateOf(settings.serverUrl) }
    var remoteDirInput by remember(settings.remoteBaseDir) { mutableStateOf(settings.remoteBaseDir) }
    var usernameInput by remember(credentials.username) { mutableStateOf(credentials.username) }
    var passwordInput by remember(credentials.password) { mutableStateOf(credentials.password) }
    var showPassword by remember { mutableStateOf(false) }
    var allowSelfSigned by remember(settings.allowSelfSignedCerts) { mutableStateOf(settings.allowSelfSignedCerts) }

    var showSelectedAlbumsDialog by remember { mutableStateOf(false) }
    var showAlbumRulesDialog by remember { mutableStateOf(false) }

    val scopedDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        cloudViewModel.resolveScopedCleanup(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(pendingScopedCleanup) {
        val pending = pendingScopedCleanup
        if (pending != null) {
            scopedDeleteLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        }
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            cloudViewModel.clearStatusMessage()
        }
    }

    val exportIndexLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) cloudViewModel.exportPreviewIndexBundle(uri)
    }

    val importIndexLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) cloudViewModel.importPreviewIndexBundle(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // -- 1. Master Enable Toggle ------------------------------------------
        CloudCardGroup(
            items = listOf {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_thin_cloud),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enable Cloud Sync",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Optional offline-first backup & storage optimization. Local gallery works normally when off.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = settings.enabled,
                        onCheckedChange = { cloudViewModel.setCloudEnabled(it) }
                    )
                }
            }
        )

        AnimatedVisibility(visible = settings.enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {

                // -- 2. Live Sync Progress & Storage Overview -----------------
                CloudSectionTitle("Overview & Status")
                CloudCardGroup(
                    items = listOf(
                        {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (progress.isRunning) progress.phase.ifBlank { "Syncing…" }
                                        else progress.phase.ifBlank { "Idle" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (progress.isRunning && progress.speedBytesPerSec > 0L) {
                                        Text(
                                            text = "${CloudSettingsViewModel.formatBytes(progress.speedBytesPerSec)}/s",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                if (progress.isRunning) {
                                    LinearWavyProgressIndicator(
                                        progress = { progress.fraction },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    val etaText = com.inferno.gallery.data.cloud.CloudProgressEstimator.formatEta(progress.estimatedRemainingSec)
                                    val subtitleParts = buildList {
                                        progress.activeAlbum?.let { add(it) }
                                        progress.currentFileName?.let { add(it) }
                                        if (progress.totalCount > 0) add("${progress.completedCount}/${progress.totalCount}")
                                        if (etaText != null) add(etaText)
                                    }
                                    if (subtitleParts.isNotEmpty()) {
                                        Text(
                                            text = subtitleParts.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                progress.lastError?.let { err ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = ShapeMedium,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = err,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { cloudViewModel.triggerManualSync() },
                                        enabled = !progress.isRunning,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Sync Now")
                                    }
                                    if (progress.isRunning) {
                                        OutlinedButton(
                                            onClick = { cloudViewModel.cancelSync() },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Cancel")
                                        }
                                    } else {
                                        FilledTonalButton(
                                            onClick = { cloudViewModel.importRemoteLibrary() },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Rescan Remote")
                                        }
                                    }
                                }
                            }
                        },
                        {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Storage Overview",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                StatRow("Images on remote server", "${stats.remoteTotalOnServerCount}")
                                val windowLabel = if (settings.remoteDownloadTimeframeDays > 0) {
                                    "Within last ${settings.remoteDownloadTimeframeDays}d"
                                } else {
                                    "Within timeframe (All)"
                                }
                                StatRow(
                                    windowLabel,
                                    "${stats.remoteWithinTimeframeCount} items (${stats.remoteWithinTimeframePreviewsCount} previews)"
                                )
                                StatRow("Indexed cloud items", "${stats.totalCloudItems} (${stats.syncedLocalCount} synced, ${stats.remoteOnlyCount} remote, ${stats.pinnedCount} pinned)")
                                StatRow("Local originals", CloudSettingsViewModel.formatBytes(stats.localOriginalsBytes))
                                StatRow("Remote library", CloudSettingsViewModel.formatBytes(stats.remoteLibraryBytes))
                                StatRow("Persistent WebP previews", CloudSettingsViewModel.formatBytes(stats.persistentPreviewsBytes))
                                StatRow("Original LRU cache", CloudSettingsViewModel.formatBytes(stats.originalCacheBytes))
                                StatRow("Device free space", "${CloudSettingsViewModel.formatBytes(stats.deviceFreeBytes)} free")
                                if (stats.reclaimableCount > 0) {
                                    StatRow(
                                        "Safely reclaimable now",
                                        "${CloudSettingsViewModel.formatBytes(stats.reclaimableBytes)} (${stats.reclaimableCount} verified)"
                                    )
                                }
                            }
                        }
                    )
                )

                // -- 3. Cloud Provider & Server Configuration -----------------
                val activeProvider = settings.providerType
                CloudSectionTitle("Cloud Provider & Server")
                CloudCardGroup(
                    items = listOf {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Provider",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                com.inferno.gallery.data.cloud.CloudProviderType.entries.forEach { provider ->
                                    FilterChip(
                                        selected = settings.providerType == provider,
                                        onClick = { cloudViewModel.setProviderType(provider) },
                                        label = { Text(provider.fullLabel) }
                                    )
                                }
                            }
                            Text(
                                text = "Provider-specific options (such as server thumbnails) adapt automatically to the selected backend.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = serverUrlInput,
                                onValueChange = { serverUrlInput = it },
                                label = { Text("${activeProvider.displayName} Server URL") },
                                placeholder = { Text(activeProvider.serverUrlPlaceholder) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    autoCorrectEnabled = false,
                                    capitalization = KeyboardCapitalization.None
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = remoteDirInput,
                                onValueChange = { remoteDirInput = it },
                                label = { Text("Remote base directory") },
                                placeholder = { Text("/Photos") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Ascii,
                                    autoCorrectEnabled = false,
                                    capitalization = KeyboardCapitalization.None
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = usernameInput,
                                    onValueChange = { usernameInput = it },
                                    label = { Text("Username") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Ascii,
                                        autoCorrectEnabled = false,
                                        capitalization = KeyboardCapitalization.None
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = { Text("Password") },
                                    singleLine = true,
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false,
                                        capitalization = KeyboardCapitalization.None
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Show password",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Switch(checked = showPassword, onCheckedChange = { showPassword = it })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Allow self-signed TLS certificates", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Enable for private LAN/Tailscale self-signed cloud servers",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = allowSelfSigned, onCheckedChange = { allowSelfSigned = it })
                            }

                            testResult?.let { res ->
                                Surface(
                                    shape = ShapeMedium,
                                    color = if (res.success) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = res.message + (res.serverBanner?.let { " · $it" } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (res.success) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        cloudViewModel.testConnection(
                                            serverUrlInput, usernameInput, passwordInput, remoteDirInput, allowSelfSigned
                                        )
                                    },
                                    enabled = !isTesting,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isTesting) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text("Test Connection")
                                }
                                Button(
                                    onClick = {
                                        cloudViewModel.saveServerConfig(
                                            serverUrlInput, usernameInput, passwordInput, remoteDirInput, allowSelfSigned
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Save Server")
                                }
                            }
                        }
                    }
                )

                // -- 4. Previews (Local WebP) ---------------------------------
                CloudSectionTitle("Local WebP Previews")
                CloudCardGroup(
                    items = listOf {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Generated on-device (or fetched from the selected cloud provider when supported) and permanently retained even after offloading local originals.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (settings.providerType.supportsServerPreviews) {
                                SwitchSettingRow(
                                    title = settings.providerType.serverPreviewToggleTitle,
                                    subtitle = settings.providerType.serverPreviewToggleSubtitle,
                                    checked = settings.useCopypartyPreviews,
                                    onCheckedChange = { useServer ->
                                        cloudViewModel.updatePreviewSettings(
                                            settings.previewMaxDimensionPx,
                                            settings.previewCompressionMode,
                                            settings.previewTargetSizeKb,
                                            settings.previewFixedQuality,
                                            useCopypartyPreviews = useServer
                                        )
                                    }
                                )
                            }
                            SliderSettingRow(
                                title = "Max preview resolution",
                                valueLabel = "${settings.previewMaxDimensionPx} px",
                                value = settings.previewMaxDimensionPx.toFloat(),
                                valueRange = 720f..2160f,
                                steps = 7,
                                onValueChangeFinished = {
                                    cloudViewModel.updatePreviewSettings(
                                        it.roundToInt(),
                                        settings.previewCompressionMode,
                                        settings.previewTargetSizeKb,
                                        settings.previewFixedQuality
                                    )
                                }
                            )

                            Text("Compression mode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = settings.previewCompressionMode == PreviewCompressionMode.TARGET_SIZE,
                                    onClick = {
                                        cloudViewModel.updatePreviewSettings(
                                            settings.previewMaxDimensionPx,
                                            PreviewCompressionMode.TARGET_SIZE,
                                            settings.previewTargetSizeKb,
                                            settings.previewFixedQuality
                                        )
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                                ) { Text("Target Size") }
                                SegmentedButton(
                                    selected = settings.previewCompressionMode == PreviewCompressionMode.FIXED_QUALITY,
                                    onClick = {
                                        cloudViewModel.updatePreviewSettings(
                                            settings.previewMaxDimensionPx,
                                            PreviewCompressionMode.FIXED_QUALITY,
                                            settings.previewTargetSizeKb,
                                            settings.previewFixedQuality
                                        )
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                                ) { Text("Fixed Quality") }
                            }

                            if (settings.previewCompressionMode == PreviewCompressionMode.TARGET_SIZE) {
                                SliderSettingRow(
                                    title = "Target file size",
                                    valueLabel = "~${settings.previewTargetSizeKb} KB",
                                    value = settings.previewTargetSizeKb.toFloat(),
                                    valueRange = 40f..300f,
                                    steps = 25,
                                    onValueChangeFinished = {
                                        cloudViewModel.updatePreviewSettings(
                                            settings.previewMaxDimensionPx,
                                            settings.previewCompressionMode,
                                            it.roundToInt(),
                                            settings.previewFixedQuality
                                        )
                                    }
                                )
                            } else {
                                SliderSettingRow(
                                    title = "WebP quality",
                                    valueLabel = "${settings.previewFixedQuality}%",
                                    value = settings.previewFixedQuality.toFloat(),
                                    valueRange = 40f..95f,
                                    steps = 10,
                                    onValueChangeFinished = {
                                        cloudViewModel.updatePreviewSettings(
                                            settings.previewMaxDimensionPx,
                                            settings.previewCompressionMode,
                                            settings.previewTargetSizeKb,
                                            it.roundToInt()
                                        )
                                    }
                                )
                            }

                            FilledTonalButton(
                                onClick = { cloudViewModel.regeneratePreviews() },
                                enabled = !progress.isRunning,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Regenerate Local Previews")
                            }
                        }
                    }
                )

                // -- 5. Storage Optimization ----------------------------------
                CloudSectionTitle("Storage Optimization")
                CloudCardGroup(
                    items = listOf {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SwitchSettingRow(
                                title = "Automatic space optimization",
                                subtitle = "Only removes local originals after live remote integrity verification & valid preview check. Never deletes remote files.",
                                checked = settings.autoOptimizeStorage,
                                onCheckedChange = {
                                    cloudViewModel.updateStorageOptimization(
                                        it, settings.retentionDays, settings.minFreeStorageGb,
                                        settings.photoOffloadPolicy, settings.videoOffloadPolicy
                                    )
                                }
                            )

                            SliderSettingRow(
                                title = "Keep local originals for",
                                valueLabel = "${settings.retentionDays} days",
                                value = settings.retentionDays.toFloat(),
                                valueRange = 0f..365f,
                                steps = 0,
                                onValueChangeFinished = {
                                    cloudViewModel.updateStorageOptimization(
                                        settings.autoOptimizeStorage, it.roundToInt(), settings.minFreeStorageGb,
                                        settings.photoOffloadPolicy, settings.videoOffloadPolicy
                                    )
                                }
                            )

                            SliderSettingRow(
                                title = "Minimum free storage target",
                                valueLabel = "${settings.minFreeStorageGb} GB",
                                value = settings.minFreeStorageGb.toFloat(),
                                valueRange = 1f..64f,
                                steps = 0,
                                onValueChangeFinished = {
                                    cloudViewModel.updateStorageOptimization(
                                        settings.autoOptimizeStorage, settings.retentionDays, it.roundToInt(),
                                        settings.photoOffloadPolicy, settings.videoOffloadPolicy
                                    )
                                }
                            )

                            SwitchSettingRow(
                                title = "Auto-offload verified photos",
                                subtitle = "Allow removing local photo originals once synced & past retention",
                                checked = settings.photoOffloadPolicy == MediaOffloadPolicy.AUTO_OFFLOAD,
                                onCheckedChange = { allow ->
                                    cloudViewModel.updateStorageOptimization(
                                        settings.autoOptimizeStorage, settings.retentionDays, settings.minFreeStorageGb,
                                        if (allow) MediaOffloadPolicy.AUTO_OFFLOAD else MediaOffloadPolicy.KEEP_LOCAL,
                                        settings.videoOffloadPolicy
                                    )
                                }
                            )

                            SwitchSettingRow(
                                title = "Auto-offload verified videos",
                                subtitle = "Allow removing local video originals once synced & past retention",
                                checked = settings.videoOffloadPolicy == MediaOffloadPolicy.AUTO_OFFLOAD,
                                onCheckedChange = { allow ->
                                    cloudViewModel.updateStorageOptimization(
                                        settings.autoOptimizeStorage, settings.retentionDays, settings.minFreeStorageGb,
                                        settings.photoOffloadPolicy,
                                        if (allow) MediaOffloadPolicy.AUTO_OFFLOAD else MediaOffloadPolicy.KEEP_LOCAL
                                    )
                                }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showAlbumRulesDialog = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Per-Album Rules")
                                }
                                Button(
                                    onClick = { cloudViewModel.runManualSpaceCleanup() },
                                    enabled = !progress.isRunning,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Free Up Space")
                                }
                            }
                        }
                    }
                )

                // -- 6. Original Cache ----------------------------------------
                CloudSectionTitle("Original Cache & Playback")
                CloudCardGroup(
                    items = listOf {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SliderSettingRow(
                                title = "Max original LRU cache",
                                valueLabel = if (settings.maxOriginalCacheMb >= 1024) {
                                    "%.1f GB".format(settings.maxOriginalCacheMb / 1024.0)
                                } else "${settings.maxOriginalCacheMb} MB",
                                value = settings.maxOriginalCacheMb.toFloat(),
                                valueRange = 256f..8192f,
                                steps = 0,
                                onValueChangeFinished = {
                                    cloudViewModel.updateCacheSettings(
                                        it.roundToInt(), settings.originalDownloadPolicy, settings.streamVideosDirectly
                                    )
                                }
                            )

                            Text("Auto-download originals when viewing", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                val policies = listOf(
                                    OriginalDownloadPolicy.ALWAYS to "Always",
                                    OriginalDownloadPolicy.WIFI_ONLY to "Wi-Fi",
                                    OriginalDownloadPolicy.MANUAL to "Manual"
                                )
                                policies.forEachIndexed { idx, (policy, label) ->
                                    SegmentedButton(
                                        selected = settings.originalDownloadPolicy == policy,
                                        onClick = {
                                            cloudViewModel.updateCacheSettings(
                                                settings.maxOriginalCacheMb, policy, settings.streamVideosDirectly
                                            )
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(idx, policies.size)
                                    ) { Text(label) }
                                }
                            }

                            SwitchSettingRow(
                                title = "Stream remote videos directly",
                                subtitle = "Stream over authenticated HTTPS without waiting for full download",
                                checked = settings.streamVideosDirectly,
                                onCheckedChange = {
                                    cloudViewModel.updateCacheSettings(
                                        settings.maxOriginalCacheMb, settings.originalDownloadPolicy, it
                                    )
                                }
                            )

                            OutlinedButton(
                                onClick = { cloudViewModel.clearOriginalCache() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Clear Original Cache (${CloudSettingsViewModel.formatBytes(stats.originalCacheBytes)})")
                            }
                        }
                    }
                )

                // -- 7. Synchronization ---------------------------------------
                CloudSectionTitle("Synchronization")
                CloudCardGroup(
                    items = listOf {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SwitchSettingRow(
                                title = "Automatic background sync",
                                subtitle = "Upload new uncompressed originals automatically",
                                checked = settings.autoSyncEnabled,
                                onCheckedChange = {
                                    cloudViewModel.updateSyncSettings(
                                        it, settings.wifiOnly, settings.requireCharging,
                                        settings.minBatteryPercent, settings.transferConcurrency,
                                        settings.autoRetryEnabled, settings.showStatusBadges
                                    )
                                }
                            )
                            SwitchSettingRow(
                                title = "Wi-Fi only transfers",
                                subtitle = "Avoid metered mobile data for background uploads",
                                checked = settings.wifiOnly,
                                onCheckedChange = {
                                    cloudViewModel.updateSyncSettings(
                                        settings.autoSyncEnabled, it, settings.requireCharging,
                                        settings.minBatteryPercent, settings.transferConcurrency,
                                        settings.autoRetryEnabled, settings.showStatusBadges
                                    )
                                }
                            )
                            SwitchSettingRow(
                                title = "Sync & heavy work on charger only",
                                subtitle = "Defer background uploads, local WebP preview generation, verification & storage cleanup until plugged in to save battery and CPU",
                                checked = settings.syncHeavyWorkOnChargerOnly,
                                onCheckedChange = { cloudViewModel.setSyncHeavyWorkOnChargerOnly(it) }
                            )
                            SwitchSettingRow(
                                title = "Require charging (strict)",
                                subtitle = "Block all automatic background sync unless plugged in",
                                checked = settings.requireCharging,
                                onCheckedChange = {
                                    cloudViewModel.updateSyncSettings(
                                        settings.autoSyncEnabled, settings.wifiOnly, it,
                                        settings.minBatteryPercent, settings.transferConcurrency,
                                        settings.autoRetryEnabled, settings.showStatusBadges
                                    )
                                }
                            )
                            SliderSettingRow(
                                title = "Minimum battery level",
                                valueLabel = "${settings.minBatteryPercent}%",
                                value = settings.minBatteryPercent.toFloat(),
                                valueRange = 10f..60f,
                                steps = 9,
                                onValueChangeFinished = {
                                    cloudViewModel.updateSyncSettings(
                                        settings.autoSyncEnabled, settings.wifiOnly, settings.requireCharging,
                                        it.roundToInt(), settings.transferConcurrency,
                                        settings.autoRetryEnabled, settings.showStatusBadges
                                    )
                                }
                            )
                            SliderSettingRow(
                                title = "Parallel transfer concurrency",
                                valueLabel = "${settings.transferConcurrency} files",
                                value = settings.transferConcurrency.toFloat(),
                                valueRange = 1f..4f,
                                steps = 2,
                                onValueChangeFinished = {
                                    cloudViewModel.updateSyncSettings(
                                        settings.autoSyncEnabled, settings.wifiOnly, settings.requireCharging,
                                        settings.minBatteryPercent, it.roundToInt(),
                                        settings.autoRetryEnabled, settings.showStatusBadges
                                    )
                                }
                            )
                            SwitchSettingRow(
                                title = "Automatic retries on failure",
                                subtitle = "Resume interrupted transfers with exponential backoff",
                                checked = settings.autoRetryEnabled,
                                onCheckedChange = {
                                    cloudViewModel.updateSyncSettings(
                                        settings.autoSyncEnabled, settings.wifiOnly, settings.requireCharging,
                                        settings.minBatteryPercent, settings.transferConcurrency,
                                        it, settings.showStatusBadges
                                    )
                                }
                            )
                            SwitchSettingRow(
                                title = "Show subtle gallery status badges",
                                subtitle = "Display synced, remote, cached, and pinned indicators",
                                checked = settings.showStatusBadges,
                                onCheckedChange = {
                                    cloudViewModel.updateSyncSettings(
                                        settings.autoSyncEnabled, settings.wifiOnly, settings.requireCharging,
                                        settings.minBatteryPercent, settings.transferConcurrency,
                                        settings.autoRetryEnabled, it
                                    )
                                }
                            )
                            SwitchSettingRow(
                                title = "Show live sync banner in Fotos gallery",
                                subtitle = "Display current file, progress bar, speed & estimated time left at the top of the gallery",
                                checked = settings.showGallerySyncBanner,
                                onCheckedChange = { cloudViewModel.setShowGallerySyncBanner(it) }
                            )

                            val tfTitle = if (settings.remoteDownloadTimeframeDays > 0) {
                                "Full-quality download window (last ${settings.remoteDownloadTimeframeDays}d · ${stats.remoteWithinTimeframeCount} items)"
                            } else {
                                "Full-quality download window (All · ${stats.remoteWithinTimeframeCount} items)"
                            }
                            Text(
                                text = tfTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Previews are available for all remote photos in synced folders (loaded newest-first & on scroll). Full-resolution originals are downloaded for photos inside this window.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                val timeframes = listOf(7 to "7d", 30 to "30d", 90 to "90d", 365 to "1y", 0 to "All")
                                timeframes.forEachIndexed { idx, (days, label) ->
                                    SegmentedButton(
                                        selected = settings.remoteDownloadTimeframeDays == days,
                                        onClick = {
                                            cloudViewModel.setRemoteDownloadTimeframeDays(days)
                                            if (days > 0) cloudViewModel.setInitialSyncRecentDays(days)
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(idx, timeframes.size)
                                    ) { Text(label) }
                                }
                            }
                            SwitchSettingRow(
                                title = "Download full originals for window",
                                subtitle = "Automatically cache full-resolution originals for photos inside the selected timeframe (up to 75% of your LRU cache cap)",
                                checked = settings.downloadOriginalsForTimeframe,
                                onCheckedChange = { cloudViewModel.setDownloadOriginalsForTimeframe(it) }
                            )

                            OutlinedButton(
                                onClick = {
                                    cloudViewModel.refreshDeviceAlbums()
                                    showAlbumRulesDialog = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val enabledRulesCount = albumRules.count { it.syncEnabled }
                                val countLabel = when {
                                    enabledRulesCount > 0 -> "$enabledRulesCount enabled"
                                    settings.selectedAlbums.isNotEmpty() -> "${settings.selectedAlbums.size} selected"
                                    else -> "All albums"
                                }
                                Text("Manage Synced Albums & Remote Folders ($countLabel)")
                            }
                        }
                    }
                )

                // -- 8. Desktop Preview & Index Export / Import ---------------
                CloudSectionTitle("Preview Library & Index Portability")
                CloudCardGroup(
                    items = listOf {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Export or import a ZIP bundle containing index.json and persistent WebP previews for desktop-assisted initial processing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { exportIndexLauncher.launch("photon_cloud_index.zip") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Export Bundle")
                                }
                                FilledTonalButton(
                                    onClick = { importIndexLauncher.launch(arrayOf("application/zip", "*/*")) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Import Bundle")
                                }
                            }
                        }
                    }
                )

                // -- 9. Recent Sync Activity & Logs ---------------------------
                CloudActivityLogsSection(
                    activityLogs = activityLogs,
                    onClearLogs = { cloudViewModel.clearActivityLogs() }
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }

    // -- Selected Albums Picker Dialog ----------------------------------------
    if (showSelectedAlbumsDialog) {
        CloudSelectedAlbumsDialog(
            availableAlbums = availableAlbums,
            selectedAlbums = settings.selectedAlbums,
            onSave = { selection ->
                cloudViewModel.setSelectedAlbums(selection)
                showSelectedAlbumsDialog = false
            },
            onDismiss = { showSelectedAlbumsDialog = false }
        )
    }

    // -- Per-Album Backup, Remote Folders & Offline Pinning Dialog -----------
    if (showAlbumRulesDialog) {
        CloudAlbumRulesDialog(
            availableAlbums = availableAlbums,
            albumRules = albumRules,
            settings = settings,
            onUpsertRule = { cloudViewModel.upsertAlbumRule(it) },
            onDoneAndSync = {
                showAlbumRulesDialog = false
                cloudViewModel.triggerManualSync()
            },
            onDismiss = { showAlbumRulesDialog = false }
        )
    }
}
