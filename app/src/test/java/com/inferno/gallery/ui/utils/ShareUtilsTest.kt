package com.inferno.gallery.ui.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class ShareUtilsTest {

    @Test
    fun normalizeMimeTypeLowercasesAndStripsParameters() {
        assertEquals("image/jpeg", ShareUtils.normalizeMimeType("IMAGE/JPEG"))
        assertEquals("image/png", ShareUtils.normalizeMimeType(" image/PNG; charset=utf-8 "))
        assertEquals("video/mp4", ShareUtils.normalizeMimeType("video/mp4"))
        assertEquals("image/*", ShareUtils.normalizeMimeType(null))
        assertEquals("image/*", ShareUtils.normalizeMimeType("invalid"))
        assertEquals("image/*", ShareUtils.normalizeMimeType("/jpeg"))
        assertEquals("image/*", ShareUtils.normalizeMimeType("image/"))
    }

    @Test
    fun computeSharedMimeTypeHandlesSingleHomogeneousAndMixedMedia() {
        assertEquals("image/jpeg", ShareUtils.computeSharedMimeType(listOf("IMAGE/JPEG")))
        assertEquals(
            "image/jpeg",
            ShareUtils.computeSharedMimeType(listOf("image/jpeg", "IMAGE/JPEG"))
        )
        assertEquals(
            "image/*",
            ShareUtils.computeSharedMimeType(listOf("image/jpeg", "image/png"))
        )
        assertEquals(
            "video/*",
            ShareUtils.computeSharedMimeType(listOf("video/mp4", "video/webm"))
        )
        assertEquals(
            "*/*",
            ShareUtils.computeSharedMimeType(listOf("image/jpeg", "video/mp4"))
        )
        assertEquals("image/*", ShareUtils.computeSharedMimeType(emptyList()))
    }

    @Test
    fun isOwnFileProviderUriOnlyMatchesAppFileProviderAuthority() {
        assertTrue(
            ShareUtils.isOwnFileProviderUri(
                uriAuthority = "com.inferno.gallery.fileprovider",
                packageName = "com.inferno.gallery"
            )
        )
        assertTrue(
            ShareUtils.isOwnFileProviderUri(
                uriAuthority = "com.inferno.gallery.debug.fileprovider",
                packageName = "com.inferno.gallery.debug"
            )
        )
        assertFalse(
            ShareUtils.isOwnFileProviderUri(
                uriAuthority = "media",
                packageName = "com.inferno.gallery"
            )
        )
        assertFalse(
            ShareUtils.isOwnFileProviderUri(
                uriAuthority = null,
                packageName = "com.inferno.gallery"
            )
        )
    }

    @Test
    fun stripTempFileToCleanFileRejectsFailuresAndDeletesPartialCleanOutput() {
        val tempDir = Files.createTempDirectory("share_utils_test").toFile()
        try {
            val rawFile = tempDir.resolve("raw.jpg").apply { writeBytes(byteArrayOf(10, 20, 30)) }
            val cleanFile = tempDir.resolve("clean.jpg")

            val failedResult = ShareUtils.stripTempFileToCleanFile(
                tempRawFile = rawFile,
                cleanFile = cleanFile,
                mimeType = "image/jpeg"
            ) { _, out, _ ->
                // Simulate a stripper that wrote partial bytes before returning false
                out.writeBytes(byteArrayOf(1))
                false
            }
            assertNull("Must return null when stripping fails rather than falling back to rawFile", failedResult)
            assertFalse("Partial cleanFile must be cleaned up on failure", cleanFile.exists())

            val zeroByteResult = ShareUtils.stripTempFileToCleanFile(
                tempRawFile = rawFile,
                cleanFile = cleanFile,
                mimeType = "image/jpeg"
            ) { _, out, _ ->
                out.writeBytes(ByteArray(0))
                true
            }
            assertNull("Must reject empty clean output", zeroByteResult)
            assertFalse("Zero-byte cleanFile must be cleaned up", cleanFile.exists())

            val throwingResult = ShareUtils.stripTempFileToCleanFile(
                tempRawFile = rawFile,
                cleanFile = cleanFile,
                mimeType = "image/jpeg"
            ) { _, _, _ ->
                throw IllegalStateException("corrupt header")
            }
            assertNull("Must reject exceptions during stripping", throwingResult)

            val successResult = ShareUtils.stripTempFileToCleanFile(
                tempRawFile = rawFile,
                cleanFile = cleanFile,
                mimeType = "image/jpeg"
            ) { _, out, _ ->
                out.writeBytes(byteArrayOf(42, 43))
                true
            }
            assertEquals(cleanFile, successResult)
            assertTrue(cleanFile.exists() && cleanFile.length() == 2L)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
