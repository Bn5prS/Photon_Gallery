package com.inferno.gallery.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScopedStorageFoldersTest {

    @Test
    fun `isValidFolderName rejects blank, dot segments, and path separators`() {
        assertTrue(ScopedStorageFolders.isValidFolderName("Vacations"))
        assertTrue(ScopedStorageFolders.isValidFolderName("  2026 Trips  "))
        assertFalse(ScopedStorageFolders.isValidFolderName("   "))
        assertFalse(ScopedStorageFolders.isValidFolderName("."))
        assertFalse(ScopedStorageFolders.isValidFolderName(".."))
        assertFalse(ScopedStorageFolders.isValidFolderName("a/b"))
        assertFalse(ScopedStorageFolders.isValidFolderName("a\\b"))
    }

    @Test
    fun `resolveRenamedAlbumRelativePath preserves scoped root when present`() {
        assertEquals(
            "DCIM/RenamedAlbum/",
            ScopedStorageFolders.resolveRenamedAlbumRelativePath(
                "/storage/emulated/0/DCIM/OldAlbum/IMG_001.jpg",
                "RenamedAlbum"
            )
        )
        assertEquals(
            "Pictures/Trips/Tokyo/",
            ScopedStorageFolders.resolveRenamedAlbumRelativePath(
                "/storage/emulated/0/Pictures/Trips/Kyoto/IMG_002.jpg",
                "Tokyo"
            )
        )
        assertEquals(
            "Pictures/NewName/",
            ScopedStorageFolders.resolveRenamedAlbumRelativePath(
                "/storage/emulated/0/Download/IMG_003.jpg",
                "NewName"
            )
        )
        assertEquals(
            "Pictures/Fallback/",
            ScopedStorageFolders.resolveRenamedAlbumRelativePath(null, "Fallback")
        )
    }

    @Test
    fun `resolveExistingBucketRelativePath keeps real scoped directory when known`() {
        assertEquals(
            "DCIM/Screenshots/",
            ScopedStorageFolders.resolveExistingBucketRelativePath(
                "/storage/emulated/0/DCIM/Screenshots/Screenshot_1.png",
                "Screenshots"
            )
        )
        assertEquals(
            "Pictures/CustomAlbum/",
            ScopedStorageFolders.resolveExistingBucketRelativePath(null, "CustomAlbum")
        )
    }

    @Test
    fun `parsePrimaryMediaRelativePath distinguishes MediaStore roots from SAF-only folders`() {
        assertEquals(
            "Pictures/Vacations/",
            ScopedStorageFolders.parsePrimaryMediaRelativePath("primary:Pictures/Vacations", hasImages = true)
        )
        assertEquals(
            "DCIM/Camera/",
            ScopedStorageFolders.parsePrimaryMediaRelativePath("primary:DCIM/Camera", hasImages = true)
        )
        assertNull(
            ScopedStorageFolders.parsePrimaryMediaRelativePath("primary:Movies/Clips", hasImages = true)
        )
        assertEquals(
            "Movies/Clips/",
            ScopedStorageFolders.parsePrimaryMediaRelativePath("primary:Movies/Clips", hasImages = false)
        )
        assertNull(
            ScopedStorageFolders.parsePrimaryMediaRelativePath("primary:Documents/Receipts", hasImages = true)
        )
        assertNull(
            ScopedStorageFolders.parsePrimaryMediaRelativePath("primary:Download", hasImages = false)
        )
        assertNull(
            ScopedStorageFolders.parsePrimaryMediaRelativePath("primary:", hasImages = true)
        )
        assertNull(
            ScopedStorageFolders.parsePrimaryMediaRelativePath("1A2B-3C4D:Pictures/Trips", hasImages = true)
        )
        assertNull(ScopedStorageFolders.parsePrimaryMediaRelativePath(null, hasImages = true))
    }

    @Test
    fun `displayLabelForTreeDocumentId extracts folder name cleanly`() {
        assertEquals("Receipts", ScopedStorageFolders.displayLabelForTreeDocumentId("primary:Documents/Receipts"))
        assertEquals("Download", ScopedStorageFolders.displayLabelForTreeDocumentId("primary:Download/"))
        assertEquals("folder", ScopedStorageFolders.displayLabelForTreeDocumentId("primary:"))
        assertEquals("folder", ScopedStorageFolders.displayLabelForTreeDocumentId(null))
    }
}
