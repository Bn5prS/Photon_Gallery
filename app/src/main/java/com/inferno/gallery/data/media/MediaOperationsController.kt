package com.inferno.gallery.data.media

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.inferno.gallery.data.MediaUriUtils
import java.io.InputStream
import java.io.OutputStream

/**
 * Outcome of a MediaStore-backed mutation (trash, restore, delete, favorite, rename, move, copy, write).
 *
 * When the app holds `MANAGE_MEDIA` ([MediaStore.canManageMedia]), mutations execute directly via
 * [ContentResolver]. Otherwise, MediaStore system consent intents (`createTrashRequest`,
 * `createDeleteRequest`, `createWriteRequest`, `createFavoriteRequest`) are returned via [NeedsConsent].
 */
sealed interface MediaOpResult {
    data class Completed(
        val affectedUris: List<Uri>,
        val dbCleanupUris: List<String> = emptyList()
    ) : MediaOpResult

    data class NeedsConsent(
        val intentSender: IntentSender,
        val pendingUris: List<Uri>,
        val pendingDbUris: List<String> = emptyList(),
        val dbCleanupUris: List<String> = emptyList()
    ) : MediaOpResult

    data class NothingToDo(
        val dbCleanupUris: List<String> = emptyList()
    ) : MediaOpResult

    data class Failed(
        val message: String,
        val cause: Throwable? = null
    ) : MediaOpResult
}

internal interface MediaStoreGateway {
    fun canManageMedia(): Boolean
    fun partitionUris(uris: Collection<Uri>): MediaUriUtils.UriActionPartition
    fun normalizeUri(uri: Uri): Uri
    fun update(uri: Uri, values: ContentValues): Int
    fun delete(uri: Uri): Int
    fun collectionUri(isVideo: Boolean): Uri
    fun insert(collectionUri: Uri, values: ContentValues): Uri?
    fun queryDisplayInfo(uri: Uri): Pair<String?, String?>
    fun openInputStream(uri: Uri): InputStream?
    fun openOutputStream(uri: Uri): OutputStream?
    fun createTrashIntentSender(uris: List<Uri>, trashed: Boolean): IntentSender
    fun createDeleteIntentSender(uris: List<Uri>): IntentSender
    fun createWriteIntentSender(uris: List<Uri>): IntentSender
    fun createFavoriteIntentSender(uris: List<Uri>, favorite: Boolean): IntentSender
}

internal class AndroidMediaStoreGateway(private val context: Context) : MediaStoreGateway {
    private val resolver: ContentResolver = context.contentResolver

    override fun canManageMedia(): Boolean = MediaStore.canManageMedia(context)

    override fun partitionUris(uris: Collection<Uri>): MediaUriUtils.UriActionPartition =
        MediaUriUtils.partitionUrisForAction(context, uris)

    override fun normalizeUri(uri: Uri): Uri = MediaUriUtils.normalizeMediaUri(uri)

    override fun update(uri: Uri, values: ContentValues): Int =
        resolver.update(uri, values, null, null)

    override fun delete(uri: Uri): Int =
        resolver.delete(uri, null, null)

    override fun collectionUri(isVideo: Boolean): Uri =
        if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    override fun insert(collectionUri: Uri, values: ContentValues): Uri? =
        resolver.insert(collectionUri, values)

    override fun queryDisplayInfo(uri: Uri): Pair<String?, String?> {
        var displayName: String? = null
        var mimeType: String? = null
        resolver.query(
            uri,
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
        return displayName to mimeType
    }

    override fun openInputStream(uri: Uri): InputStream? = resolver.openInputStream(uri)

    override fun openOutputStream(uri: Uri): OutputStream? = resolver.openOutputStream(uri)

    override fun createTrashIntentSender(uris: List<Uri>, trashed: Boolean): IntentSender =
        MediaStore.createTrashRequest(resolver, uris, trashed).intentSender

    override fun createDeleteIntentSender(uris: List<Uri>): IntentSender =
        MediaStore.createDeleteRequest(resolver, uris).intentSender

    override fun createWriteIntentSender(uris: List<Uri>): IntentSender =
        MediaStore.createWriteRequest(resolver, uris).intentSender

    override fun createFavoriteIntentSender(uris: List<Uri>, favorite: Boolean): IntentSender =
        MediaStore.createFavoriteRequest(resolver, uris, favorite).intentSender
}

/**
 * Single entry point for all native Android MediaStore mutations.
 * Never mutates shared media via raw `File.delete()` or `File.renameTo()`.
 */
class MediaOperationsController internal constructor(
    private val gateway: MediaStoreGateway
) {
    constructor(context: Context) : this(AndroidMediaStoreGateway(context.applicationContext))

    fun canManageMedia(): Boolean = gateway.canManageMedia()

    fun trash(uris: Collection<Uri>, trashed: Boolean): MediaOpResult {
        if (uris.isEmpty()) return MediaOpResult.NothingToDo()
        return runCatching {
            val partition = gateway.partitionUris(uris)
            val cleanup = collectGhostStrings(partition.ghostUris).toMutableSet()

            if (!trashed && partition.directFileEntries.isNotEmpty()) {
                val restoreValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_TRASHED, 0)
                }
                for (entry in partition.directFileEntries) {
                    runCatching {
                        if (gateway.update(entry.filesUri, restoreValues) > 0) {
                            cleanup.add(entry.originalUri.toString())
                            cleanup.add(MediaUriUtils.normalizeUriString(entry.originalUri.toString()))
                            cleanup.add(entry.filesUri.toString())
                        }
                    }
                }
            }

            val validUris = partition.mediaStoreRequestUris
            if (validUris.isEmpty()) {
                return@runCatching if (cleanup.isEmpty()) {
                    MediaOpResult.NothingToDo()
                } else {
                    MediaOpResult.Completed(emptyList(), cleanup.toList())
                }
            }

            val pendingDbUris = partition.requestDbUriStrings.ifEmpty { validUris.map { it.toString() } }
            if (gateway.canManageMedia()) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_TRASHED, if (trashed) 1 else 0)
                }
                val succeeded = mutableListOf<Uri>()
                val needsConsent = mutableListOf<Uri>()
                for (uri in validUris) {
                    try {
                        gateway.update(uri, values)
                        succeeded.add(uri)
                    } catch (_: SecurityException) {
                        needsConsent.add(uri)
                    }
                }
                if (needsConsent.isEmpty()) {
                    return@runCatching MediaOpResult.Completed(succeeded, cleanup.toList())
                }
                val sender = gateway.createTrashIntentSender(needsConsent, trashed)
                return@runCatching MediaOpResult.NeedsConsent(
                    intentSender = sender,
                    pendingUris = needsConsent,
                    pendingDbUris = pendingDbUris,
                    dbCleanupUris = cleanup.toList()
                )
            }

            val sender = gateway.createTrashIntentSender(validUris, trashed)
            MediaOpResult.NeedsConsent(
                intentSender = sender,
                pendingUris = validUris,
                pendingDbUris = pendingDbUris,
                dbCleanupUris = cleanup.toList()
            )
        }.getOrElse { e ->
            MediaOpResult.Failed(e.message ?: "Trash request failed", e)
        }
    }

    fun deletePermanently(uris: Collection<Uri>): MediaOpResult {
        if (uris.isEmpty()) return MediaOpResult.NothingToDo()
        return runCatching {
            val partition = gateway.partitionUris(uris)
            val cleanup = collectGhostStrings(partition.ghostUris).toMutableSet()

            for (entry in partition.directFileEntries) {
                val deleted = runCatching { gateway.delete(entry.filesUri) > 0 }.getOrDefault(false)
                if (deleted) {
                    cleanup.add(entry.originalUri.toString())
                    cleanup.add(MediaUriUtils.normalizeUriString(entry.originalUri.toString()))
                    cleanup.add(entry.filesUri.toString())
                }
            }

            val validUris = partition.mediaStoreRequestUris
            if (validUris.isEmpty()) {
                return@runCatching MediaOpResult.NothingToDo(cleanup.toList())
            }

            val pendingDbUris = partition.requestDbUriStrings.ifEmpty { validUris.map { it.toString() } }
            if (gateway.canManageMedia()) {
                val succeeded = mutableListOf<Uri>()
                val needsConsent = mutableListOf<Uri>()
                for (uri in validUris) {
                    try {
                        gateway.delete(uri)
                        succeeded.add(uri)
                    } catch (_: SecurityException) {
                        needsConsent.add(uri)
                    }
                }
                if (needsConsent.isEmpty()) {
                    return@runCatching MediaOpResult.Completed(succeeded, cleanup.toList())
                }
                val sender = gateway.createDeleteIntentSender(needsConsent)
                return@runCatching MediaOpResult.NeedsConsent(
                    intentSender = sender,
                    pendingUris = needsConsent,
                    pendingDbUris = pendingDbUris,
                    dbCleanupUris = cleanup.toList()
                )
            }

            val sender = gateway.createDeleteIntentSender(validUris)
            MediaOpResult.NeedsConsent(
                intentSender = sender,
                pendingUris = validUris,
                pendingDbUris = pendingDbUris,
                dbCleanupUris = cleanup.toList()
            )
        }.getOrElse { e ->
            MediaOpResult.Failed(e.message ?: "Delete request failed", e)
        }
    }

    fun setFavorite(uris: Collection<Uri>, favorite: Boolean): MediaOpResult {
        if (uris.isEmpty()) return MediaOpResult.NothingToDo()
        return runCatching {
            val partition = gateway.partitionUris(uris)
            val validUris = partition.mediaStoreRequestUris
            if (validUris.isEmpty()) {
                return@runCatching MediaOpResult.NothingToDo(collectGhostStrings(partition.ghostUris))
            }

            if (gateway.canManageMedia()) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_FAVORITE, if (favorite) 1 else 0)
                }
                val succeeded = mutableListOf<Uri>()
                val needsConsent = mutableListOf<Uri>()
                for (uri in validUris) {
                    try {
                        gateway.update(uri, values)
                        succeeded.add(uri)
                    } catch (_: SecurityException) {
                        needsConsent.add(uri)
                    }
                }
                if (needsConsent.isEmpty()) {
                    return@runCatching MediaOpResult.Completed(succeeded)
                }
                return@runCatching MediaOpResult.NeedsConsent(
                    intentSender = gateway.createFavoriteIntentSender(needsConsent, favorite),
                    pendingUris = needsConsent
                )
            }

            MediaOpResult.NeedsConsent(
                intentSender = gateway.createFavoriteIntentSender(validUris, favorite),
                pendingUris = validUris
            )
        }.getOrElse { e ->
            MediaOpResult.Failed(e.message ?: "Favorite request failed", e)
        }
    }

    fun requestWrite(uris: Collection<Uri>): MediaOpResult {
        if (uris.isEmpty()) return MediaOpResult.NothingToDo()
        return runCatching {
            val partition = gateway.partitionUris(uris)
            val validUris = partition.mediaStoreRequestUris
            if (validUris.isEmpty()) {
                return@runCatching MediaOpResult.NothingToDo(collectGhostStrings(partition.ghostUris))
            }
            if (gateway.canManageMedia()) {
                MediaOpResult.Completed(validUris)
            } else {
                MediaOpResult.NeedsConsent(
                    intentSender = gateway.createWriteIntentSender(validUris),
                    pendingUris = validUris
                )
            }
        }.getOrElse { e ->
            MediaOpResult.Failed(e.message ?: "Write request failed", e)
        }
    }

    fun rename(uri: Uri, newDisplayName: String): MediaOpResult {
        val normUri = gateway.normalizeUri(uri)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
        }
        return try {
            val rows = gateway.update(normUri, values)
            if (rows > 0) {
                MediaOpResult.Completed(listOf(normUri))
            } else {
                MediaOpResult.NothingToDo()
            }
        } catch (_: SecurityException) {
            runCatching {
                MediaOpResult.NeedsConsent(
                    intentSender = gateway.createWriteIntentSender(listOf(normUri)),
                    pendingUris = listOf(normUri)
                )
            }.getOrElse { e ->
                MediaOpResult.Failed(e.message ?: "Rename consent request failed", e)
            }
        } catch (e: Exception) {
            MediaOpResult.Failed(e.message ?: "Rename failed", e)
        }
    }

    fun move(uris: Collection<Uri>, targetRelativePath: String): MediaOpResult {
        if (uris.isEmpty()) return MediaOpResult.NothingToDo()
        return runCatching {
            val normalizedPath = normalizeRelativePath(targetRelativePath)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.RELATIVE_PATH, normalizedPath)
            }
            val moved = mutableListOf<Uri>()
            val needsConsent = mutableListOf<Uri>()
            for (rawUri in uris) {
                val uri = gateway.normalizeUri(rawUri)
                try {
                    if (gateway.update(uri, values) > 0) {
                        moved.add(uri)
                    }
                } catch (_: SecurityException) {
                    needsConsent.add(uri)
                }
            }
            if (needsConsent.isEmpty()) {
                MediaOpResult.Completed(moved)
            } else {
                MediaOpResult.NeedsConsent(
                    intentSender = gateway.createWriteIntentSender(needsConsent),
                    pendingUris = needsConsent
                )
            }
        }.getOrElse { e ->
            MediaOpResult.Failed(e.message ?: "Move failed", e)
        }
    }

    fun copy(uris: Collection<Uri>, targetRelativePath: String): MediaOpResult {
        if (uris.isEmpty()) return MediaOpResult.NothingToDo()
        return runCatching {
            val normalizedPath = normalizeRelativePath(targetRelativePath)
            val created = mutableListOf<Uri>()
            for (rawUri in uris) {
                val srcUri = gateway.normalizeUri(rawUri)
                if (srcUri.scheme != ContentResolver.SCHEME_CONTENT) continue
                val (rawName, rawMime) = gateway.queryDisplayInfo(srcUri)
                val displayName = rawName ?: "copied_media_${System.currentTimeMillis()}"
                val mimeType = rawMime ?: "image/jpeg"
                val baseUri = gateway.collectionUri(mimeType.startsWith("video/"))
                val insertValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, normalizedPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val newUri = gateway.insert(baseUri, insertValues) ?: continue
                try {
                    val copied = gateway.openInputStream(srcUri)?.use { input ->
                        gateway.openOutputStream(newUri)?.use { output ->
                            input.copyTo(output)
                            true
                        } ?: false
                    } ?: false
                    if (copied) {
                        gateway.update(
                            newUri,
                            ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                        )
                        created.add(newUri)
                    } else {
                        gateway.delete(newUri)
                    }
                } catch (e: Exception) {
                    runCatching { gateway.delete(newUri) }
                    throw e
                }
            }
            MediaOpResult.Completed(created)
        }.getOrElse { e ->
            MediaOpResult.Failed(e.message ?: "Copy failed", e)
        }
    }

    companion object {
        fun albumRelativePath(bucketName: String): String =
            "${Environment.DIRECTORY_PICTURES}/$bucketName"

        fun toRelativePath(directoryPath: String): String {
            val externalRoot = runCatching {
                Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
            }.getOrNull()
            val trimmed = directoryPath.trim()
            val relative = if (!externalRoot.isNullOrEmpty() && trimmed.startsWith("$externalRoot/")) {
                trimmed.removePrefix("$externalRoot/")
            } else {
                trimmed.trimStart('/')
            }
            return normalizeRelativePath(relative)
        }

        internal fun normalizeRelativePath(path: String): String {
            val cleaned = path.trim().trim('/')
            return if (cleaned.isEmpty()) Environment.DIRECTORY_PICTURES else "$cleaned/"
        }

        private fun collectGhostStrings(ghostUris: List<Uri>): List<String> =
            ghostUris.flatMap {
                listOf(it.toString(), MediaUriUtils.normalizeUriString(it.toString()))
            }.distinct()
    }
}
