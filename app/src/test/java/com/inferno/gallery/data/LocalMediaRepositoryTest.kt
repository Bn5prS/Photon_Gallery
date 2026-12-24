package com.inferno.gallery.data

import android.provider.MediaStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMediaRepositoryTest {

    @Test
    fun `explicit mediaType image and video are respected`() {
        assertEquals(
            false,
            LocalMediaRepository.classifyTrashedMedia(
                MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE,
                null,
                "IMG_001.jpg",
                "/storage/emulated/0/DCIM/Camera/.trashed-123-IMG_001.jpg"
            )
        )
        assertEquals(
            true,
            LocalMediaRepository.classifyTrashedMedia(
                MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO,
                null,
                "VID_001.mp4",
                "/storage/emulated/0/DCIM/Camera/.trashed-123-VID_001.mp4"
            )
        )
    }

    @Test
    fun `trashed video with reset mediaType 0 is still classified as video`() {
        assertEquals(
            true,
            LocalMediaRepository.classifyTrashedMedia(
                MediaStore.Files.FileColumns.MEDIA_TYPE_NONE,
                "video/mp4",
                ".trashed-1731690000-VID_001.mp4",
                "/storage/emulated/0/DCIM/Camera/.trashed-1731690000-VID_001.mp4"
            )
        )
        assertEquals(
            true,
            LocalMediaRepository.classifyTrashedMedia(
                MediaStore.Files.FileColumns.MEDIA_TYPE_NONE,
                null,
                ".trashed-1731690000-clip.mkv",
                ""
            )
        )
    }

    @Test
    fun `trashed image with reset mediaType 0 is classified as image`() {
        assertEquals(
            false,
            LocalMediaRepository.classifyTrashedMedia(
                MediaStore.Files.FileColumns.MEDIA_TYPE_NONE,
                null,
                ".trashed-1731690000-photo.heic",
                ""
            )
        )
    }

    @Test
    fun `trashed non-media files are excluded`() {
        assertNull(
            LocalMediaRepository.classifyTrashedMedia(
                MediaStore.Files.FileColumns.MEDIA_TYPE_NONE,
                "application/pdf",
                ".trashed-1731690000-invoice.pdf",
                "/storage/emulated/0/Download/.trashed-1731690000-invoice.pdf"
            )
        )
        assertNull(
            LocalMediaRepository.classifyTrashedMedia(
                MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO,
                "audio/mpeg",
                ".trashed-1731690000-song.mp3",
                ""
            )
        )
        assertNull(
            LocalMediaRepository.classifyTrashedMedia(
                MediaStore.Files.FileColumns.MEDIA_TYPE_NONE,
                null,
                "app-release.apk",
                "/storage/emulated/0/Download/app-release.apk"
            )
        )
    }

    @Test
    fun `decideTrashedEntry rejects pending, hidden-dir, and zero-byte ghosts`() {
        // 1. IS_PENDING = 1 is never admitted
        assertNull(
            LocalMediaRepository.decideTrashedEntry(
                mediaType = MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE,
                mimeType = "image/jpeg",
                name = ".trashed-1-IMG.jpg",
                path = "/storage/emulated/0/DCIM/Camera/.trashed-1-IMG.jpg",
                isPending = 1,
                size = 2048L,
                showHiddenAlbums = false,
                isDirHidden = { false }
            )
        )

        // 2. Trashed file inside a .nomedia/hidden folder is excluded when showHiddenAlbums=false
        assertNull(
            LocalMediaRepository.decideTrashedEntry(
                mediaType = MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE,
                mimeType = "image/jpeg",
                name = ".trashed-1-status.jpg",
                path = "/storage/emulated/0/WhatsApp/Media/.Statuses/.trashed-1-status.jpg",
                isPending = 0,
                size = 2048L,
                showHiddenAlbums = false,
                isDirHidden = { true }
            )
        )

        // 3. 0-byte row is rejected
        assertNull(
            LocalMediaRepository.decideTrashedEntry(
                mediaType = MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE,
                mimeType = "image/jpeg",
                name = ".trashed-1-empty.jpg",
                path = "",
                isPending = 0,
                size = 0L,
                showHiddenAlbums = false,
                isDirHidden = { false }
            )
        )
    }

    @Test
    fun `decideTrashedEntry maps OEM type-0 and standard trashed rows to canonical IMAGE or VIDEO URIs`() {
        val oemImage = LocalMediaRepository.decideTrashedEntry(
            mediaType = MediaStore.Files.FileColumns.MEDIA_TYPE_NONE,
            mimeType = "image/jpeg",
            name = ".trashed-1-IMG.jpg",
            path = "/storage/emulated/0/DCIM/Camera/.trashed-1-IMG.jpg",
            isPending = 0,
            size = 4096L,
            showHiddenAlbums = false,
            isDirHidden = { false }
        )
        assertEquals(
            LocalMediaRepository.TrashedDecision(isVideo = false, uriKind = LocalMediaRepository.TrashedUriKind.IMAGE),
            oemImage
        )

        val standardVideo = LocalMediaRepository.decideTrashedEntry(
            mediaType = MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO,
            mimeType = "video/mp4",
            name = ".trashed-1-VID.mp4",
            path = "",
            isPending = 0,
            size = 8192L,
            showHiddenAlbums = false,
            isDirHidden = { false }
        )
        assertEquals(
            LocalMediaRepository.TrashedDecision(isVideo = true, uriKind = LocalMediaRepository.TrashedUriKind.VIDEO),
            standardVideo
        )
    }

    @Test
    fun `stripTrashedPrefix recovers original filename`() {
        assertEquals("IMG_20260101.jpg", MediaUriUtils.stripTrashedPrefix(".trashed-1767225600-IMG_20260101.jpg"))
        assertNull(MediaUriUtils.stripTrashedPrefix("IMG_20260101.jpg"))
    }

    @Test
    fun `NoMediaUtils allows system trash storage root while keeping dot subfolders hidden`() {
        assertFalse(
            NoMediaUtils.isDirectoryHiddenByNoMedia(File("/storage/emulated/0/.trash-storage/Download"))
        )
        assertTrue(
            NoMediaUtils.isDirectoryHiddenByNoMedia(File("/storage/emulated/0/.trash-storage/.Secret"))
        )
    }

    @Test
    fun `buildMediaSyncSelection includes trashed rows for all-media sync`() {
        val allSelection = LocalMediaRepository.buildMediaSyncSelection(null)
        org.junit.Assert.assertTrue(allSelection != null && allSelection.contains(MediaStore.MediaColumns.IS_TRASHED))
        assertNull(LocalMediaRepository.buildMediaSyncSelection("Trash"))
        val folderSelection = LocalMediaRepository.buildMediaSyncSelection("Camera")
        org.junit.Assert.assertTrue(folderSelection != null && !folderSelection.contains(MediaStore.MediaColumns.IS_TRASHED))
    }

    @Test
    fun `trashed rw2 pef srw raw photos with reset mediaType 0 are classified as images`() {
        for (ext in listOf("rw2", "pef", "srw")) {
            assertEquals(
                false,
                LocalMediaRepository.classifyTrashedMedia(
                    MediaStore.Files.FileColumns.MEDIA_TYPE_NONE,
                    null,
                    ".trashed-1731690000-raw.$ext",
                    ""
                )
            )
        }
    }
}
