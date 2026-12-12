package com.inferno.gallery.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkInfo
import com.inferno.gallery.BuildConfig
import com.inferno.gallery.R
import com.inferno.gallery.data.AppLockAuthManager
import com.inferno.gallery.data.ai.AiIndexingFeature
import com.inferno.gallery.ui.components.AboutScreenContent
import com.inferno.gallery.ui.components.AppLockDialogMode
import com.inferno.gallery.ui.components.FourQuadrantColorSwatch
import com.inferno.gallery.ui.components.LanguageSelectionDialog
import com.inferno.gallery.ui.components.PhotonBackButton
import com.inferno.gallery.ui.components.PhotonCustomColorSection
import com.inferno.gallery.ui.components.UpdateLogContent
import com.inferno.gallery.ui.components.getCurrentAppLanguageTag
import com.inferno.gallery.ui.components.setAppLanguage
import com.inferno.gallery.ui.settings.AiEngineOverflowModalSheet
import com.inferno.gallery.ui.settings.AiEngineSheetSpec
import com.inferno.gallery.ui.settings.AiEngineSheetType
import com.inferno.gallery.ui.settings.AiPrivacyModalSheet
import com.inferno.gallery.ui.settings.CustomizeToolbarsScreen
import com.inferno.gallery.ui.settings.DockSettingsSection
import com.inferno.gallery.ui.settings.ExcludedFoldersSettingsSection
import com.inferno.gallery.ui.settings.GeneralSettingsSection
import com.inferno.gallery.ui.settings.LookAndFeelSettingsSection
import com.inferno.gallery.ui.settings.MediaViewerSettingsSection
import com.inferno.gallery.ui.settings.ModelLinkItem
import com.inferno.gallery.ui.settings.PrivacySecuritySettingsSection
import com.inferno.gallery.ui.settings.SmartSearchOcrSettingsSection
import com.inferno.gallery.ui.settings.TimelineAlbumsSettingsSection
import com.inferno.gallery.ui.theme.ShapeEdgeTop
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ThemePalettes
import com.inferno.gallery.ui.utils.ResponsiveLayoutHelper
import com.inferno.gallery.ui.utils.UltraHdrHelper
import com.inferno.gallery.ui.utils.isWideScreen
import com.inferno.gallery.ui.utils.rememberScreenWidthDp
import com.inferno.gallery.update.UpdateState
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    contentPadding: PaddingValues = PaddingValues(0.dp),
    viewModel: SettingsViewModel = viewModel(),
    galleryViewModel: GalleryViewModel = viewModel(),
    onBackClick: () -> Unit = {},
    activeSection: String? = null,
    onActiveSectionChange: (String?) -> Unit = {},
    onNavigateToVault: () -> Unit = {}
) {
    val themeMode by viewModel.themeMode.collectAsState()
    val useMaterialYou by viewModel.useMaterialYou.collectAsState()
    val colorPresetName by viewModel.colorPresetName.collectAsState()
    val appSeedColor by viewModel.appSeedColor.collectAsState()
    val useAmoledBlack by viewModel.useAmoledBlack.collectAsState()
    val showAlbumSize by viewModel.showAlbumSize.collectAsState()
    val showHiddenAlbums by viewModel.showHiddenAlbums.collectAsState()
    val showEmptyAlbums by viewModel.showEmptyAlbums.collectAsState()
    val showMemories by viewModel.showMemories.collectAsState()
    val memoriesDismissed by viewModel.memoriesDismissed.collectAsState()
    val memoriesCarouselStyle by viewModel.memoriesCarouselStyle.collectAsState()
    val pinnedAlbumsStyle by viewModel.pinnedAlbumsStyle.collectAsState()
    val isSystemDark = isSystemInDarkTheme()
    val dockStyle by viewModel.dockStyle.collectAsState()
    val dockPosition by viewModel.dockPosition.collectAsState()
    val wideScreen = isWideScreen()
    val isExpandedTablet = rememberScreenWidthDp() >= 840
    val showVideosInDock by viewModel.showVideosInDock.collectAsState()
    val pillLabelMode by viewModel.pillLabelMode.collectAsState()
    val defaultStartupTab by viewModel.defaultStartupTab.collectAsState()
    val timelineLayoutMode by viewModel.timelineLayoutMode.collectAsState()
    val photoStacksEnabled by viewModel.photoStacksEnabled.collectAsState()
    val restorableStackCount by galleryViewModel.restorableStackCount.collectAsState()
    val gridCellsCount by galleryViewModel.gridCellsCount.collectAsState()
    val thumbnailCornerRadius by viewModel.thumbnailCornerRadius.collectAsState()
    val ocrProgressState by viewModel.ocrProgress.collectAsState()
    val ocrIndexingEnabled by viewModel.ocrIndexingEnabled.collectAsState()
    val ocrModelDownloaded by viewModel.ocrModelDownloaded.collectAsState()
    val ocrModelDownloadWorkInfo by viewModel.ocrModelDownloadWorkInfo.collectAsState(initial = null)
    val clipProgressState by viewModel.clipProgress.collectAsState()
    val modelDownloadWorkInfo by viewModel.modelDownloadWorkInfo.collectAsState(initial = null)
    val totalImagesCount by viewModel.totalImagesCount.collectAsState()
    val totalOcrImagesCount by viewModel.totalOcrImagesCount.collectAsState()
    val totalFaceImagesCount by viewModel.totalFaceImagesCount.collectAsState()
    val totalSmartSearchImagesCount by viewModel.totalSmartSearchImagesCount.collectAsState()
    val aiIndexingConfig by viewModel.aiIndexingConfig.collectAsState()
    val galleryExcludedFolders by viewModel.galleryExcludedFolders.collectAsState()
    val excludedByPath by galleryViewModel.excludedBucketNamesByPath.collectAsState()
    val effectiveGalleryExcluded = remember(galleryExcludedFolders, excludedByPath) {
        galleryExcludedFolders + excludedByPath
    }
    val imageBucketCounts by viewModel.imageBucketCounts.collectAsState()
    val excludedAiDataSummary by viewModel.excludedAiDataSummary.collectAsState()
    val unindexedOcrImagesCount by viewModel.unindexedOcrImagesCount.collectAsState()
    val stripMetadataOnShare by viewModel.stripMetadataOnShare.collectAsState()
    val exifStripAction by viewModel.exifStripAction.collectAsState()
    var showExifStripActionDialog by remember { mutableStateOf(false) }
    val maxBrightnessEnabled by viewModel.maxBrightnessEnabled.collectAsState()
    val hdrDisplayEnabled by viewModel.hdrDisplayEnabled.collectAsState()
    val useSystemFont by viewModel.useSystemFont.collectAsState()
    val fontScale by viewModel.fontScale.collectAsState()
    val secureRecentsEnabled by viewModel.secureRecentsEnabled.collectAsState()
    val appLockEnabled by viewModel.appLockEnabled.collectAsState()
    val appLockBiometricEnabled by viewModel.appLockBiometricEnabled.collectAsState()
    val appLockTimeoutSeconds by viewModel.appLockTimeoutSeconds.collectAsState()
    val appLockAuthManager = remember { AppLockAuthManager() }
    var activeAppLockDialogMode by remember { mutableStateOf<AppLockDialogMode?>(null) }
    var showAppLockTimeoutDialog by remember { mutableStateOf(false) }
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsState()
    val hapticsStrength by viewModel.hapticsStrength.collectAsState()
    val viewerBlurEffect by viewModel.viewerBlurEffect.collectAsState()
    val viewerZoomMinimapEnabled by viewModel.viewerZoomMinimapEnabled.collectAsState()
    val viewerTextSelectionEnabled by viewModel.viewerTextSelectionEnabled.collectAsState()
    val confirmDelete by viewModel.confirmDeleteEnabled.collectAsState()
    val autoCleanTrash by viewModel.autoCleanTrashEnabled.collectAsState()
    val autoCleanDays by viewModel.autoCleanTrashDays.collectAsState()
    val autoplayWithSound by viewModel.autoplayWithSoundEnabled.collectAsState()
    val autoCheckUpdates by viewModel.autoCheckUpdates.collectAsState()
    val updateState by viewModel.updateState.collectAsState()

    val smartSearchModelDownloaded by viewModel.smartSearchModelDownloaded.collectAsState()
    val unindexedSmartSearchCount by viewModel.unindexedSmartSearchCount.collectAsState()
    val smartSearchAutoIndex by viewModel.smartSearchAutoIndex.collectAsState()

    val faceRecognitionEnabled by viewModel.faceRecognitionEnabled.collectAsState()
    val faceModelDownloaded by viewModel.faceModelDownloaded.collectAsState()
    val unindexedFacesCount by viewModel.unindexedFacesCount.collectAsState()
    val faceProgressState by viewModel.faceProgress.collectAsState()
    val faceIndexWorkInfo by viewModel.faceIndexWorkInfo.collectAsState(initial = null)
    val faceModelDownloadWorkInfo by viewModel.faceModelDownloadWorkInfo.collectAsState(initial = null)
    val faceAutoIndex by viewModel.faceAutoIndex.collectAsState()
    val faceScanVideosEnabled by viewModel.faceScanVideosEnabled.collectAsState()

    val context = LocalContext.current
    val resources = LocalResources.current
    val settingsCoroutineScope = rememberCoroutineScope()
    val exportSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            settingsCoroutineScope.launch {
                try {
                    val json = viewModel.exportSettingsJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: throw IllegalStateException(resources.getString(R.string.toast_backup_open_failed))
                    }
                    Toast.makeText(context, resources.getString(R.string.toast_backup_success), Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, e.message ?: resources.getString(R.string.toast_backup_failed), Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val importSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            settingsCoroutineScope.launch {
                try {
                    val json = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                            ?: throw IllegalStateException(resources.getString(R.string.toast_restore_read_failed))
                    }
                    val restoredCount = viewModel.importSettingsJson(json)
                    Toast.makeText(context, resources.getString(R.string.toast_restore_success, restoredCount), Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, e.message ?: resources.getString(R.string.toast_restore_failed), Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val isHdrSupported = remember(context) { UltraHdrHelper.isHdrSupported(context) }
    val uriHandler = LocalUriHandler.current
    val haptic = LocalHapticFeedback.current

    var showClearIndexConfirm by remember { mutableStateOf(false) }
    var showDeleteModelConfirm by remember { mutableStateOf(false) }
    var showClearFacesConfirm by remember { mutableStateOf(false) }
    var showRescanFacesConfirm by remember { mutableStateOf(false) }
    var showDeleteFaceModelConfirm by remember { mutableStateOf(false) }
    var showDeleteOcrModelConfirm by remember { mutableStateOf(false) }
    var showRebuildOcrConfirm by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var currentLanguageTag by remember { mutableStateOf(getCurrentAppLanguageTag(context)) }
    var showCustomColorSheet by remember { mutableStateOf(false) }
    var showCuratedPalettesCard by remember { mutableStateOf(false) }
    var showAiPrivacySheet by remember { mutableStateOf(false) }
    var activeAiEngineSheet by remember { mutableStateOf<AiEngineSheetType?>(null) }

    if (showLanguageDialog) {
        LanguageSelectionDialog(
            currentLanguageTag = currentLanguageTag,
            onSelectLanguage = { tag ->
                setAppLanguage(context, tag)
                currentLanguageTag = tag
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    val isCurrentlyDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    if (showCustomColorSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCustomColorSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = ShapeEdgeTop,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.setting_custom_color_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.setting_custom_color_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { showCustomColorSheet = false },
                        shape = CircleShape
                    ) {
                        Text(
                            text = stringResource(R.string.action_done),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                PhotonCustomColorSection(
                    currentColor = if (colorPresetName == "custom" && appSeedColor != -1) appSeedColor else 0xFF4285F4.toInt(),
                    enabled = true,
                    onColorChanged = { newColor ->
                        viewModel.setUseMaterialYou(false)
                        viewModel.setAppSeedColor(newColor)
                        viewModel.setColorPresetName("custom")
                    }
                )
            }
        }
    }

    if (showCuratedPalettesCard) {
        Dialog(
            onDismissRequest = { showCuratedPalettesCard = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(0.94f),
                shape = ShapeExtraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = stringResource(R.string.setting_color_palette),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.setting_color_palette_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = { showCuratedPalettesCard = false }
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                contentDescription = stringResource(R.string.action_close),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val allPalettes = remember { ThemePalettes.allPalettes }
                    val chunkedPalettes = remember(allPalettes) { allPalettes.chunked(4) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        chunkedPalettes.forEach { rowPalettes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                rowPalettes.forEach { palette ->
                                    val isSelected = !useMaterialYou && colorPresetName != "dynamic" && (colorPresetName == palette.id)
                                    FourQuadrantColorSwatch(
                                        palette = palette,
                                        isSelected = isSelected,
                                        onClick = {
                                            viewModel.setUseMaterialYou(false)
                                            viewModel.setColorPresetName(palette.id)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowPalettes.size < 4) {
                                    repeat(4 - rowPalettes.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = { showCuratedPalettesCard = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape
                    ) {
                        Text(
                            text = stringResource(R.string.action_close),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }

    if (showClearFacesConfirm) {
        AlertDialog(
            onDismissRequest = { showClearFacesConfirm = false },
            title = { Text(stringResource(R.string.dialog_clear_face_title), style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.dialog_clear_face_msg), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearFacesConfirm = false
                        viewModel.clearFaceIndex()
                    }
                ) {
                    Text(stringResource(R.string.dialog_clear_all_faces_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearFacesConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showClearIndexConfirm) {
        AlertDialog(
            onDismissRequest = { showClearIndexConfirm = false },
            title = { Text(stringResource(R.string.dialog_clear_smart_search_title)) },
            text = { Text(stringResource(R.string.dialog_clear_smart_search_msg)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearIndexConfirm = false
                        viewModel.clearSmartSearchEmbeddings()
                    }
                ) {
                    Text(stringResource(R.string.btn_clear_index), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearIndexConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showDeleteModelConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteModelConfirm = false },
            title = { Text(stringResource(R.string.dialog_delete_ai_models_title), style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.dialog_delete_ai_models_msg), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteModelConfirm = false
                        viewModel.deleteSmartSearchModel()
                    }
                ) {
                    Text(stringResource(R.string.dialog_delete_files_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteModelConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showRescanFacesConfirm) {
        AlertDialog(
            onDismissRequest = { showRescanFacesConfirm = false },
            title = { Text(stringResource(R.string.dialog_rescan_faces_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = stringResource(R.string.dialog_rescan_faces_msg),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRescanFacesConfirm = false
                        viewModel.startFaceIndexing(forceRescan = true)
                    }
                ) {
                    Text(stringResource(R.string.dialog_rescan_all_confirm), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRescanFacesConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showDeleteFaceModelConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteFaceModelConfirm = false },
            title = { Text(stringResource(R.string.dialog_delete_face_model_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = stringResource(R.string.dialog_delete_face_model_msg),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteFaceModelConfirm = false
                        viewModel.deleteFaceModel()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteFaceModelConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showDeleteOcrModelConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteOcrModelConfirm = false },
            title = { Text(stringResource(R.string.dialog_delete_ocr_model_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = stringResource(R.string.dialog_delete_ocr_model_msg),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteOcrModelConfirm = false
                        viewModel.deleteOcrModel()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteOcrModelConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showRebuildOcrConfirm) {
        AlertDialog(
            onDismissRequest = { showRebuildOcrConfirm = false },
            title = { Text(stringResource(R.string.dialog_rebuild_text_index_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = stringResource(R.string.dialog_rebuild_text_index_msg),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRebuildOcrConfirm = false
                        viewModel.rebuildOcrIndex()
                    }
                ) {
                    Text(stringResource(R.string.btn_rebuild_index), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRebuildOcrConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showLicensesDialog) {
        OpenSourceLicensesDialog(onDismiss = { showLicensesDialog = false })
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(stringResource(R.string.dialog_privacy_notice_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = stringResource(R.string.privacy_dialog_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text(stringResource(R.string.dialog_understood))
                }
            }
        )
    }

    if (showAiPrivacySheet) {
        val totalDownloadedMb = (if (ocrModelDownloaded) 20.4 else 0.0) +
            (if (faceModelDownloaded) 13.2 else 0.0) +
            (if (smartSearchModelDownloaded) 386.0 else 0.0)
        val storageSummaryText = if (totalDownloadedMb <= 0.0) {
            "0 MB"
        } else if (totalDownloadedMb % 1.0 == 0.0) {
            "${totalDownloadedMb.toInt()} MB"
        } else {
            String.format(Locale.US, "%.1f MB", totalDownloadedMb)
        }
        AiPrivacyModalSheet(
            storageSummaryText = storageSummaryText,
            onDismiss = { showAiPrivacySheet = false }
        )
    }

    activeAiEngineSheet?.let { sheetType ->
        val isOcrRunningNow = ocrProgressState.isIndexing
        val isFaceRunningNow = faceIndexWorkInfo?.state == WorkInfo.State.RUNNING || faceProgressState.isIndexing
        val isSmartRunningNow = clipProgressState.isIndexing
        val sheetSpec = when (sheetType) {
            AiEngineSheetType.TEXT -> AiEngineSheetSpec(
                title = stringResource(R.string.ai_engine_text_title),
                modelName = stringResource(R.string.ai_mlkit_title),
                isBusy = isOcrRunningNow,
                primaryActionLabel = stringResource(R.string.ai_sheet_rebuild_text),
                onPrimaryAction = { showRebuildOcrConfirm = true },
                secondaryActionLabel = null,
                onSecondaryAction = null,
                deleteActionLabel = stringResource(R.string.ai_sheet_delete_model_size, "20.4 MB"),
                onDeleteAction = { showDeleteOcrModelConfirm = true },
                specs = listOf(
                    stringResource(R.string.ai_spec_models) to "PP-OCRv5 Mobile (det + rec)",
                    stringResource(R.string.ai_spec_size) to "20.4 MB",
                    stringResource(R.string.ai_spec_license) to "Apache-2.0"
                ),
                links = listOf(
                    ModelLinkItem("PP-OCRv5 Rec (HF)", "https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_rec_onnx"),
                    ModelLinkItem("PP-OCRv5 Det (HF)", "https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx")
                )
            )

            AiEngineSheetType.FACES -> AiEngineSheetSpec(
                title = stringResource(R.string.ai_engine_faces_title),
                modelName = "YuNet + MobileFaceNet w600k",
                isBusy = isFaceRunningNow,
                primaryActionLabel = stringResource(R.string.setting_rescan_faces),
                onPrimaryAction = { showRescanFacesConfirm = true },
                secondaryActionLabel = stringResource(R.string.ai_sheet_rescan_faces),
                onSecondaryAction = { showClearFacesConfirm = true },
                deleteActionLabel = stringResource(R.string.ai_sheet_delete_models_size, "13.2 MB"),
                onDeleteAction = { showDeleteFaceModelConfirm = true },
                specs = listOf(
                    stringResource(R.string.ai_spec_detector) to "OpenCV Zoo YuNet",
                    stringResource(R.string.ai_spec_embedder) to "MobileFaceNet w600k",
                    stringResource(R.string.ai_spec_size) to "13.2 MB",
                    stringResource(R.string.ai_spec_license) to "MIT (OpenCV Zoo / InsightFace)"
                ),
                links = listOf(
                    ModelLinkItem("InsightFace ONNX (HF)", "https://huggingface.co/deepghs/insightface"),
                    ModelLinkItem("Model bundle (GitHub)", "https://github.com/Bn5prS/Photon_Gallery/releases/tag/models-v1")
                )
            )

            AiEngineSheetType.VISUAL -> AiEngineSheetSpec(
                title = stringResource(R.string.ai_engine_visual_title),
                modelName = "MobileCLIP2-S2 (FastViT-MCi2)",
                isBusy = isSmartRunningNow,
                primaryActionLabel = stringResource(R.string.ai_sheet_clear_visual),
                onPrimaryAction = { showClearIndexConfirm = true },
                secondaryActionLabel = null,
                onSecondaryAction = null,
                deleteActionLabel = stringResource(R.string.ai_sheet_delete_model_size, "386 MB"),
                onDeleteAction = { showDeleteModelConfirm = true },
                specs = listOf(
                    stringResource(R.string.ai_spec_architecture) to "MobileCLIP2-S2 (FastViT-MCi2)",
                    stringResource(R.string.ai_spec_size) to "386 MB",
                    stringResource(R.string.ai_spec_license) to "MIT (Apple / RuteNL)"
                ),
                links = listOf(
                    ModelLinkItem("MobileCLIP2 ONNX (HF)", "https://huggingface.co/RuteNL/MobileCLIP2-S2-OpenCLIP-ONNX"),
                    ModelLinkItem("Model Card (Apple)", "https://huggingface.co/apple/MobileCLIP2-S2")
                )
            )
        }
        AiEngineOverflowModalSheet(
            spec = sheetSpec,
            onDismiss = { activeAiEngineSheet = null }
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val allowInteractions = if (activeSection == null) {
        lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    } else {
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(allowInteractions) {
                if (!allowInteractions) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            },
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .padding(contentPadding)
                .fillMaxSize()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PhotonBackButton(onClick = onBackClick)
                    val settingsHeaderTitle = when (activeSection) {
                        "Look & Feel" -> stringResource(R.string.category_theme_display)
                        "Timeline & Albums" -> stringResource(R.string.category_timeline_albums)
                        "Navigation & Toolbars" -> stringResource(R.string.category_nav_toolbars)
                        "Media Viewer" -> stringResource(R.string.category_media_viewer)
                        "Customize Toolbars" -> stringResource(R.string.customize_toolbars_title)
                        "General" -> stringResource(R.string.category_general)
                        "Smart Search & OCR" -> stringResource(R.string.smart_search)
                        "AI Indexing Folders" -> stringResource(R.string.setting_folders_to_index)
                        "Excluded Folders" -> stringResource(R.string.setting_excluded_folders_category)
                        "Privacy & Security" -> stringResource(R.string.category_security_privacy)
                        "About" -> stringResource(R.string.category_about)
                        "Update Log" -> stringResource(R.string.setting_update_log)
                        null -> stringResource(R.string.settings_title)
                        else -> activeSection
                    }
                    Text(
                        settingsHeaderTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .weight(1f)
                    )
                    if (activeSection == "Smart Search & OCR") {
                        Surface(
                            shape = ShapeFull,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            onClick = { showAiPrivacySheet = true },
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_shield_lock),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.ai_on_device_pill),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    } else if (activeSection == "AI Indexing Folders") {
                        val allFoldersForHeader by galleryViewModel.allBucketNames.collectAsState()
                        val nonHiddenFolders = remember(
                            allFoldersForHeader,
                            imageBucketCounts,
                            aiIndexingConfig.respectGalleryExcluded,
                            galleryExcludedFolders
                        ) {
                            (allFoldersForHeader + imageBucketCounts.keys)
                                .map { it.trim() }
                                .filter { it.isNotEmpty() && it != "Trash" }
                                .distinct()
                                .filter { !(aiIndexingConfig.respectGalleryExcluded && it in galleryExcludedFolders) }
                        }
                        val allFoldersActive = nonHiddenFolders.isNotEmpty() && nonHiddenFolders.all { folder ->
                            AiIndexingFeature.entries.any { feature ->
                                aiIndexingConfig.isBucketEligible(feature, folder, galleryExcludedFolders)
                            }
                        }
                        Surface(
                            shape = ShapeFull,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            onClick = { viewModel.setAllAiFoldersSelection(!allFoldersActive) },
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (allFoldersActive) R.string.ai_folders_skip_all_short
                                    else R.string.ai_folders_scan_all_short
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            val topLevelSections = remember {
                setOf(
                    "General", "Look & Feel", "Timeline & Albums", "Media Viewer",
                    "Navigation & Toolbars", "Smart Search & OCR",
                    "Privacy & Security", "Backup & Reset", "About"
                )
            }
            val section = activeSection
            val showTwoPane = isExpandedTablet && (section == null || section in topLevelSections)
            val detailSection = if (showTwoPane && section == null) "General" else section

            Box(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(
                        max = if (showTwoPane) 1080.dp
                        else ResponsiveLayoutHelper.TabletSettingsMaxWidth
                    )
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
            ) {
                val categoriesPane: @Composable (Modifier) -> Unit = { paneModifier ->
                    // ── Main Settings Categories View (9 Categories: 4 + 4 + 1) ────
                    Column(
                        modifier = paneModifier
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsGroupCard(
                            title = null,
                            items = listOf(
                                {
                                    SettingsCategoryRow(
                                        title = stringResource(R.string.category_general),
                                        subtitle = stringResource(R.string.settings_category_general_sub),
                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_settings),
                                        iconContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        onClick = { onActiveSectionChange("General") }
                                    )
                                },
                                {
                                    SettingsCategoryRow(
                                        title = stringResource(R.string.category_theme_display),
                                        subtitle = stringResource(R.string.settings_category_theme_sub),
                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_palette),
                                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        iconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        onClick = { onActiveSectionChange("Look & Feel") }
                                    )
                                },
                                {
                                    SettingsCategoryRow(
                                        title = stringResource(R.string.category_timeline_albums),
                                        subtitle = stringResource(R.string.settings_category_timeline_albums_sub),
                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_grid_view),
                                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        iconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        onClick = { onActiveSectionChange("Timeline & Albums") }
                                    )
                                },
                                {
                                    SettingsCategoryRow(
                                        title = stringResource(R.string.category_media_viewer),
                                        subtitle = stringResource(R.string.settings_category_media_viewer_sub),
                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_image),
                                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        iconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        onClick = { onActiveSectionChange("Media Viewer") }
                                    )
                                }
                            )
                        )

                        SettingsGroupCard(
                            title = null,
                            items = listOf(
                                {
                                    SettingsCategoryRow(
                                        title = stringResource(R.string.category_nav_toolbars),
                                        subtitle = stringResource(R.string.settings_category_nav_toolbars_sub),
                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_tune),
                                        iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        iconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        onClick = { onActiveSectionChange("Navigation & Toolbars") }
                                    )
                                },
                                {
                                    SettingsCategoryRow(
                                        title = stringResource(R.string.smart_search),
                                        subtitle = stringResource(R.string.settings_category_smart_search_sub),
                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_auto_fix_high),
                                        iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        iconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        onClick = { onActiveSectionChange("Smart Search & OCR") }
                                    )
                                },
                                {
                                    SettingsCategoryRow(
                                        title = stringResource(R.string.category_security_privacy),
                                        subtitle = stringResource(R.string.settings_category_privacy_sub),
                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_shield),
                                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        iconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        onClick = { onActiveSectionChange("Privacy & Security") }
                                    )
                                },
                                {
                                    SettingsCategoryRow(
                                        title = stringResource(R.string.setting_excluded_folders_category),
                                        subtitle = stringResource(R.string.setting_excluded_folders_category_sub),
                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_folder_off),
                                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        iconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        onClick = { onActiveSectionChange("Excluded Folders") }
                                    )
                                }
                            )
                        )

                        SettingsGroupCard(
                            title = null,
                            items = listOf(
                                {
                                    SettingsCategoryRow(
                                        title = stringResource(R.string.category_about),
                                        subtitle = stringResource(R.string.settings_category_about_sub),
                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_info),
                                        iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        iconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        onClick = { onActiveSectionChange("About") }
                                    )
                                }
                            )
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${stringResource(R.string.app_name)} · v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.navigationBarsPadding())
                    }
                }

                val detailPane: @Composable (Modifier, String) -> Unit = { paneModifier, activeDetail ->
                    // ── Sub-Screens (Connected Segmented Cards) ────────────────────
                    Column(
                        modifier = paneModifier
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (activeDetail) {
                            "Look & Feel" -> LookAndFeelSettingsSection(
                                viewModel = viewModel,
                                onOpenCustomColor = { showCustomColorSheet = true },
                                onOpenCuratedPalettes = { showCuratedPalettesCard = true }
                            )

                            "Timeline & Albums" -> TimelineAlbumsSettingsSection(
                                viewModel = viewModel,
                                galleryViewModel = galleryViewModel
                            )

                            "Navigation & Toolbars" -> DockSettingsSection(
                                viewModel = viewModel,
                                onOpenCustomizeToolbars = { onActiveSectionChange("Customize Toolbars") }
                            )

                            "Customize Toolbars" -> {
                                CustomizeToolbarsScreen(
                                    onBackClick = onBackClick,
                                    settingsViewModel = viewModel,
                                    showTopBar = false
                                )
                            }

                            "Media Viewer" -> MediaViewerSettingsSection(viewModel = viewModel)

                            "General" -> GeneralSettingsSection(
                                viewModel = viewModel,
                                currentLanguageTag = currentLanguageTag,
                                onOpenLanguage = { showLanguageDialog = true },
                                onBackup = { exportSettingsLauncher.launch("photon_gallery_settings.json") },
                                onRestore = { importSettingsLauncher.launch(arrayOf("application/json", "*/*")) }
                            )

                            "Smart Search & OCR" -> SmartSearchOcrSettingsSection(
                                viewModel = viewModel,
                                galleryViewModel = galleryViewModel,
                                onOpenAiIndexingFolders = { onActiveSectionChange("AI Indexing Folders") }
                            )

                            "Privacy & Security" -> PrivacySecuritySettingsSection(
                                viewModel = viewModel,
                                appLockAuthManager = appLockAuthManager,
                                onOpenExcludedFolders = { onActiveSectionChange("Excluded Folders") }
                            )

                            "Excluded Folders" -> ExcludedFoldersSettingsSection(
                                galleryViewModel = galleryViewModel
                            )

                            "AI Indexing Folders" -> {
                                val allFolders by galleryViewModel.allBucketNames.collectAsState()
                                AiIndexingFoldersSection(
                                    allFolders = allFolders,
                                    imageBucketCounts = imageBucketCounts,
                                    galleryExcluded = effectiveGalleryExcluded,
                                    aiConfig = aiIndexingConfig,
                                    excludedDataSummary = excludedAiDataSummary,
                                    onSetRespectGalleryExcluded = { viewModel.setAiRespectGalleryExcluded(it) },
                                    onSetAutoScanNewFolders = { enabled, known -> viewModel.setAiAutoScanNewFolders(enabled, known) },
                                    onSetAllFoldersSelection = { scanAll -> viewModel.setAllAiFoldersSelection(scanAll) },
                                    onSetFolderIncluded = { feature, folder, included -> viewModel.setAiFolderIncluded(feature, folder, included) },
                                    onPurgeExcludedData = {
                                        viewModel.purgeExcludedAiData(null) { removed ->
                                            val msg = when {
                                                removed == 1 -> resources.getString(R.string.ai_folders_removed_items_one)
                                                removed > 1 -> resources.getString(R.string.ai_folders_removed_items_many, removed)
                                                else -> resources.getString(R.string.ai_folders_no_skipped)
                                            }
                                            Toast.makeText(
                                                context,
                                                msg,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                            }

                            "About" -> {
                                AboutScreenContent(
                                    autoCheckUpdates = autoCheckUpdates,
                                    updateState = updateState,
                                    onAutoCheckUpdatesChange = { viewModel.setAutoCheckUpdates(it) },
                                    onCheckForUpdates = { viewModel.checkForUpdates() },
                                    onOpenUpdateLog = { onActiveSectionChange("Update Log") },
                                    onOpenLicenses = { showLicensesDialog = true },
                                    onOpenPrivacy = { showPrivacyDialog = true }
                                )
                            }

                            "Update Log" -> {
                                val pendingInfo = when (val state = updateState) {
                                    is UpdateState.UpdateAvailable -> state.info
                                    is UpdateState.ReadyToInstall -> state.info
                                    else -> null
                                }
                                UpdateLogContent(pendingUpdate = pendingInfo)
                            }
                        }

                        Spacer(modifier = Modifier.height(32.dp))
                        Spacer(modifier = Modifier.navigationBarsPadding())
                    }
                }

                if (showTwoPane) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        categoriesPane(Modifier.width(300.dp).fillMaxHeight())
                        detailPane(Modifier.weight(1f).fillMaxHeight(), detailSection ?: "General")
                    }
                } else if (section == null) {
                    categoriesPane(Modifier.fillMaxSize())
                } else {
                    detailPane(Modifier.fillMaxSize(), section)
                }
            }
        }
    }
}
