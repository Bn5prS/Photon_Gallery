package com.inferno.gallery.data.media

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.inferno.gallery.data.MediaUriUtils

/**
 * Helpers for MediaStore `RELATIVE_PATH` resolution and SAF `OpenDocumentTree` transfers.
 */
object ScopedStorageFolders {

    const val ROOT_PICTURES = "Pictures"
    const val ROOT_DCIM = "DCIM"
    const val ROOT_MOVIES = "Movies"
    const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    val DEFAULT_ROOTS: Set<String> = linkedSetOf(
        ROOT_PICTURES,
        ROOT_DCIM,
        ROOT_MOVIES
    )

    fun isValidFolderName(rawName: String): Boolean {
        val clean = rawName.trim()
        return clean.isNotEmpty() &&
            clean != "." &&
            clean != ".." &&
            '/' !in clean &&
            '\\' !in clean
    }

    fun resolveExistingBucketRelativePath(sampleFilePath: String?, bucketName: String): String {
        val relParent = extractScopedParentRelativePath(sampleFilePath)
        if (relParent != null && relParent.substringBefore('/') in DEFAULT_ROOTS) {
            return "${relParent.trim('/')}/"
        }
        return "$ROOT_PICTURES/${bucketName.trim().trim('/')}/"
    }

    fun resolveRenamedAlbumRelativePath(sampleFilePath: String?, newAlbumName: String): String {
        val cleanNew = newAlbumName.trim()
        val relParent = extractScopedParentRelativePath(sampleFilePath)
        if (relParent != null) {
            val segments = relParent.split('/').filter { it.isNotEmpty() }
            if (segments.isNotEmpty() && segments.first() in DEFAULT_ROOTS) {
                val target = if (segments.size >= 2) {
                    (segments.dropLast(1) + cleanNew).joinToString("/")
                } else {
                    "${segments.first()}/$cleanNew"
                }
                return "$target/"
            }
        }
        return "$ROOT_PICTURES/$cleanNew/"
    }

    fun parsePrimaryMediaRelativePath(treeDocumentId: String?, hasImages: Boolean): String? {
        if (treeDocumentId == null || !treeDocumentId.startsWith("primary:")) return null
        val subPath = treeDocumentId.removePrefix("primary:").trim().trim('/')
        if (subPath.isEmpty()) return null
        val top = subPath.substringBefore('/')
        val allowed = if (hasImages) {
            top == ROOT_PICTURES || top == ROOT_DCIM
        } else {
            top == ROOT_PICTURES || top == ROOT_DCIM || top == ROOT_MOVIES
        }
        return if (allowed) "$subPath/" else null
    }

    fun resolvePrimaryMediaRelativePath(treeUri: Uri, hasImages: Boolean): String? {
        if (treeUri.authority != EXTERNAL_STORAGE_AUTHORITY) return null
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        return parsePrimaryMediaRelativePath(docId, hasImages)
    }

    fun displayLabelForTreeDocumentId(treeDocumentId: String?): String {
        val stripped = treeDocumentId
            ?.substringAfter(':', treeDocumentId)
            ?.trim()
            ?.trim('/')
            .orEmpty()
        return stripped.substringAfterLast('/').ifBlank { "folder" }
    }

    fun displayLabelForTreeUri(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        return displayLabelForTreeDocumentId(docId)
    }

    fun copyUrisToDocumentTree(
        resolver: ContentResolver,
        sourceUris: List<Uri>,
        treeUri: Uri
    ): List<Uri> {
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return emptyList()
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val copiedSources = mutableListOf<Uri>()

        for (rawUri in sourceUris) {
            val srcUri = MediaUriUtils.normalizeMediaUri(rawUri)
            var displayName: String? = null
            var mimeType: String? = null
            runCatching {
                resolver.query(
                    srcUri,
                    arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        displayName = cursor.getString(0)
                        mimeType = cursor.getString(1)
                    }
                }
            }
            val resolvedName = displayName?.takeIf { it.isNotBlank() } ?: "media_${System.currentTimeMillis()}"
            val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
                ?: resolver.getType(srcUri)
                ?: "application/octet-stream"

            val destUri = runCatching {
                DocumentsContract.createDocument(resolver, parentDocUri, resolvedMime, resolvedName)
            }.getOrNull() ?: continue

            val bytesCopied = runCatching {
                resolver.openInputStream(srcUri)?.use { input ->
                    resolver.openOutputStream(destUri)?.use { output ->
                        input.copyTo(output)
                    } ?: -1L
                } ?: -1L
            }.getOrDefault(-1L)

            if (bytesCopied > 0L) {
                copiedSources.add(srcUri)
            } else {
                runCatching { DocumentsContract.deleteDocument(resolver, destUri) }
            }
        }
        return copiedSources
    }

    private fun extractScopedParentRelativePath(sampleFilePath: String?): String? {
        val trimmed = sampleFilePath?.trim()?.trimEnd('/') ?: return null
        val lastSlash = trimmed.lastIndexOf('/')
        if (lastSlash <= 0) return null
        val parentDir = trimmed.substring(0, lastSlash)
        return MediaOperationsController.toRelativePath(parentDir).trim('/').takeIf { it.isNotEmpty() }
    }
}
