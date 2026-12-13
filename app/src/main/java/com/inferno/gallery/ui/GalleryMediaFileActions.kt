package com.inferno.gallery.ui

import android.app.Application
import android.content.ContentResolver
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
import com.inferno.gallery.data.media.ScopedStorageFolders
import com.inferno.gallery.workers.MediaSyncWorker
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

private inline fun GalleryViewModel.withSelectedUris(
    block: (uris: List<Uri>, onDone: () -> Unit) -> Unit
) {
    val selected = _selectedUris.value.toList()
    if (selected.isEmpty()) return
    block(selected.map(Uri::parse)) { clearSelection() }
}

internal fun GalleryViewModel.moveMedia(
    uris: List<Uri>,
    targetBucket: String,
    onComplete: ((Boolean) -> Unit)? = null
) {
    if (uris.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
        val samplePath = database.mediaDao().getMediaByBucket(targetBucket).firstOrNull()?.filePath
        val relativePath = ScopedStorageFolders.resolveExistingBucketRelativePath(samplePath, targetBucket)
        executeMoveToRelativePath(
            uris = uris,
            relativePath = relativePath,
            targetLabel = targetBucket,
            isDirectoryToast = false,
            onComplete = onComplete
        )
    }
}

internal fun GalleryViewModel.moveSelectedMedia(targetBucket: String) =
    withSelectedUris { uris, onDone -> moveMedia(uris, targetBucket) { onDone() } }

internal fun GalleryViewModel.moveMediaToTreeUri(
    uris: List<Uri>,
    treeUri: Uri,
    onComplete: ((Boolean) -> Unit)? = null
) {
    if (uris.isEmpty()) return
    val targetLabel = ScopedStorageFolders.displayLabelForTreeUri(treeUri)
    viewModelScope.launch(Dispatchers.IO) {
        val app = getApplication<Application>()
        val mediaRelPath = ScopedStorageFolders.resolvePrimaryMediaRelativePath(
            treeUri,
            hasImageUris(app.contentResolver, uris)
        )
        if (mediaRelPath != null) {
            executeMoveToRelativePath(
                uris = uris,
                relativePath = mediaRelPath,
                targetLabel = targetLabel,
                isDirectoryToast = true,
                onComplete = onComplete
            )
            return@launch
        }

        val copiedSources = ScopedStorageFolders.copyUrisToDocumentTree(app.contentResolver, uris, treeUri)
        if (copiedSources.isEmpty()) {
            withContext(Dispatchers.Main) {
                showToast(app.getString(R.string.toast_error_moving_media, app.getString(R.string.err_unknown)))
                onComplete?.invoke(false)
            }
            return@launch
        }

        deletePermanentlyWithConsent(
            uris = copiedSources,
            onDeleted = {
                val uriVariants = MediaUriUtils.expandUriVariants(copiedSources.map { it.toString() })
                database.mediaDao().deleteByUrisChunked(uriVariants)
                enqueueBackgroundMediaSync()
                withContext(Dispatchers.Main) {
                    showToast(app.getString(R.string.toast_moved_to_dir, targetLabel))
                    onComplete?.invoke(true)
                }
            },
            onDenied = {
                enqueueBackgroundMediaSync()
                withContext(Dispatchers.Main) {
                    showToast(app.getString(R.string.toast_copied_to_dir, targetLabel))
                    onComplete?.invoke(false)
                }
            },
            onFailed = { message ->
                enqueueBackgroundMediaSync()
                withContext(Dispatchers.Main) {
                    showToast(app.getString(R.string.toast_error_moving_media, message))
                    onComplete?.invoke(false)
                }
            }
        )
    }
}

internal fun GalleryViewModel.moveSelectedMediaToTreeUri(treeUri: Uri) =
    withSelectedUris { uris, onDone -> moveMediaToTreeUri(uris, treeUri) { onDone() } }

internal fun GalleryViewModel.copyMedia(
    uris: List<Uri>,
    targetBucket: String,
    onComplete: ((Boolean) -> Unit)? = null
) {
    if (uris.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
        val samplePath = database.mediaDao().getMediaByBucket(targetBucket).firstOrNull()?.filePath
        val relativePath = ScopedStorageFolders.resolveExistingBucketRelativePath(samplePath, targetBucket)
        executeCopyToRelativePath(
            uris = uris,
            relativePath = relativePath,
            targetLabel = targetBucket,
            isDirectoryToast = false,
            onComplete = onComplete
        )
    }
}

internal fun GalleryViewModel.copySelectedMedia(targetBucket: String) =
    withSelectedUris { uris, onDone -> copyMedia(uris, targetBucket) { onDone() } }

internal fun GalleryViewModel.copyMediaToTreeUri(
    uris: List<Uri>,
    treeUri: Uri,
    onComplete: ((Boolean) -> Unit)? = null
) {
    if (uris.isEmpty()) return
    val targetLabel = ScopedStorageFolders.displayLabelForTreeUri(treeUri)
    viewModelScope.launch(Dispatchers.IO) {
        val app = getApplication<Application>()
        val mediaRelPath = ScopedStorageFolders.resolvePrimaryMediaRelativePath(
            treeUri,
            hasImageUris(app.contentResolver, uris)
        )
        if (mediaRelPath != null) {
            executeCopyToRelativePath(
                uris = uris,
                relativePath = mediaRelPath,
                targetLabel = targetLabel,
                isDirectoryToast = true,
                onComplete = onComplete
            )
            return@launch
        }

        val copiedSources = ScopedStorageFolders.copyUrisToDocumentTree(app.contentResolver, uris, treeUri)
        if (copiedSources.isNotEmpty()) {
            enqueueBackgroundMediaSync()
            withContext(Dispatchers.Main) {
                showToast(app.getString(R.string.toast_copied_to_dir, targetLabel))
                onComplete?.invoke(true)
            }
        } else {
            withContext(Dispatchers.Main) {
                showToast(app.getString(R.string.toast_error_copying_media, app.getString(R.string.err_unknown)))
                onComplete?.invoke(false)
            }
        }
    }
}

internal fun GalleryViewModel.copySelectedMediaToTreeUri(treeUri: Uri) =
    withSelectedUris { uris, onDone -> copyMediaToTreeUri(uris, treeUri) { onDone() } }

private fun hasImageUris(resolver: ContentResolver, uris: List<Uri>): Boolean =
    uris.any { uri ->
        val norm = MediaUriUtils.normalizeMediaUri(uri)
        val mime = runCatching { resolver.getType(norm) }.getOrNull()
        mime?.let { !it.startsWith("video/") } ?: !norm.toString().contains("/video/")
    }

private suspend fun GalleryViewModel.executeMoveToRelativePath(
    uris: List<Uri>,
    relativePath: String,
    targetLabel: String,
    isDirectoryToast: Boolean,
    onComplete: ((Boolean) -> Unit)?
) {
    val app = getApplication<Application>()
    moveUrisWithConsent(
        uris = uris,
        relativePath = relativePath,
        targetBucket = targetLabel,
        onFinished = { totalMoved ->
            withContext(Dispatchers.Main) {
                if (totalMoved > 0) {
                    val msg = if (isDirectoryToast) {
                        app.getString(R.string.toast_moved_to_dir, targetLabel)
                    } else if (totalMoved == 1) {
                        app.getString(R.string.toast_moved_items_to_album_one, targetLabel)
                    } else {
                        app.getString(R.string.toast_moved_items_to_album_many, totalMoved, targetLabel)
                    }
                    showToast(msg)
                }
                onComplete?.invoke(totalMoved > 0)
            }
        },
        onDenied = { movedCount ->
            withContext(Dispatchers.Main) { onComplete?.invoke(movedCount > 0) }
        },
        onNothingToDo = { movedCount ->
            withContext(Dispatchers.Main) { onComplete?.invoke(movedCount > 0) }
        },
        onFailed = { movedCount, message ->
            withContext(Dispatchers.Main) {
                showToast(app.getString(R.string.toast_error_moving_media, message))
                onComplete?.invoke(movedCount > 0)
            }
        }
    )
}

internal suspend fun GalleryViewModel.moveUrisWithConsent(
    uris: List<Uri>,
    relativePath: String,
    targetBucket: String,
    alreadyConsented: Boolean = false,
    previouslyMovedCount: Int = 0,
    onFinished: suspend (movedCount: Int) -> Unit,
    onDenied: suspend (movedCount: Int) -> Unit,
    onNothingToDo: suspend (movedCount: Int) -> Unit,
    onFailed: suspend (movedCount: Int, errorMessage: String) -> Unit
) {
    val app = getApplication<Application>()
    when (val result = mediaOps.move(uris, relativePath)) {
        is MediaOpResult.Completed -> {
            if (result.affectedUris.isNotEmpty()) {
                val uriStrings = MediaUriUtils.expandUriVariants(result.affectedUris.map { it.toString() })
                database.mediaDao().updateBucketByUrisChunked(uriStrings, targetBucket)
                enqueueBackgroundMediaSync()
            }
            onFinished(previouslyMovedCount + result.affectedUris.size)
        }

        is MediaOpResult.NeedsConsent -> {
            val pendingSet = result.pendingUris
                .map { MediaUriUtils.normalizeMediaUri(it).toString() }
                .toHashSet()
            val alreadyMovedUris = uris
                .map { MediaUriUtils.normalizeMediaUri(it) }
                .filter { it.toString() !in pendingSet }
                .distinct()
            if (alreadyMovedUris.isNotEmpty()) {
                val uriStrings = MediaUriUtils.expandUriVariants(alreadyMovedUris.map { it.toString() })
                database.mediaDao().updateBucketByUrisChunked(uriStrings, targetBucket)
            }
            val accumulatedCount = previouslyMovedCount + alreadyMovedUris.size
            if (!alreadyConsented && result.pendingUris.isNotEmpty()) {
                requestMediaConsent(
                    intentSender = result.intentSender,
                    onApproved = {
                        viewModelScope.launch(Dispatchers.IO) {
                            moveUrisWithConsent(
                                uris = result.pendingUris,
                                relativePath = relativePath,
                                targetBucket = targetBucket,
                                alreadyConsented = true,
                                previouslyMovedCount = accumulatedCount,
                                onFinished = onFinished,
                                onDenied = onDenied,
                                onNothingToDo = onNothingToDo,
                                onFailed = onFailed
                            )
                        }
                    },
                    onDenied = {
                        if (accumulatedCount > 0) {
                            enqueueBackgroundMediaSync()
                        }
                        viewModelScope.launch(Dispatchers.IO) {
                            onDenied(accumulatedCount)
                        }
                    }
                )
            } else {
                if (accumulatedCount > 0) {
                    enqueueBackgroundMediaSync()
                }
                onFailed(accumulatedCount, app.getString(R.string.err_unknown))
            }
        }

        is MediaOpResult.NothingToDo -> {
            if (previouslyMovedCount > 0) {
                enqueueBackgroundMediaSync()
            }
            onNothingToDo(previouslyMovedCount)
        }

        is MediaOpResult.Failed -> {
            Log.e("GalleryViewModel", "Error moving media: ${result.message}", result.cause)
            if (previouslyMovedCount > 0) {
                enqueueBackgroundMediaSync()
            }
            onFailed(previouslyMovedCount, result.message)
        }
    }
}

internal suspend fun GalleryViewModel.deletePermanentlyWithConsent(
    uris: List<Uri>,
    onDeleted: suspend () -> Unit,
    onDenied: suspend () -> Unit,
    onFailed: suspend (errorMessage: String) -> Unit
) {
    when (val result = mediaOps.deletePermanently(uris)) {
        is MediaOpResult.Completed,
        is MediaOpResult.NothingToDo -> onDeleted()

        is MediaOpResult.NeedsConsent -> {
            requestMediaConsent(
                intentSender = result.intentSender,
                onApproved = {
                    viewModelScope.launch(Dispatchers.IO) { onDeleted() }
                },
                onDenied = {
                    viewModelScope.launch(Dispatchers.IO) { onDenied() }
                }
            )
        }

        is MediaOpResult.Failed -> {
            Log.e("GalleryViewModel", "Error deleting media: ${result.message}", result.cause)
            onFailed(result.message)
        }
    }
}

private suspend fun GalleryViewModel.executeCopyToRelativePath(
    uris: List<Uri>,
    relativePath: String,
    targetLabel: String,
    isDirectoryToast: Boolean,
    onComplete: ((Boolean) -> Unit)?
) {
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

internal fun GalleryViewModel.enqueueBackgroundMediaSync() {
    val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>().build()
    WorkManager.getInstance(getApplication()).enqueueUniqueWork(
        "MediaSyncWorker",
        ExistingWorkPolicy.REPLACE,
        syncWorkRequest
    )
}
