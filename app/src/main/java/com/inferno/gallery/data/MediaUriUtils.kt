package com.inferno.gallery.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import java.io.File

/**
 * Utility functions for canonicalizing MediaStore URIs and validating their existence.
 *
 * MediaStore operations such as createDeleteRequest and createTrashRequest in AOSP MediaProvider
 * strictly require canonical "content://media/<vol>/images|video/media/<id>" URIs whose backing
 * MediaStore rows have matching MEDIA_TYPE (IMAGE or VIDEO) and will throw IllegalArgumentException
 * ("Invalid Uri") if given "external_primary", MEDIA_TYPE_NONE (0) rows, or non-existent rows.
 */
object MediaUriUtils {
    private const val TAG = "MediaUriUtils"
    private val TRASHED_PREFIX_REGEX = Regex("^\\.trashed-\\d+-(.+)$")

    data class DirectMediaEntry(
        val originalUri: Uri,
        val filesUri: Uri,
        val filePath: String
    )

    data class UriActionPartition(
        /** Verified canonical images/video MediaStore URIs safe for createDeleteRequest / createTrashRequest. */
        val mediaStoreRequestUris: List<Uri>,
        /** Original + canonical URI strings corresponding to [mediaStoreRequestUris] for Room cleanup. */
        val requestDbUriStrings: List<String>,
        /** Rows existing in MediaStore.Files with MEDIA_TYPE_NONE (0) or IS_PENDING=1 that createDeleteRequest rejects. */
        val directFileEntries: List<DirectMediaEntry>,
        /** URIs whose rows no longer exist in MediaStore at all. */
        val ghostUris: List<Uri>
    )

    /**
     * Normalizes non-standard MediaStore volume URIs (e.g. content://media/external_primary/images/media/123)
     * to canonical MediaStore external URIs (content://media/external/images/media/123) that Android's
     * MediaProvider, createDeleteRequest, and createTrashRequest require.
     */
    fun normalizeMediaUri(uri: Uri): Uri {
        val uriStr = uri.toString()
        val normalized = normalizeUriString(uriStr)
        return if (normalized != uriStr) Uri.parse(normalized) else uri
    }

    /**
     * Replaces "content://media/external_primary/" with canonical "content://media/external/".
     */
    fun normalizeUriString(uriString: String): String {
        return if (uriString.startsWith("content://media/external_primary/")) {
            uriString.replaceFirst("content://media/external_primary/", "content://media/external/")
        } else {
            uriString
        }
    }

    internal fun isSecondaryVolume(volumeName: String?): Boolean =
        volumeName != null &&
            !volumeName.equals("external_primary", ignoreCase = true) &&
            !volumeName.equals("external", ignoreCase = true) &&
            !volumeName.equals(MediaStore.VOLUME_INTERNAL, ignoreCase = true)

    /**
     * Returns the canonical MediaStore collection URI accepted by `createDeleteRequest` /
     * `createTrashRequest` for the given row's [mediaType], or `null` if the row is not an
     * IMAGE or VIDEO (e.g. `MEDIA_TYPE_NONE = 0`).
     */
    internal fun buildCanonicalRequestUri(id: Long, mediaType: Int, volumeName: String?): Uri? {
        val secondary = isSecondaryVolume(volumeName)
        val base = when (mediaType) {
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE ->
                if (secondary) MediaStore.Images.Media.getContentUri(volumeName!!)
                else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO ->
                if (secondary) MediaStore.Video.Media.getContentUri(volumeName!!)
                else MediaStore.Video.Media.EXTERNAL_CONTENT_URI

            else -> return null
        }
        return ContentUris.withAppendedId(base, id)
    }

    internal fun stripTrashedPrefix(fileName: String): String? =
        TRASHED_PREFIX_REGEX.matchEntire(fileName)?.groupValues?.getOrNull(1)

    /**
     * Partitions [uris] against Android's MediaStore.Files table (checking `_ID`, `MEDIA_TYPE`,
     * `IS_PENDING`, `DATA`, and `VOLUME_NAME`) into:
     * - [UriActionPartition.mediaStoreRequestUris]: guaranteed IMAGE/VIDEO URIs safe for MediaStore batch requests
     * - [UriActionPartition.directFileEntries]: `MEDIA_TYPE_NONE (0)` / pending rows needing direct File/ContentResolver handling
     * - [UriActionPartition.ghostUris]: stale URIs no longer present in MediaStore
     */
    fun partitionUrisForAction(context: Context, uris: Collection<Uri>): UriActionPartition {
        if (uris.isEmpty()) {
            return UriActionPartition(emptyList(), emptyList(), emptyList(), emptyList())
        }

        val requestUris = mutableListOf<Uri>()
        val requestDbStrings = LinkedHashSet<String>()
        val directEntries = mutableListOf<DirectMediaEntry>()
        val ghostUris = mutableListOf<Uri>()
        val idToOriginals = LinkedHashMap<Long, MutableList<Uri>>()

        for (uri in uris) {
            val normUri = normalizeMediaUri(uri)
            val id = try {
                ContentUris.parseId(normUri)
            } catch (_: Exception) {
                null
            }

            if (id != null && normUri.authority == MediaStore.AUTHORITY) {
                idToOriginals.getOrPut(id) { mutableListOf() }.add(uri)
            } else {
                // Non-MediaStore URI (e.g. file://), treat as direct file entry if local
                val filePath = if (normUri.scheme == "file") normUri.path.orEmpty() else ""
                if (filePath.isNotBlank()) {
                    directEntries.add(DirectMediaEntry(originalUri = uri, filesUri = normUri, filePath = filePath))
                } else {
                    ghostUris.add(uri)
                }
            }
        }

        if (idToOriginals.isNotEmpty()) {
            data class RowMeta(
                val mediaType: Int,
                val isPending: Int,
                val dataPath: String,
                val volumeName: String?
            )

            val foundRows = HashMap<Long, RowMeta>()
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.Files.FileColumns.MEDIA_TYPE,
                MediaStore.MediaColumns.IS_PENDING,
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.VOLUME_NAME
            )
            val allIds = idToOriginals.keys.toList()
            var queryFailed = false

            allIds.chunked(500).forEach { chunk ->
                val selection = "${MediaStore.MediaColumns._ID} IN (${chunk.joinToString(",")})"
                val bundle = Bundle().apply {
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, 1) // 1 = MATCH_INCLUDE (active + trashed)
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                }

                try {
                    context.contentResolver.query(
                        MediaStore.Files.getContentUri("external"),
                        projection,
                        bundle,
                        null
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        val mediaTypeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
                        val pendingCol = cursor.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                        val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                        val volCol = cursor.getColumnIndex(MediaStore.MediaColumns.VOLUME_NAME)
                        if (idCol >= 0) {
                            while (cursor.moveToNext()) {
                                val rowId = cursor.getLong(idCol)
                                val mt = if (mediaTypeCol >= 0) cursor.getInt(mediaTypeCol) else 0
                                val pending = if (pendingCol >= 0) cursor.getInt(pendingCol) else 0
                                val path = (if (dataCol >= 0) cursor.getString(dataCol) else null) ?: ""
                                val vol = if (volCol >= 0) cursor.getString(volCol) else null
                                foundRows[rowId] = RowMeta(mt, pending, path, vol)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "MediaStore validation query failed; falling back to normalized URIs for chunk", e)
                    queryFailed = true
                    for (id in chunk) {
                        val origs = idToOriginals[id] ?: continue
                        for (orig in origs) {
                            val norm = normalizeMediaUri(orig)
                            requestUris.add(norm)
                            requestDbStrings.add(orig.toString())
                            requestDbStrings.add(norm.toString())
                        }
                    }
                }
            }

            if (!queryFailed || foundRows.isNotEmpty()) {
                val alreadyQueuedIds = requestUris.mapNotNull { runCatching { ContentUris.parseId(it) }.getOrNull() }.toHashSet()
                for ((id, origList) in idToOriginals) {
                    if (id in alreadyQueuedIds) continue
                    val meta = foundRows[id]
                    if (meta == null) {
                        ghostUris.addAll(origList)
                        continue
                    }

                    val canonicalReqUri = if (meta.isPending == 0) {
                        buildCanonicalRequestUri(id, meta.mediaType, meta.volumeName)
                    } else {
                        null
                    }

                    if (canonicalReqUri != null) {
                        requestUris.add(canonicalReqUri)
                        requestDbStrings.add(canonicalReqUri.toString())
                        for (orig in origList) {
                            requestDbStrings.add(orig.toString())
                            requestDbStrings.add(normalizeUriString(orig.toString()))
                        }
                    } else {
                        val vol = if (isSecondaryVolume(meta.volumeName)) meta.volumeName!! else "external"
                        val filesUri = ContentUris.withAppendedId(MediaStore.Files.getContentUri(vol), id)
                        for (orig in origList) {
                            directEntries.add(DirectMediaEntry(originalUri = orig, filesUri = filesUri, filePath = meta.dataPath))
                        }
                    }
                }
            }
        }

        return UriActionPartition(
            mediaStoreRequestUris = requestUris.distinct(),
            requestDbUriStrings = requestDbStrings.toList(),
            directFileEntries = directEntries,
            ghostUris = ghostUris
        )
    }

    /**
     * Permanently deletes [entries] (typically `MEDIA_TYPE_NONE = 0` trashed rows that
     * `MediaStore.createDeleteRequest` rejects with `Invalid Uri`) from disk and `MediaStore.Files`.
     * Returns all URI strings to remove from Room DB.
     */
    fun deleteDirectEntries(context: Context, entries: List<DirectMediaEntry>): List<String> {
        if (entries.isEmpty()) return emptyList()
        val deletedDbUris = LinkedHashSet<String>()
        for (entry in entries) {
            var fileGone = false
            if (entry.filePath.isNotBlank()) {
                try {
                    val file = File(entry.filePath)
                    fileGone = !file.exists() || file.delete()
                } catch (e: Exception) {
                    Log.w(TAG, "Direct file delete failed for ${entry.filePath}: ${e.message}")
                }
            }
            var rowDeleted = false
            try {
                rowDeleted = context.contentResolver.delete(entry.filesUri, null, null) > 0
            } catch (e: Exception) {
                Log.w(TAG, "Direct MediaStore.Files delete failed for ${entry.filesUri}: ${e.message}")
            }
            if (fileGone && entry.filePath.isNotBlank()) {
                try {
                    MediaScannerConnection.scanFile(context, arrayOf(entry.filePath), null, null)
                } catch (e: Exception) { android.util.Log.w("MediaUriUtils", "Non-fatal failure", e) }
            }
            if (fileGone || rowDeleted) {
                deletedDbUris.add(entry.originalUri.toString())
                deletedDbUris.add(normalizeUriString(entry.originalUri.toString()))
                deletedDbUris.add(entry.filesUri.toString())
            }
        }
        return deletedDbUris.toList()
    }

    /**
     * Restores [entries] (typically `MEDIA_TYPE_NONE = 0` trashed rows) out of Trash by clearing
     * `IS_TRASHED` or renaming `.trashed-<ts>-<name>` back to `<name>` and scanning.
     * Returns URI strings of successfully restored entries.
     */
    fun restoreDirectEntries(context: Context, entries: List<DirectMediaEntry>): List<String> {
        if (entries.isEmpty()) return emptyList()
        val restoredDbUris = LinkedHashSet<String>()
        for (entry in entries) {
            var restored = false
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_TRASHED, 0)
                }
                restored = context.contentResolver.update(entry.filesUri, values, null, null) > 0
            } catch (e: Exception) {
                Log.w(TAG, "Direct MediaStore.Files untrash failed for ${entry.filesUri}: ${e.message}")
            }
            if (!restored && entry.filePath.isNotBlank()) {
                try {
                    val src = File(entry.filePath)
                    val parent = src.parentFile
                    val restoredName = stripTrashedPrefix(src.name)
                    if (src.exists() && parent != null && !restoredName.isNullOrBlank()) {
                        var dest = File(parent, restoredName)
                        if (dest.exists()) {
                            val dot = restoredName.lastIndexOf('.')
                            val stem = if (dot > 0) restoredName.substring(0, dot) else restoredName
                            val ext = if (dot > 0) restoredName.substring(dot) else ""
                            dest = File(parent, "${stem}_restored_${System.currentTimeMillis()}$ext")
                        }
                        if (src.renameTo(dest)) {
                            restored = true
                            MediaScannerConnection.scanFile(
                                context,
                                arrayOf(src.absolutePath, dest.absolutePath),
                                null,
                                null
                            )
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Direct file rename restore failed for ${entry.filePath}: ${e.message}")
                }
            }
            if (restored) {
                restoredDbUris.add(entry.originalUri.toString())
                restoredDbUris.add(normalizeUriString(entry.originalUri.toString()))
                restoredDbUris.add(entry.filesUri.toString())
            }
        }
        return restoredDbUris.toList()
    }

    /**
     * Inspects a collection of URIs against Android MediaStore to partition them into:
     * - first: List<Uri> of verified, canonicalized IMAGE/VIDEO URIs safe for MediaStore batch requests.
     * - second: List<Uri> of ghost or non-MediaStore-requestable URIs.
     */
    fun validateAndSanitizeUris(context: Context, uris: Collection<Uri>): Pair<List<Uri>, List<Uri>> {
        val partition = partitionUrisForAction(context, uris)
        return Pair(
            partition.mediaStoreRequestUris,
            partition.ghostUris + partition.directFileEntries.map { it.originalUri }
        )
    }
}
