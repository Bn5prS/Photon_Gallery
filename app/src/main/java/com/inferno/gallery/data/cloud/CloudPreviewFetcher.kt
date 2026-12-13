package com.inferno.gallery.data.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.size.Dimension
import com.inferno.gallery.data.db.DatabaseProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private val onDemandPreviewSemaphore = Semaphore(4)

/**
 * Coil 3 Fetcher for `photon-cloud://<cloudId>` URIs.
 *
 * 1. Serves the persistent local WebP preview from `<filesDir>/cloud_previews/<cloudId>.webp`
 *    immediately and completely offline when already present.
 * 2. If the cell is a newly indexed remote skeleton whose preview has not been downloaded yet,
 *    fetches Copyparty's `?th=w` thumbnail on-demand (under a concurrency limit of 4), persists
 *    it permanently into `<filesDir>/cloud_previews/`, and returns it immediately!
 */
class CloudPreviewFetcher(
    private val cloudId: String,
    private val options: Options,
    private val context: Context
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val reqW = (options.size.width as? Dimension.Pixels)?.px
        val reqH = (options.size.height as? Dimension.Pixels)?.px
        val isOriginalSizeRequest = reqW == null && reqH == null

        val previewGenerator = PreviewGenerator(context)
        val directFile = previewGenerator.previewFileFor(cloudId)
        val hasDirectPreview = directFile.exists() && directFile.length() > 0L
        val db = DatabaseProvider.getDatabase(context)
        // If a full-resolution IMAGE original is already cached locally, prefer hardware-downsampling it
        // (via ImageDecoder.setTargetSize) even for grid thumbnails so the placeholder has the exact
        // same aspect ratio as the full-res viewer - eliminating any crop/size snap on tap.
        // Videos (mp4/mov/mkv/etc.) MUST always use their persistent WebP preview since ImageDecoder
        // cannot decode video containers.
        val cachedOriginalImage = OriginalCacheManager.getInstance(context)
            .peekCachedOriginal(cloudId)
            ?.takeIf { isDecodableImageFile(it) }
        var file: File? = when {
            cachedOriginalImage != null -> cachedOriginalImage
            hasDirectPreview -> directFile
            else -> {
                val entity = db.cloudMediaDao().getByCloudId(cloudId)
                val cachedOrig = entity?.cachedOriginalPath?.let { File(it) }
                    ?.takeIf { it.exists() && it.length() > 0L && isDecodableImageFile(it) }
                val dbPreview = entity?.previewPath?.let { File(it) }
                    ?.takeIf { it.exists() && it.length() > 0L }
                cachedOrig ?: dbPreview
            }
        }

        // On-demand lazy preview fetch for scrolled-to remote skeletons via Copyparty ?th=w
        if (file == null) {
            val settings = CloudSettingsRepository.getInstance(context).getSettings()
            val syncManager = CloudSyncManager.getInstance(context)
            val networkAllowed = !settings.wifiOnly || syncManager.isOnWifiOrUnmetered()
            if (settings.enabled && settings.useCopypartyPreviews && settings.serverUrl.isNotBlank() && networkAllowed) {
                val entity = db.cloudMediaDao().getByCloudId(cloudId)
                if (entity != null) {
                    file = onDemandPreviewSemaphore.withPermit {
                        // Re-check in case another request just finished downloading it
                        if (directFile.exists() && directFile.length() > 0L) {
                            directFile
                        } else {
                            val client = syncManager.buildClient(settings)
                            val fetched = client.downloadCopypartyPreview(
                                remotePath = entity.remotePath,
                                destFile = directFile,
                                originalSizeBytes = entity.remoteSizeBytes ?: entity.sizeBytes
                            )
                            if (fetched != null && fetched.exists() && fetched.length() > 0L) {
                                db.cloudMediaDao().updatePreview(cloudId, fetched.absolutePath, fetched.length())
                                fetched
                            } else {
                                null
                            }
                        }
                    }
                }
            }
        }

        val resolvedFile = file ?: return@withContext null

        val targetDim = if (reqW != null || reqH != null) maxOf(reqW ?: 512, reqH ?: 512) else null

        val bitmap = decodeFile(resolvedFile, targetDim)
            ?: (if (resolvedFile != directFile && hasDirectPreview) decodeFile(directFile, targetDim) else null)
            ?: return@withContext null
        bitmap.prepareToDraw()
        ImageFetchResult(
            image = bitmap.asImage(),
            isSampled = targetDim != null,
            dataSource = DataSource.DISK
        )
    }

    private fun isDecodableImageFile(file: File): Boolean {
        val ext = file.extension.lowercase()
        return ext.isNotEmpty() && ext !in VIDEO_EXTENSIONS
    }

    companion object {
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "m4v", "mov", "mkv", "webm", "3gp", "3g2", "avi", "ts", "mts", "m2ts", "wmv", "flv"
        )
    }

    private fun decodeFile(file: File, targetDim: Int?): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_HARDWARE
                    if (targetDim != null) {
                        val w = info.size.width
                        val h = info.size.height
                        val longest = maxOf(w, h)
                        if (longest > targetDim && w > 0 && h > 0) {
                            val scale = targetDim.toFloat() / longest.toFloat()
                            decoder.setTargetSize(
                                (w * scale).toInt().coerceAtLeast(1),
                                (h * scale).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                }
            } else {
                BitmapFactory.decodeFile(file.absolutePath)
            }
        } catch (_: Throwable) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        }
    }

    class Factory(private val context: Context) : Fetcher.Factory<coil3.Uri> {
        override fun create(data: coil3.Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != CloudUriContract.SCHEME) return null
            val cloudId = CloudUriContract.extractCloudId(data.toString()) ?: return null
            return CloudPreviewFetcher(cloudId, options, context.applicationContext)
        }
    }

    class AndroidUriFactory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != CloudUriContract.SCHEME) return null
            val cloudId = CloudUriContract.extractCloudId(data.toString()) ?: return null
            return CloudPreviewFetcher(cloudId, options, context.applicationContext)
        }
    }
}
