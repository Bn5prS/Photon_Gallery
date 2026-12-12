package com.inferno.gallery

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.database.CursorWindow
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.svg.SvgDecoder
import coil3.video.VideoFrameDecoder
import com.inferno.gallery.crash.CrashHandler
import com.inferno.gallery.data.MediaStoreThumbnailFetcher
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.ai.AiIndexingSupport
import com.inferno.gallery.data.ai.FaceRecognitionEngine
import com.inferno.gallery.data.ai.OcrEngine
import com.inferno.gallery.data.autoCheckUpdatesFlow
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.decoder.RawImageFetcher
import com.inferno.gallery.workers.AutoCleanTrashWorker
import com.inferno.gallery.workers.FaceIndexWorker
import com.inferno.gallery.workers.MediaSyncWorker
import com.inferno.gallery.workers.OcrIndexWorker
import com.inferno.gallery.workers.PhotoCleanupIndexWorker
import com.inferno.gallery.workers.ReverseGeocodeWorker
import com.inferno.gallery.workers.UpdateCheckWorker
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okio.Path.Companion.toPath

class GalleryApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.INFO)
            .build()
    override fun onCreate() {
        super.onCreate()
        // Increase Android CursorWindow limit to 32MB to prevent window overflow / paging errors on large libraries
        try {
            val field = CursorWindow::class.java.getDeclaredField("sCursorWindowSize")
            field.isAccessible = true
            field.set(null, 32 * 1024 * 1024)
        } catch (_: Throwable) {
            // Field may be hidden or restricted on some vendor OEM builds; non-fatal
        }

        // Install global crash handler — must be first to catch startup crashes
        CrashHandler.install(this)

        // One-time cleanup of legacy indexing/download notification channels
        val startupPrefs = getSharedPreferences("photon_startup_migrations", Context.MODE_PRIVATE)
        if (!startupPrefs.getBoolean("migrated_notification_channels_v1", false)) {
            runCatching {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (nm != null) {
                    listOf(1001, 1002, 2001, 2002, 2003).forEach(nm::cancel)
                    listOf(
                        "smart_search_indexing_channel",
                        "ocr_indexing_channel",
                        "face_indexing_channel",
                        "model_download_channel",
                        "face_model_download_channel"
                    ).forEach(nm::deleteNotificationChannel)
                }
                startupPrefs.edit().putBoolean("migrated_notification_channels_v1", true).apply()
            }.onFailure { e ->
                Log.w("GalleryApplication", "Notification channel cleanup failed: ${e.message}")
            }
        }
        // Chain: MediaStore sync → OCR indexing (OCR must wait for sync to populate the DB)
        val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>()
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                30, TimeUnit.SECONDS
            )
            .build()

        val settingsRepo = SettingsRepository.getInstance(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // Always run media sync immediately to keep database SSOT fresh
            WorkManager.getInstance(this@GalleryApplication)
                .enqueueUniqueWork("MediaSyncWorker", ExistingWorkPolicy.KEEP, syncWorkRequest)

            // Keep the first ~1.5s of UI startup free of extra DB scans and WorkManager
            // bookkeeping; these are all background maintenance tasks.
            delay(1_500)

            val db = DatabaseProvider.getDatabase(this@GalleryApplication)
            val (aiConfig, galleryExcluded) = AiIndexingSupport.loadScope(this@GalleryApplication)

            val ocrEnabled = settingsRepo.ocrIndexingEnabledFlow.first()
            val ocrEngine = OcrEngine.getInstance(this@GalleryApplication)
            if (ocrEnabled && ocrEngine.isModelDownloaded() &&
                (
                    AiIndexingSupport.getEligibleUnindexedOcrCount(db, aiConfig, galleryExcluded) > 0 ||
                        AiIndexingSupport.getEligibleOcrLayoutBackfillCount(db, aiConfig, galleryExcluded) > 0
                    )
            ) {
                val ocrConstraints = Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()
                val ocrIndexRequest = OneTimeWorkRequestBuilder<OcrIndexWorker>()
                    .setConstraints(ocrConstraints)
                    .build()
                WorkManager.getInstance(this@GalleryApplication)
                    .enqueueUniqueWork("OcrIndexWorker", ExistingWorkPolicy.KEEP, ocrIndexRequest)
            }

            val faceEnabled = settingsRepo.faceRecognitionEnabledFlow.first()
            val autoIndexFaces = settingsRepo.faceAutoIndexFlow.first()
            val faceEngine = FaceRecognitionEngine.getInstance(this@GalleryApplication)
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

                val unindexedFaces = AiIndexingSupport.getEligibleUnindexedFaceCount(
                    db,
                    aiConfig,
                    galleryExcluded
                ) > 0
                if (unindexedFaces) {
                    val faceConstraints = Constraints.Builder()
                        .setRequiresBatteryNotLow(true)
                        .build()
                    val faceRequest = OneTimeWorkRequestBuilder<FaceIndexWorker>()
                        .setConstraints(faceConstraints)
                        .build()
                    WorkManager.getInstance(this@GalleryApplication)
                        .enqueueUniqueWork("FaceIndexWorker", ExistingWorkPolicy.KEEP, faceRequest)
                }
            }

            // Periodic sync every 6 hours
            val syncPeriodicRequest = PeriodicWorkRequestBuilder<MediaSyncWorker>(
                6, TimeUnit.HOURS
            ).setInputData(workDataOf(MediaSyncWorker.KEY_FULL to true))
                // First run 6 h after install, not immediately on first open
                .setInitialDelay(6, TimeUnit.HOURS)
                .build()
            // Renamed so existing installs register it once with the full-reconcile flag and
            // the initial delay (KEEP would keep the old request); the old entry is removed.
            WorkManager.getInstance(this@GalleryApplication).cancelUniqueWork("MediaSyncWorkerPeriodic")
            WorkManager.getInstance(this@GalleryApplication).enqueueUniquePeriodicWork(
                "MediaSyncWorkerPeriodicFull",
                ExistingPeriodicWorkPolicy.KEEP,
                syncPeriodicRequest
            )

            // Geocode photos to populate Places clusters
            val geocodeRequest = OneTimeWorkRequestBuilder<ReverseGeocodeWorker>().build()
            WorkManager.getInstance(this@GalleryApplication)
                .enqueueUniqueWork("ReverseGeocodeWorker", ExistingWorkPolicy.KEEP, geocodeRequest)

            val geocodePeriodicRequest = PeriodicWorkRequestBuilder<ReverseGeocodeWorker>(
                24, TimeUnit.HOURS
            ).build()
            WorkManager.getInstance(this@GalleryApplication).enqueueUniquePeriodicWork(
                "ReverseGeocodeWorkerPeriodic",
                ExistingPeriodicWorkPolicy.KEEP,
                geocodePeriodicRequest
            )

            // Offline perceptual hash & sharpness indexing during idle charging (#51)
            val cleanupConstraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .setRequiresCharging(true)
                .build()
            val cleanupPeriodicRequest = PeriodicWorkRequestBuilder<PhotoCleanupIndexWorker>(
                24, TimeUnit.HOURS
            ).setConstraints(cleanupConstraints).build()
            WorkManager.getInstance(this@GalleryApplication).enqueueUniquePeriodicWork(
                "PhotoCleanupIndexWorkerPeriodic",
                ExistingPeriodicWorkPolicy.KEEP,
                cleanupPeriodicRequest
            )

            val autoCleanEnabled = settingsRepo.autoCleanTrashEnabledFlow.first()
            if (autoCleanEnabled) {
                val days = settingsRepo.autoCleanTrashDaysFlow.first()
                val constraints = Constraints.Builder()
                    .setRequiresBatteryNotLow(false)
                    .build()
                val workRequest = PeriodicWorkRequestBuilder<AutoCleanTrashWorker>(
                    24, TimeUnit.HOURS
                )
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(this@GalleryApplication).enqueueUniquePeriodicWork(
                    "AutoCleanTrashWorker",
                    ExistingPeriodicWorkPolicy.UPDATE,
                    workRequest
                )
            }

            val autoCheckUpdates = settingsRepo.autoCheckUpdatesFlow.first()
            if (autoCheckUpdates) {
                UpdateCheckWorker.schedulePeriodic(this@GalleryApplication)
            }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val decodeParallelism = Runtime.getRuntime().availableProcessors().coerceIn(6, 8)
        return ImageLoader.Builder(context)
            .coroutineContext(Dispatchers.IO.limitedParallelism(decodeParallelism))
            .components {
                // Support high-performance system thumbnails for local MediaStore items
                add(MediaStoreThumbnailFetcher.Factory(context))
                add(MediaStoreThumbnailFetcher.AndroidUriFactory(context))
                // Support camera RAW formats (DNG, CR2, CR3, NEF, ARW, ORF, RAF, RW2)
                add(RawImageFetcher.Factory(context))
                add(RawImageFetcher.AndroidUriFactory(context))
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
        if (level == TRIM_MEMORY_RUNNING_CRITICAL || level >= TRIM_MEMORY_COMPLETE) {
            runCatching {
                SingletonImageLoader.get(this).memoryCache?.clear()
            }.onFailure { e ->
                Log.w("GalleryApplication", "Failed clearing image memory cache: ${e.message}")
            }
        }
    }
}
