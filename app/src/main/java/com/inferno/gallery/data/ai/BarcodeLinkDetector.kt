package com.inferno.gallery.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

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

    private val scanner by lazy {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }

    suspend fun detectLinks(context: Context, uri: Uri, filePath: String): List<DetectedBarcodeLink> =
        withContext(Dispatchers.IO) {
            val bitmap = decodeUprightBitmap(context, uri, filePath) ?: return@withContext emptyList()
            try {
                val width = bitmap.width.coerceAtLeast(1).toFloat()
                val height = bitmap.height.coerceAtLeast(1).toFloat()
                val image = InputImage.fromBitmap(bitmap, 0)
                val barcodes = suspendCancellableCoroutine<List<Barcode>> { cont ->
                    scanner.process(image)
                        .addOnSuccessListener { result ->
                            if (cont.isActive) cont.resume(result)
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(emptyList())
                        }
                }
                val seen = HashSet<String>()
                barcodes.mapNotNull { barcode ->
                    val raw = extractLinkUrl(barcode) ?: return@mapNotNull null
                    if (!seen.add(raw)) return@mapNotNull null
                    val box = barcode.boundingBox ?: return@mapNotNull null
                    val cx = (box.exactCenterX() / width).coerceIn(0.05f, 0.95f)
                    val cy = (box.exactCenterY() / height).coerceIn(0.05f, 0.95f)
                    val topY = (box.top / height).coerceIn(0.0f, 1.0f)
                    val bottomY = (box.bottom / height).coerceIn(0.0f, 1.0f)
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

    private fun extractLinkUrl(barcode: Barcode): String? {
        val urlCandidate = barcode.url?.url?.trim()
        if (!urlCandidate.isNullOrBlank()) {
            return normalizeUrl(urlCandidate)
        }
        val raw = barcode.rawValue?.trim() ?: return null
        if (barcode.valueType == Barcode.TYPE_URL || URL_SCHEME_REGEX.matches(raw) || WWW_URL_REGEX.matches(raw)) {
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
