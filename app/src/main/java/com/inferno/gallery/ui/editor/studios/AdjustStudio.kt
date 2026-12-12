package com.inferno.gallery.ui.editor.studios

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.ui.editor.components.EditorRulerSlider
import com.inferno.gallery.ui.editor.model.AdjustTool
import com.inferno.gallery.ui.editor.model.TuneValues

/**
 * Adjust Studio for 13-adjustment workflow.
 *
 * Mode 1 (Idle): Horizontal carousel of 13 squircle buttons with tool labels on top,
 * squircle icons, and active dot indicators for modified parameters.
 *
 * Mode 2 (Scrubbing): Capsule ruler slider with active tool icon, center needle,
 * neighbor tool navigation header, haptic feedback, reset, and Done button.
 */
@Composable
fun AdjustStudio(
    tuneValues: TuneValues,
    onTuneValuesChange: (TuneValues) -> Unit,
    modifier: Modifier = Modifier,
    initialTool: AdjustTool? = null,
    onDone: (() -> Unit)? = null
) {
    var activeTool by rememberSaveable { mutableStateOf(initialTool) }
    var lastSelectedTool by rememberSaveable { mutableStateOf<AdjustTool?>(initialTool) }
    LaunchedEffect(initialTool) {
        if (initialTool != null) {
            activeTool = initialTool
            lastSelectedTool = initialTool
        }
    }
    val tools = remember { AdjustTool.entries }
    val listState = rememberLazyListState()
    val view = LocalView.current

    // Handle system back button to exit scrubbing view back to carousel
    BackHandler(enabled = activeTool != null) {
        activeTool = null
        onDone?.invoke()
    }

    // Scroll last selected tool into view when returning to carousel
    LaunchedEffect(activeTool) {
        if (activeTool != null) {
            lastSelectedTool = activeTool
        } else if (lastSelectedTool != null) {
            val index = tools.indexOf(lastSelectedTool).coerceAtLeast(0)
            listState.animateScrollToItem((index - 1).coerceAtLeast(0))
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = activeTool,
            transitionSpec = {
                if (targetState != null && initialState == null) {
                    (fadeIn() + slideInHorizontally { it / 4 }) togetherWith (fadeOut() + slideOutHorizontally { -it / 4 })
                } else if (targetState == null && initialState != null) {
                    (fadeIn() + slideInHorizontally { -it / 4 }) togetherWith (fadeOut() + slideOutHorizontally { it / 4 })
                } else {
                    fadeIn() togetherWith fadeOut()
                }
            },
            label = "AdjustStudioModeTransition"
        ) { currentTool ->
            if (currentTool == null) {
                // Carousel View: 13 squircle buttons
                AdjustToolsCarousel(
                    tools = tools,
                    tuneValues = tuneValues,
                    onSelectTool = { tool ->
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        lastSelectedTool = tool
                        activeTool = tool
                    },
                    state = listState,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                // Scrubbing View: Active tool with neighbor navigation and ruler slider
                AdjustToolScrubbingView(
                    activeTool = currentTool,
                    tools = tools,
                    tuneValues = tuneValues,
                    onTuneValuesChange = onTuneValuesChange,
                    onSelectTool = { newTool ->
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        lastSelectedTool = newTool
                        activeTool = newTool
                    },
                    onDone = {
                        activeTool = null
                        onDone?.invoke()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * Horizontal carousel displaying all 13 adjustment tools.
 */
@Composable
private fun AdjustToolsCarousel(
    tools: List<AdjustTool>,
    tuneValues: TuneValues,
    onSelectTool: (AdjustTool) -> Unit,
    state: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier
) {
    LazyRow(
        state = state,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)
    ) {
        itemsIndexed(tools, key = { _, tool -> tool.name }) { _, tool ->
            val rawVal = tuneValues.getValue(tool)
            val isModified = tuneValues.isToolModified(tool)
            AdjustToolSquircleItem(
                tool = tool,
                value = rawVal,
                isModified = isModified,
                onClick = { onSelectTool(tool) }
            )
        }
    }
}

/**
 * Individual squircle tool button for editing tools:
 * - 56dp squircle container with tool icon or tabular numeric readout when modified
 * - Bottom label aligned consistently with Auto & Filters
 * - Active dot indicator under modified tools
 */
@Composable
internal fun EditorStudioSquircleItem(
    label: String,
    isModified: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconContent: @Composable (iconColor: Color) -> Unit
) {
    val containerColor = if (isModified) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val iconColor = if (isModified) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val textColor = if (isModified) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .width(66.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            modifier = Modifier.size(56.dp),
            shape = RoundedCornerShape(18.dp),
            color = containerColor
        ) {
            iconContent(iconColor)
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isModified) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AdjustToolSquircleItem(
    tool: AdjustTool,
    value: Float,
    isModified: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = getAdjustToolLabel(tool)
    EditorStudioSquircleItem(
        label = label,
        isModified = isModified,
        onClick = onClick,
        modifier = modifier
    ) { iconColor ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (isModified) {
                val v = value.toInt()
                val text = if (v > 0 && tool.minValue < 0f) "+$v" else "$v"
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = iconColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            } else {
                Icon(
                    painter = painterResource(id = tool.iconRes),
                    contentDescription = label,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * Active scrubbing view displaying:
 * - Compact header: Back/Collapse pill + swipeable Neighbor/Active tool selector + Done check circle
 * - Borderless [EditorRulerSlider] without vertical height jump
 */
@Composable
private fun AdjustToolScrubbingView(
    activeTool: AdjustTool,
    tools: List<AdjustTool>,
    tuneValues: TuneValues,
    onTuneValuesChange: (TuneValues) -> Unit,
    onSelectTool: (AdjustTool) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentIndex = tools.indexOf(activeTool)
    val prevTool = if (currentIndex > 0) tools[currentIndex - 1] else null
    val nextTool = if (currentIndex < tools.size - 1) tools[currentIndex + 1] else null

    // Horizontal swipe gesture detection on navigation header to switch tools
    var totalDrag by remember { mutableFloatStateOf(0f) }
    val dragThreshold = 90f

    val draggableState = rememberDraggableState { delta ->
        totalDrag += delta
        if (totalDrag > dragThreshold && prevTool != null) {
            totalDrag = 0f
            onSelectTool(prevTool)
        } else if (totalDrag < -dragThreshold && nextTool != null) {
            totalDrag = 0f
            onSelectTool(nextTool)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Inline neighbor navigation + Done check
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Horizontal,
                    onDragStopped = { totalDrag = 0f }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Previous tool label
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (prevTool != null) {
                    TextButton(
                        onClick = { onSelectTool(prevTool) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = getAdjustToolLabel(prevTool),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Active Tool Pill Capsule
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = getAdjustToolLabel(activeTool),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            // Next tool label + compact Done checkmark
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                if (nextTool != null) {
                    TextButton(
                        onClick = { onSelectTool(nextTool) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = getAdjustToolLabel(nextTool),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    onClick = onDone,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_ms_thin_check),
                            contentDescription = stringResource(R.string.editor_action_done),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Dedicated Capsule Ruler Slider without extra bottom Done jump
        val currentValue = tuneValues.getValue(activeTool)
        EditorRulerSlider(
            value = currentValue,
            onValueChange = { newValue ->
                onTuneValuesChange(tuneValues.withValue(activeTool, newValue))
            },
            range = activeTool.range,
            step = 1f,
            defaultValue = activeTool.defaultValue,
            iconRes = activeTool.iconRes,
            title = null,
            onReset = {
                onTuneValuesChange(tuneValues.reset(activeTool))
            },
            onDone = onDone,
            showDoneButton = false
        )
    }
}

@Composable
fun getAdjustToolLabel(tool: AdjustTool): String {
    return when (tool) {
        AdjustTool.BRIGHTNESS -> stringResource(R.string.editor_adjust_brightness)
        AdjustTool.CONTRAST -> stringResource(R.string.editor_adjust_contrast)
        AdjustTool.TONE -> stringResource(R.string.editor_adjust_tone)
        AdjustTool.WHITE_POINT -> stringResource(R.string.editor_adjust_white_point)
        AdjustTool.HIGHLIGHTS -> stringResource(R.string.editor_adjust_highlights)
        AdjustTool.SHADOWS -> stringResource(R.string.editor_adjust_shadows)
        AdjustTool.BLACK_POINT -> stringResource(R.string.editor_adjust_black_point)
        AdjustTool.SATURATION -> stringResource(R.string.editor_adjust_saturation)
        AdjustTool.WARMTH -> stringResource(R.string.editor_adjust_warmth)
        AdjustTool.TINT -> stringResource(R.string.editor_adjust_tint)
        AdjustTool.SKIN_TONE -> stringResource(R.string.editor_adjust_skin_tone)
        AdjustTool.BLUE_TONE -> stringResource(R.string.editor_adjust_deep_blue)
        AdjustTool.VIGNETTE -> stringResource(R.string.editor_adjust_vignette)
    }
}
