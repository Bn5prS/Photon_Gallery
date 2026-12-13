package com.inferno.gallery.data.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class GeneratedPreview(
    val file: File,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val qualityUsed: Int
)

/**
 * Pure quality-search math helper extracted for JVM unit testing.
 */
object PreviewQualityPlanner {
    /**
     * Binary-searches WebP quality in `[minQuality, maxQuality]` to produce a byte array
     * close to [targetBytes] (default ~100 KB) without exceeding it when avoidable.
     */
    fun searchQualityForTargetSize(
        targetBytes: Int,
        minQuality: Int = 25,
        maxQuality: Int = 92,
        maxIterations: Int = 5,
        encodeAtQuality: (Int) -> ByteArray
    ): Pair<Int, ByteArray> {
        val acceptableLow = (targetBytes * 94) / 100
        var low = minQuality
        var high = maxQuality

        // Smart first probe around typical WebP sweet spot (75) instead of always encoding min + max first
        val firstQ = 75.coerceIn(minQuality, maxQuality)
        val firstBytes = encodeAtQuality(firstQ)
        if (firstBytes.size in acceptableLow..targetBytes) {
            return firstQ to firstBytes
        }

        var bestQuality: Int
        var bestBytes: ByteArray
        if (firstBytes.size <= targetBytes) {
            bestQuality = firstQ
            bestBytes = firstBytes
            low = firstQ + 1
        } else {
            bestQuality = firstQ
            bestBytes = firstBytes
            high = firstQ - 1
        }

        var foundUnderTarget = firstBytes.size <= targetBytes
        var iterations = 0
        while (low <= high && iterations < maxIterations) {
            iterations++
            val mid = (low + high) ushr 1
            val encoded = encodeAtQuality(mid)
            if (encoded.size <= targetBytes) {
                bestQuality = mid
                bestBytes = encoded
                foundUnderTarget = true
                if (encoded.size >= acceptableLow) {
                    return bestQuality to bestBytes
                }
                low = mid + 1
            } else {
                if (!foundUnderTarget && encoded.size < bestBytes.size) {
                    bestQuality = mid
                    bestBytes = encoded
                }
                high = mid - 1
            }
        }

        // If every probe exceeded targetBytes, ensure we return minQuality as the guaranteed floor
        if (!foundUnderTarget && bestQuality != minQuality) {
            val minBytes = encodeAtQuality(minQuality)
            return minQuality to minBytes
        }
        return bestQuality to bestBytes
    }

    /**
     * Computes scaled dimensions preserving aspect ratio so the longer edge is <= [maxDim].
     */
    fun computeScaledDimensions(srcWidth: Int, srcHeight: Int, maxDim: Int): Pair<Int, Int> {
        if (srcWidth <= 0 || srcHeight <= 0) return maxDim to maxDim
        val longest = maxOf(srcWidth, srcHeight)
        if (longest <= maxDim) return srcWidth to srcHeight
        val scale = maxDim.toFloat() / longest.toFloat()
        val w = (srcWidth * scale).toInt().coerceAtLeast(1)
        val h = (srcHeight * scale).toInt().coerceAtLeast(1)
        return w to h
    }
}

/**
 * On-device WebP preview generator.
 *
 * Previews are written atomically into `<filesDir>/cloud_previews/<cloudId>.webp` - persistent
 * app-internal storage that is NEVER evicted automatically by LRU cache or Android cache clearing.
 */
class PreviewGenerator(private val appContext: Context) {

    companion object {
        const val PREVIEWS_DIR_NAME = "cloud_previews"
    }

    val previewsDir: File
        get() = File(appContext.filesDir, PREVIEWS_DIR_NAME).apply { mkdirs() }

    fun previewFileFor(cloudId: String): File = File(previewsDir, "$cloudId.webp")

    /**
     * Fast single-syscall directory snapshot of valid preview filenames (non-empty >= 64 bytes).
     * Eliminates thousands of per-file `BitmapFactory.decodeFile` calls during catalog scans and stats estimation.
     * Note: [StorageOptimizer.optimizeStorage] still runs full [verifyPreviewValid] right before deleting any original.
     */
    fun snapshotValidPreviewNames(): Set<String> {
        val files = previewsDir.listFiles() ?: return emptySet()
        val valid = HashSet<String>(files.size)
        for (f in files) {
            if (f.isFile && f.length() >= 64L && f.name.endsWith(".webp")) {
                valid.add(f.name)
            }
        }
        return valid
    }

    /**
     * Verifies that a preview file exists on disk, is non-empty, and decodes valid image bounds.
     * Required safety gate before any local original can ever be offloaded.
     */
    fun verifyPreviewValid(previewPath: String?): Boolean {
        if (previewPath.isNullOrBlank()) return false
        val file = File(previewPath)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return false
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            opts.outWidth > 0 && opts.outHeight > 0
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Generates a persistent WebP preview from a local MediaStore/content URI or file path.
     */
    suspend fun generatePreview(
        cloudId: String,
        sourceUri: Uri?,
        sourceFilePath: String?,
        isVideo: Boolean,
        settings: CloudSettings
    ): GeneratedPreview? = withContext(Dispatchers.IO) {
        val rawBitmap = if (isVideo) {
            decodeVideoFrame(sourceUri, sourceFilePath, settings.previewMaxDimensionPx)
        } else {
            decodeImageBitmap(sourceUri, sourceFilePath, settings.previewMaxDimensionPx)
        } ?: return@withContext null

        try {
            val (targetW, targetH) = PreviewQualityPlanner.computeScaledDimensions(
                rawBitmap.width,
                rawBitmap.height,
                settings.previewMaxDimensionPx
            )
            val scaledBitmap = if (rawBitmap.width != targetW || rawBitmap.height != targetH) {
                Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true).also {
                    if (it !== rawBitmap) rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }

            try {
                val (quality, webpBytes) = encodeToWebp(scaledBitmap, settings)
                val destFile = previewFileFor(cloudId)
                val tmpFile = File(previewsDir, "$cloudId.webp.tmp")
                FileOutputStream(tmpFile).use { it.write(webpBytes) }
                if (destFile.exists()) destFile.delete()
                if (!tmpFile.renameTo(destFile)) {
                    tmpFile.copyTo(destFile, overwrite = true)
                    tmpFile.delete()
                }
                if (!destFile.exists() || destFile.length() == 0L) return@withContext null

                GeneratedPreview(
                    file = destFile,
                    sizeBytes = destFile.length(),
                    width = scaledBitmap.width,
                    height = scaledBitmap.height,
                    qualityUsed = quality
                )
            } finally {
                if (!scaledBitmap.isRecycled) scaledBitmap.recycle()
            }
        } catch (_: Throwable) {
            if (!rawBitmap.isRecycled) rawBitmap.recycle()
            null
        }
    }

    private fun encodeToWebp(bitmap: Bitmap, settings: CloudSettings): Pair<Int, ByteArray> {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }

        fun compress(quality: Int): ByteArray {
            val baos = ByteArrayOutputStream(settings.previewTargetSizeKb * 1024)
            bitmap.compress(format, quality.coerceIn(10, 100), baos)
            return baos.toByteArray()
        }

        return when (settings.previewCompressionMode) {
            PreviewCompressionMode.FIXED_QUALITY -> {
                val q = settings.previewFixedQuality.coerceIn(30, 95)
                q to compress(q)
            }
            PreviewCompressionMode.TARGET_SIZE -> {
                PreviewQualityPlanner.searchQualityForTargetSize(
                    targetBytes = settings.previewTargetSizeKb * 1024,
                    encodeAtQuality = ::compress
                )
            }
        }
    }

    private fun decodeImageBitmap(uri: Uri?, filePath: String?, maxDim: Int): Bitmap? {
        val file = filePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.canRead() }
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (file != null) {
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        } else if (uri != null) {
            appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
        } else {
            return null
        }

        val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDim)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = if (file != null) {
            BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        } else if (uri != null) {
            appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        } else null

        if (decoded == null) return null

        val orientation = readExifOrientation(file, uri)
        return applyExifOrientation(decoded, orientation)
    }

    private fun decodeVideoFrame(uri: Uri?, filePath: String?, maxDim: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            val file = filePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.canRead() }
            if (file != null) {
                retriever.setDataSource(file.absolutePath)
            } else if (uri != null) {
                retriever.setDataSource(appContext, uri)
            } else {
                return null
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxDim,
                    maxDim
                ) ?: retriever.getFrameAtTime(0L)
            } else {
                retriever.getFrameAtTime(1_000_000L) ?: retriever.getFrameAtTime(0L)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readExifOrientation(file: File?, uri: Uri?): Int {
        return try {
            val exif = when {
                file != null -> ExifInterface(file.absolutePath)
                uri != null -> appContext.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
                else -> null
            }
            exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        } catch (_: Throwable) {
            bitmap
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var inSampleSize = 1
        var longest = maxOf(width, height)
        while (longest / 2 >= maxDim) {
            inSampleSize *= 2
            longest /= 2
        }
        return inSampleSize
    }
}
