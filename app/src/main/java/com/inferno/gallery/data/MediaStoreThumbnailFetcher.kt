package com.inferno.gallery.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Size
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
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

        // Fetch from system MediaProvider / MediaMetadataRetriever under concurrency limit
        var isFromSystem = false
        val bitmap: Bitmap? = try {
            if (effectiveUri.scheme == "file") {
                // Direct file URI: decode downsampled under semaphore with HARDWARE bitmap
                mediaProviderSemaphore.withPermit {
                    coroutineContext.ensureActive()
                    if (com.inferno.gallery.data.decoder.RawImageHelper.isRawUri(context, effectiveUri)) {
                        com.inferno.gallery.data.decoder.RawImageHelper.decodeRawBitmap(context, effectiveUri, targetDim)
                    } else {
                        decodeDownsampledBitmap(context, effectiveUri, targetDim)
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
                if (tempBitmap != null) {
                    isFromSystem = true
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
            // Downsampled fallback decode to prevent loading huge unscaled images in memory
            val fallbackBitmap = if (com.inferno.gallery.data.decoder.RawImageHelper.isRawUri(context, uri)) {
                com.inferno.gallery.data.decoder.RawImageHelper.decodeRawBitmap(context, uri, targetDim)
            } else {
                decodeDownsampledBitmap(context, uri, targetDim)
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
        if (bitmap.config == Bitmap.Config.HARDWARE) return bitmap
        val scaledDims = computeRightSizedDimensions(bitmap.width, bitmap.height, targetPx) ?: return bitmap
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

    private fun decodeDownsampledBitmap(context: Context, uri: Uri, targetDim: Int): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val outWidth = boundsOpts.outWidth
            val outHeight = boundsOpts.outHeight
            if (outWidth <= 0 || outHeight <= 0) return null

            val inSampleSize = computeInSampleSize(outWidth, outHeight, targetDim)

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
        internal fun computeProviderRequestDim(targetDim: Int): Int =
            maxOf((targetDim * 1.5f).toInt(), 512).coerceAtMost(768)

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


