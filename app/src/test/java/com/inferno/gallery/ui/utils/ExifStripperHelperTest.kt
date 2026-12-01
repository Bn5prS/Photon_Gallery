package com.inferno.gallery.ui.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class ExifStripperHelperTest {
    @Test
    fun testGenerateCleanFilename() {
        assertEquals("photo_no_exif.jpg", ExifStripperHelper.generateCleanFilename("photo.jpg"))
        assertEquals("IMG_20261111_no_exif.png", ExifStripperHelper.generateCleanFilename("IMG_20261111.png"))
        assertEquals("image_no_exif.jpeg", ExifStripperHelper.generateCleanFilename("image.jpeg"))
        assertEquals("untitled_no_exif.jpg", ExifStripperHelper.generateCleanFilename("untitled"))
        assertEquals("my.cool.photo_no_exif.webp", ExifStripperHelper.generateCleanFilename("my.cool.photo.webp"))
    }

    @Test
    fun testIsValidStrippedOutput_rejectsFailedOrEmptyOutputs() {
        val tempDir = Files.createTempDirectory("exif_helper_test").toFile()
        try {
            val nonExistent = tempDir.resolve("missing.jpg")
            val emptyFile = tempDir.resolve("empty.jpg").apply { writeBytes(ByteArray(0)) }
            val validFile = tempDir.resolve("clean.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

            assertFalse(
                "Must reject when stripping reported failure even if clean file has bytes",
                ExifStripperHelper.isValidStrippedOutput(stripped = false, cleanFile = validFile)
            )
            assertFalse(
                "Must reject when clean file does not exist",
                ExifStripperHelper.isValidStrippedOutput(stripped = true, cleanFile = nonExistent)
            )
            assertFalse(
                "Must reject empty clean output file",
                ExifStripperHelper.isValidStrippedOutput(stripped = true, cleanFile = emptyFile)
            )
            assertTrue(
                "Must accept valid non-empty stripped file",
                ExifStripperHelper.isValidStrippedOutput(stripped = true, cleanFile = validFile)
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }
}

