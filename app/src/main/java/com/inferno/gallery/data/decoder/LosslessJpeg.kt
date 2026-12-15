package com.inferno.gallery.data.decoder

import java.nio.ByteBuffer

/**
 * Decoder for lossless JPEG (ITU T.81 process 14, "LJ92"), the compression DNG uses for raw data.
 * Rows are handed to a callback as they are decoded, so a whole frame is never held in memory.
 *
 * Huffman codes are decoded through a 14-bit lookup table that usually also yields the difference
 * value, so most samples cost one table read.
 */
internal object LosslessJpeg {

    class Frame(val width: Int, val height: Int, val components: Int)

    private const val LOOKUP_BITS = 14
    private const val LOOKUP_MASK = (1 shl LOOKUP_BITS) - 1
    private const val SLOW_EXTRA = 0x40 // entry knows code length and size, but the extra bits do not fit

    private class Table(bits: IntArray, values: IntArray) {
        val lookup = IntArray(1 shl LOOKUP_BITS)
        val maxCode = IntArray(18) { -1 }
        val valPtr = IntArray(17)
        val minCode = IntArray(17)
        val values = values

        init {
            var code = 0; var k = 0
            for (len in 1..16) {
                valPtr[len] = k; minCode[len] = code
                repeat(bits[len]) {
                    if (len <= LOOKUP_BITS) fill(code, len, values[k])
                    code++; k++
                }
                maxCode[len] = if (bits[len] > 0) code - 1 else -1
                code = code shl 1
            }
            maxCode[17] = Int.MAX_VALUE
        }

        private fun fill(code: Int, len: Int, size: Int) {
            val shift = LOOKUP_BITS - len
            for (fillBits in 0 until (1 shl shift)) {
                val index = (code shl shift) or fillBits
                lookup[index] = when {
                    size == 0 -> len
                    size == 16 -> (32768 shl 8) or len
                    len + size <= LOOKUP_BITS -> {
                        val extra = (index ushr (LOOKUP_BITS - len - size)) and ((1 shl size) - 1)
                        (extend(extra, size) shl 8) or (len + size)
                    }
                    else -> (size shl 8) or SLOW_EXTRA or len
                }
            }
        }
    }

    private fun extend(v: Int, size: Int) = if (v < (1 shl (size - 1))) v - (1 shl size) + 1 else v

    /**
     * Decodes the lossless JPEG stream at [offset] in [buf]. [onRow] receives each row as
     * width x components samples, interleaved; the array is reused between calls.
     * With [pairAlign] >= 0 and rows of [parallelRowLength] samples, the scan may be decoded on all
     * cores: rows then arrive from several threads, out of order, but rows pairAlign + 2n and
     * pairAlign + 2n + 1 always arrive together on one thread.
     * Returns null for streams this decoder does not handle.
     */
    fun decode(
        buf: ByteBuffer,
        offset: Int,
        length: Int,
        pairAlign: Int = -1,
        parallelRowLength: Int = 0,
        cancelled: () -> Boolean = { false },
        onRow: (row: Int, samples: IntArray) -> Unit
    ): Frame? {
        val reader = ByteReader(buf, offset, offset + length)
        if (reader.next() != 0xFF || reader.next() != 0xD8) return null
        val tables = arrayOfNulls<Table>(4)
        var width = 0; var height = 0; var components = 0; var precision = 0
        val compIds = IntArray(4)
        while (true) {
            if (reader.next() != 0xFF) return null
            var marker = reader.next()
            while (marker == 0xFF) marker = reader.next()
            val segLength = (reader.next() shl 8) or reader.next()
            when (marker) {
                0xC3 -> {
                    precision = reader.next()
                    height = (reader.next() shl 8) or reader.next()
                    width = (reader.next() shl 8) or reader.next()
                    components = reader.next()
                    if (components !in 1..4) return null
                    for (c in 0 until components) {
                        compIds[c] = reader.next()
                        if (reader.next() != 0x11) return null // subsampled components are not used by DNG
                        reader.next()
                    }
                }
                0xC4 -> {
                    var left = segLength - 2
                    while (left > 0) {
                        val id = reader.next() and 0x0F
                        val bits = IntArray(17)
                        var total = 0
                        for (len in 1..16) { bits[len] = reader.next(); total += bits[len] }
                        val values = IntArray(total) { reader.next() }
                        if (id > 3) return null
                        tables[id] = Table(bits, values)
                        left -= 17 + total
                    }
                }
                0xDD -> {
                    val interval = (reader.next() shl 8) or reader.next()
                    // shortcut: restart intervals are not supported; no DNG writer seen uses them.
                    if (interval != 0) return null
                }
                0xDA -> {
                    val count = reader.next()
                    if (count != components || width <= 0 || height <= 0) return null
                    val compTables = arrayOfNulls<Table>(count)
                    for (i in 0 until count) {
                        val id = reader.next()
                        if (compIds.indexOf(id) != i) return null
                        compTables[i] = tables[reader.next() ushr 4] ?: return null
                    }
                    val predictor = reader.next()
                    reader.next()
                    val pointTransform = reader.next() and 0x0F
                    if (predictor !in 1..7 || precision !in 2..16) return null
                    val frame = Frame(width, height, components)
                    val rowSink: (Int, IntArray) -> Unit = { row, samples ->
                        if (cancelled()) throw kotlin.coroutines.cancellation.CancellationException("decode cancelled")
                        onRow(row, samples)
                    }
                    val scanTables = compTables.requireNoNulls()
                    // Parallel rows arrive out of order, so they must map 1:1 onto image rows.
                    val parallel = pairAlign >= 0 && predictor == 1 && height >= 64 &&
                        width * components == parallelRowLength &&
                        ParallelScan(buf, reader.offset(), offset + length, frame, scanTables, precision, pointTransform)
                            .run(pairAlign, rowSink)
                    if (!parallel) decodeScan(reader, frame, scanTables, predictor, precision, pointTransform, rowSink)
                    return frame
                }
                else -> reader.skip(segLength - 2)
            }
        }
    }

    private fun decodeScan(
        reader: ByteReader,
        frame: Frame,
        tables: Array<Table>,
        predictor: Int,
        precision: Int,
        pointTransform: Int,
        onRow: (Int, IntArray) -> Unit
    ) {
        if (predictor == 1) return scanPredictor1(reader, frame, tables, precision, pointTransform, onRow)
        val c = frame.components
        val rowLength = frame.width * c
        var current = IntArray(rowLength)
        var previous = IntArray(rowLength)
        val mask = (1 shl precision) - 1
        val bits = BitReader(reader)
        val lookups = Array(c) { tables[it].lookup }
        for (y in 0 until frame.height) {
            for (i in 0 until rowLength) {
                val comp = i % c
                val diff = bits.decode(tables[comp], lookups[comp])
                val ra = if (i >= c) current[i - c] else 0
                val pred = when {
                    y == 0 -> if (i < c) 1 shl (precision - pointTransform - 1) else ra
                    i < c -> previous[i]
                    else -> when (predictor) {
                        1 -> ra
                        2 -> previous[i]
                        3 -> previous[i - c]
                        4 -> ra + previous[i] - previous[i - c]
                        5 -> ra + ((previous[i] - previous[i - c]) shr 1)
                        6 -> previous[i] + ((ra - previous[i - c]) shr 1)
                        else -> (ra + previous[i]) shr 1
                    }
                }
                current[i] = (pred + diff) and mask
            }
            if (pointTransform == 0) {
                onRow(y, current)
            } else {
                onRow(y, IntArray(rowLength) { current[it] shl pointTransform })
            }
            val t = previous; previous = current; current = t
        }
    }

    /**
     * Predictor 1 (left neighbour), used by nearly every DNG writer. Same result as the general
     * loop, but bit buffer and input position live in locals so the hot loop stays in registers.
     */
    private fun scanPredictor1(
        reader: ByteReader,
        frame: Frame,
        tables: Array<Table>,
        precision: Int,
        pointTransform: Int,
        onRow: (Int, IntArray) -> Unit
    ) {
        val comps = frame.components
        val rowLength = frame.width * comps
        val row = IntArray(rowLength)
        val out = if (pointTransform == 0) row else IntArray(rowLength)
        val rowStart = IntArray(comps) { 1 shl (precision - pointTransform - 1) }
        val mask = (1 shl precision) - 1
        val lookups = Array(comps) { tables[it].lookup }
        val slow = BitReader(reader)
        var acc = 0L
        var count = 0
        var chunk = reader.chunk
        var pos = reader.pos
        var limit = reader.chunkLength
        for (y in 0 until frame.height) {
            var i = 0
            while (i < rowLength) {
                for (c in 0 until comps) {
                    if (count < 32) {
                        while (count <= 56) {
                            var b: Int
                            if (pos < limit && chunk[pos] != (-1).toByte()) {
                                b = chunk[pos++].toInt() and 0xFF
                            } else {
                                reader.pos = pos
                                b = reader.nextEntropyByte()
                                chunk = reader.chunk; pos = reader.pos; limit = reader.chunkLength
                            }
                            acc = (acc shl 8) or b.toLong()
                            count += 8
                        }
                    }
                    val entry = lookups[c][((acc ushr (count - LOOKUP_BITS)) and LOOKUP_MASK.toLong()).toInt()]
                    val consumed = entry and 0x3F
                    val diff: Int
                    if (consumed != 0 && entry and SLOW_EXTRA == 0) {
                        count -= consumed
                        diff = entry shr 8
                    } else if (consumed != 0) {
                        // Code fits the table, its extra bits do not: take them directly (count >= 32 here).
                        count -= consumed
                        val size = entry shr 8
                        diff = when (size) {
                            0 -> 0
                            16 -> 32768
                            else -> {
                                count -= size
                                extend(((acc ushr count) and ((1L shl size) - 1)).toInt(), size)
                            }
                        }
                    } else {
                        slow.load(acc, count)
                        diff = slow.decode(tables[c], lookups[c])
                        acc = slow.acc; count = slow.count
                        chunk = reader.chunk; pos = reader.pos; limit = reader.chunkLength
                    }
                    val pred = if (i < comps) rowStart[c] else row[i - comps]
                    row[i] = (pred + diff) and mask
                    i++
                }
            }
            for (c in 0 until comps) rowStart[c] = row[c]
            if (pointTransform != 0) for (k in 0 until rowLength) out[k] = row[k] shl pointTransform
            onRow(y, out)
        }
    }

    /**
     * Decodes one lossless JPEG scan on all cores although it has no restart markers.
     *
     * Huffman streams resynchronise: a decoder started at an arbitrary bit soon falls onto the same
     * symbol boundaries as the true decode. So the data is cut into chunks and each is decoded
     * speculatively from its first bit (pass 1, parallel), recording where its symbols start. Where
     * one chunk's decode, run past its end, meets a symbol start (and component) of the next chunk's,
     * the rest of that chunk is known to be right, which fixes every chunk's absolute sample index.
     * Pass 2 then finds each row's bit position and first values, and decodes rows in parallel.
     * Only predictor 1 is handled: its rows depend on the previous row only through their first sample.
     */
    private class ParallelScan(
        buf: ByteBuffer, start: Int, end: Int,
        private val frame: Frame,
        private val tables: Array<Table>,
        private val precision: Int,
        private val pointTransform: Int
    ) {
        private val comps = frame.components
        private val rowLength = frame.width * comps
        private val data: ByteArray
        private val size: Int

        private val lookups = Array(tables.size) { tables[it].lookup }

        init {
            // Remove byte stuffing once, so any bit can be addressed directly. Pieces are counted,
            // then copied, in parallel; no piece starts right after an 0xFF, so stuffing never spans two.
            val total = end - start
            val pieceCount = minOf(Runtime.getRuntime().availableProcessors() * 2, total / (256 * 1024)).coerceAtLeast(1)
            val bounds = IntArray(pieceCount + 1) { start + (total.toLong() * it / pieceCount).toInt() }
            for (k in 1 until pieceCount) {
                while (bounds[k] < end && buf.get(bounds[k] - 1) == (-1).toByte()) bounds[k]++
                bounds[k] = maxOf(bounds[k], bounds[k - 1])
            }
            // One buffer: every core copies its piece from the file, then compacts it in place
            // (output never overtakes input); the pieces are then moved together.
            val raw = ByteArray(total + 16)
            val counts = IntArray(pieceCount)
            val ended = BooleanArray(pieceCount)
            (0 until pieceCount).toList().parallelStream().forEach { k ->
                val from = bounds[k] - start; val to = bounds[k + 1] - start
                buf.duplicate().apply { position(bounds[k]) }.get(raw, from, to - from)
                var o = from; var i = from
                while (i < to) {
                    val b = raw[i]
                    if (b == (-1).toByte()) {
                        if (i + 1 < to && raw[i + 1] == 0.toByte()) { raw[o++] = b; i += 2; continue }
                        ended[k] = true // marker (or a lone 0xFF at the very end): end of scan
                        break
                    }
                    raw[o++] = b; i++
                }
                counts[k] = o - from
            }
            val used = (ended.indexOfFirst { it }.takeIf { it >= 0 } ?: (pieceCount - 1)) + 1
            var o = counts[0]
            for (k in 1 until used) {
                System.arraycopy(raw, bounds[k] - start, raw, o, counts[k])
                o += counts[k]
            }
            // Zero padding lets the bit readers load a few bytes past the end without bounds checks.
            java.util.Arrays.fill(raw, o, minOf(o + 16, raw.size), 0)
            data = raw; size = o
        }

        private class Cursor(val data: ByteArray, val size: Int) {
            var acc = 0L
            var count = 0
            var pos = 0
            val bit get() = pos * 8L - count

            fun seek(bit: Long) {
                pos = (bit ushr 3).toInt(); acc = 0; count = 0
                fill()
                count -= (bit and 7).toInt()
            }

            fun fill() {
                while (count <= 56) {
                    acc = (acc shl 8) or (if (pos < size) data[pos].toLong() and 0xFF else 0L)
                    pos++; count += 8
                }
            }

            private fun take(n: Int): Int {
                if (count < n) fill()
                count -= n
                return ((acc ushr count) and ((1L shl n) - 1)).toInt()
            }

            private var fastEntry = 0

            /** Consumes the next code. Returns -1 when its difference is already in [fastEntry], else its size. */
            private fun symbol(table: Table): Int {
                if (count < 32) fill()
                val entry = table.lookup[((acc ushr (count - LOOKUP_BITS)) and LOOKUP_MASK.toLong()).toInt()]
                val consumed = entry and 0x3F
                if (consumed != 0 && entry and SLOW_EXTRA == 0) {
                    count -= consumed
                    fastEntry = entry
                    return -1
                }
                if (consumed != 0) {
                    count -= consumed
                    return entry shr 8
                }
                var code = take(1)
                var len = 1
                while (len <= 16 && code > table.maxCode[len]) { code = (code shl 1) or take(1); len++ }
                return if (len > 16) 0 else table.values[table.valPtr[len] + code - table.minCode[len]]
            }

            fun skip(table: Table) {
                val s = symbol(table)
                if (s > 0 && s != 16) { if (count < s) fill(); count -= s }
            }

            fun diff(table: Table): Int {
                val s = symbol(table)
                if (s < 0) return fastEntry shr 8
                return when (s) {
                    0 -> 0
                    16 -> 32768
                    else -> extend(take(s), s)
                }
            }
        }

        private inner class Chunk(val startBit: Long, val endBit: Long) {
            val records = LongArray(RECORDS)
            var recordCount = 0
            val checkpoints = ArrayList<Long>()
            var symbols = 0
            var syncLocal = -1   // own symbol index where it met a later chunk's decode
            var nextLocal = -1   // that chunk's symbol index at that point
            var syncTarget = -1  // which chunk: the next one, or a later one if it never met the next

            fun record() {
                val c = Cursor(data, size)
                c.seek(startBit)
                while (recordCount < RECORDS && c.bit < size * 8L) {
                    records[recordCount] = c.bit
                    c.skip(tables[recordCount % comps])
                    recordCount++
                }
            }

            fun scan(chunks: List<Chunk>, index: Int) {
                val c = Cursor(data, size)
                c.seek(startBit)
                // Bit reader in locals: this loop runs once per sample.
                var acc = c.acc; var count = c.count; var pos = c.pos
                val endOfData = size * 8L
                var target = index + 1
                var next = chunks.getOrNull(target)
                var nextStart = next?.startBit ?: Long.MAX_VALUE
                var i = 0; var rp = 0; var phase = 0
                while (true) {
                    val bit = pos * 8L - count
                    if (bit >= endOfData) break
                    if (i and (CHECKPOINT - 1) == 0) checkpoints += bit
                    if (bit >= nextStart) {
                        val n = next!!
                        while (rp < n.recordCount && n.records[rp] < bit) rp++
                        if (rp >= n.recordCount) {
                            // Never met this chunk's decode: keep going and absorb it, try the one after.
                            target++; next = chunks.getOrNull(target)
                            nextStart = next?.startBit ?: Long.MAX_VALUE
                            rp = 0
                            continue
                        }
                        if (n.records[rp] == bit && rp % comps == phase) {
                            syncLocal = i; nextLocal = rp; syncTarget = target
                            break
                        }
                    }
                    if (count < 32) {
                        while (count <= 56) { acc = (acc shl 8) or (data[pos++].toLong() and 0xFF); count += 8 }
                    }
                    val entry = lookups[phase][((acc ushr (count - LOOKUP_BITS)) and LOOKUP_MASK.toLong()).toInt()]
                    val consumed = entry and 0x3F
                    if (consumed != 0) {
                        count -= consumed
                        if (entry and SLOW_EXTRA != 0) { val sz = entry shr 8; if (sz != 16) count -= sz }
                    } else {
                        c.acc = acc; c.count = count; c.pos = pos
                        c.skip(tables[phase])
                        acc = c.acc; count = c.count; pos = c.pos
                    }
                    i++
                    if (++phase == comps) phase = 0
                }
                symbols = i
            }

            /** Bit position of own symbol [local], valid on this chunk's own decode path. */
            fun seekTo(c: Cursor, local: Int) {
                if (local < recordCount) { c.seek(records[local]); return }
                val cp = local / CHECKPOINT
                c.seek(checkpoints[cp])
                for (k in cp * CHECKPOINT until local) c.skip(tables[k % comps])
            }
        }

        fun run(pairAlign: Int, onRow: (Int, IntArray) -> Unit): Boolean {
            val chunkCount = minOf(Runtime.getRuntime().availableProcessors() * 4, size / (64 * 1024)).coerceAtLeast(1)
            if (chunkCount < 2) return false
            val chunks = List(chunkCount) { k ->
                Chunk(size.toLong() * 8 * k / chunkCount, size.toLong() * 8 * (k + 1) / chunkCount)
            }
            chunks.parallelStream().forEach { it.record() }
            chunks.indices.toList().parallelStream().forEach { k -> chunks[k].scan(chunks, k) }

            // Follow the chain of meeting points from chunk 0: each chunk on it owns the samples from
            // where it was met up to where it meets the next. Absorbed chunks are skipped.
            val path = ArrayList<Chunk>(); val base = ArrayList<Long>(); val valid = ArrayList<Int>()
            var k = 0; var kBase = 0L; var kValid = 0
            while (true) {
                path += chunks[k]; base += kBase; valid += kValid
                val chunk = chunks[k]
                if (chunk.syncTarget < 0) break
                val nextBase = kBase + chunk.syncLocal - chunk.nextLocal
                if (nextBase + chunk.nextLocal <= kBase + kValid) return false
                kBase = nextBase; kValid = chunk.nextLocal; k = chunk.syncTarget
            }
            val total = rowLength.toLong() * frame.height
            if (base.last() + path.last().symbols < total) return false
            val owners = LongArray(path.size) { base[it] + valid[it] }

            // Pass 2a: bit position and first values of every row.
            val rowBit = LongArray(frame.height)
            val firstDiff = IntArray(frame.height * comps)
            (0 until frame.height).toList().parallelStream().forEach { y ->
                val s = y.toLong() * rowLength
                var owner = owners.binarySearch(s)
                if (owner < 0) owner = -owner - 2
                val c = Cursor(data, size)
                path[owner].seekTo(c, (s - base[owner]).toInt())
                rowBit[y] = c.bit
                for (comp in 0 until comps) firstDiff[y * comps + comp] = c.diff(tables[comp])
            }
            val mask = (1 shl precision) - 1
            val first = IntArray(frame.height * comps)
            for (y in 0 until frame.height) for (comp in 0 until comps) {
                val pred = if (y == 0) 1 shl (precision - pointTransform - 1) else first[(y - 1) * comps + comp]
                first[y * comps + comp] = (pred + firstDiff[y * comps + comp]) and mask
            }

            // Pass 2b: rows in blocks that keep each output cell's two rows together.
            val starts = buildList {
                if (pairAlign > 0) add(0)
                var r = pairAlign
                while (r < frame.height) { add(r); r += ROW_BLOCK }
            }
            starts.parallelStream().forEach { from ->
                val to = if (from == 0 && pairAlign > 0) pairAlign else minOf(from + ROW_BLOCK, frame.height)
                val row = IntArray(rowLength)
                val out = if (pointTransform == 0) row else IntArray(rowLength)
                val c = Cursor(data, size)
                for (y in from until to) {
                    c.seek(rowBit[y])
                    for (comp in 0 until comps) { c.skip(tables[comp]); row[comp] = first[y * comps + comp] }
                    var acc = c.acc; var count = c.count; var pos = c.pos
                    var i = comps; var phase = 0
                    while (i < rowLength) {
                        if (count < 32) {
                            while (count <= 56) { acc = (acc shl 8) or (data[pos++].toLong() and 0xFF); count += 8 }
                        }
                        val entry = lookups[phase][((acc ushr (count - LOOKUP_BITS)) and LOOKUP_MASK.toLong()).toInt()]
                        val consumed = entry and 0x3F
                        val diff: Int
                        if (consumed != 0 && entry and SLOW_EXTRA == 0) {
                            count -= consumed
                            diff = entry shr 8
                        } else if (consumed != 0) {
                            count -= consumed
                            val sz = entry shr 8
                            diff = if (sz == 16) 32768 else {
                                count -= sz
                                extend(((acc ushr count) and ((1L shl sz) - 1)).toInt(), sz)
                            }
                        } else {
                            c.acc = acc; c.count = count; c.pos = pos
                            diff = c.diff(tables[phase])
                            acc = c.acc; count = c.count; pos = c.pos
                        }
                        row[i] = (row[i - comps] + diff) and mask
                        i++
                        if (++phase == comps) phase = 0
                    }
                    if (pointTransform != 0) for (k in 0 until rowLength) out[k] = row[k] shl pointTransform
                    onRow(y, out)
                }
            }
            return true
        }

        companion object {
            const val RECORDS = 8192
            const val CHECKPOINT = 1024
            const val ROW_BLOCK = 16
        }
    }

    /** MSB-first bit reader over entropy-coded data, removing 0xFF00 byte stuffing. */
    private class BitReader(private val reader: ByteReader) {
        var acc = 0L
        var count = 0

        fun load(acc: Long, count: Int) { this.acc = acc; this.count = count }

        private fun fill() {
            while (count <= 56) {
                acc = (acc shl 8) or reader.nextEntropyByte().toLong()
                count += 8
            }
        }

        private fun take(n: Int): Int {
            if (count < n) fill()
            count -= n
            return ((acc ushr count) and ((1L shl n) - 1)).toInt()
        }

        fun decode(table: Table, lookup: IntArray): Int {
            if (count < 32) fill()
            val entry = lookup[((acc ushr (count - LOOKUP_BITS)) and LOOKUP_MASK.toLong()).toInt()]
            val consumed = entry and 0x3F
            if (consumed != 0 && entry and SLOW_EXTRA == 0) {
                count -= consumed
                return entry shr 8
            }
            val size = if (consumed != 0) {
                count -= consumed
                entry shr 8
            } else {
                slowSymbol(table)
            }
            return when (size) {
                0 -> 0
                16 -> 32768
                else -> extend(take(size), size)
            }
        }

        /** Canonical Huffman decode for codes longer than the lookup table. */
        private fun slowSymbol(table: Table): Int {
            var code = take(1)
            var len = 1
            while (len <= 16 && code > table.maxCode[len]) {
                code = (code shl 1) or take(1)
                len++
            }
            if (len > 16) return 0 // corrupt data: decode as zero rather than fail mid-image
            return table.values[table.valPtr[len] + code - table.minCode[len]]
        }
    }

    /** Reads the mapped file in chunks: plain array access is much faster than ByteBuffer.get on ART. */
    private class ByteReader(src: ByteBuffer, start: Int, private val end: Int) {
        private val buf = src.duplicate()
        val chunk = ByteArray(64 * 1024)
        private var chunkStart = start
        var chunkLength = 0
        var pos = 0
        private var atMarker = false

        init { load(start) }

        private fun load(at: Int) {
            chunkStart = at
            chunkLength = minOf(chunk.size, end - at).coerceAtLeast(0)
            buf.position(at)
            buf.get(chunk, 0, chunkLength)
            pos = 0
        }

        fun next(): Int {
            if (pos >= chunkLength) {
                if (chunkStart + chunkLength >= end) return 0
                load(chunkStart + chunkLength)
            }
            return chunk[pos++].toInt() and 0xFF
        }

        fun skip(n: Int) = repeat(n) { next() }

        fun offset() = chunkStart + pos

        /** Next data byte; a marker (end of scan or truncated file) yields zeros from then on. */
        fun nextEntropyByte(): Int {
            if (atMarker) return 0
            val b = next()
            if (b != 0xFF) return b
            val following = next()
            if (following == 0x00) return 0xFF
            atMarker = true
            return 0
        }
    }
}
