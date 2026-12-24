package com.inferno.gallery.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.Result
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.GenericMultipleBarcodeReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class DetectedBarcodeLink(
    val displayUrl: String,
    val rawUrl: String,
    val normCenterX: Float,
    val normCenterY: Float,
    val normBottomY: Float,
    val normTopY: Float
)

/**
 * Scans an upright sampled bitmap for QR codes and 1D/2D barcodes containing URLs or deep links.
 */
object BarcodeLinkDetector {
    private const val MAX_SCAN_SIDE_PX = 1600
    private val URL_SCHEME_REGEX = Regex("^(https?://|upi://|mailto:|tel:).+", RegexOption.IGNORE_CASE)
    private val WWW_URL_REGEX = Regex("^www\\.[a-z0-9.-]+\\.[a-z]{2,}.*", RegexOption.IGNORE_CASE)

    private val decodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.ALSO_INVERTED to true
    )

    suspend fun detectLinks(context: Context, uri: Uri, filePath: String): List<DetectedBarcodeLink> =
        withContext(Dispatchers.IO) {
            val bitmap = decodeUprightBitmap(context, uri, filePath) ?: return@withContext emptyList()
            try {
                val w = bitmap.width
                val h = bitmap.height
                if (w <= 0 || h <= 0) return@withContext emptyList()
                val pixels = IntArray(w * h)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                val source = RGBLuminanceSource(w, h, pixels)
                val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
                val results = decodeAll(binaryBitmap)

                val widthF = w.toFloat()
                val heightF = h.toFloat()
                val seen = HashSet<String>()
                results.mapNotNull { result ->
                    val raw = extractLinkUrl(result.text) ?: return@mapNotNull null
                    if (!seen.add(raw)) return@mapNotNull null
                    val pts = result.resultPoints?.filterNotNull().orEmpty()
                    val cx: Float
                    val cy: Float
                    val topY: Float
                    val bottomY: Float
                    if (pts.isNotEmpty()) {
                        val minX = pts.minOf { it.x }
                        val maxX = pts.maxOf { it.x }
                        val minY = pts.minOf { it.y }
                        val maxY = pts.maxOf { it.y }
                        cx = (((minX + maxX) * 0.5f) / widthF).coerceIn(0.05f, 0.95f)
                        cy = (((minY + maxY) * 0.5f) / heightF).coerceIn(0.05f, 0.95f)
                        topY = (minY / heightF).coerceIn(0.0f, 1.0f)
                        bottomY = (maxY / heightF).coerceIn(0.0f, 1.0f)
                    } else {
                        cx = 0.5f
                        cy = 0.5f
                        topY = 0.4f
                        bottomY = 0.6f
                    }
                    DetectedBarcodeLink(
                        displayUrl = formatDisplayUrl(raw),
                        rawUrl = raw,
                        normCenterX = cx,
                        normCenterY = cy,
                        normBottomY = bottomY,
                        normTopY = topY
                    )
                }.take(2)
            } catch (_: Throwable) {
                emptyList()
            } finally {
                bitmap.recycle()
            }
        }

    private fun decodeAll(binaryBitmap: BinaryBitmap): List<Result> {
        val reader = MultiFormatReader()
        return try {
            GenericMultipleBarcodeReader(reader).decodeMultiple(binaryBitmap, decodeHints).toList()
        } catch (_: NotFoundException) {
            try {
                listOf(reader.decode(binaryBitmap, decodeHints))
            } catch (_: NotFoundException) {
                emptyList()
            }
        }
    }

    private fun extractLinkUrl(text: String?): String? {
        val raw = text?.trim() ?: return null
        if (URL_SCHEME_REGEX.matches(raw) || WWW_URL_REGEX.matches(raw)) {
            return normalizeUrl(raw)
        }
        return null
    }

    private fun normalizeUrl(url: String): String =
        if (WWW_URL_REGEX.matches(url) && !url.contains("://")) "https://$url" else url

    private fun formatDisplayUrl(rawUrl: String): String {
        val stripped = rawUrl
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
        return if (stripped.length > 34) stripped.take(33) + "…" else stripped
    }

    private fun decodeUprightBitmap(context: Context, uri: Uri, filePath: String): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, uri, filePath)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxDim / sampleSize > MAX_SCAN_SIDE_PX) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = openStream(context, uri, filePath)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return null
            val orientation = readExifOrientation(context, uri, filePath)
            rotateIfNeeded(decoded, orientation)
        } catch (_: Throwable) {
            null
        }
    }

    private fun openStream(context: Context, uri: Uri, filePath: String) =
        if (filePath.isNotBlank() && File(filePath).exists()) {
            File(filePath).inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
        }

    private fun readExifOrientation(context: Context, uri: Uri, filePath: String): Int {
        return try {
            openStream(context, uri, filePath)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun rotateIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }
}
