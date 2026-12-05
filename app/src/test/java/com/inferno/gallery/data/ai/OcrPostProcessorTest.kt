package com.inferno.gallery.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrPostProcessorTest {

    @Test
    fun computeDetResizeDims_capsLongSideAndAlignsTo32() {
        val (w1, h1) = OcrPostProcessor.computeDetResizeDims(1920, 1080, limitSideLen = 960)
        assertEquals(960, w1)
        assertEquals(544, h1) // 540 -> nearest multiple of 32 is 544
        assertEquals(0, w1 % 32)
        assertEquals(0, h1 % 32)

        val (w2, h2) = OcrPostProcessor.computeDetResizeDims(400, 300, limitSideLen = 960)
        assertEquals(416, w2)
        assertEquals(288, h2)

        val (w3, h3) = OcrPostProcessor.computeDetResizeDims(12, 8, limitSideLen = 960)
        assertEquals(32, w3)
        assertEquals(32, h3)
    }

    @Test
    fun extractTextBoxes_findsUnclippedLinesInReadingOrderAndFiltersNoise() {
        val mapW = 128
        val mapH = 128
        val prob = FloatArray(mapW * mapH)

        fun fillRect(x0: Int, y0: Int, x1: Int, y1: Int, value: Float) {
            for (y in y0..y1) {
                for (x in x0..x1) {
                    prob[y * mapW + x] = value
                }
            }
        }

        // Line 2 (bottom row) written first in map scan? Actually top-left scanned first,
        // so place two blocks on the SAME visual row with slightly different y to test left-to-right swap!
        fillRect(72, 20, 112, 28, 0.85f) // Row 1, right word (y=20)
        fillRect(14, 22, 54, 30, 0.88f)  // Row 1, left word  (y=22, within 10px tolerance)
        fillRect(20, 74, 96, 84, 0.90f)  // Row 2, lower line

        // Sub-box-threshold noise (prob >= 0.30 thresh, but mean 0.40 < 0.55 boxThresh) -> filtered out
        fillRect(10, 100, 30, 110, 0.40f)
        // Tiny 2x2 speckle -> filtered out
        fillRect(110, 110, 111, 111, 0.95f)

        val quads = OcrPostProcessor.extractTextBoxes(
            probMap = prob,
            mapW = mapW,
            mapH = mapH,
            srcW = 256,
            srcH = 256
        )

        assertEquals("Expected 3 valid text boxes (noise & speckle excluded)", 3, quads.size)
        // First should be Row 1 LEFT word (x ≈ 28..108 in 256px space), NOT Row 1 RIGHT word!
        assertTrue("Row 1 left box must precede Row 1 right box", quads[0].tl.x < quads[1].tl.x)
        // Row 2 must come last
        assertTrue("Row 2 box must follow Row 1 boxes", quads[2].tl.y > quads[0].bl.y)

        // Verify unclipping expanded box cleanly beyond tight 14..54 * 2 = 28..108
        val firstRect = quads[0].boundingRect(256, 256)
        assertTrue("Unclipping should expand left bound outward", firstRect.left < 28)
        assertTrue("Unclipping should expand right bound outward", firstRect.right > 108)
    }

    @Test
    fun decodeCtc_collapsesDuplicatesStripsBlanksAndTracksWordSpans() {
        // Mini vocab: ["", "H", "E", "L", "O", "W", "R", "D", " "]
        val vocab = OcrPostProcessor.buildVocabulary(listOf("H", "E", "L", "O", "W", "R", "D"))
        assertEquals("", vocab[0])
        assertEquals(" ", vocab.last())
        assertEquals(9, vocab.size)

        // Sequence encoding "HELLO WORLD" over 16 timesteps:
        // t:  0  1  2  3  4  5  6  7  8  9 10 11 12 13 14 15
        // id: H  H  0  E  L  L  0  L  O  _  W  O  R  L  D  0
        val seq = intArrayOf(1, 1, 0, 2, 3, 3, 0, 3, 4, 8, 5, 4, 6, 3, 7, 0)
        val vocabSize = vocab.size
        val probs = FloatArray(seq.size * vocabSize) { 0.01f }
        for (t in seq.indices) {
            probs[t * vocabSize + seq[t]] = 0.92f
        }

        val result = OcrPostProcessor.decodeCtc(
            probs = probs,
            offset = 0,
            timeSteps = seq.size,
            vocabSize = vocabSize,
            vocab = vocab,
            validWidthRatio = 1.0f
        )

        assertEquals("HELLO WORLD", result.text)
        assertEquals(0.92f, result.confidence, 0.01f)
        assertEquals(2, result.words.size)
        assertEquals("HELLO", result.words[0].text)
        assertEquals("WORLD", result.words[1].text)
        assertTrue("First word must end before second word starts", result.words[0].endFraction < result.words[1].startFraction)

        // Verify quad sub-span projection maps words to distinct left/right pixel rectangles
        val quad = OcrQuad(
            tl = OcrPoint(100f, 50f),
            tr = OcrPoint(500f, 50f),
            br = OcrPoint(500f, 90f),
            bl = OcrPoint(100f, 90f),
            score = 0.9f
        )
        val w0Rect = quad.subSpanRect(result.words[0].startFraction, result.words[0].endFraction, 600, 200)
        val w1Rect = quad.subSpanRect(result.words[1].startFraction, result.words[1].endFraction, 600, 200)
        assertTrue("Word 0 rect must sit left of Word 1 rect", w0Rect.right <= w1Rect.left)
        assertEquals(50, w0Rect.top)
        assertEquals(90, w0Rect.bottom)
    }

    @Test
    fun ocrModelRegistry_matchesVerifiedOfficialPaddlePaddleSha256AndVocab() {
        assertEquals(
            "a431985659dc921974177a95adcfbb90fd9e51989a5e04d70d0b75f597b6e61d",
            OcrModelRegistry.DET_MODEL_SHA256
        )
        assertEquals(
            "da72dc72ca4dc220df0dfde68c1dedc31c58d3e76a25871122e5056227d50092",
            OcrModelRegistry.REC_MODEL_SHA256
        )
        assertEquals(4_826_518L, OcrModelRegistry.DET_MODEL_SIZE)
        assertEquals(16_534_782L, OcrModelRegistry.REC_MODEL_SIZE)
        assertEquals(21_361_300L, OcrModelRegistry.TOTAL_MODEL_SIZE)
        assertEquals(OcrModelRegistry.DICT_CHAR_COUNT + 2, OcrModelRegistry.VOCAB_SIZE)
        assertEquals(18_385, OcrModelRegistry.VOCAB_SIZE)
    }

    @Test
    fun findMatchingHighlightBoxes_matchesPhrasesWordsAndNormalizedTokens() {
        val lineBox = OcrRect(10, 20, 210, 50)
        val word1 = "Invoice:" to OcrRect(10, 20, 95, 50)
        val word2 = "$42.50" to OcrRect(105, 20, 175, 50)
        val lines = listOf(Triple("Invoice: $42.50", lineBox, listOf(word1, word2)))

        assertEquals(listOf(word1.second), OcrPostProcessor.findMatchingHighlightBoxes(lines, "invoice"))
        assertEquals(listOf(word2.second), OcrPostProcessor.findMatchingHighlightBoxes(lines, "4250"))
        assertEquals(listOf(lineBox), OcrPostProcessor.findMatchingHighlightBoxes(lines, "invoice: $42.50"))
    }

    @Test
    fun findMatchingHighlightBoxes_supportsFtsPorterStemsCtcSplitsAndHyphens() {
        val invoiceWord = "Invoice:" to OcrRect(10, 20, 95, 50)
        val batteryWord = "Battery" to OcrRect(10, 60, 95, 90)
        val bookedWord = "Booked" to OcrRect(10, 100, 90, 130)
        val splitWord1 = "Pay" to OcrRect(10, 140, 45, 170)
        val splitWord2 = "ment" to OcrRect(48, 140, 95, 170)
        val trailingWord = "confirmed" to OcrRect(100, 140, 190, 170)
        val hyphenLeft = "Order" to OcrRect(10, 180, 60, 210)
        val hyphenRight = "1234" to OcrRect(70, 180, 120, 210)

        val lines = listOf(
            Triple("Invoice:", OcrRect(10, 20, 95, 50), listOf(invoiceWord)),
            Triple("Battery", OcrRect(10, 60, 95, 90), listOf(batteryWord)),
            Triple("Booked", OcrRect(10, 100, 90, 130), listOf(bookedWord)),
            Triple("Pay ment confirmed", OcrRect(10, 140, 190, 170), listOf(splitWord1, splitWord2, trailingWord)),
            Triple("Order 1234", OcrRect(10, 180, 120, 210), listOf(hyphenLeft, hyphenRight))
        )

        // FTS4 Porter stems: "invoices" -> Invoice, "batteries" -> Battery, "booking" -> Booked
        assertEquals(listOf(invoiceWord.second), OcrPostProcessor.findMatchingHighlightBoxes(lines, "invoices"))
        assertEquals(listOf(batteryWord.second), OcrPostProcessor.findMatchingHighlightBoxes(lines, "batteries"))
        assertEquals(listOf(bookedWord.second), OcrPostProcessor.findMatchingHighlightBoxes(lines, "booking"))

        // Adjacent-word CTC split should return tight union over split tokens, not whole line
        assertEquals(
            listOf(OcrRect(10, 140, 95, 170)),
            OcrPostProcessor.findMatchingHighlightBoxes(lines, "payment")
        )

        // Hyphen/underscore query splits cleanly like Search tokenizer
        assertEquals(
            listOf(OcrRect(10, 180, 120, 210)),
            OcrPostProcessor.findMatchingHighlightBoxes(lines, "order-1234")
        )
    }

    @Test
    fun computeRecTargetWidth_boundsWidthToViewerOrIndexCaps() {
        assertEquals(480, OcrPostProcessor.computeRecTargetWidth(400f, 40f, recHeight = 48, recMaxWidth = 960))
        assertEquals(
            OcrModelRegistry.VIEWER_REC_MAX_WIDTH,
            OcrPostProcessor.computeRecTargetWidth(2200f, 40f, recHeight = 48, recMaxWidth = OcrModelRegistry.VIEWER_REC_MAX_WIDTH)
        )
        assertTrue(OcrModelRegistry.VIEWER_REC_MAX_WIDTH < OcrModelRegistry.REC_MAX_WIDTH)
    }
}
