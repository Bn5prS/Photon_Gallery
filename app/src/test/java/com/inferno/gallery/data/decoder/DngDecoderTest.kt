package com.inferno.gallery.data.decoder

import android.content.ContextWrapper
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.size.Size
import java.io.File
import java.io.RandomAccessFile
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DngDecoderTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context = ContextWrapper(null)
    private val imageLoader = Proxy.newProxyInstance(
        ImageLoader::class.java.classLoader,
        arrayOf(ImageLoader::class.java)
    ) { _, _, _ -> null } as ImageLoader

    private fun createDecoder(fileName: String, mimeType: String?) = DngDecoder.Factory(context).create(
        SourceFetchResult(
            ImageSource(File(folder.root, fileName).toOkioPath(), FileSystem.SYSTEM),
            mimeType,
            DataSource.DISK
        ),
        Options(context, size = Size(2560, 2560)),
        imageLoader
    )

    // ── Factory matching ──

    @Test
    fun factory_matchesDngExtensionOrMimeType() {
        assertNotNull(createDecoder("PXL_20261213.RAW-02.ORIGINAL.dng", null))
        assertNotNull(createDecoder("IMG_0001.DNG", "application/octet-stream"))
        assertNotNull(createDecoder("no_extension", "image/x-adobe-dng"))
        assertNotNull(createDecoder("no_extension", "IMAGE/DNG"))
    }

    @Test
    fun factory_ignoresOtherFormats() {
        assertNull(createDecoder("PXL_20261213.jpg", "image/jpeg"))
        assertNull(createDecoder("DSC_9001.NEF", "image/x-nikon-nef"))
        assertNull(createDecoder("holiday.dng.jpg", null))
        assertNull(createDecoder("no_extension", null))
    }

    // ── Sample size ──

    @Test
    fun computeSampleSize_staysAtOrAboveTarget() {
        assertEquals(1, RawImageHelper.computeSampleSize(4080, 3072, 2560))
        assertEquals(2, RawImageHelper.computeSampleSize(4080, 3072, 2040))
        assertEquals(8, RawImageHelper.computeSampleSize(4080, 3072, 320))
        assertEquals(8, RawImageHelper.computeSampleSize(3072, 4080, 320))
        assertEquals(1, RawImageHelper.computeSampleSize(200, 100, 320))
    }

    @Test
    fun developDim_letsViewerUseHalfSizeButKeepsOriginalRequestsFull() {
        assertEquals(2, RawImageHelper.computeSampleSize(4080, 3072, RawImageHelper.developDim(2560)))
        assertEquals(1, RawImageHelper.computeSampleSize(4080, 3072, RawImageHelper.developDim(3840)))
        assertEquals(1, RawImageHelper.computeSampleSize(4080, 3072, RawImageHelper.developDim(null)))
    }

    @Test
    fun computeSampleSize_neverExceeds4096() {
        assertEquals(1, RawImageHelper.computeSampleSize(4096, 3072, null))
        assertEquals(2, RawImageHelper.computeSampleSize(4097, 3072, null))
        assertEquals(2, RawImageHelper.computeSampleSize(8160, 6144, 8000))
        assertEquals(4, RawImageHelper.computeSampleSize(16320, 12288, 0))
    }

    // ── Preview lookup ──

    @Test
    fun findPreviews_readsFullSizeSubIfdPreviewAndSkipsSensorData() {
        for (order in listOf(ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN)) {
            val file = write(dng(order))
            RandomAccessFile(file, "r").use { raf ->
                val previews = DngPreviewReader.findPreviews(raf.channel)
                assertEquals(listOf(256 to 192, 4080 to 3072), previews.map { it.width to it.height })
                assertArrayEquals(JPEG, DngPreviewReader.readBytes(raf.channel, previews.last()))
            }
        }
    }

    @Test
    fun findPreviews_returnsEmptyForDamagedFiles() {
        val valid = dng(ByteOrder.LITTLE_ENDIAN)
        val selfReferencing = ByteBuffer.allocate(14).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(0x4949).putShort(42).putInt(8).putShort(0).putInt(8).array()
        val outOfRangeDirectory = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(0x4949).putShort(42).putInt(-1).array()
        for (bytes in listOf(ByteArray(0), JPEG, valid.copyOf(20), selfReferencing, outOfRangeDirectory)) {
            RandomAccessFile(write(bytes), "r").use {
                assertTrue(DngPreviewReader.findPreviews(it.channel).isEmpty())
            }
        }
        // Every possible truncation must end in a result, never an exception.
        for (length in valid.indices) {
            RandomAccessFile(write(valid.copyOf(length)), "r").use { DngPreviewReader.findPreviews(it.channel) }
        }
    }

    @Test
    fun selectPreview_picksSmallestThatCoversTheRequest() {
        val small = DngPreview(0, 10, 256, 192)
        val medium = DngPreview(0, 10, 1280, 960)
        val full = DngPreview(0, 10, 4080, 3072)
        val all = listOf(full, small, medium)
        assertEquals(medium, DngPreviewReader.selectPreview(all, 320))
        assertEquals(full, DngPreviewReader.selectPreview(all, 2560))
        assertEquals(full, DngPreviewReader.selectPreview(all, 8000))
        assertEquals(full, DngPreviewReader.selectPreview(all, null))
        assertNull(DngPreviewReader.selectPreview(emptyList(), 320))
    }

    @Test
    fun isDetailedEnough_rejectsThumbnailsForViewerAndZoom() {
        val small = DngPreview(0, 10, 256, 192)
        assertTrue(DngPreviewReader.isDetailedEnough(small, 256))
        assertFalse(DngPreviewReader.isDetailedEnough(small, 2560))
        assertFalse(DngPreviewReader.isDetailedEnough(small, null))
        assertTrue(DngPreviewReader.isDetailedEnough(DngPreview(0, 10, 1280, 960), 2560))
        assertFalse(DngPreviewReader.isDetailedEnough(null, 320))
    }

    // ── Fallback ──

    @Test
    fun firstSuccessful_movesPastFailuresAndOutOfMemory() {
        val result = RawImageHelper.firstSuccessful<String>(
            { null },
            { throw OutOfMemoryError("too large") },
            { throw IllegalArgumentException("bad options") },
            { "fallback" },
            { error("must not run") }
        )
        assertEquals("fallback", result)
        assertNull(RawImageHelper.firstSuccessful<String>({ throw OutOfMemoryError() }))
    }

    private fun write(bytes: ByteArray): File = File(folder.root, "sample.dng").apply { writeBytes(bytes) }

    /** IFD0 thumbnail + SubIFDs: full-size lossless-JPEG sensor data and a full-size JPEG preview. */
    private fun dng(order: ByteOrder): ByteArray {
        val directorySize = 2 + 7 * 12 + 4
        val subIfdList = 8 + 3 * directorySize
        val jpeg = subIfdList + 8
        val buffer = ByteBuffer.allocate(jpeg + JPEG.size).order(order)
        buffer.putShort(if (order == ByteOrder.LITTLE_ENDIAN) 0x4949 else 0x4D4D).putShort(42).putInt(8)

        fun directory(width: Int, height: Int, photometric: Int, subIfds: Boolean) {
            fun short(tag: Int, value: Int) {
                buffer.putShort(tag.toShort()).putShort(3).putInt(1).putShort(value.toShort()).putShort(0)
            }
            fun long(tag: Int, value: Int, count: Int = 1) {
                buffer.putShort(tag.toShort()).putShort(4).putInt(count).putInt(value)
            }
            buffer.putShort(7)
            long(0x0100, width)
            long(0x0101, height)
            short(0x0103, 7)
            short(0x0106, photometric)
            long(0x0111, jpeg)
            long(0x0117, JPEG.size)
            if (subIfds) long(0x014A, subIfdList, count = 2) else short(0x0115, 3)
            buffer.putInt(0)
        }
        directory(256, 192, photometric = 6, subIfds = true)
        directory(4080, 3072, photometric = 32803, subIfds = false)
        directory(4080, 3072, photometric = 6, subIfds = false)
        buffer.putInt(8 + directorySize).putInt(8 + 2 * directorySize)
        buffer.put(JPEG)
        return buffer.array()
    }

    private companion object {
        val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4, 0xFF.toByte(), 0xD9.toByte())
    }
}
