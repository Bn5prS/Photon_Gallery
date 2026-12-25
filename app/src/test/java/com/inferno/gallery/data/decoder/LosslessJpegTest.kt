package com.inferno.gallery.data.decoder

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LosslessJpegTest {

    /** Smooth gradients plus noise, with jumps big enough to need long codes and byte stuffing. */
    private fun image(width: Int, height: Int, comps: Int) = IntArray(width * height * comps) { i ->
        val p = i / comps; val x = p % width; val y = p / width; val c = i % comps
        val noise = ((i * 2654435761L) ushr 20).toInt() and 0x3FF
        val jump = if ((x / 37 + y / 23) % 5 == 0) 40000 else 0
        (x * 97 + y * 53 + c * 1000 + noise + jump) and 0xFFFF
    }

    private var workerRows = 0

    private fun decode(stream: ByteArray, parallel: Boolean, rowLength: Int, total: Int = 1 shl 22): IntArray? {
        val out = IntArray(total)
        var rows = 0
        val frame = LosslessJpeg.decode(
            ByteBuffer.wrap(stream), 0, stream.size,
            pairAlign = if (parallel) 0 else -1, parallelRowLength = rowLength
        ) { row, samples ->
            synchronized(out) {
                System.arraycopy(samples, 0, out, row * samples.size, samples.size)
                if (Thread.currentThread().name.contains("ForkJoinPool")) workerRows++
                rows++
            }
        } ?: return null
        return out.copyOf(frame.width * frame.height * frame.components)
    }

    @Test
    fun sequentialDecodeRestoresEverySample() {
        val pixels = image(64, 48, 3)
        assertArrayEquals(pixels, decode(encode(pixels, 64, 48, 3), parallel = false, rowLength = 0))
    }

    @Test
    fun parallelDecodeMatchesTheImage() {
        // Large enough for several chunks, so chunks must resynchronise to decode correctly.
        val pixels = image(512, 768, 3)
        val stream = encode(pixels, 512, 768, 3)
        assertArrayEquals(pixels, decode(stream, parallel = true, rowLength = 512 * 3))
        assertTrue("rows were decoded on worker threads", workerRows > 0)
    }

    @Test
    fun singleComponentAndOtherPredictorsDecode() {
        val pixels = image(40, 30, 1)
        for (predictor in 1..7) {
            assertArrayEquals("predictor $predictor", pixels, decode(encode(pixels, 40, 30, 1, predictor), false, 0))
        }
    }

    @Test
    fun rejectsStreamsItCannotDecode() {
        assertNull(decode(byteArrayOf(0, 1, 2, 3), parallel = false, rowLength = 0))
        val withRestarts = encode(image(8, 8, 1), 8, 8, 1, restartInterval = 4)
        assertNull(decode(withRestarts, parallel = false, rowLength = 0))
    }

    @Test
    fun extendFollowsTheJpegSignConvention() {
        val pixels = intArrayOf(0, 65535, 32768, 1, 65534, 0)
        assertEquals(pixels.toList(), decode(encode(pixels, 6, 1, 1), false, 0)!!.toList())
    }

    // ── A minimal lossless JPEG encoder ──

    /** Code lengths for size classes 0..16. Variable lengths, as in real files: fixed-length codes never resynchronise. */
    private val codeLengths = intArrayOf(3, 3, 3, 3, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9)

    private fun encode(
        pixels: IntArray, width: Int, height: Int, comps: Int,
        predictor: Int = 1, restartInterval: Int = 0
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun u8(v: Int) = out.write(v and 0xFF)
        fun u16(v: Int) { u8(v shr 8); u8(v) }
        u16(0xFFD8)
        u16(0xFFC3); u16(8 + 3 * comps); u8(16); u16(height); u16(width); u8(comps)
        for (c in 0 until comps) { u8(c); u8(0x11); u8(0) }
        u16(0xFFC4); u16(2 + 17 + 17); u8(0)
        for (len in 1..16) u8(codeLengths.count { it == len })
        val order = (0..16).sortedBy { codeLengths[it] }
        order.forEach { u8(it) }
        // Canonical codes, assigned exactly as the decoder rebuilds them.
        val codes = IntArray(17)
        var code = 0; var len = 1
        for (sym in order) {
            while (len < codeLengths[sym]) { code = code shl 1; len++ }
            codes[sym] = code++
        }
        if (restartInterval > 0) { u16(0xFFDD); u16(4); u16(restartInterval) }
        u16(0xFFDA); u16(6 + 2 * comps); u8(comps)
        for (c in 0 until comps) { u8(c); u8(0) }
        u8(predictor); u8(0); u8(0)

        var acc = 0L; var bits = 0
        fun put(value: Int, n: Int) {
            acc = (acc shl n) or (value.toLong() and ((1L shl n) - 1)); bits += n
            while (bits >= 8) {
                val b = ((acc ushr (bits - 8)) and 0xFF).toInt()
                out.write(b); if (b == 0xFF) out.write(0)
                bits -= 8
            }
        }
        fun at(x: Int, y: Int, c: Int) = pixels[(y * width + x) * comps + c]
        for (y in 0 until height) for (x in 0 until width) for (c in 0 until comps) {
            val ra = if (x > 0) at(x - 1, y, c) else 0
            val rb = if (y > 0) at(x, y - 1, c) else 0
            val rc = if (x > 0 && y > 0) at(x - 1, y - 1, c) else 0
            val pred = when {
                y == 0 -> if (x == 0) 1 shl 15 else ra
                x == 0 -> rb
                else -> when (predictor) {
                    1 -> ra; 2 -> rb; 3 -> rc; 4 -> ra + rb - rc
                    5 -> ra + ((rb - rc) shr 1); 6 -> rb + ((ra - rc) shr 1); else -> (ra + rb) shr 1
                }
            }
            var diff = (at(x, y, c) - pred) and 0xFFFF
            if (diff >= 32768) diff -= 65536
            val size = if (diff == 0) 0 else if (diff == -32768) 16 else 32 - Integer.numberOfLeadingZeros(kotlin.math.abs(diff))
            put(codes[size], codeLengths[size])
            if (size in 1..15) put(if (diff < 0) diff - 1 else diff, size)
        }
        if (bits > 0) put(0x7F, 8 - bits)
        u16(0xFFD9)
        return out.toByteArray()
    }
}
