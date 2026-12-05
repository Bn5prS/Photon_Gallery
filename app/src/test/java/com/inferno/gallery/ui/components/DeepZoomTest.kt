package com.inferno.gallery.ui.components

import android.graphics.Bitmap
import com.inferno.gallery.ui.computeDoubleTapTargetScale
import com.inferno.gallery.ui.computeMinimapViewportRect
import com.inferno.gallery.ui.computeZoomMinimapBoxDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.min

class DeepZoomTest {

    @Test
    fun testSampleSizeSelectionForVariousScales() {
        fun computeSampleSize(effectiveScale: Float): Int {
            return when {
                effectiveScale >= 0.70f -> 1
                effectiveScale >= 0.35f -> 2
                effectiveScale >= 0.18f -> 4
                else -> 8
            }
        }

        // Deep zoom (1:1 sensor inspection or higher)
        assertEquals(1, computeSampleSize(1.0f))
        assertEquals(1, computeSampleSize(0.85f))
        assertEquals(1, computeSampleSize(0.70f))

        // Intermediate zoom
        assertEquals(2, computeSampleSize(0.50f))
        assertEquals(2, computeSampleSize(0.35f))

        // Lower zoom overview
        assertEquals(4, computeSampleSize(0.25f))
        assertEquals(4, computeSampleSize(0.18f))

        // Far overview
        assertEquals(8, computeSampleSize(0.10f))
    }

    @Test
    fun testTileGridBoundsCalculation() {
        val imgW = 8160 // e.g. 50MP photo
        val imgH = 6120
        val rawTileSize = 1024

        val totalCols = (imgW + rawTileSize - 1) / rawTileSize
        val totalRows = (imgH + rawTileSize - 1) / rawTileSize

        assertEquals(8, totalCols)
        assertEquals(6, totalRows)

        // Test boundary clamping on final tile in row/col
        val lastCol = 7
        val lastRow = 5

        val lastTileLeft = lastCol * rawTileSize
        val lastTileTop = lastRow * rawTileSize
        val lastTileRight = min(lastTileLeft + rawTileSize, imgW)
        val lastTileBottom = min(lastTileTop + rawTileSize, imgH)

        assertEquals(7168, lastTileLeft)
        assertEquals(8160, lastTileRight)
        assertEquals(5120, lastTileTop)
        assertEquals(6120, lastTileBottom)
    }

    @Test
    fun testTileIntersectionWithViewport() {
        val imgW = 8000
        val imgH = 6000
        val rawTileSize = 1024

        // Viewport focused on center of image
        val visibleLeft = 3500
        val visibleTop = 2500
        val visibleRight = 4500
        val visibleBottom = 3500

        val startCol = visibleLeft / rawTileSize // 3
        val endCol = visibleRight / rawTileSize   // 4
        val startRow = visibleTop / rawTileSize  // 2
        val endRow = visibleBottom / rawTileSize // 3

        assertEquals(3, startCol)
        assertEquals(4, endCol)
        assertEquals(2, startRow)
        assertEquals(3, endRow)

        // Exactly 4 tiles intersect this viewport: (3,2), (3,3), (4,2), (4,3)
        val intersectingTiles = mutableListOf<Pair<Int, Int>>()
        for (col in startCol..endCol) {
            for (row in startRow..endRow) {
                intersectingTiles.add(col to row)
            }
        }

        assertEquals(4, intersectingTiles.size)
        assertTrue(intersectingTiles.contains(3 to 2))
        assertTrue(intersectingTiles.contains(3 to 3))
        assertTrue(intersectingTiles.contains(4 to 2))
        assertTrue(intersectingTiles.contains(4 to 3))

        // Non-intersecting tiles must not be included
        assertFalse(intersectingTiles.contains(0 to 0))
        assertFalse(intersectingTiles.contains(7 to 5))
    }

    @Test
    fun zoomMinimap_handlesIssue72LongScreenshotWithoutCoerceInCrash() {
        // Exact failing input from issues #72/#73: 1080x26359 screenshot @ density 2.825 (10dp = 28.25px)
        val aspectRatio = 1080f / 26359f
        val (boxW, boxH) = computeZoomMinimapBoxDp(aspectRatio)
        assertEquals(36f, boxW, 0.01f)
        assertEquals(120f, boxH, 0.01f)

        val density = 2.825f
        val rect = computeMinimapViewportRect(
            canvasWidth = boxW * density,
            canvasHeight = boxH * density,
            imageAspectRatio = aspectRatio,
            parentWidth = 1080f,
            parentHeight = 2400f,
            scale = 12f,
            offsetX = 0f,
            offsetY = 5000f,
            minIndicatorPx = 10f * density // 28.25f
        )
        assertTrue(rect.width > 0f && rect.width <= boxW * density)
        assertTrue(rect.height > 0f && rect.height <= boxH * density)
        assertTrue(rect.left >= 0f && rect.left + rect.width <= boxW * density + 0.01f)
        assertTrue(rect.top >= 0f && rect.top + rect.height <= boxH * density + 0.01f)

        // Even if a canvas is artificially narrower than minIndicatorPx (exact 14.0 vs 28.25 crash), never throws!
        val narrowCanvasRect = computeMinimapViewportRect(
            canvasWidth = 14.0f,
            canvasHeight = 339.0f,
            imageAspectRatio = aspectRatio,
            parentWidth = 1080f,
            parentHeight = 2400f,
            scale = 10f,
            offsetX = 0f,
            offsetY = 0f,
            minIndicatorPx = 28.25f
        )
        assertEquals(14.0f, narrowCanvasRect.width, 0.01f)
        assertTrue(narrowCanvasRect.height > 0f)
    }

    @Test
    fun zoomMinimap_handlesUltraWidePanoramaAndDegenerateInputsSafely() {
        val wideAspect = 26359f / 1080f
        val (boxW, boxH) = computeZoomMinimapBoxDp(wideAspect)
        assertEquals(80f, boxW, 0.01f)
        assertEquals(36f, boxH, 0.01f)

        val wideRect = computeMinimapViewportRect(
            canvasWidth = boxW * 3f,
            canvasHeight = boxH * 3f,
            imageAspectRatio = wideAspect,
            parentWidth = 1080f,
            parentHeight = 2400f,
            scale = 15f,
            offsetX = -2000f,
            offsetY = 0f,
            minIndicatorPx = 30f
        )
        assertTrue(wideRect.width > 0f && wideRect.height > 0f)

        // Zero/NaN guard
        val fallbackBox = computeZoomMinimapBoxDp(Float.NaN)
        assertEquals(80f to 80f, fallbackBox)
        val degenerateRect = computeMinimapViewportRect(
            canvasWidth = 0f,
            canvasHeight = 0f,
            imageAspectRatio = 0f,
            parentWidth = 0f,
            parentHeight = 0f,
            scale = Float.NaN,
            offsetX = 0f,
            offsetY = 0f,
            minIndicatorPx = 28.25f
        )
        assertTrue(degenerateRect.width.isFinite() && degenerateRect.height.isFinite())
    }

    @Test
    fun doubleTapTargetScale_fitsReadableWidthForLongScreenshotsAndKeeps3xForPhotos() {
        // Normal 3:4 photo on 1080x2400 screen -> standard 3.0x
        assertEquals(3.0f, computeDoubleTapTargetScale(1080f, 2400f, 3f / 4f), 0.01f)

        // 1080x26359 long screenshot on 1080x2400 screen -> fills readable width (~10.98x)
        val longTarget = computeDoubleTapTargetScale(1080f, 2400f, 1080f / 26359f)
        assertEquals(10.98f, longTarget, 0.05f)
    }
}
