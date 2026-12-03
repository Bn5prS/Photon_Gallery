package com.inferno.gallery.ui

import android.net.FakeUri
import com.inferno.gallery.data.db.PlaceClusterQueryBuilder
import com.inferno.gallery.picker.PickerMediaItem
import com.inferno.gallery.picker.filterPickerMediaItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PickerAndCoverFilterTest {

    @Test
    fun filterPickerMediaItems_excludesTrashExcludedFoldersAndVaultByUriOrPath() {
        val items = listOf(
            PickerMediaItem(1L, FakeUri("content://media/external/images/media/1"), "keep.jpg", "Camera", false, null, "/sdcard/DCIM/Camera/keep.jpg"),
            PickerMediaItem(2L, FakeUri("content://media/external/images/media/2"), "trashed.jpg", "Trash", false, null, "/sdcard/DCIM/.trashed-2.jpg"),
            PickerMediaItem(3L, FakeUri("content://media/external/images/media/3"), "hidden.jpg", "SecretWork", false, null, "/sdcard/SecretWork/hidden.jpg"),
            PickerMediaItem(4L, FakeUri("content://media/external_primary/images/media/4"), "vault_uri.jpg", "Camera", false, null, "/sdcard/DCIM/Camera/vault_uri.jpg"),
            PickerMediaItem(5L, FakeUri("content://media/external/images/media/5"), "vault_path.jpg", "Downloads", false, null, "/sdcard/Download/vault_path.jpg"),
            PickerMediaItem(6L, FakeUri("content://media/external/video/media/6"), "clip.mp4", "Movies", true, 5000L, "/sdcard/Movies/clip.mp4")
        )

        val allFiltered = filterPickerMediaItems(
            items = items,
            mimeType = "*/*",
            filterIndex = 0,
            excludedFolders = setOf("SecretWork"),
            vaultOriginalUris = setOf("content://media/external/images/media/4"),
            vaultOriginalPaths = setOf("/sdcard/Download/vault_path.jpg")
        )
        assertEquals(listOf(1L, 6L), allFiltered.map { it.id })

        val imagesOnly = filterPickerMediaItems(
            items = items,
            mimeType = "image/*",
            filterIndex = 0,
            excludedFolders = setOf("SecretWork"),
            vaultOriginalUris = setOf("content://media/external/images/media/4"),
            vaultOriginalPaths = setOf("/sdcard/Download/vault_path.jpg")
        )
        assertEquals(listOf(1L), imagesOnly.map { it.id })
    }

    @Test
    fun buildAlbumCoverPickerQuery_excludesVaultAndExcludedFoldersAndBindsSpecialNames() {
        val allQuery = buildAlbumCoverPickerQuery("All", setOf("PrivateA", "PrivateB"))
        assertTrue(allQuery.sql.contains("bucketName != 'Trash'"))
        assertTrue(allQuery.sql.contains("uriString NOT IN (SELECT originalUri FROM vault_media)"))
        assertTrue(allQuery.sql.contains("filePath NOT IN (SELECT originalPath FROM vault_media)"))
        assertTrue(allQuery.sql.contains("bucketName NOT IN (?,?)"))
        assertEquals(2, allQuery.argCount)

        val customQuery = buildAlbumCoverPickerQuery("O'Connor's Trip", setOf("O'Connor's Trip", "Other"))
        assertTrue(customQuery.sql.contains("bucketName = ?"))
        assertFalse("Must bind bucketName instead of string interpolation", customQuery.sql.contains("Connor"))
        assertFalse("Specific album picker should not be excluded by excludedFolders", customQuery.sql.contains("NOT IN (?,"))
        assertEquals(1, customQuery.argCount)
    }

    @Test
    fun buildPlaceClustersQuery_filtersExcludedFoldersInChunks() {
        val excluded = (1..450).map { "Excluded_$it" }.toSet()
        val query = PlaceClusterQueryBuilder.buildPlaceClustersQuery(excluded)
        assertTrue(query.sql.contains("cm2.bucketName != 'Trash'"))
        assertTrue(query.sql.contains("originalUri"))
        assertTrue(query.sql.contains("originalPath"))
        val notInCount = Regex("""cm2\.bucketName NOT IN \(""").findAll(query.sql).count()
        assertEquals(2, notInCount)
        assertEquals(450, query.argCount)
    }
}
