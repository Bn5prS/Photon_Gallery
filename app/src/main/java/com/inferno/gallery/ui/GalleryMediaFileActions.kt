package com.inferno.gallery.ui

import android.app.Application
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.util.Log
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.R
import com.inferno.gallery.data.MediaUriUtils
import com.inferno.gallery.data.media.MediaOpResult
import com.inferno.gallery.data.media.MediaOperationsController
import com.inferno.gallery.workers.MediaSyncWorker
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun GalleryViewModel.renameMedia(
    @Suppress("UNUSED_PARAMETER") context: Context,
    item: GalleryItem,
    newName: String,
    onSecurityException: (IntentSender) -> Unit
) {
    viewModelScope.launch(Dispatchers.IO) {
        when (val result = mediaOps.rename(item.uri, newName)) {
            is MediaOpResult.Completed -> {
                item.id.toLongOrNull()?.let { id ->
                    database.mediaDao().updateMediaName(id, newName)
                }
                _detailMedia.value = _detailMedia.value.map {
                    if (it.id == item.id) it.copy(name = newName) else it
                }
                withContext(Dispatchers.Main) {
                    showToast(getApplication<Application>().getString(R.string.toast_renamed_to, newName))
                }
            }

            is MediaOpResult.NeedsConsent -> {
                withContext(Dispatchers.Main) {
                    onSecurityException(result.intentSender)
                }
            }

            is MediaOpResult.NothingToDo -> {
                withContext(Dispatchers.Main) {
                    showToast(getApplication<Application>().getString(R.string.toast_rename_no_rows))
                }
            }

            is MediaOpResult.Failed -> {
                withContext(Dispatchers.Main) {
                    val app = getApplication<Application>()
                    showToast(app.getString(R.string.toast_error_renaming, result.message))
                }
            }
        }
    }
}

internal fun GalleryViewModel.moveMedia(
    uris: List<Uri>,
    targetBucket: String,
    onComplete: ((Boolean) -> Unit)? = null
) {
    moveMediaToRelativePath(
        uris = uris,
        relativePath = MediaOperationsController.albumRelativePath(targetBucket),
        targetBucketLabel = targetBucket,
        isDirectoryToast = false,
        onComplete = onComplete
    )
}

internal fun GalleryViewModel.moveSelectedMedia(targetBucket: String) {
    val selected = _selectedUris.value.toList()
    if (selected.isEmpty()) return
    moveMedia(selected.map(Uri::parse), targetBucket) {
        clearSelection()
    }
}

internal fun GalleryViewModel.moveMediaToPath(
    uris: List<Uri>,
    targetDirectoryPath: String,
    onComplete: ((Boolean) -> Unit)? = null
) {
    val dirName = File(targetDirectoryPath).name.ifBlank { targetDirectoryPath }
    moveMediaToRelativePath(
        uris = uris,
        relativePath = MediaOperationsController.toRelativePath(targetDirectoryPath),
        targetBucketLabel = dirName,
        isDirectoryToast = true,
        onComplete = onComplete
    )
}

internal fun GalleryViewModel.moveSelectedMediaToPath(targetDirectoryPath: String) {
    val selected = _selectedUris.value.toList()
    if (selected.isEmpty()) return
    moveMediaToPath(selected.map(Uri::parse), targetDirectoryPath) {
        clearSelection()
    }
}

internal fun GalleryViewModel.copyMedia(
    uris: List<Uri>,
    targetBucket: String,
    onComplete: ((Boolean) -> Unit)? = null
) {
    copyMediaToRelativePath(
        uris = uris,
        relativePath = MediaOperationsController.albumRelativePath(targetBucket),
        targetLabel = targetBucket,
        isDirectoryToast = false,
        onComplete = onComplete
    )
}

internal fun GalleryViewModel.copySelectedMedia(targetBucket: String) {
    val selected = _selectedUris.value.toList()
    if (selected.isEmpty()) return
    copyMedia(selected.map(Uri::parse), targetBucket) {
        clearSelection()
    }
}

internal fun GalleryViewModel.copyMediaToPath(
    uris: List<Uri>,
    targetDirectoryPath: String,
    onComplete: ((Boolean) -> Unit)? = null
) {
    val dirName = File(targetDirectoryPath).name.ifBlank { targetDirectoryPath }
    copyMediaToRelativePath(
        uris = uris,
        relativePath = MediaOperationsController.toRelativePath(targetDirectoryPath),
        targetLabel = dirName,
        isDirectoryToast = true,
        onComplete = onComplete
    )
}

internal fun GalleryViewModel.copySelectedMediaToPath(targetDirectoryPath: String) {
    val selected = _selectedUris.value.toList()
    if (selected.isEmpty()) return
    copyMediaToPath(selected.map(Uri::parse), targetDirectoryPath) {
        clearSelection()
    }
}

private fun GalleryViewModel.moveMediaToRelativePath(
    uris: List<Uri>,
    relativePath: String,
    targetBucketLabel: String,
    isDirectoryToast: Boolean,
    onComplete: ((Boolean) -> Unit)?
) {
    if (uris.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
        val app = getApplication<Application>()
        when (val result = mediaOps.move(uris, relativePath)) {
            is MediaOpResult.Completed -> {
                val movedCount = result.affectedUris.size
                if (movedCount > 0) {
                    val uriStrings = result.affectedUris.flatMap {
                        listOf(it.toString(), MediaUriUtils.normalizeUriString(it.toString()))
                    }.distinct()
                    database.mediaDao().updateBucketByUrisChunked(uriStrings, targetBucketLabel)
                    enqueueBackgroundMediaSync()
                }
                withContext(Dispatchers.Main) {
                    val msg = if (isDirectoryToast) {
                        app.getString(R.string.toast_moved_to_dir, targetBucketLabel)
                    } else if (movedCount == 1) {
                        app.getString(R.string.toast_moved_items_to_album_one, targetBucketLabel)
                    } else {
                        app.getString(R.string.toast_moved_items_to_album_many, movedCount, targetBucketLabel)
                    }
                    showToast(msg)
                    onComplete?.invoke(movedCount > 0)
                }
            }

            is MediaOpResult.NeedsConsent -> {
                withContext(Dispatchers.Main) {
                    showToast(app.getString(R.string.toast_error_moving_media, app.getString(R.string.onboarding_perm_manage_media_title)))
                    onComplete?.invoke(false)
                }
            }

            is MediaOpResult.NothingToDo -> {
                withContext(Dispatchers.Main) { onComplete?.invoke(false) }
            }

            is MediaOpResult.Failed -> {
                Log.e("GalleryViewModel", "Error moving media: ${result.message}", result.cause)
                withContext(Dispatchers.Main) {
                    showToast(app.getString(R.string.toast_error_moving_media, result.message))
                    onComplete?.invoke(false)
                }
            }
        }
    }
}

private fun GalleryViewModel.copyMediaToRelativePath(
    uris: List<Uri>,
    relativePath: String,
    targetLabel: String,
    isDirectoryToast: Boolean,
    onComplete: ((Boolean) -> Unit)?
) {
    if (uris.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
        val app = getApplication<Application>()
        when (val result = mediaOps.copy(uris, relativePath)) {
            is MediaOpResult.Completed -> {
                val copiedCount = result.affectedUris.size
                if (copiedCount > 0) {
                    enqueueBackgroundMediaSync()
                }
                withContext(Dispatchers.Main) {
                    val msg = if (isDirectoryToast) {
                        app.getString(R.string.toast_copied_to_dir, targetLabel)
                    } else if (copiedCount == 1) {
                        app.getString(R.string.toast_copied_items_to_album_one, targetLabel)
                    } else {
                        app.getString(R.string.toast_copied_items_to_album_many, copiedCount, targetLabel)
                    }
                    showToast(msg)
                    onComplete?.invoke(copiedCount > 0)
                }
            }

            is MediaOpResult.NeedsConsent,
            is MediaOpResult.NothingToDo -> {
                withContext(Dispatchers.Main) { onComplete?.invoke(false) }
            }

            is MediaOpResult.Failed -> {
                Log.e("GalleryViewModel", "Error copying media: ${result.message}", result.cause)
                withContext(Dispatchers.Main) {
                    showToast(app.getString(R.string.toast_error_copying_media, result.message))
                    onComplete?.invoke(false)
                }
            }
        }
    }
}

private fun GalleryViewModel.enqueueBackgroundMediaSync() {
    val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>().build()
    WorkManager.getInstance(getApplication()).enqueueUniqueWork(
        "MediaSyncWorker",
        ExistingWorkPolicy.REPLACE,
        syncWorkRequest
    )
}
