package com.inferno.gallery.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import com.inferno.gallery.ui.theme.MotionTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Vertical drag handling for the viewer: swipe down dismisses, swipe up opens EXIF.
 */
internal fun Modifier.detailSwipeDismiss(
    enabled: Boolean,
    offsetY: Animatable<Float, AnimationVector1D>,
    coroutineScope: CoroutineScope,
    onDismiss: () -> Unit,
    onShowInfoCard: () -> Unit
): Modifier = if (enabled) {
    pointerInput(enabled) {
        // Swipe down to dismiss, swipe up to inspect EXIF details (when not zoomed).
        val dismissThreshold = 200f
        val velocityThreshold = 800f
        val infoSwipeThreshold = 85f
        val infoVelocityThreshold = 650f
        val velocityTracker = VelocityTracker()
        detectVerticalDragGestures(
            onDragStart = { offset ->
                velocityTracker.resetTracking()
            },
            onDragEnd = {
                val velocity = velocityTracker.calculateVelocity().y
                coroutineScope.launch {
                    val current = offsetY.value
                    if (current > dismissThreshold || velocity > velocityThreshold) {
                        // Swipe down → commit dismiss transition
                        onDismiss()
                    } else if (current < -infoSwipeThreshold || velocity < -infoVelocityThreshold) {
                        // Swipe up → snap image back and open EXIF details sheet
                        onShowInfoCard()
                        offsetY.animateTo(
                            0f,
                            animationSpec = MotionTokens.snappySpring()
                        )
                    } else {
                        // Snap back with spring
                        offsetY.animateTo(
                            0f,
                            animationSpec = MotionTokens.snappySpring()
                        )
                    }
                }
            },
            onDragCancel = {
                coroutineScope.launch {
                    offsetY.animateTo(
                        0f,
                        animationSpec = MotionTokens.snappySpring()
                    )
                }
            }
        ) { change, dragAmount ->
            velocityTracker.addPointerInputChange(change)
            coroutineScope.launch {
                val next = offsetY.value + dragAmount
                val clamped = if (next < 0f) {
                    (offsetY.value + dragAmount * 0.42f).coerceAtLeast(-160f)
                } else {
                    next
                }
                offsetY.snapTo(clamped)
            }
        }
    }
} else {
    this
}
