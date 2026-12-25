package com.inferno.gallery.data.decoder

import java.nio.ByteBuffer
import java.util.stream.IntStream

/**
 * Full-resolution development for deep zoom, with the same DNG processing as [DngDeveloper]
 * (which works on 2x2 cells and gives half resolution).
 *
 * LinearRaw rows are developed as they are decoded. Bayer data is first normalised in place
 * (black level, lens shading), then demosaiced with Malvar-He-Cutler gradient-corrected
 * interpolation (5x5, no colour fringes of plain bilinear) while developing each pixel.
 * The returned pixels are the default crop, unrotated; lens distortion is left in [DngDeveloper.Image.warp]
 * for the caller to apply while copying into a bitmap.
 */
internal object DngZoomDeveloper {

    /** Fixed point of normalised Bayer values: 1.0 = ONE, room for lens shading gains up to 4. */
    private const val ONE = 16384

    fun develop(buf: ByteBuffer, cancelled: () -> Boolean = { false }): DngDeveloper.Image? {
        val p = DngDeveloper.parse(buf) ?: return null
        DngDeveloper.onScreenDevelops.incrementAndGet()
        try {
            val w = p.crop[2]; val h = p.crop[3]
            val out = IntArray(w * h)
            val ok = if (p.cfa == null) linear(p, buf, out, cancelled) else bayer(p, buf, out, cancelled)
            DngDeveloper.checkCancelled(cancelled)
            return if (ok) DngDeveloper.Image(out, w, h, p.warp) else null
        } finally {
            DngDeveloper.onScreenDevelops.decrementAndGet()
        }
    }

    /** Per-image constants shared by both paths. */
    private class Look(val p: DngDeveloper.Params) {
        val lut = DngDeveloper.toneLut(p.exposure, p.toneCurve, p.shadows)
        val areaW = (p.area[3] - p.area[1]).toDouble()
        val areaH = (p.area[2] - p.area[0]).toDouble()
        val x0 = p.area[1] + p.crop[0]
        val y0 = p.area[0] + p.crop[1]
        val w = p.crop[2]
        private val m = p.matrix
        private val toneCols = p.toneMap?.let { map ->
            DngDeveloper.Columns(map, DoubleArray(w) { (x0 + it - p.area[1] + 1) / areaW })
        }

        fun toneSlice(y: Int) = p.toneMap?.let { DngDeveloper.verticalSlice(it, (y - p.area[0] + 1) / areaH) }

        /** Camera RGB, normalised to 0..1, of crop column [ox] -> ARGB. */
        fun pixel(r0: Float, g0: Float, b0: Float, ox: Int, toneSlice: FloatArray?): Int {
            val r = (r0 * p.wb[0]).coerceIn(0f, 1f)
            val g = (g0 * p.wb[1]).coerceIn(0f, 1f)
            val b = (b0 * p.wb[2]).coerceIn(0f, 1f)
            var sr = m[0] * r + m[1] * g + m[2] * b
            var sg = m[3] * r + m[4] * g + m[5] * b
            var sb = m[6] * r + m[7] * g + m[8] * b
            if (toneSlice != null) {
                val gain = toneCols!!.at(toneSlice, ox)
                sr *= gain; sg *= gain; sb *= gain
            }
            return (0xFF shl 24) or (lut[DngDeveloper.index(sr)] shl 16) or
                (lut[DngDeveloper.index(sg)] shl 8) or lut[DngDeveloper.index(sb)]
        }
    }

    // ── LinearRaw: three samples per pixel ──

    private fun linear(p: DngDeveloper.Params, src: ByteBuffer, out: IntArray, cancelled: () -> Boolean): Boolean {
        val look = Look(p)
        val scale = FloatArray(3) { 1f / (p.white[it] - p.black[it]) }
        val black = p.black
        fun span(y: Int, x: Int, samples: IntArray, count: Int) {
            val oy = y - look.y0
            if (oy < 0 || oy >= p.crop[3]) return
            val slice = look.toneSlice(y)
            for (i in 0 until count) {
                val ox = x + i - look.x0
                if (ox < 0 || ox >= look.w) continue
                val s = i * 3
                out[oy * look.w + ox] = look.pixel(
                    (samples[s] - black[0]) * scale[0], (samples[s + 1] - black[1]) * scale[1],
                    (samples[s + 2] - black[2]) * scale[2], ox, slice
                )
            }
        }
        return readRows(p, src, 3, cancelled, ::span)
    }

    // ── Bayer: normalise, then demosaic while developing ──

    private fun bayer(p: DngDeveloper.Params, src: ByteBuffer, out: IntArray, cancelled: () -> Boolean): Boolean {
        val cfa = p.cfa!!
        val width = p.width
        val raw = ShortArray(width * p.height)
        val look = Look(p)
        val scale = FloatArray(4) { 1f / (p.white[it] - p.black[it]) }
        val gainFor = arrayOfNulls<DngDeveloper.GainMap>(4).also { a -> p.gainMaps.forEach { a[it.cfaIndex] = it } }
        val left = p.area[1]; val top = p.area[0]; val right = p.area[3] - 1; val bottom = p.area[2] - 1
        val gainCols = Array(4) { i ->
            gainFor[i]?.let { map -> DngDeveloper.Columns(map, DoubleArray(width) { (it - left + 1) / look.areaW }) }
        }
        // Normalise each row as it arrives: black level, white level and lens shading, as fixed point.
        fun span(y: Int, x: Int, samples: IntArray, count: Int) {
            if (y < top || y > bottom) return
            val slices = Array(4) { i -> gainFor[i]?.let { DngDeveloper.verticalSlice(it, (y - top + 1) / look.areaH) } }
            val rowPos = ((y - top) and 1) * 2
            for (i in 0 until count) {
                val xx = x + i
                if (xx < left || xx > right) continue
                val pos = rowPos + ((xx - left) and 1)
                var v = (samples[i] - p.black[pos]) * scale[pos]
                val cols = gainCols[pos]
                if (cols != null) v *= cols.at(slices[pos]!!, xx)
                raw[y * width + xx] = (v * ONE).toInt().coerceIn(0, 65535).toShort()
            }
        }
        if (!readRows(p, src, 1, cancelled, ::span)) return false
        DngDeveloper.checkCancelled(cancelled)

        fun at(x: Int, y: Int): Int {
            val xx = if (x < left) 2 * left - x else if (x > right) 2 * right - x else x
            val yy = if (y < top) 2 * top - y else if (y > bottom) 2 * bottom - y else y
            return raw[yy * width + xx].toInt() and 0xFFFF
        }
        fun colour(x: Int, y: Int) = cfa[((y - top) and 1) * 2 + ((x - left) and 1)]
        val inv = 1f / (ONE * 16)

        IntStream.range(0, p.crop[3]).parallel().forEach { oy ->
            val y = look.y0 + oy
            val slice = look.toneSlice(y)
            val rgb = IntArray(3)
            for (ox in 0 until look.w) {
                val x = look.x0 + ox
                val c = colour(x, y)
                val centre = at(x, y)
                val cross1 = at(x - 1, y) + at(x + 1, y) + at(x, y - 1) + at(x, y + 1)
                val cross2 = at(x - 2, y) + at(x + 2, y) + at(x, y - 2) + at(x, y + 2)
                val diag = at(x - 1, y - 1) + at(x + 1, y - 1) + at(x - 1, y + 1) + at(x + 1, y + 1)
                // Malvar-He-Cutler kernels, all scaled by 16.
                rgb[c] = centre * 16
                if (c == 1) {
                    val rowNeighbours = at(x - 1, y) + at(x + 1, y)
                    val colNeighbours = at(x, y - 1) + at(x, y + 1)
                    val rowFar = at(x - 2, y) + at(x + 2, y)
                    val colFar = at(x, y - 2) + at(x, y + 2)
                    rgb[colour(x + 1, y)] = 10 * centre - 2 * diag - 2 * rowFar + 8 * rowNeighbours + colFar
                    rgb[colour(x, y + 1)] = 10 * centre - 2 * diag - 2 * colFar + 8 * colNeighbours + rowFar
                } else {
                    rgb[1] = 8 * centre - 2 * cross2 + 4 * cross1
                    rgb[2 - c] = 12 * centre - 3 * cross2 + 4 * diag
                }
                out[oy * look.w + ox] = look.pixel(
                    maxOf(rgb[0], 0) * inv, maxOf(rgb[1], 0) * inv, maxOf(rgb[2], 0) * inv, ox, slice
                )
            }
        }
        return true
    }

    // ── Reading rows of raw data ──

    /** Hands every raw row (or tile row) to [span] as samples; rows may arrive from several threads. */
    private fun readRows(
        p: DngDeveloper.Params, src: ByteBuffer, spp: Int, cancelled: () -> Boolean,
        span: (y: Int, x: Int, samples: IntArray, count: Int) -> Unit
    ): Boolean {
        if (!p.compressed) {
            val rowSamples = p.width * spp
            val start = p.segments[0].offset.toLong()
            var failed = false
            IntStream.range(0, p.height).parallel().forEach { y ->
                if (failed || cancelled()) { failed = true; return@forEach }
                val raw = ShortArray(rowSamples)
                val view = src.duplicate().order(p.order)
                view.position((start + 2L * y * rowSamples).toInt())
                view.asShortBuffer().get(raw)
                span(y, 0, IntArray(rowSamples) { raw[it].toInt() and 0xFFFF }, p.width)
            }
            return !failed
        }
        val split = p.segments.size < Runtime.getRuntime().availableProcessors()
        val segments = if (split) p.segments.stream() else p.segments.parallelStream()
        var failed = false
        segments.forEach { seg ->
            if (failed) return@forEach
            val segRow = seg.width * spp
            val count = minOf(seg.width, p.width - seg.x)
            val pending = IntArray(segRow)
            var filled = 0
            var y = seg.y
            val frame = LosslessJpeg.decode(src, seg.offset, seg.length, if (split) 0 else -1, segRow, cancelled) { row, samples ->
                if (samples.size == segRow) {
                    if (seg.y + row < p.height) span(seg.y + row, seg.x, samples, count)
                } else {
                    // JPEG rows that do not match image rows (e.g. two Bayer rows per JPEG row): re-slice.
                    var i = 0
                    while (i < samples.size) {
                        val n = minOf(segRow - filled, samples.size - i)
                        System.arraycopy(samples, i, pending, filled, n)
                        filled += n; i += n
                        if (filled == segRow) {
                            if (y < p.height) span(y, seg.x, pending, count)
                            y++; filled = 0
                        }
                    }
                }
            }
            if (frame == null) failed = true
        }
        return !failed
    }
}
