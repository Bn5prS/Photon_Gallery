package com.inferno.gallery.ui.utils

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.inferno.gallery.ui.GalleryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ExifStripperHelper {

    sealed class StripResult {
        data class Success(val newUri: Uri?, val isCopy: Boolean) : StripResult()
        data class Error(val message: String, val cause: Throwable? = null) : StripResult()
    }

    private data class PreparedStrip(
        val tempRaw: File,
        val tempClean: File,
        val mimeType: String
    )

    internal fun isValidStrippedOutput(stripped: Boolean, cleanFile: File): Boolean {
        return stripped && cleanFile.exists() && cleanFile.length() > 0L
    }

    private fun prepareStrippedTempFile(
        context: Context,
        item: GalleryItem
    ): Pair<PreparedStrip?, StripResult.Error?> {
        val tempRaw = try {
            File.createTempFile("raw_strip_", ".tmp", context.cacheDir)
        } catch (e: Exception) {
            return null to StripResult.Error("Failed to allocate cache storage for stripping", e)
        }
        val tempClean = try {
            File.createTempFile("clean_strip_", ".tmp", context.cacheDir)
        } catch (e: Exception) {
            tempRaw.delete()
            return null to StripResult.Error("Failed to allocate cache storage for stripping", e)
        }

        val inputCopied = copyUriToFile(context, item.uri, tempRaw)
        if (!inputCopied || tempRaw.length() == 0L) {
            tempRaw.delete()
            tempClean.delete()
            return null to StripResult.Error("Failed to read image content from storage")
        }

        val mimeType = resolveMimeType(context, item)
        val stripped = MetadataStripper.strip(tempRaw, tempClean, mimeType)
        if (!isValidStrippedOutput(stripped, tempClean)) {
            tempRaw.delete()
            tempClean.delete()
            return null to StripResult.Error("Metadata stripping is not supported for this file format ($mimeType)")
        }

        return PreparedStrip(tempRaw = tempRaw, tempClean = tempClean, mimeType = mimeType) to null
    }

    /**
     * Generates a clean filename appending `_no_exif` before the extension.
     * E.g. "photo.jpg" -> "photo_no_exif.jpg"
     */
    fun generateCleanFilename(originalName: String): String {
        val clean = originalName.trim()
        if (clean.isBlank()) return "photo_no_exif.jpg"
        return if (clean.contains(".")) {
            val baseName = clean.substringBeforeLast(".")
            val ext = clean.substringAfterLast(".")
            "${baseName}_no_exif.${ext}"
        } else {
            "${clean}_no_exif.jpg"
        }
    }

    /**
     * Strips all metadata from the given [item] and writes the result to a new copy
     * in the same relative directory (or fallback to Pictures/Photon).
     */
    suspend fun stripSaveCopy(context: Context, item: GalleryItem): StripResult = withContext(Dispatchers.IO) {
        val (prepared, prepError) = prepareStrippedTempFile(context, item)
        if (prepared == null) {
            return@withContext prepError ?: StripResult.Error("Failed to strip metadata")
        }

        var committedUri: Uri? = null
        var isCommitted = false
        try {
            // Determine destination relative path and name
            val newDisplayName = generateCleanFilename(item.name.ifBlank { "photo.jpg" })
            val relativePath = resolveRelativePath(context, item)

            // Insert new entry in MediaStore
            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, newDisplayName)
                put(MediaStore.Images.Media.MIME_TYPE, prepared.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val targetUri = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            ) ?: return@withContext StripResult.Error("Failed to create MediaStore entry for clean copy")
            committedUri = targetUri

            // Write sanitized bytes to the new URI (never fall back to tempRaw)
            val writeSuccess = context.contentResolver.openOutputStream(targetUri)?.use { out ->
                prepared.tempClean.inputStream().use { it.copyTo(out) }
                true
            } ?: false

            if (!writeSuccess) {
                runCatching { context.contentResolver.delete(targetUri, null, null) }
                committedUri = null
                return@withContext StripResult.Error("Failed to write sanitized image to storage")
            }

            // Clear pending state
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val updateValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                context.contentResolver.update(targetUri, updateValues, null, null)
            }
            isCommitted = true

            // Invalidate Coil caches and notify MediaScanner
            ImageCacheEvictor.evictMedia(context, targetUri)

            StripResult.Success(newUri = targetUri, isCopy = true)
        } catch (e: Exception) {
            if (!isCommitted) {
                committedUri?.let { orphanUri ->
                    runCatching { context.contentResolver.delete(orphanUri, null, null) }
                }
            }
            StripResult.Error("Failed to save clean copy: ${e.localizedMessage ?: "Unknown error"}", e)
        } finally {
            prepared.tempRaw.delete()
            prepared.tempClean.delete()
        }
    }

    /**
     * Strips all metadata from the given [item] and overwrites the original file in-place.
     */
    suspend fun stripOverwrite(context: Context, item: GalleryItem): StripResult = withContext(Dispatchers.IO) {
        val (prepared, prepError) = prepareStrippedTempFile(context, item)
        if (prepared == null) {
            return@withContext prepError ?: StripResult.Error("Failed to strip metadata")
        }

        try {
            // Overwrite original file
            val writeSuccess = if (item.uri.scheme == "file" || item.uri.scheme == null) {
                val file = File(item.uri.path ?: item.path)
                FileOutputStream(file).use { out ->
                    prepared.tempClean.inputStream().use { it.copyTo(out) }
                }
                true
            } else {
                context.contentResolver.openOutputStream(item.uri, "rwt")?.use { out ->
                    prepared.tempClean.inputStream().use { it.copyTo(out) }
                    true
                } ?: false
            }

            if (!writeSuccess) {
                return@withContext StripResult.Error("Failed to open output stream to overwrite original photo")
            }

            // Update DATE_MODIFIED in MediaStore
            if (item.uri.scheme == "content") {
                try {
                    val cv = ContentValues().apply {
                        put(MediaStore.Images.Media.DATE_MODIFIED, System.currentTimeMillis() / 1000)
                    }
                    context.contentResolver.update(item.uri, cv, null, null)
                } catch (_: Exception) {}
            }

            // Evict caches across Coil and rescan
            ImageCacheEvictor.evictMedia(context, item.uri, item.id)

            StripResult.Success(newUri = item.uri, isCopy = false)
        } catch (e: SecurityException) {
            StripResult.Error("Write permission denied for original photo", e)
        } catch (e: Exception) {
            StripResult.Error("Failed to overwrite photo: ${e.localizedMessage ?: "Unknown error"}", e)
        } finally {
            prepared.tempRaw.delete()
            prepared.tempClean.delete()
        }
    }

    private fun copyUriToFile(context: Context, uri: Uri, destFile: File): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
                true
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveMimeType(context: Context, item: GalleryItem): String {
        val resolverType = try { context.contentResolver.getType(item.uri) } catch (_: Exception) { null }
        if (!resolverType.isNullOrBlank()) return resolverType
        val lowerName = item.name.lowercase()
        return when {
            lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") -> "image/jpeg"
            lowerName.endsWith(".png") -> "image/png"
            lowerName.endsWith(".webp") -> "image/webp"
            lowerName.endsWith(".gif") -> "image/gif"
            lowerName.endsWith(".heic") -> "image/heic"
            lowerName.endsWith(".heif") -> "image/heif"
            lowerName.endsWith(".dng") -> "image/x-adobe-dng"
            lowerName.endsWith(".raw") || lowerName.endsWith(".cr2") || lowerName.endsWith(".nef") || lowerName.endsWith(".arw") -> "image/x-raw"
            lowerName.endsWith(".mp4") || lowerName.endsWith(".m4v") -> "video/mp4"
            lowerName.endsWith(".mov") -> "video/quicktime"
            lowerName.endsWith(".3gp") -> "video/3gpp"
            else -> "application/octet-stream"
        }
    }

    private fun resolveRelativePath(context: Context, item: GalleryItem): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val projection = arrayOf(MediaStore.MediaColumns.RELATIVE_PATH)
                context.contentResolver.query(item.uri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val path = cursor.getString(0)
                        if (!path.isNullOrBlank()) return path
                    }
                }
            } catch (_: Exception) {}
        }
        return Environment.DIRECTORY_PICTURES + "/Photon"
    }
}

