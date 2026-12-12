package com.inferno.gallery.ui

import android.app.Application
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.map
import com.inferno.gallery.R
import com.inferno.gallery.data.db.VaultMediaEntity
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun GalleryViewModel.lockVault() {
    vaultAuthManager.lock()
    vaultRepository.clearPreviewCache()
}

internal fun GalleryViewModel.hideMedia(uris: List<Uri>, lockAfter: Boolean = false) {
    if (uris.isEmpty()) {
        if (lockAfter) lockVault()
        return
    }
    viewModelScope.launch(Dispatchers.IO) {
        var deferredLock = false
        try {
            val res = vaultRepository.hideMediaWithStaging(uris)
            val immediateCount = res.hiddenIds.size
            if (immediateCount > 0) {
                nativeTimelineRepository.refresh()
            }
            if (res.stagedForDelete.isNotEmpty()) {
                val intentSender = try {
                    MediaStore.createDeleteRequest(
                        getApplication<Application>().contentResolver,
                        res.stagedForDelete.map { it.deleteUri }
                    ).intentSender
                } catch (_: Exception) {
                    null
                }
                if (intentSender != null) {
                    deferredLock = lockAfter
                    _pendingVaultHideDelete.value = GalleryStateBase.PendingVaultHideDelete(
                        intentSender = intentSender,
                        staged = res.stagedForDelete,
                        immediateCount = immediateCount,
                        lockAfter = lockAfter
                    )
                    return@launch
                } else {
                    vaultRepository.rollbackStagedHide(res.stagedForDelete)
                }
            }
            if (immediateCount > 0) {
                val app = getApplication<Application>()
                showToast(
                    if (immediateCount == 1) app.getString(R.string.toast_vault_moved_one)
                    else app.getString(R.string.toast_vault_moved_many, immediateCount)
                )
            } else {
                showToast(getApplication<Application>().getString(R.string.toast_vault_move_failed))
            }
        } finally {
            if (lockAfter && !deferredLock) {
                lockVault()
            }
        }
    }
}

internal fun GalleryViewModel.resolvePendingVaultHideDelete(approved: Boolean) {
    val pending = _pendingVaultHideDelete.value ?: return
    _pendingVaultHideDelete.value = null
    viewModelScope.launch(Dispatchers.IO) {
        try {
            if (approved) {
                val stagedCount = vaultRepository.commitStagedHide(pending.staged).size
                val total = pending.immediateCount + stagedCount
                val app = getApplication<Application>()
                if (total > 0) {
                    nativeTimelineRepository.refresh()
                    showToast(
                        if (total == 1) app.getString(R.string.toast_vault_moved_one)
                        else app.getString(R.string.toast_vault_moved_many, total)
                    )
                } else {
                    showToast(app.getString(R.string.toast_vault_move_failed))
                }
            } else {
                vaultRepository.rollbackStagedHide(pending.staged)
                val app = getApplication<Application>()
                if (pending.immediateCount > 0) {
                    showToast(
                        if (pending.immediateCount == 1) app.getString(R.string.toast_vault_moved_one)
                        else app.getString(R.string.toast_vault_moved_many, pending.immediateCount)
                    )
                } else {
                    showToast(app.getString(R.string.toast_vault_move_cancelled))
                }
            }
        } finally {
            if (pending.lockAfter) {
                lockVault()
            }
        }
    }
}

internal fun GalleryViewModel.syncVaultOnUnlock() {
    viewModelScope.launch(Dispatchers.IO) {
        vaultRepository.syncAndMigrateOnUnlock()
    }
}

internal fun GalleryViewModel.unhideMedia(ids: List<Long>) {
    if (ids.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
        val count = vaultRepository.unhideMedia(ids)
        if (count > 0) {
            nativeTimelineRepository.refresh()
        }
        val app = getApplication<Application>()
        showToast(
            if (count == 1) app.getString(R.string.toast_items_restored_one)
            else app.getString(R.string.toast_items_restored_many, count)
        )
    }
}

internal fun GalleryViewModel.deleteFromVault(ids: List<Long>) {
    viewModelScope.launch(Dispatchers.IO) {
        vaultRepository.deleteFromVault(ids)
        val app = getApplication<Application>()
        showToast(
            if (ids.size == 1) app.getString(R.string.toast_items_perm_deleted_one)
            else app.getString(R.string.toast_items_perm_deleted_many, ids.size)
        )
    }
}

internal fun GalleryViewModel.getVaultFileUri(entity: VaultMediaEntity): Uri {
    return vaultRepository.getVaultFileUri(entity)
}

internal suspend fun GalleryViewModel.getViewableVaultFile(entity: VaultMediaEntity): File? {
    return vaultRepository.getViewableVaultFile(entity)
}

internal fun GalleryViewModel.exportVaultBackup(
    outputUri: Uri,
    password: String,
    onResult: (Result<Int>) -> Unit
) {
    viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { vaultRepository.exportEncryptedBackup(outputUri, password) }
        withContext(Dispatchers.Main) {
            onResult(result)
        }
    }
}

internal fun GalleryViewModel.importVaultBackup(
    inputUri: Uri,
    password: String,
    onResult: (Result<Int>) -> Unit
) {
    viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching { vaultRepository.importEncryptedBackup(inputUri, password) }
        withContext(Dispatchers.Main) {
            onResult(result)
        }
    }
}
