package com.inferno.gallery.data.decoder

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** Byte range and pixel size of a JPEG preview embedded in a DNG. */
internal data class DngPreview(val offset: Long, val length: Int, val width: Int, val height: Int) {
    val longestSide: Int get() = maxOf(width, height)
}

/**
 * Locates JPEG previews by walking the DNG's TIFF directories (IFD0, its siblings and SubIFDs).
 * Only directory entries are read, never sensor data. ExifInterface.getThumbnailBytes() is not
 * enough here: it only exposes the small IFD thumbnail, not the full-size SubIFD preview.
 */
internal object DngPreviewReader {

    /** Previews below this are grid thumbnails, too soft to stand in for the photo itself. */
    private const val MIN_VIEWER_PREVIEW_SIDE = 1024

    private const val MAX_DIRECTORIES = 32
    private const val MAX_PREVIEW_BYTES = 64L * 1024 * 1024

    private const val TAG_WIDTH = 0x0100
    private const val TAG_HEIGHT = 0x0101
    private const val TAG_COMPRESSION = 0x0103
    private const val TAG_PHOTOMETRIC = 0x0106
    private const val TAG_STRIP_OFFSETS = 0x0111
    private const val TAG_STRIP_BYTE_COUNTS = 0x0117
    private const val TAG_SUB_IFDS = 0x014A
    private const val TAG_JPEG_OFFSET = 0x0201
    private const val TAG_JPEG_LENGTH = 0x0202

    private const val TYPE_SHORT = 3
    private const val TYPE_LONG = 4
    private const val TYPE_IFD = 13

    private const val PHOTOMETRIC_YCBCR = 6L

    /** Returns every usable preview, or an empty list when the container is not a readable DNG. */
    fun findPreviews(channel: FileChannel): List<DngPreview> = try {
        parse(channel)
    } catch (_: IOException) {
        emptyList()
    }

    /** Smallest preview that still covers [targetDim], otherwise the largest one available. */
    fun selectPreview(previews: List<DngPreview>, targetDim: Int?): DngPreview? {
        val largest = previews.maxByOrNull { it.longestSide }
        if (targetDim == null || targetDim <= 0) return largest
        return previews.filter { it.longestSide >= targetDim }.minByOrNull { it.longestSide } ?: largest
    }

    /** Whether [preview] can replace the photo at [targetDim] (null means full size). */
    fun isDetailedEnough(preview: DngPreview?, targetDim: Int?): Boolean =
        preview != null &&
            preview.longestSide >= minOf(targetDim ?: MIN_VIEWER_PREVIEW_SIDE, MIN_VIEWER_PREVIEW_SIDE)

    fun readBytes(channel: FileChannel, preview: DngPreview): ByteArray =
        read(channel, preview.offset, preview.length, ByteOrder.BIG_ENDIAN).array()

    private fun parse(channel: FileChannel): List<DngPreview> {
        val mark = read(channel, 0, 2, ByteOrder.BIG_ENDIAN).short.toInt()
        val order = when (mark) {
            0x4949 -> ByteOrder.LITTLE_ENDIAN
            0x4D4D -> ByteOrder.BIG_ENDIAN
            else -> return emptyList()
        }
        val header = read(channel, 2, 6, order)
        if (header.short.toInt() != 42) return emptyList()

        val pending = ArrayDeque(listOf(header.int.toUnsigned()))
        val visited = HashSet<Long>()
        val previews = ArrayList<DngPreview>()
        while (pending.isNotEmpty() && visited.size < MAX_DIRECTORIES) {
            val offset = pending.removeFirst()
            if (offset == 0L || !visited.add(offset)) continue
            try {
                readDirectory(channel, offset, order, pending)?.let(previews::add)
            } catch (_: IOException) {
                // One damaged directory must not hide previews found in the others.
            }
        }
        return previews
    }

    private fun readDirectory(
        channel: FileChannel,
        offset: Long,
        order: ByteOrder,
        pending: ArrayDeque<Long>
    ): DngPreview? {
        val count = read(channel, offset, 2, order).short.toInt() and 0xFFFF
        val entries = read(channel, offset + 2, count * 12, order)
        val tags = HashMap<Int, List<Long>>()
        repeat(count) { index ->
            val base = index * 12
            val tag = entries.getShort(base).toInt() and 0xFFFF
            val type = entries.getShort(base + 2).toInt() and 0xFFFF
            val valueCount = entries.getInt(base + 4).toUnsigned()
            val size = when (type) {
                TYPE_SHORT -> 2
                TYPE_LONG, TYPE_IFD -> 4
                else -> return@repeat
            }
            // Previews are single-strip; longer arrays are sensor tiles we never read.
            if (valueCount !in 1L..MAX_DIRECTORIES.toLong()) return@repeat
            val bytes = valueCount.toInt() * size
            val values = if (bytes <= 4) {
                entries.duplicate().order(order).apply { position(base + 8) }
            } else {
                try {
                    read(channel, entries.getInt(base + 8).toUnsigned(), bytes, order)
                } catch (_: IOException) {
                    return@repeat
                }
            }
            tags[tag] = List(valueCount.toInt()) {
                if (size == 2) (values.short.toInt() and 0xFFFF).toLong() else values.int.toUnsigned()
            }
        }

        tags[TAG_SUB_IFDS]?.let(pending::addAll)
        try {
            pending.add(read(channel, offset + 2 + count * 12L, 4, order).int.toUnsigned())
        } catch (_: IOException) {
            // A truncated chain just has no next directory.
        }

        val stripIsJpeg = when (tags[TAG_COMPRESSION]?.first()) {
            6L -> true
            // Compression 7 is also used for lossless sensor data, which is CFA or LinearRaw.
            7L -> tags[TAG_PHOTOMETRIC]?.first() == PHOTOMETRIC_YCBCR
            else -> false
        }
        val start = tags[TAG_JPEG_OFFSET]?.singleOrNull()
            ?: tags[TAG_STRIP_OFFSETS]?.singleOrNull()?.takeIf { stripIsJpeg }
            ?: return null
        val length = (tags[TAG_JPEG_LENGTH] ?: tags[TAG_STRIP_BYTE_COUNTS])?.singleOrNull() ?: return null
        if (length !in 4L..MAX_PREVIEW_BYTES || start + length > channel.size()) return null
        if (read(channel, start, 2, ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF != 0xFFD8) return null

        val width = tags[TAG_WIDTH]?.first() ?: return null
        val height = tags[TAG_HEIGHT]?.first() ?: return null
        if (width !in 1L..65_535L || height !in 1L..65_535L) return null
        return DngPreview(start, length.toInt(), width.toInt(), height.toInt())
    }

    private fun read(channel: FileChannel, offset: Long, length: Int, order: ByteOrder): ByteBuffer {
        // Checked before allocating so a corrupt length cannot request a huge buffer.
        if (offset < 0 || offset + length > channel.size()) throw IOException("Range outside DNG")
        val buffer = ByteBuffer.allocate(length).order(order)
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, offset + buffer.position()) < 0) throw IOException("Truncated DNG")
        }
        buffer.flip()
        return buffer
    }

    private fun Int.toUnsigned(): Long = toLong() and 0xFFFFFFFFL
}
