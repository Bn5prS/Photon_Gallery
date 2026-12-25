package com.inferno.gallery.ui

import androidx.compose.ui.graphics.asImageBitmap

import com.inferno.gallery.data.model.ExifStripAction
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.inferno.gallery.ui.components.FourQuadrantColorSwatch
import com.inferno.gallery.ui.components.PhotonConnectedCardDefaults
import com.inferno.gallery.ui.components.PhotonConnectedCardGroup
import com.inferno.gallery.ui.components.PhotonConnectedCardWrapper
import com.inferno.gallery.ui.components.PhotonBackButton
import com.inferno.gallery.ui.components.PhotonCloseButton
import com.inferno.gallery.ui.components.PhotonHeaderIconButton
import com.inferno.gallery.ui.components.PhotonCustomColorSection
import com.inferno.gallery.ui.theme.ThemePalettes
import com.inferno.gallery.ui.theme.ShapeEdgeTop
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.core.graphics.ColorUtils
import com.inferno.gallery.ui.theme.ShapeExtraSmall
import com.inferno.gallery.ui.theme.ShapeSmall
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.SpacingTokens
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.ui.graphics.StrokeCap
import com.inferno.gallery.ui.theme.WavyProgressTokens
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.Density
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.inferno.gallery.ui.components.LanguageSelectionDialog
import com.inferno.gallery.ui.components.getCurrentAppLanguageTag
import com.inferno.gallery.ui.components.getActiveLanguage
import com.inferno.gallery.ui.components.setAppLanguage
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkInfo
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import com.inferno.gallery.BuildConfig
import com.inferno.gallery.R
import com.inferno.gallery.ui.components.AboutScreenContent
import com.inferno.gallery.ui.components.UpdateLogContent
import com.inferno.gallery.ui.components.ExpressiveButton
import com.inferno.gallery.ui.theme.ExpressiveShapes
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.theme.ShapeLargeIncreased
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.photonColors
import com.inferno.gallery.ui.utils.pressScale
import com.inferno.gallery.ui.utils.tick
import com.inferno.gallery.ui.utils.UltraHdrHelper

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
    val mergeDuplicateAlbums by viewModel.mergeDuplicateAlbums.collectAsState()
    val showMemories by viewModel.showMemories.collectAsState()
    val memoriesDismissed by viewModel.memoriesDismissed.collectAsState()
    val memoriesCarouselStyle by viewModel.memoriesCarouselStyle.collectAsState()
    val pinnedAlbumsStyle by viewModel.pinnedAlbumsStyle.collectAsState()
    val isSystemDark = isSystemInDarkTheme()
    val dockStyle by viewModel.dockStyle.collectAsState()
    val dockPosition by viewModel.dockPosition.collectAsState()
    val wideScreen = com.inferno.gallery.ui.utils.isWideScreen()
    val isExpandedTablet = com.inferno.gallery.ui.utils.rememberScreenWidthDp() >= 840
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
    val viewerSubjectCutoutEnabled by viewModel.viewerSubjectCutoutEnabled.collectAsState()
    val cutoutModelDownloaded by viewModel.cutoutModelDownloaded.collectAsState()
    val cutoutModelDownloadWorkInfo by viewModel.cutoutModelDownloadWorkInfo.collectAsState(initial = null)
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
    val appLockAuthManager = remember { com.inferno.gallery.data.AppLockAuthManager() }
    var activeAppLockDialogMode by remember { mutableStateOf<com.inferno.gallery.ui.components.AppLockDialogMode?>(null) }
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
    val autoLoopVideos by viewModel.autoLoopVideosEnabled.collectAsState()
    val autoCheckUpdates by viewModel.autoCheckUpdates.collectAsState()
    val updateState by viewModel.updateState.collectAsState()

    val smartSearchModelDownloaded by viewModel.smartSearchModelDownloaded.collectAsState()
    val smartSearchBackend by viewModel.smartSearchBackend.collectAsState()
    val gemma2ModelDownloaded by viewModel.gemma2ModelDownloaded.collectAsState()
    val gemma2IndexedCount by viewModel.gemma2IndexedCount.collectAsState()
    val gemma2DownloadWorkInfo by viewModel.gemma2ModelDownloadWorkInfo.collectAsState(initial = null)
    val unindexedSmartSearchCount by viewModel.unindexedSmartSearchCount.collectAsState()
    val smartSearchAutoIndex by viewModel.smartSearchAutoIndex.collectAsState()
    val aiIndexingSchedule by viewModel.aiIndexingSchedule.collectAsState()

    val faceRecognitionEnabled by viewModel.faceRecognitionEnabled.collectAsState()
    val faceModelDownloaded by viewModel.faceModelDownloaded.collectAsState()
    val unindexedFacesCount by viewModel.unindexedFacesCount.collectAsState()
    val faceProgressState by viewModel.faceProgress.collectAsState()
    val faceIndexWorkInfo by viewModel.faceIndexWorkInfo.collectAsState(initial = null)
    val faceModelDownloadWorkInfo by viewModel.faceModelDownloadWorkInfo.collectAsState(initial = null)
    val faceAutoIndex by viewModel.faceAutoIndex.collectAsState()
    val faceScanVideosEnabled by viewModel.faceScanVideosEnabled.collectAsState()
    val parallelScanningEnabled by viewModel.parallelScanningEnabled.collectAsState()

    // Asks on opening Settings and again when a scanner becomes active here.
    val requestNotificationPermission =
        com.inferno.gallery.ui.components.rememberNotificationPermissionRequest()
    val isAnyScannerActive = (ocrIndexingEnabled && ocrModelDownloaded) ||
        (faceRecognitionEnabled && faceModelDownloaded) ||
        (smartSearchAutoIndex && smartSearchModelDownloaded)
    androidx.compose.runtime.LaunchedEffect(isAnyScannerActive) {
        if (isAnyScannerActive) requestNotificationPermission()
    }

    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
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
    var showDeleteCutoutModelConfirm by remember { mutableStateOf(false) }
    var showRebuildOcrConfirm by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var currentLanguageTag by remember { mutableStateOf(getCurrentAppLanguageTag(context)) }
    var showCustomColorSheet by remember { mutableStateOf(false) }
    var showCuratedPalettesCard by remember { mutableStateOf(false) }
    var showAiPrivacySheet by remember { mutableStateOf(false) }
    var activeAiEngineSheet by remember { mutableStateOf<AiEngineSheetType?>(null) }
    var showManageVisualModelsSheet by remember { mutableStateOf(false) }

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

    if (showDeleteCutoutModelConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteCutoutModelConfirm = false },
            title = { Text(stringResource(R.string.dialog_delete_cutout_model_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = stringResource(R.string.dialog_delete_cutout_model_msg),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteCutoutModelConfirm = false
                        viewModel.deleteCutoutModel()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCutoutModelConfirm = false }) {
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
            (if (smartSearchModelDownloaded) 386.0 else 0.0) +
            (if (gemma2ModelDownloaded) 505.0 else 0.0)
        val storageSummaryText = if (totalDownloadedMb <= 0.0) {
            "0 MB"
        } else if (totalDownloadedMb % 1.0 == 0.0) {
            "${totalDownloadedMb.toInt()} MB"
        } else {
            String.format(java.util.Locale.US, "%.1f MB", totalDownloadedMb)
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
            AiEngineSheetType.CUTOUT -> AiEngineSheetSpec(
                title = stringResource(R.string.ai_engine_cutout_title),
                modelName = "RMBG-1.4 (1024×1024 Subject Matte)",
                isBusy = false,
                primaryActionLabel = null,
                onPrimaryAction = null,
                secondaryActionLabel = null,
                onSecondaryAction = null,
                deleteActionLabel = stringResource(R.string.ai_sheet_delete_model_size, "44 MB"),
                onDeleteAction = { showDeleteCutoutModelConfirm = true },
                specs = listOf(
                    stringResource(R.string.ai_spec_architecture) to "BriaAI RMBG-1.4 (1024×1024 Matte)",
                    stringResource(R.string.ai_spec_size) to "44 MB",
                    stringResource(R.string.ai_spec_license) to "BriaAI Non-Commercial"
                ),
                links = listOf(
                    ModelLinkItem("RMBG-1.4 ONNX (HF)", "https://huggingface.co/briaai/RMBG-1.4")
                )
            )
            AiEngineSheetType.GEMMA2 -> AiEngineSheetSpec(
                title = stringResource(R.string.ai_engine_gemma2_title),
                modelName = "EmbeddingGemma-2 (q4 ONNX · MRL 256-d)",
                isBusy = isSmartRunningNow && smartSearchBackend == com.inferno.gallery.data.SmartSearchBackend.EMBEDDING_GEMMA2,
                primaryActionLabel = stringResource(R.string.ai_sheet_clear_visual),
                onPrimaryAction = {
                    activeAiEngineSheet = null
                    viewModel.clearGemma2Embeddings()
                },
                secondaryActionLabel = null,
                onSecondaryAction = null,
                deleteActionLabel = stringResource(R.string.ai_sheet_delete_model_size, "505 MB"),
                onDeleteAction = {
                    activeAiEngineSheet = null
                    viewModel.deleteGemma2Model()
                },
                specs = listOf(
                    stringResource(R.string.ai_spec_architecture) to "EmbeddingGemma-2 q4 (Photo + Video + Audio)",
                    stringResource(R.string.ai_spec_size) to "505 MB",
                    stringResource(R.string.ai_spec_license) to "Gemma Terms of Use"
                ),
                links = listOf(
                    ModelLinkItem("EmbeddingGemma-2 ONNX (HF)", "https://huggingface.co/onnx-community/embeddinggemma-2-ONNX")
                )
            )
        }
        AiEngineOverflowModalSheet(
            spec = sheetSpec,
            onDismiss = { activeAiEngineSheet = null }
        )
    }

    if (showManageVisualModelsSheet) {
        val isClipDownloadingNow = modelDownloadWorkInfo?.state == WorkInfo.State.RUNNING ||
            modelDownloadWorkInfo?.state == WorkInfo.State.ENQUEUED
        val clipDlProgressNow = modelDownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0
        val isGemma2DownloadingNow = gemma2DownloadWorkInfo?.state == WorkInfo.State.RUNNING ||
            gemma2DownloadWorkInfo?.state == WorkInfo.State.ENQUEUED
        val gemma2DlProgressNow = gemma2DownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0
        val gemma2SelectedNow = smartSearchBackend == com.inferno.gallery.data.SmartSearchBackend.EMBEDDING_GEMMA2
        val clipIndexedNow = maxOf(0, totalSmartSearchImagesCount - unindexedSmartSearchCount)
        val gemma2IndexedNow = gemma2IndexedCount.coerceAtMost(totalSmartSearchImagesCount)

        VisualSearchManageModelsSheet(
            smartSearchEnabled = smartSearchAutoIndex,
            gemma2Selected = gemma2SelectedNow,
            totalCount = totalSmartSearchImagesCount,
            clipDownloaded = smartSearchModelDownloaded,
            clipDownloading = isClipDownloadingNow,
            clipDownloadProgress = clipDlProgressNow,
            clipIndexedCount = clipIndexedNow,
            gemma2Downloaded = gemma2ModelDownloaded,
            gemma2Downloading = isGemma2DownloadingNow,
            gemma2DownloadProgress = gemma2DlProgressNow,
            gemma2IndexedCount = gemma2IndexedNow,
            isIndexing = clipProgressState.isIndexing,
            onSelectBackend = { backend -> viewModel.selectVisualSearchBackend(backend) },
            onStartClipDownload = { viewModel.startModelDownload() },
            onCancelClipDownload = { viewModel.cancelModelDownload() },
            onClearClipIndex = {
                showManageVisualModelsSheet = false
                showClearIndexConfirm = true
            },
            onDeleteClipModel = {
                showManageVisualModelsSheet = false
                showDeleteModelConfirm = true
            },
            onOpenClipSpecs = {
                showManageVisualModelsSheet = false
                activeAiEngineSheet = AiEngineSheetType.VISUAL
            },
            onStartGemma2Download = { viewModel.startGemma2ModelDownload() },
            onCancelGemma2Download = { viewModel.cancelGemma2ModelDownload() },
            onClearGemma2Index = { viewModel.clearGemma2Embeddings() },
            onDeleteGemma2Model = { viewModel.deleteGemma2Model() },
            onOpenGemma2Specs = {
                showManageVisualModelsSheet = false
                activeAiEngineSheet = AiEngineSheetType.GEMMA2
            },
            onDismiss = { showManageVisualModelsSheet = false }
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
                            com.inferno.gallery.data.ai.AiIndexingFeature.entries.any { feature ->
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
                        else com.inferno.gallery.ui.utils.ResponsiveLayoutHelper.TabletSettingsMaxWidth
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
                        "Look & Feel" -> {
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
                                                .clickable { showCuratedPalettesCard = true }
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
                                                onClick = { showCuratedPalettesCard = true },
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
                                                    showCustomColorSheet = true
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
                                                    showCustomColorSheet = true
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

                            // ── App Icon Selector (#129) ──
                            var activeAppIcon by remember {
                                mutableStateOf(com.inferno.gallery.ui.utils.AppIconHelper.getCurrentAppIcon(context))
                            }
                            SettingsGroupCard(
                                title = stringResource(R.string.setting_app_icon),
                                items = listOf(
                                    {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.setting_app_icon_sub),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                com.inferno.gallery.ui.utils.AppIconOption.entries.forEach { option ->
                                                    val isSelected = activeAppIcon == option
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                                        modifier = Modifier
                                                            .width(76.dp)
                                                            .clip(RoundedCornerShape(16.dp))
                                                            .background(
                                                                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                                else MaterialTheme.colorScheme.surfaceContainer
                                                            )
                                                            .border(
                                                                width = if (isSelected) 2.dp else 1.dp,
                                                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                                                shape = RoundedCornerShape(16.dp)
                                                            )
                                                            .clickable {
                                                                if (!isSelected) {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    activeAppIcon = option
                                                                    com.inferno.gallery.ui.utils.AppIconHelper.setAppIcon(context, option)
                                                                }
                                                            }
                                                            .padding(10.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(56.dp)
                                                                .clip(RoundedCornerShape(16.dp))
                                                        ) {
                                                            val bgImage = remember(option.bgRes) {
                                                                androidx.core.content.ContextCompat.getDrawable(context, option.bgRes)
                                                                    ?.let { drawable ->
                                                                        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 128
                                                                        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 128
                                                                        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                                                                        val canvas = android.graphics.Canvas(bmp)
                                                                        drawable.setBounds(0, 0, canvas.width, canvas.height)
                                                                        drawable.draw(canvas)
                                                                        bmp.asImageBitmap()
                                                                    }
                                                            }
                                                            if (bgImage != null) {
                                                                androidx.compose.foundation.Image(
                                                                    bitmap = bgImage,
                                                                    contentDescription = null,
                                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize()
                                                                )
                                                            }
                                                            androidx.compose.foundation.Image(
                                                                painter = androidx.compose.ui.res.painterResource(option.fgRes),
                                                                contentDescription = stringResource(option.labelRes),
                                                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .graphicsLayer {
                                                                        // Adaptive icon safe zone: foreground 108dp scaled to ~1.35x fills preview cleanly
                                                                        scaleX = 1.32f
                                                                        scaleY = 1.32f
                                                                    }
                                                            )
                                                        }
                                                    }
                                                }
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

                        "Timeline & Albums" -> {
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
                                                            com.inferno.gallery.data.TimelineLayoutMode.STANDARD_GRID,
                                                            R.drawable.ic_ms_grid_view,
                                                            R.string.layout_standard
                                                        ),
                                                        Triple(
                                                            com.inferno.gallery.data.TimelineLayoutMode.EDITORIAL_MOSAIC,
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
                                                    val chipShape = com.inferno.gallery.ui.theme.getSegmentShape(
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
                                                    val chipShape = com.inferno.gallery.ui.theme.getSegmentShape(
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
                                            val localCtx = androidx.compose.ui.platform.LocalContext.current
                                            val localRes = androidx.compose.ui.platform.LocalResources.current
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

                                                Surface(
                                                    shape = ShapeFull,
                                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                                    tonalElevation = 0.dp,
                                                    shadowElevation = 0.dp,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(44.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(4.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        val styles = com.inferno.gallery.data.MemoriesCarouselStyle.entries
                                                        styles.forEachIndexed { index, style ->
                                                            val isSelected = style == memoriesCarouselStyle
                                                            val shape = com.inferno.gallery.ui.theme.getSegmentShape(
                                                                index = index,
                                                                total = styles.size,
                                                                outerCorner = 20.dp,
                                                                innerCorner = 6.dp
                                                            )
                                                            Surface(
                                                                shape = shape,
                                                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                                                                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                                tonalElevation = 0.dp,
                                                                shadowElevation = 0.dp,
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .fillMaxHeight()
                                                                    .clip(shape)
                                                                    .clickable { viewModel.setMemoriesCarouselStyle(style) }
                                                            ) {
                                                                Box(
                                                                    contentAlignment = Alignment.Center,
                                                                    modifier = Modifier.fillMaxSize()
                                                                ) {
                                                                    val label = when (style) {
                                                                        com.inferno.gallery.data.MemoriesCarouselStyle.STORIES -> stringResource(R.string.setting_memories_style_stories)
                                                                        com.inferno.gallery.data.MemoriesCarouselStyle.SPOTLIGHT -> stringResource(R.string.setting_memories_style_spotlight)
                                                                    }
                                                                    Text(
                                                                        text = label,
                                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                                        ),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                val desc = when (memoriesCarouselStyle) {
                                                    com.inferno.gallery.data.MemoriesCarouselStyle.STORIES -> stringResource(R.string.setting_memories_style_stories_desc)
                                                    com.inferno.gallery.data.MemoriesCarouselStyle.SPOTLIGHT -> stringResource(R.string.setting_memories_style_spotlight_desc)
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
                                                androidx.compose.material3.ModalBottomSheet(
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

                                            Surface(
                                                shape = ShapeFull,
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                tonalElevation = 0.dp,
                                                shadowElevation = 0.dp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(44.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    val styles = com.inferno.gallery.data.PinnedAlbumsStyle.entries
                                                    styles.forEachIndexed { index, style ->
                                                        val isSelected = style == pinnedAlbumsStyle
                                                        val shape = com.inferno.gallery.ui.theme.getSegmentShape(
                                                            index = index,
                                                            total = styles.size,
                                                            outerCorner = 20.dp,
                                                            innerCorner = 6.dp
                                                        )
                                                        Surface(
                                                            shape = shape,
                                                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                                                            contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                            tonalElevation = 0.dp,
                                                            shadowElevation = 0.dp,
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxHeight()
                                                                .clip(shape)
                                                                .clickable { viewModel.setPinnedAlbumsStyle(style) }
                                                        ) {
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier.fillMaxSize()
                                                            ) {
                                                                val label = when (style) {
                                                                    com.inferno.gallery.data.PinnedAlbumsStyle.DEFAULT -> stringResource(R.string.setting_pinned_albums_style_default)
                                                                    com.inferno.gallery.data.PinnedAlbumsStyle.PORTRAIT -> stringResource(R.string.setting_pinned_albums_style_portrait)
                                                                    com.inferno.gallery.data.PinnedAlbumsStyle.SPOTLIGHT -> stringResource(R.string.setting_pinned_albums_style_spotlight)
                                                                }
                                                                Text(
                                                                    text = label,
                                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                                    ),
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            val desc = when (pinnedAlbumsStyle) {
                                                com.inferno.gallery.data.PinnedAlbumsStyle.DEFAULT -> stringResource(R.string.setting_pinned_albums_style_default_desc)
                                                com.inferno.gallery.data.PinnedAlbumsStyle.PORTRAIT -> stringResource(R.string.setting_pinned_albums_style_portrait_desc)
                                                com.inferno.gallery.data.PinnedAlbumsStyle.SPOTLIGHT -> stringResource(R.string.setting_pinned_albums_style_spotlight_desc)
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
                                    },
                                    {
                                        SwitchSettingItem(
                                            title = stringResource(R.string.setting_merge_duplicate_albums),
                                            subtitle = stringResource(R.string.setting_merge_duplicate_albums_sub),
                                            icon = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                                            checked = mergeDuplicateAlbums,
                                            onCheckedChange = { viewModel.setMergeDuplicateAlbums(it) }
                                        )
                                    }
                                )
                            )
                        }

                        "Navigation & Toolbars" -> {
                            // ── Card 1: Navigation Dock ──
                            SettingsGroupCard(
                                title = stringResource(R.string.setting_dock_navigation_title),
                                items = buildList<@Composable () -> Unit> {
                                    add {
                                        var previewRoute by remember(showVideosInDock) { mutableStateOf("photos") }
                                        val isDockFullWidth = dockStyle == com.inferno.gallery.data.DockStyle.FULL_WIDTH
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
                                        val isDockFullWidth = dockStyle == com.inferno.gallery.data.DockStyle.FULL_WIDTH
                                        SwitchSettingItem(
                                            title = stringResource(R.string.setting_dock_classic),
                                            subtitle = stringResource(R.string.setting_dock_classic_sub),
                                            icon = ImageVector.vectorResource(R.drawable.ic_ms_list),
                                            checked = isDockFullWidth,
                                            onCheckedChange = { isChecked ->
                                                viewModel.setDockStyle(if (isChecked) com.inferno.gallery.data.DockStyle.FULL_WIDTH else com.inferno.gallery.data.DockStyle.PILL)
                                            }
                                        )
                                    }
                                    if (dockStyle == com.inferno.gallery.data.DockStyle.PILL) {
                                        add {
                                            val labelOptions = listOf(
                                                com.inferno.gallery.data.PillLabelMode.ICONS_ONLY to stringResource(R.string.setting_dock_label_icons),
                                                com.inferno.gallery.data.PillLabelMode.ACTIVE_LABEL to stringResource(R.string.setting_dock_label_active),
                                                com.inferno.gallery.data.PillLabelMode.ALL_LABELS to stringResource(R.string.setting_dock_label_all)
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
                                                Surface(
                                                    shape = ShapeFull,
                                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                                    tonalElevation = 0.dp,
                                                    shadowElevation = 0.dp,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(44.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(4.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        labelOptions.forEachIndexed { index, (modeValue, modeLabel) ->
                                                            val isSelected = modeValue == pillLabelMode
                                                            val shape = com.inferno.gallery.ui.theme.getSegmentShape(
                                                                index = index,
                                                                total = labelOptions.size,
                                                                outerCorner = 20.dp,
                                                                innerCorner = 6.dp
                                                            )
                                                            Surface(
                                                                shape = shape,
                                                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                                                                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                                tonalElevation = 0.dp,
                                                                shadowElevation = 0.dp,
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .fillMaxHeight()
                                                                    .clip(shape)
                                                                    .clickable {
                                                                        haptic.tick()
                                                                        viewModel.setPillLabelMode(modeValue)
                                                                    }
                                                            ) {
                                                                Box(
                                                                    contentAlignment = Alignment.Center,
                                                                    modifier = Modifier
                                                                        .fillMaxSize()
                                                                        .padding(horizontal = 6.dp)
                                                                ) {
                                                                    Text(
                                                                        text = modeLabel,
                                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                                        ),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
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
                                                    com.inferno.gallery.data.DockPosition.BOTTOM_LEFT to stringResource(R.string.dock_position_left),
                                                    com.inferno.gallery.data.DockPosition.BOTTOM_CENTER to stringResource(R.string.dock_position_center),
                                                    com.inferno.gallery.data.DockPosition.BOTTOM_RIGHT to stringResource(R.string.dock_position_right)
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
                                                Surface(
                                                    shape = ShapeFull,
                                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                                    tonalElevation = 0.dp,
                                                    shadowElevation = 0.dp,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(44.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(4.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        positionOptions.forEachIndexed { index, (posValue, posLabel) ->
                                                            val isSelected = posValue == dockPosition
                                                            val shape = com.inferno.gallery.ui.theme.getSegmentShape(
                                                                index = index,
                                                                total = positionOptions.size,
                                                                outerCorner = 20.dp,
                                                                innerCorner = 6.dp
                                                            )
                                                            Surface(
                                                                shape = shape,
                                                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                                                                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                                tonalElevation = 0.dp,
                                                                shadowElevation = 0.dp,
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .fillMaxHeight()
                                                                    .clip(shape)
                                                                    .clickable { viewModel.setDockPosition(posValue) }
                                                            ) {
                                                                Box(
                                                                    contentAlignment = Alignment.Center,
                                                                    modifier = Modifier
                                                                        .fillMaxSize()
                                                                        .padding(horizontal = 8.dp)
                                                                ) {
                                                                    Text(
                                                                        text = posLabel,
                                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                                        ),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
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
                                        val activeStartupTab = com.inferno.gallery.data.SettingsRepository.sanitizeStartupTab(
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
                                            Surface(
                                                shape = ShapeFull,
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                tonalElevation = 0.dp,
                                                shadowElevation = 0.dp,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(44.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    tabOptions.forEachIndexed { index, (tabId, tabLabel) ->
                                                        val isSelected = tabId == activeStartupTab
                                                        val shape = com.inferno.gallery.ui.theme.getSegmentShape(
                                                            index = index,
                                                            total = tabOptions.size,
                                                            outerCorner = 20.dp,
                                                            innerCorner = 6.dp
                                                        )
                                                        Surface(
                                                            shape = shape,
                                                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                                                            contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                                            tonalElevation = 0.dp,
                                                            shadowElevation = 0.dp,
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxHeight()
                                                                .clip(shape)
                                                                .clickable { viewModel.setDefaultStartupTab(tabId) }
                                                        ) {
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .padding(horizontal = 4.dp)
                                                            ) {
                                                                Text(
                                                                    text = tabLabel,
                                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                                    ),
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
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
                                            onClick = { onActiveSectionChange("Customize Toolbars") }
                                        )
                                    }
                                )
                            )
                        }

                        "Customize Toolbars" -> {
                            com.inferno.gallery.ui.settings.CustomizeToolbarsScreen(
                                onBackClick = onBackClick,
                                settingsViewModel = viewModel,
                                showTopBar = false
                            )
                        }

                        "Media Viewer" -> {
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
                                    },
                                    {
                                        SwitchSettingItem(
                                            title = stringResource(R.string.setting_video_auto_loop),
                                            subtitle = stringResource(R.string.setting_video_auto_loop_sub),
                                            icon = ImageVector.vectorResource(R.drawable.ic_ms_repeat),
                                            checked = autoLoopVideos,
                                            onCheckedChange = { viewModel.setAutoLoopVideosEnabled(it) }
                                        )
                                    }
                                )
                            )
                        }

                        "General" -> {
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
                                                showLanguageDialog = true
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
                                                exportSettingsLauncher.launch("photon_gallery_settings.json")
                                            }
                                        )
                                    },
                                    {
                                        ClickableSettingItem(
                                            title = stringResource(R.string.setting_restore_title),
                                            subtitle = stringResource(R.string.setting_restore_sub),
                                            icon = ImageVector.vectorResource(R.drawable.ic_ms_download),
                                            onClick = {
                                                importSettingsLauncher.launch(arrayOf("application/json", "*/*"))
                                            }
                                        )
                                    }
                                )
                            )
                        }

                        "Smart Search & OCR" -> {
                            val numberFormat = remember { java.text.NumberFormat.getIntegerInstance() }

                            val eligibleOcrTotal = totalOcrImagesCount
                            val dbOcrIndexed = (eligibleOcrTotal - unindexedOcrImagesCount).coerceAtLeast(0)
                            val isOcrRunning = ocrProgressState.isIndexing
                            val ocrIndexed = if (isOcrRunning) ocrProgressState.progress else dbOcrIndexed
                            val ocrTotal = if (isOcrRunning) ocrProgressState.total else eligibleOcrTotal
                            val isOcrDownloading = ocrModelDownloadWorkInfo?.state == WorkInfo.State.RUNNING ||
                                ocrModelDownloadWorkInfo?.state == WorkInfo.State.ENQUEUED
                            val ocrDownloadProgress = ocrModelDownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0

                            val isFaceDownloading = faceModelDownloadWorkInfo?.state == WorkInfo.State.RUNNING ||
                                faceModelDownloadWorkInfo?.state == WorkInfo.State.ENQUEUED
                            val isFaceWorkRunning = faceIndexWorkInfo?.state == WorkInfo.State.RUNNING
                            val isFaceWorkQueued = faceIndexWorkInfo?.state == WorkInfo.State.ENQUEUED
                            val isFaceWorkTerminal = faceIndexWorkInfo?.state == WorkInfo.State.FAILED ||
                                faceIndexWorkInfo?.state == WorkInfo.State.CANCELLED ||
                                faceIndexWorkInfo?.state == WorkInfo.State.SUCCEEDED
                            val isFaceScanningActive = isFaceWorkRunning || (faceProgressState.isIndexing && !isFaceWorkTerminal)
                            val isFaceScanQueued = !isFaceScanningActive && isFaceWorkQueued
                            val faceDownloadProgress = faceModelDownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0
                            val faceTotal = if (isFaceScanningActive && faceProgressState.total > 0) {
                                faceProgressState.total
                            } else {
                                totalFaceImagesCount
                            }
                            val faceProcessed = if (isFaceScanningActive && faceProgressState.total > 0) {
                                faceProgressState.progress.coerceAtMost(faceTotal)
                            } else {
                                (totalFaceImagesCount - unindexedFacesCount).coerceAtLeast(0)
                            }
                            val facePending = if (isFaceScanningActive) {
                                (faceTotal - faceProcessed).coerceAtLeast(0)
                            } else {
                                unindexedFacesCount.coerceAtLeast(0)
                            }

                            val isSmartDownloading = modelDownloadWorkInfo?.state == WorkInfo.State.RUNNING ||
                                modelDownloadWorkInfo?.state == WorkInfo.State.ENQUEUED
                            val smartDownloadProgress = modelDownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0
                            val isClipIndexing = clipProgressState.isIndexing
                            val isClipEngineIndexing = isClipIndexing
                            val hasLiveClipTotals = clipProgressState.total > 0
                            val unindexedClip = unindexedSmartSearchCount
                            val indexedClip = maxOf(0, totalSmartSearchImagesCount - unindexedClip)
                            val displayClipTotal = if (isClipEngineIndexing && hasLiveClipTotals) clipProgressState.total else totalSmartSearchImagesCount
                            val displayClipIndexed = if (isClipEngineIndexing && hasLiveClipTotals) clipProgressState.progress else indexedClip
                            val displayClipPending = (displayClipTotal - displayClipIndexed).coerceAtLeast(0)

                            val anyModelDownloaded = ocrModelDownloaded || faceModelDownloaded || smartSearchModelDownloaded
                            val activeEnginePairs = buildList {
                                if (ocrModelDownloaded && ocrTotal > 0) add(ocrIndexed to ocrTotal)
                                if (faceModelDownloaded && faceTotal > 0) add(faceProcessed to faceTotal)
                                if (smartSearchModelDownloaded && displayClipTotal > 0) add(displayClipIndexed to displayClipTotal)
                            }
                            val libraryItemsMax = maxOf(totalOcrImagesCount, totalFaceImagesCount, totalSmartSearchImagesCount)
                            val overallPct = if (activeEnginePairs.isNotEmpty()) {
                                val sumIdx = activeEnginePairs.sumOf { it.first.toLong() }
                                val sumTot = activeEnginePairs.sumOf { it.second.toLong() }.coerceAtLeast(1L)
                                ((sumIdx.toFloat() / sumTot.toFloat()) * 100f).toInt().coerceIn(0, 100)
                            } else 0

                            // ── Card 1: Unified Folders Scope & Library Coverage ──
                            val scopeSummarySubtitle = if (!aiIndexingConfig.hasAnyCustomRule() && aiIndexingConfig.respectGalleryExcluded) {
                                when (effectiveGalleryExcluded.size) {
                                    0 -> stringResource(R.string.ai_scope_folders_all)
                                    1 -> stringResource(R.string.ai_scope_folders_skip_one)
                                    else -> stringResource(R.string.ai_scope_folders_skip_many, effectiveGalleryExcluded.size)
                                }
                            } else {
                                stringResource(
                                    R.string.ai_scope_folders_custom,
                                    totalSmartSearchImagesCount,
                                    totalFaceImagesCount,
                                    totalOcrImagesCount
                                )
                            }

                            SettingsGroupCard(
                                items = listOf(
                                    {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onActiveSectionChange("AI Indexing Folders") }
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = ShapeFull,
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                contentColor = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                                    Icon(
                                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = stringResource(R.string.setting_folders_to_index),
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = scopeSummarySubtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 11.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(R.string.ai_scope_coverage_label),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 12.dp)
                                            )
                                            Text(
                                                text = if (!anyModelDownloaded) {
                                                    stringResource(R.string.ai_scope_models_not_downloaded)
                                                } else {
                                                    stringResource(
                                                        R.string.ai_scope_coverage_value,
                                                        overallPct,
                                                        numberFormat.format(libraryItemsMax)
                                                    )
                                                },
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.Medium,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    },
                                    {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.ai_indexing_schedule_title),
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            SingleChoiceSegmentedButtonRow(
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                val schedules = listOf(
                                                    com.inferno.gallery.data.AiIndexingSchedule.ANYTIME to stringResource(R.string.ai_indexing_schedule_anytime),
                                                    com.inferno.gallery.data.AiIndexingSchedule.CHARGING_ONLY to stringResource(R.string.ai_indexing_schedule_charging),
                                                    com.inferno.gallery.data.AiIndexingSchedule.AT_NIGHT to stringResource(R.string.ai_indexing_schedule_night)
                                                )
                                                schedules.forEachIndexed { index, (schedule, label) ->
                                                    SegmentedButton(
                                                        shape = SegmentedButtonDefaults.itemShape(
                                                            index = index,
                                                            count = schedules.size
                                                        ),
                                                        onClick = { viewModel.setAiIndexingSchedule(schedule) },
                                                        selected = aiIndexingSchedule == schedule,
                                                        label = {
                                                            Text(
                                                                text = label,
                                                                style = MaterialTheme.typography.labelMedium,
                                                                textAlign = TextAlign.Center,
                                                                maxLines = 2
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                            Text(
                                                text = when (aiIndexingSchedule) {
                                                    com.inferno.gallery.data.AiIndexingSchedule.ANYTIME ->
                                                        stringResource(R.string.ai_indexing_schedule_anytime_sub)
                                                    com.inferno.gallery.data.AiIndexingSchedule.CHARGING_ONLY ->
                                                        stringResource(R.string.ai_indexing_schedule_charging_sub)
                                                    com.inferno.gallery.data.AiIndexingSchedule.AT_NIGHT ->
                                                        stringResource(R.string.ai_indexing_schedule_night_sub)
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                )
                            )

                            SettingsGroupCard(
                                title = null,
                                items = listOf({
                                    SwitchSettingItem(
                                        title = stringResource(R.string.ai_parallel_scanning_title),
                                        subtitle = stringResource(R.string.ai_parallel_scanning_sub),
                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_speed),
                                        checked = parallelScanningEnabled,
                                        onCheckedChange = { viewModel.setParallelScanningEnabled(it) }
                                    )
                                })
                            )

                            // ── Section Header: Search & recognition ──
                            Text(
                                text = stringResource(R.string.ai_section_search_recognition),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp)
                                    .padding(start = 6.dp, top = 8.dp, bottom = 2.dp)
                            )

                            // ── Visual Search (MobileCLIP2-S2) ──
                            AiEngineSettingsCard(
                                title = stringResource(R.string.ai_engine_visual_title),
                                subtitle = stringResource(R.string.ai_engine_visual_sub),
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_search_sparkle),
                                modelSizeText = "386 MB",
                                enabled = smartSearchAutoIndex,
                                downloaded = smartSearchModelDownloaded,
                                downloading = isSmartDownloading,
                                downloadProgress = smartDownloadProgress,
                                isActive = isClipEngineIndexing,
                                isQueued = false,
                                indexedCount = displayClipIndexed,
                                totalCount = displayClipTotal,
                                pendingCount = displayClipPending,
                                currentItemName = clipProgressState.currentImageName,
                                onToggleEnabled = { viewModel.toggleVisualSearchMaster(!smartSearchAutoIndex) },
                                onStartDownload = { viewModel.startModelDownload() },
                                onCancelDownload = { viewModel.cancelModelDownload() },
                                onStartScan = { viewModel.startMobileClip2Indexing() },
                                onPauseScan = { viewModel.stopSmartSearchIndexing() },
                                onOpenOverflow = { activeAiEngineSheet = AiEngineSheetType.VISUAL },
                                specs = listOf(
                                    stringResource(R.string.ai_spec_architecture) to "MobileCLIP2-S2 (FastViT-MCi2)",
                                    stringResource(R.string.ai_spec_size) to "386 MB",
                                    stringResource(R.string.ai_spec_license) to "MIT (Apple)"
                                ),
                                links = listOf(
                                    ModelLinkItem("MobileCLIP2 ONNX (HF)", "https://huggingface.co/RuteNL/MobileCLIP2-S2-OpenCLIP-ONNX"),
                                    ModelLinkItem("Model Card (Apple)", "https://huggingface.co/apple/MobileCLIP2-S2")
                                )
                            )

                            // ── People & faces (YuNet + MobileFaceNet w600k) ──
                            AiEngineSettingsCard(
                                title = stringResource(R.string.ai_engine_faces_title),
                                subtitle = stringResource(
                                    if (faceScanVideosEnabled) R.string.ai_engine_faces_sub_videos
                                    else R.string.ai_engine_faces_sub
                                ),
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_face),
                                modelSizeText = "13.2 MB",
                                enabled = faceRecognitionEnabled,
                                downloaded = faceModelDownloaded,
                                downloading = isFaceDownloading,
                                downloadProgress = faceDownloadProgress,
                                isActive = isFaceScanningActive,
                                isQueued = isFaceScanQueued,
                                indexedCount = faceProcessed,
                                totalCount = faceTotal,
                                pendingCount = facePending,
                                currentItemName = faceProgressState.currentImageName,
                                onToggleEnabled = { viewModel.setFaceRecognitionEnabled(!faceRecognitionEnabled) },
                                onStartDownload = { viewModel.startFaceModelDownload() },
                                onCancelDownload = { viewModel.cancelFaceModelDownload() },
                                onStartScan = { viewModel.startFaceIndexing(forceRescan = false) },
                                onPauseScan = { viewModel.stopFaceIndexing() },
                                onOpenOverflow = { activeAiEngineSheet = AiEngineSheetType.FACES },
                                specs = listOf(
                                    stringResource(R.string.ai_spec_detector) to "OpenCV Zoo YuNet",
                                    stringResource(R.string.ai_spec_embedder) to "MobileFaceNet w600k",
                                    stringResource(R.string.ai_spec_size) to "13.2 MB",
                                    stringResource(R.string.ai_spec_license) to "MIT (OpenCV Zoo / InsightFace)"
                                ),
                                links = listOf(
                                    ModelLinkItem("InsightFace ONNX (HF)", "https://huggingface.co/deepghs/insightface"),
                                    ModelLinkItem("Model bundle (GitHub)", "https://github.com/Bn5prS/Photon_Gallery/releases/tag/models-v1")
                                ),
                                extraItems = listOf {
                                    SwitchSettingItem(
                                        title = stringResource(R.string.ai_face_include_videos_title),
                                        subtitle = stringResource(R.string.ai_face_include_videos_sub),
                                        icon = ImageVector.vectorResource(R.drawable.ic_ms_videocam),
                                        checked = faceScanVideosEnabled,
                                        onCheckedChange = { viewModel.setFaceScanVideosEnabled(it) }
                                    )
                                }
                            )

                            // ── Text in photos (PaddleOCR PP-OCRv5 Mobile) ──
                            AiEngineSettingsCard(
                                title = stringResource(R.string.ai_engine_text_title),
                                subtitle = stringResource(R.string.ai_engine_text_sub),
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_text_fields),
                                modelSizeText = "20.4 MB",
                                enabled = ocrIndexingEnabled,
                                downloaded = ocrModelDownloaded,
                                downloading = isOcrDownloading,
                                downloadProgress = ocrDownloadProgress,
                                isActive = isOcrRunning,
                                isQueued = false,
                                indexedCount = ocrIndexed,
                                totalCount = ocrTotal,
                                pendingCount = (ocrTotal - ocrIndexed).coerceAtLeast(0),
                                currentItemName = ocrProgressState.currentImageName,
                                onToggleEnabled = { viewModel.setOcrIndexingEnabled(!ocrIndexingEnabled) },
                                onStartDownload = { viewModel.startOcrModelDownload() },
                                onCancelDownload = { viewModel.cancelOcrModelDownload() },
                                onStartScan = { viewModel.startOcrIndexing() },
                                onPauseScan = { viewModel.stopOcrIndexing() },
                                onOpenOverflow = { activeAiEngineSheet = AiEngineSheetType.TEXT },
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

                            // ── Section Header: Photo viewer tools ──
                            Text(
                                text = stringResource(R.string.ai_section_viewer_tools),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp)
                                    .padding(start = 6.dp, top = 8.dp, bottom = 2.dp)
                            )

                            val isCutoutDownloading = cutoutModelDownloadWorkInfo?.state == WorkInfo.State.RUNNING ||
                                cutoutModelDownloadWorkInfo?.state == WorkInfo.State.ENQUEUED
                            val cutoutDownloadProgress = cutoutModelDownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0

                            // ── Subject Cutout & Stickers (RMBG-1.4) ──
                            AiEngineSettingsCard(
                                title = stringResource(R.string.ai_engine_cutout_title),
                                subtitle = stringResource(R.string.ai_engine_cutout_sub),
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_auto_fix_high),
                                modelSizeText = "44 MB",
                                enabled = viewerSubjectCutoutEnabled,
                                downloaded = cutoutModelDownloaded,
                                downloading = isCutoutDownloading,
                                downloadProgress = cutoutDownloadProgress,
                                isActive = false,
                                isQueued = false,
                                indexedCount = 0,
                                totalCount = 0,
                                pendingCount = 0,
                                currentItemName = null,
                                onToggleEnabled = { viewModel.setViewerSubjectCutoutEnabled(!viewerSubjectCutoutEnabled) },
                                onStartDownload = { viewModel.startCutoutModelDownload() },
                                onCancelDownload = { viewModel.cancelCutoutModelDownload() },
                                onStartScan = {},
                                onPauseScan = {},
                                onOpenOverflow = { activeAiEngineSheet = AiEngineSheetType.CUTOUT },
                                specs = listOf(
                                    stringResource(R.string.ai_spec_architecture) to "BriaAI RMBG-1.4 (1024×1024 Matte)",
                                    stringResource(R.string.ai_spec_size) to "44 MB",
                                    stringResource(R.string.ai_spec_license) to "BriaAI Non-Commercial"
                                ),
                                links = listOf(
                                    ModelLinkItem("RMBG-1.4 ONNX (HF)", "https://huggingface.co/briaai/RMBG-1.4")
                                ),
                                showIndexingProgress = false,
                                onDemandStatusText = stringResource(
                                    if (viewerSubjectCutoutEnabled) R.string.ai_cutout_ready_status
                                    else R.string.ai_cutout_paused_status
                                )
                            )

                            SettingsGroupCard(
                                items = listOf(
                                    {
                                        SwitchSettingItem(
                                            title = stringResource(R.string.setting_viewer_text_selection_title),
                                            subtitle = stringResource(R.string.setting_viewer_text_selection_sub),
                                            icon = ImageVector.vectorResource(R.drawable.ic_ms_text_fields),
                                            checked = viewerTextSelectionEnabled,
                                            onCheckedChange = { viewModel.setViewerTextSelectionEnabled(it) }
                                        )
                                    }
                                )
                            )
                        }

                        "Privacy & Security" -> {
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
                                                    activeAppLockDialogMode = com.inferno.gallery.ui.components.AppLockDialogMode.SETUP
                                                }
                                            } else {
                                                if (appLockAuthManager.isPinConfigured(context)) {
                                                    activeAppLockDialogMode = com.inferno.gallery.ui.components.AppLockDialogMode.VERIFY_TO_DISABLE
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
                                                    com.inferno.gallery.ui.components.AppLockDialogMode.VERIFY_TO_ENABLE_BIOMETRIC
                                                } else {
                                                    com.inferno.gallery.ui.components.AppLockDialogMode.VERIFY_TO_DISABLE_BIOMETRIC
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
                                            activeAppLockDialogMode = com.inferno.gallery.ui.components.AppLockDialogMode.CHANGE_PIN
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
                                            onClick = { onActiveSectionChange("Excluded Folders") }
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
                                com.inferno.gallery.ui.components.AppLockPinFlowDialog(
                                    mode = dialogMode,
                                    authManager = appLockAuthManager,
                                    onSuccess = {
                                        when (dialogMode) {
                                            com.inferno.gallery.ui.components.AppLockDialogMode.SETUP -> {
                                                viewModel.setAppLockEnabled(true)
                                            }
                                            com.inferno.gallery.ui.components.AppLockDialogMode.CHANGE_PIN -> {
                                                // PIN saved inside dialog
                                            }
                                            com.inferno.gallery.ui.components.AppLockDialogMode.VERIFY_TO_DISABLE -> {
                                                viewModel.setAppLockEnabled(false)
                                            }
                                            com.inferno.gallery.ui.components.AppLockDialogMode.VERIFY_TO_ENABLE_BIOMETRIC -> {
                                                viewModel.setAppLockBiometricEnabled(true)
                                            }
                                            com.inferno.gallery.ui.components.AppLockDialogMode.VERIFY_TO_DISABLE_BIOMETRIC -> {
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

                        "Excluded Folders" -> {
                            val excludedFolders by galleryViewModel.excludedFolders.collectAsState()
                            val excludedPathRules by galleryViewModel.excludedPathRules.collectAsState()
                            val folderTreeNodes by galleryViewModel.folderTreeNodes.collectAsState()
                            var expandedRoots by remember { mutableStateOf(emptySet<String>()) }

                            val systemFolderPickerLauncher = rememberLauncherForActivityResult(
                                contract = ActivityResultContracts.OpenDocumentTree()
                            ) { treeUri ->
                                if (treeUri != null) {
                                    val docId = runCatching {
                                        android.provider.DocumentsContract.getTreeDocumentId(treeUri)
                                    }.getOrNull()
                                    val resolvedPath = com.inferno.gallery.data.ExcludedFolderMatcher.treeDocumentIdToPath(docId)
                                    if (!resolvedPath.isNullOrBlank()) {
                                        galleryViewModel.addExcludedPathRule(resolvedPath, includeSubfolders = true)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            resources.getString(R.string.excluded_pick_system_folder_sub),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }

                            SettingsGroupCard(
                                title = stringResource(R.string.setting_folder_visibility_title),
                                items = listOf(
                                    {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.setting_excluded_folders_desc),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            androidx.compose.material3.FilledTonalButton(
                                                onClick = { systemFolderPickerLauncher.launch(null) },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(
                                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(stringResource(R.string.excluded_pick_system_folder))
                                            }
                                        }
                                    }
                                )
                            )

                            val treeKnownPaths = remember(folderTreeNodes) {
                                buildSet {
                                    folderTreeNodes.forEach { root ->
                                        add(root.path)
                                        root.children.forEach { add(it.path) }
                                    }
                                }
                            }
                            val customPathRules = remember(excludedPathRules, treeKnownPaths) {
                                excludedPathRules.filter {
                                    com.inferno.gallery.data.ExcludedFolderMatcher.normalizePath(it.path) !in treeKnownPaths
                                }
                            }

                            if (customPathRules.isNotEmpty()) {
                                val customItems = customPathRules.map { rule ->
                                    val displayPath = com.inferno.gallery.data.ExcludedFolderMatcher.displayLabelForPath(rule.path)
                                    val item: @Composable () -> Unit = {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Icon(
                                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "$displayPath/",
                                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = stringResource(
                                                            if (rule.includeSubfolders) R.string.excluded_include_subfolders
                                                            else R.string.excluded_direct_files_only
                                                        ),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { galleryViewModel.removeExcludedPathRule(rule.path) }
                                                ) {
                                                    Icon(
                                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                                        contentDescription = stringResource(R.string.action_remove),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.excluded_include_subfolders),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Switch(
                                                    checked = rule.includeSubfolders,
                                                    onCheckedChange = { galleryViewModel.toggleExcludedPathSubfolders(rule.path) }
                                                )
                                            }
                                        }
                                    }
                                    item
                                }
                                SettingsGroupCard(
                                    title = stringResource(R.string.excluded_folder_paths_title),
                                    items = customItems
                                )
                            }

                            if (folderTreeNodes.isEmpty()) {
                                SettingsGroupCard(
                                    items = listOf(
                                        {
                                            SettingsRow(
                                                title = stringResource(R.string.setting_no_folders_found),
                                                subtitle = stringResource(R.string.setting_no_folders_found_sub)
                                            )
                                        }
                                    )
                                )
                            } else {
                                val treeItems = folderTreeNodes.map { node ->
                                    val rootRule = excludedPathRules.firstOrNull {
                                        com.inferno.gallery.data.ExcludedFolderMatcher.normalizePath(it.path) == node.path
                                    }
                                    val isRootExcluded = rootRule != null
                                    val rootIncludeSub = rootRule?.includeSubfolders ?: true
                                    val rootLeafName = node.path.substringAfterLast('/')
                                    val isLegacyRootExcluded = node.children.isEmpty() && excludedFolders.contains(rootLeafName)
                                    val isExpanded = node.path in expandedRoots

                                    val item: @Composable () -> Unit = {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(enabled = node.children.isNotEmpty()) {
                                                        expandedRoots = if (isExpanded) expandedRoots - node.path else expandedRoots + node.path
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                if (node.children.isNotEmpty()) {
                                                    Icon(
                                                        imageVector = ImageVector.vectorResource(
                                                            if (isExpanded) R.drawable.ic_ms_keyboard_arrow_up else R.drawable.ic_ms_keyboard_arrow_down
                                                        ),
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                } else {
                                                    Spacer(modifier = Modifier.width(20.dp))
                                                }
                                                Icon(
                                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                                                    contentDescription = null,
                                                    tint = if (isRootExcluded || isLegacyRootExcluded) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Text(
                                                        text = node.displayName,
                                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (node.subfolderCount > 0) {
                                                            stringResource(R.string.excluded_folder_tree_sub, node.subfolderCount, node.itemCount)
                                                        } else {
                                                            stringResource(R.string.excluded_folder_items_sub, node.itemCount)
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (isRootExcluded && node.children.isNotEmpty()) {
                                                        Surface(
                                                            shape = ShapeFull,
                                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier
                                                                .padding(top = 2.dp)
                                                                .clip(ShapeFull)
                                                                .clickable { galleryViewModel.toggleExcludedPathSubfolders(node.path) }
                                                        ) {
                                                            Text(
                                                                text = stringResource(
                                                                    if (rootIncludeSub) R.string.excluded_include_subfolders
                                                                    else R.string.excluded_direct_files_only
                                                                ),
                                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Switch(
                                                    checked = isRootExcluded || isLegacyRootExcluded,
                                                    onCheckedChange = { checked ->
                                                        if (checked) {
                                                            galleryViewModel.addExcludedPathRule(node.path, includeSubfolders = true)
                                                        } else {
                                                            if (isRootExcluded) galleryViewModel.removeExcludedPathRule(node.path)
                                                            if (isLegacyRootExcluded) galleryViewModel.toggleExcludedFolder(rootLeafName)
                                                        }
                                                    }
                                                )
                                            }

                                            if (isExpanded && node.children.isNotEmpty()) {
                                                node.children.forEach { child ->
                                                    val childLeafName = child.path.substringAfterLast('/')
                                                    val isChildPathExcluded = excludedPathRules.any {
                                                        com.inferno.gallery.data.ExcludedFolderMatcher.normalizePath(it.path) == child.path
                                                    }
                                                    val isLegacyChildExcluded = excludedFolders.contains(childLeafName)
                                                    val lockedByParent = isRootExcluded && rootIncludeSub
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(start = 46.dp, end = 14.dp, top = 6.dp, bottom = 8.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = child.displayName,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = stringResource(R.string.excluded_folder_items_sub, child.itemCount),
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                        Switch(
                                                            checked = lockedByParent || isChildPathExcluded || isLegacyChildExcluded,
                                                            enabled = !lockedByParent,
                                                            onCheckedChange = { checked ->
                                                                if (checked) {
                                                                    galleryViewModel.addExcludedPathRule(child.path, includeSubfolders = true)
                                                                } else {
                                                                    if (isChildPathExcluded) galleryViewModel.removeExcludedPathRule(child.path)
                                                                    if (isLegacyChildExcluded) galleryViewModel.toggleExcludedFolder(childLeafName)
                                                                }
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    item
                                }

                                SettingsGroupCard(
                                    title = stringResource(R.string.excluded_browse_folders_title),
                                    items = treeItems
                                )
                            }

                            val treeLeafNames = remember(folderTreeNodes) {
                                buildSet {
                                    folderTreeNodes.forEach { root ->
                                        add(root.path.substringAfterLast('/'))
                                        root.children.forEach { add(it.path.substringAfterLast('/')) }
                                    }
                                }
                            }
                            val remainingLegacyExcluded = remember(excludedFolders, treeLeafNames) {
                                excludedFolders.filter { it !in treeLeafNames }.sorted()
                            }
                            if (remainingLegacyExcluded.isNotEmpty()) {
                                val legacyItems = remainingLegacyExcluded.map { folderName ->
                                    val item: @Composable () -> Unit = {
                                        SettingsRow(
                                            title = folderName,
                                            icon = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                                            iconTint = MaterialTheme.colorScheme.primary,
                                            trailing = {
                                                Switch(
                                                    checked = true,
                                                    onCheckedChange = { galleryViewModel.toggleExcludedFolder(folderName) }
                                                )
                                            }
                                        )
                                    }
                                    item
                                }
                                SettingsGroupCard(
                                    title = if (remainingLegacyExcluded.size == 1) {
                                        stringResource(R.string.excluded_folders_count_one)
                                    } else {
                                        stringResource(R.string.excluded_folders_count_many, remainingLegacyExcluded.size)
                                    },
                                    items = legacyItems
                                )
                            }
                        }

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
                                is com.inferno.gallery.update.UpdateState.UpdateAvailable -> state.info
                                is com.inferno.gallery.update.UpdateState.ReadyToInstall -> state.info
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

// ── Connected Segmented Card Components ────────────────────────────────────────

private data class CategoryItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val containerColor: Color,
    val iconColor: Color,
    val section: String
)


private data class ModelSpecItem(
    val text: String,
    val icon: ImageVector? = null
)

private data class ModelLinkItem(
    val label: String,
    val url: String,
    val icon: ImageVector? = null
)

private enum class AiEngineSheetType { TEXT, FACES, VISUAL, CUTOUT, GEMMA2 }

private data class AiEngineSheetSpec(
    val title: String,
    val modelName: String,
    val isBusy: Boolean,
    val primaryActionLabel: String?,
    val onPrimaryAction: (() -> Unit)?,
    val secondaryActionLabel: String?,
    val onSecondaryAction: (() -> Unit)?,
    val deleteActionLabel: String,
    val onDeleteAction: () -> Unit,
    val specs: List<Pair<String, String>>,
    val links: List<ModelLinkItem>
)

@Composable
private fun AiEngineSettingsCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modelSizeText: String,
    enabled: Boolean,
    downloaded: Boolean,
    downloading: Boolean,
    downloadProgress: Int,
    isActive: Boolean,
    isQueued: Boolean,
    indexedCount: Int,
    totalCount: Int,
    pendingCount: Int,
    currentItemName: String?,
    onToggleEnabled: () -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onStartScan: () -> Unit,
    onPauseScan: () -> Unit,
    onOpenOverflow: () -> Unit,
    specs: List<Pair<String, String>>,
    links: List<ModelLinkItem>,
    extraItems: List<@Composable () -> Unit> = emptyList(),
    showIndexingProgress: Boolean = true,
    onDemandStatusText: String? = null
) {
    val numberFormat = remember { java.text.NumberFormat.getIntegerInstance() }
    var specsExpanded by remember { mutableStateOf(false) }

    val cardItems = mutableListOf<@Composable () -> Unit>()

    if (!downloaded && !downloading) {
        // Needs setup: top row with ⓘ trigger + bottom row with Specifications toggle & Download (size)
        cardItems.add {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { specsExpanded = !specsExpanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { specsExpanded = !specsExpanded },
                    modifier = Modifier.size(36.dp)
                ) {
                    Surface(
                        shape = ShapeFull,
                        color = if (specsExpanded) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        contentColor = if (specsExpanded) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_info),
                                contentDescription = stringResource(R.string.ai_sheet_specifications),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        cardItems.add {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AnimatedVisibility(
                    visible = specsExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    AiSpecsCardContent(specs = specs, links = links)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = ShapeFull,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        onClick = { specsExpanded = !specsExpanded }
                    ) {
                        Text(
                            text = stringResource(
                                if (specsExpanded) R.string.ai_btn_hide_specs
                                else R.string.ai_btn_specs
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    Button(
                        onClick = onStartDownload,
                        shape = ShapeFull,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.ai_btn_download_with_size, modelSizeText),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    } else {
        // Downloaded or Downloading: single master switch top segment + progress & clean right-aligned action bottom segment
        cardItems.add {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleEnabled)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = null,
                    thumbContent = {
                        Icon(
                            imageVector = ImageVector.vectorResource(
                                if (enabled) R.drawable.ic_ms_check else R.drawable.ic_ms_close
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize)
                        )
                    }
                )
            }
        }

        cardItems.add {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (downloading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.ai_status_downloading),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${downloadProgress.coerceIn(0, 100)}%",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    LinearProgressIndicator(
                        progress = { (downloadProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = ShapeFull,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            onClick = onCancelDownload
                        ) {
                            Text(
                                text = stringResource(R.string.action_cancel),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                } else if (!showIndexingProgress) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = onDemandStatusText ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onOpenOverflow,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_more_vert),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    val progressFraction = if (totalCount > 0) {
                        (indexedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val pctInt = (progressFraction * 100f).toInt().coerceIn(0, 100)
                    val countSummaryText = if (totalCount > 0) {
                        "${numberFormat.format(indexedCount)} / ${numberFormat.format(totalCount)} · $pctInt%"
                    } else {
                        "$pctInt%"
                    }
                    val statusLineText = when {
                        !enabled -> stringResource(R.string.ai_auto_index_paused)
                        isActive && !currentItemName.isNullOrBlank() -> stringResource(R.string.ai_scanning_file, currentItemName)
                        isActive -> stringResource(R.string.ai_status_scanning)
                        isQueued -> stringResource(R.string.ai_scan_scheduled, pendingCount)
                        totalCount > 0 && indexedCount >= totalCount -> stringResource(R.string.ai_all_items_indexed)
                        pendingCount > 0 -> stringResource(R.string.ai_items_queued, pendingCount)
                        else -> stringResource(R.string.ai_index_coverage)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusLineText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = if (isActive && !currentItemName.isNullOrBlank()) 1 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = countSummaryText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isActive || isQueued) {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                onClick = onPauseScan
                            ) {
                                Text(
                                    text = stringResource(R.string.ai_btn_pause),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        } else {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                onClick = onStartScan
                            ) {
                                Text(
                                    text = stringResource(
                                        if (pendingCount > 0 || indexedCount < totalCount) R.string.ai_btn_scan_now
                                        else R.string.ai_btn_check_new
                                    ),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = onOpenOverflow,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_more_vert),
                                contentDescription = stringResource(R.string.action_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
        if (downloaded && !downloading && extraItems.isNotEmpty()) {
            cardItems.addAll(extraItems)
        }
    }

    SettingsGroupCard(items = cardItems)
}

@Composable
private fun AiSpecsCardContent(
    specs: List<Pair<String, String>>,
    links: List<ModelLinkItem>
) {
    val uriHandler = LocalUriHandler.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.ai_sheet_specifications),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                specs.forEach { (label, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = value,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (links.isNotEmpty()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    links.forEach { link ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { uriHandler.openUri(link.url) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = link.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_open_in_new),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiPrivacyModalSheet(
    storageSummaryText: String,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = ShapeEdgeTop,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_shield_lock),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = stringResource(R.string.ai_privacy_sheet_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.ai_privacy_sheet_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = stringResource(R.string.ai_privacy_sheet_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.ai_privacy_sheet_storage_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = storageSummaryText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Button(
                onClick = onDismiss,
                shape = ShapeFull,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_done))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiEngineOverflowModalSheet(
    spec: AiEngineSheetSpec,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = ShapeEdgeTop,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = spec.modelName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!spec.isBusy && (spec.primaryActionLabel != null || spec.secondaryActionLabel != null)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (spec.primaryActionLabel != null && spec.onPrimaryAction != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        spec.onPrimaryAction()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_refresh),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = spec.primaryActionLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (spec.secondaryActionLabel != null && spec.onSecondaryAction != null) {
                            if (spec.primaryActionLabel != null) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        spec.onSecondaryAction.invoke()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_cleaning_services),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = spec.secondaryActionLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    spec.onDeleteAction()
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = spec.deleteActionLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            AiSpecsCardContent(specs = spec.specs, links = spec.links)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VisualSearchDualEngineCard(
    masterEnabled: Boolean,
    gemma2Selected: Boolean,
    onToggleMaster: () -> Unit,
    onSelectBackend: (com.inferno.gallery.data.SmartSearchBackend) -> Unit,
    clipDownloaded: Boolean,
    clipDownloading: Boolean,
    clipDownloadProgress: Int,
    clipIndexedCount: Int,
    clipTotalCount: Int,
    clipPendingCount: Int,
    gemma2Downloaded: Boolean,
    gemma2Downloading: Boolean,
    gemma2DownloadProgress: Int,
    gemma2IndexedCount: Int,
    gemma2TotalCount: Int,
    gemma2PendingCount: Int,
    isIndexing: Boolean,
    currentItemName: String?,
    onStartClipDownload: () -> Unit,
    onCancelClipDownload: () -> Unit,
    onStartGemma2Download: () -> Unit,
    onCancelGemma2Download: () -> Unit,
    onStartScan: () -> Unit,
    onPauseScan: () -> Unit,
    onOpenManageModels: () -> Unit,
    onOpenSpecs: () -> Unit
) {
    val numberFormat = remember { java.text.NumberFormat.getIntegerInstance() }
    val selectedDownloaded = if (gemma2Selected) gemma2Downloaded else clipDownloaded
    val selectedDownloading = if (gemma2Selected) gemma2Downloading else clipDownloading
    val selectedDownloadProgress = if (gemma2Selected) gemma2DownloadProgress else clipDownloadProgress
    val selectedIndexed = if (gemma2Selected) gemma2IndexedCount else clipIndexedCount
    val selectedTotal = if (gemma2Selected) gemma2TotalCount else clipTotalCount
    val selectedPending = if (gemma2Selected) gemma2PendingCount else clipPendingCount
    val selectedSizeText = if (gemma2Selected) "505 MB" else "386 MB"

    val headerSubtitle = when {
        selectedDownloading -> stringResource(
            if (gemma2Selected) R.string.ai_visual_gemma2_short else R.string.ai_visual_clip_short
        ) + " · ${selectedDownloadProgress.coerceIn(0, 100)}%"
        !masterEnabled -> stringResource(R.string.ai_visual_off_sub)
        gemma2Selected -> stringResource(R.string.ai_visual_active_gemma2)
        else -> stringResource(R.string.ai_visual_active_clip)
    }

    SettingsGroupCard(
        items = listOf(
            {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header row with master switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (masterEnabled) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = if (masterEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_search_sparkle),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ai_engine_visual_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = headerSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = masterEnabled,
                            onCheckedChange = { onToggleMaster() }
                        )
                    }

                    // 2-Model Mutually Exclusive Pill Selector (spacious 2-line layout)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                Triple(
                                    com.inferno.gallery.data.SmartSearchBackend.MOBILECLIP2,
                                    stringResource(R.string.ai_visual_clip_short),
                                    stringResource(R.string.ai_visual_clip_meta)
                                ),
                                Triple(
                                    com.inferno.gallery.data.SmartSearchBackend.EMBEDDING_GEMMA2,
                                    stringResource(R.string.ai_visual_gemma2_short),
                                    stringResource(R.string.ai_visual_gemma2_meta)
                                )
                            ).forEach { (backend, title, meta) ->
                                val isSelected = if (backend == com.inferno.gallery.data.SmartSearchBackend.EMBEDDING_GEMMA2) {
                                    gemma2Selected
                                } else {
                                    !gemma2Selected
                                }
                                Surface(
                                    onClick = { onSelectBackend(backend) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2
                                        )
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 2
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // State Body for the Selected Engine
                    when {
                        selectedDownloading -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = stringResource(R.string.viewer_cutout_sheet_downloading),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${selectedDownloadProgress.coerceIn(0, 100)}%",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (selectedDownloadProgress.coerceIn(0, 100)) / 100f },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(ShapeFull)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = onOpenManageModels) {
                                    Text(stringResource(R.string.ai_visual_manage_models))
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (gemma2Selected) onCancelGemma2Download() else onCancelClipDownload()
                                    }
                                ) {
                                    Text(stringResource(android.R.string.cancel))
                                }
                            }
                        }

                        !selectedDownloaded -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(
                                        if (gemma2Selected) R.string.ai_visual_gemma2_dl_hint
                                        else R.string.ai_visual_clip_dl_hint
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = onOpenSpecs) {
                                    Text(stringResource(R.string.ai_sheet_specifications))
                                }
                                Button(
                                    onClick = {
                                        if (gemma2Selected) onStartGemma2Download() else onStartClipDownload()
                                    }
                                ) {
                                    Text("Download ($selectedSizeText)")
                                }
                            }
                        }

                        !masterEnabled -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.ai_visual_off_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = onOpenManageModels) {
                                    Text(stringResource(R.string.ai_visual_manage_models))
                                }
                                Text(
                                    text = "${numberFormat.format(selectedIndexed)} / ${numberFormat.format(selectedTotal)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        else -> {
                            val pct = if (selectedTotal > 0) {
                                ((selectedIndexed.toFloat() / selectedTotal.toFloat()) * 100f).toInt().coerceIn(0, 100)
                            } else 0
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${numberFormat.format(selectedIndexed)} / ${numberFormat.format(selectedTotal)} indexed",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (isIndexing) "$pct%" else "${numberFormat.format(selectedPending)} pending",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = if (isIndexing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = {
                                            if (selectedTotal > 0) (selectedIndexed.toFloat() / selectedTotal.toFloat()).coerceIn(0f, 1f)
                                            else 0f
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(ShapeFull)
                                    )
                                    if (isIndexing && !currentItemName.isNullOrBlank()) {
                                        Text(
                                            text = currentItemName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = onOpenManageModels) {
                                    Text(stringResource(R.string.ai_visual_manage_models))
                                }
                                if (isIndexing) {
                                    OutlinedButton(onClick = onPauseScan) {
                                        Text("Pause")
                                    }
                                } else {
                                    Button(onClick = onStartScan) {
                                        Text(
                                            if (selectedPending == 0 && selectedTotal > 0) {
                                                stringResource(R.string.ai_visual_rescan)
                                            } else {
                                                "Scan"
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VisualSearchManageModelsSheet(
    smartSearchEnabled: Boolean,
    gemma2Selected: Boolean,
    totalCount: Int,
    clipDownloaded: Boolean,
    clipDownloading: Boolean,
    clipDownloadProgress: Int,
    clipIndexedCount: Int,
    gemma2Downloaded: Boolean,
    gemma2Downloading: Boolean,
    gemma2DownloadProgress: Int,
    gemma2IndexedCount: Int,
    isIndexing: Boolean,
    onSelectBackend: (com.inferno.gallery.data.SmartSearchBackend) -> Unit,
    onStartClipDownload: () -> Unit,
    onCancelClipDownload: () -> Unit,
    onClearClipIndex: () -> Unit,
    onDeleteClipModel: () -> Unit,
    onOpenClipSpecs: () -> Unit,
    onStartGemma2Download: () -> Unit,
    onCancelGemma2Download: () -> Unit,
    onClearGemma2Index: () -> Unit,
    onDeleteGemma2Model: () -> Unit,
    onOpenGemma2Specs: () -> Unit,
    onDismiss: () -> Unit
) {
    val numberFormat = remember { java.text.NumberFormat.getIntegerInstance() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = ShapeEdgeTop,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = stringResource(R.string.ai_visual_manage_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.ai_visual_manage_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            VisualModelManageRow(
                name = "MobileCLIP2-S2",
                meta = if (clipDownloaded) {
                    "386 MB · ${numberFormat.format(clipIndexedCount)} / ${numberFormat.format(totalCount)} indexed"
                } else {
                    "386 MB · Fast English & scene search"
                },
                isActive = smartSearchEnabled && !gemma2Selected,
                downloaded = clipDownloaded,
                downloading = clipDownloading,
                downloadProgress = clipDownloadProgress,
                busy = isIndexing && !gemma2Selected,
                onSelect = { onSelectBackend(com.inferno.gallery.data.SmartSearchBackend.MOBILECLIP2) },
                onDownload = onStartClipDownload,
                onCancelDownload = onCancelClipDownload,
                onClearIndex = onClearClipIndex,
                onDeleteModel = onDeleteClipModel,
                onOpenSpecs = onOpenClipSpecs
            )

            VisualModelManageRow(
                name = "EmbeddingGemma-2 q4",
                meta = if (gemma2Downloaded) {
                    "505 MB · ${numberFormat.format(gemma2IndexedCount)} / ${numberFormat.format(totalCount)} indexed"
                } else {
                    "505 MB · Multilingual + Video & Audio"
                },
                isActive = smartSearchEnabled && gemma2Selected,
                downloaded = gemma2Downloaded,
                downloading = gemma2Downloading,
                downloadProgress = gemma2DownloadProgress,
                busy = isIndexing && gemma2Selected,
                onSelect = { onSelectBackend(com.inferno.gallery.data.SmartSearchBackend.EMBEDDING_GEMMA2) },
                onDownload = onStartGemma2Download,
                onCancelDownload = onCancelGemma2Download,
                onClearIndex = onClearGemma2Index,
                onDeleteModel = onDeleteGemma2Model,
                onOpenSpecs = onOpenGemma2Specs
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisualModelManageRow(
    name: String,
    meta: String,
    isActive: Boolean,
    downloaded: Boolean,
    downloading: Boolean,
    downloadProgress: Int,
    busy: Boolean,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onClearIndex: () -> Unit,
    onDeleteModel: () -> Unit,
    onOpenSpecs: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = ShapeFull,
                            color = if (isActive) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = stringResource(
                                    when {
                                        isActive -> R.string.ai_visual_active_badge
                                        downloaded -> R.string.ai_visual_standby_badge
                                        else -> R.string.ai_visual_not_downloaded
                                    }
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenSpecs, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_info),
                        contentDescription = stringResource(R.string.ai_sheet_specifications),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            when {
                downloading -> {
                    OutlinedButton(onClick = onCancelDownload, modifier = Modifier.fillMaxWidth()) {
                        Text("Cancel (${downloadProgress.coerceIn(0, 100)}%)", maxLines = 1)
                    }
                }
                !downloaded -> {
                    Button(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                        Text("Download", maxLines = 1)
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!isActive) {
                            Button(onClick = onSelect, modifier = Modifier.fillMaxWidth()) {
                                Text("Use this model", maxLines = 1)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onClearIndex,
                                enabled = !busy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Clear index", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onDeleteModel,
                                enabled = !busy,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Delete", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelMetadataPanel(
    specs: List<ModelSpecItem>,
    links: List<ModelLinkItem>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Specifications Chips
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            specs.forEach { spec ->
                ModelSpecChip(
                    text = spec.text,
                    icon = spec.icon,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Upstream & Runtime Links
        if (links.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                links.forEach { link ->
                    ModelLinkChip(
                        label = link.label,
                        url = link.url,
                        icon = link.icon
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelSpecChip(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp
                )
            )
        }
    }
}

@Composable
private fun ModelLinkChip(
    label: String,
    url: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val uriHandler = LocalUriHandler.current
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                uriHandler.openUri(url)
            },
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
        contentColor = MaterialTheme.colorScheme.primary,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(11.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp
                ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_open_in_new),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                modifier = Modifier.size(10.dp)
            )
        }
    }
}

/**
 * Container for a group of settings items rendered in the connected segmented card style:
 * 2dp gap between items, with outer corners rounded to 16dp and intermediate corners rounded to 4dp.
 */
@Composable
fun SettingsGroupCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    items: List<@Composable () -> Unit>
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp, bottom = 2.dp)
    ) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
            )
        }

        PhotonConnectedCardGroup(
            modifier = Modifier.fillMaxWidth()
        ) {
            items.forEachIndexed { index, itemContent ->
                PhotonConnectedCardWrapper(
                    index = index,
                    count = items.size,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    itemContent()
                }
            }
        }
    }
}

/**
 * Connected segmented settings category row for root screen.
 */
@Composable
private fun SettingsCategoryRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                }
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = iconContainerColor,
            modifier = Modifier.size(42.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Standard segmented settings row: leading icon, title + optional supporting text, and an optional trailing control.
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(
                if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = subtitleColor
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun SwitchSettingItem(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        iconTint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        titleColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        enabled = enabled,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                thumbContent = {
                    Icon(
                        imageVector = if (checked) ImageVector.vectorResource(R.drawable.ic_ms_check) else ImageVector.vectorResource(R.drawable.ic_ms_close),
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize)
                    )
                }
            )
        }
    )
}

@Composable
fun FontScaleSettingItem(
    fontScale: Float,
    onFontScaleChange: (Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sliderPosition by remember(fontScale) { mutableFloatStateOf(fontScale) }
    val percentage = (sliderPosition * 100).roundToInt()
    val scaleLabel = when {
        percentage <= 75 -> stringResource(R.string.font_scale_compact)
        percentage <= 90 -> stringResource(R.string.font_scale_small)
        percentage <= 105 -> stringResource(R.string.font_scale_default)
        percentage <= 120 -> stringResource(R.string.font_scale_medium)
        percentage <= 135 -> stringResource(R.string.font_scale_large)
        else -> stringResource(R.string.font_scale_extra_large)
    }

    val haptic = LocalHapticFeedback.current
    val currentDensity = LocalDensity.current
    val baseFontScale = if (fontScale > 0.01f) currentDensity.fontScale / fontScale else currentDensity.fontScale
    val previewDensity = remember(currentDensity.density, baseFontScale, sliderPosition) {
        Density(
            density = currentDensity.density,
            fontScale = baseFontScale * sliderPosition
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        // 1. Header with Title & Badge / Reset Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.setting_font_scale_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.setting_font_scale_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = stringResource(R.string.font_scale_badge, percentage, scaleLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                AnimatedVisibility(
                    visible = percentage != 100,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut()
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            sliderPosition = 1.0f
                            onReset()
                        },
                        modifier = Modifier.size(32.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_refresh),
                            contentDescription = stringResource(R.string.font_scale_reset_cd),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2. Live Preview Card (dynamically reacts to sliderPosition in real time)
        CompositionLocalProvider(LocalDensity provides previewDensity) {
            Surface(
                shape = ShapeMedium,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.setting_live_typography_preview),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.setting_live_typography_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.font_scale_preview_meta),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 3. Slider controls with - / + nudge buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val prev = ((sliderPosition - 0.05f) * 20f).roundToInt() / 20f
                    val clamped = prev.coerceIn(0.70f, 1.50f)
                    sliderPosition = clamped
                    onFontScaleChange(clamped)
                },
                enabled = sliderPosition > 0.705f,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_remove),
                    contentDescription = stringResource(R.string.font_scale_decrease_cd),
                    tint = if (sliderPosition > 0.705f) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            Slider(
                value = sliderPosition.coerceIn(0.70f, 1.50f),
                onValueChange = { newValue ->
                    val snapped = ((newValue * 20f).roundToInt() / 20f).coerceIn(0.70f, 1.50f)
                    sliderPosition = snapped
                },
                onValueChangeFinished = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onFontScaleChange(sliderPosition)
                },
                valueRange = 0.70f..1.50f,
                steps = 15,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            )

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val next = ((sliderPosition + 0.05f) * 20f).roundToInt() / 20f
                    val clamped = next.coerceIn(0.70f, 1.50f)
                    sliderPosition = clamped
                    onFontScaleChange(clamped)
                },
                enabled = sliderPosition < 1.495f,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_add),
                    contentDescription = stringResource(R.string.font_scale_increase_cd),
                    tint = if (sliderPosition < 1.495f) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // 4. Tick Labels Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.font_scale_tick_70),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.font_scale_tick_100),
                style = MaterialTheme.typography.labelSmall,
                color = if (percentage == 100) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (percentage == 100) FontWeight.Bold else FontWeight.Normal
            )
            Text(
                text = stringResource(R.string.font_scale_tick_150),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ClickableSettingItem(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    },
    onClick: () -> Unit
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        iconTint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        enabled = enabled,
        onClick = onClick,
        trailing = trailing
    )
}

@Composable
fun OpenSourceLicensesDialog(onDismiss: () -> Unit) {
    val licenses = listOf(
        "AndroidX & Jetpack Compose" to "Apache License 2.0 • Google LLC",
        "Coil 3 Image Loading" to "Apache License 2.0 • Coil Contributors",
        "Room Database" to "Apache License 2.0 • Google LLC",
        "ONNX Runtime" to "MIT License • Microsoft Corp.",
        "Apple MobileCLIP2-S2" to "MIT License • Apple / RuteNL",
        "MobileFaceNet" to "MIT License • InsightFace",
        "Roboto Flex & Google Sans Flex" to "SIL Open Font License 1.1 • Google LLC",
        "AndroidX WorkManager" to "Apache License 2.0 • Google LLC",
        "AndroidX Graphics Shapes" to "Apache License 2.0 • Google LLC",
        "AndroidX Biometric" to "Apache License 2.0 • Google LLC",
        "Media3 ExoPlayer" to "Apache License 2.0 • Google LLC",
        "osmdroid" to "Apache License 2.0 • osmdroid contributors",
        "PaddleOCR PP-OCRv5 Mobile" to "Apache License 2.0 • PaddlePaddle Authors",
        "OpenCV Zoo YuNet Face Detector" to "MIT License • Shiqi Yu & OpenCV Zoo",
        "Kotlin Coroutines & Flow" to "Apache License 2.0 • JetBrains"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.open_source_licenses), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.heightIn(max = 380.dp)
            ) {
                items(licenses) { (name, license) ->
                    Column {
                        Text(text = name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(text = license, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

// ── Timeline Layout Live Demo Preview Card ─────────────────────────────────────

@Composable
fun TimelineLayoutPreviewCard(
    layoutMode: com.inferno.gallery.data.TimelineLayoutMode,
    columns: Int,
    cornerRadius: Float,
    modifier: Modifier = Modifier
) {
    val visCols = columns.coerceIn(2, 8)
    val effectiveRadius = cornerRadius.coerceIn(0f, 16f)
    val radiusScale = if (visCols >= 7) 0.45f else 0.65f
    val targetPreviewRadius = (effectiveRadius * radiusScale).coerceIn(0f, 11f).dp
    val animatedTileRadius by animateDpAsState(
        targetValue = targetPreviewRadius,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "previewTileCorner"
    )
    val modeShort = stringResource(
        when (layoutMode) {
            com.inferno.gallery.data.TimelineLayoutMode.STANDARD_GRID -> R.string.layout_standard
            com.inferno.gallery.data.TimelineLayoutMode.EDITORIAL_MOSAIC -> R.string.layout_editorial_mosaic
        }
    )

    Surface(
        shape = RoundedCornerShape(17.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.today),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "${stringResource(R.string.layout_preview_cols_radius, visCols, effectiveRadius.toInt())} · $modeShort",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
            ) {
                AnimatedContent(
                    targetState = layoutMode,
                    transitionSpec = {
                        fadeIn(MotionTokens.snappySpring()) togetherWith fadeOut(MotionTokens.snappySpring())
                    },
                    label = "previewLayoutTransition"
                ) { mode ->
                    val tileGap = when {
                        visCols >= 7 -> 3.dp
                        visCols >= 5 -> 4.dp
                        else -> 5.dp
                    }
                    when (mode) {
                        com.inferno.gallery.data.TimelineLayoutMode.STANDARD_GRID -> {
                            val previewRows = when {
                                visCols >= 6 -> 3
                                visCols == 2 -> 1
                                else -> 2
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(tileGap)
                            ) {
                                repeat(previewRows) { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(tileGap)
                                    ) {
                                        repeat(visCols) { col ->
                                            val seed = row * visCols + col
                                            PreviewSceneArtworkTile(
                                                variant = seed % 4,
                                                cornerRadius = animatedTileRadius,
                                                isVideo = (seed == 1),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        com.inferno.gallery.data.TimelineLayoutMode.EDITORIAL_MOSAIC -> {
                            if (visCols == 2) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(118.dp),
                                    verticalArrangement = Arrangement.spacedBy(tileGap)
                                ) {
                                    PreviewSceneArtworkTile(
                                        variant = 0,
                                        cornerRadius = animatedTileRadius,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1.2f)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(tileGap)
                                    ) {
                                        PreviewSceneArtworkTile(
                                            variant = 1,
                                            cornerRadius = animatedTileRadius,
                                            isVideo = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                        PreviewSceneArtworkTile(
                                            variant = 2,
                                            cornerRadius = animatedTileRadius,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                }
                            } else {
                                val sideCols = (visCols - 2).coerceAtLeast(1)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(118.dp),
                                    horizontalArrangement = Arrangement.spacedBy(tileGap)
                                ) {
                                    PreviewSceneArtworkTile(
                                        variant = 0,
                                        cornerRadius = animatedTileRadius,
                                        modifier = Modifier
                                            .weight(2f)
                                            .fillMaxHeight()
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(sideCols.toFloat())
                                            .fillMaxHeight(),
                                        verticalArrangement = Arrangement.spacedBy(tileGap)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(tileGap)
                                        ) {
                                            repeat(sideCols) { col ->
                                                PreviewSceneArtworkTile(
                                                    variant = (col + 1) % 4,
                                                    cornerRadius = animatedTileRadius,
                                                    isVideo = (col == 0),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(tileGap)
                                        ) {
                                            repeat(sideCols) { col ->
                                                PreviewSceneArtworkTile(
                                                    variant = (col + 2) % 4,
                                                    cornerRadius = animatedTileRadius,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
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
        }
    }
}

/**
 * Draws a calm Material 3 tonal vector scene inside a live timeline preview tile so thumbnails
 * resemble real gallery content rather than flat labeled placeholder boxes.
 */
@Composable
private fun PreviewSceneArtworkTile(
    variant: Int,
    cornerRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    isVideo: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(cornerRadius.coerceAtLeast(0.dp))
    val warmAccent = androidx.compose.ui.graphics.lerp(colorScheme.tertiary, Color(0xFFE4C58F), 0.55f)

    Box(
        modifier = modifier.clip(shape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (variant) {
                0 -> {
                    drawRect(colorScheme.primaryContainer)
                    drawCircle(
                        color = warmAccent,
                        radius = minOf(w, h) * 0.14f,
                        center = Offset(w * 0.74f, h * 0.30f)
                    )
                    val peaks = Path().apply {
                        moveTo(0f, h)
                        lineTo(w * 0.28f, h * 0.48f)
                        lineTo(w * 0.54f, h * 0.76f)
                        lineTo(w * 0.74f, h * 0.54f)
                        lineTo(w, h)
                        close()
                    }
                    drawPath(peaks, color = colorScheme.primary.copy(alpha = 0.72f))
                }
                1 -> {
                    drawRect(colorScheme.tertiaryContainer)
                    drawCircle(
                        color = colorScheme.tertiary.copy(alpha = 0.78f),
                        radius = minOf(w, h) * 0.15f,
                        center = Offset(w * 0.5f, h * 0.40f)
                    )
                    val shoulders = Path().apply {
                        moveTo(w * 0.18f, h)
                        cubicTo(w * 0.26f, h * 0.66f, w * 0.74f, h * 0.66f, w * 0.82f, h)
                        close()
                    }
                    drawPath(shoulders, color = colorScheme.tertiary.copy(alpha = 0.48f))
                }
                2 -> {
                    drawRect(colorScheme.surfaceContainerHighest)
                    drawCircle(
                        color = colorScheme.primary.copy(alpha = 0.68f),
                        radius = minOf(w, h) * 0.09f,
                        center = Offset(w * 0.30f, h * 0.30f)
                    )
                    val hill = Path().apply {
                        moveTo(0f, h * 0.74f)
                        cubicTo(w * 0.34f, h * 0.52f, w * 0.68f, h * 0.66f, w, h * 0.48f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(hill, color = colorScheme.primary.copy(alpha = 0.44f))
                }
                else -> {
                    drawRect(colorScheme.secondaryContainer)
                    val ridge = Path().apply {
                        moveTo(0f, h)
                        lineTo(w * 0.42f, h * 0.48f)
                        lineTo(w * 0.76f, h * 0.72f)
                        lineTo(w, h * 0.54f)
                        lineTo(w, h)
                        close()
                    }
                    drawPath(ridge, color = colorScheme.onSecondaryContainer.copy(alpha = 0.26f))
                }
            }
        }

        if (isVideo) {
            Surface(
                shape = ShapeFull,
                color = colorScheme.surfaceContainerLowest.copy(alpha = 0.82f),
                contentColor = colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_play_arrow),
                    contentDescription = null,
                    modifier = Modifier
                        .size(12.dp)
                        .padding(1.5.dp)
                )
            }
        }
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
