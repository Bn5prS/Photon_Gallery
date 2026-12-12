package com.inferno.gallery.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.WorkInfo
import com.inferno.gallery.R
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.theme.WavyProgressTokens
import com.inferno.gallery.ui.utils.formatBytesMb
import com.inferno.gallery.ui.utils.formatTransferSpeed
import com.inferno.gallery.ui.utils.pressScale
import kotlinx.coroutines.delay

@Composable
internal fun SetupAiPage(
    settingsViewModel: SettingsViewModel?,
    onBack: () -> Unit,
    onFinish: () -> Unit
) {
    val isModelDownloaded = settingsViewModel?.smartSearchModelDownloaded?.collectAsState()?.value ?: false
    val modelDownloadWorkInfo = settingsViewModel?.modelDownloadWorkInfo?.collectAsState(initial = null)?.value
    val isDownloading = modelDownloadWorkInfo?.state == WorkInfo.State.RUNNING
    val downloadProgress = modelDownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0
    val bytesDownloaded = modelDownloadWorkInfo?.progress?.getLong("bytesDownloaded", 0L) ?: 0L
    val totalBytes = modelDownloadWorkInfo?.progress?.getLong("totalBytes", 404_814_260L) ?: 404_814_260L
    val speedBytesPerSec = modelDownloadWorkInfo?.progress?.getLong("speedBytesPerSec", 0L) ?: 0L
    val autoIndexEnabled = settingsViewModel?.smartSearchAutoIndex?.collectAsState()?.value ?: true
    val ocrIndexingEnabled = settingsViewModel?.ocrIndexingEnabled?.collectAsState()?.value ?: true
    val ocrModelDownloaded = settingsViewModel?.ocrModelDownloaded?.collectAsState()?.value ?: false
    val ocrModelDownloadWorkInfo = settingsViewModel?.ocrModelDownloadWorkInfo?.collectAsState(initial = null)?.value
    val isOcrDownloading = ocrModelDownloadWorkInfo?.state == WorkInfo.State.RUNNING ||
        ocrModelDownloadWorkInfo?.state == WorkInfo.State.ENQUEUED
    val ocrDownloadProgress = ocrModelDownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0
    val ocrBytesDownloaded = ocrModelDownloadWorkInfo?.progress?.getLong("bytesDownloaded", 0L) ?: 0L
    val ocrTotalBytes = ocrModelDownloadWorkInfo?.progress?.getLong("totalBytes", 21_361_300L) ?: 21_361_300L
    val ocrSpeedBytesPerSec = ocrModelDownloadWorkInfo?.progress?.getLong("speedBytesPerSec", 0L) ?: 0L

    // Face Recognition & Model Download state
    val faceRecognitionEnabled = settingsViewModel?.faceRecognitionEnabled?.collectAsState()?.value ?: true
    val faceModelDownloaded = settingsViewModel?.faceModelDownloaded?.collectAsState()?.value ?: false
    val faceModelDownloadWorkInfo = settingsViewModel?.faceModelDownloadWorkInfo?.collectAsState(initial = null)?.value
    val isFaceDownloading = faceModelDownloadWorkInfo?.state == WorkInfo.State.RUNNING
    val faceDownloadProgress = faceModelDownloadWorkInfo?.progress?.getInt("progress", 0) ?: 0
    val faceBytesDownloaded = faceModelDownloadWorkInfo?.progress?.getLong("bytesDownloaded", 0L) ?: 0L
    val faceTotalBytes = faceModelDownloadWorkInfo?.progress?.getLong("totalBytes", 13_600_000L) ?: 13_600_000L
    val faceSpeedBytesPerSec = faceModelDownloadWorkInfo?.progress?.getLong("speedBytesPerSec", 0L) ?: 0L
    val faceAutoIndex = settingsViewModel?.faceAutoIndex?.collectAsState()?.value ?: true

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
                .verticalScroll(rememberScrollState())
                .padding(bottom = SpacingTokens.S),
            horizontalAlignment = Alignment.Start
        ) {
            Spacer(modifier = Modifier.height(SpacingTokens.S))

            Text(
                text = stringResource(R.string.smart_search),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(SpacingTokens.XS))

            Text(
                text = stringResource(R.string.onboarding_ai_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(SpacingTokens.L))

            SmartSearchLoopPreviewCard()

            Spacer(modifier = Modifier.height(SpacingTokens.M))

            // 1. Text (OCR) Indexing Card (PaddleOCR PP-OCRv5 Mobile ONNX, ~20.4 MB)
            OnboardingAiModelCard(
                title = stringResource(R.string.onboarding_ocr_title),
                subtitle = stringResource(R.string.onboarding_ocr_subtitle),
                statusText = when {
                    ocrModelDownloaded -> stringResource(R.string.onboarding_ocr_status)
                    isOcrDownloading -> "$ocrDownloadProgress%"
                    else -> stringResource(R.string.onboarding_ocr_status_size)
                },
                isStatusActive = ocrModelDownloaded,
                isDownloading = isOcrDownloading,
                iconRes = R.drawable.ic_ms_text_fields,
                iconShape = RoundedCornerShape(14.dp),
                containerColor = onboardingOuterTrayColor(),
                accentColor = MaterialTheme.colorScheme.primaryContainer,
                onAccentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                toggles = listOf(
                    AiModelToggle(
                        title = stringResource(R.string.onboarding_ocr_auto_title),
                        subtitle = stringResource(R.string.onboarding_ocr_auto_sub),
                        checked = ocrIndexingEnabled,
                        onCheckedChange = { settingsViewModel?.setOcrIndexingEnabled(it) }
                    )
                ),
                downloadArea = if (ocrIndexingEnabled && !ocrModelDownloaded) {
                    {
                        AiModelDownloadArea(
                            isDownloading = isOcrDownloading,
                            progress = ocrDownloadProgress,
                            bytesDownloaded = ocrBytesDownloaded,
                            totalBytes = ocrTotalBytes,
                            speedBytesPerSec = ocrSpeedBytesPerSec,
                            downloadButtonText = stringResource(R.string.onboarding_ocr_download_btn),
                            accentColor = MaterialTheme.colorScheme.primary,
                            onAccentColor = MaterialTheme.colorScheme.onPrimary,
                            onStartDownload = { settingsViewModel?.startOcrModelDownload() },
                            onCancelDownload = { settingsViewModel?.cancelOcrModelDownload() }
                        )
                    }
                } else null
            )

            Spacer(modifier = Modifier.height(SpacingTokens.M))

            // 2. Face Recognition & People Grouping Card
            val faceToggles = buildList {
                add(
                    AiModelToggle(
                        title = stringResource(R.string.onboarding_face_enable_title),
                        subtitle = stringResource(R.string.onboarding_face_enable_sub),
                        checked = faceRecognitionEnabled,
                        onCheckedChange = { settingsViewModel?.setFaceRecognitionEnabled(it) }
                    )
                )
                if (faceRecognitionEnabled) {
                    add(
                        AiModelToggle(
                            title = stringResource(R.string.onboarding_face_auto_title),
                            subtitle = stringResource(R.string.onboarding_face_auto_sub),
                            checked = faceAutoIndex,
                            onCheckedChange = { settingsViewModel?.setFaceAutoIndex(it) }
                        )
                    )
                }
            }
            OnboardingAiModelCard(
                title = stringResource(R.string.onboarding_face_title),
                subtitle = stringResource(R.string.onboarding_face_subtitle),
                statusText = when {
                    faceModelDownloaded -> stringResource(R.string.onboarding_face_status_ready)
                    isFaceDownloading -> "$faceDownloadProgress%"
                    else -> stringResource(R.string.onboarding_face_status_size)
                },
                isStatusActive = faceModelDownloaded,
                isDownloading = isFaceDownloading,
                iconRes = R.drawable.ic_ms_person,
                iconShape = RoundedCornerShape(14.dp),
                containerColor = onboardingOuterTrayColor(),
                accentColor = MaterialTheme.colorScheme.primaryContainer,
                onAccentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                toggles = faceToggles,
                downloadArea = if (faceRecognitionEnabled && !faceModelDownloaded) {
                    {
                        AiModelDownloadArea(
                            isDownloading = isFaceDownloading,
                            progress = faceDownloadProgress,
                            bytesDownloaded = faceBytesDownloaded,
                            totalBytes = faceTotalBytes,
                            speedBytesPerSec = faceSpeedBytesPerSec,
                            downloadButtonText = stringResource(R.string.onboarding_face_download_btn),
                            accentColor = MaterialTheme.colorScheme.primary,
                            onAccentColor = MaterialTheme.colorScheme.onPrimary,
                            onStartDownload = { settingsViewModel?.startFaceModelDownload() },
                            onCancelDownload = { settingsViewModel?.cancelFaceModelDownload() }
                        )
                    }
                } else null
            )

            Spacer(modifier = Modifier.height(SpacingTokens.M))

            // 3. Smart Search (Semantic AI) Card
            OnboardingAiModelCard(
                title = stringResource(R.string.onboarding_semantic_title),
                subtitle = stringResource(R.string.onboarding_semantic_subtitle),
                statusText = when {
                    isModelDownloaded -> stringResource(R.string.onboarding_semantic_status_ready)
                    isDownloading -> "$downloadProgress%"
                    else -> stringResource(R.string.onboarding_semantic_status_size)
                },
                isStatusActive = isModelDownloaded,
                isDownloading = isDownloading,
                iconRes = R.drawable.ic_ms_auto_fix_high,
                iconShape = RoundedCornerShape(14.dp),
                containerColor = onboardingOuterTrayColor(),
                accentColor = MaterialTheme.colorScheme.primaryContainer,
                onAccentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                toggles = listOf(
                    AiModelToggle(
                        title = stringResource(R.string.onboarding_semantic_auto_title),
                        subtitle = stringResource(R.string.onboarding_semantic_auto_sub),
                        checked = autoIndexEnabled,
                        onCheckedChange = { settingsViewModel?.setSmartSearchAutoIndex(it) }
                    )
                ),
                downloadArea = if (!isModelDownloaded) {
                    {
                        AiModelDownloadArea(
                            isDownloading = isDownloading,
                            progress = downloadProgress,
                            bytesDownloaded = bytesDownloaded,
                            totalBytes = totalBytes,
                            speedBytesPerSec = speedBytesPerSec,
                            downloadButtonText = stringResource(R.string.onboarding_semantic_download_btn),
                            accentColor = MaterialTheme.colorScheme.primary,
                            onAccentColor = MaterialTheme.colorScheme.onPrimary,
                            onStartDownload = { settingsViewModel?.startModelDownload() },
                            onCancelDownload = { settingsViewModel?.cancelModelDownload() }
                        )
                    }
                } else null
            )

            Spacer(modifier = Modifier.height(SpacingTokens.S))
        }

        // Bottom Navigation Dock: Back & Finish Setup / Start Exploring
        val canExplore = isModelDownloaded || faceModelDownloaded || ocrModelDownloaded
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.S),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OnboardingNavigationDock(
                onBack = onBack,
                onNext = onFinish,
                nextText = stringResource(R.string.onboarding_action_finish),
                nextIconRes = R.drawable.ic_ms_check
            )

            if (!canExplore && !isDownloading && !isFaceDownloading && !isOcrDownloading) {
                Text(
                    text = stringResource(R.string.onboarding_ai_settings_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = SpacingTokens.XS)
                )
            }
        }
    }
}

/**
 * Auto-looping animated demo card illustrating Photon Gallery's 3 offline AI search modes:
 * People (face grouping), Text inside photos (OCR), and Scenes (semantic search).
 */
@Composable
internal fun SmartSearchLoopPreviewCard(
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val peopleMode = stringResource(R.string.onboarding_preview_mode_people)
    val peopleQuery = stringResource(R.string.onboarding_preview_query_people)
    val ocrMode = stringResource(R.string.onboarding_preview_mode_ocr)
    val ocrQuery = stringResource(R.string.onboarding_preview_query_ocr)
    val scenesMode = stringResource(R.string.onboarding_preview_mode_scenes)
    val scenesQuery = stringResource(R.string.onboarding_preview_query_scenes)
    val modes = remember(peopleMode, peopleQuery, ocrMode, ocrQuery, scenesMode, scenesQuery) {
        listOf(
            Triple(peopleMode, peopleQuery, R.drawable.ic_ms_person),
            Triple(ocrMode, ocrQuery, R.drawable.ic_ms_text_fields),
            Triple(scenesMode, scenesQuery, R.drawable.ic_ms_search_sparkle)
        )
    }

    var activeMode by remember { mutableIntStateOf(0) }
    var typedLength by remember { mutableIntStateOf(0) }
    var showResults by remember { mutableStateOf(false) }

    LaunchedEffect(activeMode, modes) {
        val fullQuery = modes[activeMode].second
        typedLength = 0
        showResults = false
        delay(180)
        for (i in 1..fullQuery.length) {
            typedLength = i
            delay(50)
        }
        delay(220)
        showResults = true
        delay(2400)
        showResults = false
        delay(220)
        activeMode = (activeMode + 1) % modes.size
    }

    val currentQuery = modes[activeMode].second.take(typedLength)
    val currentIcon = modes[activeMode].third
    val innerTileColor = onboardingInnerTileColor()
    val innerTileShadow = onboardingInnerTileShadowElevation()

    OnboardingCausticTray(
        modifier = modifier.fillMaxWidth(),
        phaseOffset = 3.9f
    ) {
        // Segment 0: Mode pills + Animated typing search bar
        Surface(
            shape = onboardingSegmentedTileShape(0, 2),
            color = innerTileColor,
            shadowElevation = innerTileShadow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                ) {
                    modes.forEachIndexed { idx, (label, _, iconRes) ->
                        val selected = idx == activeMode
                        Surface(
                            shape = ShapeFull,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                activeMode = idx
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Animated typing search bar
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = SpacingTokens.M, vertical = SpacingTokens.S),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(currentIcon),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(IconSizeTokens.S)
                        )
                        Text(
                            text = currentQuery.ifEmpty { stringResource(R.string.onboarding_preview_search_hint) },
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = if (currentQuery.isEmpty()) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }

        // Segment 1: Animated visual result cards tailored to the active mode
        Surface(
            shape = onboardingSegmentedTileShape(1, 2),
            color = innerTileColor,
            shadowElevation = innerTileShadow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.padding(12.dp)) {
                AnimatedContent(
                    targetState = if (showResults) activeMode else -1,
                    transitionSpec = {
                        (
                            fadeIn(animationSpec = tween(MotionTokens.Durations.MEDIUM, easing = MotionTokens.EmphasizedDecelerateEasing)) +
                                slideInHorizontally(
                                    animationSpec = tween(MotionTokens.Durations.MEDIUM, easing = MotionTokens.EmphasizedEasing),
                                    initialOffsetX = { (it * 0.08f).toInt() }
                                )
                            ).togetherWith(
                            fadeOut(animationSpec = tween(MotionTokens.Durations.SHORT, easing = MotionTokens.EmphasizedAccelerateEasing))
                        )
                    },
                    label = "SmartSearchLoopResults"
                ) { state ->
                    if (state < 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                        ) {
                            repeat(3) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(64.dp)
                                ) {}
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                        ) {
                            repeat(3) { idx ->
                                val isHighlight = idx == 0
                                val bgColor = if (isHighlight) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                }
                                val fgColor = if (isHighlight) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = bgColor,
                                    contentColor = fgColor,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(64.dp)
                                ) {
                                    when (state) {
                                        0 -> {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.fillMaxSize()
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = fgColor.copy(alpha = 0.14f),
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        1 -> {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(0.75f)
                                                        .height(5.dp)
                                                        .clip(ShapeFull)
                                                        .background(fgColor.copy(alpha = 0.22f))
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(if (isHighlight) 0.9f else 0.7f)
                                                        .height(7.dp)
                                                        .clip(ShapeFull)
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (isHighlight) 0.85f else 0.55f))
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(0.55f)
                                                        .height(5.dp)
                                                        .clip(ShapeFull)
                                                        .background(fgColor.copy(alpha = 0.22f))
                                                )
                                            }
                                        }

                                        else -> {
                                            val sceneIcon = when (idx) {
                                                0 -> R.drawable.ic_ms_wb_twilight
                                                1 -> R.drawable.ic_ms_photo_camera
                                                else -> R.drawable.ic_ms_image
                                            }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.fillMaxSize()
                                            ) {
                                                Icon(
                                                    imageVector = ImageVector.vectorResource(sceneIcon),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(22.dp)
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
 * Interactive Live Theme Preview Card.
 * Displays a realistic miniature gallery viewport that reactively updates
 * when theme mode, AMOLED black, and accent color palettes change.
 */
@Composable
internal fun OnboardingLiveThemePreview(
    isCurrentlyDark: Boolean,
    useAmoledBlack: Boolean,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var selectedPhotoIndex by remember { mutableIntStateOf(0) }

    val frameColor = onboardingInnerTileColor()
    val frameShadow = onboardingInnerTileShadowElevation()
    val canvasColor = if (useAmoledBlack && isCurrentlyDark) {
        Color.Black
    } else if (isCurrentlyDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    val animatedCanvasColor by animateColorAsState(
        targetValue = canvasColor,
        animationSpec = MotionTokens.defaultEffectsSpec(),
        label = "LivePreviewCanvasBg"
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = frameColor,
        shadowElevation = frameShadow,
        modifier = modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = animatedCanvasColor,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Compact Top Bar ("Photos · Today" + "1 selected")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = stringResource(R.string.nav_photos),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.today),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        shape = ShapeFull,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                        shadowElevation = 0.dp
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_preview_selected, 1),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                // 3 Curated Editorial Gouache Illustration Cells (1.25f / 1f / 1f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val previewTiles = remember {
                        listOf(
                            Triple(0, R.drawable.onboarding_preview_person, 1.25f),
                            Triple(1, R.drawable.onboarding_preview_coast, 1.0f),
                            Triple(2, R.drawable.onboarding_preview_botanical, 1.0f)
                        )
                    }

                    previewTiles.forEach { (idx, drawableRes, weightVal) ->
                        val isSelected = selectedPhotoIndex == idx
                        Box(
                            modifier = Modifier
                                .weight(weightVal)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    if (isSelected) {
                                        Modifier
                                            .background(MaterialTheme.colorScheme.primary)
                                            .padding(2.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selectedPhotoIndex = idx
                                }
                        ) {
                            Image(
                                painter = painterResource(id = drawableRes),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alignment = if (idx == 0) Alignment.TopCenter else Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            )

                            when (idx) {
                                0 -> {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = Color.Black.copy(alpha = 0.48f),
                                        shadowElevation = 0.dp,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(5.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.onboarding_preview_raw),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 8.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }

                                1 -> {
                                    Surface(
                                        shape = ShapeFull,
                                        color = Color.Black.copy(alpha = 0.56f),
                                        shadowElevation = 0.dp,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_play_arrow),
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(10.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.onboarding_preview_duration),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 8.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                2 -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        shadowElevation = 0.dp,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(5.dp)
                                            .size(18.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_favorite_filled),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(10.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (isSelected) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    shadowElevation = 1.dp,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                        .size(18.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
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
    }
}

/**
 * Color Swatch Item on Step 1 (Look & Feel).
 */
@Composable
internal fun ColorSwatchItem(
    title: String,
    color: Color,
    isSelected: Boolean,
    isDynamic: Boolean,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(78.dp)
            .padding(vertical = SpacingTokens.XS)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                }
        ) {
            if (isSelected) {
                Surface(
                    modifier = Modifier.size(56.dp),
                    shape = ShapeMedium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shadowElevation = 0.dp
                ) {}
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(if (isSelected) 46.dp else 48.dp)
                    .clip(ShapeMedium)
                    .background(color)
            ) {
                if (isDynamic) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_palette),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(IconSizeTokens.M)
                    )
                } else if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .background(MaterialTheme.colorScheme.surface, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(IconSizeTokens.S)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.XS))

        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                letterSpacing = (-0.2).sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Individual Elevated Granular Permission Card.
 */
@Composable
internal fun PermissionBlockCard(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    icon: ImageVector,
    iconShape: Shape,
    containerColor: Color,
    contentColor: Color,
    cardShape: Shape = ShapeLarge,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val badgeColor = if (isGranted) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val badgeContentColor = if (isGranted) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val cardColor by animateColorAsState(
        targetValue = containerColor,
        animationSpec = MotionTokens.fastEffectsSpec(),
        label = "PermissionCardColor"
    )

    Surface(
        shape = cardShape,
        color = cardColor,
        shadowElevation = onboardingInnerTileShadowElevation(),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isGranted) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = iconShape,
                color = badgeColor,
                contentColor = badgeContentColor,
                modifier = Modifier.size(42.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(IconSizeTokens.L)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = (-0.2).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (isGranted) {
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.onboarding_perm_allowed),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            } else {
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClick()
                    },
                    shape = ShapeFull,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_perm_allow),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

internal data class AiModelToggle(
    val title: String,
    val subtitle: String,
    val checked: Boolean,
    val onCheckedChange: (Boolean) -> Unit
)

/**
 * Clean, minimal M3 Expressive AI model card for Step 3 onboarding.
 * Replaces multi-layered boxes with one header row and one unified tonal control surface.
 */
@Composable
internal fun OnboardingAiModelCard(
    title: String,
    subtitle: String,
    statusText: String,
    isStatusActive: Boolean,
    isDownloading: Boolean,
    @DrawableRes iconRes: Int,
    iconShape: Shape,
    containerColor: Color,
    accentColor: Color,
    onAccentColor: Color,
    toggles: List<AiModelToggle>,
    downloadArea: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val innerTileColor = onboardingInnerTileColor()
    val innerTileShadow = onboardingInnerTileShadowElevation()
    val totalSegments = 1 + toggles.size + (if (downloadArea != null) 1 else 0)

    OnboardingCausticTray(
        trayColor = containerColor,
        phaseOffset = title.length * 0.43f
    ) {
        // Segment 0: Header (Icon + Title/Subtitle + Status Pill)
        Surface(
            shape = onboardingSegmentedTileShape(0, totalSegments),
            color = innerTileColor,
            shadowElevation = innerTileShadow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = iconShape,
                    color = accentColor,
                    contentColor = onAccentColor,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = ImageVector.vectorResource(iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    color = when {
                        isStatusActive -> accentColor
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = when {
                        isStatusActive -> onAccentColor
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    shape = ShapeFull
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Segments 1..N: Individual toggle tiles
        toggles.forEachIndexed { idx, toggle ->
            Surface(
                shape = onboardingSegmentedTileShape(1 + idx, totalSegments),
                color = innerTileColor,
                shadowElevation = innerTileShadow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            toggle.onCheckedChange(!toggle.checked)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = toggle.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = toggle.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Switch(
                        checked = toggle.checked,
                        onCheckedChange = { checked ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            toggle.onCheckedChange(checked)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }
            }
        }

        // Optional bottom download segment
        if (downloadArea != null) {
            Surface(
                shape = onboardingSegmentedTileShape(totalSegments - 1, totalSegments),
                color = innerTileColor,
                shadowElevation = innerTileShadow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    downloadArea()
                }
            }
        }
    }
}

@Composable
internal fun AiModelDownloadArea(
    isDownloading: Boolean,
    progress: Int,
    bytesDownloaded: Long,
    totalBytes: Long,
    speedBytesPerSec: Long,
    downloadButtonText: String,
    accentColor: Color,
    onAccentColor: Color,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    if (isDownloading) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.S)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.onboarding_download_progress, progress),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accentColor
                )
                Text(
                    text = if (bytesDownloaded > 0L) "${formatBytesMb(bytesDownloaded)} / ${formatBytesMb(totalBytes)}" else formatBytesMb(totalBytes),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LinearWavyProgressIndicator(
                progress = { progress / 100f },
                wavelength = WavyProgressTokens.LinearWavelength,
                waveSpeed = WavyProgressTokens.CalmWaveSpeed,
                color = accentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_bolt),
                        contentDescription = stringResource(R.string.onboarding_speed_cd),
                        tint = accentColor,
                        modifier = Modifier.size(IconSizeTokens.S)
                    )
                    val speedText = formatTransferSpeed(
                        speedBytesPerSec,
                        stringResource(R.string.onboarding_speed_calculating)
                    )
                    Text(
                        text = stringResource(R.string.onboarding_download_speed, speedText),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCancelDownload()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    } else {
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onStartDownload()
            },
            shape = ShapeFull,
            colors = ButtonDefaults.buttonColors(
                containerColor = accentColor,
                contentColor = onAccentColor
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .pressScale()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S)
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                    contentDescription = null,
                    modifier = Modifier.size(IconSizeTokens.S)
                )
                Text(
                    text = downloadButtonText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}
