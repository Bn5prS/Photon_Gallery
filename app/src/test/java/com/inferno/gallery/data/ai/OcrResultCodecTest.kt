package com.inferno.gallery.data.ai

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OcrResultCodecTest {

    @Test
    fun roundTrip_emptyLines_returnsEmptyList() {
        val blob = OcrResultCodec.encodeRawLines(emptyList())
        val decoded = OcrResultCodec.decodeRawLines(blob)
        assertNotNull(decoded)
        assertEquals(emptyList<OcrResultCodec.RawLine>(), decoded)
    }

    @Test
    fun roundTrip_multipleLinesAndWords_preservesTextConfidenceAndCoords() {
        val input = listOf(
            OcrResultCodec.RawLine(
                text = "Invoice #4821 — Café",
                confidence = 0.964f,
                rect = OcrRect(12, 48, 420, 92),
                words = listOf(
                    OcrResultCodec.RawWord("Invoice", OcrRect(12, 48, 130, 90)),
                    OcrResultCodec.RawWord("#4821", OcrRect(142, 49, 250, 91)),
                    OcrResultCodec.RawWord("—", OcrRect(262, 52, 290, 88)),
                    OcrResultCodec.RawWord("Café", OcrRect(302, 48, 420, 92))
                )
            ),
            OcrResultCodec.RawLine(
                text = "合計 ¥1,280",
                confidence = 0.885f,
                rect = OcrRect(14, 110, 310, 152),
                words = listOf(
                    OcrResultCodec.RawWord("合計", OcrRect(14, 110, 110, 150)),
                    OcrResultCodec.RawWord("¥1,280", OcrRect(126, 112, 310, 152))
                )
            )
        )

        val blob = OcrResultCodec.encodeRawLines(input)
        val decoded = OcrResultCodec.decodeRawLines(blob)
        assertEquals(input, decoded)
    }

    @Test
    fun decode_invalidOrTruncatedBlob_returnsNullSafely() {
        assertNull(OcrResultCodec.decodeRawLines(ByteArray(0)))
        assertNull(OcrResultCodec.decodeRawLines(byteArrayOf(99, 0, 0, 0, 0)))

        val truncated = byteArrayOf(1, 0, 0, 0, 3) // claims 3 lines then EOF
        assertNull(OcrResultCodec.decodeRawLines(truncated))

        val hugeCount = ByteArrayOutputStream().apply {
            DataOutputStream(this).use { out ->
                out.writeByte(1)
                out.writeInt(999_999)
            }
        }.toByteArray()
        assertNull(OcrResultCodec.decodeRawLines(hugeCount))
    }
}
