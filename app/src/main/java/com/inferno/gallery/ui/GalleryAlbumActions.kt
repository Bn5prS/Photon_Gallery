package com.inferno.gallery.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.inferno.gallery.R
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.MediaUriUtils
import com.inferno.gallery.data.media.ScopedStorageFolders
import com.inferno.gallery.data.removeAlbumCustomCover
import com.inferno.gallery.data.removeAlbumCustomShape
import com.inferno.gallery.data.setAlbumCustomCover
import com.inferno.gallery.data.setAlbumCustomShape
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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
    val app = getApplication<Application>()
    if (trimmed.isEmpty()) {
        showToast(app.getString(R.string.toast_album_name_empty))
        onComplete?.invoke(false, null)
        return
    }
    if (trimmed == oldBucketName) {
        onComplete?.invoke(true, trimmed)
        return
    }
    if (!BucketNames.isRenameableAlbum(oldBucketName)) {
        showToast(app.getString(R.string.toast_album_cannot_rename))
        onComplete?.invoke(false, null)
        return
    }

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val entities = database.mediaDao().getMediaByBucket(oldBucketName)
            if (entities.isEmpty()) {
                if (renameEmptyAlbum(app, oldBucketName, trimmed)) {
                    migrateAlbumMetadataOnRename(oldBucketName, trimmed)
                    refreshEmptyAlbums()
                    withContext(Dispatchers.Main) {
                        showToast(app.getString(R.string.toast_album_renamed, trimmed))
                        onComplete?.invoke(true, trimmed)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        showToast(app.getString(R.string.toast_album_no_media, oldBucketName))
                        onComplete?.invoke(false, null)
                    }
                }
                return@launch
            }

            val targetRelativePath = ScopedStorageFolders.resolveRenamedAlbumRelativePath(
                sampleFilePath = entities.firstOrNull()?.filePath,
                newAlbumName = trimmed
            )
            moveUrisWithConsent(
                uris = entities.map { Uri.parse(it.uriString) },
                relativePath = targetRelativePath,
                targetBucket = trimmed,
                onFinished = {
                    migrateAlbumMetadataOnRename(oldBucketName, trimmed)
                    withContext(Dispatchers.Main) {
                        showToast(app.getString(R.string.toast_album_renamed, trimmed))
                        onComplete?.invoke(true, trimmed)
                    }
                },
                onDenied = {
                    withContext(Dispatchers.Main) { onComplete?.invoke(false, null) }
                },
                onNothingToDo = {
                    withContext(Dispatchers.Main) {
                        showToast(app.getString(R.string.toast_album_no_media, oldBucketName))
                        onComplete?.invoke(false, null)
                    }
                },
                onFailed = { _, message ->
                    withContext(Dispatchers.Main) {
                        showToast(app.getString(R.string.toast_error_renaming_album, message))
                        onComplete?.invoke(false, null)
                    }
                }
            )
        } catch (e: Exception) {
            Log.e("GalleryViewModel", "Error renaming album: ${e.message}", e)
            withContext(Dispatchers.Main) {
                showToast(
                    app.getString(
                        R.string.toast_error_renaming_album,
                        e.message ?: app.getString(R.string.err_unknown)
                    )
                )
                onComplete?.invoke(false, null)
            }
        }
    }
}

private suspend fun GalleryViewModel.migrateAlbumMetadataOnRename(
    oldBucketName: String,
    newBucketName: String
) {
    settingsRepository.renamePinnedFolder(oldBucketName, newBucketName)
    val shape = albumCustomShapes.value[oldBucketName]
    if (shape != null) {
        removeAlbumCustomShape(oldBucketName)
        setAlbumCustomShape(newBucketName, shape)
    }
    val cover = albumCustomCovers.value[oldBucketName]
    if (cover != null) {
        removeAlbumCustomCover(oldBucketName)
        setAlbumCustomCover(newBucketName, cover)
    }
    if (_currentBucket.value == oldBucketName) {
        _currentBucket.value = newBucketName
    }
}

internal fun GalleryViewModel.deleteAlbum(
    bucketName: String,
    onComplete: ((Boolean) -> Unit)? = null
) {
    val app = getApplication<Application>()
    if (!BucketNames.isRenameableAlbum(bucketName)) {
        showToast(app.getString(R.string.toast_album_cannot_delete))
        onComplete?.invoke(false)
        return
    }

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val entities = database.mediaDao().getMediaByBucket(bucketName)
            if (entities.isEmpty()) {
                finishAlbumDeleteCleanup(bucketName, emptyList(), onComplete)
                return@launch
            }

            val rawUriStrings = entities.map { it.uriString }
            deletePermanentlyWithConsent(
                uris = entities.map { Uri.parse(it.uriString) },
                onDeleted = { finishAlbumDeleteCleanup(bucketName, rawUriStrings, onComplete) },
                onDenied = { withContext(Dispatchers.Main) { onComplete?.invoke(false) } },
                onFailed = { message ->
                    withContext(Dispatchers.Main) {
                        showToast(app.getString(R.string.toast_error_deleting_album, message))
                        onComplete?.invoke(false)
                    }
                }
            )
        } catch (e: Exception) {
            Log.e("GalleryViewModel", "Error deleting album: ${e.message}", e)
            withContext(Dispatchers.Main) {
                showToast(
                    app.getString(
                        R.string.toast_error_deleting_album,
                        e.message ?: app.getString(R.string.err_unknown)
                    )
                )
                onComplete?.invoke(false)
            }
        }
    }
}

private suspend fun GalleryViewModel.finishAlbumDeleteCleanup(
    bucketName: String,
    rawUriStrings: List<String>,
    onComplete: ((Boolean) -> Unit)?
) {
    val app = getApplication<Application>()
    if (rawUriStrings.isNotEmpty()) {
        val uriVariants = MediaUriUtils.expandUriVariants(rawUriStrings)
        database.mediaDao().deleteByUrisChunked(uriVariants)
    }
    removeEmptyAlbum(app, bucketName)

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
    enqueueBackgroundMediaSync()

    withContext(Dispatchers.Main) {
        showToast(app.getString(R.string.toast_album_deleted, bucketName))
        onComplete?.invoke(true)
    }
}

internal fun GalleryViewModel.createAlbum(albumName: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
        val app = getApplication<Application>()
        try {
            val trimmed = albumName.trim()
            if (!ScopedStorageFolders.isValidFolderName(trimmed)) {
                withContext(Dispatchers.Main) {
                    onError(app.getString(R.string.err_create_dir_perms))
                }
                return@launch
            }
            val existingBuckets = database.mediaDao().observeAllBucketNames().first()
            if (existingBuckets.any { it.equals(trimmed, ignoreCase = true) } || hasEmptyAlbum(app, trimmed)) {
                withContext(Dispatchers.Main) {
                    onError(app.getString(R.string.err_album_exists))
                }
                return@launch
            }
            addEmptyAlbum(app, trimmed)
            settingsRepository.updateShowEmptyAlbums(true)
            refreshEmptyAlbums()
            withContext(Dispatchers.Main) {
                onSuccess()
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                onError(e.message ?: app.getString(R.string.err_unknown))
            }
        }
    }
}
