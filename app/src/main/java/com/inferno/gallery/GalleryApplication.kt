package com.inferno.gallery

import android.app.Application
import android.os.Build.VERSION.SDK_INT
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import coil3.video.VideoFrameDecoder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.workers.FaceIndexWorker
import com.inferno.gallery.workers.MediaSyncWorker
import com.inferno.gallery.workers.OcrIndexWorker
import com.inferno.gallery.workers.ReverseGeocodeWorker
import com.inferno.gallery.data.db.DatabaseProvider

import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.MediaStoreThumbnailFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okio.Path.Companion.toPath


class GalleryApplication : Application(), SingletonImageLoader.Factory, androidx.work.Configuration.Provider {
    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.INFO)
            .build()
    override fun onCreate() {
        super.onCreate()
        // Increase Android CursorWindow limit to 32MB to prevent window overflow / paging errors on large libraries
        try {
            val field = android.database.CursorWindow::class.java.getDeclaredField("sCursorWindowSize")
            field.isAccessible = true
            field.set(null, 32 * 1024 * 1024)
        } catch (_: Throwable) {
            // Field may be hidden or restricted on some vendor OEM builds; non-fatal
        }

        // Install global crash handler — must be first to catch startup crashes
        com.inferno.gallery.crash.CrashHandler.install(this)

        // Dismiss & purge old indexing/download notification channels per user request
        try {
            val nm = getSystemService(android.content.Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
            if (nm != null) {
                nm.cancel(1001)
                nm.cancel(1002)
                nm.cancel(2001)
                nm.cancel(2002)
                nm.cancel(2003)
                nm.deleteNotificationChannel("smart_search_indexing_channel")
                nm.deleteNotificationChannel("ocr_indexing_channel")
                nm.deleteNotificationChannel("face_indexing_channel")
                nm.deleteNotificationChannel("model_download_channel")
                nm.deleteNotificationChannel("face_model_download_channel")
            }
        } catch (_: Throwable) {}
        // Chain: MediaStore sync → OCR indexing (OCR must wait for sync to populate the DB)
        val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>()
            .setBackoffCriteria(
                androidx.work.BackoffPolicy.EXPONENTIAL,
                30, java.util.concurrent.TimeUnit.SECONDS
            )
            .build()

        val settingsRepo = SettingsRepository.getInstance(this)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
            // Warm in-memory index of cached cloud originals so opening a downloaded photo skips preview flash
            runCatching {
                com.inferno.gallery.data.cloud.OriginalCacheManager.getInstance(this@GalleryApplication).warmIndex()
            }

            // Always run media sync immediately to keep database SSOT fresh
            WorkManager.getInstance(this@GalleryApplication)
                .enqueueUniqueWork("MediaSyncWorker", androidx.work.ExistingWorkPolicy.KEEP, syncWorkRequest)

            val db = DatabaseProvider.getDatabase(this@GalleryApplication)
            val (aiConfig, galleryExcluded) = com.inferno.gallery.data.ai.AiIndexingSupport.loadScope(this@GalleryApplication)

            val ocrEnabled = settingsRepo.ocrIndexingEnabledFlow.first()
            val ocrEngine = com.inferno.gallery.data.ai.OcrEngine.getInstance(this@GalleryApplication)
            if (ocrEnabled && ocrEngine.isModelDownloaded() &&
                (
                    com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedOcrCount(db, aiConfig, galleryExcluded) > 0 ||
                        com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleOcrLayoutBackfillCount(db, aiConfig, galleryExcluded) > 0
                    )
            ) {
                val ocrConstraints = androidx.work.Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()
                val ocrIndexRequest = androidx.work.OneTimeWorkRequestBuilder<OcrIndexWorker>()
                    .setConstraints(ocrConstraints)
                    .build()
                WorkManager.getInstance(this@GalleryApplication)
                    .enqueueUniqueWork("OcrIndexWorker", androidx.work.ExistingWorkPolicy.KEEP, ocrIndexRequest)
            }

            val faceEnabled = settingsRepo.faceRecognitionEnabledFlow.first()
            val autoIndexFaces = settingsRepo.faceAutoIndexFlow.first()
            val faceEngine = com.inferno.gallery.data.ai.FaceRecognitionEngine.getInstance(this@GalleryApplication)
            if (faceEnabled && autoIndexFaces && faceEngine.isModelDownloaded()) {
                val prefs = getSharedPreferences("face_scan_meta", android.content.Context.MODE_PRIVATE)
                val scanVersion = prefs.getInt("scan_version", 1)
                if (scanVersion < 2) {
                    db.faceDao().clearAllFaceStatuses()
                    prefs.edit().putInt("scan_version", 3).apply()
                } else if (scanVersion < 3) {
                    // v3 fixes ML Kit left/right landmark swap in frontal face alignment + tightens
                    // false-positive pareidolia & extreme-exposure filtering. Only refresh photos that
                    // already contain faces (skipping 0-face scenery/screenshots) while preserving all
                    // user-assigned names, favorites, and hidden people.
                    db.faceDao().clearNonZeroFaceStatuses()
                    prefs.edit().putInt("scan_version", 3).apply()
                }

                val unindexedFaces = com.inferno.gallery.data.ai.AiIndexingSupport.getEligibleUnindexedFaceCount(
                    db,
                    aiConfig,
                    galleryExcluded
                ) > 0
                if (unindexedFaces) {
                    val faceConstraints = androidx.work.Constraints.Builder()
                        .setRequiresBatteryNotLow(true)
                        .build()
                    val faceRequest = OneTimeWorkRequestBuilder<FaceIndexWorker>()
                        .setConstraints(faceConstraints)
                        .build()
                    WorkManager.getInstance(this@GalleryApplication)
                        .enqueueUniqueWork("FaceIndexWorker", androidx.work.ExistingWorkPolicy.KEEP, faceRequest)
                }
            }

            // Periodic sync every 6 hours
            val syncPeriodicRequest = androidx.work.PeriodicWorkRequestBuilder<MediaSyncWorker>(
                6, java.util.concurrent.TimeUnit.HOURS
            ).setInputData(androidx.work.workDataOf(MediaSyncWorker.KEY_FULL to true))
                // First run 6 h after install, not immediately on first open
                .setInitialDelay(6, java.util.concurrent.TimeUnit.HOURS)
                .build()
            // Renamed so existing installs register it once with the full-reconcile flag and
            // the initial delay (KEEP would keep the old request); the old entry is removed.
            WorkManager.getInstance(this@GalleryApplication).cancelUniqueWork("MediaSyncWorkerPeriodic")
            WorkManager.getInstance(this@GalleryApplication).enqueueUniquePeriodicWork(
                "MediaSyncWorkerPeriodicFull",
                androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                syncPeriodicRequest
            )
            

            // Geocode photos to populate Places clusters
            val geocodeRequest = androidx.work.OneTimeWorkRequestBuilder<ReverseGeocodeWorker>().build()
            WorkManager.getInstance(this@GalleryApplication)
                .enqueueUniqueWork("ReverseGeocodeWorker", androidx.work.ExistingWorkPolicy.KEEP, geocodeRequest)
            
            val geocodePeriodicRequest = androidx.work.PeriodicWorkRequestBuilder<ReverseGeocodeWorker>(
                24, java.util.concurrent.TimeUnit.HOURS
            ).build()
            WorkManager.getInstance(this@GalleryApplication).enqueueUniquePeriodicWork(
                "ReverseGeocodeWorkerPeriodic",
                androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                geocodePeriodicRequest
            )

            // Offline perceptual hash & sharpness indexing during idle charging (#51)
            val cleanupConstraints = androidx.work.Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .setRequiresCharging(true)
                .build()
            val cleanupPeriodicRequest = androidx.work.PeriodicWorkRequestBuilder<com.inferno.gallery.workers.PhotoCleanupIndexWorker>(
                24, java.util.concurrent.TimeUnit.HOURS
            ).setConstraints(cleanupConstraints).build()
            WorkManager.getInstance(this@GalleryApplication).enqueueUniquePeriodicWork(
                "PhotoCleanupIndexWorkerPeriodic",
                androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                cleanupPeriodicRequest
            )

            val autoCleanEnabled = settingsRepo.autoCleanTrashEnabledFlow.first()
            if (autoCleanEnabled) {
                val days = settingsRepo.autoCleanTrashDaysFlow.first()
                val constraints = androidx.work.Constraints.Builder()
                    .setRequiresBatteryNotLow(false)
                    .build()
                val workRequest = androidx.work.PeriodicWorkRequestBuilder<com.inferno.gallery.workers.AutoCleanTrashWorker>(
                    24, java.util.concurrent.TimeUnit.HOURS
                )
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(this@GalleryApplication).enqueueUniquePeriodicWork(
                    "AutoCleanTrashWorker",
                    androidx.work.ExistingPeriodicWorkPolicy.UPDATE,
                    workRequest
                )
            }

            val autoCheckUpdates = settingsRepo.autoCheckUpdatesFlow.first()
            if (autoCheckUpdates) {
                com.inferno.gallery.workers.UpdateCheckWorker.schedulePeriodic(this@GalleryApplication)
            }

            // Optional Copyparty Cloud Sync - no-op when disabled
            val cloudSettingsRepo = com.inferno.gallery.data.cloud.CloudSettingsRepository.getInstance(this@GalleryApplication)
            val cloudSettings = cloudSettingsRepo.getSettings()
            if (cloudSettings.enabled) {
                val cloudManager = com.inferno.gallery.data.cloud.CloudSyncManager.getInstance(this@GalleryApplication)
                cloudManager.refreshScheduling()
                // On first launch after enabling with a server configured, immediately start recent-first remote import + sync
                if (cloudSettings.serverUrl.isNotBlank() && cloudSettingsRepo.lastSyncedAtFlow.first() == 0L) {
                    cloudManager.triggerInitialSetupSync()
                }
            }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val decodeParallelism = Runtime.getRuntime().availableProcessors().coerceIn(6, 8)
        return ImageLoader.Builder(context)
            .coroutineContext(Dispatchers.IO.limitedParallelism(decodeParallelism))
            .components {
                // Instant offline persistent WebP previews for cloud-backed media
                add(com.inferno.gallery.data.cloud.CloudPreviewFetcher.Factory(context))
                add(com.inferno.gallery.data.cloud.CloudPreviewFetcher.AndroidUriFactory(context))
                // Support high-performance system thumbnails for local MediaStore items
                add(MediaStoreThumbnailFetcher.Factory(context))
                add(MediaStoreThumbnailFetcher.AndroidUriFactory(context))
                // Support camera RAW formats (DNG, CR2, CR3, NEF, ARW, ORF, RAF, RW2)
                add(com.inferno.gallery.data.decoder.RawImageFetcher.Factory(context))
                add(com.inferno.gallery.data.decoder.RawImageFetcher.AndroidUriFactory(context))
                // Support video frames
                add(VideoFrameDecoder.Factory())
                // Support SVGs
                add(SvgDecoder.Factory())
            }
            .memoryCache {
                coil3.memory.MemoryCache.Builder()
                    .maxSizePercent(context, 0.15) // Cap RAM cache at 15% of heap (~115MB on 768MB devices) to preserve headroom for UI & Compose
                    .build()
            }
            .diskCache {
                coil3.disk.DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache").absolutePath.toPath())
                    .maxSizeBytes(512L * 1024L * 1024L) // 512 MB disk cache
                    .build()
            }
            // NOTE: Global crossfade intentionally removed — it caused 40+ simultaneous
            // crossfade animation frames during fast scroll, flooding the main thread.
            // Per-request crossfade is already disabled in GalleryGridItem (crossfade=false).
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW || level == TRIM_MEMORY_UI_HIDDEN) {
            try {
                SingletonImageLoader.get(this).memoryCache?.clear()
            } catch (_: Throwable) {}
        }
    }
}
