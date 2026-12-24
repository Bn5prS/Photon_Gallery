package com.inferno.gallery.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.exifinterface.media.ExifInterface
import coil3.Extras
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.getExtra
import coil3.request.Options
import coil3.size.Dimension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private val mediaProviderSemaphore = Semaphore(
    Runtime.getRuntime().availableProcessors().coerceIn(4, 6)
) // Balanced concurrent ContentResolver.loadThumbnail IPCs — leaves CPU headroom for UI 120Hz flings
private val videoDecodeSemaphore = Semaphore(2)   // Max 2 concurrent video frame extractions (CPU/codec-bound)

/**
 * A high-performance custom Coil Fetcher that retrieves thumbnails via MediaStore
 * ContentResolver.loadThumbnail with strict concurrency control and immediate CancellationSignal
 * to abort off-screen decodes during high-velocity flings.
 */
class MediaStoreThumbnailFetcher(
    private val uri: Uri,
    private val options: Options,
    private val context: Context
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()

        // 90ms Fling Throttle:
        // If the user is actively flinging or dragging the fast scrollbar, delay thumbnail fetch.
        // If the cell scrolls off-screen before 90ms, the coroutine is cancelled immediately,
        // avoiding ContentResolver.loadThumbnail IPCs, hardware bitmap decodes, and GC thrashing.
        if (ThumbnailScrollThrottle.isFastScrolling) {
            kotlinx.coroutines.delay(90L)
            coroutineContext.ensureActive()
        }

        val effectiveUri = MediaUriUtils.normalizeMediaUri(uri)
        val isVideo = effectiveUri.toString().contains("video", ignoreCase = true)
        val preserveFullAspect = options.getExtra(EXTRA_PRESERVE_FULL_ASPECT)
        
        // Dynamically resolve target dimension based on Coil request size (clamped 128..768)
        val reqWidth = (options.size.width as? Dimension.Pixels)?.px
        val reqHeight = (options.size.height as? Dimension.Pixels)?.px
        val targetDim = maxOf(reqWidth ?: 256, reqHeight ?: 256).coerceIn(128, 768)
        // Request at least 512px (and ~1.5x for non-square photos) from MediaStore so Android
        // uses crisp thumbnails instead of blurry low-res embedded EXIF previews.
        val providerDim = computeProviderRequestDim(targetDim)
        val targetSize = Size(providerDim, providerDim)

        coroutineContext.ensureActive()

        val signal = android.os.CancellationSignal()
        val job = coroutineContext[kotlinx.coroutines.Job]
        val completionHandle = job?.invokeOnCompletion {
            try {
                signal.cancel()
            } catch (_: Throwable) {}
        }

        // Fetch from direct ImageDecoder / MediaProvider / MediaMetadataRetriever under concurrency limit
        var isFromSystem = false
        val bitmap: Bitmap? = try {
            if (effectiveUri.scheme == "file") {
                // Direct file URI: decode downsampled under semaphore with HARDWARE bitmap
                mediaProviderSemaphore.withPermit {
                    coroutineContext.ensureActive()
                    if (com.inferno.gallery.data.decoder.RawImageHelper.isRawUri(context, effectiveUri)) {
                        com.inferno.gallery.data.decoder.RawImageHelper.decodeRawBitmap(context, effectiveUri, targetDim)
                    } else {
                        decodeSharpImageThumbnail(context, effectiveUri, targetDim, preserveFullAspect)
                            ?: decodeDownsampledBitmap(context, effectiveUri, targetDim, preserveFullAspect)
                    }
                }
            } else if (isVideo) {
                var tempBitmap: Bitmap? = mediaProviderSemaphore.withPermit {
                    coroutineContext.ensureActive()
                    try {
                        context.contentResolver.loadThumbnail(effectiveUri, targetSize, signal)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: android.os.OperationCanceledException) {
                        null
                    } catch (_: Throwable) {
                        null
                    }
                }

                if (tempBitmap == null && !signal.isCanceled) {
                    coroutineContext.ensureActive()
                    tempBitmap = videoDecodeSemaphore.withPermit {
                        coroutineContext.ensureActive()
                        getVideoFrameFallback(context, effectiveUri, providerDim)
                    }
                } else if (tempBitmap != null) {
                    isFromSystem = true
                }
                tempBitmap
            } else if (com.inferno.gallery.data.decoder.RawImageHelper.isRawUriSuspend(context, effectiveUri)) {
                mediaProviderSemaphore.withPermit {
                    coroutineContext.ensureActive()
                    com.inferno.gallery.data.decoder.RawImageHelper.decodeRawBitmap(context, effectiveUri, targetDim)
                }
            } else {
                // For 2-4 column grids (targetDim >= 256) or recently edited/rotated items
                // (whose OS MediaProvider thumbnail may still be stale before MediaScanner finishes),
                // decode directly via ImageDecoder so updated EXIF orientation is shown immediately.
                val keyDateModified = options.diskCacheKey
                    ?.substringAfter('_', "")
                    ?.substringAfter('_', "")
                    ?.substringBefore('@')
                    ?.toLongOrNull() ?: 0L
                val isRecentlyModified = keyDateModified > 0L &&
                    ((System.currentTimeMillis() / 1000L) - keyDateModified) in 0L..120L

                var tempBitmap: Bitmap? = if (targetDim >= 256 || isRecentlyModified) {
                    mediaProviderSemaphore.withPermit {
                        coroutineContext.ensureActive()
                        decodeSharpImageThumbnail(context, effectiveUri, targetDim, preserveFullAspect)
                    }
                } else {
                    null
                }
                if (tempBitmap == null && !signal.isCanceled) {
                    tempBitmap = mediaProviderSemaphore.withPermit {
                        coroutineContext.ensureActive()
                        try {
                            context.contentResolver.loadThumbnail(effectiveUri, targetSize, signal)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: android.os.OperationCanceledException) {
                            null
                        } catch (_: Throwable) {
                            null
                        }
                    }
                    if (tempBitmap != null) {
                        isFromSystem = true
                        if (!preserveFullAspect && isUnderResolvedExtremeAspect(tempBitmap.width, tempBitmap.height, targetDim)) {
                            val sharpCrop = mediaProviderSemaphore.withPermit {
                                coroutineContext.ensureActive()
                                decodeExtremeAspectRegionThumbnail(context, effectiveUri, targetDim)
                            }
                            if (sharpCrop != null) {
                                if (tempBitmap.config != Bitmap.Config.HARDWARE && tempBitmap != sharpCrop) {
                                    tempBitmap.recycle()
                                }
                                tempBitmap = sharpCrop
                                isFromSystem = false
                            }
                        }
                    }
                }
                tempBitmap
            }
        } finally {
            completionHandle?.dispose()
        }

        coroutineContext.ensureActive()
        if (signal.isCanceled) return@withContext null

        if (bitmap != null) {
            val rightSized = rightSizeToTarget(bitmap, targetDim)
            rightSized.prepareToDraw()
            ImageFetchResult(
                image = rightSized.asImage(),
                isSampled = true,
                dataSource = if (isFromSystem) DataSource.DISK else DataSource.MEMORY
            )
        } else {
            // Downsampled fallback decode to prevent loading huge unscaled images in memory.
            // For MediaStore.Files URIs (OEM trashed items with MEDIA_TYPE=0), also fall back
            // to video frame extraction if image decode returns null.
            val isFileTableUri = effectiveUri.toString().contains("/file/", ignoreCase = true)
            val fallbackBitmap = if (com.inferno.gallery.data.decoder.RawImageHelper.isRawUri(context, effectiveUri)) {
                com.inferno.gallery.data.decoder.RawImageHelper.decodeRawBitmap(context, effectiveUri, targetDim)
            } else {
                decodeDownsampledBitmap(context, effectiveUri, targetDim, preserveFullAspect)
                    ?: if (isFileTableUri) {
                        videoDecodeSemaphore.withPermit {
                            coroutineContext.ensureActive()
                            getVideoFrameFallback(context, effectiveUri, providerDim)
                        }
                    } else {
                        null
                    }
            }
            if (fallbackBitmap != null) {
                fallbackBitmap.prepareToDraw()
                ImageFetchResult(
                    image = fallbackBitmap.asImage(),
                    isSampled = true,
                    dataSource = DataSource.DISK
                )
            } else {
                null
            }
        }
    }

    /**
     * Downscales provider-returned bitmaps that exceed the requested bucket while preserving
     * full detail along the shorter crop side (used by `CenterCrop` square grid cells).
     *
     * Scaling against `maxOf(w, h)` previously shrank 3:4 portrait photos to 75% and 9:20
     * screenshots to 45% of [targetPx] on their visible width, leaving cells noticeably blurry.
     * HARDWARE bitmaps are already GPU-resident and cannot be cheaply reconfigured, so they
     * are passed through untouched.
     */
    private fun rightSizeToTarget(bitmap: Bitmap, targetPx: Int): Bitmap {
        val scaledDims = computeRightSizedDimensions(bitmap.width, bitmap.height, targetPx) ?: return bitmap
        if (bitmap.config == Bitmap.Config.HARDWARE) {
            if (minOf(bitmap.width, bitmap.height) <= targetPx * 2) return bitmap
            return try {
                val sw = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return bitmap
                val scaled = Bitmap.createScaledBitmap(sw, scaledDims.first, scaledDims.second, true)
                if (scaled != sw) sw.recycle()
                scaled ?: bitmap
            } catch (_: Throwable) {
                bitmap
            }
        }
        return try {
            val scaled = Bitmap.createScaledBitmap(bitmap, scaledDims.first, scaledDims.second, true)
            if (scaled != null && scaled != bitmap) {
                bitmap.recycle()
                scaled
            } else {
                bitmap
            }
        } catch (_: Throwable) {
            bitmap
        }
    }

    private fun decodeSharpImageThumbnail(
        context: Context,
        uri: Uri,
        targetDim: Int,
        preserveFullAspect: Boolean
    ): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            var handledExtremeAspect = false
            val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_HARDWARE
                val srcW = info.size.width
                val srcH = info.size.height
                if (srcW > 0 && srcH > 0) {
                    val minSide = minOf(srcW, srcH)
                    val maxSide = maxOf(srcW, srcH)
                    if (!preserveFullAspect && minSide >= targetDim && maxSide.toFloat() / minSide.toFloat() >= 2.5f) {
                        handledExtremeAspect = true
                        throw AbortExtremeAspectDecode()
                    }
                    val target = computeImageDecoderTargetSize(srcW, srcH, targetDim)
                    decoder.setTargetSize(target.first, target.second)
                }
            }
            if (handledExtremeAspect) null else decoded
        } catch (_: AbortExtremeAspectDecode) {
            decodeExtremeAspectRegionThumbnail(context, uri, targetDim)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    private class AbortExtremeAspectDecode : RuntimeException()

    private fun decodeDownsampledBitmap(
        context: Context,
        uri: Uri,
        targetDim: Int,
        preserveFullAspect: Boolean = false
    ): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val outWidth = boundsOpts.outWidth
            val outHeight = boundsOpts.outHeight
            if (outWidth <= 0 || outHeight <= 0) return null

            val minSide = minOf(outWidth, outHeight)
            val maxSide = maxOf(outWidth, outHeight)
            if (!preserveFullAspect && minSide >= targetDim && maxSide.toFloat() / minSide.toFloat() >= 2.5f) {
                decodeExtremeAspectRegionThumbnail(context, uri, targetDim)?.let { return it }
            }

            val inSampleSize = computeInSampleSize(outWidth, outHeight, targetDim)

            val hardwareBitmap = try {
                val decodeOpts = BitmapFactory.Options().apply {
                    this.inSampleSize = inSampleSize
                    inPreferredConfig = Bitmap.Config.HARDWARE
                }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (hardwareBitmap != null) return hardwareBitmap

            val softwareOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, softwareOpts)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Decodes a crisp cropped region for extreme-aspect images (such as 1080x26359 Android long
     * screenshots or wide panoramas) using [BitmapRegionDecoder], keeping the short side sharp
     * without allocating the full multi-megapixel bitmap in memory.
     */
    private fun decodeExtremeAspectRegionThumbnail(
        context: Context,
        uri: Uri,
        targetDim: Int
    ): Bitmap? {
        var decoder: BitmapRegionDecoder? = null
        return try {
            val rotationDegrees = try {
                val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
                when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } catch (_: Throwable) {
                0
            }

            decoder = context.contentResolver.openInputStream(uri)?.use { stream ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    BitmapRegionDecoder.newInstance(stream)
                } else {
                    @Suppress("DEPRECATION")
                    BitmapRegionDecoder.newInstance(stream, false)
                }
            } ?: return null

            val rawW = decoder.width
            val rawH = decoder.height
            if (rawW <= 0 || rawH <= 0) return null

            val crop = computeExtremeAspectCropRect(rawW, rawH, rotationDegrees, maxAspect = 1.5f)
            val regionRect = Rect(crop[0], crop[1], crop[2], crop[3])
            if (regionRect.width() <= 0 || regionRect.height() <= 0) return null

            val sampleSize = computeInSampleSize(regionRect.width(), regionRect.height(), targetDim)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = if (rotationDegrees == 0) Bitmap.Config.HARDWARE else Bitmap.Config.ARGB_8888
            }
            val rawBitmap = decoder.decodeRegion(regionRect, decodeOpts) ?: return null

            if (rotationDegrees != 0) {
                val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                val rotated = Bitmap.createBitmap(
                    rawBitmap,
                    0,
                    0,
                    rawBitmap.width,
                    rawBitmap.height,
                    matrix,
                    true
                )
                if (rotated != rawBitmap) {
                    rawBitmap.recycle()
                }
                rotated
            } else {
                rawBitmap
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } finally {
            try {
                decoder?.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    private fun getVideoFrameFallback(context: Context, uri: Uri, targetDim: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetDim, targetDim)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            android.util.Log.e("MediaStoreFetcher", "Fallback video frame extraction failed for uri: $uri", e)
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }


    class Factory(private val context: Context) : Fetcher.Factory<coil3.Uri> {
        override fun create(data: coil3.Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val isLocalMedia = (data.scheme == "content" && data.authority == "media") || data.scheme == "file"
            if (!isLocalMedia) return null

            val width = (options.size.width as? Dimension.Pixels)?.px ?: Int.MAX_VALUE
            if (width > 1024) return null

            val androidUri = android.net.Uri.parse(data.toString())
            return MediaStoreThumbnailFetcher(androidUri, options, context)
        }
    }

    class AndroidUriFactory(private val context: Context) : Fetcher.Factory<android.net.Uri> {
        override fun create(data: android.net.Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val isLocalMedia = (data.scheme == "content" && data.authority == "media") || data.scheme == "file"
            if (!isLocalMedia) return null

            val width = (options.size.width as? Dimension.Pixels)?.px ?: Int.MAX_VALUE
            if (width > 1024) return null

            return MediaStoreThumbnailFetcher(data, options, context)
        }
    }

    companion object {
        /**
         * Opt-out flag for callers (such as the Zoom Minimap) that want the entire uncropped
         * aspect ratio even for ultra-tall screenshots or ultra-wide panoramas.
         */
        val EXTRA_PRESERVE_FULL_ASPECT = Extras.Key(default = false)

        internal fun computeImageDecoderTargetSize(
            srcWidth: Int,
            srcHeight: Int,
            targetMinSidePx: Int
        ): Pair<Int, Int> {
            if (srcWidth <= 0 || srcHeight <= 0 || targetMinSidePx <= 0) return Pair(1, 1)
            val minSide = minOf(srcWidth, srcHeight)
            val maxSide = maxOf(srcWidth, srcHeight)
            if (minSide <= targetMinSidePx) return Pair(srcWidth, srcHeight)
            val maxSideCap = maxOf((targetMinSidePx * 2.5f).toInt(), 768)
            val scaleByMin = targetMinSidePx.toFloat() / minSide.toFloat()
            val scaleByMax = maxSideCap.toFloat() / maxSide.toFloat()
            val scale = minOf(scaleByMin, scaleByMax).coerceAtMost(1f)
            return Pair(
                (srcWidth * scale).toInt().coerceIn(1, srcWidth),
                (srcHeight * scale).toInt().coerceIn(1, srcHeight)
            )
        }

        internal fun computeProviderRequestDim(targetDim: Int): Int =
            maxOf(targetDim, 256).coerceAtMost(576)

        /**
         * Detects when Android's MediaProvider returned a severely under-resolved sliver for an
         * extreme-aspect photo/long screenshot (e.g. 21x512 for a 1080x26359 screenshot).
         */
        internal fun isUnderResolvedExtremeAspect(
            bitmapWidth: Int,
            bitmapHeight: Int,
            targetMinSidePx: Int
        ): Boolean {
            if (bitmapWidth <= 0 || bitmapHeight <= 0 || targetMinSidePx <= 0) return false
            val minSide = minOf(bitmapWidth, bitmapHeight)
            val maxSide = maxOf(bitmapWidth, bitmapHeight)
            val aspect = maxSide.toFloat() / minSide.toFloat()
            val minAcceptableShortSide = (targetMinSidePx * 0.6f).toInt().coerceAtLeast(96)
            return aspect >= 2.5f && minSide < minAcceptableShortSide
        }

        /**
         * Computes a bounded crop rectangle `[left, top, right, bottom]` in raw decoder pixel
         * coordinates for extreme-aspect images:
         * - Tall screenshots (`visH / visW > maxAspect`): top-anchored so page headers stay visible.
         * - Wide panoramas (`visW / visH > maxAspect`): horizontally centered.
         */
        internal fun computeExtremeAspectCropRect(
            rawWidth: Int,
            rawHeight: Int,
            rotationDegrees: Int = 0,
            maxAspect: Float = 1.5f
        ): IntArray {
            if (rawWidth <= 0 || rawHeight <= 0) return intArrayOf(0, 0, 0, 0)
            val swapped = rotationDegrees == 90 || rotationDegrees == 270
            val visW = if (swapped) rawHeight else rawWidth
            val visH = if (swapped) rawWidth else rawHeight

            val vLeft: Int
            val vTop: Int
            val vRight: Int
            val vBottom: Int

            if (visH.toFloat() / visW.toFloat() > maxAspect) {
                vLeft = 0
                vRight = visW
                vTop = 0
                vBottom = (visW * maxAspect).toInt().coerceIn(1, visH)
            } else if (visW.toFloat() / visH.toFloat() > maxAspect) {
                val cropW = (visH * maxAspect).toInt().coerceIn(1, visW)
                vLeft = ((visW - cropW) / 2).coerceAtLeast(0)
                vRight = (vLeft + cropW).coerceAtMost(visW)
                vTop = 0
                vBottom = visH
            } else {
                vLeft = 0
                vTop = 0
                vRight = visW
                vBottom = visH
            }

            return when (rotationDegrees) {
                90 -> intArrayOf(
                    vTop.coerceIn(0, rawWidth),
                    (rawHeight - vRight).coerceIn(0, rawHeight),
                    vBottom.coerceIn(0, rawWidth),
                    (rawHeight - vLeft).coerceIn(0, rawHeight)
                )
                180 -> intArrayOf(
                    (rawWidth - vRight).coerceIn(0, rawWidth),
                    (rawHeight - vBottom).coerceIn(0, rawHeight),
                    (rawWidth - vLeft).coerceIn(0, rawWidth),
                    (rawHeight - vTop).coerceIn(0, rawHeight)
                )
                270 -> intArrayOf(
                    (rawWidth - vBottom).coerceIn(0, rawWidth),
                    vLeft.coerceIn(0, rawHeight),
                    (rawWidth - vTop).coerceIn(0, rawWidth),
                    vRight.coerceIn(0, rawHeight)
                )
                else -> intArrayOf(
                    vLeft.coerceIn(0, rawWidth),
                    vTop.coerceIn(0, rawHeight),
                    vRight.coerceIn(0, rawWidth),
                    vBottom.coerceIn(0, rawHeight)
                )
            }
        }

        internal fun computeRightSizedDimensions(
            srcWidth: Int,
            srcHeight: Int,
            targetMinSidePx: Int
        ): Pair<Int, Int>? {
            if (srcWidth <= 0 || srcHeight <= 0 || targetMinSidePx <= 0) return null
            val minSide = minOf(srcWidth, srcHeight)
            val maxSide = maxOf(srcWidth, srcHeight)
            val minSideBudget = (targetMinSidePx * 1.25f).toInt()
            val maxSideCap = maxOf((targetMinSidePx * 2.5f).toInt(), 768)
            if (minSide <= minSideBudget && maxSide <= maxSideCap) return null

            val scaleByMin = if (minSide > targetMinSidePx) targetMinSidePx.toFloat() / minSide else 1f
            val scaleByMax = if (maxSide > maxSideCap) maxSideCap.toFloat() / maxSide else 1f
            val scale = minOf(scaleByMin, scaleByMax)
            if (scale >= 0.99f) return null

            val width = (srcWidth * scale).toInt().coerceIn(1, srcWidth)
            val height = (srcHeight * scale).toInt().coerceIn(1, srcHeight)
            return Pair(width, height)
        }

        internal fun computeInSampleSize(
            outWidth: Int,
            outHeight: Int,
            targetMinSidePx: Int
        ): Int {
            if (outWidth <= 0 || outHeight <= 0 || targetMinSidePx <= 0) return 1
            val minSide = minOf(outWidth, outHeight)
            val maxSide = maxOf(outWidth, outHeight)
            val maxAllowedLongestSide = maxOf(targetMinSidePx * 5, 1280)
            var inSampleSize = 1
            while ((minSide / (inSampleSize * 2)) >= targetMinSidePx) {
                inSampleSize *= 2
            }
            while ((maxSide / inSampleSize) > maxAllowedLongestSide) {
                inSampleSize *= 2
            }
            return inSampleSize
        }
    }
}


