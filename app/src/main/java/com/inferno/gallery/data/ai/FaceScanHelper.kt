package com.inferno.gallery.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.inferno.gallery.data.db.FaceDao
import com.inferno.gallery.data.db.FaceEntity
import com.inferno.gallery.data.db.GalleryDatabase
import com.inferno.gallery.data.db.MediaFaceStatusEntity
import com.inferno.gallery.data.decoder.RawImageHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pure 2D bounding box independent of Android [Rect] stubs so tile geometry and NMS are JVM-testable.
 */
data class FaceBox2D(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val area: Float get() = width * height
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun intersectionArea(other: FaceBox2D): Float {
        val ix1 = max(left, other.left)
        val iy1 = max(top, other.top)
        val ix2 = min(right, other.right)
        val iy2 = min(bottom, other.bottom)
        if (ix2 <= ix1 || iy2 <= iy1) return 0f
        return (ix2 - ix1) * (iy2 - iy1)
    }

    fun iou(other: FaceBox2D): Float {
        val inter = intersectionArea(other)
        if (inter <= 0f) return 0f
        val union = area + other.area - inter
        return if (union > 1e-6f) inter / union else 0f
    }

    fun ioMin(other: FaceBox2D): Float {
        val inter = intersectionArea(other)
        if (inter <= 0f) return 0f
        val minArea = min(area, other.area)
        return if (minArea > 1e-6f) inter / minArea else 0f
    }
}

data class RankedFaceBox(
    val index: Int,
    val box: FaceBox2D,
    val score: Float
)

data class VideoFaceSample(
    val embedding: FloatArray,
    val qualityScore: Float
)

object FaceScanHelper {
    private const val TAG = "FaceScanHelper"
    /** Per-step times of a Faces scan, to find what limits its speed: `adb logcat -s FaceTiming`. */
    internal const val TIMING_TAG = "FaceTiming"
    const val MAX_THUMBNAIL_DIM = 2048
    const val MAX_VIDEO_DURATION_MS = AiIndexingQueryBuilder.MAX_FACE_VIDEO_DURATION_MS
    const val VIDEO_FRAME_MAX_DIM = 960
    const val VIDEO_SAME_IDENTITY_DEDUP_SIM = 0.53f
    const val MAX_DISTINCT_FACES_PER_VIDEO = 8
    private const val MAX_YAW_DEG = 68f
    private const val MAX_PITCH_DEG = 55f
    private const val TILE_SCORE_THRESHOLD = 0.68f
    private const val STEEP_PROFILE_MIN_CONFIDENCE = 0.72f
    private const val NEW_CLUSTER_PROMOTION_CONFIDENCE = 0.76f

    // Session cache so we don't repeatedly scan the same zero-face photo in ExifDetailsSheet
    val scannedSessionIds: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    internal sealed class SampledDecodeOutcome {
        data class Success(val bitmap: Bitmap) : SampledDecodeOutcome()
        data object PermanentFailure : SampledDecodeOutcome()
        data class TransientFailure(val reason: String) : SampledDecodeOutcome()
    }

    internal fun isTransientScanFailure(error: Throwable): Boolean = when (error) {
        is CancellationException -> true
        is SecurityException -> true
        is FileNotFoundException -> false
        is IOException -> true
        is OutOfMemoryError -> true
        else -> false
    }

    private data class CandidateDetection(
        val box: FaceBox2D,
        val rect: Rect,
        val landmarks: DetectedFaceLandmarks,
        val qualityScore: Float,
        val rankScore: Float,
        val detectionConfidence: Float
    )

    internal class PreparedFaceObservation(
        val normLeft: Float,
        val normTop: Float,
        val normRight: Float,
        val normBottom: Float,
        val qualityScore: Float,
        val allowImmediatePromotion: Boolean,
        val embedding: FloatArray,
        val writeCrop: (File) -> Unit
    )

    /**
     * Pure JVM-testable sparse keyframe schedule (`OPTION_CLOSEST_SYNC` timestamps in microseconds).
     * Returns empty for videos exceeding [MAX_VIDEO_DURATION_MS] so movies/recordings are skipped.
     */
    fun computeVideoSampleTimestampsUs(
        durationMs: Long,
        maxDurationMs: Long = MAX_VIDEO_DURATION_MS
    ): List<Long> {
        if (durationMs > maxDurationMs) return emptyList()
        if (durationMs <= 0L) return listOf(0L)
        val fractions = when {
            durationMs <= 5_000L -> doubleArrayOf(0.20, 0.65)
            durationMs <= 30_000L -> doubleArrayOf(0.15, 0.50, 0.85)
            durationMs <= 120_000L -> doubleArrayOf(0.12, 0.36, 0.62, 0.86)
            else -> doubleArrayOf(0.10, 0.30, 0.50, 0.70, 0.88)
        }
        val maxSeekMs = (durationMs - 100L).coerceAtLeast(0L)
        return fractions
            .map { frac -> ((durationMs * frac).roundToLong().coerceIn(0L, maxSeekMs)) * 1000L }
            .distinct()
    }

    /**
     * Pure JVM-testable intra-video identity deduplicator: keeps only the highest-[qualityScore]
     * observation per distinct person inside one video so multi-frame clips do not bloat clusters.
     */
    fun selectDistinctVideoFaceIndices(
        samples: List<VideoFaceSample>,
        sameIdentityThreshold: Float = VIDEO_SAME_IDENTITY_DEDUP_SIM,
        maxFacesPerVideo: Int = MAX_DISTINCT_FACES_PER_VIDEO
    ): List<Int> {
        if (samples.isEmpty() || maxFacesPerVideo <= 0) return emptyList()
        val ordered = samples.indices.sortedByDescending { samples[it].qualityScore }
        val kept = ArrayList<Int>(min(maxFacesPerVideo, samples.size))
        for (idx in ordered) {
            if (kept.size >= maxFacesPerVideo) break
            val emb = samples[idx].embedding
            val duplicate = kept.any { keptIdx ->
                FaceRecognitionEngine.cosineSimilarity(emb, samples[keptIdx].embedding) >= sameIdentityThreshold
            }
            if (!duplicate) {
                kept.add(idx)
            }
        }
        return kept
    }

    /**
     * Rejects severely underexposed, blown-out, or featureless flat crops (e.g., dark shadows,
     * glare patches, blank walls) whose MobileFaceNet embeddings collapse into generic noise
     * and falsely cluster unrelated non-faces together.
     */
    fun isCropLightingUsable(lumaSamples: FloatArray): Boolean {
        if (lumaSamples.isEmpty()) return false
        var sum = 0.0
        var darkCount = 0
        var brightCount = 0
        for (luma in lumaSamples) {
            sum += luma
            if (luma < 14f) darkCount++
            if (luma > 246f) brightCount++
        }
        val n = lumaSamples.size.toDouble()
        val mean = sum / n
        var varianceSum = 0.0
        for (luma in lumaSamples) {
            val d = luma - mean
            varianceSum += d * d
        }
        val stdDev = kotlin.math.sqrt(varianceSum / n).toFloat()
        val darkRatio = darkCount / n
        val brightRatio = brightCount / n

        if (stdDev < 10.5f) return false
        if (mean < 16.0 && darkRatio > 0.85) return false
        if (mean > 242.0 && brightRatio > 0.85) return false
        return true
    }

    /**
     * Evaluates central facial region lighting/contrast on an aligned 112×112 RGB bitmap.
     */
    fun isAlignedFaceCropUsable(aligned112: Bitmap): Boolean {
        if (aligned112.isRecycled || aligned112.width < 32 || aligned112.height < 32) return false
        val x0 = (aligned112.width * 0.18f).roundToInt().coerceIn(0, aligned112.width - 1)
        val y0 = (aligned112.height * 0.18f).roundToInt().coerceIn(0, aligned112.height - 1)
        val rw = (aligned112.width * 0.64f).roundToInt().coerceIn(1, aligned112.width - x0)
        val rh = (aligned112.height * 0.72f).roundToInt().coerceIn(1, aligned112.height - y0)
        val pixels = IntArray(rw * rh)
        aligned112.getPixels(pixels, 0, rw, x0, y0, rw, rh)
        // Subsample every 2nd pixel for negligible CPU overhead
        val sampleCount = (pixels.size + 1) / 2
        val lumas = FloatArray(sampleCount)
        var idx = 0
        var pIdx = 0
        while (pIdx < pixels.size && idx < sampleCount) {
            val p = pixels[pIdx]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            lumas[idx++] = 0.299f * r + 0.587f * g + 0.114f * b
            pIdx += 2
        }
        return isCropLightingUsable(lumas)
    }

    fun getFaceCropDir(context: Context): File = File(context.filesDir, "face_crops").apply {
        if (!exists()) mkdirs()
    }

    /**
     * Triggers overlapping high-resolution tile passes ONLY on multi-person scenes (`>= 2` faces)
     * or wide shots with small/medium faces (`< 20%` of max image dimension). Closeup selfies
     * and 0-face photos pay zero extra detection cost.
     */
    fun shouldRunTileScan(
        imageWidth: Int,
        imageHeight: Int,
        fullPassBoxes: List<FaceBox2D>
    ): Boolean {
        if (min(imageWidth, imageHeight) < 800) return false
        if (fullPassBoxes.isEmpty()) return false
        if (fullPassBoxes.size >= 2) return true
        val maxDim = max(imageWidth, imageHeight).toFloat()
        return fullPassBoxes.any { max(it.width, it.height) < maxDim * 0.20f }
    }

    /**
     * Generates 5 overlapping ~62%-span tiles (4 corners + center window) so every small face in a
     * group photo — including faces straddling the horizontal/vertical midlines — sits uncut inside
     * at least one tile before YuNet's input downscaler runs.
     */
    fun computeScanTiles(imageWidth: Int, imageHeight: Int): List<FaceBox2D> {
        if (imageWidth < 600 || imageHeight < 600) return emptyList()
        val tileW = (imageWidth * 0.62f).roundToInt().coerceIn(1, imageWidth)
        val tileH = (imageHeight * 0.62f).roundToInt().coerceIn(1, imageHeight)
        val rightX = (imageWidth - tileW).coerceAtLeast(0)
        val bottomY = (imageHeight - tileH).coerceAtLeast(0)
        val midX = (rightX / 2).coerceAtLeast(0)
        val midY = (bottomY / 2).coerceAtLeast(0)

        return listOf(
            FaceBox2D(0f, 0f, tileW.toFloat(), tileH.toFloat()),
            FaceBox2D(rightX.toFloat(), 0f, (rightX + tileW).toFloat(), tileH.toFloat()),
            FaceBox2D(0f, bottomY.toFloat(), tileW.toFloat(), (bottomY + tileH).toFloat()),
            FaceBox2D(rightX.toFloat(), bottomY.toFloat(), (rightX + tileW).toFloat(), (bottomY + tileH).toFloat()),
            FaceBox2D(midX.toFloat(), midY.toFloat(), (midX + tileW).toFloat(), (midY + tileH).toFloat())
        ).distinct()
    }

    /**
     * Non-maximum suppression across full-frame and tile detections. Prefers candidates with richer
     * landmarks / sharper tile crops while preserving closely-spaced neighbors in dense crowds.
     */
    fun deduplicateRankedBoxes(candidates: List<RankedFaceBox>): List<RankedFaceBox> {
        if (candidates.size <= 1) return candidates
        val sorted = candidates.sortedByDescending { it.score }
        val kept = ArrayList<RankedFaceBox>(sorted.size)
        for (cand in sorted) {
            val isDuplicate = kept.any { winner ->
                val iou = cand.box.iou(winner.box)
                if (iou >= 0.38f) {
                    true
                } else {
                    val ioMin = cand.box.ioMin(winner.box)
                    val centerDist = hypot(
                        (cand.box.centerX - winner.box.centerX).toDouble(),
                        (cand.box.centerY - winner.box.centerY).toDouble()
                    ).toFloat()
                    val refDim = min(
                        max(cand.box.width, cand.box.height),
                        max(winner.box.width, winner.box.height)
                    )
                    ioMin >= 0.68f && centerDist < 0.45f * refDim
                }
            }
            if (!isDuplicate) {
                kept.add(cand)
            }
        }
        return kept
    }

    private fun extractCandidate(
        face: DetectedFace,
        offsetX: Int,
        offsetY: Int,
        imageWidth: Int,
        imageHeight: Int,
        fromTile: Boolean
    ): CandidateDetection? {
        val left = (face.box.left.roundToInt() + offsetX).coerceIn(0, imageWidth)
        val top = (face.box.top.roundToInt() + offsetY).coerceIn(0, imageHeight)
        val right = (face.box.right.roundToInt() + offsetX).coerceIn(0, imageWidth)
        val bottom = (face.box.bottom.roundToInt() + offsetY).coerceIn(0, imageHeight)
        val w = right - left
        val h = bottom - top
        if (w < 28 || h < 28) return null
        val aspect = w.toFloat() / h.toFloat()
        if (aspect < 0.55f || aspect > 1.85f) return null

        val yaw = face.yawDeg
        val pitch = face.pitchDeg
        val roll = face.rollDeg
        if (abs(yaw) > MAX_YAW_DEG || abs(pitch) > MAX_PITCH_DEG) return null
        if (abs(yaw) > 42f && face.confidence < STEEP_PROFILE_MIN_CONFIDENCE) return null

        fun offsetPoint(pt: FacePoint): FacePoint = FacePoint(pt.x + offsetX, pt.y + offsetY)

        // YuNetFaceDetector already reports landmarks in viewer perspective
        // (leftEye/mouthLeft on viewer's left, rightEye/mouthRight on viewer's right).
        val imageLeftEye = offsetPoint(face.leftEye)
        val imageRightEye = offsetPoint(face.rightEye)
        val nose = offsetPoint(face.nose)
        val imageLeftMouth = offsetPoint(face.mouthLeft)
        val imageRightMouth = offsetPoint(face.mouthRight)

        if (!areLandmarksGeometricallyValid(
                left = left.toFloat(),
                top = top.toFloat(),
                right = right.toFloat(),
                bottom = bottom.toFloat(),
                leftEye = imageLeftEye,
                rightEye = imageRightEye,
                nose = nose,
                mouthLeft = imageLeftMouth,
                mouthRight = imageRightMouth,
                yawDeg = yaw,
                rollDeg = roll
            )
        ) {
            return null
        }

        val landmarks = DetectedFaceLandmarks(
            leftEye = imageLeftEye,
            rightEye = imageRightEye,
            nose = nose,
            mouthLeft = imageLeftMouth,
            mouthRight = imageRightMouth,
            yawDeg = yaw,
            pitchDeg = pitch,
            rollDeg = roll
        )

        val poseScore = 1f - (abs(yaw) / MAX_YAW_DEG * 0.55f + abs(pitch) / MAX_PITCH_DEG * 0.45f)
        val sizeBonus = (min(w, h).toFloat() / 90f).coerceIn(0f, 1f) * 0.15f
        val confBonus = face.confidence.coerceIn(0f, 1f) * 0.10f
        val qualityScore = (poseScore * 0.75f + sizeBonus + confBonus).coerceIn(0.15f, 1.0f)
        val rankScore = face.confidence * 25f + qualityScore * 10f + (if (fromTile) 1.5f else 0f)

        return CandidateDetection(
            box = FaceBox2D(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()),
            rect = Rect(left, top, right, bottom),
            landmarks = landmarks,
            qualityScore = qualityScore,
            rankScore = rankScore,
            detectionConfidence = face.confidence
        )
    }

    /** [decoded]: the photo already decoded with [decodeForScan] (parallel scanning decodes ahead). */
    internal suspend fun scanSingleMedia(
        context: Context,
        mediaId: Long,
        filePath: String,
        uri: Uri,
        database: GalleryDatabase,
        engine: FaceRecognitionEngine,
        clusteringManager: FaceClusteringManager,
        detector: YuNetFaceDetector? = null,
        isVideo: Boolean = false,
        durationMs: Long? = null,
        prepared: PreparedImage? = null,
        fullSpeed: Boolean = false
    ): Int = withContext(Dispatchers.IO) {
        if (!FaceRecognitionEngine.isSupported() || !engine.isModelDownloaded()) {
            return@withContext 0
        }
        engine.loadModel()

        val faceDao = database.faceDao()
        val activeDetector = detector ?: YuNetFaceDetector.getInstance(context)
        if (!activeDetector.loadModel()) {
            Log.w(TAG, "YuNet face detector failed to initialize. Skipping mediaId $mediaId without marking as scanned.")
            return@withContext 0
        }

        val faceCropDir = getFaceCropDir(context)
        if (isVideo) {
            scanSingleVideo(
                context = context,
                mediaId = mediaId,
                filePath = filePath,
                uri = uri,
                durationMs = durationMs,
                faceDao = faceDao,
                faceCropDir = faceCropDir,
                engine = engine,
                clusteringManager = clusteringManager,
                activeDetector = activeDetector
            )
        } else {
            scanSingleImage(
                context = context,
                mediaId = mediaId,
                filePath = filePath,
                uri = uri,
                faceDao = faceDao,
                faceCropDir = faceCropDir,
                engine = engine,
                clusteringManager = clusteringManager,
                activeDetector = activeDetector,
                prepared = prepared,
                fullSpeed = fullSpeed
            )
        }
    }

    internal fun decodeForScan(context: Context, filePath: String, uri: Uri): SampledDecodeOutcome =
        decodeSampledBitmapWithOutcome(context, filePath, uri, MAX_THUMBNAIL_DIM)

    /** A photo decoded with its faces found and embedded, not yet saved; [scanSingleMedia] saves it. */
    internal class PreparedImage(
        val decoded: SampledDecodeOutcome,
        internal val faces: kotlin.Result<List<PreparedFaceObservation>>?
    )

    /** Decoding, detection and embeddings for one photo. Safe to run for several photos at once with separate models. */
    internal fun prepareImage(
        context: Context,
        filePath: String,
        uri: Uri,
        engine: FaceRecognitionEngine,
        detector: YuNetFaceDetector
    ): PreparedImage {
        val startMs = android.os.SystemClock.elapsedRealtime()
        val decoded = decodeForScan(context, filePath, uri)
        Log.i(TIMING_TAG, "decode ${android.os.SystemClock.elapsedRealtime() - startMs} ms")
        val bitmap = (decoded as? SampledDecodeOutcome.Success)?.bitmap
        if (bitmap == null || bitmap.isRecycled || bitmap.width < 24 || bitmap.height < 24) return PreparedImage(decoded, null)
        return PreparedImage(decoded, runCatching { detectAndEmbed(bitmap, engine, detector) })
    }

    private suspend fun scanSingleImage(
        context: Context,
        mediaId: Long,
        filePath: String,
        uri: Uri,
        faceDao: FaceDao,
        faceCropDir: File,
        engine: FaceRecognitionEngine,
        clusteringManager: FaceClusteringManager,
        activeDetector: YuNetFaceDetector,
        prepared: PreparedImage?,
        fullSpeed: Boolean
    ): Int {
        val sampledBitmap = when (val decodeOutcome = prepared?.decoded
            ?: com.inferno.gallery.workers.utils.atFullSpeed(fullSpeed) { decodeForScan(context, filePath, uri) }) {
            is SampledDecodeOutcome.Success -> decodeOutcome.bitmap
            SampledDecodeOutcome.PermanentFailure -> {
                markMediaScannedEmpty(faceDao, mediaId)
                return 0
            }
            is SampledDecodeOutcome.TransientFailure -> {
                Log.w(TAG, "Transient decode failure for media $mediaId (${decodeOutcome.reason}); skipping without marking empty.")
                return 0
            }
        }
        if (sampledBitmap.isRecycled || sampledBitmap.width < 24 || sampledBitmap.height < 24) {
            markMediaScannedEmpty(faceDao, mediaId)
            if (!sampledBitmap.isRecycled) {
                sampledBitmap.recycle()
            }
            return 0
        }

        return try {
            val observations = prepared?.faces?.getOrThrow()
                ?: com.inferno.gallery.workers.utils.atFullSpeed(fullSpeed) { detectAndEmbed(sampledBitmap, engine, activeDetector) }

            val saveStartMs = android.os.SystemClock.elapsedRealtime()
            persistMediaFaces(
                mediaId = mediaId,
                observations = observations,
                faceDao = faceDao,
                faceCropDir = faceCropDir,
                clusteringManager = clusteringManager
            ).also {
                Log.i(TIMING_TAG, "save ${android.os.SystemClock.elapsedRealtime() - saveStartMs} ms (${observations.size} faces)")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (isTransientScanFailure(e)) {
                Log.w(TAG, "Transient error scanning faces for media $mediaId: ${e.message}")
            } else {
                Log.w(TAG, "Error scanning faces for media $mediaId: ${e.message}")
                markMediaScannedEmpty(faceDao, mediaId)
            }
            0
        } finally {
            if (!sampledBitmap.isRecycled) {
                sampledBitmap.recycle()
            }
        }
    }

    private fun detectAndEmbed(
        sampledBitmap: Bitmap,
        engine: FaceRecognitionEngine,
        activeDetector: YuNetFaceDetector
    ): List<PreparedFaceObservation> {
            val imgW = sampledBitmap.width
            val imgH = sampledBitmap.height
            val rawCandidates = ArrayList<CandidateDetection>()
            val startMs = android.os.SystemClock.elapsedRealtime()
            var tileCount = 0

            // 1. Full-frame pass
            val fullDetected = activeDetector.detect(sampledBitmap)
            val fullMs = android.os.SystemClock.elapsedRealtime() - startMs
            val fullBoxes = ArrayList<FaceBox2D>(fullDetected.size)
            for (face in fullDetected) {
                fullBoxes += face.box
                extractCandidate(face, 0, 0, imgW, imgH, fromTile = false)?.let { rawCandidates += it }
            }

            // 2. Conditional overlapping tile pass for multi-face / distant-face group photos
            if (!sampledBitmap.isRecycled && shouldRunTileScan(imgW, imgH, fullBoxes)) {
                val tiles = computeScanTiles(imgW, imgH)
                for (tile in tiles) {
                    if (sampledBitmap.isRecycled) break
                    val tx = tile.left.toInt().coerceIn(0, imgW - 1)
                    val ty = tile.top.toInt().coerceIn(0, imgH - 1)
                    val tw = (tile.right.toInt() - tx).coerceIn(1, imgW - tx)
                    val th = (tile.bottom.toInt() - ty).coerceIn(1, imgH - ty)
                    if (tw < 64 || th < 64) continue
                    tileCount++

                    val tileFaces = activeDetector.detect(
                        bitmap = sampledBitmap,
                        scoreThreshold = TILE_SCORE_THRESHOLD,
                        enableCloseupFallback = false,
                        region = android.graphics.Rect(tx, ty, tx + tw, ty + th)
                    )
                    for (face in tileFaces) {
                        extractCandidate(face, tx, ty, imgW, imgH, fromTile = true)?.let {
                            rawCandidates += it
                        }
                    }
                }
            }

            val deduplicated = deduplicateRankedBoxes(
                rawCandidates.mapIndexed { idx, c -> RankedFaceBox(idx, c.box, c.rankScore) }
            ).map { rawCandidates[it.index] }
                .sortedByDescending { it.qualityScore }

            val detectedMs = android.os.SystemClock.elapsedRealtime()
            val observations = ArrayList<PreparedFaceObservation>(deduplicated.size)
            for (det in deduplicated) {
                if (sampledBitmap.isRecycled) break
                val box = det.rect
                val aligned112: Bitmap = FaceNormalizer.alignFacePoseAware(sampledBitmap, det.landmarks)
                    ?: continue
                if (aligned112.isRecycled) continue

                val embedding = try {
                    if (!isAlignedFaceCropUsable(aligned112)) null else engine.extractEmbedding(aligned112)
                } finally {
                    if (aligned112 !== sampledBitmap && !aligned112.isRecycled) {
                        aligned112.recycle()
                    }
                } ?: continue

                observations += PreparedFaceObservation(
                    normLeft = (box.left.toFloat() / imgW).coerceIn(0f, 1f),
                    normTop = (box.top.toFloat() / imgH).coerceIn(0f, 1f),
                    normRight = (box.right.toFloat() / imgW).coerceIn(0f, 1f),
                    normBottom = (box.bottom.toFloat() / imgH).coerceIn(0f, 1f),
                    qualityScore = det.qualityScore,
                    allowImmediatePromotion = det.detectionConfidence >= NEW_CLUSTER_PROMOTION_CONFIDENCE,
                    embedding = embedding,
                    writeCrop = { target ->
                        val avatarBitmap = extractNaturalPortraitCrop(sampledBitmap, box, 160)
                        try {
                            writeWebpCrop(avatarBitmap, target)
                        } finally {
                            if (avatarBitmap !== sampledBitmap && !avatarBitmap.isRecycled) {
                                avatarBitmap.recycle()
                            }
                        }
                    }
                )
            }
            val endMs = android.os.SystemClock.elapsedRealtime()
            Log.i(TIMING_TAG,
                "detect ${fullMs} ms, tiles ${detectedMs - startMs - fullMs} ms ($tileCount), " +
                    "embed ${endMs - detectedMs} ms (${observations.size} of ${deduplicated.size} faces), ${imgW}x$imgH"
            )
            return observations
    }

    private suspend fun scanSingleVideo(
        context: Context,
        mediaId: Long,
        filePath: String,
        uri: Uri,
        durationMs: Long?,
        faceDao: FaceDao,
        faceCropDir: File,
        engine: FaceRecognitionEngine,
        clusteringManager: FaceClusteringManager,
        activeDetector: YuNetFaceDetector
    ): Int {
        if (durationMs != null && durationMs > MAX_VIDEO_DURATION_MS) {
            markMediaScannedEmpty(faceDao, mediaId)
            return 0
        }

        val retriever = MediaMetadataRetriever()
        val capturedCrops = ArrayList<Bitmap>()
        return try {
            val opened = try {
                if (filePath.isNotBlank() && File(filePath).canRead()) {
                    retriever.setDataSource(filePath)
                    true
                } else {
                    false
                }
            } catch (_: Throwable) {
                false
            } || try {
                retriever.setDataSource(context, uri)
                true
            } catch (_: Throwable) {
                false
            }

            if (!opened) {
                markMediaScannedEmpty(faceDao, mediaId)
                return 0
            }

            val resolvedDurationMs = durationMs
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: 0L
            val timestampsUs = computeVideoSampleTimestampsUs(resolvedDurationMs)
            if (timestampsUs.isEmpty()) {
                markMediaScannedEmpty(faceDao, mediaId)
                return 0
            }

            data class VideoCandidate(
                val normLeft: Float,
                val normTop: Float,
                val normRight: Float,
                val normBottom: Float,
                val qualityScore: Float,
                val embedding: FloatArray,
                val avatarCrop: Bitmap
            )

            val allCandidates = ArrayList<VideoCandidate>()
            for (tsUs in timestampsUs) {
                val frame = extractVideoKeyframe(retriever, tsUs) ?: continue
                try {
                    if (frame.isRecycled || frame.width < 24 || frame.height < 24) continue
                    val frameW = frame.width
                    val frameH = frame.height
                    val detected = activeDetector.detect(
                        bitmap = frame,
                        enableCloseupFallback = false
                    )
                    if (detected.isEmpty()) continue

                    val frameCandidates = ArrayList<CandidateDetection>(detected.size)
                    for (face in detected) {
                        extractCandidate(face, 0, 0, frameW, frameH, fromTile = false)?.let {
                            frameCandidates += it
                        }
                    }
                    val dedupFrame = deduplicateRankedBoxes(
                        frameCandidates.mapIndexed { idx, c -> RankedFaceBox(idx, c.box, c.rankScore) }
                    ).map { frameCandidates[it.index] }

                    for (det in dedupFrame) {
                        val aligned112 = FaceNormalizer.alignFacePoseAware(frame, det.landmarks) ?: continue
                        val embedding = try {
                            if (aligned112.isRecycled || !isAlignedFaceCropUsable(aligned112)) null
                            else engine.extractEmbedding(aligned112)
                        } finally {
                            if (aligned112 !== frame && !aligned112.isRecycled) {
                                aligned112.recycle()
                            }
                        } ?: continue

                        val box = det.rect
                        val avatarCrop = extractNaturalPortraitCrop(frame, box, 160)
                        capturedCrops += avatarCrop
                        allCandidates += VideoCandidate(
                            normLeft = (box.left.toFloat() / frameW).coerceIn(0f, 1f),
                            normTop = (box.top.toFloat() / frameH).coerceIn(0f, 1f),
                            normRight = (box.right.toFloat() / frameW).coerceIn(0f, 1f),
                            normBottom = (box.bottom.toFloat() / frameH).coerceIn(0f, 1f),
                            qualityScore = det.qualityScore,
                            embedding = embedding,
                            avatarCrop = avatarCrop
                        )
                    }
                } finally {
                    if (!frame.isRecycled) {
                        frame.recycle()
                    }
                }
            }

            if (allCandidates.isEmpty()) {
                return persistMediaFaces(
                    mediaId = mediaId,
                    observations = emptyList(),
                    faceDao = faceDao,
                    faceCropDir = faceCropDir,
                    clusteringManager = clusteringManager
                )
            }

            val keptIndices = selectDistinctVideoFaceIndices(
                allCandidates.map { VideoFaceSample(it.embedding, it.qualityScore) }
            )
            val keptSet = keptIndices.toHashSet()
            for (i in allCandidates.indices) {
                if (i !in keptSet && !allCandidates[i].avatarCrop.isRecycled) {
                    allCandidates[i].avatarCrop.recycle()
                }
            }

            // Video detections never promote a 1-frame motion-blurred sighting into a standalone
            // person cluster immediately; they join existing clusters or queue for corroboration.
            val observations = keptIndices.map { idx ->
                val c = allCandidates[idx]
                PreparedFaceObservation(
                    normLeft = c.normLeft,
                    normTop = c.normTop,
                    normRight = c.normRight,
                    normBottom = c.normBottom,
                    qualityScore = c.qualityScore,
                    allowImmediatePromotion = false,
                    embedding = c.embedding,
                    writeCrop = { target -> writeWebpCrop(c.avatarCrop, target) }
                )
            }

            persistMediaFaces(
                mediaId = mediaId,
                observations = observations,
                faceDao = faceDao,
                faceCropDir = faceCropDir,
                clusteringManager = clusteringManager
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (isTransientScanFailure(e)) {
                Log.w(TAG, "Transient error scanning video faces for media $mediaId: ${e.message}")
            } else {
                Log.w(TAG, "Error scanning video faces for media $mediaId: ${e.message}")
                markMediaScannedEmpty(faceDao, mediaId)
            }
            0
        } finally {
            for (crop in capturedCrops) {
                if (!crop.isRecycled) {
                    crop.recycle()
                }
            }
            runCatching { retriever.release() }
        }
    }

    private fun extractVideoKeyframe(retriever: MediaMetadataRetriever, tsUs: Long): Bitmap? {
        val rawFrame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
                tsUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                VIDEO_FRAME_MAX_DIM,
                VIDEO_FRAME_MAX_DIM
            )
        } else {
            retriever.getFrameAtTime(tsUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } ?: return null

        if (rawFrame.config != Bitmap.Config.HARDWARE) {
            return rawFrame
        }
        return try {
            rawFrame.copy(Bitmap.Config.ARGB_8888, false)
        } catch (_: Throwable) {
            null
        } finally {
            if (!rawFrame.isRecycled) {
                rawFrame.recycle()
            }
        }
    }

    private fun writeWebpCrop(avatarBitmap: Bitmap, target: File) {
        FileOutputStream(target).use { out ->
            avatarBitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 85, out)
        }
    }

    private suspend fun markMediaScannedEmpty(faceDao: FaceDao, mediaId: Long) {
        faceDao.insertFaceStatus(
            MediaFaceStatusEntity(
                mediaId = mediaId,
                faceCount = 0,
                scannedAt = System.currentTimeMillis()
            )
        )
    }

    private suspend fun persistMediaFaces(
        mediaId: Long,
        observations: List<PreparedFaceObservation>,
        faceDao: FaceDao,
        faceCropDir: File,
        clusteringManager: FaceClusteringManager
    ): Int {
        // Track existing FaceEntity rows on this mediaId so rescans upgrade embeddings and
        // add newly found group faces without creating duplicates or losing manual tags.
        val remainingExisting = faceDao.getFacesByMediaId(mediaId).toMutableList()
        val usedPersonIdsInMedia = HashSet<Long>()
        for (existing in remainingExisting) {
            existing.personId?.let { usedPersonIdsInMedia.add(it) }
        }

        var savedFaceCount = 0
        for ((faceIndex, obs) in observations.withIndex()) {
            val normCandidateBox = FaceBox2D(obs.normLeft, obs.normTop, obs.normRight, obs.normBottom)

            // Match against existing stored faces on this mediaId (if rescanning)
            val matchedExisting: FaceEntity? = remainingExisting
                .map { ex ->
                    val exBox = FaceBox2D(ex.bboxLeft, ex.bboxTop, ex.bboxRight, ex.bboxBottom)
                    ex to max(normCandidateBox.iou(exBox), normCandidateBox.ioMin(exBox) * 0.8f)
                }
                .filter { (_, overlap) -> overlap >= 0.40f }
                .maxByOrNull { it.second }
                ?.first

            if (matchedExisting != null) {
                remainingExisting.remove(matchedExisting)
            }

            // Drop recurring false detections previously marked "Not a face"
            // (never touches detections already assigned to a person).
            if (matchedExisting?.personId == null && clusteringManager.isIgnoredFace(obs.embedding)) {
                if (matchedExisting != null) {
                    faceDao.deleteFaceById(matchedExisting.id)
                }
                continue
            }

            val existingCropValid = matchedExisting?.cropCachePath?.let { File(it).exists() } == true
            val cropFile = if (existingCropValid) {
                File(matchedExisting!!.cropCachePath!!)
            } else {
                val target = File(faceCropDir, "face_${mediaId}_${faceIndex}_${System.nanoTime() and 0xFFFF}.webp")
                obs.writeCrop(target)
                target
            }

            if (matchedExisting != null && matchedExisting.personId != null) {
                faceDao.updateFace(
                    matchedExisting.copy(
                        bboxLeft = obs.normLeft,
                        bboxTop = obs.normTop,
                        bboxRight = obs.normRight,
                        bboxBottom = obs.normBottom,
                        qualityScore = obs.qualityScore,
                        cropCachePath = cropFile.absolutePath,
                        embedding = obs.embedding
                    )
                )
                usedPersonIdsInMedia.add(matchedExisting.personId)
            } else {
                if (matchedExisting != null) {
                    faceDao.deleteFaceById(matchedExisting.id)
                }
                val assignedPersonId = clusteringManager.assignFaceToCluster(
                    mediaId = mediaId,
                    embedding = obs.embedding,
                    bboxLeft = obs.normLeft,
                    bboxTop = obs.normTop,
                    bboxRight = obs.normRight,
                    bboxBottom = obs.normBottom,
                    qualityScore = obs.qualityScore,
                    cropCachePath = cropFile.absolutePath,
                    excludedPersonIds = usedPersonIdsInMedia,
                    allowImmediatePromotion = obs.allowImmediatePromotion
                )
                usedPersonIdsInMedia.add(assignedPersonId)
            }
            savedFaceCount++
        }

        // Auto-prune unmatched stale detections that failed the stricter landmark/lighting guards
        // ONLY when unassigned or belonging to an unnamed, non-favorited, non-hidden cluster.
        // Named, favorited, and hidden people are never modified.
        var retainedExistingCount = 0
        var prunedAnyStale = false
        for (stale in remainingExisting) {
            val ownerId = stale.personId
            val owner = if (ownerId != null) faceDao.getPersonById(ownerId) else null
            val canPrune = ownerId == null || owner == null ||
                (owner.name.isNullOrBlank() && !owner.isFavorite && !owner.isHidden)
            if (canPrune) {
                faceDao.deleteFaceById(stale.id)
                stale.cropCachePath?.takeIf { it.isNotBlank() && it != owner?.coverCropPath }?.let { path ->
                    runCatching { File(path).takeIf { f -> f.exists() }?.delete() }
                }
                if (owner != null) {
                    val remainingForOwner = faceDao.countDistinctMediaForPerson(owner.id)
                    if (remainingForOwner == 0) {
                        faceDao.deleteMergeSuggestionsForPerson(owner.id)
                        faceDao.deletePerson(owner.id)
                        owner.coverCropPath?.takeIf { it.isNotBlank() }?.let { path ->
                            runCatching { File(path).takeIf { f -> f.exists() }?.delete() }
                        }
                    } else {
                        faceDao.updatePersonFaceCount(owner.id, remainingForOwner)
                    }
                }
                prunedAnyStale = true
            } else {
                retainedExistingCount++
            }
        }
        if (prunedAnyStale) {
            clusteringManager.invalidateCache()
        }

        val totalFacesForMedia = savedFaceCount + retainedExistingCount
        faceDao.insertFaceStatus(
            MediaFaceStatusEntity(
                mediaId = mediaId,
                faceCount = totalFacesForMedia,
                scannedAt = System.currentTimeMillis()
            )
        )
        return totalFacesForMedia
    }

    /**
     * Pure JVM-testable facial landmark & proportion guard that rejects back-of-head silhouettes,
     * pareidolia patterns, and collapsed landmark predictions before embedding extraction.
     */
    fun areLandmarksGeometricallyValid(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        leftEye: FacePoint,
        rightEye: FacePoint,
        nose: FacePoint,
        mouthLeft: FacePoint,
        mouthRight: FacePoint,
        yawDeg: Float,
        rollDeg: Float
    ): Boolean {
        val w = (right - left).coerceAtLeast(1f)
        val h = (bottom - top).coerceAtLeast(1f)
        val padX = w * 0.16f
        val padY = h * 0.16f

        val pts = listOf(leftEye, rightEye, nose, mouthLeft, mouthRight)
        val insideCount = pts.count { p ->
            p.x in (left - padX)..(right + padX) && p.y in (top - padY)..(bottom + padY)
        }
        if (insideCount < 3) return false

        val eyeDist = hypot((rightEye.x - leftEye.x).toDouble(), (rightEye.y - leftEye.y).toDouble()).toFloat()
        val mouthWidth = hypot((mouthRight.x - mouthLeft.x).toDouble(), (mouthRight.y - mouthLeft.y).toDouble()).toFloat()
        val eyeMidX = (leftEye.x + rightEye.x) * 0.5f
        val eyeMidY = (leftEye.y + rightEye.y) * 0.5f
        val mouthMidX = (mouthLeft.x + mouthRight.x) * 0.5f
        val mouthMidY = (mouthLeft.y + mouthRight.y) * 0.5f
        val eyeToMouth = hypot((mouthMidX - eyeMidX).toDouble(), (mouthMidY - eyeMidY).toDouble()).toFloat()

        // Collapsed eye-to-mouth span indicates a non-face texture or featureless back of head
        if (eyeToMouth < 0.13f * h || eyeToMouth > 0.86f * h) return false
        if (abs(yawDeg) <= 35f && eyeDist < 0.11f * w) return false
        if (mouthWidth > 0.92f * w) return false

        // Anatomical order on upright faces: eyes above nose, nose above mouth
        if (abs(rollDeg) < 35f) {
            if (eyeMidY >= mouthMidY) return false
            if (eyeMidY >= nose.y + 4f) return false
            if (nose.y >= mouthMidY + 4f) return false
        }
        return true
    }

    fun cropFaceBoundingBox(source: Bitmap, box: Rect): Bitmap? {
        if (source.isRecycled) return null
        return try {
            val marginX = (box.width() * 0.15f).toInt()
            val marginY = (box.height() * 0.15f).toInt()
            val left = (box.left - marginX).coerceIn(0, source.width - 1)
            val top = (box.top - marginY).coerceIn(0, source.height - 1)
            val right = (box.right + marginX).coerceIn(left + 1, source.width)
            val bottom = (box.bottom + marginY).coerceIn(top + 1, source.height)
            val cropWidth = right - left
            val cropHeight = bottom - top
            if (cropWidth < 20 || cropHeight < 20) return null
            val cropped = Bitmap.createBitmap(source, left, top, cropWidth, cropHeight)
            val scaled = Bitmap.createScaledBitmap(cropped, FaceNormalizer.CROP_SIZE, FaceNormalizer.CROP_SIZE, true)
            if (scaled !== cropped && cropped !== source && !cropped.isRecycled) {
                cropped.recycle()
            }
            if (scaled === source) {
                scaled.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                scaled
            }
        } catch (_: Exception) {
            null
        }
    }

    fun extractNaturalPortraitCrop(bitmap: Bitmap, box: Rect, targetSize: Int = 160): Bitmap {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        }
        return try {
            val minDim = minOf(bitmap.width, bitmap.height)
            val desiredSide = if (box.width() > 0 && box.height() > 0) {
                (max(box.width(), box.height()) * 1.5f).roundToInt()
            } else {
                minDim
            }
            val side = desiredSide.coerceIn(1, minDim)
            val centerX = if (box.width() > 0) box.centerX() else bitmap.width / 2
            val centerY = if (box.height() > 0) box.centerY() else bitmap.height / 2

            val left = (centerX - side / 2).coerceIn(0, (bitmap.width - side).coerceAtLeast(0))
            val top = (centerY - side / 2).coerceIn(0, (bitmap.height - side).coerceAtLeast(0))

            val cropped = Bitmap.createBitmap(bitmap, left, top, side, side)
            val scaled = Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
            if (scaled !== cropped && cropped !== bitmap && !cropped.isRecycled) {
                cropped.recycle()
            }
            if (scaled === bitmap) {
                scaled.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                scaled
            }
        } catch (_: Exception) {
            if (!bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
                val side = minOf(bitmap.width, bitmap.height)
                val left = (bitmap.width - side) / 2
                val top = (bitmap.height - side) / 2
                val square = Bitmap.createBitmap(bitmap, left, top, side, side)
                val scaled = Bitmap.createScaledBitmap(square, targetSize, targetSize, true)
                if (scaled !== square && square !== bitmap && !square.isRecycled) {
                    square.recycle()
                }
                if (scaled === bitmap) scaled.copy(Bitmap.Config.ARGB_8888, false) else scaled
            } else {
                Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
            }
        }
    }

    fun openInputStream(context: Context, filePath: String, uri: Uri): InputStream? {
        if (filePath.isNotBlank()) {
            val file = File(filePath)
            if (file.exists() && file.canRead()) {
                return file.inputStream()
            }
        }
        return context.contentResolver.openInputStream(uri)
    }

    fun readExifOrientation(context: Context, filePath: String, uri: Uri): Int {
        return try {
            if (filePath.isNotBlank()) {
                val file = File(filePath)
                if (file.exists() && file.canRead()) {
                    return ExifInterface(filePath).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            }
            openInputStream(context, filePath, uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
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

        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap && !bitmap.isRecycled) bitmap.recycle()
            rotated
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun decodeSampledBitmapWithOutcome(
        context: Context,
        filePath: String,
        uri: Uri,
        maxDimension: Int
    ): SampledDecodeOutcome {
        return try {
            if (RawImageHelper.isDngMedia(context, filePath, uri)) {
                return RawImageHelper.decodeDngBitmap(context, uri, maxDimension)
                    ?.let { SampledDecodeOutcome.Success(it) }
                    ?: SampledDecodeOutcome.PermanentFailure
            }
            val orientation = readExifOrientation(context, filePath, uri)
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openInputStream(context, filePath, uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }

            val origWidth = options.outWidth
            val origHeight = options.outHeight
            if (origWidth <= 0 || origHeight <= 0) return SampledDecodeOutcome.PermanentFailure

            var inSampleSize = 1
            val maxOriginal = max(origWidth, origHeight)
            while (maxOriginal / (inSampleSize * 2) >= maxDimension) {
                inSampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val decoded = openInputStream(context, filePath, uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return SampledDecodeOutcome.PermanentFailure

            SampledDecodeOutcome.Success(applyExifOrientation(decoded, orientation))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: SecurityException) {
            SampledDecodeOutcome.TransientFailure(e.message ?: "SecurityException")
        } catch (e: FileNotFoundException) {
            Log.d(TAG, "File not found decoding $uri: ${e.message}")
            SampledDecodeOutcome.PermanentFailure
        } catch (e: IOException) {
            SampledDecodeOutcome.TransientFailure(e.message ?: "IOException")
        } catch (oom: OutOfMemoryError) {
            SampledDecodeOutcome.TransientFailure(oom.message ?: "OutOfMemoryError")
        } catch (_: Exception) {
            SampledDecodeOutcome.PermanentFailure
        }
    }

    fun decodeSampledBitmap(context: Context, filePath: String, uri: Uri, maxDimension: Int): Bitmap? {
        return when (val outcome = decodeSampledBitmapWithOutcome(context, filePath, uri, maxDimension)) {
            is SampledDecodeOutcome.Success -> outcome.bitmap
            SampledDecodeOutcome.PermanentFailure,
            is SampledDecodeOutcome.TransientFailure -> null
        }
    }
}
