package com.inferno.gallery.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.map
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.R
import com.inferno.gallery.workers.MediaSyncWorker
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun GalleryViewModel.renameMedia(
    context: android.content.Context,
    item: GalleryItem,
    newName: String,
    onSecurityException: (android.app.PendingIntent) -> Unit
) {
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val uri = item.uri
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, newName)
            }

            try {
                val rows = context.contentResolver.update(uri, values, null, null)
                if (rows > 0) {
                    database.mediaDao().updateMediaName(item.id.toLong(), newName)

                    val currentDetailMedia = _detailMedia.value
                    val updatedList = currentDetailMedia.map {
                        if (it.id == item.id) {
                            it.copy(name = newName)
                        } else {
                            it
                        }
                    }
                    _detailMedia.value = updatedList

                    withContext(Dispatchers.Main) {
                        showToast(getApplication<Application>().getString(R.string.toast_renamed_to, newName))
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        showToast(getApplication<Application>().getString(R.string.toast_rename_no_rows))
                    }
                }
            } catch (securityException: SecurityException) {
                val recoverable = securityException as? android.app.RecoverableSecurityException
                if (recoverable != null) {
                    withContext(Dispatchers.Main) {
                        onSecurityException(recoverable.userAction.actionIntent)
                    }
                } else {
                    val pendingIntent = android.provider.MediaStore.createWriteRequest(context.contentResolver, listOf(uri))
                    withContext(Dispatchers.Main) {
                        onSecurityException(pendingIntent)
                    }
                }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                val app = getApplication<Application>()
                showToast(app.getString(R.string.toast_error_renaming, e.message ?: app.getString(R.string.err_unknown)))
            }
        }
    }
}

internal fun GalleryViewModel.moveMedia(uris: List<Uri>, targetBucket: String, onComplete: ((Boolean) -> Unit)? = null) {
    if (uris.isEmpty()) return

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val resolver = getApplication<android.app.Application>().contentResolver
            var successCount = 0
            val allMedia = database.mediaDao().getAllMedia().associateBy { it.uriString }
            val targetDir = File(
                android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES),
                targetBucket
            )
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }

            val movedPaths = mutableListOf<String>()

            for (uri in uris) {
                val uriString = uri.toString()
                val entity = allMedia[uriString]
                var movedSuccessfully = false

                // Direct file rename if path exists
                if (entity != null) {
                    val srcFile = File(entity.filePath)
                    if (srcFile.exists()) {
                        val destFile = File(targetDir, srcFile.name)
                        if (srcFile.renameTo(destFile)) {
                            database.mediaDao().updatePathAndBucket(
                                id = entity.id,
                                newPath = destFile.absolutePath,
                                newBucket = targetBucket,
                                newName = destFile.name
                            )
                            movedPaths.add(srcFile.absolutePath)
                            movedPaths.add(destFile.absolutePath)
                            movedSuccessfully = true
                            successCount++
                        }
                    }
                }

                // Fallback to MediaStore update
                if (!movedSuccessfully && uriString.startsWith("content://")) {
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/" + targetBucket)
                    }
                    try {
                        val rows = resolver.update(uri, values, null, null)
                        if (rows > 0) {
                            database.mediaDao().updateBucketByUri(uriString, targetBucket)
                            successCount++
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("GalleryViewModel", "Failed to move media via MediaStore: ${e.message}")
                    }
                }
            }

            if (movedPaths.isNotEmpty()) {
                android.media.MediaScannerConnection.scanFile(
                    getApplication(),
                    movedPaths.toTypedArray(),
                    null,
                    null
                )
            }

            val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>().build()
            WorkManager.getInstance(getApplication()).enqueueUniqueWork(
                "MediaSyncWorker",
                ExistingWorkPolicy.REPLACE,
                syncWorkRequest
            )

            withContext(Dispatchers.Main) {
                showToast(
                    if (successCount == 1) getApplication<Application>().getString(R.string.toast_moved_items_to_album_one, targetBucket)
                    else getApplication<Application>().getString(R.string.toast_moved_items_to_album_many, successCount, targetBucket)
                )
                onComplete?.invoke(successCount > 0)
            }
        } catch (e: Exception) {
            android.util.Log.e("GalleryViewModel", "Error moving media: ${e.message}", e)
            withContext(Dispatchers.Main) {
                showToast(
                    getApplication<Application>().getString(
                        R.string.toast_error_moving_media,
                        e.message ?: getApplication<Application>().getString(R.string.err_unknown)
                    )
                )
                onComplete?.invoke(false)
            }
        }
    }
}

internal fun GalleryViewModel.moveSelectedMedia(targetBucket: String) {
    val selected = _selectedUris.value.toList()
    if (selected.isEmpty()) return
    moveMedia(selected.map { Uri.parse(it) }, targetBucket) {
        clearSelection()
    }
}

internal fun GalleryViewModel.moveMediaToPath(uris: List<Uri>, targetDirectoryPath: String, onComplete: ((Boolean) -> Unit)? = null) {
    if (uris.isEmpty()) return

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val context = getApplication<android.app.Application>()
            val targetDir = File(targetDirectoryPath)
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }

            val allMedia = database.mediaDao().getAllMedia().associateBy { it.uriString }
            val movedPaths = mutableListOf<String>()

            for (uri in uris) {
                val uriString = uri.toString()
                val entity = allMedia[uriString] ?: continue
                val srcFile = File(entity.filePath)
                if (srcFile.exists()) {
                    val destFile = File(targetDir, srcFile.name)
                    if (srcFile.renameTo(destFile)) {
                        // Update Room DB immediately
                        database.mediaDao().updatePathAndBucket(
                            id = entity.id,
                            newPath = destFile.absolutePath,
                            newBucket = targetDir.name,
                            newName = destFile.name
                        )
                        movedPaths.add(srcFile.absolutePath)
                        movedPaths.add(destFile.absolutePath)
                    }
                }
            }

            if (movedPaths.isNotEmpty()) {
                android.media.MediaScannerConnection.scanFile(
                    context,
                    movedPaths.toTypedArray(),
                    null,
                    null
                )
            }

            val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "MediaSyncWorker",
                ExistingWorkPolicy.REPLACE,
                syncWorkRequest
            )

            withContext(Dispatchers.Main) {
                showToast(getApplication<Application>().getString(R.string.toast_moved_to_dir, targetDir.name))
                onComplete?.invoke(movedPaths.isNotEmpty())
            }
        } catch (e: Exception) {
            android.util.Log.e("GalleryViewModel", "Error moving media to path: ${e.message}", e)
            withContext(Dispatchers.Main) {
                showToast(
                    getApplication<Application>().getString(
                        R.string.toast_error_moving_media,
                        e.message ?: getApplication<Application>().getString(R.string.err_unknown)
                    )
                )
                onComplete?.invoke(false)
            }
        }
    }
}

internal fun GalleryViewModel.moveSelectedMediaToPath(targetDirectoryPath: String) {
    val selected = _selectedUris.value.toList()
    if (selected.isEmpty()) return
    moveMediaToPath(selected.map { Uri.parse(it) }, targetDirectoryPath) {
        clearSelection()
    }
}

internal fun GalleryViewModel.copyMedia(uris: List<Uri>, targetBucket: String, onComplete: ((Boolean) -> Unit)? = null) {
    if (uris.isEmpty()) return

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val resolver = getApplication<android.app.Application>().contentResolver
            var successCount = 0
            for (uri in uris) {
                val uriString = uri.toString()
                if (uriString.startsWith("content://")) {
                    // 1. Get info about original file
                    var displayName: String? = null
                    var mimeType: String? = null
                    resolver.query(
                        uri,
                        arrayOf(
                            android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                            android.provider.MediaStore.MediaColumns.MIME_TYPE
                        ),
                        null, null, null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            displayName = cursor.getString(0)
                            mimeType = cursor.getString(1)
                        }
                    }

                    if (displayName == null) {
                        displayName = "copied_media_${System.currentTimeMillis()}"
                    }
                    if (mimeType == null) {
                        mimeType = "image/jpeg"
                    }

                    // 2. Insert copy entry in MediaStore
                    val isVideo = mimeType.startsWith("video/")
                    val baseUri = if (isVideo) {
                        android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }

                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                        put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/" + targetBucket)
                        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                    }

                    val newUri = resolver.insert(baseUri, values)
                    if (newUri != null) {
                        try {
                            // 3. Copy bytes
                            resolver.openInputStream(uri)?.use { input ->
                                resolver.openOutputStream(newUri)?.use { output ->
                                    input.copyTo(output)
                                }
                            }

                            // 4. Release pending status
                            val updateValues = android.content.ContentValues().apply {
                                put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                            }
                            resolver.update(newUri, updateValues, null, null)
                            successCount++
                        } catch (e: Exception) {
                            android.util.Log.e("GalleryViewModel", "Failed copy stream: ${e.message}")
                            resolver.delete(newUri, null, null)
                        }
                    }
                }
            }

            if (successCount > 0) {
                // Trigger MediaSyncWorker to update our database and grid UI
                val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>().build()
                WorkManager.getInstance(getApplication()).enqueueUniqueWork(
                    "MediaSyncWorker",
                    ExistingWorkPolicy.REPLACE,
                    syncWorkRequest
                )
            }

            withContext(Dispatchers.Main) {
                showToast(
                    if (successCount == 1) getApplication<Application>().getString(R.string.toast_copied_items_to_album_one, targetBucket)
                    else getApplication<Application>().getString(R.string.toast_copied_items_to_album_many, successCount, targetBucket)
                )
                onComplete?.invoke(successCount > 0)
            }
        } catch (e: Exception) {
            android.util.Log.e("GalleryViewModel", "Error copying media: ${e.message}", e)
            withContext(Dispatchers.Main) {
                showToast(
                    getApplication<Application>().getString(
                        R.string.toast_error_copying_media,
                        e.message ?: getApplication<Application>().getString(R.string.err_unknown)
                    )
                )
                onComplete?.invoke(false)
            }
        }
    }
}

internal fun GalleryViewModel.copySelectedMedia(targetBucket: String) {
    val selected = _selectedUris.value.toList()
    if (selected.isEmpty()) return
    copyMedia(selected.map { Uri.parse(it) }, targetBucket) {
        clearSelection()
    }
}

internal fun GalleryViewModel.copyMediaToPath(uris: List<Uri>, targetDirectoryPath: String, onComplete: ((Boolean) -> Unit)? = null) {
    if (uris.isEmpty()) return

    viewModelScope.launch(Dispatchers.IO) {
        try {
            val context = getApplication<android.app.Application>()
            val targetDir = File(targetDirectoryPath)
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }

            val allMedia = database.mediaDao().getAllMedia().associateBy { it.uriString }
            val copiedPaths = mutableListOf<String>()

            for (uri in uris) {
                val entity = allMedia[uri.toString()] ?: continue
                val srcFile = File(entity.filePath)
                if (srcFile.exists()) {
                    val destFile = File(targetDir, srcFile.name)
                    try {
                        srcFile.copyTo(destFile, overwrite = true)
                        copiedPaths.add(destFile.absolutePath)
                    } catch (copyEx: Exception) {
                        android.util.Log.e("GalleryViewModel", "Failed to copy physical file: ${copyEx.message}", copyEx)
                    }
                }
            }

            if (copiedPaths.isNotEmpty()) {
                android.media.MediaScannerConnection.scanFile(
                    context,
                    copiedPaths.toTypedArray(),
                    null,
                    null
                )

                val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>().build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "MediaSyncWorker",
                    ExistingWorkPolicy.REPLACE,
                    syncWorkRequest
                )
            }

            withContext(Dispatchers.Main) {
                showToast(getApplication<Application>().getString(R.string.toast_copied_to_dir, targetDir.name))
                onComplete?.invoke(copiedPaths.isNotEmpty())
            }
        } catch (e: Exception) {
            android.util.Log.e("GalleryViewModel", "Error copying media to path: ${e.message}", e)
            withContext(Dispatchers.Main) {
                showToast(
                    getApplication<Application>().getString(
                        R.string.toast_error_copying_media,
                        e.message ?: getApplication<Application>().getString(R.string.err_unknown)
                    )
                )
                onComplete?.invoke(false)
            }
        }
    }
}

internal fun GalleryViewModel.copySelectedMediaToPath(targetDirectoryPath: String) {
    val selected = _selectedUris.value.toList()
    if (selected.isEmpty()) return
    copyMediaToPath(selected.map { Uri.parse(it) }, targetDirectoryPath) {
        clearSelection()
    }
}
