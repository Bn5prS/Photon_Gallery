package com.inferno.gallery.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkInfo
import com.inferno.gallery.R
import com.inferno.gallery.ui.GalleryViewModel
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
import com.inferno.gallery.ui.settings.GeneralSettingsSection
import com.inferno.gallery.ui.settings.LookAndFeelSettingsSection
import com.inferno.gallery.ui.settings.MediaViewerSettingsSection
import com.inferno.gallery.ui.settings.ModelLinkItem
import com.inferno.gallery.ui.settings.PrivacySecuritySettingsSection
import com.inferno.gallery.ui.settings.TimelineAlbumsSettingsSection
import com.inferno.gallery.ui.theme.ShapeFull
import java.text.NumberFormat

@Composable
internal fun SmartSearchOcrSettingsSection(
    viewModel: SettingsViewModel,
    galleryViewModel: GalleryViewModel,
    onOpenAiIndexingFolders: () -> Unit
) {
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
    val unindexedOcrImagesCount by viewModel.unindexedOcrImagesCount.collectAsState()
    val smartSearchModelDownloaded by viewModel.smartSearchModelDownloaded.collectAsState()
    val unindexedSmartSearchCount by viewModel.unindexedSmartSearchCount.collectAsState()
    val smartSearchAutoIndex by viewModel.smartSearchAutoIndex.collectAsState()
    val faceRecognitionEnabled by viewModel.faceRecognitionEnabled.collectAsState()
    val faceModelDownloaded by viewModel.faceModelDownloaded.collectAsState()
    val unindexedFacesCount by viewModel.unindexedFacesCount.collectAsState()
    val faceProgressState by viewModel.faceProgress.collectAsState()
    val faceIndexWorkInfo by viewModel.faceIndexWorkInfo.collectAsState(initial = null)
    val faceModelDownloadWorkInfo by viewModel.faceModelDownloadWorkInfo.collectAsState(initial = null)
    val faceScanVideosEnabled by viewModel.faceScanVideosEnabled.collectAsState()
    val viewerTextSelectionEnabled by viewModel.viewerTextSelectionEnabled.collectAsState()
    var activeAiEngineSheet by remember { mutableStateOf<AiEngineSheetType?>(null) }
    val numberFormat = remember { NumberFormat.getIntegerInstance() }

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
    val unindexedClip = unindexedSmartSearchCount
    val indexedClip = maxOf(0, totalSmartSearchImagesCount - unindexedClip)
    val displayClipIndexed = if (isClipIndexing) clipProgressState.progress else indexedClip
    val displayClipTotal = if (isClipIndexing) clipProgressState.total else totalSmartSearchImagesCount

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
                        .clickable { onOpenAiIndexingFolders() }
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
                            maxLines = 1,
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
            }
        )
    )

    // ── Section Header: On-device engines ──
    Text(
        text = stringResource(R.string.ai_engines_section_title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .padding(start = 6.dp, top = 8.dp, bottom = 2.dp)
    )

    // ── Engine 1: Text in photos (PaddleOCR PP-OCRv5 Mobile) ──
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

    // ── Engine 2: People & faces (YuNet + MobileFaceNet w600k) ──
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

    // ── Engine 3: Visual search (MobileCLIP2-S2 FastViT-MCi2) ──
    AiEngineSettingsCard(
        title = stringResource(R.string.ai_engine_visual_title),
        subtitle = stringResource(R.string.ai_engine_visual_sub),
        icon = ImageVector.vectorResource(R.drawable.ic_ms_search_sparkle),
        modelSizeText = "386 MB",
        enabled = smartSearchAutoIndex,
        downloaded = smartSearchModelDownloaded,
        downloading = isSmartDownloading,
        downloadProgress = smartDownloadProgress,
        isActive = isClipIndexing,
        isQueued = false,
        indexedCount = displayClipIndexed,
        totalCount = displayClipTotal,
        pendingCount = unindexedClip,
        currentItemName = clipProgressState.currentImageName,
        onToggleEnabled = { viewModel.setSmartSearchAutoIndex(!smartSearchAutoIndex) },
        onStartDownload = { viewModel.startModelDownload() },
        onCancelDownload = { viewModel.cancelModelDownload() },
        onStartScan = { viewModel.startSmartSearchIndexing() },
        onPauseScan = { viewModel.stopSmartSearchIndexing() },
        onOpenOverflow = { activeAiEngineSheet = AiEngineSheetType.VISUAL },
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
