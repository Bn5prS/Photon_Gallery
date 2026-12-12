package com.inferno.gallery.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun rememberDetailRotateAction(
    currentItem: GalleryItem?,
    textSelectionModeActive: Boolean,
    onClearTextSelection: () -> Unit,
    targetRotationMap: SnapshotStateMap<String, Float>,
    animRotationMap: Map<String, Animatable<Float, AnimationVector1D>>,
    pendingRotateDelta: Int,
    onPendingRotate: (GalleryItem, Int) -> Unit,
    pendingRotateJob: Job?,
    onPendingRotateJob: (Job?) -> Unit,
    coroutineScope: CoroutineScope,
    flushPendingRotation: () -> Unit
): () -> Unit = remember(currentItem, pendingRotateDelta, pendingRotateJob) {
    {
        val target = currentItem
        if (target != null) {
            if (textSelectionModeActive) onClearTextSelection()
            onPendingRotate(target, (pendingRotateDelta + 90) % 360)
            val currentTarget = targetRotationMap[target.id] ?: 0f
            val nextTarget = currentTarget + 90f
            targetRotationMap[target.id] = nextTarget
            val anim = animRotationMap[target.id]
            coroutineScope.launch {
                anim?.animateTo(
                    targetValue = nextTarget,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            pendingRotateJob?.cancel()
            onPendingRotateJob(
                coroutineScope.launch {
                    delay(650)
                    flushPendingRotation()
                }
            )
        }
    }
}
