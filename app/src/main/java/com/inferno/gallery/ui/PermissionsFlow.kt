@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.inferno.gallery.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.ui.components.BigOnboardingLanguagePill
import com.inferno.gallery.ui.components.FloatingGalleryBackground
import com.inferno.gallery.ui.components.LanguageSelectionDialog
import com.inferno.gallery.ui.components.getCurrentAppLanguageTag
import com.inferno.gallery.ui.components.setAppLanguage
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.utils.pressScale
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Checks whether storage/media permissions required by the current Android SDK level are granted.
 */
fun hasStoragePermissions(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        if (Environment.isExternalStorageManager()) {
            return true
        }
    }
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val readImages = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_IMAGES
        ) == PackageManager.PERMISSION_GRANTED
        val readVideos = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VIDEO
        ) == PackageManager.PERMISSION_GRANTED
        val partialMedia = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ) == PackageManager.PERMISSION_GRANTED
        } else false
        (readImages && readVideos) || readImages || partialMedia
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }
}

/**
 * Utility to format byte counts into human-readable MB strings.
 */
internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

/**
 * Utility to format network transfer speeds into human-readable strings.
 */
internal fun formatSpeed(bytesPerSec: Long, calculatingLabel: String): String {
    if (bytesPerSec <= 0L) return calculatingLabel
    val mbPerSec = bytesPerSec.toDouble() / (1024.0 * 1024.0)
    return if (mbPerSec >= 1.0) {
        String.format(Locale.US, "%.1f MB/s", mbPerSec)
    } else {
        val kbPerSec = bytesPerSec.toDouble() / 1024.0
        String.format(Locale.US, "%.0f KB/s", kbPerSec)
    }
}

/**
 * Expressive Material 3 four-step stadium indicator with spring morphing animation.
 */
@Composable
internal fun OnboardingStepIndicator(
    currentStep: Int,
    totalSteps: Int = 4,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until totalSteps) {
            val isSelected = i == currentStep
            val isPast = i < currentStep

            val width by animateDpAsState(
                targetValue = if (isSelected) 28.dp else 8.dp,
                animationSpec = MotionTokens.gentleSpring(),
                label = "StepIndicatorWidth_$i"
            )

            val color by animateColorAsState(
                targetValue = when {
                    isSelected -> MaterialTheme.colorScheme.primary
                    isPast -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                },
                animationSpec = MotionTokens.fastEffectsSpec(),
                label = "StepIndicatorColor_$i"
            )

            Box(
                modifier = Modifier
                    .height(6.dp)
                    .width(width)
                    .clip(ShapeFull)
                    .background(color)
            )
        }
    }
}

/**
 * Photon Gallery Material 3 Expressive Setup Wizard.
 *
 * 4 Guided Expressive Steps with Back & Next navigation dock:
 * - Step 0: Welcome, Cinematic App Intro & Big Pill Language Selector
 * - Step 1: Privacy Guarantee & Granular Media & Storage Permissions
 * - Step 2: Look & Feel Customization with Interactive Live Theme Viewport
 * - Step 3: On-Device AI Setup (Smart Search & Face Recognition) with Live Speed & Model Size Metrics
 */
@Composable
fun PermissionOnboardingScreen(
    photosGranted: Boolean,
    videosGranted: Boolean,
    allFilesGranted: Boolean,
    onGrantMediaClick: () -> Unit,
    onGrantAllFilesClick: () -> Unit,
    onContinueClick: () -> Unit,
    settingsViewModel: SettingsViewModel? = null,
    initialStep: Int = 0,
    modifier: Modifier = Modifier
) {
    var currentStep by rememberSaveable { mutableIntStateOf(initialStep) }
    var previousStep by rememberSaveable { mutableIntStateOf(initialStep) }

    BackHandler(enabled = currentStep > 0) {
        previousStep = currentStep
        currentStep -= 1
    }

    val resolvedSettingsViewModel: SettingsViewModel? = settingsViewModel ?: runCatching {
        val context = LocalContext.current
        if (context is ViewModelStoreOwner) {
            viewModel<SettingsViewModel>(viewModelStoreOwner = context)
        } else {
            null
        }
    }.getOrNull()

    val allGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        photosGranted && videosGranted && allFilesGranted
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        photosGranted && allFilesGranted
    } else {
        photosGranted
    }

    val waveTimeState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    waveTimeState.floatValue += dt
                }
                lastNanos = frameNanos
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { paddingValues ->
        FloatingGalleryBackground(
            modifier = Modifier.fillMaxSize()
        ) {
            CompositionLocalProvider(LocalOnboardingWaveTime provides waveTimeState) {
                Box(modifier = Modifier.fillMaxSize()) {
                    OnboardingCornerWatermark(
                        currentStep = currentStep,
                        modifier = Modifier.align(Alignment.TopEnd)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues)
                    ) {
                        // Pinned 4-Step Stadium Progress Indicator + numeric counter
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SpacingTokens.XL, vertical = SpacingTokens.M),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OnboardingStepIndicator(currentStep = currentStep, totalSteps = 4)
                            Text(
                                text = stringResource(R.string.onboarding_step_counter, currentStep + 1, 4),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedContent(
                            targetState = currentStep,
                            transitionSpec = {
                                val forward = targetState > initialState
                                val slideSpec = tween<IntOffset>(
                                    durationMillis = MotionTokens.Durations.LONG,
                                    easing = MotionTokens.EmphasizedEasing
                                )
                                val fadeInSpec = tween<Float>(
                                    durationMillis = MotionTokens.Durations.MEDIUM,
                                    delayMillis = MotionTokens.Durations.SHORT,
                                    easing = MotionTokens.EmphasizedDecelerateEasing
                                )
                                val fadeOutSpec = tween<Float>(
                                    durationMillis = MotionTokens.Durations.SHORT,
                                    easing = MotionTokens.EmphasizedAccelerateEasing
                                )
                                if (forward) {
                                    (
                                        slideInHorizontally(
                                            animationSpec = slideSpec,
                                            initialOffsetX = { fullWidth -> (fullWidth * 0.28f).toInt() }
                                        ) + fadeIn(animationSpec = fadeInSpec)
                                        ).togetherWith(
                                        slideOutHorizontally(
                                            animationSpec = slideSpec,
                                            targetOffsetX = { fullWidth -> -(fullWidth * 0.28f).toInt() }
                                        ) + fadeOut(animationSpec = fadeOutSpec)
                                    ).apply {
                                        targetContentZIndex = 1f
                                    }
                                } else {
                                    (
                                        slideInHorizontally(
                                            animationSpec = slideSpec,
                                            initialOffsetX = { fullWidth -> -(fullWidth * 0.28f).toInt() }
                                        ) + fadeIn(animationSpec = fadeInSpec)
                                        ).togetherWith(
                                        slideOutHorizontally(
                                            animationSpec = slideSpec,
                                            targetOffsetX = { fullWidth -> (fullWidth * 0.28f).toInt() }
                                        ) + fadeOut(animationSpec = fadeOutSpec)
                                    ).apply {
                                        targetContentZIndex = 0f
                                    }
                                }
                            },
                            label = "OnboardingStepTransition",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) { step ->
                            when (step) {
                                0 -> SetupIntroPage(
                                    onContinue = {
                                        previousStep = 0
                                        currentStep = 1
                                    }
                                )

                                1 -> SetupPermissionsPage(
                                    photosGranted = photosGranted,
                                    videosGranted = videosGranted,
                                    allFilesGranted = allFilesGranted,
                                    allGranted = allGranted,
                                    onGrantMediaClick = onGrantMediaClick,
                                    onGrantAllFilesClick = onGrantAllFilesClick,
                                    onBack = {
                                        previousStep = 1
                                        currentStep = 0
                                    },
                                    onContinue = {
                                        previousStep = 1
                                        currentStep = 2
                                    }
                                )

                                2 -> SetupLooksFeelPage(
                                    settingsViewModel = resolvedSettingsViewModel,
                                    onBack = {
                                        previousStep = 2
                                        currentStep = 1
                                    },
                                    onContinue = {
                                        previousStep = 2
                                        currentStep = 3
                                    }
                                )

                                3 -> SetupAiPage(
                                    settingsViewModel = resolvedSettingsViewModel,
                                    onBack = {
                                        previousStep = 3
                                        currentStep = 2
                                    },
                                    onFinish = onContinueClick
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Half-cropped, softly fading Material Symbol watermark in the top-right corner for Steps 1–3.
 * Step 0 stays clean so the centered app emblem owns the welcome screen.
 */
@Composable
internal fun OnboardingCornerWatermark(
    currentStep: Int,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "CornerWatermarkFloat")
    val driftY by infiniteTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "WatermarkDriftY"
    )
    val swayDeg by infiniteTransition.animateFloat(
        initialValue = -14f,
        targetValue = -10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "WatermarkSway"
    )
    val watermarkTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.085f)

    AnimatedContent(
        targetState = currentStep,
        transitionSpec = {
            val forward = targetState > initialState
            (
                slideInHorizontally(
                    animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.EmphasizedEasing),
                    initialOffsetX = { fullWidth -> (fullWidth * if (forward) 0.18f else -0.18f).toInt() }
                ) + fadeIn(
                    animationSpec = tween(MotionTokens.Durations.MEDIUM, delayMillis = MotionTokens.Durations.SHORT, easing = MotionTokens.EmphasizedDecelerateEasing)
                )
                ).togetherWith(
                slideOutHorizontally(
                    animationSpec = tween(MotionTokens.Durations.MEDIUM, easing = MotionTokens.EmphasizedEasing),
                    targetOffsetX = { fullWidth -> (fullWidth * if (forward) -0.18f else 0.18f).toInt() }
                ) + fadeOut(
                    animationSpec = tween(MotionTokens.Durations.SHORT, easing = MotionTokens.EmphasizedAccelerateEasing)
                )
            )
        },
        label = "CornerWatermarkTransition",
        modifier = modifier
    ) { step ->
        val iconRes: Int? = when (step) {
            1 -> R.drawable.ic_ms_shield_lock
            2 -> R.drawable.ic_ms_palette
            3 -> R.drawable.ic_ms_search_sparkle
            else -> null
        }
        if (iconRes != null) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = watermarkTint,
                modifier = Modifier
                    .size(240.dp)
                    .offset(x = 64.dp, y = (-32 + driftY).dp)
                    .graphicsLayer {
                        rotationZ = swayDeg
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                center = Offset(
                                    size.width * 0.72f,
                                    size.height * 0.28f
                                ),
                                radius = size.minDimension * 0.78f
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            )
        } else {
            Spacer(modifier = Modifier.size(1.dp))
        }
    }
}

/**
 * Segmented corner shape matching the full-screen viewer toolbar pill:
 * large outer corners (20.dp) on first/last items, tight 8.dp inner corners between adjacent tiles.
 */
internal fun onboardingSegmentedTileShape(
    index: Int,
    total: Int,
    outerRadius: Dp = 20.dp,
    innerRadius: Dp = 8.dp
): RoundedCornerShape = when {
    total <= 1 -> RoundedCornerShape(outerRadius)

    index == 0 -> RoundedCornerShape(
        topStart = outerRadius,
        topEnd = outerRadius,
        bottomStart = innerRadius,
        bottomEnd = innerRadius
    )

    index == total - 1 -> RoundedCornerShape(
        topStart = innerRadius,
        topEnd = innerRadius,
        bottomStart = outerRadius,
        bottomEnd = outerRadius
    )

    else -> RoundedCornerShape(innerRadius)
}

internal val LocalOnboardingWaveTime = compositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

/**
 * Translucent outer tray surface for two-layer onboarding cards so the animated
 * liquid background waves subtly shine through without muddying the inner tiles.
 */
@Composable
internal fun onboardingOuterTrayColor(): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (isDark) {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.54f)
    } else {
        lerp(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.primary,
            0.08f
        ).copy(alpha = 0.72f)
    }
}

/**
 * Two-layer onboarding card tray with an organic "Caustic Pool" color drift
 * synced to the background wave clock, visible through the translucent tray & tile gaps.
 */
@Composable
internal fun OnboardingCausticTray(
    modifier: Modifier = Modifier,
    trayColor: Color = onboardingOuterTrayColor(),
    phaseOffset: Float = 0f,
    content: @Composable ColumnScope.() -> Unit
) {
    val waveTime = LocalOnboardingWaveTime.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val primaryTint = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.34f else 0.46f)
    val tertiaryTint = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = if (isDark) 0.18f else 0.28f)

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = trayColor,
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val t = waveTime.value * 0.62f + phaseOffset
                    val cx = size.width * (0.5f + 0.42f * sin(t * 1.31f + cos(t * 0.63f)))
                    val cy = size.height * (0.5f + 0.38f * cos(t * 0.97f + 0.9f))
                    val radius = max(size.width, size.height) * 0.68f
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(primaryTint, tertiaryTint, Color.Transparent),
                            center = Offset(cx, cy),
                            radius = radius
                        )
                    )
                }
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}

/**
 * Elevated borderless inner tile surface for two-layer onboarding trays.
 * Pairs lifted porcelain white in light mode with soft shadow so tile edges stay crisp without outlines.
 */
@Composable
internal fun onboardingInnerTileColor(): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f)
    } else {
        Color.White.copy(alpha = 0.96f)
    }
}

@Composable
internal fun onboardingInnerTileShadowElevation(): Dp {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (isDark) 0.dp else 1.5.dp
}

/**
 * Unified Back and Next navigation dock replacing legacy single full-width button.
 */
@Composable
internal fun OnboardingNavigationDock(
    onNext: () -> Unit,
    nextText: String,
    onBack: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") nextIconRes: Int? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            FilledTonalButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onBack()
                },
                shape = ShapeFull,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .weight(0.9f)
                    .height(58.dp)
                    .pressScale()
            ) {
                Text(
                    text = stringResource(R.string.onboarding_action_back),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onNext()
            },
            shape = ShapeFull,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .weight(if (onBack != null) 1.4f else 1f)
                .height(58.dp)
                .pressScale()
        ) {
            Text(
                text = nextText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}

/**
 * Step 0: App Intro Screen featuring the Floating Gallery Background,
 * Dynamic Themed Circular App Icon, App Title & Tagline, and a Big Pill Language Selector.
 */
@Composable
internal fun SetupIntroPage(
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showLanguageDialog by remember { mutableStateOf(false) }
    var currentLanguageTag by remember { mutableStateOf(getCurrentAppLanguageTag(context)) }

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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpacingTokens.XL, vertical = SpacingTokens.L)
    ) {
        val contentMinHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = contentMinHeight),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top: Hero + Minimal Feature List
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = SpacingTokens.M),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ExpressiveOnboardingHero(
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(SpacingTokens.XL))

                    val introHighlights = listOf(
                        R.drawable.ic_ms_check_circle to stringResource(R.string.onboarding_highlight_opensource),
                        R.drawable.ic_ms_shield_lock to stringResource(R.string.onboarding_highlight_zero_cloud),
                        R.drawable.ic_ms_search to stringResource(R.string.onboarding_highlight_smart_search),
                        R.drawable.ic_ms_tune to stringResource(R.string.onboarding_highlight_editor)
                    )

                    val innerTileColor = onboardingInnerTileColor()
                    val innerTileShadow = onboardingInnerTileShadowElevation()
                    OnboardingCausticTray(
                        phaseOffset = 0.0f,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        introHighlights.forEachIndexed { index, (iconRes, label) ->
                            Surface(
                                shape = onboardingSegmentedTileShape(index, introHighlights.size),
                                color = innerTileColor,
                                shadowElevation = innerTileShadow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(iconRes),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(SpacingTokens.L))

                // Bottom: Big Pill Language Badge + "Get Started" Primary Action Button
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = SpacingTokens.S),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.M)
                ) {
                    BigOnboardingLanguagePill(
                        currentLanguageTag = currentLanguageTag,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showLanguageDialog = true
                        }
                    )

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onContinue()
                        },
                        shape = ShapeFull,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(76.dp)
                            .pressScale()
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_action_get_started),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Step 1: Media & Storage Permissions Screen with Privacy Guarantee and Granular Permission Cards.
 */
@Composable
internal fun SetupPermissionsPage(
    photosGranted: Boolean,
    videosGranted: Boolean,
    allFilesGranted: Boolean,
    allGranted: Boolean,
    onGrantMediaClick: () -> Unit,
    onGrantAllFilesClick: () -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    val mediaGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        photosGranted && videosGranted
    } else {
        photosGranted
    }
    val showAllFilesCard = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpacingTokens.XL, vertical = SpacingTokens.M),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val contentMinHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = contentMinHeight),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    Spacer(modifier = Modifier.height(SpacingTokens.M))

                    Text(
                        text = stringResource(R.string.onboarding_permissions_header),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(SpacingTokens.XS))

                    Text(
                        text = stringResource(R.string.onboarding_permissions_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(SpacingTokens.XL))

                    // Two-layer segmented tonal Permission Tray (matches viewer toolbar pill)
                    val permTotal = if (showAllFilesCard) 2 else 1
                    val permTileColor = onboardingInnerTileColor()
                    OnboardingCausticTray(
                        phaseOffset = 1.4f,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        PermissionBlockCard(
                            title = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                stringResource(R.string.onboarding_perm_photos_videos_title)
                            } else {
                                stringResource(R.string.onboarding_perm_storage_title)
                            },
                            subtitle = stringResource(R.string.onboarding_perm_photos_videos_desc),
                            isGranted = mediaGranted,
                            icon = ImageVector.vectorResource(R.drawable.ic_ms_photo_album),
                            iconShape = RoundedCornerShape(14.dp),
                            containerColor = permTileColor,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            cardShape = onboardingSegmentedTileShape(0, permTotal),
                            onClick = onGrantMediaClick
                        )

                        if (showAllFilesCard) {
                            PermissionBlockCard(
                                title = stringResource(R.string.onboarding_perm_all_files_title),
                                subtitle = stringResource(R.string.onboarding_perm_all_files_desc),
                                isGranted = allFilesGranted,
                                icon = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                                iconShape = RoundedCornerShape(14.dp),
                                containerColor = permTileColor,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                cardShape = onboardingSegmentedTileShape(1, permTotal),
                                onClick = onGrantAllFilesClick
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(SpacingTokens.M))
                }
            }
        }

        // Bottom Action Dock: Back & (Grant or Next) Buttons
        OnboardingNavigationDock(
            onBack = onBack,
            onNext = {
                when {
                    !mediaGranted -> onGrantMediaClick()
                    showAllFilesCard && !allFilesGranted -> onGrantAllFilesClick()
                    else -> onContinue()
                }
            },
            nextText = if (allGranted) {
                stringResource(R.string.onboarding_action_next)
            } else {
                stringResource(R.string.onboarding_action_grant)
            },
            nextIconRes = if (allGranted) R.drawable.ic_ms_chevron_right else null
        )
    }
}

/**
 * Material 3 Expressive Onboarding Hero.
 * Features a circular dynamic themed app icon and refined typography.
 */
@Composable
internal fun ExpressiveOnboardingHero(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Single clean M3 Expressive app icon (no layered/rotated card stack)
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 0.dp,
            modifier = Modifier.size(104.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_launcher_monochrome),
                    contentDescription = stringResource(R.string.app_name),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .size(128.dp)
                        .graphicsLayer(scaleX = 1.55f, scaleY = 1.55f)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.onboarding_welcome_to),
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.4.sp
            ),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(SpacingTokens.XS))

        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 36.sp,
                letterSpacing = (-0.5).sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(SpacingTokens.M))

        Text(
            text = stringResource(R.string.onboarding_welcome_tagline),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 15.sp,
                lineHeight = 22.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = SpacingTokens.M)
        )
    }
}
