package com.inferno.gallery.data.cloud

import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.data.db.DatabaseProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Result of evaluating whether a single synced local item is eligible for local space reclamation.
 */
enum class OffloadEligibility {
    ELIGIBLE,
    SKIP_NOT_SYNCED,
    SKIP_NO_LOCAL_COPY,
    SKIP_PINNED_ITEM,
    SKIP_PINNED_ALBUM,
    SKIP_POLICY_KEEP_LOCAL,
    SKIP_WITHIN_RETENTION,
    SKIP_MISSING_PREVIEW
}

data class VerifiedOffloadItem(
    val cloudEntity: CloudMediaEntity,
    val localEntity: CoreMediaEntity,
    val localUri: Uri
)

data class StorageCleanupResult(
    val reclaimedCount: Int = 0,
    val reclaimedBytes: Long = 0L,
    val skippedCount: Int = 0,
    /**
     * On Android 11+ without All-Files access, Scoped Storage requires user confirmation via
     * [MediaStore.createDeleteRequest]. When non-null, the UI launches this PendingIntent and
     * calls [StorageOptimizer.finalizeScopedOffload] upon `RESULT_OK`.
     */
    val pendingDeleteIntent: PendingIntent? = null,
    val pendingItems: List<VerifiedOffloadItem> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Pure policy evaluation logic - unit-tested directly on JVM to guarantee zero-data-loss invariants.
 */
object StorageOptimizationPolicy {
    fun evaluateCandidate(
        entity: CloudMediaEntity,
        albumRule: CloudAlbumRuleEntity?,
        settings: CloudSettings,
        nowEpochSec: Long,
        previewValid: Boolean,
        ignoreRetentionForManualCleanup: Boolean = false
    ): OffloadEligibility {
        if (entity.parsedSyncState != CloudSyncState.SYNCED) return OffloadEligibility.SKIP_NOT_SYNCED
        if (entity.localMediaId == null) return OffloadEligibility.SKIP_NO_LOCAL_COPY
        if (entity.isPinned) return OffloadEligibility.SKIP_PINNED_ITEM
        if (albumRule?.isPinnedOffline == true) return OffloadEligibility.SKIP_PINNED_ALBUM
        if (!previewValid) return OffloadEligibility.SKIP_MISSING_PREVIEW

        val effectivePolicy = if (entity.isVideo) {
            albumRule?.videoOffloadPolicy?.let { runCatching { MediaOffloadPolicy.valueOf(it) }.getOrNull() }
                ?: settings.videoOffloadPolicy
        } else {
            albumRule?.photoOffloadPolicy?.let { runCatching { MediaOffloadPolicy.valueOf(it) }.getOrNull() }
                ?: settings.photoOffloadPolicy
        }
        if (!ignoreRetentionForManualCleanup && effectivePolicy == MediaOffloadPolicy.KEEP_LOCAL) {
            return OffloadEligibility.SKIP_POLICY_KEEP_LOCAL
        }

        if (!ignoreRetentionForManualCleanup) {
            val retentionDays = albumRule?.retentionDaysOverride ?: settings.retentionDays
            val retentionSec = retentionDays.coerceAtLeast(0).toLong() * 86_400L
            val itemTimestampSec = normalizeToSeconds(entity.dateAdded)
            if (retentionSec > 0L && (nowEpochSec - itemTimestampSec) < retentionSec) {
                return OffloadEligibility.SKIP_WITHIN_RETENTION
            }
        }

        return OffloadEligibility.ELIGIBLE
    }

    internal fun normalizeToSeconds(ts: Long): Long =
        if (ts > 100_000_000_000L) ts / 1000L else ts
}

/**
 * Safely reclaims local device storage by removing local originals ONLY after:
 * 1. Checking pin status (item & album), sync state, retention policy, and photo/video rules.
 * 2. Verifying the persistent local WebP preview exists and decodes cleanly.
 * 3. Performing a live WebDAV `HEAD` check against Copyparty confirming remote existence,
 *    exact byte size match, and ETag consistency.
 * 4. Inserting the unified `photon-cloud://<cloudId>` entry into `core_media` before removing the local copy.
 *
 * Local storage optimization NEVER deletes remote originals and NEVER overwrites DCIM files.
 */
class StorageOptimizer(private val appContext: Context) {

    private val db get() = DatabaseProvider.getDatabase(appContext)
    private val settingsRepo get() = CloudSettingsRepository.getInstance(appContext)
    private val credentialStore get() = CloudCredentialStore.getInstance(appContext)
    private val previewGenerator by lazy { PreviewGenerator(appContext) }

    fun getDeviceStorageInfo(): Pair<Long, Long> {
        return try {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            stat.availableBytes to stat.totalBytes
        } catch (_: Throwable) {
            0L to 0L
        }
    }

    /**
     * Estimates how many items and bytes are eligible for local cleanup without performing any network calls.
     */
    suspend fun estimateReclaimable(manualCleanup: Boolean = false): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val settings = settingsRepo.getSettings()
        val candidates = db.cloudMediaDao().getOffloadCandidates()
        val rules = db.cloudAlbumRuleDao().getAll().associateBy { it.bucketName }
        val validPreviewNames = previewGenerator.snapshotValidPreviewNames()
        val nowSec = System.currentTimeMillis() / 1000L

        var count = 0
        var bytes = 0L
        for (item in candidates) {
            val previewOk = item.previewPath?.let { path ->
                validPreviewNames.contains(File(path).name)
            } == true || validPreviewNames.contains("${item.cloudId}.webp")
            val decision = StorageOptimizationPolicy.evaluateCandidate(
                entity = item,
                albumRule = rules[item.bucketName],
                settings = settings,
                nowEpochSec = nowSec,
                previewValid = previewOk,
                ignoreRetentionForManualCleanup = manualCleanup
            )
            if (decision == OffloadEligibility.ELIGIBLE) {
                count++
                bytes += item.sizeBytes.coerceAtLeast(0L)
            }
        }
        count to bytes
    }

    /**
     * Runs storage optimization.
     * - When [manualCleanup] is false, stops once free storage exceeds `settings.minFreeStorageGb`
     *   (or if `autoOptimizeStorage` is disabled, does nothing).
     * - When [manualCleanup] is true, reclaims all verified non-pinned synced originals.
     */
    suspend fun optimizeStorage(
        manualCleanup: Boolean = false,
        maxItemsPerPass: Int = 200
    ): StorageCleanupResult = withContext(Dispatchers.IO) {
        val settings = settingsRepo.getSettings()
        if (!settings.enabled || settings.serverUrl.isBlank()) {
            return@withContext StorageCleanupResult(errorMessage = "Cloud sync is not configured.")
        }
        if (!manualCleanup && !settings.autoOptimizeStorage) {
            return@withContext StorageCleanupResult()
        }

        val (freeBytes, _) = getDeviceStorageInfo()
        val minFreeBytes = settings.minFreeStorageGb.toLong() * 1024L * 1024L * 1024L
        if (!manualCleanup && freeBytes >= minFreeBytes) {
            return@withContext StorageCleanupResult()
        }

        val client = WebDavClient(
            baseUrl = settings.serverUrl,
            credentials = credentialStore.loadCredentials(),
            allowSelfSignedCerts = settings.allowSelfSignedCerts
        )

        val candidates = db.cloudMediaDao().getOffloadCandidates()
        val rules = db.cloudAlbumRuleDao().getAll().associateBy { it.bucketName }
        val nowSec = System.currentTimeMillis() / 1000L

        val verified = mutableListOf<VerifiedOffloadItem>()
        var skipped = 0
        var projectedReclaim = 0L

        for (candidate in candidates) {
            if (verified.size >= maxItemsPerPass) break
            if (!manualCleanup && (freeBytes + projectedReclaim) >= minFreeBytes) break

            val localId = candidate.localMediaId ?: continue
            val localEntity = db.mediaDao().getMediaById(localId)
            if (localEntity == null) {
                skipped++
                continue
            }

            // Ensure persistent local WebP preview exists before evaluating offload eligibility:
            // if the synced local photo doesn't have a valid preview yet, generate one right now!
            var effectiveCandidate = candidate
            var previewValid = previewGenerator.verifyPreviewValid(candidate.previewPath)
            if (!previewValid) {
                // Only spend CPU generating a preview if the item would otherwise be eligible
                val preCheck = StorageOptimizationPolicy.evaluateCandidate(
                    entity = candidate,
                    albumRule = rules[candidate.bucketName],
                    settings = settings,
                    nowEpochSec = nowSec,
                    previewValid = true,
                    ignoreRetentionForManualCleanup = manualCleanup
                )
                if (preCheck == OffloadEligibility.ELIGIBLE) {
                    val generated = previewGenerator.generatePreview(
                        cloudId = candidate.cloudId,
                        sourceUri = runCatching { Uri.parse(localEntity.uriString) }.getOrNull(),
                        sourceFilePath = localEntity.filePath,
                        isVideo = candidate.isVideo,
                        settings = settings
                    )
                    if (generated != null && previewGenerator.verifyPreviewValid(generated.file.absolutePath)) {
                        db.cloudMediaDao().updatePreview(
                            candidate.cloudId,
                            generated.file.absolutePath,
                            generated.sizeBytes
                        )
                        effectiveCandidate = candidate.copy(
                            previewPath = generated.file.absolutePath,
                            previewSizeBytes = generated.sizeBytes
                        )
                        previewValid = true
                    }
                }
            }

            val eligibility = StorageOptimizationPolicy.evaluateCandidate(
                entity = effectiveCandidate,
                albumRule = rules[effectiveCandidate.bucketName],
                settings = settings,
                nowEpochSec = nowSec,
                previewValid = previewValid,
                ignoreRetentionForManualCleanup = manualCleanup
            )
            if (eligibility != OffloadEligibility.ELIGIBLE) {
                skipped++
                continue
            }

            // MANDATORY SAFETY GATE: Live remote HEAD verification before removing local original
            val head = runCatching { client.headFile(effectiveCandidate.remotePath) }.getOrNull()
            val remoteVerified = head != null &&
                head.exists &&
                (effectiveCandidate.sizeBytes <= 0L || head.contentLength == effectiveCandidate.sizeBytes) &&
                (effectiveCandidate.remoteEtag.isNullOrBlank() || head.etag.isNullOrBlank() || head.etag == effectiveCandidate.remoteEtag)

            if (!remoteVerified) {
                skipped++
                continue
            }

            val uri = runCatching { Uri.parse(localEntity.uriString) }.getOrNull() ?: continue
            verified.add(VerifiedOffloadItem(effectiveCandidate, localEntity, uri))
            projectedReclaim += effectiveCandidate.sizeBytes.coerceAtLeast(0L)
        }

        if (verified.isEmpty()) {
            return@withContext StorageCleanupResult(skippedCount = skipped)
        }

        val hasAllFilesAccess = try {
            Environment.isExternalStorageManager()
        } catch (_: Throwable) {
            false
        }

        if (hasAllFilesAccess) {
            val (reclaimedCount, reclaimedBytes) = finalizeDirectOffload(verified)
            StorageCleanupResult(
                reclaimedCount = reclaimedCount,
                reclaimedBytes = reclaimedBytes,
                skippedCount = skipped
            )
        } else {
            // Respect Android Scoped Storage via MediaStore.createDeleteRequest
            val contentUris = verified.map { it.localUri }.filter { it.scheme == "content" }
            if (contentUris.isEmpty()) {
                return@withContext StorageCleanupResult(skippedCount = skipped)
            }
            val pendingIntent = MediaStore.createDeleteRequest(appContext.contentResolver, contentUris)
            StorageCleanupResult(
                skippedCount = skipped,
                pendingDeleteIntent = pendingIntent,
                pendingItems = verified
            )
        }
    }

    /**
     * Direct offload when `MANAGE_EXTERNAL_STORAGE` is granted:
     * 1. Upserts the synthetic `photon-cloud://` row into `core_media` FIRST (zero UI flicker/loss).
     * 2. Marks `cloud_media` as `REMOTE_ONLY`.
     * 3. Removes the local file & old MediaStore row.
     */
    private suspend fun finalizeDirectOffload(items: List<VerifiedOffloadItem>): Pair<Int, Long> = withContext(Dispatchers.IO) {
        var count = 0
        var bytes = 0L
        for (item in items) {
            // Re-verify preview right before delete
            if (!previewGenerator.verifyPreviewValid(item.cloudEntity.previewPath)) continue

            // Insert synthetic remote-only row into core_media first so timeline stays continuous
            db.mediaDao().insert(buildSyntheticCoreMedia(item.cloudEntity, item.localEntity))
            db.cloudMediaDao().markOffloadedToRemoteOnly(item.cloudEntity.cloudId)

            val deleted = deleteLocalOriginal(item.localEntity, item.localUri)
            if (deleted) {
                db.mediaDao().deleteByIds(listOf(item.localEntity.id))
                count++
                bytes += item.cloudEntity.sizeBytes.coerceAtLeast(0L)
            } else {
                // Roll back synthetic row if local deletion failed
                db.mediaDao().deleteByIds(listOf(item.cloudEntity.syntheticMediaId))
                db.cloudMediaDao().relinkLocalMedia(item.cloudEntity.cloudId, item.localEntity.id)
            }
        }
        count to bytes
    }

    /**
     * Called by UI after the user approves the Scoped Storage `MediaStore.createDeleteRequest` dialog.
     */
    suspend fun finalizeScopedOffload(items: List<VerifiedOffloadItem>): Pair<Int, Long> = withContext(Dispatchers.IO) {
        var count = 0
        var bytes = 0L
        for (item in items) {
            db.mediaDao().insert(buildSyntheticCoreMedia(item.cloudEntity, item.localEntity))
            db.cloudMediaDao().markOffloadedToRemoteOnly(item.cloudEntity.cloudId)
            db.mediaDao().deleteByIds(listOf(item.localEntity.id))
            count++
            bytes += item.cloudEntity.sizeBytes.coerceAtLeast(0L)
        }
        count to bytes
    }

    private fun deleteLocalOriginal(localEntity: CoreMediaEntity, localUri: Uri): Boolean {
        return try {
            val resolverDeleted = if (localUri.scheme == "content") {
                appContext.contentResolver.delete(localUri, null, null) > 0
            } else false
            val fileDeleted = if (localEntity.filePath.isNotBlank()) {
                val f = File(localEntity.filePath)
                if (f.exists()) f.delete() else true
            } else resolverDeleted
            resolverDeleted || fileDeleted
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        fun buildSyntheticCoreMedia(
            cloud: CloudMediaEntity,
            localTemplate: CoreMediaEntity? = null
        ): CoreMediaEntity {
            return CoreMediaEntity(
                id = cloud.syntheticMediaId,
                uriString = CloudUriContract.buildUriString(cloud.cloudId),
                filePath = "",
                bucketName = localTemplate?.bucketName ?: cloud.bucketName,
                dateAdded = localTemplate?.dateAdded ?: cloud.dateAdded,
                dateModified = localTemplate?.dateModified ?: cloud.dateModified,
                size = localTemplate?.size ?: cloud.sizeBytes,
                name = localTemplate?.name ?: cloud.fileName,
                mimeType = localTemplate?.mimeType ?: cloud.mimeType,
                isVideo = localTemplate?.isVideo ?: cloud.isVideo,
                durationMs = localTemplate?.durationMs ?: cloud.durationMs,
                isIndexedOcr = localTemplate?.isIndexedOcr ?: false,
                isIndexedFaces = localTemplate?.isIndexedFaces ?: false,
                pHash = localTemplate?.pHash,
                latitude = localTemplate?.latitude ?: cloud.latitude,
                longitude = localTemplate?.longitude ?: cloud.longitude,
                fileHash = localTemplate?.fileHash ?: cloud.sha256
            )
        }
    }
}
