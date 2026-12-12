package com.inferno.gallery.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.inferno.gallery.ui.components.MediaTransitionRegistry

/**
 * Clip shape for the viewer while it morphs from (or back to) the grid thumbnail bounds.
 */
internal fun detailContainerClipModifier(
    isContainerMorphing: Boolean,
    launchBounds: MediaTransitionRegistry.LaunchBounds?,
    closingTargetRect: Rect?,
    transitionProgress: Float,
    predictiveProgress: Float,
    dismissProgress: Float,
    predictiveOffsetX: Float,
    dismissOffsetY: Animatable<Float, AnimationVector1D>,
    predictiveOffsetYAnim: Animatable<Float, AnimationVector1D>,
    density: Density
): Modifier {
    if (isContainerMorphing && launchBounds != null) {
        val activeRect = closingTargetRect ?: launchBounds.rect
        val startRadiusPx = with(density) { launchBounds.cornerRadiusDp.dp.toPx() }
        val progress = transitionProgress
        val clipShape = GenericShape { size, _ ->
            val w = size.width
            val h = size.height
            val curRadiusPx = lerp(startRadiusPx, 0f, progress)
            addRoundRect(
                RoundRect(
                    left = lerp(activeRect.left, 0f, progress),
                    top = lerp(activeRect.top, 0f, progress),
                    right = lerp(activeRect.right, w, progress),
                    bottom = lerp(activeRect.bottom, h, progress),
                    radiusX = curRadiusPx,
                    radiusY = curRadiusPx
                )
            )
        }
        return Modifier.graphicsLayer {
            shape = clipShape
            clip = true
        }
    }
    if (launchBounds == null && predictiveProgress > 0.001f) {
        val radius = with(density) { (28.dp * predictiveProgress).toPx() }
        val p = predictiveProgress
        val clipShape = GenericShape { size, _ ->
            val cardScale = (1f - p * 0.14f) * (1f - dismissProgress * 0.15f)
            val cx = size.width * 0.5f + predictiveOffsetX
            val cy = size.height * 0.5f + dismissOffsetY.value + predictiveOffsetYAnim.value
            val halfW = size.width * 0.5f * cardScale
            val halfH = size.height * 0.5f * cardScale
            addRoundRect(
                RoundRect(
                    left = cx - halfW,
                    top = cy - halfH,
                    right = cx + halfW,
                    bottom = cy + halfH,
                    radiusX = radius,
                    radiusY = radius
                )
            )
        }
        return Modifier.graphicsLayer {
            shape = clipShape
            clip = true
        }
    }
    return Modifier
}

/**
 * Translate/scale applied to the pager while the viewer morphs or a predictive back runs.
 */
internal fun detailPagerTransformModifier(
    isContainerMorphing: Boolean,
    launchBounds: MediaTransitionRegistry.LaunchBounds?,
    closingTargetRect: Rect?,
    transitionProgress: Float,
    predictiveOffsetX: Float,
    dismissOffsetY: Animatable<Float, AnimationVector1D>,
    predictiveOffsetYAnim: Animatable<Float, AnimationVector1D>,
    dismissScale: Float
): Modifier {
    if (isContainerMorphing && launchBounds != null) {
        val activeRect = closingTargetRect ?: launchBounds.rect
        val progress = transitionProgress
        return Modifier.graphicsLayer {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) {
                alpha = 0f
                return@graphicsLayer
            }
            val curLeft = lerp(activeRect.left, 0f, progress)
            val curTop = lerp(activeRect.top, 0f, progress)
            val curRight = lerp(activeRect.right, w, progress)
            val curBottom = lerp(activeRect.bottom, h, progress)
            val curW = (curRight - curLeft).coerceAtLeast(1f)
            val curH = (curBottom - curTop).coerceAtLeast(1f)
            val uniformScale = maxOf(curW / w, curH / h).coerceAtLeast(0.05f)
            translationX = (curLeft + curRight) * 0.5f - w * 0.5f
            translationY = (curTop + curBottom) * 0.5f - h * 0.5f + dismissOffsetY.value
            scaleX = uniformScale * dismissScale
            scaleY = uniformScale * dismissScale
        }
    }
    return Modifier.graphicsLayer {
        translationX = predictiveOffsetX
        translationY = dismissOffsetY.value + predictiveOffsetYAnim.value
        scaleX = dismissScale
        scaleY = dismissScale
    }
}
