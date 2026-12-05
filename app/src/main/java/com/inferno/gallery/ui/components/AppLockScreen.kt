@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.inferno.gallery.ui.components

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.inferno.gallery.R
import com.inferno.gallery.data.AppLockAuthManager
import com.inferno.gallery.ui.theme.ExpressiveShapes
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLargeIncreased
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class AppLockDialogMode {
    SETUP,
    CHANGE_PIN,
    VERIFY_TO_DISABLE,
    VERIFY_TO_ENABLE_BIOMETRIC,
    VERIFY_TO_DISABLE_BIOMETRIC
}

private enum class AppLockPinStage {
    VERIFY_CURRENT_PIN,
    ENTER_NEW_PIN,
    CONFIRM_NEW_PIN
}

/**
 * Full-screen Material 3 Expressive lock screen blocking access to Photon Gallery
 * until unlocked via custom 4-digit PIN or strong biometric authentication.
 */
@Composable
fun AppLockOverlay(
    authManager: AppLockAuthManager,
    biometricEnabled: Boolean,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutSeconds by remember { mutableIntStateOf(authManager.getRemainingLockoutSeconds(context)) }
    var hasPromptedThisLockSession by remember { mutableStateOf(false) }
    val shakeOffset = remember { Animatable(0f) }
    val canUseBiometrics = remember(biometricEnabled, context) {
        biometricEnabled && authManager.canAuthenticateWithBiometrics(context)
    }

    // Pressing Back exits the app instead of dismissing the lock screen
    BackHandler {
        (context as? Activity)?.finish()
    }

    val isLockedOut = lockoutSeconds > 0
    LaunchedEffect(isLockedOut) {
        if (isLockedOut) {
            while (lockoutSeconds > 0) {
                delay(500L)
                lockoutSeconds = authManager.getRemainingLockoutSeconds(context)
            }
            errorMessage = null
        }
    }

    fun triggerBiometricIfReady() {
        if (canUseBiometrics && activity != null && !hasPromptedThisLockSession &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            hasPromptedThisLockSession = true
            authManager.authenticateWithBiometrics(
                activity = activity,
                onSuccess = {
                    enteredPin = ""
                    errorMessage = null
                    onUnlocked()
                },
                onNegativeButton = {},
                onFailure = {}
            )
        }
    }

    // Trigger biometrics only once when RESUMED, and re-arm on ON_STOP
    LaunchedEffect(canUseBiometrics) {
        triggerBiometricIfReady()
    }

    DisposableEffect(lifecycleOwner, canUseBiometrics) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> triggerBiometricIfReady()
                Lifecycle.Event.ON_STOP -> hasPromptedThisLockSession = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val cancelText = stringResource(R.string.action_cancel)
    val incorrectPinText = stringResource(R.string.toast_pin_incorrect)
    val activeSubtitle = when {
        lockoutSeconds > 0 -> stringResource(R.string.applock_lockout_wait, lockoutSeconds)
        errorMessage != null -> errorMessage!!
        canUseBiometrics -> stringResource(R.string.applock_prompt_pin_biometric)
        else -> stringResource(R.string.applock_prompt_pin_only)
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {},
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            SecurityPinKeypad(
                title = stringResource(R.string.applock_locked_title),
                subtitle = activeSubtitle,
                isErrorSubtitle = errorMessage != null || lockoutSeconds > 0,
                stepLabel = null,
                enteredPin = enteredPin,
                showBiometricKey = canUseBiometrics,
                shakeOffset = shakeOffset.value,
                onDigitPress = { digit ->
                    if (lockoutSeconds > 0) return@SecurityPinKeypad
                    if (enteredPin.length < 4) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        errorMessage = null
                        val newPin = enteredPin + digit
                        enteredPin = newPin

                        if (newPin.length == 4) {
                            val currentLockout = authManager.getRemainingLockoutSeconds(context)
                            if (currentLockout > 0) {
                                lockoutSeconds = currentLockout
                                enteredPin = ""
                            } else if (authManager.verifyPin(context, newPin)) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                enteredPin = ""
                                errorMessage = null
                                onUnlocked()
                            } else {
                                coroutineScope.launch {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    shakeOffset.animateTo(20f, spring(stiffness = Spring.StiffnessHigh))
                                    shakeOffset.animateTo(-20f, spring(stiffness = Spring.StiffnessHigh))
                                    shakeOffset.animateTo(10f, spring(stiffness = Spring.StiffnessHigh))
                                    shakeOffset.animateTo(0f, spring(stiffness = Spring.StiffnessHigh))
                                    enteredPin = ""
                                    val newLockout = authManager.getRemainingLockoutSeconds(context)
                                    if (newLockout > 0) {
                                        lockoutSeconds = newLockout
                                    } else {
                                        errorMessage = incorrectPinText
                                    }
                                }
                            }
                        }
                    }
                },
                onBackspace = {
                    if (enteredPin.isNotEmpty()) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        enteredPin = enteredPin.dropLast(1)
                    }
                },
                onBiometricPress = {
                    activity?.let {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        authManager.authenticateWithBiometrics(
                            activity = it,
                            negativeButtonText = cancelText,
                            onSuccess = {
                                enteredPin = ""
                                errorMessage = null
                                onUnlocked()
                            },
                            onNegativeButton = {},
                            onFailure = {}
                        )
                    }
                }
            )
        }
    }
}

/**
 * Full-screen dialog handling App Lock PIN setup, PIN change, and verification before disabling.
 */
@Composable
fun AppLockPinFlowDialog(
    mode: AppLockDialogMode,
    authManager: AppLockAuthManager,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    var stage by remember(mode) {
        mutableStateOf(
            when (mode) {
                AppLockDialogMode.SETUP -> AppLockPinStage.ENTER_NEW_PIN
                AppLockDialogMode.CHANGE_PIN,
                AppLockDialogMode.VERIFY_TO_DISABLE,
                AppLockDialogMode.VERIFY_TO_ENABLE_BIOMETRIC,
                AppLockDialogMode.VERIFY_TO_DISABLE_BIOMETRIC -> AppLockPinStage.VERIFY_CURRENT_PIN
            }
        )
    }
    var enteredPin by remember { mutableStateOf("") }
    var firstEnteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutSeconds by remember { mutableIntStateOf(authManager.getRemainingLockoutSeconds(context)) }
    val shakeOffset = remember { Animatable(0f) }

    val isLockedOut = lockoutSeconds > 0
    LaunchedEffect(isLockedOut) {
        if (isLockedOut) {
            while (lockoutSeconds > 0) {
                delay(500L)
                lockoutSeconds = authManager.getRemainingLockoutSeconds(context)
            }
            errorMessage = null
        }
    }

    suspend fun triggerShake(message: String?) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        shakeOffset.animateTo(20f, spring(stiffness = Spring.StiffnessHigh))
        shakeOffset.animateTo(-20f, spring(stiffness = Spring.StiffnessHigh))
        shakeOffset.animateTo(10f, spring(stiffness = Spring.StiffnessHigh))
        shakeOffset.animateTo(0f, spring(stiffness = Spring.StiffnessHigh))
        enteredPin = ""
        errorMessage = message
    }

    val title = when (stage) {
        AppLockPinStage.VERIFY_CURRENT_PIN -> when (mode) {
            AppLockDialogMode.VERIFY_TO_DISABLE -> stringResource(R.string.applock_disable_title)
            AppLockDialogMode.VERIFY_TO_ENABLE_BIOMETRIC -> stringResource(R.string.applock_enable_bio_title)
            AppLockDialogMode.VERIFY_TO_DISABLE_BIOMETRIC -> stringResource(R.string.applock_disable_bio_title)
            else -> stringResource(R.string.applock_verify_current_title)
        }
        AppLockPinStage.ENTER_NEW_PIN -> if (mode == AppLockDialogMode.CHANGE_PIN) {
            stringResource(R.string.applock_enter_new_title)
        } else {
            stringResource(R.string.applock_create_title)
        }
        AppLockPinStage.CONFIRM_NEW_PIN -> stringResource(R.string.applock_confirm_pin_title)
    }

    val isLockedOutInVerifyStage = stage == AppLockPinStage.VERIFY_CURRENT_PIN && lockoutSeconds > 0
    val subtitle = when {
        isLockedOutInVerifyStage -> stringResource(R.string.applock_lockout_wait, lockoutSeconds)
        errorMessage != null -> errorMessage!!
        stage == AppLockPinStage.VERIFY_CURRENT_PIN -> stringResource(R.string.applock_verify_current_sub)
        stage == AppLockPinStage.ENTER_NEW_PIN -> stringResource(R.string.applock_choose_new_sub)
        else -> stringResource(R.string.applock_reenter_sub)
    }

    val stepLabel = when (stage) {
        AppLockPinStage.ENTER_NEW_PIN -> stringResource(R.string.applock_step_1)
        AppLockPinStage.CONFIRM_NEW_PIN -> stringResource(R.string.applock_step_2)
        AppLockPinStage.VERIFY_CURRENT_PIN -> null
    }
    val incorrectPinText = stringResource(R.string.toast_pin_incorrect)
    val pinSavedText = stringResource(R.string.toast_applock_pin_saved)
    val pinMismatchText = stringResource(R.string.toast_pin_mismatch)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Back / Cancel circular button
                FilledTonalIconButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .size(40.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_arrow_back),
                        contentDescription = stringResource(R.string.action_cancel),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    SecurityPinKeypad(
                        title = title,
                        subtitle = subtitle,
                        isErrorSubtitle = errorMessage != null || isLockedOutInVerifyStage,
                        stepLabel = stepLabel,
                        enteredPin = enteredPin,
                        showBiometricKey = false,
                        shakeOffset = shakeOffset.value,
                        onDigitPress = { digit ->
                            if (isLockedOutInVerifyStage) return@SecurityPinKeypad
                            if (enteredPin.length < 4) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                errorMessage = null
                                val newPin = enteredPin + digit
                                enteredPin = newPin

                                if (newPin.length == 4) {
                                    when (stage) {
                                        AppLockPinStage.VERIFY_CURRENT_PIN -> {
                                            val currentLockout = authManager.getRemainingLockoutSeconds(context)
                                            if (currentLockout > 0) {
                                                lockoutSeconds = currentLockout
                                                enteredPin = ""
                                            } else if (authManager.verifyPin(context, newPin)) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                enteredPin = ""
                                                if (mode != AppLockDialogMode.CHANGE_PIN) {
                                                    onSuccess()
                                                } else {
                                                    stage = AppLockPinStage.ENTER_NEW_PIN
                                                }
                                            } else {
                                                coroutineScope.launch {
                                                    val newLockout = authManager.getRemainingLockoutSeconds(context)
                                                    if (newLockout > 0) {
                                                        lockoutSeconds = newLockout
                                                        triggerShake(null)
                                                    } else {
                                                        triggerShake(incorrectPinText)
                                                    }
                                                }
                                            }
                                        }

                                        AppLockPinStage.ENTER_NEW_PIN -> {
                                            firstEnteredPin = newPin
                                            enteredPin = ""
                                            stage = AppLockPinStage.CONFIRM_NEW_PIN
                                        }

                                        AppLockPinStage.CONFIRM_NEW_PIN -> {
                                            if (newPin == firstEnteredPin) {
                                                authManager.savePin(context, newPin)
                                                enteredPin = ""
                                                Toast.makeText(context, pinSavedText, Toast.LENGTH_SHORT).show()
                                                onSuccess()
                                            } else {
                                                coroutineScope.launch {
                                                    firstEnteredPin = ""
                                                    stage = AppLockPinStage.ENTER_NEW_PIN
                                                    triggerShake(pinMismatchText)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        onBackspace = {
                            if (enteredPin.isNotEmpty()) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                enteredPin = enteredPin.dropLast(1)
                            }
                        },
                        onBiometricPress = {}
                    )
                }
            }
        }
    }
}

@Composable
fun SecurityPinKeypad(
    title: String,
    subtitle: String,
    isErrorSubtitle: Boolean,
    stepLabel: String? = null,
    securityNote: String? = null,
    enteredPin: String,
    showBiometricKey: Boolean,
    shakeOffset: Float,
    onDigitPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onBiometricPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_lock),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = if (isErrorSubtitle) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2
        )

        if (stepLabel != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = ShapeFull,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Text(
                    text = stepLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }

        if (!securityNote.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = securityNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Morphing PIN slot indicators (clean, borderless)
        Row(
            modifier = Modifier
                .offset(x = shakeOffset.dp)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(4) { index ->
                val isFilled = index < enteredPin.length
                val dotScale by animateFloatAsState(
                    targetValue = if (isFilled) 1.2f else 1f,
                    animationSpec = MotionTokens.bouncySpring(),
                    label = "securityPinDotScale"
                )

                Surface(
                    shape = CircleShape,
                    color = when {
                        isErrorSubtitle && !isFilled -> MaterialTheme.colorScheme.error.copy(alpha = 0.25f)
                        isFilled -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier
                        .size(14.dp)
                        .scale(dotScale)
                ) {}
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        // Calm circular M3E numeric pad (no phone dialer letters)
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                SecurityKeypadDigit(digit = "1", onClick = { onDigitPress("1") })
                SecurityKeypadDigit(digit = "2", onClick = { onDigitPress("2") })
                SecurityKeypadDigit(digit = "3", onClick = { onDigitPress("3") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                SecurityKeypadDigit(digit = "4", onClick = { onDigitPress("4") })
                SecurityKeypadDigit(digit = "5", onClick = { onDigitPress("5") })
                SecurityKeypadDigit(digit = "6", onClick = { onDigitPress("6") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                SecurityKeypadDigit(digit = "7", onClick = { onDigitPress("7") })
                SecurityKeypadDigit(digit = "8", onClick = { onDigitPress("8") })
                SecurityKeypadDigit(digit = "9", onClick = { onDigitPress("9") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                if (showBiometricKey) {
                    SecurityKeypadAction(
                        icon = ImageVector.vectorResource(R.drawable.ic_ms_fingerprint),
                        contentDescription = stringResource(R.string.applock_biometric_title),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onBiometricPress
                    )
                } else {
                    Box(modifier = Modifier.size(74.dp))
                }

                SecurityKeypadDigit(digit = "0", onClick = { onDigitPress("0") })

                SecurityKeypadAction(
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_backspace),
                    contentDescription = stringResource(R.string.cd_backspace),
                    containerColor = Color.Transparent,
                    contentColor = if (enteredPin.isNotEmpty()) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    onClick = onBackspace
                )
            }
        }

        if (showBiometricKey) {
            Spacer(modifier = Modifier.height(16.dp))
            TextButton(
                onClick = onBiometricPress,
                shape = ShapeFull
            ) {
                Text(
                    text = stringResource(R.string.applock_use_biometrics),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun SecurityKeypadDigit(
    digit: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = MotionTokens.snappySpring(),
        label = "keypadDigitScale"
    )
    val keyShape = if (isPressed) RoundedCornerShape(22.dp) else CircleShape

    Surface(
        shape = keyShape,
        color = if (isPressed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (isPressed) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        shadowElevation = 0.dp,
        modifier = Modifier
            .size(74.dp)
            .scale(scale)
            .clip(keyShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Normal,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun SecurityKeypadAction(
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = MotionTokens.snappySpring(),
        label = "keypadActionScale"
    )

    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 0.dp,
        modifier = Modifier
            .size(74.dp)
            .scale(scale)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
