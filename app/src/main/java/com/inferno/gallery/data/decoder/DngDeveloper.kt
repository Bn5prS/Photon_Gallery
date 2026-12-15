package com.inferno.gallery.data.decoder

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.stream.IntStream
import kotlin.math.pow

/**
 * Develops the Bayer sensor data of a DNG at half size or smaller, without the platform RAW decoder.
 *
 * Each output pixel is one 2x2 CFA cell (no demosaicing), so a 12 MP photo becomes 3 MP in a single
 * parallel pass: black level, lens shading (GainMap opcodes), white balance, ForwardMatrix colour,
 * BaselineExposure with highlight roll-off, sRGB gamma.
 *
 * shortcut: only uncompressed 16-bit CFA data (Pixel and most phone DNGs); lossless-JPEG, packed
 * and LinearRaw DNGs return null and use the platform decoder. Add an LJ92 reader for those.
 */
internal object DngDeveloper {

    class Image(val pixels: IntArray, val width: Int, val height: Int)

    internal class GainMap(
        val cfaIndex: Int,
        val pointsV: Int, val pointsH: Int,
        val spacingV: Double, val spacingH: Double,
        val originV: Double, val originH: Double,
        val gains: FloatArray
    )

    internal class Params(
        val width: Int, val height: Int,
        val dataOffset: Long, val order: ByteOrder,
        val cfa: IntArray,            // colour (0 R, 1 G, 2 B) of each 2x2 position, row-major
        val black: FloatArray,        // per 2x2 position
        val white: Float,
        val area: IntArray,           // active area: top, left, bottom, right
        val crop: IntArray,           // default crop inside the active area: x, y, w, h
        val matrix: FloatArray,       // white-balanced camera RGB -> linear sRGB, row-major 3x3
        val wb: FloatArray,           // per colour, min 1 so a clipped highlight stays white
        val exposure: Float,
        val gainMaps: List<GainMap>
    )

    private const val LUT_SIZE = 16384
    private const val CONTRAST = 0.6

    /** [buf] holds the whole file. Returns null for DNG variants this developer does not handle. */
    fun develop(buf: ByteBuffer, targetDim: Int?): Image? {
        val p = parse(buf) ?: return null
        val cropLong = maxOf(p.crop[2], p.crop[3])
        val step = if (targetDim == null || targetDim <= 0) 1 else maxOf(1, cropLong / (2 * targetDim))
        return render(p, buf, step)
    }

    // ── Parsing ──

    private class Ifd(val tags: Map<Int, DoubleArray>, val subIfds: List<Int>)

    internal fun parse(buf: ByteBuffer): Params? = runCatching { parseOrThrow(buf) }.getOrNull()

    private fun parseOrThrow(src: ByteBuffer): Params? {
        val b = src.duplicate()
        b.order(if (b.get(0) == 'I'.code.toByte()) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN)
        if (b.getShort(2).toInt() != 42) return null
        val ifd0 = readIfd(b, b.getInt(4))
        // The raw image is IFD0 itself (Pixel) or one of its SubIFDs (most cameras).
        val raw = (listOf(ifd0) + ifd0.subIfds.map { readIfd(b, it) }).firstOrNull {
            it.int(254) == 0 && it.int(262) == 32803
        } ?: return null
        if (raw.int(259) != 1 || raw.int(258) != 16 || raw.int(277, 1) != 1) return null
        if (raw.tags.containsKey(50712)) return null // LinearizationTable
        if (raw.int(33421) != 2 || raw.int(33421, idx = 1) != 2) return null
        val cfa = raw.tags[33422]?.map { it.toInt() }?.toIntArray()?.takeIf { it.size == 4 } ?: return null
        if (cfa.any { it !in 0..2 } || cfa.count { it == 1 } != 2) return null

        val width = raw.int(256); val height = raw.int(257)
        // Strips must be contiguous so rows can be addressed directly.
        val offsets = raw.tags[273] ?: return null
        val counts = raw.tags[279] ?: return null
        for (i in 1 until offsets.size) if (offsets[i] != offsets[i - 1] + counts[i - 1]) return null
        if (counts.sum() < width.toDouble() * height * 2) return null

        val blackTag = raw.tags[50714] ?: doubleArrayOf(0.0)
        val blackRepeat = raw.tags[50713]
        if (raw.tags.containsKey(50715) || raw.tags.containsKey(50716)) return null // per-row/column black deltas
        val black = FloatArray(4) { i ->
            if (blackTag.size == 4 && blackRepeat?.get(0) == 2.0) blackTag[i].toFloat() else blackTag[0].toFloat()
        }
        val white = raw.tags[50717]?.get(0)?.toFloat() ?: 65535f

        val area = raw.tags[50829]?.map { it.toInt() }?.toIntArray() ?: intArrayOf(0, 0, height, width)
        val areaW = area[3] - area[1]; val areaH = area[2] - area[0]
        val origin = raw.tags[50719] ?: doubleArrayOf(0.0, 0.0)
        val size = raw.tags[50720] ?: doubleArrayOf(areaW.toDouble(), areaH.toDouble())
        // Even origin keeps the CFA phase of each output cell.
        val cx = origin[0].toInt() and 1.inv(); val cy = origin[1].toInt() and 1.inv()
        val crop = intArrayOf(cx, cy, minOf(size[0].toInt(), areaW - cx), minOf(size[1].toInt(), areaH - cy))

        // Colour tags may live in IFD0 or the raw IFD.
        fun tag(id: Int) = raw.tags[id] ?: ifd0.tags[id]
        val neutral = tag(50728)?.takeIf { it.size == 3 } ?: return null
        // shortcut: uses the D65 calibration when present instead of interpolating by colour temperature.
        val forward = (tag(50965) ?: tag(50964))?.takeIf { it.size == 9 } ?: return null
        val calib = (tag(50724) ?: tag(50723))?.takeIf { it.size == 9 } ?: diag(1.0, 1.0, 1.0)
        val analog = tag(50727)?.takeIf { it.size == 3 }?.let { diag(it[0], it[1], it[2]) } ?: diag(1.0, 1.0, 1.0)
        val toReference = invert(mul(analog, calib)) ?: return null
        val refNeutral = mulVec(toReference, neutral)
        if (refNeutral.any { it <= 0.0 }) return null
        // DNG spec: CameraToXYZ_D50 = ForwardMatrix * D * Inverse(AB * CC), D = 1 / ReferenceNeutral.
        // The white balance part (D * Inverse(AB * CC)) is diagonal here when CC and AB are.
        val balance = mul(diag(1 / refNeutral[0], 1 / refNeutral[1], 1 / refNeutral[2]), toReference)
        if (!isDiagonal(balance)) return null
        val wbRaw = doubleArrayOf(balance[0], balance[4], balance[8])
        val wbMin = wbRaw.min()
        // Scale so the smallest multiplier is 1; the matrix takes the inverse scale back out.
        val wb = FloatArray(3) { (wbRaw[it] / wbMin).toFloat() }
        val matrix = mul(XYZ_D50_TO_SRGB, forward).map { (it * wbMin).toFloat() }.toFloatArray()

        val exposure = 2.0.pow(tag(50730)?.get(0) ?: 0.0).toFloat()
        val gainMaps = readGainMaps(b, raw.tags[OPCODE_LIST_2])

        return Params(
            width, height, offsets[0].toLong(), b.order(), cfa, black, white,
            area, crop, matrix, wb, exposure, gainMaps
        )
    }

    /** Pseudo tag holding OpcodeList2's offset and length, which is not read as numbers. */
    private const val OPCODE_LIST_2 = -1

    private fun Ifd.int(tag: Int, default: Int = -1, idx: Int = 0) = tags[tag]?.getOrNull(idx)?.toInt() ?: default

    private fun readIfd(b: ByteBuffer, offset: Int): Ifd {
        val n = b.getShort(offset).toInt() and 0xFFFF
        val tags = HashMap<Int, DoubleArray>(n * 2)
        var sub = emptyList<Int>()
        for (i in 0 until n) {
            val e = offset + 2 + 12 * i
            val tag = b.getShort(e).toInt() and 0xFFFF
            val type = b.getShort(e + 2).toInt() and 0xFFFF
            val count = b.getInt(e + 4)
            val unit = TYPE_SIZE.getOrElse(type) { 0 }
            if (unit == 0 || count <= 0) continue
            val at = if (unit.toLong() * count <= 4) e + 8 else b.getInt(e + 8)
            if (tag == 51009) { // OpcodeList2: keep the offset, the list is parsed separately
                tags[OPCODE_LIST_2] = doubleArrayOf(at.toDouble(), count.toDouble())
                continue
            }
            if (type == 7 || type == 2 || count > 4096) continue
            val values = DoubleArray(count) { k -> readValue(b, type, at + k * unit) }
            tags[tag] = values
            if (tag == 330) sub = values.map { it.toInt() }
        }
        return Ifd(tags, sub)
    }

    private val TYPE_SIZE = intArrayOf(0, 1, 1, 2, 4, 8, 1, 1, 2, 4, 8, 4, 8, 4)

    private fun readValue(b: ByteBuffer, type: Int, at: Int): Double = when (type) {
        1 -> (b.get(at).toInt() and 0xFF).toDouble()
        3 -> (b.getShort(at).toInt() and 0xFFFF).toDouble()
        4, 13 -> (b.getInt(at).toLong() and 0xFFFFFFFFL).toDouble()
        5 -> (b.getInt(at).toLong() and 0xFFFFFFFFL).toDouble() / (b.getInt(at + 4).toLong() and 0xFFFFFFFFL).coerceAtLeast(1)
        6 -> b.get(at).toDouble()
        8 -> b.getShort(at).toDouble()
        9 -> b.getInt(at).toDouble()
        10 -> b.getInt(at).toDouble() / b.getInt(at + 4).let { if (it == 0) 1 else it }
        11 -> b.getFloat(at).toDouble()
        12 -> b.getDouble(at)
        else -> 0.0
    }

    /** Reads GainMap opcodes (lens shading) that each cover one 2x2 CFA position. Opcode lists are big-endian. */
    private fun readGainMaps(src: ByteBuffer, location: DoubleArray?): List<GainMap> {
        location ?: return emptyList()
        val b = src.duplicate().order(ByteOrder.BIG_ENDIAN)
        var at = location[0].toInt()
        val end = at + location[1].toInt()
        val count = b.getInt(at); at += 4
        val maps = ArrayList<GainMap>()
        repeat(count) {
            if (at + 16 > end) return maps
            val id = b.getInt(at); val size = b.getInt(at + 12); val p = at + 16
            at = p + size
            if (id != 9) return@repeat
            val top = b.getInt(p); val left = b.getInt(p + 4)
            val planes = b.getInt(p + 20); val rowPitch = b.getInt(p + 24); val colPitch = b.getInt(p + 28)
            val pv = b.getInt(p + 32); val ph = b.getInt(p + 36)
            val mapPlanes = b.getInt(p + 72)
            if (planes != 1 || mapPlanes != 1 || rowPitch != 2 || colPitch != 2 || pv < 1 || ph < 1) return@repeat
            if (76 + 4L * pv * ph > size) return@repeat
            maps += GainMap(
                cfaIndex = (top and 1) * 2 + (left and 1),
                pointsV = pv, pointsH = ph,
                spacingV = b.getDouble(p + 40), spacingH = b.getDouble(p + 48),
                originV = b.getDouble(p + 56), originH = b.getDouble(p + 64),
                gains = FloatArray(pv * ph) { b.getFloat(p + 76 + 4 * it) }
            )
        }
        return maps
    }

    // ── Rendering ──

    internal fun render(p: Params, src: ByteBuffer, step: Int): Image {
        val outW = p.crop[2] / (2 * step); val outH = p.crop[3] / (2 * step)
        val data = src.duplicate().order(p.order)
        val areaW = (p.area[3] - p.area[1]).toDouble(); val areaH = (p.area[2] - p.area[0]).toDouble()
        val lut = toneLut(p.exposure)
        val pixels = IntArray(outW * outH)
        // Colour of each 2x2 position, and the scale that maps its raw value to 0..1.
        val scale = FloatArray(4) { 1f / (p.white - p.black[it]) }
        val gainFor = arrayOfNulls<GainMap>(4).also { a -> p.gainMaps.forEach { a[it.cfaIndex] = it } }
        val m = p.matrix

        IntStream.range(0, outH).parallel().forEach { oy ->
            val row = p.area[0] + p.crop[1] + oy * 2 * step  // even row in the active area's CFA phase
            val v = (row - p.area[0] + 1) / areaH
            // Gain maps are smooth: interpolate vertically once per row, horizontally per pixel.
            val rowGains = Array(4) { i -> gainFor[i]?.let { verticalSlice(it, v) } }
            val line = oy * outW
            for (ox in 0 until outW) {
                val col = p.area[1] + p.crop[0] + ox * 2 * step
                val h = (col - p.area[1] + 1) / areaW
                var r = 0f; var g = 0f; var bl = 0f
                for (i in 0 until 4) {
                    val y = row + (i shr 1); val x = col + (i and 1)
                    val rawValue = (data.getShort((p.dataOffset + 2L * (y.toLong() * p.width + x)).toInt()).toInt() and 0xFFFF)
                    var value = (rawValue - p.black[i]) * scale[i]
                    gainFor[i]?.let { value *= horizontal(it, rowGains[i]!!, h) }
                    when (p.cfa[i]) { 0 -> r += value; 1 -> g += value; else -> bl += value }
                }
                // Clip after white balance so saturated highlights become white, not magenta.
                r = (r * p.wb[0]).coerceIn(0f, 1f)
                g = (g * 0.5f * p.wb[1]).coerceIn(0f, 1f)
                bl = (bl * p.wb[2]).coerceIn(0f, 1f)
                val sr = m[0] * r + m[1] * g + m[2] * bl
                val sg = m[3] * r + m[4] * g + m[5] * bl
                val sb = m[6] * r + m[7] * g + m[8] * bl
                pixels[line + ox] = (0xFF shl 24) or (lut[index(sr)] shl 16) or (lut[index(sg)] shl 8) or lut[index(sb)]
            }
        }
        return Image(pixels, outW, outH)
    }

    private fun index(v: Float) = (v * (LUT_SIZE - 1)).toInt().coerceIn(0, LUT_SIZE - 1)

    private fun verticalSlice(map: GainMap, v: Double): FloatArray {
        val pos = ((v - map.originV) / map.spacingV).coerceIn(0.0, (map.pointsV - 1).toDouble())
        val r0 = pos.toInt(); val r1 = minOf(r0 + 1, map.pointsV - 1); val t = (pos - r0).toFloat()
        return FloatArray(map.pointsH) { c ->
            val a = map.gains[r0 * map.pointsH + c]; a + (map.gains[r1 * map.pointsH + c] - a) * t
        }
    }

    private fun horizontal(map: GainMap, slice: FloatArray, h: Double): Float {
        val pos = ((h - map.originH) / map.spacingH).coerceIn(0.0, (map.pointsH - 1).toDouble())
        val c0 = pos.toInt(); val c1 = minOf(c0 + 1, map.pointsH - 1); val t = (pos - c0).toFloat()
        return slice[c0] + (slice[c1] - slice[c0]) * t
    }

    /** Linear 0..1 -> 8-bit sRGB, with BaselineExposure applied and highlights rolled off instead of clipped. */
    internal fun toneLut(exposure: Float): IntArray {
        val w2 = exposure.toDouble() * exposure // the brightest input maps exactly to white
        return IntArray(LUT_SIZE) { i ->
            val x = i.toDouble() / (LUT_SIZE - 1) * exposure
            val y = if (exposure > 1f) x * (1 + x / w2) / (1 + x) else x
            val s = if (y <= 0.0031308) 12.92 * y else 1.055 * y.pow(1 / 2.4) - 0.055
            // Gentle S-curve: raw data has no in-camera contrast, so it would look flat.
            val c = s + CONTRAST * s * (1 - s) * (2 * s - 1)
            (c * 255 + 0.5).toInt().coerceIn(0, 255)
        }
    }

    // ── 3x3 matrices, row-major ──

    private val XYZ_D50_TO_SRGB = doubleArrayOf(
        3.1338561, -1.6168667, -0.4906146,
        -0.9787684, 1.9161415, 0.0334540,
        0.0719453, -0.2289914, 1.4052427
    )

    private fun diag(a: Double, b: Double, c: Double) = doubleArrayOf(a, 0.0, 0.0, 0.0, b, 0.0, 0.0, 0.0, c)

    private fun isDiagonal(m: DoubleArray) = intArrayOf(1, 2, 3, 5, 6, 7).all { kotlin.math.abs(m[it]) < 1e-9 }

    private fun mul(a: DoubleArray, b: DoubleArray) = DoubleArray(9) { i ->
        val r = i / 3; val c = i % 3
        a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c]
    }

    private fun mulVec(a: DoubleArray, v: DoubleArray) = DoubleArray(3) { r ->
        a[r * 3] * v[0] + a[r * 3 + 1] * v[1] + a[r * 3 + 2] * v[2]
    }

    private fun invert(m: DoubleArray): DoubleArray? {
        val det = m[0] * (m[4] * m[8] - m[5] * m[7]) - m[1] * (m[3] * m[8] - m[5] * m[6]) + m[2] * (m[3] * m[7] - m[4] * m[6])
        if (kotlin.math.abs(det) < 1e-12) return null
        return doubleArrayOf(
            (m[4] * m[8] - m[5] * m[7]) / det, (m[2] * m[7] - m[1] * m[8]) / det, (m[1] * m[5] - m[2] * m[4]) / det,
            (m[5] * m[6] - m[3] * m[8]) / det, (m[0] * m[8] - m[2] * m[6]) / det, (m[2] * m[3] - m[0] * m[5]) / det,
            (m[3] * m[7] - m[4] * m[6]) / det, (m[1] * m[6] - m[0] * m[7]) / det, (m[0] * m[4] - m[1] * m[3]) / det
        )
    }
}
