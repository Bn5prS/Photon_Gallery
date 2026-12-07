package com.inferno.gallery.workers

import android.content.Context
import android.location.Geocoder
import android.os.Build
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.db.GeocodedLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

class ReverseGeocodeWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "ReverseGeocodeWorker"
        private const val NO_GPS_PREFS = "reverse_geocode_no_gps_checked"

        fun buildConstraints(): androidx.work.Constraints = androidx.work.Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .setRequiredNetworkType(androidx.work.NetworkType.UNMETERED)
            .build()
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        } catch (_: Throwable) {}
        val database = DatabaseProvider.getDatabase(applicationContext)
        val mediaDao = database.mediaDao()
        val placesDao = database.placesDao()

        try {
            // STEP 1: Scan EXIF GPS metadata for any local images in core_media that haven't been checked yet
            val noGpsPrefs = applicationContext.getSharedPreferences(NO_GPS_PREFS, Context.MODE_PRIVATE)
            val checkedNoGps = noGpsPrefs.all
            val needsGps = mediaDao.getMediaNeedingGps().filter { entity ->
                (checkedNoGps[entity.id.toString()] as? Number)?.toLong() != entity.dateModified
            }
            if (needsGps.isNotEmpty()) {
                Log.d(TAG, "Scanning EXIF GPS for ${needsGps.size} unindexed local photos...")
                val batchSize = 100
                val newlyCheckedNoGps = mutableListOf<Pair<Long, Long>>()
                for (batch in needsGps.chunked(batchSize)) {
                    if (isStopped) break
                    val updates = batch.mapNotNull { entity ->
                        try {
                            val file = if (entity.filePath.isNotEmpty()) File(entity.filePath) else null
                            if (file != null && file.exists()) {
                                val exif = androidx.exifinterface.media.ExifInterface(entity.filePath)
                                val latLong = exif.latLong
                                if (latLong != null && latLong.size >= 2 && (latLong[0] != 0.0 || latLong[1] != 0.0)) {
                                    entity.copy(latitude = latLong[0], longitude = latLong[1])
                                } else {
                                    newlyCheckedNoGps.add(entity.id to entity.dateModified)
                                    null
                                }
                            } else {
                                newlyCheckedNoGps.add(entity.id to entity.dateModified)
                                null
                            }
                        } catch (_: Exception) {
                            newlyCheckedNoGps.add(entity.id to entity.dateModified)
                            null
                        }
                    }
                    if (updates.isNotEmpty()) {
                        mediaDao.insertAll(updates)
                    }
                }
                if (newlyCheckedNoGps.isNotEmpty()) {
                    noGpsPrefs.edit().apply {
                        for ((id, mod) in newlyCheckedNoGps) {
                            putLong(id.toString(), mod)
                        }
                    }.apply()
                }
            }
            if (isStopped) return@withContext Result.retry()

            // STEP 2: Now find all geotagged photos that haven't been reverse-geocoded into place names
            val allGeotagged = mediaDao.getGeotaggedMedia()
            if (allGeotagged.isEmpty()) {
                Log.d(TAG, "No geotagged media found in database.")
                return@withContext Result.success()
            }

            val alreadyProcessedIds = placesDao.getAllGeocodedMediaIds().toSet()
            val toProcess = allGeotagged.filter { it.id !in alreadyProcessedIds }
            if (toProcess.isEmpty()) {
                Log.d(TAG, "All ${allGeotagged.size} geotagged photos are already reverse-geocoded.")
                return@withContext Result.success()
            }

            Log.d(TAG, "Reverse geocoding ${toProcess.size} geotagged photos...")
            val geocoder = if (Geocoder.isPresent()) Geocoder(applicationContext, Locale.getDefault()) else null
            val chunk = toProcess.take(250)
            val locations = mutableListOf<GeocodedLocation>()

            for (media in chunk) {
                if (isStopped) break
                val lat = media.latitude
                val lon = media.longitude
                if (lat != null && lon != null) {
                    val placeName = if (geocoder != null) {
                        getPlaceName(geocoder, lat, lon)
                    } else null

                    val resolvedPlace = placeName ?: String.format(Locale.US, "Location (%.2f, %.2f)", lat, lon)
                    locations.add(
                        GeocodedLocation(
                            mediaId = media.id,
                            placeName = resolvedPlace,
                            adminArea = null
                        )
                    )
                }
            }

            if (locations.isNotEmpty()) {
                placesDao.insertGeocodedLocations(locations)
                Log.d(TAG, "Successfully inserted ${locations.size} reverse-geocoded locations.")
            }

            if (toProcess.size > chunk.size) {
                return@withContext Result.retry()
            }

            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Error in ReverseGeocodeWorker", e)
            Result.retry()
        }
    }

    private suspend fun getPlaceName(geocoder: Geocoder, latitude: Double, longitude: Double): String? {
        return withTimeoutOrNull(3500L) {
            suspendCancellableCoroutine { continuation ->
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                            val address = addresses.firstOrNull()
                            val place = address?.locality
                                ?: address?.subLocality
                                ?: address?.subAdminArea
                                ?: address?.adminArea
                                ?: address?.countryName
                                ?: address?.featureName
                            if (continuation.isActive) {
                                continuation.resume(place)
                            }
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        val addresses = geocoder.getFromLocation(latitude, longitude, 1)
                        val address = addresses?.firstOrNull()
                        val place = address?.locality
                            ?: address?.subLocality
                            ?: address?.subAdminArea
                            ?: address?.adminArea
                            ?: address?.countryName
                            ?: address?.featureName
                        if (continuation.isActive) {
                            continuation.resume(place)
                        }
                    }
                } catch (e: Exception) {
                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }
            }
        }
    }
}
