package com.inferno.gallery.data.decoder

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DngDeveloperTest {

    private val black = 64
    private val white = 1023
    private val neutral = doubleArrayOf(0.5, 1.0, 0.6)
    // Pixel 6 ForwardMatrix: maps white-balanced neutral to D50 white.
    private val forward = doubleArrayOf(0.4362, 0.385, 0.1431, 0.2226, 0.7168, 0.0606, 0.0139, 0.0971, 0.7141)
    private val colorMatrix = doubleArrayOf(0.9074, -0.2012, -0.0511, -0.1072, 1.18, -0.0008, 0.0159, -0.0375, 1.3707)

    /** CFA is G B / R G, like a Pixel. [level] is the scene brightness before white balance, 0..1. */
    private fun dng(
        size: Int = 8,
        compression: Int = 1,
        gain: Float? = null,
        level: (x: Int, y: Int) -> Double = { _, _ -> 0.1 }
    ): ByteBuffer {
        val cfa = intArrayOf(1, 2, 0, 1)
        val pixels = ShortArray(size * size) { i ->
            val x = i % size; val y = i / size
            val color = cfa[(y and 1) * 2 + (x and 1)]
            (black + (level(x, y) * neutral[color] * (white - black)).coerceAtMost((white - black).toDouble())).toInt().toShort()
        }
        val opcodes = gain?.let { gainMapOpcodes(it) }
        val entries = mutableListOf(
            Entry(254, 4, intArrayOf(0)), Entry(256, 4, intArrayOf(size)), Entry(257, 4, intArrayOf(size)),
            Entry(258, 3, intArrayOf(16)), Entry(259, 3, intArrayOf(compression)), Entry(262, 3, intArrayOf(32803)),
            Entry(273, 4, intArrayOf(0)), Entry(277, 3, intArrayOf(1)), Entry(279, 4, intArrayOf(size * size * 2)),
            Entry(33421, 3, intArrayOf(2, 2)), Entry(33422, 1, cfa),
            Entry(50713, 3, intArrayOf(2, 2)), Entry(50714, 4, IntArray(4) { black }), Entry(50717, 4, intArrayOf(white)),
            Entry(50721, 10, rationals(colorMatrix)), Entry(50728, 5, rationals(neutral)),
            Entry(50965, 10, rationals(forward))
        )
        if (opcodes != null) entries += Entry(51009, 7, opcodes.map { it.toInt() }.toIntArray())
        return Tiff(entries.sortedBy { it.tag }, pixels).build()
    }

    @Test
    fun neutralGreyComesOutGreyAtHalfSize() {
        val image = DngDeveloper.develop(dng(), null)!!
        assertEquals(4, image.width); assertEquals(4, image.height)
        val (r, g, b) = rgb(image.pixels[5])
        assertTrue("got $r $g $b", maxOf(r, g, b) - minOf(r, g, b) <= 3)
        assertTrue(g in 60..200)
    }

    @Test
    fun clippedHighlightsAreWhiteNotTinted() {
        val image = DngDeveloper.develop(dng { _, _ -> 5.0 }, null)!!
        assertEquals(Triple(255, 255, 255), rgb(image.pixels[0]))
    }

    @Test
    fun brighterSceneGivesBrighterPixels() {
        val image = DngDeveloper.develop(dng { x, _ -> if (x < 4) 0.05 else 0.4 }, null)!!
        assertTrue(rgb(image.pixels[3]).second > rgb(image.pixels[0]).second + 30)
    }

    @Test
    fun gainMapBrightensTheImage() {
        val plain = rgb(DngDeveloper.develop(dng(), null)!!.pixels[5]).second
        val shaded = rgb(DngDeveloper.develop(dng(gain = 2f), null)!!.pixels[5]).second
        assertTrue("$plain vs $shaded", shaded > plain + 20)
    }

    @Test
    fun smallTargetSkipsCells() {
        val image = DngDeveloper.develop(dng(size = 32), 4)!!
        assertEquals(4, image.width)
    }

    @Test
    fun unsupportedCompressionFallsBack() {
        assertNull(DngDeveloper.develop(dng(compression = 7), null))
        assertNull(DngDeveloper.develop(ByteBuffer.wrap(ByteArray(64)), null))
        assertNotNull(DngDeveloper.develop(dng(), null))
    }

    @Test
    fun zoomDevelopIsFullSizeAndNeutral() {
        val half = DngDeveloper.develop(dng(), null)!!
        val full = DngZoomDeveloper.develop(dng())!!
        assertEquals(8, full.width); assertEquals(8, full.height)
        for (pixel in full.pixels) {
            val (r, g, b) = rgb(pixel)
            assertTrue("got $r $g $b", maxOf(r, g, b) - minOf(r, g, b) <= 3)
            assertTrue("full ${rgb(pixel)} vs half ${rgb(half.pixels[0])}", kotlin.math.abs(g - rgb(half.pixels[0]).second) <= 3)
        }
    }

    @Test(expected = kotlin.coroutines.cancellation.CancellationException::class)
    fun cancelledDevelopStops() {
        DngDeveloper.develop(dng(), null) { true }
    }

    @Test
    fun toneCurveIsMonotonicAndFullRange() {
        for (shadows in listOf(0f, 0.005f)) for (exposure in listOf(1f, 4f)) {
            val lut = DngDeveloper.toneLut(exposure, DngDeveloper.DEFAULT_TONE_CURVE, shadows)
            assertEquals(0, lut.first()); assertEquals(255, lut.last())
            assertTrue((1 until lut.size).all { lut[it] >= lut[it - 1] })
        }
    }

    @Test
    fun defaultToneMatchesTheDngSdk() {
        // Linear 18% grey: the SDK's default curve gives 0.38809 without shadows: sRGB level 167.
        val grey = (0.18 * (DngDeveloper.LUT_SIZE - 1)).toInt()
        assertEquals(167.0, DngDeveloper.toneLut(1f, DngDeveloper.DEFAULT_TONE_CURVE, 0f)[grey].toDouble(), 1.0)
        assertTrue(DngDeveloper.toneLut(1f, DngDeveloper.DEFAULT_TONE_CURVE, 0.005f)[grey] <= 167)
    }

    // ── Helpers ──

    private fun rgb(p: Int) = Triple(p shr 16 and 0xFF, p shr 8 and 0xFF, p and 0xFF)

    private fun rationals(values: DoubleArray) = values.flatMap { listOf((it * 10000).toInt(), 10000) }.toIntArray()

    /** Four GainMaps (one per CFA position), 2x2 points, all [gain]. Opcode lists are big-endian. */
    private fun gainMapOpcodes(gain: Float): ByteArray {
        val params = 76 + 4 * 4
        val b = ByteBuffer.allocate(4 + 4 * (16 + params)).order(ByteOrder.BIG_ENDIAN)
        b.putInt(4)
        for (i in 0 until 4) {
            b.putInt(9).putInt(0x01030000).putInt(0).putInt(params)
            b.putInt(i shr 1).putInt(i and 1).putInt(8).putInt(8) // top, left, bottom, right
            b.putInt(0).putInt(1).putInt(2).putInt(2).putInt(2).putInt(2) // plane, planes, pitches, points
            b.putDouble(1.0).putDouble(1.0).putDouble(0.0).putDouble(0.0).putInt(1)
            repeat(4) { b.putFloat(gain) }
        }
        return b.array()
    }

    private class Entry(val tag: Int, val type: Int, val values: IntArray)

    /** Little-endian TIFF: header, one IFD, out-of-line values, then pixel data. */
    private class Tiff(val entries: List<Entry>, val pixels: ShortArray) {
        fun build(): ByteBuffer {
            val unit = mapOf(1 to 1, 3 to 2, 4 to 4, 5 to 8, 7 to 1, 10 to 8)
            fun bytes(e: Entry) = if (e.type == 5 || e.type == 10) e.values.size / 2 * 8 else e.values.size * unit.getValue(e.type)
            val ifdSize = 2 + entries.size * 12 + 4
            val extra = entries.sumOf { if (bytes(it) > 4) bytes(it) else 0 }
            val dataAt = 8 + ifdSize + extra
            val b = ByteBuffer.allocate(dataAt + pixels.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            b.put('I'.code.toByte()).put('I'.code.toByte()).putShort(42).putInt(8)
            b.putShort(entries.size.toShort())
            var out = 8 + ifdSize
            for (e in entries) {
                val count = if (e.type == 5 || e.type == 10) e.values.size / 2 else e.values.size
                b.putShort(e.tag.toShort()).putShort(e.type.toShort()).putInt(count)
                val target = if (bytes(e) > 4) out.also { b.putInt(it); out += bytes(e) } else b.position().also { b.putInt(0) }
                val values = if (e.tag == 273) intArrayOf(dataAt) else e.values
                val w = b.duplicate().order(ByteOrder.LITTLE_ENDIAN).position(target) as ByteBuffer
                values.forEach { v ->
                    when (e.type) { 1, 7 -> w.put(v.toByte()); 3 -> w.putShort(v.toShort()); else -> w.putInt(v) }
                }
            }
            b.putInt(0)
            b.position(dataAt)
            pixels.forEach { b.putShort(it) }
            return b.also { it.rewind() }
        }
    }
}
