package com.inferno.gallery.data.decoder

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.stream.IntStream
import kotlin.math.pow

/**
 * Develops a DNG's raw data at half size or smaller, without the platform RAW decoder.
 *
 * Every output pixel comes from one 2x2 cell of the raw image: a Bayer cell (CFA, most phones) or
 * four averaged pixels (LinearRaw, e.g. PhotonCamera). Data may be uncompressed or lossless JPEG,
 * in strips or tiles. Stage 1 gathers the cells; stage 2 develops them in parallel, following the
 * DNG spec and only what the file itself specifies: black and white level, lens shading (GainMap),
 * white balance, colour calibration interpolated for the shot's colour temperature, local tone map
 * (ProfileGainTableMap), BaselineExposure, ProfileToneCurve, lens distortion (WarpRectilinear) and
 * sRGB output. Files without a tone curve get the DNG SDK's default one, like Android's RAW decoder,
 * so they look as bright as in other apps.
 *
 * Returns null for anything else (packed bits, linearization tables, required opcodes it does not
 * implement...), which keeps the embedded-preview and platform-decoder fallbacks.
 */
internal object DngDeveloper {

    /** [warp]: lens distortion still to apply (full-resolution zoom images only). */
    class Image(val pixels: IntArray, val width: Int, val height: Int, val warp: DoubleArray? = null)

    internal class GainMap(
        val cfaIndex: Int,
        val pointsV: Int, val pointsH: Int,
        val spacingV: Double, val spacingH: Double,
        val originV: Double, val originH: Double,
        val gains: FloatArray
    )

    /** A strip or tile of raw data, in raw-image pixels. */
    internal class Segment(val x: Int, val y: Int, val width: Int, val height: Int, val offset: Int, val length: Int)

    internal class Params(
        val width: Int, val height: Int,
        val order: ByteOrder,
        val compressed: Boolean,
        val segments: List<Segment>,
        val cfa: IntArray?,           // colour (0 R, 1 G, 2 B) of each 2x2 position; null for LinearRaw
        val black: FloatArray,        // per 2x2 position (CFA) or per channel (LinearRaw)
        val white: FloatArray,        // same layout as black
        val area: IntArray,           // active area: top, left, bottom, right
        val crop: IntArray,           // default crop inside the active area: x, y, w, h
        val matrix: FloatArray,       // white-balanced camera RGB -> linear sRGB, row-major 3x3
        val wb: FloatArray,           // per colour, min 1 so a clipped highlight stays white
        val exposure: Float,
        val toneCurve: FloatArray,    // input/output pairs: ProfileToneCurve or the default curve
        val shadows: Float,           // linear level rendered as black
        val gainMaps: List<GainMap>,
        val toneMap: GainMap?,        // ProfileGainTableMap with one gain per position
        val warp: DoubleArray?        // WarpRectilinear for all planes: kr0..kr3, kt0, kt1, cx, cy
    ) {
        val channels get() = if (cfa != null) 4 else 3
    }

    internal const val LUT_SIZE = 16384
    internal val onScreenDevelops = java.util.concurrent.atomic.AtomicInteger()
    private const val ON_SCREEN_DIM = 1024

    /** [buf] holds the whole file. Returns null for DNG variants this developer does not handle. */
    /** [cancelled] is polled between stages and rows; when it turns true, a CancellationException is thrown. */
    fun develop(buf: ByteBuffer, targetDim: Int?, cancelled: () -> Boolean = { false }): Image? {
        // Screen-sized develops are for the photo being viewed: thumbnails and scans wait for them and
        // use one core, so the photo on screen gets the whole CPU.
        val onScreen = targetDim == null || targetDim <= 0 || targetDim >= ON_SCREEN_DIM
        if (onScreen) onScreenDevelops.incrementAndGet() else {
            while (onScreenDevelops.get() > 0) { checkCancelled(cancelled); Thread.sleep(10) }
        }
        try {
            val p = parse(buf) ?: return null
            val cropLong = maxOf(p.crop[2], p.crop[3])
            val step = if (targetDim == null || targetDim <= 0) 1 else maxOf(1, cropLong / (2 * targetDim))
            val outW = p.crop[2] / (2 * step); val outH = p.crop[3] / (2 * step)
            if (outW <= 0 || outH <= 0) return null
            val cells = ShortArray(outW * outH * p.channels)
            val gathered = if (p.compressed) gatherCompressed(p, buf, step, outW, outH, cells, onScreen, cancelled)
            else gatherUncompressed(p, buf, step, outW, outH, cells)
            if (!gathered) return null
            checkCancelled(cancelled)
            val pixels = render(p, cells, step, outW, outH)
            return Image(p.warp?.let { warp(pixels, outW, outH, it) } ?: pixels, outW, outH)
        } finally {
            if (onScreen) onScreenDevelops.decrementAndGet()
        }
    }

    // ── Parsing ──

    private class Ifd(val tags: Map<Int, DoubleArray>, val subIfds: List<Int>)

    internal fun parse(buf: ByteBuffer): Params? = runCatching { parseOrThrow(buf) }.getOrNull()

    private fun parseOrThrow(src: ByteBuffer): Params? {
        val b = src.duplicate()
        b.order(if (b.get(0) == 'I'.code.toByte()) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN)
        if (b.getShort(2).toInt() != 42) return null
        val ifd0 = readIfd(b, b.getInt(4))
        // The raw image is IFD0 itself (phones) or one of its SubIFDs (most cameras).
        val raw = (listOf(ifd0) + ifd0.subIfds.map { readIfd(b, it) }).firstOrNull {
            it.int(254) == 0 && (it.int(262) == CFA || it.int(262) == LINEAR_RAW)
        } ?: return null
        val linear = raw.int(262) == LINEAR_RAW
        val spp = raw.int(277, 1)
        if (spp != (if (linear) 3 else 1)) return null
        val compression = raw.int(259)
        if (compression != 1 && compression != 7) return null
        val bits = raw.tags[258] ?: return null
        if (bits.any { it != bits[0] } || bits[0] > 16 || (compression == 1 && bits[0] != 16.0)) return null
        if (raw.tags.containsKey(50712)) return null // LinearizationTable
        if (raw.tags.containsKey(50715) || raw.tags.containsKey(50716)) return null // per-row/column black deltas

        val cfa = if (linear) null else {
            if (raw.int(33421) != 2 || raw.int(33421, idx = 1) != 2) return null
            raw.tags[33422]?.map { it.toInt() }?.toIntArray()?.takeIf {
                it.size == 4 && it.all { c -> c in 0..2 } && it.count { c -> c == 1 } == 2
            } ?: return null
        }

        val width = raw.int(256); val height = raw.int(257)
        val segments = readSegments(raw, width, height) ?: return null
        if (compression == 1) {
            // Uncompressed rows are addressed directly, so strips must be full-width and contiguous.
            if (segments.any { it.x != 0 || it.width != width }) return null
            for (i in 1 until segments.size) {
                if (segments[i].offset != segments[i - 1].offset + segments[i - 1].length) return null
            }
            if (segments.sumOf { it.length.toLong() } < width.toLong() * height * 2) return null
        }

        val channels = if (linear) 3 else 4
        val blackTag = raw.tags[50714] ?: doubleArrayOf(0.0)
        val repeat = raw.tags[50713]
        val black = FloatArray(channels) { i ->
            val perPosition = !linear && blackTag.size == 4 && repeat?.get(0) == 2.0 && repeat.getOrNull(1) == 2.0
            (if (perPosition || (linear && blackTag.size == 3)) blackTag[i] else blackTag[0]).toFloat()
        }
        val whiteTag = raw.tags[50717] ?: doubleArrayOf((1 shl bits[0].toInt()) - 1.0)
        val white = FloatArray(channels) { i -> (if (linear && whiteTag.size == 3) whiteTag[i] else whiteTag[0]).toFloat() }
        if ((0 until channels).any { white[it] <= black[it] }) return null

        val area = raw.tags[50829]?.map { it.toInt() }?.toIntArray() ?: intArrayOf(0, 0, height, width)
        val areaW = area[3] - area[1]; val areaH = area[2] - area[0]
        val origin = raw.tags[50719] ?: doubleArrayOf(0.0, 0.0)
        val size = raw.tags[50720] ?: doubleArrayOf(areaW.toDouble(), areaH.toDouble())
        // Even origin keeps the CFA phase of each output cell.
        val cx = origin[0].toInt() and 1.inv(); val cy = origin[1].toInt() and 1.inv()
        val crop = intArrayOf(cx, cy, minOf(size[0].toInt(), areaW - cx), minOf(size[1].toInt(), areaH - cy))

        // Colour tags may live in IFD0 or the raw IFD.
        fun tag(id: Int) = raw.tags[id] ?: ifd0.tags[id]
        val neutral = tag(50728)?.takeIf { it.size == 3 && it.all { v -> v > 0 } } ?: return null
        val cameraToXyz = cameraToXyzD50(
            neutral,
            colorMatrix = tag(50721) to tag(50722), calibration = tag(50723) to tag(50724),
            forward = tag(50964) to tag(50965), analogBalance = tag(50727),
            illuminants = (tag(50778)?.get(0)?.toInt() ?: 0) to (tag(50779)?.get(0)?.toInt() ?: 0)
        ) ?: return null
        // White balance turns the as-shot neutral into equal channels, smallest multiplier 1, so
        // channels can be clipped at sensor saturation without tinting highlights.
        val neutralMax = neutral.max()
        val wb = FloatArray(3) { (neutralMax / neutral[it]).toFloat() }
        val unbalance = diag(1.0 / wb[0], 1.0 / wb[1], 1.0 / wb[2])
        val matrix = mul(mul(XYZ_D50_TO_SRGB, cameraToXyz), unbalance).map { it.toFloat() }.toFloatArray()

        val exposure = 2.0.pow((tag(50730)?.get(0) ?: 0.0) + (tag(51109)?.get(0) ?: 0.0)).toFloat()
        val toneCurve = tag(50940)?.takeIf { it.size >= 4 && it.size % 2 == 0 }?.map { it.toFloat() }?.toFloatArray()
            ?: DEFAULT_TONE_CURVE
        // DefaultBlackRender: 1 means the file wants no extra shadow contrast.
        val shadows = if (tag(51110)?.get(0) == 1.0) 0f else DEFAULT_SHADOWS
        val opcodes = (1..3).map { readOpcodes(b, raw.tags[-OPCODE_LISTS[it - 1]]) }
        val gainMaps = ArrayList<GainMap>()
        var warp: DoubleArray? = null
        for ((list, ops) in opcodes.withIndex()) for (op in ops) {
            val applied = when {
                op.id == GAIN_MAP && !linear && list < 2 -> readGainMap(b, op)?.also { gainMaps += it }
                op.id == WARP_RECTILINEAR && list == 2 && warp == null -> readWarp(b, op)?.also { warp = it }
                else -> null
            }
            // A required opcode this developer cannot apply would make the result wrong: fall back.
            if (applied == null && op.flags and 1 == 0) return null
        }
        val toneMap = (raw.tags[-PROFILE_GAIN_TABLE_MAP] ?: ifd0.tags[-PROFILE_GAIN_TABLE_MAP])?.let { location ->
            readToneMap(b, location) ?: return null
        }

        return Params(
            width, height, b.order(), compression == 7, segments, cfa, black, white,
            area, crop, matrix, wb, exposure, toneCurve, shadows, gainMaps, toneMap, warp
        )
    }

    private const val CFA = 32803
    private const val LINEAR_RAW = 34892
    private val OPCODE_LISTS = intArrayOf(51008, 51009, 51022)
    private const val PROFILE_GAIN_TABLE_MAP = 52544
    private const val WARP_RECTILINEAR = 1
    private const val GAIN_MAP = 9

    private fun readSegments(raw: Ifd, width: Int, height: Int): List<Segment>? {
        val tiled = raw.tags.containsKey(324)
        val offsets = raw.tags[if (tiled) 324 else 273] ?: return null
        val counts = raw.tags[if (tiled) 325 else 279] ?: return null
        if (offsets.size != counts.size) return null
        val segW = if (tiled) raw.int(322) else width
        val segH = if (tiled) raw.int(323) else raw.int(278, height).coerceAtMost(height)
        if (segW <= 0 || segH <= 0) return null
        val across = (width + segW - 1) / segW
        if (offsets.size < across * ((height + segH - 1) / segH)) return null
        return offsets.indices.map { i ->
            Segment((i % across) * segW, (i / across) * segH, segW, segH, offsets[i].toInt(), counts[i].toInt())
        }
    }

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
            if (tag in OPCODE_LISTS || tag == PROFILE_GAIN_TABLE_MAP) {
                // Binary blocks: keep offset and length under the negated tag, parsed separately.
                tags[-tag] = doubleArrayOf(at.toDouble(), count.toDouble() * unit)
                continue
            }
            if (type == 7 || type == 2 || count > 65536) continue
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

    private class Opcode(val id: Int, val flags: Int, val at: Int, val size: Int)

    /** Opcode lists are always big-endian. */
    private fun readOpcodes(src: ByteBuffer, location: DoubleArray?): List<Opcode> {
        location ?: return emptyList()
        val b = src.duplicate().order(ByteOrder.BIG_ENDIAN)
        var at = location[0].toInt()
        val end = at + location[1].toInt()
        val count = b.getInt(at); at += 4
        val list = ArrayList<Opcode>()
        repeat(count) {
            if (at + 16 > end) return list
            val op = Opcode(b.getInt(at), b.getInt(at + 8), at + 16, b.getInt(at + 12))
            at = op.at + op.size
            if (at > end) return list
            list += op
        }
        return list
    }

    /** GainMap (lens shading) covering one 2x2 CFA position; other layouts return null. */
    private fun readGainMap(src: ByteBuffer, op: Opcode): GainMap? {
        val b = src.duplicate().order(ByteOrder.BIG_ENDIAN)
        val p = op.at
        val top = b.getInt(p); val left = b.getInt(p + 4)
        val planes = b.getInt(p + 20); val rowPitch = b.getInt(p + 24); val colPitch = b.getInt(p + 28)
        val pv = b.getInt(p + 32); val ph = b.getInt(p + 36)
        val mapPlanes = b.getInt(p + 72)
        if (planes != 1 || mapPlanes != 1 || rowPitch != 2 || colPitch != 2 || pv < 1 || ph < 1) return null
        if (76 + 4L * pv * ph > op.size) return null
        return GainMap(
            cfaIndex = (top and 1) * 2 + (left and 1),
            pointsV = pv, pointsH = ph,
            spacingV = b.getDouble(p + 40), spacingH = b.getDouble(p + 48),
            originV = b.getDouble(p + 56), originH = b.getDouble(p + 64),
            gains = FloatArray(pv * ph) { b.getFloat(p + 76 + 4 * it) }
        )
    }

    /** WarpRectilinear with one coefficient set for all planes. */
    private fun readWarp(src: ByteBuffer, op: Opcode): DoubleArray? {
        val b = src.duplicate().order(ByteOrder.BIG_ENDIAN)
        // shortcut: per-plane coefficients (lateral chromatic aberration) are not applied; add a per-channel warp for them.
        if (b.getInt(op.at) != 1 || op.size < 4 + 8 * 8) return null
        return DoubleArray(8) { b.getDouble(op.at + 4 + 8 * it) }
    }

    /**
     * ProfileGainTableMap (DNG 1.6/1.7, in file byte order). Only tables with one entry per position
     * are read: those are a plain spatial gain, which is what phone local tone maps use.
     * shortcut: multi-entry tables (gain by brightness) are skipped; implement the weighted lookup for them.
     */
    private fun readToneMap(b: ByteBuffer, location: DoubleArray): GainMap? {
        val p = location[0].toInt(); val length = location[1].toInt()
        val pv = b.getInt(p); val ph = b.getInt(p + 4)
        val pointsN = b.getInt(p + 40)
        if (pv < 1 || ph < 1 || pointsN != 1) return null
        val count = pv.toLong() * ph
        // DNG 1.7 adds data type, gamma and gain range (16 bytes) before the gains.
        val start = when (length.toLong()) {
            64 + 4 * count -> p + 64
            80 + 4 * count -> if (b.getInt(p + 64) == 3) p + 80 else return null
            else -> return null
        }
        return GainMap(
            cfaIndex = 0, pointsV = pv, pointsH = ph,
            spacingV = b.getDouble(p + 8), spacingH = b.getDouble(p + 16),
            originV = b.getDouble(p + 24), originH = b.getDouble(p + 32),
            gains = FloatArray(count.toInt()) { b.getFloat(start + 4 * it) }
        )
    }

    // ── Stage 1: gather 2x2 cells ──

    /**
     * Stores the raw values of one raw-image row into [cells]. CFA cells keep their four values;
     * LinearRaw cells sum quarter values of their four pixels, which is their average.
     */
    private class CellWriter(val p: Params, val step: Int, val outW: Int, val outH: Int, val cells: ShortArray) {
        private val baseX = p.area[1] + p.crop[0]
        private val baseY = p.area[0] + p.crop[1]
        private val span = 2 * step

        fun write(y: Int, x0: Int, samples: IntArray, count: Int) {
            val relY = y - baseY
            if (relY < 0) return
            val cy = relY / span; val dy = relY % span
            if (dy > 1 || cy >= outH) return
            val first = maxOf(0, (x0 - baseX + span - 1) / span)
            if (p.cfa != null) {
                var ox = first
                while (ox < outW) {
                    val start = baseX + ox * span - x0
                    if (start + 1 >= count) break
                    val i = (cy * outW + ox) * 4 + dy * 2
                    cells[i] = samples[start].toShort(); cells[i + 1] = samples[start + 1].toShort()
                    ox++
                }
            } else {
                var ox = first
                while (ox < outW) {
                    val start = baseX + ox * span - x0
                    if (start + 1 >= count) break
                    val i = (cy * outW + ox) * 3
                    val s = start * 3
                    for (c in 0 until 3) {
                        val sum = (cells[i + c].toInt() and 0xFFFF) + (samples[s + c] ushr 2) + (samples[s + 3 + c] ushr 2)
                        cells[i + c] = sum.toShort()
                    }
                    ox++
                }
            }
        }
    }

    private fun gatherUncompressed(p: Params, src: ByteBuffer, step: Int, outW: Int, outH: Int, cells: ShortArray): Boolean {
        val data = src.duplicate().order(p.order)
        val writer = CellWriter(p, step, outW, outH, cells)
        val spp = if (p.cfa != null) 1 else 3
        val rowSamples = p.width * spp
        val start = p.segments[0].offset.toLong()
        IntStream.range(0, outH).parallel().forEach { oy ->
            val raw = ShortArray(rowSamples)
            val samples = IntArray(rowSamples)
            val view = data.duplicate().order(p.order)
            for (dy in 0..1) {
                val y = p.area[0] + p.crop[1] + oy * 2 * step + dy
                if (y >= p.height) continue
                // Bulk copy of the row: far cheaper than one ByteBuffer.getShort per sample.
                view.position((start + 2L * y * rowSamples).toInt())
                view.asShortBuffer().get(raw)
                for (ox in 0 until outW) {
                    val x = (p.area[1] + p.crop[0] + ox * 2 * step) * spp
                    for (k in x until x + 2 * spp) samples[k] = raw[k].toInt() and 0xFFFF
                }
                writer.write(y, 0, samples, p.width)
            }
        }
        return true
    }

    internal fun checkCancelled(cancelled: () -> Boolean) {
        if (cancelled()) throw kotlin.coroutines.cancellation.CancellationException("DNG develop cancelled")
    }

    private fun gatherCompressed(
        p: Params, src: ByteBuffer, step: Int, outW: Int, outH: Int, cells: ShortArray,
        allCores: Boolean, cancelled: () -> Boolean
    ): Boolean {
        val writer = CellWriter(p, step, outW, outH, cells)
        val spp = if (p.cfa != null) 1 else 3
        val failed = java.util.concurrent.atomic.AtomicBoolean(false)
        // Tiles decode in parallel; a single strip (PhotonCamera) decodes on one core.
        val baseY = p.area[0] + p.crop[1]
        // Few large segments (PhotonCamera: one strip) decode each segment on all cores instead.
        val splitSegments = allCores && p.segments.size < Runtime.getRuntime().availableProcessors()
        val segmentStream = if (splitSegments || !allCores) p.segments.stream() else p.segments.parallelStream()
        segmentStream.forEach { seg ->
            if (failed.get()) return@forEach
            val segRow = seg.width * spp
            val pending = IntArray(segRow)
            var filled = 0
            var y = seg.y
            val pairAlign = if (splitSegments) Math.floorMod(baseY - seg.y, 2) else -1
            val frame = LosslessJpeg.decode(src, seg.offset, seg.length, pairAlign, segRow, cancelled) { row, samples ->
                if (samples.size == segRow) {
                    val imageRow = seg.y + row
                    if (imageRow < p.height) writer.write(imageRow, seg.x, samples, minOf(seg.width, p.width - seg.x))
                } else {
                    // JPEG rows that do not match image rows (e.g. two CFA rows per JPEG row): re-slice.
                    var i = 0
                    while (i < samples.size) {
                        val n = minOf(segRow - filled, samples.size - i)
                        System.arraycopy(samples, i, pending, filled, n)
                        filled += n; i += n
                        if (filled == segRow) {
                            if (y < p.height) writer.write(y, seg.x, pending, minOf(seg.width, p.width - seg.x))
                            y++; filled = 0
                        }
                    }
                }
            }
            if (frame == null) failed.set(true)
        }
        return !failed.get()
    }

    // ── Stage 2: develop cells ──

    internal fun render(p: Params, cells: ShortArray, step: Int, outW: Int, outH: Int): IntArray {
        val areaW = (p.area[3] - p.area[1]).toDouble(); val areaH = (p.area[2] - p.area[0]).toDouble()
        val lut = toneLut(p.exposure, p.toneCurve, p.shadows)
        val pixels = IntArray(outW * outH)
        val channels = p.channels
        val scale = FloatArray(channels) { 1f / (p.white[it] - p.black[it]) }
        val gainFor = arrayOfNulls<GainMap>(4).also { a -> p.gainMaps.forEach { a[it.cfaIndex] = it } }
        val m = p.matrix

        // Map columns depend only on the output column: compute index and weight once per image.
        val colH = DoubleArray(outW) { ox -> (p.area[1] + p.crop[0] + ox * 2 * step - p.area[1] + 1) / areaW }
        val gainCols = arrayOfNulls<Columns>(4).also { a -> for (i in 0 until 4) gainFor[i]?.let { a[i] = Columns(it, colH) } }
        val toneCols = p.toneMap?.let { Columns(it, colH) }
        val cfa = p.cfa; val black = p.black; val wb = p.wb

        IntStream.range(0, outH).parallel().forEach { oy ->
            val row = p.area[0] + p.crop[1] + oy * 2 * step
            val v = (row - p.area[0] + 1) / areaH
            // Gain maps are smooth: interpolate vertically once per row, horizontally per pixel.
            val rowGains = Array(4) { i -> gainFor[i]?.let { verticalSlice(it, v) } }
            val toneSlice = p.toneMap?.let { verticalSlice(it, v) }
            val line = oy * outW
            for (ox in 0 until outW) {
                val at = (line + ox) * channels
                var r: Float; var g: Float; var bl: Float
                if (cfa != null) {
                    r = 0f; g = 0f; bl = 0f
                    for (i in 0 until 4) {
                        var value = ((cells[at + i].toInt() and 0xFFFF) - black[i]) * scale[i]
                        val cols = gainCols[i]
                        if (cols != null) value *= cols.at(rowGains[i]!!, ox)
                        when (cfa[i]) { 0 -> r += value; 1 -> g += value; else -> bl += value }
                    }
                    g *= 0.5f
                } else {
                    r = ((cells[at].toInt() and 0xFFFF) - black[0]) * scale[0]
                    g = ((cells[at + 1].toInt() and 0xFFFF) - black[1]) * scale[1]
                    bl = ((cells[at + 2].toInt() and 0xFFFF) - black[2]) * scale[2]
                }
                // Clip after white balance so saturated highlights become white, not magenta.
                r = (r * wb[0]).coerceIn(0f, 1f)
                g = (g * wb[1]).coerceIn(0f, 1f)
                bl = (bl * wb[2]).coerceIn(0f, 1f)
                var sr = m[0] * r + m[1] * g + m[2] * bl
                var sg = m[3] * r + m[4] * g + m[5] * bl
                var sb = m[6] * r + m[7] * g + m[8] * bl
                if (toneSlice != null) {
                    val gain = toneCols!!.at(toneSlice, ox)
                    sr *= gain; sg *= gain; sb *= gain
                }
                pixels[line + ox] = (0xFF shl 24) or (lut[index(sr)] shl 16) or (lut[index(sg)] shl 8) or lut[index(sb)]
            }
        }
        return pixels
    }

    internal fun index(v: Float) = (v * (LUT_SIZE - 1)).toInt().coerceIn(0, LUT_SIZE - 1)

    internal fun verticalSlice(map: GainMap, v: Double): FloatArray {
        val pos = ((v - map.originV) / map.spacingV).coerceIn(0.0, (map.pointsV - 1).toDouble())
        val r0 = pos.toInt(); val r1 = minOf(r0 + 1, map.pointsV - 1); val t = (pos - r0).toFloat()
        return FloatArray(map.pointsH) { c ->
            val a = map.gains[r0 * map.pointsH + c]; a + (map.gains[r1 * map.pointsH + c] - a) * t
        }
    }

    /** Horizontal interpolation position of a gain map for every output column. */
    internal class Columns(map: GainMap, h: DoubleArray) {
        val c0 = IntArray(h.size); val c1 = IntArray(h.size); val t = FloatArray(h.size)

        init {
            for (ox in h.indices) {
                val pos = ((h[ox] - map.originH) / map.spacingH).coerceIn(0.0, (map.pointsH - 1).toDouble())
                c0[ox] = pos.toInt(); c1[ox] = minOf(c0[ox] + 1, map.pointsH - 1); t[ox] = (pos - c0[ox]).toFloat()
            }
        }

        fun at(slice: FloatArray, ox: Int): Float = slice[c0[ox]] + (slice[c1[ox]] - slice[c0[ox]]) * t[ox]
    }

    /**
     * Linear 0..1 -> 8-bit sRGB: BaselineExposure, shadows, clip, tone curve, then the sRGB transfer
     * function, in the order and with the defaults of the DNG SDK's renderer.
     */
    internal fun toneLut(exposure: Float, curve: FloatArray, shadows: Float): IntArray = IntArray(LUT_SIZE) { i ->
        val x = i.toDouble() / (LUT_SIZE - 1)
        val white = 1.0 / exposure.coerceAtLeast(1f)
        val black = minOf(shadows.toDouble(), 0.99 * white)
        val slope = 1.0 / (white - black)
        val radius = minOf(black / 2, 1 / (16 * slope)) // rounds the corner where shadows reach black
        val ramp = when {
            x <= black - radius -> 0.0
            x < black + radius -> slope / (4 * radius) * (x - black + radius).pow(2)
            else -> (x - black) * slope
        }
        val y = applyCurve(curve, (ramp * exposure.coerceAtMost(1f)).coerceAtMost(1.0))
        val s = if (y <= 0.0031308) 12.92 * y else 1.055 * y.pow(1 / 2.4) - 0.055
        (s * 255 + 0.5).toInt().coerceIn(0, 255)
    }

    private const val DEFAULT_SHADOWS = 0.005f

    /** Adobe DNG SDK default tone curve (dng_tone_curve_acr3_default), reduced to 19 points: within 1/255 of the original. */
    internal val DEFAULT_TONE_CURVE = floatArrayOf(
        0f, 0f, 7f, 0.00539f, 11f, 0.00906f, 16f, 0.01485f, 26f, 0.02967f, 44f, 0.06259f, 73f, 0.12445f,
        137f, 0.2816f, 176f, 0.3705f, 225f, 0.46733f, 284f, 0.5642f, 339f, 0.63854f, 405f, 0.71219f,
        481f, 0.78087f, 567f, 0.84261f, 664f, 0.89653f, 771f, 0.94092f, 893f, 0.97633f, 1024f, 1f
    ).also { for (i in it.indices step 2) it[i] /= 1024f }

    /** shortcut: linear between curve points; the spec's cubic spline differs slightly on sparse curves. */
    private fun applyCurve(curve: FloatArray, x: Double): Double {
        val n = curve.size / 2
        if (x <= curve[0]) return curve[1].toDouble()
        for (k in 1 until n) {
            val x1 = curve[2 * k]
            if (x <= x1) {
                val x0 = curve[2 * k - 2]; val y0 = curve[2 * k - 1]; val y1 = curve[2 * k + 1]
                return if (x1 > x0) y0 + (y1 - y0) * (x - x0) / (x1 - x0) else y1.toDouble()
            }
        }
        return curve[2 * n - 1].toDouble()
    }

    /**
     * WarpRectilinear (lens distortion): each output pixel samples the source at the radially and
     * tangentially distorted position around the optical centre, with bilinear interpolation.
     */
    internal fun warp(src: IntArray, w: Int, h: Int, k: DoubleArray): IntArray {
        val out = IntArray(src.size)
        val warp = Warp(w, h, k)
        IntStream.range(0, h).parallel().forEach { y -> warp.row(src, y, out, y * w) }
        return out
    }

    /** Lens distortion mapping for one image size; [row] fills one output row from [src]. */
    internal class Warp(private val w: Int, private val h: Int, k: DoubleArray) {
        private val cx = (k[6] * (w - 1)).toFloat(); private val cy = (k[7] * (h - 1)).toFloat()
        private val m = maxOf(
            kotlin.math.hypot(cx.toDouble(), cy.toDouble()), kotlin.math.hypot(w - 1.0 - cx, cy.toDouble()),
            kotlin.math.hypot(cx.toDouble(), h - 1.0 - cy), kotlin.math.hypot(w - 1.0 - cx, h - 1.0 - cy)
        ).toFloat()
        private val inv = 1f / m
        private val k0 = k[0].toFloat(); private val k1 = k[1].toFloat(); private val k2 = k[2].toFloat(); private val k3 = k[3].toFloat()
        private val t0 = k[4].toFloat(); private val t1 = k[5].toFloat()

        fun row(src: IntArray, y: Int, out: IntArray, at: Int) {
            val dy = (y - cy) * inv
            for (x in 0 until w) {
                val dx = (x - cx) * inv
                val r2 = dx * dx + dy * dy
                val f = k0 + r2 * (k1 + r2 * (k2 + r2 * k3))
                val sx = cx + m * (dx * f + t0 * 2 * dx * dy + t1 * (r2 + 2 * dx * dx))
                val sy = cy + m * (dy * f + t1 * 2 * dx * dy + t0 * (r2 + 2 * dy * dy))
                out[at + x] = bilinear(src, w, h, sx, sy)
            }
        }
    }

    private fun bilinear(src: IntArray, w: Int, h: Int, x: Float, y: Float): Int {
        val fx = x.coerceIn(0f, w - 1f); val fy = y.coerceIn(0f, h - 1f)
        val x0 = fx.toInt(); val y0 = fy.toInt()
        val x1 = minOf(x0 + 1, w - 1); val y1 = minOf(y0 + 1, h - 1)
        val tx = fx - x0; val ty = fy - y0
        val a = src[y0 * w + x0]; val b = src[y0 * w + x1]; val c = src[y1 * w + x0]; val d = src[y1 * w + x1]
        val wa = (1 - tx) * (1 - ty); val wb = tx * (1 - ty); val wc = (1 - tx) * ty; val wd = tx * ty
        val red = ((a shr 16 and 0xFF) * wa + (b shr 16 and 0xFF) * wb + (c shr 16 and 0xFF) * wc + (d shr 16 and 0xFF) * wd + 0.5f).toInt()
        val green = ((a shr 8 and 0xFF) * wa + (b shr 8 and 0xFF) * wb + (c shr 8 and 0xFF) * wc + (d shr 8 and 0xFF) * wd + 0.5f).toInt()
        val blue = ((a and 0xFF) * wa + (b and 0xFF) * wb + (c and 0xFF) * wc + (d and 0xFF) * wd + 0.5f).toInt()
        return (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
    }

    // ── Colour (DNG spec, "Mapping Camera Color Space to CIE XYZ Space") ──

    /**
     * CameraToXYZ_D50 for the as-shot white balance. The white point is found by iterating between
     * its colour temperature and the calibration interpolated (by inverse temperature) for it.
     */
    private fun cameraToXyzD50(
        neutral: DoubleArray,
        colorMatrix: Pair<DoubleArray?, DoubleArray?>,
        calibration: Pair<DoubleArray?, DoubleArray?>,
        forward: Pair<DoubleArray?, DoubleArray?>,
        analogBalance: DoubleArray?,
        illuminants: Pair<Int, Int>
    ): DoubleArray? {
        val cm1 = colorMatrix.first?.takeIf { it.size == 9 } ?: return null
        val cm2 = colorMatrix.second?.takeIf { it.size == 9 }
        val t1 = illuminantTemperature(illuminants.first)
        val t2 = illuminantTemperature(illuminants.second)
        val dual = cm2 != null && t1 > 0 && t2 > 0 && t1 != t2
        // Weight of the first calibration set for a colour temperature.
        fun weight(t: Double) = if (!dual) 1.0 else ((1 / t - 1 / t2) / (1 / t1 - 1 / t2)).coerceIn(0.0, 1.0)
        fun pick(pair: Pair<DoubleArray?, DoubleArray?>, g: Double): DoubleArray? {
            val a = pair.first?.takeIf { it.size == 9 }; val b = pair.second?.takeIf { it.size == 9 }
            return when {
                a != null && b != null && dual -> DoubleArray(9) { g * a[it] + (1 - g) * b[it] }
                else -> a ?: b
            }
        }
        val ab = analogBalance?.takeIf { it.size == 3 }?.let { diag(it[0], it[1], it[2]) } ?: diag(1.0, 1.0, 1.0)
        fun abcc(g: Double) = mul(ab, pick(calibration, g) ?: diag(1.0, 1.0, 1.0))

        var xy = doubleArrayOf(0.3457, 0.3585) // D50
        var g: Double
        for (iteration in 0 until 30) {
            g = weight(colourTemperature(xy[0], xy[1]))
            val xyz = mulVec(invert(mul(abcc(g), pick(colorMatrix, g)!!)) ?: return null, neutral)
            val sum = xyz.sum()
            if (sum <= 0) return null
            val next = doubleArrayOf(xyz[0] / sum, xyz[1] / sum)
            val done = kotlin.math.abs(next[0] - xy[0]) + kotlin.math.abs(next[1] - xy[1]) < 1e-7
            xy = next
            if (done) break
        }
        g = weight(colourTemperature(xy[0], xy[1]))
        val toReference = invert(abcc(g)) ?: return null
        val fm = pick(forward, g)
        return if (fm != null) {
            val ref = mulVec(toReference, neutral)
            if (ref.any { it <= 0 }) return null
            mul(mul(fm, diag(1 / ref[0], 1 / ref[1], 1 / ref[2])), toReference)
        } else {
            val cameraToXyz = invert(mul(abcc(g), pick(colorMatrix, g)!!)) ?: return null
            mul(bradfordToD50(xy), cameraToXyz)
        }
    }

    /** McCamy's approximation of correlated colour temperature from CIE xy, in kelvin. */
    private fun colourTemperature(x: Double, y: Double): Double {
        val n = (x - 0.3320) / (0.1858 - y)
        return (449 * n * n * n + 3525 * n * n + 6823.3 * n + 5520.33).coerceIn(1000.0, 50000.0)
    }

    /** Colour temperatures of the EXIF LightSource values DNG calibrations use. */
    private fun illuminantTemperature(code: Int): Double = when (code) {
        17, 3 -> 2850.0                // Standard light A, tungsten
        24 -> 3200.0                   // ISO studio tungsten
        23 -> 5000.0                   // D50
        1, 4, 9, 18, 20 -> 5500.0      // daylight, flash, fine weather, standard B, D55
        21, 10, 19 -> 6500.0           // D65, cloudy, standard C
        22, 11 -> 7500.0               // D75, shade
        12 -> 6400.0                   // daylight fluorescent
        13 -> 5050.0                   // day white fluorescent
        2, 14 -> 4150.0                // fluorescent, cool white fluorescent
        15 -> 3525.0                   // white fluorescent
        16 -> 2925.0                   // warm white fluorescent
        else -> 0.0
    }

    private fun bradfordToD50(xy: DoubleArray): DoubleArray {
        val white = doubleArrayOf(xy[0] / xy[1], 1.0, (1 - xy[0] - xy[1]) / xy[1])
        val src = mulVec(BRADFORD, white); val dst = mulVec(BRADFORD, doubleArrayOf(0.96422, 1.0, 0.82521))
        return mul(mul(invert(BRADFORD)!!, diag(dst[0] / src[0], dst[1] / src[1], dst[2] / src[2])), BRADFORD)
    }

    private val BRADFORD = doubleArrayOf(
        0.8951, 0.2664, -0.1614,
        -0.7502, 1.7135, 0.0367,
        0.0389, -0.0685, 1.0296
    )

    // ── 3x3 matrices, row-major ──

    private val XYZ_D50_TO_SRGB = doubleArrayOf(
        3.1338561, -1.6168667, -0.4906146,
        -0.9787684, 1.9161415, 0.0334540,
        0.0719453, -0.2289914, 1.4052427
    )

    private fun diag(a: Double, b: Double, c: Double) = doubleArrayOf(a, 0.0, 0.0, 0.0, b, 0.0, 0.0, 0.0, c)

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
