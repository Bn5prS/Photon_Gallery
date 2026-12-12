package com.inferno.gallery.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.filter
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.R
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.MediaUriUtils
import com.inferno.gallery.data.removeAlbumCustomCover
import com.inferno.gallery.data.removeAlbumCustomShape
import com.inferno.gallery.data.setAlbumCustomCover
import com.inferno.gallery.data.setAlbumCustomShape
import com.inferno.gallery.workers.MediaSyncWorker
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun GalleryViewModel.setAlbumCustomCover(bucketName: String, uriString: String) {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            val finalUriString = if (uri.scheme == "file") {
                uriString
            } else {
                val coversDir = File(getApplication<Application>().filesDir, "album_covers").apply { mkdirs() }
                val safeBucket = bucketName.filter { it.isLetterOrDigit() }.take(20)
                val targetFile = File(coversDir, "cover_${safeBucket}_${bucketName.hashCode()}.jpg")

                val copied = getApplication<Application>().contentResolver.openInputStream(uri)?.use { inputStream ->
                    targetFile.outputStream().use { outputStream ->
                        inputStream.copyTo(outputStream) > 0
                    }
                } ?: false

                if (copied && targetFile.exists() && targetFile.length() > 0) {
                    Uri.fromFile(targetFile).toString()
                } else {
                    uriString
                }
            }
            settingsRepository.setAlbumCustomCover(bucketName, finalUriString)
        } catch (e: Exception) {
            Log.e("GalleryViewModel", "Failed to save custom album cover for $bucketName", e)
            settingsRepository.setAlbumCustomCover(bucketName, uriString)
        }
    }
}

internal fun GalleryViewModel.removeAlbumCustomCover(bucketName: String) {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val coversDir = File(getApplication<Application>().filesDir, "album_covers")
            val safeBucket = bucketName.filter { it.isLetterOrDigit() }.take(20)
            val targetFile = File(coversDir, "cover_${safeBucket}_${bucketName.hashCode()}.jpg")
            if (targetFile.exists()) {
                targetFile.delete()
            }
        } catch (e: Exception) {
            Log.e("GalleryViewModel", "Error deleting album cover file", e)
        }
        settingsRepository.removeAlbumCustomCover(bucketName)
    }
}

internal fun GalleryViewModel.setAlbumCustomShape(bucketName: String, shapeId: String) {
    viewModelScope.launch {
        settingsRepository.setAlbumCustomShape(bucketName, shapeId)
    }
}

internal fun GalleryViewModel.removeAlbumCustomShape(bucketName: String) {
    viewModelScope.launch {
        settingsRepository.removeAlbumCustomShape(bucketName)
    }
}

internal fun GalleryViewModel.togglePinAlbum(bucketName: String, onResult: ((Boolean) -> Unit)? = null) {
    viewModelScope.launch(Dispatchers.IO) {
        val success = settingsRepository.togglePinnedFolder(bucketName)
        if (onResult != null) {
            withContext(Dispatchers.Main) {
                onResult(success)
            }
        }
    }
}

internal fun GalleryViewModel.renameAlbum(
    oldBucketName: String,
    newBucketName: String,
    onComplete: ((Boolean, String?) -> Unit)? = null
) {
    val trimmed = newBucketName.trim()
    if (trimmed.isEmpty()) {
        showToast(getApplication<Application>().getString(R.string.toast_album_name_empty))
        onComplete?.invoke(false, null)
        return
    }
    if (trimmed == oldBucketName) {
        onComplete?.invoke(true, trimmed)
        return
    }
    if (!BucketNames.isRenameableAlbum(oldBucketName)) {
        showToast(getApplication<Application>().getString(R.string.toast_album_cannot_rename))
        onComplete?.invoke(false, null)
        return
    }

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val entities = database.mediaDao().getMediaByBucket(oldBucketName)
            if (entities.isEmpty()) {
                withContext(Dispatchers.Main) {
                    showToast(getApplication<Application>().getString(R.string.toast_album_no_media, oldBucketName))
                    onComplete?.invoke(false, null)
                }
                return@launch
            }

            val movedPaths = mutableListOf<String>()
            val oldPaths = mutableListOf<String>()

            // Locate directory on disk
            val firstFile = entities.firstNotNullOfOrNull {
                val f = File(it.filePath)
                if (f.exists()) f else null
            }
            val oldDir = firstFile?.parentFile

            if (oldDir != null && oldDir.exists() && oldDir.isDirectory) {
                val targetDir = File(oldDir.parentFile, trimmed)
                val renamed = oldDir.renameTo(targetDir)
                if (!renamed) {
                    if (!targetDir.exists()) {
                        targetDir.mkdirs()
                    }
                    for (entity in entities) {
                        val src = File(entity.filePath)
                        if (src.exists()) {
                            val dst = File(targetDir, src.name)
                            if (src.renameTo(dst)) {
                                oldPaths.add(src.absolutePath)
                                movedPaths.add(dst.absolutePath)
                                database.mediaDao().updatePathAndBucket(
                                    id = entity.id,
                                    newPath = dst.absolutePath,
                                    newBucket = trimmed,
                                    newName = dst.name
                                )
                            }
                        }
                    }
                } else {
                    // Entire folder directory was atomically renamed
                    val oldDirPath = oldDir.absolutePath
                    val targetDirPath = targetDir.absolutePath
                    for (entity in entities) {
                        val oldPath = entity.filePath
                        val newPath = if (oldPath.startsWith(oldDirPath)) {
                            targetDirPath + oldPath.substring(oldDirPath.length)
                        } else {
                            File(targetDir, File(oldPath).name).absolutePath
                        }
                        oldPaths.add(oldPath)
                        movedPaths.add(newPath)
                        database.mediaDao().updatePathAndBucket(
                            id = entity.id,
                            newPath = newPath,
                            newBucket = trimmed,
                            newName = entity.name
                        )
                    }
                }
            } else {
                database.mediaDao().updateBucketName(oldBucketName, trimmed)
            }

            // Update MediaStore BUCKET_DISPLAY_NAME
            try {
                val resolver = getApplication<android.app.Application>().contentResolver
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.BUCKET_DISPLAY_NAME, trimmed)
                }
                for (entity in entities) {
                    if (entity.uriString.startsWith("content://")) {
                        try {
                            resolver.update(android.net.Uri.parse(entity.uriString), values, null, null)
                        } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("GalleryViewModel", "Error updating MediaStore for album rename: ${e.message}")
            }

            // Trigger MediaScanner for new and old paths
            if (movedPaths.isNotEmpty()) {
                android.media.MediaScannerConnection.scanFile(
                    getApplication(),
                    movedPaths.toTypedArray(),
                    null,
                    null
                )
            }
            if (oldPaths.isNotEmpty()) {
                android.media.MediaScannerConnection.scanFile(
                    getApplication(),
                    oldPaths.toTypedArray(),
                    null,
                    null
                )
            }

            // Update pinned folders preference
            settingsRepository.renamePinnedFolder(oldBucketName, trimmed)

            // Update custom album shape
            val shape = albumCustomShapes.value[oldBucketName]
            if (shape != null) {
                removeAlbumCustomShape(oldBucketName)
                setAlbumCustomShape(trimmed, shape)
            }

            // Update custom album cover
            val cover = albumCustomCovers.value[oldBucketName]
            if (cover != null) {
                removeAlbumCustomCover(oldBucketName)
                setAlbumCustomCover(trimmed, cover)
            }

            // If currently viewing this bucket, update current bucket
            if (_currentBucket.value == oldBucketName) {
                _currentBucket.value = trimmed
            }

            // Schedule background media sync
            val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>().build()
            WorkManager.getInstance(getApplication()).enqueueUniqueWork(
                "MediaSyncWorker",
                ExistingWorkPolicy.REPLACE,
                syncWorkRequest
            )

            withContext(Dispatchers.Main) {
                showToast(getApplication<Application>().getString(R.string.toast_album_renamed, trimmed))
                onComplete?.invoke(true, trimmed)
            }
        } catch (e: Exception) {
            android.util.Log.e("GalleryViewModel", "Error renaming album: ${e.message}", e)
            withContext(Dispatchers.Main) {
                showToast(
                    getApplication<Application>().getString(
                        R.string.toast_error_renaming_album,
                        e.message ?: getApplication<Application>().getString(R.string.err_unknown)
                    )
                )
                onComplete?.invoke(false, null)
            }
        }
    }
}

internal fun GalleryViewModel.deleteAlbum(
    bucketName: String,
    onComplete: ((Boolean) -> Unit)? = null
) {
    if (!BucketNames.isRenameableAlbum(bucketName)) {
        showToast(getApplication<Application>().getString(R.string.toast_album_cannot_delete))
        onComplete?.invoke(false)
        return
    }

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val context = getApplication<android.app.Application>()
            val resolver = context.contentResolver
            val entities = database.mediaDao().getMediaByBucket(bucketName)

            val candidateDirs = linkedSetOf<File>()
            val deletedUris = mutableListOf<String>()

            for (entity in entities) {
                val file = File(entity.filePath)
                file.parentFile?.let { candidateDirs.add(it) }

                var deletedOnDisk = false
                if (file.exists()) {
                    deletedOnDisk = runCatching { file.delete() }.getOrDefault(false)
                }
                val deletedInStore = runCatching {
                    resolver.delete(android.net.Uri.parse(entity.uriString), null, null) > 0
                }.getOrDefault(false)

                if (deletedOnDisk || deletedInStore || !file.exists()) {
                    deletedUris.add(entity.uriString)
                    MediaUriUtils.normalizeUriString(entity.uriString)
                        .takeIf { it != entity.uriString }
                        ?.let { deletedUris.add(it) }
                }
            }

            // Also check Pictures/<bucketName> in case it was an empty album folder
            val picturesDir = android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_PICTURES
            )
            val emptyAlbumDir = File(picturesDir, bucketName)
            if (emptyAlbumDir.exists() && emptyAlbumDir.isDirectory) {
                candidateDirs.add(emptyAlbumDir)
            }

            // Remove emptied directories (including any .nomedia file inside)
            for (dir in candidateDirs) {
                if (dir.exists() && dir.isDirectory) {
                    val children = dir.listFiles() ?: emptyArray()
                    if (children.isEmpty() || children.all { it.name == ".nomedia" }) {
                        children.forEach { runCatching { it.delete() } }
                        runCatching { dir.delete() }
                    }
                }
            }

            if (deletedUris.isNotEmpty()) {
                database.mediaDao().deleteByUrisChunked(deletedUris.distinct())
            }

            // Clean up album metadata & preferences
            if (albumCustomShapes.value.containsKey(bucketName)) {
                removeAlbumCustomShape(bucketName)
            }
            if (albumCustomCovers.value.containsKey(bucketName)) {
                removeAlbumCustomCover(bucketName)
            }
            if (userPinnedAlbums.value.any { it.bucketName == bucketName }) {
                settingsRepository.togglePinnedFolder(bucketName)
            }

            refreshEmptyAlbums()
            if (_currentBucket.value == bucketName) {
                _currentBucket.value = null
            }

            val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "MediaSyncWorker",
                ExistingWorkPolicy.REPLACE,
                syncWorkRequest
            )

            withContext(Dispatchers.Main) {
                showToast(getApplication<Application>().getString(R.string.toast_album_deleted, bucketName))
                onComplete?.invoke(true)
            }
        } catch (e: Exception) {
            android.util.Log.e("GalleryViewModel", "Error deleting album: ${e.message}", e)
            withContext(Dispatchers.Main) {
                showToast(
                    getApplication<Application>().getString(
                        R.string.toast_error_deleting_album,
                        e.message ?: getApplication<Application>().getString(R.string.err_unknown)
                    )
                )
                onComplete?.invoke(false)
            }
        }
    }
}

internal fun GalleryViewModel.createAlbum(albumName: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val picturesDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES)
            val newFolder = File(picturesDir, albumName)
            if (newFolder.exists()) {
                withContext(Dispatchers.Main) {
                    onError(getApplication<Application>().getString(R.string.err_album_exists))
                }
                return@launch
            }
            val success = newFolder.mkdirs()
            if (success) {
                android.media.MediaScannerConnection.scanFile(
                    getApplication(),
                    arrayOf(newFolder.absolutePath),
                    null
                ) { _, _ -> }

                settingsRepository.updateShowEmptyAlbums(true)
                refreshEmptyAlbums()

                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } else {
                withContext(Dispatchers.Main) {
                    onError(getApplication<Application>().getString(R.string.err_create_dir_perms))
                }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                onError(e.message ?: getApplication<Application>().getString(R.string.err_unknown))
            }
        }
    }
}
