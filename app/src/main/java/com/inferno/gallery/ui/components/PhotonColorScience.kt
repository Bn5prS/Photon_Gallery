package com.inferno.gallery.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.inferno.gallery.R
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PhotonColorSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueDisplay: String? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    trackBrush: Brush? = null,
    thumbColor: Color? = null,
    enabled: Boolean = true
) {
    val scallopShape = MaterialShapes.Cookie4Sided.toShape()
    val activeThumb = thumbColor ?: MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
            if (valueDisplay != null) {
                Text(
                    text = valueDisplay,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                )
            }
        }

        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            thumb = {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .shadow(elevation = 3.dp, shape = scallopShape)
                        .clip(scallopShape)
                        .background(if (enabled) activeThumb else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.9f), scallopShape)
                )
            },
            track = {
                if (trackBrush != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(CircleShape)
                            .background(trackBrush)
                            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), CircleShape)
                    )
                } else {
                    Spacer(modifier = Modifier.fillMaxWidth())
                }
            }
        )
    }
}

@Composable
fun PhotonCustomColorSection(
    currentColor: Int,
    enabled: Boolean = true,
    onColorChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val initialHsl = remember(currentColor) {
        val out = FloatArray(3)
        val validColor = if (currentColor != -1) currentColor else 0xFF4285F4.toInt()
        ColorUtils.colorToHSL(validColor, out)
        if (out[1] < 0.01f && (out[2] <= 0.01f || out[2] >= 0.99f)) {
            out[0] = 217f
            out[1] = 0.85f
            out[2] = 0.55f
        }
        out
    }

    var localHue by rememberSaveable { mutableFloatStateOf(initialHsl[0]) }
    var localSaturation by rememberSaveable { mutableFloatStateOf(initialHsl[1]) }
    var localLightness by rememberSaveable { mutableFloatStateOf(initialHsl[2]) }

    var lastDispatchedColor by rememberSaveable { mutableIntStateOf(currentColor) }
    var pendingColor by remember { mutableStateOf<Int?>(null) }

    val displayColor = remember(localHue, localSaturation, localLightness) {
        ColorUtils.HSLToColor(floatArrayOf(localHue, localSaturation, localLightness))
    }

    LaunchedEffect(currentColor) {
        if (currentColor != -1 && currentColor != lastDispatchedColor && currentColor != displayColor) {
            val out = FloatArray(3)
            ColorUtils.colorToHSL(currentColor, out)
            // Preserve local Hue if the external color has no chromaticity (e.g. pure gray/black/white)
            if (out[1] >= 0.02f && out[2] in 0.02f..0.98f) {
                localHue = out[0]
            }
            localSaturation = out[1]
            localLightness = out[2]
            lastDispatchedColor = currentColor
        }
    }

    LaunchedEffect(pendingColor) {
        val color = pendingColor ?: return@LaunchedEffect
        delay(40)
        onColorChanged(color)
    }

    fun updateColor(h: Float, s: Float, l: Float) {
        val calculated = ColorUtils.HSLToColor(floatArrayOf(h, s, l))
        lastDispatchedColor = calculated
        pendingColor = calculated
    }

    val hexString = remember(displayColor) {
        String.format("#%06X", (0xFFFFFF and displayColor))
    }

    val hueGradient = remember {
        Brush.horizontalGradient(
            listOf(
                Color(0xFFFF0000),
                Color(0xFFFFFF00),
                Color(0xFF00FF00),
                Color(0xFF00FFFF),
                Color(0xFF0000FF),
                Color(0xFFFF00FF),
                Color(0xFFFF0000)
            )
        )
    }

    val saturationGradient = remember(localHue, localLightness) {
        val start = ColorUtils.HSLToColor(floatArrayOf(localHue, 0f, localLightness))
        val end = ColorUtils.HSLToColor(floatArrayOf(localHue, 1f, localLightness))
        Brush.horizontalGradient(listOf(Color(start), Color(end)))
    }

    val lightnessGradient = remember(localHue, localSaturation) {
        val black = ColorUtils.HSLToColor(floatArrayOf(localHue, localSaturation, 0f))
        val mid = ColorUtils.HSLToColor(floatArrayOf(localHue, localSaturation, 0.5f))
        val white = ColorUtils.HSLToColor(floatArrayOf(localHue, localSaturation, 1f))
        Brush.horizontalGradient(listOf(Color(black), Color(mid), Color(white)))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Color preview pill (with circular swatch + hex code)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(displayColor))
                    )
                    Text(
                        text = hexString,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.custom_color_hsl_hint),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        PhotonColorSlider(
            label = stringResource(R.string.custom_color_hue),
            value = localHue,
            onValueChange = {
                localHue = it
                updateColor(it, localSaturation, localLightness)
            },
            valueRange = 0f..360f,
            valueDisplay = "${localHue.toInt()}°",
            trackBrush = hueGradient,
            thumbColor = Color(ColorUtils.HSLToColor(floatArrayOf(localHue, 1f, 0.5f))),
            enabled = enabled
        )

        PhotonColorSlider(
            label = stringResource(R.string.custom_color_saturation),
            value = localSaturation,
            onValueChange = {
                localSaturation = it
                updateColor(localHue, it, localLightness)
            },
            valueRange = 0f..1f,
            valueDisplay = "${(localSaturation * 100).toInt()}%",
            trackBrush = saturationGradient,
            thumbColor = Color(ColorUtils.HSLToColor(floatArrayOf(localHue, localSaturation, localLightness))),
            enabled = enabled
        )

        PhotonColorSlider(
            label = stringResource(R.string.custom_color_lightness),
            value = localLightness,
            onValueChange = {
                localLightness = it
                updateColor(localHue, localSaturation, it)
            },
            valueRange = 0f..1f,
            valueDisplay = "${(localLightness * 100).toInt()}%",
            trackBrush = lightnessGradient,
            thumbColor = Color(ColorUtils.HSLToColor(floatArrayOf(localHue, localSaturation, localLightness))),
            enabled = enabled
        )
    }
}
