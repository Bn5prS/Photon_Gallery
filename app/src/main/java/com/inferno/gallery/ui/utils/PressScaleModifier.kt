package com.inferno.gallery.ui.utils

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import com.inferno.gallery.ui.theme.MotionTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Unified press-scale feedback modifier backed by [Modifier.Node] (zero `composed` overhead).
 *
 * Applies a spring-animated scale-down on press and optional selection scale via RenderNode layer.
 */
fun Modifier.pressScale(
    selectedScale: Float = 0.88f,
    pressedScale: Float = 0.95f,
    isSelected: Boolean = false,
    interactionSource: MutableInteractionSource? = null
): Modifier = this.then(
    PressScaleElement(
        selectedScale = selectedScale,
        pressedScale = pressedScale,
        isSelected = isSelected,
        interactionSource = interactionSource
    )
)

private data class PressScaleElement(
    val selectedScale: Float,
    val pressedScale: Float,
    val isSelected: Boolean,
    val interactionSource: MutableInteractionSource?
) : ModifierNodeElement<PressScaleNode>() {
    override fun create(): PressScaleNode = PressScaleNode(
        selectedScale = selectedScale,
        pressedScale = pressedScale,
        isSelected = isSelected,
        interactionSource = interactionSource
    )

    override fun update(node: PressScaleNode) {
        node.updateParams(
            selectedScale = selectedScale,
            pressedScale = pressedScale,
            isSelected = isSelected,
            interactionSource = interactionSource
        )
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pressScale"
        properties["selectedScale"] = selectedScale
        properties["pressedScale"] = pressedScale
        properties["isSelected"] = isSelected
    }
}

private class PressScaleNode(
    private var selectedScale: Float,
    private var pressedScale: Float,
    private var isSelected: Boolean,
    private var interactionSource: MutableInteractionSource?
) : Modifier.Node(), LayoutModifierNode {

    private var isPressed = false
    private val scaleAnim = Animatable(computeTargetScale())
    private var interactionJob: Job? = null

    private fun computeTargetScale(): Float = when {
        isSelected -> selectedScale
        isPressed && !MotionTokens.isStandardMotion -> pressedScale
        else -> 1f
    }

    private fun animateToCurrentTarget() {
        val target = computeTargetScale()
        if (isAttached) {
            coroutineScope.launch {
                scaleAnim.animateTo(
                    targetValue = target,
                    animationSpec = MotionTokens.bouncySpring()
                )
            }
        }
    }

    private fun observeInteractions() {
        interactionJob?.cancel()
        isPressed = false
        val source = interactionSource ?: return
        interactionJob = coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        isPressed = true
                        animateToCurrentTarget()
                    }

                    is PressInteraction.Release,
                    is PressInteraction.Cancel -> {
                        isPressed = false
                        animateToCurrentTarget()
                    }
                }
            }
        }
    }

    override fun onAttach() {
        observeInteractions()
    }

    override fun onDetach() {
        interactionJob?.cancel()
        interactionJob = null
    }

    fun updateParams(
        selectedScale: Float,
        pressedScale: Float,
        isSelected: Boolean,
        interactionSource: MutableInteractionSource?
    ) {
        val sourceChanged = this.interactionSource !== interactionSource
        val scaleChanged =
            this.selectedScale != selectedScale ||
                this.pressedScale != pressedScale ||
                this.isSelected != isSelected

        this.selectedScale = selectedScale
        this.pressedScale = pressedScale
        this.isSelected = isSelected
        this.interactionSource = interactionSource

        if (sourceChanged && isAttached) {
            observeInteractions()
        }
        if (sourceChanged || scaleChanged) {
            animateToCurrentTarget()
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val s = scaleAnim.value
                scaleX = s
                scaleY = s
            }
        }
    }
}
