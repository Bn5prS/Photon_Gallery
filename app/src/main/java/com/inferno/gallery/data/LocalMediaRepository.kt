package com.inferno.gallery.data

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MediaData(
    val id: Long,
    val uri: Uri,
    val bucketName: String,
    val dateAdded: Long,
    val size: Long,
    val name: String,
    val dateModified: Long,
    val path: String,
    val isVideo: Boolean = false,
    val durationMs: Long? = null
)



/**
 * Repository that queries the device's MediaStore for locally stored images.
 *
 * All queries run on [Dispatchers.IO] to keep the UI thread free
 * (per GEMINI.md rule §4 — Background Data/AI isolation).
 */
class LocalMediaRepository(
    private val contentResolver: ContentResolver,
    private val appPackageName: String? = null
) {
    internal enum class TrashedUriKind {
        IMAGE,
        VIDEO,
        FILE
    }

    internal data class TrashedDecision(
        val isVideo: Boolean,
        val uriKind: TrashedUriKind
    )

    companion object {
        /**
         * Picks the display date: DATE_TAKEN, then a date in the filename, then the EXIF date,
         * then DATE_MODIFIED, then DATE_ADDED (same order as before).
         * Before opening the file for EXIF, [cached] may supply the date already stored
         * for this unchanged file; the file is opened only when there is none.
         */
        internal fun resolveDateAdded(
            dateTakenSec: Long,
            parsedFilenameDate: Long?,
            hasPath: Boolean,
            rawDateModified: Long,
            rawDateAdded: Long,
            cached: () -> Long?,
            exif: () -> Long?
        ): Long {
            if (dateTakenSec > 0) return dateTakenSec
            if (parsedFilenameDate != null && parsedFilenameDate > 0) return parsedFilenameDate
            if (parsedFilenameDate == null && hasPath) {
                cached()?.let { return it }
                val exifDate = exif()
                if (exifDate != null && exifDate > 0) return exifDate
            }
            return if (rawDateModified > 0) rawDateModified else rawDateAdded
        }

        internal val IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif",
            "dng", "raw", "cr2", "nef", "arw", "orf", "raf", "rw2", "pef", "srw"
        )
        internal val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "webm", "3gp", "mov", "avi", "m4v", "ts", "flv"
        )

        /**
         * Builds the base SQL selection for [getImagesListForSync].
         * When [folderName] is null (all-media sync), includes `IS_TRASHED = 1` rows even if
         * an OEM MediaProvider reset `MEDIA_TYPE` to `0`.
         */
        internal fun buildMediaSyncSelection(folderName: String?): String? {
            val baseSelection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}, ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
            return when {
                folderName == "Trash" -> null // Don't filter by MEDIA_TYPE because trashed files often have MEDIA_TYPE reset to 0 in MediaStore.Files
                folderName == BucketNames.FAVORITES || folderName == "Favorites" -> "$baseSelection AND ${MediaStore.MediaColumns.IS_FAVORITE} = 1"
                folderName != null -> "$baseSelection AND ${MediaStore.Images.Media.BUCKET_DISPLAY_NAME} = ?"
                else -> "($baseSelection OR ${MediaStore.MediaColumns.IS_TRASHED} = 1)"
            }
        }

        /**
         * Determines whether a trashed MediaStore.Files row is a gallery video (`true`),
         * gallery image (`false`), or non-media file (`null`, e.g. PDF/APK/audio/.nomedia).
         * Needed because OEM MediaProviders often reset MEDIA_TYPE to 0 when trashing files.
         */
        internal fun classifyTrashedMedia(
            mediaType: Int,
            mimeType: String?,
            name: String,
            path: String
        ): Boolean? {
            if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO) return true
            if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE) return false
            if (mediaType != MediaStore.Files.FileColumns.MEDIA_TYPE_NONE) return null

            val normalizedMime = mimeType?.lowercase()?.trim().orEmpty()
            if (normalizedMime.startsWith("video/")) return true
            if (normalizedMime.startsWith("image/")) return false

            val candidate = if (name.contains('.')) name else path.substringAfterLast('/', "")
            val ext = candidate.substringAfterLast('.', "").lowercase()
            return when (ext) {
                in VIDEO_EXTENSIONS -> true
                in IMAGE_EXTENSIONS -> false
                else -> null
            }
        }

        /**
         * Decides whether a MediaStore trashed row is a real, readable, actionable gallery item
         * and which URI table (`images`, `video`, or `file`) actually resolves it in MediaProvider.
         *
         * Prevents ghost/blank Trash entries caused by:
         * - `IS_PENDING = 1` incomplete writes
         * - `.nomedia` / hidden parent folders (e.g. WhatsApp `.Statuses`, `.thumbnails`, caches)
         * - Dead 0-byte or missing-on-disk orphan MediaStore rows
         * - `MEDIA_TYPE = 0` rows owned by other apps without All-Files access (which cannot be
         *   decoded via `images/media/<id>` and are rejected by `MediaStore.createDeleteRequest`
         *   with `IllegalArgumentException: Invalid Uri`).
         */
        internal fun decideTrashedEntry(
            mediaType: Int,
            mimeType: String?,
            name: String,
            path: String,
            isPending: Int,
            size: Long,
            ownerPackage: String?,
            appPackage: String?,
            hasAllFilesAccess: Boolean,
            showHiddenAlbums: Boolean,
            isDirHidden: (String) -> Boolean,
            fileExistsNonEmpty: (String) -> Boolean,
            uriReadable: (TrashedUriKind) -> Boolean
        ): TrashedDecision? {
            if (isPending == 1) return null
            val isVideo = classifyTrashedMedia(mediaType, mimeType, name, path) ?: return null
            if (!showHiddenAlbums && path.isNotBlank() && isDirHidden(path)) return null

            val uriKind = when (mediaType) {
                MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> TrashedUriKind.VIDEO
                MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> TrashedUriKind.IMAGE
                MediaStore.Files.FileColumns.MEDIA_TYPE_NONE -> TrashedUriKind.FILE
                else -> return null
            }

            if (uriKind == TrashedUriKind.FILE) {
                val accessibleOnDisk = hasAllFilesAccess && path.isNotBlank() && fileExistsNonEmpty(path)
                val fallbackKind = if (isVideo) TrashedUriKind.VIDEO else TrashedUriKind.IMAGE
                val resolvedKind = when {
                    accessibleOnDisk -> TrashedUriKind.FILE
                    size > 0L && uriReadable(TrashedUriKind.FILE) -> TrashedUriKind.FILE
                    size > 0L && uriReadable(fallbackKind) -> fallbackKind
                    else -> return null
                }
                return TrashedDecision(isVideo = isVideo, uriKind = resolvedKind)
            } else {
                if (hasAllFilesAccess && path.isNotBlank()) {
                    if (!fileExistsNonEmpty(path)) return null
                } else {
                    if (size <= 0L) return null
                    if (!uriReadable(uriKind)) return null
                }
                return TrashedDecision(isVideo = isVideo, uriKind = uriKind)
            }
        }
    }

    private fun hasAllFilesAccess(): Boolean = try {
        Environment.isExternalStorageManager()
    } catch (_: Throwable) {
        false
    }

    private fun buildMediaUri(id: Long, volumeName: String?, uriKind: TrashedUriKind): Uri {
        val isSecondaryVolume = MediaUriUtils.isSecondaryVolume(volumeName)
        val baseUri = when (uriKind) {
            TrashedUriKind.FILE -> MediaStore.Files.getContentUri(if (isSecondaryVolume) volumeName!! else "external")
            TrashedUriKind.VIDEO -> if (isSecondaryVolume) MediaStore.Video.Media.getContentUri(volumeName!!) else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            TrashedUriKind.IMAGE -> if (isSecondaryVolume) MediaStore.Images.Media.getContentUri(volumeName!!) else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        return ContentUris.withAppendedId(baseUri, id)
    }

    private fun isTrashedFilePresentOnDisk(path: String, displayName: String): Boolean {
        if (isFileExistsNonEmpty(path)) return true
        val file = File(path)
        val fileName = file.name
        if (fileName.startsWith(".trashed-")) return false
        val parent = file.parentFile ?: return false
        val expectedNames = setOf(fileName, displayName).filter { it.isNotBlank() }
        if (expectedNames.isEmpty()) return false
        return try {
            parent.listFiles()?.any { sibling ->
                sibling.isFile &&
                    sibling.length() > 0L &&
                    sibling.name.startsWith(".trashed-") &&
                    expectedNames.any { expected -> sibling.name.endsWith("-$expected") }
            } == true
        } catch (_: Exception) {
            false
        }
    }

    private fun isUriReadable(uri: Uri): Boolean {
        return try {
            contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length != 0L
            } == true
        } catch (_: Exception) {
            false
        }
    }

    private fun isFileExistsNonEmpty(path: String): Boolean {
        return try {
            val file = File(path)
            file.exists() && file.isFile && file.length() > 0L
        } catch (_: Exception) {
            false
        }
    }

    fun observeImages(folderName: String? = null): Flow<List<MediaData>> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                launch { trySend(getImagesListForSync(folderName)) }
            }
        }
        contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, observer)
        trySend(getImagesListForSync(folderName))
        awaitClose { contentResolver.unregisterContentObserver(observer) }
    }

    suspend fun getImagesListForSync(
        folderName: String? = null,
        lastGeneration: Long? = null,
        // Date already known for an unchanged file (id, path, dateModified, size) -> dateAdded.
        // Lets a full re-read skip opening thousands of files just to read their EXIF date again.
        knownDateAdded: ((Long, String, Long, Long) -> Long?)? = null,
        // False for the first-run import, so the grid fills in seconds; dates from inside
        // the files are read afterwards by a background full sync (KEY_EXIF_PENDING).
        readExif: Boolean = true,
        showHiddenAlbums: Boolean = false
    ): List<MediaData> = withContext(Dispatchers.IO) {
        val images = mutableListOf<MediaData>()
        val allFilesAccess = hasAllFilesAccess()
        val noMediaCache = HashMap<String, Boolean>()

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.DATA,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.IS_TRASHED,
            MediaStore.MediaColumns.IS_PENDING,
            MediaStore.MediaColumns.IS_FAVORITE,
            MediaStore.MediaColumns.OWNER_PACKAGE_NAME,
            MediaStore.MediaColumns.VOLUME_NAME
        )

        val isTrashRequest = folderName == "Trash"
        val isFavoritesRequest = folderName == BucketNames.FAVORITES || folderName == "Favorites"
        val isAllRequest = folderName == null

        var selection = buildMediaSyncSelection(folderName)
        
        val selectionArgsList = mutableListOf<String>()
        if (folderName != null && !isTrashRequest && !isFavoritesRequest) {
            selectionArgsList.add(folderName)
        }

        if (lastGeneration != null && lastGeneration > 0) {
            val genClause = "(${MediaStore.MediaColumns.GENERATION_ADDED} > ? OR ${MediaStore.MediaColumns.GENERATION_MODIFIED} > ?)"
            selection = if (selection.isNullOrBlank()) genClause else "$selection AND $genClause"
            selectionArgsList.add(lastGeneration.toString())
            selectionArgsList.add(lastGeneration.toString())
        }
        
        val selectionArgs = if (selectionArgsList.isEmpty()) null else selectionArgsList.toTypedArray()

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        val bundle = android.os.Bundle().apply {
            val matchTrashed = when {
                isTrashRequest -> MediaStore.MATCH_ONLY
                isAllRequest -> 1 // MATCH_INCLUDE
                else -> MediaStore.MATCH_EXCLUDE
            }
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, matchTrashed)
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
        }

        try {
            contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                projection,
                bundle,
                null
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val bucketColumn = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val dateAddedColumn = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val dateTakenColumn = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val sizeColumn = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val nameColumn = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val dateModifiedColumn = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val pathColumn = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val mediaTypeColumn = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
                val mimeTypeColumn = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val durationColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
                val isTrashedColumn = cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                val isPendingColumn = cursor.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                val ownerPackageColumn = cursor.getColumnIndex(MediaStore.MediaColumns.OWNER_PACKAGE_NAME)
                val volumeColumn = cursor.getColumnIndex(MediaStore.MediaColumns.VOLUME_NAME)

                if (idColumn < 0) return@use

                while (cursor.moveToNext()) {
                    val isPending = if (isPendingColumn >= 0) cursor.getInt(isPendingColumn) else 0
                    if (isPending == 1) continue

                    val id = cursor.getLong(idColumn)
                    val isTrashed = if (isTrashedColumn >= 0) cursor.getInt(isTrashedColumn) == 1 else false
                    val bucketName = if (isTrashed || isTrashRequest) "Trash" else ((if (bucketColumn >= 0) cursor.getString(bucketColumn) else null) ?: "Unknown")
                    val rawDateAdded = if (dateAddedColumn >= 0) cursor.getLong(dateAddedColumn) else 0L
                    val dateTakenMs = if (dateTakenColumn >= 0) cursor.getLong(dateTakenColumn) else 0L
                    val dateTakenSec = if (dateTakenMs > 0) dateTakenMs / 1000L else 0L
                    val rawDateModified = if (dateModifiedColumn >= 0) cursor.getLong(dateModifiedColumn) else 0L
                    val size = if (sizeColumn >= 0) cursor.getLong(sizeColumn) else 0L
                    val name = (if (nameColumn >= 0) cursor.getString(nameColumn) else null) ?: "Unknown"
                    val path = (if (pathColumn >= 0) cursor.getString(pathColumn) else null) ?: ""
                    val mediaType = if (mediaTypeColumn >= 0) cursor.getInt(mediaTypeColumn) else 0
                    val mimeType = if (mimeTypeColumn >= 0) cursor.getString(mimeTypeColumn) else null
                    val ownerPackage = if (ownerPackageColumn >= 0) cursor.getString(ownerPackageColumn) else null
                    val volumeName = if (volumeColumn >= 0) cursor.getString(volumeColumn) else null

                    val isVideo: Boolean
                    val uriKind: TrashedUriKind
                    if (isTrashRequest || isTrashed) {
                        val decision = decideTrashedEntry(
                            mediaType = mediaType,
                            mimeType = mimeType,
                            name = name,
                            path = path,
                            isPending = isPending,
                            size = size,
                            ownerPackage = ownerPackage,
                            appPackage = appPackageName,
                            hasAllFilesAccess = allFilesAccess,
                            showHiddenAlbums = showHiddenAlbums,
                            isDirHidden = { p -> NoMediaUtils.isDirectoryHiddenByNoMedia(File(p).parentFile, noMediaCache) },
                            fileExistsNonEmpty = { p -> isTrashedFilePresentOnDisk(p, name) },
                            uriReadable = { kind -> isUriReadable(buildMediaUri(id, volumeName, kind)) }
                        ) ?: continue
                        isVideo = decision.isVideo
                        uriKind = decision.uriKind
                    } else {
                        isVideo = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                        uriKind = if (isVideo) TrashedUriKind.VIDEO else TrashedUriKind.IMAGE
                    }

                    val dateModified = if (rawDateModified > 0) rawDateModified else rawDateAdded
                    val parsedFilenameDate = if (dateTakenSec <= 0) FilenameDateParser.parseDateFromFilename(name) else null
                    val dateAdded = resolveDateAdded(
                        dateTakenSec = dateTakenSec,
                        parsedFilenameDate = parsedFilenameDate,
                        hasPath = path.isNotBlank(),
                        rawDateModified = rawDateModified,
                        rawDateAdded = rawDateAdded,
                        cached = { knownDateAdded?.invoke(id, path, dateModified, size) },
                        exif = { if (readExif) FilenameDateParser.extractExifDate(path) else null }
                    )

                    var durationMs: Long? = null
                    if (durationColumn >= 0) {
                        val durationStr = cursor.getString(durationColumn)
                        durationMs = durationStr?.toLongOrNull()
                    }

                    val uri = buildMediaUri(id, volumeName, uriKind)
                    images.add(MediaData(id, uri, bucketName, dateAdded, size, name, dateModified, path, isVideo, durationMs))
                }
            }
        } catch (e: SecurityException) {
            // Permissions revoked or restricted
        }

        images.sortByDescending { it.dateAdded }

        images
    }

    /**
     * Returns all active (non-trashed, non-pending) image & video IDs in MediaStore.
     * Trashed IDs are returned separately by [getTrashedMediaIds] after ghost/hidden validation.
     */
    suspend fun getAllMediaIds(): Set<Long> = withContext(Dispatchers.IO) {
        val ids = mutableSetOf<Long>()
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}, ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}) AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        
        val bundle = android.os.Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
        }

        try {
            contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                projection,
                bundle,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                if (idCol >= 0) {
                    while (cursor.moveToNext()) {
                        ids.add(cursor.getLong(idCol))
                    }
                }
            }
        } catch (e: SecurityException) {
            // Permissions revoked or restricted
        }
        ids
    }

    suspend fun getTrashedMediaIds(showHiddenAlbums: Boolean = false): Set<Long> = withContext(Dispatchers.IO) {
        val ids = mutableSetOf<Long>()
        val seenIds = HashSet<Long>()
        val allFilesAccess = hasAllFilesAccess()
        val noMediaCache = HashMap<String, Boolean>()
        val bundle = android.os.Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }

        val commonProjection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.IS_PENDING,
            MediaStore.MediaColumns.OWNER_PACKAGE_NAME,
            MediaStore.MediaColumns.VOLUME_NAME
        )
        val filesProjection = commonProjection + MediaStore.Files.FileColumns.MEDIA_TYPE

        fun queryTrashTable(tableUri: Uri, projection: Array<String>, defaultMediaType: Int) {
            try {
                contentResolver.query(tableUri, projection, bundle, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    val mediaTypeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
                    val mimeTypeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                    val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    val isPendingCol = cursor.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                    val ownerCol = cursor.getColumnIndex(MediaStore.MediaColumns.OWNER_PACKAGE_NAME)
                    val volumeCol = cursor.getColumnIndex(MediaStore.MediaColumns.VOLUME_NAME)
                    if (idCol < 0) return@use

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        if (!seenIds.add(id)) continue

                        val mediaType = if (mediaTypeCol >= 0) cursor.getInt(mediaTypeCol) else defaultMediaType
                        val mimeType = if (mimeTypeCol >= 0) cursor.getString(mimeTypeCol) else null
                        val name = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: ""
                        val path = (if (dataCol >= 0) cursor.getString(dataCol) else null) ?: ""
                        val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                        val isPending = if (isPendingCol >= 0) cursor.getInt(isPendingCol) else 0
                        val ownerPackage = if (ownerCol >= 0) cursor.getString(ownerCol) else null
                        val volumeName = if (volumeCol >= 0) cursor.getString(volumeCol) else null

                        val decision = decideTrashedEntry(
                            mediaType = mediaType,
                            mimeType = mimeType,
                            name = name,
                            path = path,
                            isPending = isPending,
                            size = size,
                            ownerPackage = ownerPackage,
                            appPackage = appPackageName,
                            hasAllFilesAccess = allFilesAccess,
                            showHiddenAlbums = showHiddenAlbums,
                            isDirHidden = { p -> NoMediaUtils.isDirectoryHiddenByNoMedia(File(p).parentFile, noMediaCache) },
                            fileExistsNonEmpty = { p -> isTrashedFilePresentOnDisk(p, name) },
                            uriReadable = { kind -> isUriReadable(buildMediaUri(id, volumeName, kind)) }
                        )
                        if (decision != null) {
                            ids.add(id)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("LocalMediaRepository", "Failed querying trash table $tableUri: ${e.message}")
            }
        }

        // Query Images and Video views first (authoritative MEDIA_TYPE_IMAGE/VIDEO rows),
        // then Files table to cover OEMs that reset MEDIA_TYPE to 0 on trash while filtering ghosts.
        queryTrashTable(
            MediaStore.Images.Media.getContentUri("external"),
            commonProjection,
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
        )
        queryTrashTable(
            MediaStore.Video.Media.getContentUri("external"),
            commonProjection,
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
        )
        queryTrashTable(
            MediaStore.Files.getContentUri("external"),
            filesProjection,
            MediaStore.Files.FileColumns.MEDIA_TYPE_NONE
        )

        ids
    }
}
