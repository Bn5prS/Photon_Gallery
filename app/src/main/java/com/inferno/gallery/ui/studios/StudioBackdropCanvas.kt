package com.inferno.gallery.ui.studios

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Backdrop paint shared by the Collage and Stitch studios. */
sealed interface StudioBackdropPaint {
    data class Solid(val color: Color) : StudioBackdropPaint
    data class Gradient(val start: Color, val end: Color) : StudioBackdropPaint
    data class Pattern(val baseColor: Color, val dotColor: Color, val isGrid: Boolean) : StudioBackdropPaint
}

enum class StudioBackdropOrientation { HORIZONTAL, VERTICAL }

/**
 * Draws solid, gradient and pattern backdrops plus the optional film sprocket border.
 */
@Composable
fun StudioBackdropCanvas(
    paint: StudioBackdropPaint,
    isFilmStyle: Boolean,
    orientation: StudioBackdropOrientation = StudioBackdropOrientation.HORIZONTAL,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (paint) {
            is StudioBackdropPaint.Solid -> drawRect(color = paint.color)

            is StudioBackdropPaint.Gradient -> drawRect(
                brush = Brush.linearGradient(colors = listOf(paint.start, paint.end))
            )

            is StudioBackdropPaint.Pattern -> {
                drawRect(color = paint.baseColor)
                val step = 16.dp.toPx()
                if (paint.isGrid) {
                    var x = step
                    while (x < w) {
                        drawLine(paint.dotColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
                        x += step
                    }
                    var y = step
                    while (y < h) {
                        drawLine(paint.dotColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                        y += step
                    }
                } else {
                    var x = step / 2f
                    while (x < w) {
                        var y = step / 2f
                        while (y < h) {
                            drawCircle(paint.dotColor, radius = 1.6.dp.toPx(), center = Offset(x, y))
                            y += step
                        }
                        x += step
                    }
                }
            }
        }

        if (!isFilmStyle) return@Canvas

        val holeLength = 8.dp.toPx()
        val holeThickness = 5.dp.toPx()
        val step = 16.dp.toPx()
        val edgeMargin = 5.dp.toPx()
        val holeColor = Color.White.copy(alpha = 0.82f)
        val holeCorner = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())

        if (orientation == StudioBackdropOrientation.VERTICAL) {
            val leftX = edgeMargin
            val rightX = w - edgeMargin - holeThickness
            var y = 10.dp.toPx()
            while (y + holeLength < h - 6.dp.toPx()) {
                drawRoundRect(holeColor, Offset(leftX, y), Size(holeThickness, holeLength), holeCorner)
                drawRoundRect(holeColor, Offset(rightX, y), Size(holeThickness, holeLength), holeCorner)
                y += step
            }
        } else {
            val topY = edgeMargin
            val bottomY = h - edgeMargin - holeThickness
            var x = 10.dp.toPx()
            while (x + holeLength < w - 6.dp.toPx()) {
                drawRoundRect(holeColor, Offset(x, topY), Size(holeLength, holeThickness), holeCorner)
                drawRoundRect(holeColor, Offset(x, bottomY), Size(holeLength, holeThickness), holeCorner)
                x += step
            }
        }
    }
}
