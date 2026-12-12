package com.inferno.gallery.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.paging.filter
import androidx.paging.map
import java.io.File
import kotlinx.coroutines.flow.map

internal fun GalleryViewModel.refreshEmptyAlbums() {
    _emptyAlbumsRefreshTrigger.value = System.currentTimeMillis()
}

internal fun GalleryViewModel.scanEmptyAlbumDirectories(
    showHidden: Boolean,
    existingBucketNames: Set<String>
): List<File> {
    val results = mutableListOf<File>()
    val seenNames = existingBucketNames.map { it.lowercase() }.toMutableSet()

    val mediaRoots = listOfNotNull(
        android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES),
        android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DCIM),
        android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES)
    ).filter { it.exists() && it.isDirectory }

    val mediaExtensions = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "dng",
        "mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v"
    )

    fun hasMediaFiles(dir: File): Boolean {
        val files = dir.listFiles() ?: return false
        return files.any { f ->
            f.isFile && mediaExtensions.contains(f.extension.lowercase())
        }
    }

    val ignoredDirNames = setOf(
        "thumbnails", ".thumbnails", "cache", ".cache", "android", "lost.dir",
        "system volume information", ".gallery"
    )

    for (root in mediaRoots) {
        val subDirs = root.listFiles { file ->
            file.isDirectory &&
                (showHidden || (!file.name.startsWith(".") && !File(file, ".nomedia").exists())) &&
                !ignoredDirNames.contains(file.name.lowercase())
        } ?: continue

        for (subDir in subDirs) {
            val nameLower = subDir.name.lowercase()
            if (!seenNames.contains(nameLower)) {
                if (!hasMediaFiles(subDir)) {
                    results.add(subDir)
                    seenNames.add(nameLower)
                }
            }

            // Also scan 1 level deeper in Pictures and DCIM
            val nestedDirs = subDir.listFiles { file ->
                file.isDirectory &&
                    (showHidden || (!file.name.startsWith(".") && !File(file, ".nomedia").exists())) &&
                    !ignoredDirNames.contains(file.name.lowercase())
            } ?: continue

            for (nested in nestedDirs) {
                val nestedLower = nested.name.lowercase()
                if (!seenNames.contains(nestedLower)) {
                    if (!hasMediaFiles(nested)) {
                        results.add(nested)
                        seenNames.add(nestedLower)
                    }
                }
            }
        }
    }

    return results
}
