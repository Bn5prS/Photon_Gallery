package com.inferno.gallery.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ViewerTextSelectionOverlayTest {

    private val sampleWords = listOf(
        SelectableOcrWord(0, lineIndex = 0, text = "Platform", box = SelectableTextBox(40f, 110f, 106f, 131f)),
        SelectableOcrWord(1, lineIndex = 0, text = "4B", box = SelectableTextBox(110f, 110f, 134f, 131f)),
        SelectableOcrWord(2, lineIndex = 0, text = "West", box = SelectableTextBox(140f, 110f, 180f, 131f)),
        SelectableOcrWord(3, lineIndex = 1, text = "Вагон", box = SelectableTextBox(40f, 150f, 84f, 170f)),
        SelectableOcrWord(4, lineIndex = 1, text = "07", box = SelectableTextBox(88f, 150f, 108f, 170f))
    )

    @Test
    fun buildSelectedOcrText_singleWordAndMultiLineReconstruction() {
        assertEquals("4B", buildSelectedOcrText(sampleWords, 1, 1))
        assertEquals("Platform 4B", buildSelectedOcrText(sampleWords, 0, 1))
        assertEquals("4B West\nВагон 07", buildSelectedOcrText(sampleWords, 1, 4))
        // Handles inverted bounds gracefully
        assertEquals("Platform 4B West", buildSelectedOcrText(sampleWords, 2, 0))
    }

    @Test
    fun findLineWordRange_returnsContiguousLineSpan() {
        assertEquals(0..2, findLineWordRange(sampleWords, 1))
        assertEquals(3..4, findLineWordRange(sampleWords, 4))
        assertNull(findLineWordRange(sampleWords, 99))
    }

    @Test
    fun hitAndNearestWordLookup_prefersExactAndVerticalRow() {
        assertEquals(1, findHitWordIndex(sampleWords, 120f, 120f))
        assertEquals(-1, findHitWordIndex(sampleWords, 300f, 300f))
        assertEquals(0, findHitWordIndex(sampleWords, 35f, 120f, paddingImagePx = 8f))
        assertEquals(4, findNearestSelectableWordIndex(sampleWords, 145f, 162f))
        assertEquals(-1, findNearestSelectableWordIndex(emptyList(), 10f, 10f))
    }

    @Test
    fun projectionRoundTrip_preservesImageCoordinatesUnderZoomAndPan() {
        val proj = OcrStageProjection(
            fitScale = 0.5f,
            dx = 20f,
            dy = 100f,
            centerX = 500f,
            centerY = 900f,
            zoomScale = 2.5f,
            offsetX = -120f,
            offsetY = 85f
        )
        val src = sampleWords[2].box
        val screen = proj.imageToScreen(src)
        val backTopLeft = proj.screenToImage(screen.left, screen.top)
        val backBottomRight = proj.screenToImage(screen.right, screen.bottom)

        assertEquals(src.left, backTopLeft.x, 0.05f)
        assertEquals(src.top, backTopLeft.y, 0.05f)
        assertEquals(src.right, backBottomRight.x, 0.05f)
        assertEquals(src.bottom, backBottomRight.y, 0.05f)
    }

    @Test
    fun mergeSelectableBoxesByLine_combinesWordsPerLineWithoutGaps() {
        val allRibbons = mergeSelectableBoxesByLine(sampleWords)
        assertEquals(2, allRibbons.size)
        assertEquals(40f, allRibbons[0].left, 0.01f)
        assertEquals(180f, allRibbons[0].right, 0.01f)
        assertEquals(40f, allRibbons[1].left, 0.01f)
        assertEquals(108f, allRibbons[1].right, 0.01f)

        val partial = mergeSelectableBoxesByLine(sampleWords, 1..3)
        assertEquals(2, partial.size)
        assertEquals(110f, partial[0].left, 0.01f)
        assertEquals(180f, partial[0].right, 0.01f)
        assertEquals(40f, partial[1].left, 0.01f)
        assertEquals(84f, partial[1].right, 0.01f)
    }
}
