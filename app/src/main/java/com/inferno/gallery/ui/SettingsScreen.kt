package com.inferno.gallery.ui

import com.inferno.gallery.data.model.ExifStripAction
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.SolidColor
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
    val showMemories by viewModel.showMemories.collectAsState()
    val memoriesDismissed by viewModel.memoriesDismissed.collectAsState()
    val memoriesCarouselStyle by viewModel.memoriesCarouselStyle.collectAsState()
    val pinnedAlbumsStyle by viewModel.pinnedAlbumsStyle.collectAsState()
    val isSystemDark = isSystemInDarkTheme()
    val dockStyle by viewModel.dockStyle.collectAsState()
    val showVideosInDock by viewModel.showVideosInDock.collectAsState()
    val showPillLabels by viewModel.showPillLabels.collectAsState()
    val defaultStartupTab by viewModel.defaultStartupTab.collectAsState()
    val timelineLayoutMode by viewModel.timelineLayoutMode.collectAsState()
    val photoStacksEnabled by viewModel.photoStacksEnabled.collectAsState()
    val restorableStackCount by galleryViewModel.restorableStackCount.collectAsState()
    val gridCellsCount by galleryViewModel.gridCellsCount.collectAsState()
    val thumbnailCornerRadius by viewModel.thumbnailCornerRadius.collectAsState()
    val ocrProgressState by viewModel.ocrProgress.collectAsState()
    val ocrIndexingEnabled by viewModel.ocrIndexingEnabled.collectAsState()
    val clipProgressState by viewModel.clipProgress.collectAsState()
    val modelDownloadWorkInfo by viewModel.modelDownloadWorkInfo.collectAsState(initial = null)
    val totalImagesCount by viewModel.totalImagesCount.collectAsState()
    val totalOcrImagesCount by viewModel.totalOcrImagesCount.collectAsState()
    val totalFaceImagesCount by viewModel.totalFaceImagesCount.collectAsState()
    val totalSmartSearchImagesCount by viewModel.totalSmartSearchImagesCount.collectAsState()
    val aiIndexingConfig by viewModel.aiIndexingConfig.collectAsState()
    val galleryExcludedFolders by viewModel.galleryExcludedFolders.collectAsState()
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
    val confirmDelete by viewModel.confirmDeleteEnabled.collectAsState()
    val autoCleanTrash by viewModel.autoCleanTrashEnabled.collectAsState()
    val autoCleanDays by viewModel.autoCleanTrashDays.collectAsState()
    val autoplayWithSound by viewModel.autoplayWithSoundEnabled.collectAsState()
    val autoCheckUpdates by viewModel.autoCheckUpdates.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val dateHeaderAlignment by viewModel.dateHeaderAlignment.collectAsState()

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
    var showRebuildOcrConfirm by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var currentLanguageTag by remember { mutableStateOf(getCurrentAppLanguageTag(context)) }
    var showCustomColorSheet by remember { mutableStateOf(false) }
    var showCuratedPalettesCard by remember { mutableStateOf(false) }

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
                        "Layout & Navigation" -> stringResource(R.string.category_layout_navigation)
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
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val section = activeSection
                if (section == null) {
                // ── Main Settings Categories View (Grouped Cards) ──────────────
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsGroupCard(
                        title = stringResource(R.string.category_theme_display),
                        items = listOf(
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
                                    title = stringResource(R.string.category_layout_navigation),
                                    subtitle = stringResource(R.string.settings_category_layout_sub),
                                    icon = ImageVector.vectorResource(R.drawable.ic_ms_tune),
                                    iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    iconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    onClick = { onActiveSectionChange("Layout & Navigation") }
                                )
                            }
                        )
                    )

                    SettingsGroupCard(
                        title = stringResource(R.string.category_general),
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
                                    title = stringResource(R.string.smart_search),
                                    subtitle = stringResource(R.string.settings_category_smart_search_sub),
                                    icon = ImageVector.vectorResource(R.drawable.ic_ms_auto_fix_high),
                                    iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    iconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    onClick = { onActiveSectionChange("Smart Search & OCR") }
                                )
                            }
                        )
                    )

                    SettingsGroupCard(
                        title = stringResource(R.string.category_security_privacy),
                        items = listOf(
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
                        title = stringResource(R.string.category_about),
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
                    Spacer(modifier = Modifier.height(28.dp))
                    Spacer(modifier = Modifier.navigationBarsPadding())
                }
            } else {
                // ── Sub-Screens (Connected Segmented Cards) ────────────────────
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (section) {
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

                        "Layout & Navigation" -> {
                            // ── Card 1: Timeline Grid & Memories ──
                            SettingsGroupCard(
                                title = stringResource(R.string.setting_timeline_grid_title),
                                items = buildList<@Composable () -> Unit> {
                                    add {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(16.dp)
                                        ) {
                                            // 1. Grid Style Selector
                                            Column {
                                                Text(
                                                    text = stringResource(R.string.setting_grid_style_title),
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = stringResource(R.string.setting_grid_style_sub),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.height(12.dp))

                                                SingleChoiceSegmentedButtonRow(
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    SegmentedButton(
                                                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                                        onClick = { viewModel.setTimelineLayoutMode(com.inferno.gallery.data.TimelineLayoutMode.STANDARD_GRID) },
                                                        selected = timelineLayoutMode == com.inferno.gallery.data.TimelineLayoutMode.STANDARD_GRID,
                                                        icon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_grid_view), contentDescription = null) },
                                                        label = { Text(stringResource(R.string.layout_standard), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                                                    )
                                                    SegmentedButton(
                                                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                                        onClick = { viewModel.setTimelineLayoutMode(com.inferno.gallery.data.TimelineLayoutMode.EDITORIAL_MOSAIC) },
                                                        selected = timelineLayoutMode == com.inferno.gallery.data.TimelineLayoutMode.EDITORIAL_MOSAIC,
                                                        icon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_dashboard), contentDescription = null) },
                                                        label = { Text(stringResource(R.string.layout_editorial_mosaic), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                                                    )
                                                }
                                            }

                                            // 2. Live Layout Preview
                                            TimelineLayoutPreviewCard(
                                                layoutMode = timelineLayoutMode,
                                                columns = gridCellsCount,
                                                cornerRadius = thumbnailCornerRadius
                                            )

                                            // 3. Grid Items per Row Slider
                                            Column {
                                                Row(
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column {
                                                        Text(text = stringResource(R.string.setting_grid_items_per_row), style = MaterialTheme.typography.bodyLarge)
                                                        Text(
                                                            text = stringResource(R.string.setting_grid_items_sub),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Surface(
                                                        shape = ShapeFull,
                                                        color = MaterialTheme.colorScheme.secondaryContainer
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.columns_count, gridCellsCount),
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Slider(
                                                    value = gridCellsCount.toFloat().coerceIn(2f, 8f),
                                                    onValueChange = { galleryViewModel.setGridCellsCount(it.toInt()) },
                                                    valueRange = 2f..8f,
                                                    steps = 5
                                                )
                                            }

                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                                            )

                                            // 4. Thumbnail Corner Radius Slider (Max 16dp limit with proportional preview)
                                            Column {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column {
                                                        Text(text = stringResource(R.string.setting_thumbnail_corner_radius), style = MaterialTheme.typography.bodyLarge)
                                                        Text(
                                                            text = stringResource(R.string.setting_corner_radius_dp, thumbnailCornerRadius.coerceIn(0f, 16f).toInt()),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Surface(
                                                        modifier = Modifier.size(56.dp),
                                                        shape = RoundedCornerShape(thumbnailCornerRadius.coerceIn(0f, 16f).dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_image),
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                modifier = Modifier.size(24.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Slider(
                                                    value = thumbnailCornerRadius.coerceIn(0f, 16f),
                                                    onValueChange = { viewModel.setThumbnailCornerRadius(it.coerceIn(0f, 16f)) },
                                                    valueRange = 0f..16f
                                                )
                                            }
                                        }
                                    }
                                    add {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Text(
                                                text = stringResource(R.string.setting_date_header_align),
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = stringResource(
                                                    if (dateHeaderAlignment == "LEFT") R.string.setting_date_align_left_desc
                                                    else R.string.setting_date_align_center_desc
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(12.dp))
                                            SingleChoiceSegmentedButtonRow(
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                SegmentedButton(
                                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                                    onClick = { viewModel.setDateHeaderAlignment("LEFT") },
                                                    selected = dateHeaderAlignment == "LEFT",
                                                    icon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_format_align_left), contentDescription = null) },
                                                    label = { Text(stringResource(R.string.align_left), style = MaterialTheme.typography.labelMedium) }
                                                )
                                                SegmentedButton(
                                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                                    onClick = { viewModel.setDateHeaderAlignment("CENTER") },
                                                    selected = dateHeaderAlignment == "CENTER",
                                                    icon = { Icon(ImageVector.vectorResource(R.drawable.ic_ms_format_align_center), contentDescription = null) },
                                                    label = { Text(stringResource(R.string.align_center), style = MaterialTheme.typography.labelMedium) }
                                                )
                                            }
                                        }
                                    }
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
                                                    .padding(horizontal = 16.dp, vertical = 8.dp),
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

                            // ── Card 2: Navigation Dock ──
                            SettingsGroupCard(
                                title = stringResource(R.string.setting_dock_navigation_title),
                                items = buildList<@Composable () -> Unit> {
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
                                            SwitchSettingItem(
                                                title = stringResource(R.string.setting_dock_pill_labels),
                                                subtitle = stringResource(R.string.setting_dock_pill_labels_sub),
                                                icon = ImageVector.vectorResource(R.drawable.ic_ms_text_fields),
                                                checked = showPillLabels,
                                                onCheckedChange = { viewModel.setShowPillLabels(it) }
                                            )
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

                            // ── Card 3: Customize Toolbars ──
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

                            // ── Card 4: Albums & Collections ──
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

                        "General" -> {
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

                            // ── Card 2: Recycle Bin ──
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
                            val eligibleOcrTotal = totalOcrImagesCount
                            val dbIndexed = (eligibleOcrTotal - unindexedOcrImagesCount).coerceAtLeast(0)
                            val isOcrRunning = ocrProgressState.isIndexing
                            val ocrIndexed = if (isOcrRunning) ocrProgressState.progress else dbIndexed
                            val ocrTotal = if (isOcrRunning) ocrProgressState.total else eligibleOcrTotal

                            // ── 100% On-Device & Open Source Privacy Explainer Card ──
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                shape = ShapeLarge,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    width = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Surface(
                                        shape = ShapeFull,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_shield_lock),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(IconSizeTokens.M)
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.ai_privacy_banner_title),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = stringResource(R.string.ai_privacy_banner_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            // ── Folder Scope & Device Burden Card ──
                            val scopeSummarySubtitle = if (!aiIndexingConfig.hasAnyCustomRule() && aiIndexingConfig.respectGalleryExcluded) {
                                when (galleryExcludedFolders.size) {
                                    0 -> stringResource(R.string.ai_scope_all_folders, totalOcrImagesCount)
                                    1 -> stringResource(R.string.ai_scope_skipping_one)
                                    else -> stringResource(R.string.ai_scope_skipping_many, galleryExcludedFolders.size)
                                }
                            } else {
                                stringResource(
                                    R.string.ai_scope_custom_summary,
                                    totalSmartSearchImagesCount,
                                    totalFaceImagesCount,
                                    totalOcrImagesCount
                                )
                            }
                            SettingsGroupCard(
                                title = stringResource(R.string.ai_indexing_scope_title),
                                items = listOf(
                                    {
                                        ClickableSettingItem(
                                            title = stringResource(R.string.setting_folders_to_index),
                                            subtitle = scopeSummarySubtitle,
                                            icon = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                                            onClick = { onActiveSectionChange("AI Indexing Folders") }
                                        )
                                    }
                                )
                            )

                            // ── Text Search in Photos Group Card (Pixel Breathe) ──
                            val ocrItems = mutableListOf<@Composable () -> Unit>()

                            ocrItems.add {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.setOcrIndexingEnabled(!ocrIndexingEnabled) }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.ai_auto_index_text_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = stringResource(R.string.ai_auto_index_text_sub),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Switch(
                                        checked = ocrIndexingEnabled,
                                        onCheckedChange = null,
                                        thumbContent = {
                                            Icon(
                                                imageVector = if (ocrIndexingEnabled) ImageVector.vectorResource(R.drawable.ic_ms_check) else ImageVector.vectorResource(R.drawable.ic_ms_close),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize)
                                            )
                                        }
                                    )
                                }
                            }

                            ocrItems.add {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.ai_mlkit_title),
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = stringResource(R.string.ai_mlkit_sub),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        val ocrBadgeText = when {
                                            isOcrRunning -> stringResource(R.string.ai_status_indexing)
                                            ocrTotal > 0 && ocrIndexed == ocrTotal -> stringResource(R.string.ai_status_indexed)
                                            else -> stringResource(R.string.ai_status_idle)
                                        }
                                        ModelStatusBadge(
                                            isActive = isOcrRunning,
                                            text = ocrBadgeText
                                        )
                                    }

                                    val ocrProgressFloat = if (ocrTotal > 0) (ocrIndexed.toFloat() / ocrTotal.toFloat()).coerceIn(0f, 1f) else 0f
                                    val currentImageName = ocrProgressState.currentImageName
                                    val statusText = when {
                                        isOcrRunning && !currentImageName.isNullOrBlank() -> stringResource(R.string.ai_scanning_file, currentImageName)
                                        isOcrRunning -> stringResource(R.string.ai_ocr_indexing_progress)
                                        ocrTotal > 0 && ocrIndexed == ocrTotal -> stringResource(R.string.ai_ocr_all_indexed, ocrTotal)
                                        else -> stringResource(R.string.ai_index_coverage)
                                    }
                                    val pctInt = (ocrProgressFloat * 100).toInt()
                                    val progressText = if (ocrIndexed == ocrTotal && ocrTotal > 0) "100%"
                                        else if (ocrIndexed > 0 && pctInt == 0) "<1%"
                                        else if (ocrTotal > 0) "$ocrIndexed / $ocrTotal ($pctInt%)"
                                        else "$pctInt%"

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = statusText,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = progressText,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }

                                        LinearProgressIndicator(
                                            progress = { ocrProgressFloat },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            strokeCap = StrokeCap.Round
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (isOcrRunning) {
                                            FilledTonalButton(
                                                onClick = { viewModel.stopOcrIndexing() },
                                                colors = ButtonDefaults.filledTonalButtonColors(
                                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(
                                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(stringResource(R.string.btn_stop_indexing))
                                            }
                                        } else {
                                            FilledTonalButton(
                                                onClick = { viewModel.startOcrIndexing() },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(stringResource(R.string.btn_start_indexing))
                                            }
                                            OutlinedButton(
                                                onClick = { showRebuildOcrConfirm = true },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(stringResource(R.string.btn_rebuild_index))
                                            }
                                        }
                                    }

                                    ModelSpecificationsDrawer(
                                        specs = listOf(
                                            stringResource(R.string.ai_spec_engine) to stringResource(R.string.ai_spec_engine_play_services),
                                            stringResource(R.string.ai_spec_execution) to stringResource(R.string.ai_spec_execution_on_device),
                                            stringResource(R.string.ai_spec_download_size) to stringResource(R.string.ai_spec_download_preinstalled)
                                        ),
                                        links = listOf(
                                            ModelLinkItem(stringResource(R.string.ai_link_mlkit_docs), "https://developers.google.com/ml-kit/vision/text-recognition/android"),
                                            ModelLinkItem(stringResource(R.string.ai_link_privacy_policy), "https://developers.google.com/android/guides/setup")
                                        )
                                    )
                                }
                            }

                            SettingsGroupCard(
                                title = stringResource(R.string.ai_text_search_card_title),
                                items = ocrItems
                            )

                            // ── Face Recognition & Clustering Group Card ──
                            val isFaceDownloading = faceModelDownloadWorkInfo?.state == androidx.work.WorkInfo.State.RUNNING ||
                                    faceModelDownloadWorkInfo?.state == androidx.work.WorkInfo.State.ENQUEUED
                            val isFaceWorkRunning = faceIndexWorkInfo?.state == androidx.work.WorkInfo.State.RUNNING
                            val isFaceWorkQueued = faceIndexWorkInfo?.state == androidx.work.WorkInfo.State.ENQUEUED
                            val isFaceWorkTerminal = faceIndexWorkInfo?.state == androidx.work.WorkInfo.State.FAILED ||
                                    faceIndexWorkInfo?.state == androidx.work.WorkInfo.State.CANCELLED ||
                                    faceIndexWorkInfo?.state == androidx.work.WorkInfo.State.SUCCEEDED
                            val isFaceScanningActive = isFaceWorkRunning || (faceProgressState.isIndexing && !isFaceWorkTerminal)
                            val isFaceScanQueued = !isFaceScanningActive && isFaceWorkQueued
                            val isFaceIndexing = isFaceScanningActive || isFaceScanQueued
                            val faceDownloadProgress = faceModelDownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0
                            val rawFaceProcessed = if (faceProgressState.total > 0) faceProgressState.progress else (faceIndexWorkInfo?.progress?.getInt("processed", 0) ?: 0)
                            val rawFaceTotal = if (faceProgressState.total > 0) faceProgressState.total else (faceIndexWorkInfo?.progress?.getInt("total", 0) ?: 0)
                            val faceTotal = if (rawFaceTotal > 0) rawFaceTotal else totalFaceImagesCount
                            val faceProcessed = if (rawFaceTotal > 0) rawFaceProcessed else (totalFaceImagesCount - unindexedFacesCount).coerceAtLeast(0)
                            val facePending = (faceTotal - faceProcessed).coerceAtLeast(0).let { if (it > 0) it else unindexedFacesCount }
                            val faceProgressFloat = if (faceTotal > 0) (faceProcessed.toFloat() / faceTotal.toFloat()).coerceIn(0f, 1f) else 0f
                            val faceItems = mutableListOf<@Composable () -> Unit>()

                            faceItems.add {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.setFaceRecognitionEnabled(!faceRecognitionEnabled) }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.ai_face_clustering_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = stringResource(R.string.ai_face_clustering_sub),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Switch(
                                        checked = faceRecognitionEnabled,
                                        onCheckedChange = null,
                                        thumbContent = {
                                            Icon(
                                                imageVector = if (faceRecognitionEnabled) ImageVector.vectorResource(R.drawable.ic_ms_check) else ImageVector.vectorResource(R.drawable.ic_ms_close),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize)
                                            )
                                        }
                                    )
                                }
                            }

                            if (faceRecognitionEnabled) {
                                faceItems.add {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.setFaceAutoIndex(!faceAutoIndex) }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.ai_auto_index_faces_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = stringResource(R.string.ai_auto_index_faces_sub),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Switch(
                                            checked = faceAutoIndex,
                                            onCheckedChange = null,
                                            thumbContent = {
                                                Icon(
                                                    imageVector = if (faceAutoIndex) ImageVector.vectorResource(R.drawable.ic_ms_check) else ImageVector.vectorResource(R.drawable.ic_ms_close),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                                )
                                            }
                                        )
                                    }
                                }

                                if (!faceModelDownloaded) {
                                    faceItems.add {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "MobileFaceNet",
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.ai_mobilefacenet_sub),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                val faceModelBadgeText = stringResource(
                                                    if (isFaceDownloading) R.string.ai_status_downloading
                                                    else R.string.ai_status_needs_setup
                                                )
                                                ModelStatusBadge(
                                                    isActive = isFaceDownloading,
                                                    text = faceModelBadgeText
                                                )
                                            }

                                            if (isFaceDownloading) {
                                                Column(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    LinearProgressIndicator(
                                                        progress = { (faceDownloadProgress / 100f).coerceIn(0f, 1f) },
                                                        color = MaterialTheme.colorScheme.primary,
                                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                        strokeCap = StrokeCap.Round,
                                                        modifier = Modifier.fillMaxWidth().height(6.dp)
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.ai_downloading_model_pct, faceDownloadProgress),
                                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                        TextButton(
                                                            onClick = { viewModel.cancelFaceModelDownload() },
                                                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                                        ) {
                                                            Text(stringResource(R.string.action_cancel))
                                                        }
                                                    }
                                                }
                                            } else {
                                                Button(
                                                    onClick = { viewModel.startFaceModelDownload() },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    shape = RoundedCornerShape(12.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(stringResource(R.string.ai_btn_download_face_model))
                                                }
                                            }

                                            ModelSpecificationsDrawer(
                                                specs = listOf(
                                                    stringResource(R.string.ai_spec_model) to "MobileFaceNet w600k",
                                                    stringResource(R.string.ai_spec_storage) to stringResource(R.string.ai_spec_face_size),
                                                    stringResource(R.string.ai_spec_engine) to "ONNX Runtime CPU"
                                                ),
                                                links = listOf(
                                                    ModelLinkItem("Hugging Face ↗", "https://huggingface.co/deepghs/insightface"),
                                                    ModelLinkItem("GitHub v1 ↗", "https://github.com/Bn5prS/Photon_Gallery/releases/tag/models-v1")
                                                )
                                            )
                                        }
                                    }
                                } else {
                                    faceItems.add {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "MobileFaceNet",
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.ai_mobilefacenet_sub),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                val faceBadgeText = when {
                                                    isFaceScanningActive -> stringResource(R.string.ai_status_scanning)
                                                    isFaceScanQueued -> stringResource(R.string.ai_status_scheduled)
                                                    unindexedFacesCount == 0 && faceTotal > 0 -> stringResource(R.string.ai_status_completed)
                                                    else -> stringResource(R.string.ai_status_ready)
                                                }
                                                ModelStatusBadge(
                                                    isActive = isFaceScanningActive,
                                                    isQueued = isFaceScanQueued,
                                                    text = faceBadgeText
                                                )
                                            }

                                            val currentFaceImage = faceProgressState.currentImageName
                                            val progressDescription = when {
                                                isFaceScanningActive && !currentFaceImage.isNullOrBlank() -> stringResource(R.string.ai_scanning_file, currentFaceImage)
                                                isFaceScanningActive -> stringResource(R.string.ai_face_scanning_counts, faceProcessed, faceTotal, facePending)
                                                isFaceScanQueued -> stringResource(R.string.ai_face_scan_scheduled, facePending)
                                                unindexedFacesCount == 0 && faceTotal > 0 -> stringResource(R.string.ai_face_all_scanned)
                                                else -> stringResource(R.string.ai_face_clustering_progress)
                                            }
                                            val pctInt = (faceProgressFloat * 100).toInt()
                                            val displayPct = if (unindexedFacesCount == 0 && faceTotal > 0) "100%"
                                                else if (faceProcessed > 0 && pctInt == 0) "<1%"
                                                else "$pctInt%"
                                            val progressText = if (faceTotal > 0) "$faceProcessed / $faceTotal ($displayPct)" else displayPct

                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = progressDescription,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.weight(1f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = progressText,
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }

                                                LinearProgressIndicator(
                                                    progress = { faceProgressFloat },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                    strokeCap = StrokeCap.Round
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (isFaceScanningActive) {
                                                    FilledTonalButton(
                                                        onClick = { viewModel.stopFaceIndexing() },
                                                        colors = ButtonDefaults.filledTonalButtonColors(
                                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                                                        ),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Icon(
                                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text(stringResource(R.string.btn_stop_scanning))
                                                    }
                                                } else {
                                                    FilledTonalButton(
                                                        onClick = {
                                                            if (unindexedFacesCount == 0) {
                                                                showRescanFacesConfirm = true
                                                            } else {
                                                                viewModel.startFaceIndexing(forceRescan = false)
                                                            }
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Text(
                                                            stringResource(
                                                                if (unindexedFacesCount == 0) R.string.setting_rescan_faces
                                                                else R.string.ai_btn_scan_faces_now
                                                            )
                                                        )
                                                    }
                                                    if (isFaceScanQueued) {
                                                        OutlinedButton(
                                                            onClick = { viewModel.stopFaceIndexing() },
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Text(stringResource(R.string.ai_btn_cancel_queue))
                                                        }
                                                    } else {
                                                        OutlinedButton(
                                                            onClick = { showClearFacesConfirm = true },
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Text(stringResource(R.string.btn_clear_faces))
                                                        }
                                                    }
                                                }
                                            }

                                            if (!isFaceScanningActive) {
                                                OutlinedButton(
                                                    onClick = { showDeleteFaceModelConfirm = true },
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = MaterialTheme.colorScheme.error
                                                    ),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(stringResource(R.string.dialog_delete_face_model_title))
                                                }
                                            }

                                            ModelSpecificationsDrawer(
                                                specs = listOf(
                                                    stringResource(R.string.ai_spec_model) to "MobileFaceNet w600k",
                                                    stringResource(R.string.ai_spec_storage) to stringResource(R.string.ai_spec_face_size_downloaded),
                                                    stringResource(R.string.ai_spec_engine) to "ONNX Runtime CPU"
                                                ),
                                                links = listOf(
                                                    ModelLinkItem("Hugging Face ↗", "https://huggingface.co/deepghs/insightface"),
                                                    ModelLinkItem("GitHub v1 ↗", "https://github.com/Bn5prS/Photon_Gallery/releases/tag/models-v1")
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            SettingsGroupCard(
                                title = stringResource(R.string.ai_people_card_title),
                                items = faceItems
                            )

                            val isDownloading = modelDownloadWorkInfo?.state == WorkInfo.State.RUNNING || modelDownloadWorkInfo?.state == WorkInfo.State.ENQUEUED
                            val downloadProgress = modelDownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0
                            val isClipIndexing = clipProgressState.isIndexing
                            val unindexedClip = unindexedSmartSearchCount
                            val indexedClip = maxOf(0, totalSmartSearchImagesCount - unindexedClip)
                            val displayClipIndexed = if (isClipIndexing) clipProgressState.progress else indexedClip
                            val displayClipTotal = if (isClipIndexing) clipProgressState.total else totalSmartSearchImagesCount
                            val smartCurrentImageName = clipProgressState.currentImageName

                            val smartSearchItems = mutableListOf<@Composable () -> Unit>()

                            if (!smartSearchModelDownloaded) {
                                smartSearchItems.add {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "MobileCLIP2-S2 (FastViT-MCi2)",
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = stringResource(R.string.ai_semantic_query_example),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            val smartModelBadgeText = stringResource(
                                                if (isDownloading) R.string.ai_status_downloading
                                                else R.string.ai_status_needs_setup
                                            )
                                            ModelStatusBadge(
                                                isActive = isDownloading,
                                                text = smartModelBadgeText
                                            )
                                        }

                                        if (isDownloading) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                LinearProgressIndicator(
                                                    progress = { (downloadProgress / 100f).coerceIn(0f, 1f) },
                                                    color = MaterialTheme.colorScheme.primary,
                                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                    strokeCap = StrokeCap.Round,
                                                    modifier = Modifier.fillMaxWidth().height(6.dp)
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.ai_downloading_model_pct, downloadProgress),
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    TextButton(
                                                        onClick = { viewModel.cancelModelDownload() },
                                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                                    ) {
                                                        Text(stringResource(R.string.action_cancel))
                                                    }
                                                }
                                            }
                                        } else {
                                            Button(
                                                onClick = { viewModel.startModelDownload() },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(
                                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(stringResource(R.string.ai_btn_download_smart_model))
                                            }
                                        }

                                        ModelSpecificationsDrawer(
                                            specs = listOf(
                                                stringResource(R.string.ai_spec_architecture) to "Apple MobileCLIP2-S2 (FastViT-MCi2)",
                                                stringResource(R.string.ai_spec_quantization) to stringResource(R.string.ai_spec_fp32),
                                                stringResource(R.string.ai_spec_inference) to "CPU (Arm Neon)",
                                                stringResource(R.string.ai_spec_footprint) to stringResource(R.string.ai_spec_smart_size)
                                            ),
                                            links = listOf(
                                                ModelLinkItem("Hugging Face ONNX ↗", "https://huggingface.co/RuteNL/MobileCLIP2-S2-OpenCLIP-ONNX"),
                                                ModelLinkItem(stringResource(R.string.ai_link_model_card), "https://huggingface.co/apple/MobileCLIP2-S2")
                                            )
                                        )
                                    }
                                }
                            } else {
                                smartSearchItems.add {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.setSmartSearchAutoIndex(!smartSearchAutoIndex) }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.ai_auto_index_images_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = stringResource(R.string.ai_auto_index_images_sub),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Switch(
                                            checked = smartSearchAutoIndex,
                                            onCheckedChange = null,
                                            thumbContent = {
                                                Icon(
                                                    imageVector = if (smartSearchAutoIndex) ImageVector.vectorResource(R.drawable.ic_ms_check) else ImageVector.vectorResource(R.drawable.ic_ms_close),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                                )
                                            }
                                        )
                                    }
                                }

                                smartSearchItems.add {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "MobileCLIP2-S2 (FastViT-MCi2)",
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = stringResource(R.string.ai_semantic_query_example),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            val smartBadgeText = when {
                                                isClipIndexing -> stringResource(R.string.ai_status_indexing)
                                                displayClipTotal > 0 && displayClipIndexed == displayClipTotal -> stringResource(R.string.ai_status_indexed)
                                                else -> stringResource(R.string.ai_status_ready)
                                            }
                                            ModelStatusBadge(
                                                isActive = isClipIndexing,
                                                text = smartBadgeText
                                            )
                                        }

                                        val clipProgressFloat = if (displayClipTotal > 0) (displayClipIndexed.toFloat() / displayClipTotal.toFloat()).coerceIn(0f, 1f) else 0f
                                        val statusText = when {
                                            isClipIndexing && !smartCurrentImageName.isNullOrBlank() -> stringResource(R.string.ai_scanning_file, smartCurrentImageName)
                                            isClipIndexing -> stringResource(R.string.ai_smart_indexing_progress)
                                            displayClipTotal > 0 && displayClipIndexed == displayClipTotal -> stringResource(R.string.ai_smart_indexing_complete)
                                            else -> stringResource(R.string.ai_index_coverage)
                                        }
                                        val pctInt = (clipProgressFloat * 100).toInt()
                                        val progressText = if (displayClipIndexed == displayClipTotal && displayClipTotal > 0) "100%"
                                            else if (displayClipIndexed > 0 && pctInt == 0) "<1%"
                                            else if (displayClipTotal > 0) "$displayClipIndexed / $displayClipTotal ($pctInt%)"
                                            else "$pctInt%"

                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = statusText,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = progressText,
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }

                                            LinearProgressIndicator(
                                                progress = { clipProgressFloat },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp),
                                                color = MaterialTheme.colorScheme.primary,
                                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                strokeCap = StrokeCap.Round
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (isClipIndexing) {
                                                FilledTonalButton(
                                                    onClick = { viewModel.stopSmartSearchIndexing() },
                                                    colors = ButtonDefaults.filledTonalButtonColors(
                                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                                    ),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Icon(
                                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(stringResource(R.string.btn_stop_indexing))
                                                }
                                            } else {
                                                FilledTonalButton(
                                                    onClick = { viewModel.startSmartSearchIndexing() },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(stringResource(R.string.btn_start_indexing))
                                                }
                                                OutlinedButton(
                                                    onClick = { showClearIndexConfirm = true },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(stringResource(R.string.btn_clear_index))
                                                }
                                            }
                                        }

                                        if (!isClipIndexing) {
                                            OutlinedButton(
                                                onClick = { showDeleteModelConfirm = true },
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = MaterialTheme.colorScheme.error
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(stringResource(R.string.setting_delete_models))
                                            }
                                        }

                                        ModelSpecificationsDrawer(
                                            specs = listOf(
                                                stringResource(R.string.ai_spec_architecture) to "Apple MobileCLIP2-S2 (FastViT-MCi2)",
                                                stringResource(R.string.ai_spec_quantization) to stringResource(R.string.ai_spec_fp32),
                                                stringResource(R.string.ai_spec_inference) to "CPU (Arm Neon)",
                                                stringResource(R.string.ai_spec_footprint) to stringResource(R.string.ai_spec_smart_size)
                                            ),
                                            links = listOf(
                                                ModelLinkItem("Hugging Face ONNX ↗", "https://huggingface.co/RuteNL/MobileCLIP2-S2-OpenCLIP-ONNX"),
                                                ModelLinkItem(stringResource(R.string.ai_link_model_card), "https://huggingface.co/apple/MobileCLIP2-S2")
                                            )
                                        )
                                    }
                                }
                            }

                            SettingsGroupCard(
                                title = stringResource(R.string.setting_smart_search_title),
                                items = smartSearchItems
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
                            val allFolders by galleryViewModel.allBucketNames.collectAsState()
                            val excludedFolders by galleryViewModel.excludedFolders.collectAsState()

                            SettingsGroupCard(
                                title = stringResource(R.string.setting_folder_visibility_title),
                                items = listOf(
                                    {
                                        Text(
                                            text = stringResource(R.string.setting_excluded_folders_desc),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                )
                            )

                            if (allFolders.isEmpty()) {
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
                                val folderItems = allFolders.map { folderName ->
                                    val isExcluded = excludedFolders.contains(folderName)
                                    val item: @Composable () -> Unit = {
                                        SettingsRow(
                                            title = folderName,
                                            icon = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                                            iconTint = if (isExcluded) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.then(
                                                if (isExcluded) Modifier.alpha(0.6f) else Modifier
                                            ),
                                            trailing = {
                                                Switch(
                                                    checked = isExcluded,
                                                    onCheckedChange = { galleryViewModel.toggleExcludedFolder(folderName) },
                                                    thumbContent = {
                                                        Icon(
                                                            imageVector = if (isExcluded) ImageVector.vectorResource(R.drawable.ic_ms_visibility_off) else ImageVector.vectorResource(R.drawable.ic_ms_visibility),
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                )
                                            }
                                        )
                                    }
                                    item
                                }

                                SettingsGroupCard(
                                    title = if (excludedFolders.size == 1) {
                                        stringResource(R.string.excluded_folders_count_one)
                                    } else {
                                        stringResource(R.string.excluded_folders_count_many, excludedFolders.size)
                                    },
                                    items = folderItems
                                )
                            }
                        }

                        "AI Indexing Folders" -> {
                            val allFolders by galleryViewModel.allBucketNames.collectAsState()
                            AiIndexingFoldersSection(
                                allFolders = allFolders,
                                imageBucketCounts = imageBucketCounts,
                                galleryExcluded = galleryExcludedFolders,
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

@Composable
private fun ModelSpecificationsDrawer(
    specs: List<Pair<String, String>>,
    links: List<ModelLinkItem> = emptyList(),
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable { expanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.ai_spec_drawer_toggle),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = if (expanded) {
                    ImageVector.vectorResource(R.drawable.ic_ms_keyboard_arrow_up)
                } else {
                    ImageVector.vectorResource(R.drawable.ic_ms_keyboard_arrow_down)
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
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
                        Text(
                            text = value,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (links.isNotEmpty()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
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
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_open_in_new),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelStatusBadge(
    isActive: Boolean,
    text: String,
    isQueued: Boolean = false,
    modifier: Modifier = Modifier
) {
    val containerColor = when {
        isActive -> MaterialTheme.colorScheme.primaryContainer
        isQueued -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val contentColor = when {
        isActive -> MaterialTheme.colorScheme.onPrimaryContainer
        isQueued -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = ShapeFull,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isActive) {
                CircularProgressIndicator(
                    modifier = Modifier.size(11.dp),
                    strokeWidth = 1.8.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (isQueued) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_schedule),
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                    tint = contentColor
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
            )
        }
    }
}

@Composable
private fun ModelScanProgressBar(
    isScanning: Boolean,
    progressFloat: Float,
    statusText: String,
    progressText: String,
    isQueued: Boolean = false
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = progressText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }

        LinearProgressIndicator(
            progress = { progressFloat.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round
        )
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
        "Google ML Kit Text Recognition" to "Google APIs Terms of Service • Google LLC",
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
    val cols = columns.coerceIn(2, 6)
    val effectiveRadius = cornerRadius.coerceIn(0f, 16f)
    val previewRadius = (effectiveRadius * 0.45f).coerceIn(0f, 8f)

    Surface(
        shape = ShapeMedium,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.setting_live_layout_preview),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = ShapeFull,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.layout_preview_cols_radius, cols, effectiveRadius.toInt()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Text(
                        text = stringResource(
                            when (layoutMode) {
                                com.inferno.gallery.data.TimelineLayoutMode.STANDARD_GRID -> R.string.layout_standard_square
                                com.inferno.gallery.data.TimelineLayoutMode.EDITORIAL_MOSAIC -> R.string.layout_editorial_mosaic
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(ShapeMedium)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(8.dp)
            ) {
                AnimatedContent(
                    targetState = layoutMode,
                    transitionSpec = {
                        fadeIn(MotionTokens.snappySpring()) togetherWith fadeOut(MotionTokens.snappySpring())
                    },
                    label = "previewLayoutTransition"
                ) { mode ->
                    when (mode) {
                        com.inferno.gallery.data.TimelineLayoutMode.STANDARD_GRID -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                repeat(3) { row ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        repeat(cols) { col ->
                                            val seed = row * cols + col
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(),
                                                shape = RoundedCornerShape(previewRadius.dp),
                                                color = getSampleColor(seed),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                                            ) {
                                                if (seed == 1) {
                                                    Box(contentAlignment = Alignment.TopEnd, modifier = Modifier.padding(4.dp)) {
                                                        Icon(
                                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_play_arrow),
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                    }
                                                } else if (seed == 3) {
                                                    Box(contentAlignment = Alignment.BottomEnd, modifier = Modifier.padding(4.dp)) {
                                                        Icon(
                                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_favorite),
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                                                            modifier = Modifier.size(11.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        com.inferno.gallery.data.TimelineLayoutMode.EDITORIAL_MOSAIC -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (cols == 2) {
                                    // Row 1: 2 items
                                    Row(
                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PreviewMosaicTile(modifier = Modifier.weight(1f).fillMaxHeight(), cornerRadius = effectiveRadius, seed = 0)
                                        PreviewMosaicTile(modifier = Modifier.weight(1f).fillMaxHeight(), cornerRadius = effectiveRadius, seed = 1, isVideo = true)
                                    }
                                    // Row 2: Full-width hero story tile
                                    Row(
                                        modifier = Modifier.fillMaxWidth().weight(1.35f),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PreviewHeroTile(modifier = Modifier.fillMaxSize(), cornerRadius = effectiveRadius, seed = 2, cols = cols)
                                    }
                                    // Row 3: 2 items
                                    Row(
                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PreviewMosaicTile(modifier = Modifier.weight(1f).fillMaxHeight(), cornerRadius = effectiveRadius, seed = 3, isFavorite = true)
                                        PreviewMosaicTile(modifier = Modifier.weight(1f).fillMaxHeight(), cornerRadius = effectiveRadius, seed = 4)
                                    }
                                } else {
                                    // Row 1: Hero (weight 2f) + (cols - 2) standard items (weight 1f each)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().weight(1.35f),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PreviewHeroTile(modifier = Modifier.weight(2f).fillMaxHeight(), cornerRadius = effectiveRadius, seed = 0, cols = cols)
                                        repeat(cols - 2) { idx ->
                                            PreviewMosaicTile(
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                                cornerRadius = effectiveRadius,
                                                seed = idx + 1,
                                                isVideo = (idx == 0)
                                            )
                                        }
                                    }

                                    // Row 2: cols standard items (weight 1f each)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        repeat(cols) { idx ->
                                            val seed = cols + idx
                                            PreviewMosaicTile(
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                                cornerRadius = effectiveRadius,
                                                seed = seed,
                                                isFavorite = (idx == cols - 1)
                                            )
                                        }
                                    }

                                    // Row 3: (cols - 2) standard items (weight 1f each) + Hero (weight 2f)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().weight(1.35f),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        repeat(cols - 2) { idx ->
                                            val seed = cols * 2 + idx
                                            PreviewMosaicTile(
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                                cornerRadius = effectiveRadius,
                                                seed = seed
                                            )
                                        }
                                        PreviewHeroTile(
                                            modifier = Modifier.weight(2f).fillMaxHeight(),
                                            cornerRadius = effectiveRadius,
                                            seed = cols * 2 + (cols - 2),
                                            cols = cols,
                                            label = stringResource(R.string.preview_tile_story)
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

@Composable
private fun PreviewHeroTile(
    modifier: Modifier = Modifier,
    cornerRadius: Float,
    seed: Int,
    cols: Int = 3,
    label: String = stringResource(R.string.preview_tile_story)
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                        )
                    )
                )
                .padding(4.dp)
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_photo_camera),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f),
                modifier = Modifier
                    .size(if (cols >= 5) 20.dp else 28.dp)
                    .align(Alignment.Center)
            )

            Surface(
                shape = ShapeFull,
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f),
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_auto_fix_high),
                        contentDescription = null,
                        modifier = Modifier.size(9.dp)
                    )
                    Text(
                        text = if (cols >= 4) stringResource(R.string.preview_tile_hero) else label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewMosaicTile(
    modifier: Modifier = Modifier,
    cornerRadius: Float,
    seed: Int,
    isVideo: Boolean = false,
    isFavorite: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius.dp),
        color = getSampleColor(seed),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            if (isVideo) {
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_play_arrow),
                        contentDescription = null,
                        modifier = Modifier
                            .size(13.dp)
                            .padding(2.dp)
                    )
                }
            } else if (isFavorite) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_favorite_filled),
                    contentDescription = null,
                    tint = com.inferno.gallery.ui.theme.LocalHarmonizedColors.current.favorite,
                    modifier = Modifier
                        .size(11.dp)
                        .align(Alignment.BottomEnd)
                )
            }
        }
    }
}

@Composable
private fun getSampleColor(seed: Int): Color {
    return when (seed % 5) {
        0 -> MaterialTheme.colorScheme.primaryContainer
        1 -> MaterialTheme.colorScheme.secondaryContainer
        2 -> MaterialTheme.colorScheme.tertiaryContainer
        3 -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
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
