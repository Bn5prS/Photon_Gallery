package com.inferno.gallery.data.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure JVM-testable detection result emitted by [YuNetFaceDetector].
 * Coordinates are in source bitmap pixel space; landmarks are in **viewer perspective**
 * (`leftEye` / `mouthLeft` on viewer's left, `rightEye` / `mouthRight` on viewer's right).
 */
data class DetectedFace(
    val box: FaceBox2D,
    val confidence: Float,
    val leftEye: FacePoint,
    val rightEye: FacePoint,
    val nose: FacePoint,
    val mouthLeft: FacePoint,
    val mouthRight: FacePoint,
    val yawDeg: Float,
    val pitchDeg: Float,
    val rollDeg: Float
)

data class HeadPoseAngles(
    val yawDeg: Float,
    val pitchDeg: Float,
    val rollDeg: Float
)

/**
 * Pure JVM-testable YuNet post-processing and geometric head-pose estimation matching OpenCV's
 * `FaceDetectorYN` (`modules/objdetect/src/face_detect.cpp`).
 */
object YuNetDecoder {
    val STRIDES = intArrayOf(8, 16, 32)
    const val DEFAULT_SCORE_THRESHOLD = 0.65f
    const val DEFAULT_NMS_THRESHOLD = 0.35f
    const val DEFAULT_TOP_K = 200
    const val MAX_INPUT_DIM = 1280
    const val CLOSEUP_FALLBACK_DIM = 480

    // Canonical frontal nose fraction between eye-midpoint and mouth-midpoint (ArcFace 112x112):
    // (71.7366 - 51.6963) / (92.3655 - 51.6963) = 0.49276
    private const val CANONICAL_NOSE_FRAC_Y = 0.493f

    fun padToMultipleOf32(size: Int): Int {
        val safe = size.coerceAtLeast(1)
        return ((safe - 1) / 32 + 1) * 32
    }

    /**
     * Estimates 3D head pose (`yaw`, `pitch`, `roll`) directly from 5 viewer-space facial landmarks:
     * - `rollDeg`: exact in-plane eye-line tilt.
     * - `yawDeg`: horizontal nose shift relative to eye midpoint in the de-rolled frame.
     * - `pitchDeg`: vertical nose fraction between eyes and mouth in the de-rolled frame.
     */
    fun estimateHeadPose(
        leftEye: FacePoint,
        rightEye: FacePoint,
        nose: FacePoint,
        mouthLeft: FacePoint,
        mouthRight: FacePoint
    ): HeadPoseAngles {
        val dxEye = rightEye.x - leftEye.x
        val dyEye = rightEye.y - leftEye.y
        val eyeDist = hypot(dxEye.toDouble(), dyEye.toDouble()).toFloat()
        if (eyeDist < 1e-3f) return HeadPoseAngles(0f, 0f, 0f)

        val rollRad = atan2(dyEye.toDouble(), dxEye.toDouble())
        val rollDeg = Math.toDegrees(rollRad).toFloat().coerceIn(-180f, 180f)

        val eyeMidX = (leftEye.x + rightEye.x) * 0.5f
        val eyeMidY = (leftEye.y + rightEye.y) * 0.5f
        val mouthMidX = (mouthLeft.x + mouthRight.x) * 0.5f
        val mouthMidY = (mouthLeft.y + mouthRight.y) * 0.5f

        val cosR = cos(-rollRad).toFloat()
        val sinR = sin(-rollRad).toFloat()

        fun deroll(px: Float, py: Float): FacePoint {
            val rx = px - eyeMidX
            val ry = py - eyeMidY
            return FacePoint(
                x = rx * cosR - ry * sinR,
                y = rx * sinR + ry * cosR
            )
        }

        val noseLocal = deroll(nose.x, nose.y)
        val mouthLocal = deroll(mouthMidX, mouthMidY)
        val eyeToMouthY = max(abs(mouthLocal.y), 1f)

        // Frontal ArcFace ratio eyeDist / eyeToMouth ≈ 35.24 / 40.67 ≈ 0.866.
        // Using max(eyeDist, eyeToMouthY * 0.87f) prevents yaw inflation under foreshortening.
        val normWidth = max(eyeDist, eyeToMouthY * 0.87f)
        val yawRatio = (noseLocal.x / (normWidth * 0.5f)).coerceIn(-1.35f, 1.35f)
        val yawDeg = (yawRatio * 48f).coerceIn(-85f, 85f)

        val noseFracY = noseLocal.y / eyeToMouthY
        val pitchDeg = ((CANONICAL_NOSE_FRAC_Y - noseFracY) * 95f).coerceIn(-70f, 70f)

        return HeadPoseAngles(yawDeg = yawDeg, pitchDeg = pitchDeg, rollDeg = rollDeg)
    }

    /**
     * Decodes raw multi-stride YuNet output buffers (`cls`, `obj`, `bbox`, `kps` for strides 8, 16, 32)
     * into NMS-filtered [DetectedFace] instances scaled back to `[srcWidth, srcHeight]`.
     */
    fun decodeOutputs(
        clsByStride: List<FloatArray>,
        objByStride: List<FloatArray>,
        bboxByStride: List<FloatArray>,
        kpsByStride: List<FloatArray>,
        padWidth: Int,
        padHeight: Int,
        scaleX: Float,
        scaleY: Float,
        srcWidth: Int,
        srcHeight: Int,
        scoreThreshold: Float = DEFAULT_SCORE_THRESHOLD,
        nmsThreshold: Float = DEFAULT_NMS_THRESHOLD,
        topK: Int = DEFAULT_TOP_K
    ): List<DetectedFace> {
        if (scaleX <= 0f || scaleY <= 0f || padWidth <= 0 || padHeight <= 0) return emptyList()
        val raw = ArrayList<DetectedFace>()

        for (i in STRIDES.indices) {
            val stride = STRIDES[i]
            val cols = padWidth / stride
            val rows = padHeight / stride
            val cls = clsByStride.getOrNull(i) ?: continue
            val obj = objByStride.getOrNull(i) ?: continue
            val bbox = bboxByStride.getOrNull(i) ?: continue
            val kps = kpsByStride.getOrNull(i) ?: continue
            val totalCells = rows * cols
            if (cls.size < totalCells || obj.size < totalCells || bbox.size < totalCells * 4 || kps.size < totalCells * 10) {
                continue
            }

            for (r in 0 until rows) {
                val rowBase = r * cols
                for (c in 0 until cols) {
                    val idx = rowBase + c
                    val clsScore = cls[idx].coerceIn(0f, 1f)
                    val objScore = obj[idx].coerceIn(0f, 1f)
                    val score = sqrt(clsScore * objScore)
                    if (score < scoreThreshold) continue

                    val bOff = idx * 4
                    val cx = (c + bbox[bOff]) * stride
                    val cy = (r + bbox[bOff + 1]) * stride
                    val w = exp(bbox[bOff + 2].coerceIn(-10f, 10f)) * stride
                    val h = exp(bbox[bOff + 3].coerceIn(-10f, 10f)) * stride

                    val x1 = ((cx - w * 0.5f) / scaleX).coerceIn(0f, srcWidth.toFloat())
                    val y1 = ((cy - h * 0.5f) / scaleY).coerceIn(0f, srcHeight.toFloat())
                    val x2 = ((cx + w * 0.5f) / scaleX).coerceIn(0f, srcWidth.toFloat())
                    val y2 = ((cy + h * 0.5f) / scaleY).coerceIn(0f, srcHeight.toFloat())
                    if (x2 <= x1 || y2 <= y1) continue

                    val kOff = idx * 10
                    fun kp(n: Int): FacePoint = FacePoint(
                        x = (((kps[kOff + 2 * n] + c) * stride) / scaleX).coerceIn(0f, srcWidth.toFloat()),
                        y = (((kps[kOff + 2 * n + 1] + r) * stride) / scaleY).coerceIn(0f, srcHeight.toFloat())
                    )

                    // OpenCV YuNet landmark order:
                    // 0 = subject's right eye (viewer's leftEye)
                    // 1 = subject's left eye  (viewer's rightEye)
                    // 2 = nose tip
                    // 3 = subject's right mouth corner (viewer's mouthLeft)
                    // 4 = subject's left mouth corner  (viewer's mouthRight)
                    val leftEye = kp(0)
                    val rightEye = kp(1)
                    val nose = kp(2)
                    val mouthLeft = kp(3)
                    val mouthRight = kp(4)

                    val pose = estimateHeadPose(leftEye, rightEye, nose, mouthLeft, mouthRight)
                    raw += DetectedFace(
                        box = FaceBox2D(x1, y1, x2, y2),
                        confidence = score,
                        leftEye = leftEye,
                        rightEye = rightEye,
                        nose = nose,
                        mouthLeft = mouthLeft,
                        mouthRight = mouthRight,
                        yawDeg = pose.yawDeg,
                        pitchDeg = pose.pitchDeg,
                        rollDeg = pose.rollDeg
                    )
                }
            }
        }

        if (raw.size <= 1) return raw
        return applyNms(raw, nmsThreshold, topK)
    }

    fun applyNms(
        detections: List<DetectedFace>,
        iouThreshold: Float = DEFAULT_NMS_THRESHOLD,
        topK: Int = DEFAULT_TOP_K
    ): List<DetectedFace> {
        if (detections.size <= 1) return detections
        val sorted = detections.sortedByDescending { it.confidence }
        val kept = ArrayList<DetectedFace>(min(sorted.size, topK))
        for (cand in sorted) {
            if (kept.size >= topK) break
            val suppressed = kept.any { winner -> cand.box.iou(winner.box) >= iouThreshold }
            if (!suppressed) {
                kept += cand
            }
        }
        return kept
    }
}

/**
 * 100% FOSS, on-device ONNX Runtime face detector powered by OpenCV Zoo YuNet
 * (`face_detection_yunet_2026may.onnx`, MIT License, dynamic input resolution).
 *
 * Replaces Google ML Kit Face Detection with zero Play Services or proprietary dependencies.
 */
class YuNetFaceDetector private constructor(private val context: Context, private val threads: Int = 2) {

    companion object {
        private const val TAG = "YuNetFaceDetector"
        const val MODEL_ASSET_PATH = "models/face_detection_yunet_2026may.onnx"
        const val MODEL_SHA256 = "ebafce4e3c118d6554634be5c27ab333b4c047a9a8c3faf1d7cf93101c22f0f0"
        const val MODEL_SIZE = 229_738L

        private val OUTPUT_NAMES = arrayOf(
            "cls_8", "cls_16", "cls_32",
            "obj_8", "obj_16", "obj_32",
            "bbox_8", "bbox_16", "bbox_32",
            "kps_8", "kps_16", "kps_32"
        )

        @Volatile
        private var INSTANCE: YuNetFaceDetector? = null

        fun isSupported(): Boolean {
            return Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "x86_64" }
        }

        /** A separate single-core detector for scanning photos in parallel. The caller must call [unloadModel]. */
        fun createForScan(context: Context) = YuNetFaceDetector(context.applicationContext, threads = 1)

        fun getInstance(context: Context): YuNetFaceDetector {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: YuNetFaceDetector(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val sessionLock = Any()
    @Volatile
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    @Volatile
    private var isLoaded = false
    // Reused under [sessionLock]: a 1280 px pass would otherwise allocate about 35 MB per photo.
    private var reusablePixels: IntArray? = null
    private var reusableFloats: FloatArray? = null
    private var reusableDirectInput: FloatBuffer? = null
    private var reusableScaled: Bitmap? = null
    private val scalePaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)

    fun loadModel(): Boolean = synchronized(sessionLock) {
        if (isLoaded && session != null) return true
        if (!isSupported()) return false
        try {
            val modelBytes = context.assets.open(MODEL_ASSET_PATH).use { it.readBytes() }
            val environment = env ?: OrtEnvironment.getEnvironment().also { env = it }
            OrtSession.SessionOptions().use { options ->
                options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                options.setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
                options.setIntraOpNumThreads(threads)
                options.addConfigEntry("session.intra_op.allow_spinning", "0")
                session = environment.createSession(modelBytes, options)
            }
            isLoaded = true
            Log.d(TAG, "YuNet ONNX loaded from assets (${modelBytes.size / 1024} KB).")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load YuNet ONNX model: ${e.message}", e)
            closeLocked()
            false
        }
    }

    /**
     * Detects faces and 5 facial landmarks on [bitmap].
     *
     * Runs at up to [maxInputDim] (default [YuNetDecoder.MAX_INPUT_DIM]) preserving aspect ratio;
     * if zero faces are found on a large photo (`max(w, h) >= 800`), performs a lightweight
     * [YuNetDecoder.CLOSEUP_FALLBACK_DIM] pass so extreme macro selfies are also detected reliably.
     */
    fun detect(
        bitmap: Bitmap,
        scoreThreshold: Float = YuNetDecoder.DEFAULT_SCORE_THRESHOLD,
        maxInputDim: Int = YuNetDecoder.MAX_INPUT_DIM,
        enableCloseupFallback: Boolean = true,
        region: android.graphics.Rect? = null
    ): List<DetectedFace> {
        val regionW = region?.width() ?: bitmap.width
        val regionH = region?.height() ?: bitmap.height
        if (bitmap.isRecycled || regionW < 16 || regionH < 16) return emptyList()
        if (!isSupported()) return emptyList()

        return synchronized(sessionLock) {
            if (!loadModel()) return@synchronized emptyList()
            val primary = runSinglePassLocked(bitmap, maxInputDim, scoreThreshold, region)
            if (primary.isNotEmpty() || !enableCloseupFallback) {
                return@synchronized primary
            }
            if (max(regionW, regionH) >= 800 && maxInputDim > YuNetDecoder.CLOSEUP_FALLBACK_DIM) {
                runSinglePassLocked(bitmap, YuNetDecoder.CLOSEUP_FALLBACK_DIM, scoreThreshold, region)
            } else {
                emptyList()
            }
        }
    }

    private fun runSinglePassLocked(
        bitmap: Bitmap,
        maxInputDim: Int,
        scoreThreshold: Float,
        region: android.graphics.Rect?
    ): List<DetectedFace> {
        val currentEnv = env ?: return emptyList()
        val currentSession = session ?: return emptyList()

        // A region is read straight from the bitmap, so tile passes make no crop copy.
        val srcX = region?.left ?: 0
        val srcY = region?.top ?: 0
        val srcW = region?.width() ?: bitmap.width
        val srcH = region?.height() ?: bitmap.height
        val maxSide = max(srcW, srcH)
        val resizeFactor = if (maxSide > maxInputDim) maxInputDim.toFloat() / maxSide else 1f
        val scaledW = (srcW * resizeFactor).roundToInt().coerceAtLeast(1)
        val scaledH = (srcH * resizeFactor).roundToInt().coerceAtLeast(1)
        val scaleX = scaledW.toFloat() / srcW.toFloat()
        val scaleY = scaledH.toFloat() / srcH.toFloat()

        val padW = YuNetDecoder.padToMultipleOf32(scaledW)
        val padH = YuNetDecoder.padToMultipleOf32(scaledH)

        val pixels = reusablePixels?.takeIf { it.size >= scaledW * scaledH }
            ?: IntArray(scaledW * scaledH).also { reusablePixels = it }
        if (scaledW != srcW || scaledH != srcH) {
            val scaled = reusableScaled?.takeIf { !it.isRecycled && it.width == scaledW && it.height == scaledH }
                ?: Bitmap.createBitmap(scaledW, scaledH, Bitmap.Config.ARGB_8888).also {
                    reusableScaled?.recycle()
                    reusableScaled = it
                }
            android.graphics.Canvas(scaled).drawBitmap(
                bitmap,
                android.graphics.Rect(srcX, srcY, srcX + srcW, srcY + srcH),
                android.graphics.Rect(0, 0, scaledW, scaledH),
                scalePaint
            )
            scaled.getPixels(pixels, 0, scaledW, 0, 0, scaledW, scaledH)
        } else {
            bitmap.getPixels(pixels, 0, scaledW, srcX, srcY, scaledW, scaledH)
        }

        val planeSize = padW * padH
        val floatData = reusableFloats?.takeIf { it.size >= 3 * planeSize }
            ?: FloatArray(3 * planeSize).also { reusableFloats = it }
        java.util.Arrays.fill(floatData, 0, 3 * planeSize, 0f) // the padding must stay zero
        // OpenCV FaceDetectorYN uses cv::dnn::blobFromImage(pad_image):
        // BGR channel order, raw float pixel range [0..255], bottom-right zero-padded to multiple of 32.
        for (y in 0 until scaledH) {
            val srcRow = y * scaledW
            val dstRow = y * padW
            for (x in 0 until scaledW) {
                val p = pixels[srcRow + x]
                val dstIdx = dstRow + x
                floatData[dstIdx] = (p and 0xFF).toFloat()                       // B
                floatData[dstIdx + planeSize] = ((p shr 8) and 0xFF).toFloat()   // G
                floatData[dstIdx + 2 * planeSize] = ((p shr 16) and 0xFF).toFloat() // R
            }
        }

        val inputShape = longArrayOf(1, 3, padH.toLong(), padW.toLong())
        val inputName = currentSession.inputNames.firstOrNull() ?: "input"
        val direct = reusableDirectInput?.takeIf { it.capacity() >= 3 * planeSize }
            ?: java.nio.ByteBuffer.allocateDirect(3 * planeSize * 4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer()
                .also { reusableDirectInput = it }
        direct.clear()
        direct.put(floatData, 0, 3 * planeSize)
        direct.flip()
        val tensor = OnnxTensor.createTensor(currentEnv, direct, inputShape)

        return try {
            currentSession.run(mapOf(inputName to tensor)).use { results ->
                fun readFloatArray(name: String): FloatArray {
                    val value = results.get(name).orElse(null) as? OnnxTensor ?: return FloatArray(0)
                    val buf = value.floatBuffer ?: return FloatArray(0)
                    val ro = buf.asReadOnlyBuffer()
                    ro.rewind()
                    val arr = FloatArray(ro.remaining())
                    ro.get(arr)
                    return arr
                }

                val clsByStride = listOf(readFloatArray(OUTPUT_NAMES[0]), readFloatArray(OUTPUT_NAMES[1]), readFloatArray(OUTPUT_NAMES[2]))
                val objByStride = listOf(readFloatArray(OUTPUT_NAMES[3]), readFloatArray(OUTPUT_NAMES[4]), readFloatArray(OUTPUT_NAMES[5]))
                val bboxByStride = listOf(readFloatArray(OUTPUT_NAMES[6]), readFloatArray(OUTPUT_NAMES[7]), readFloatArray(OUTPUT_NAMES[8]))
                val kpsByStride = listOf(readFloatArray(OUTPUT_NAMES[9]), readFloatArray(OUTPUT_NAMES[10]), readFloatArray(OUTPUT_NAMES[11]))

                YuNetDecoder.decodeOutputs(
                    clsByStride = clsByStride,
                    objByStride = objByStride,
                    bboxByStride = bboxByStride,
                    kpsByStride = kpsByStride,
                    padWidth = padW,
                    padHeight = padH,
                    scaleX = scaleX,
                    scaleY = scaleY,
                    srcWidth = srcW,
                    srcHeight = srcH,
                    scoreThreshold = scoreThreshold
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "YuNet inference failed (${srcW}x${srcH} -> ${padW}x${padH}): ${e.message}", e)
            emptyList()
        } finally {
            tensor.close()
        }
    }

    fun unloadModel() {
        synchronized(sessionLock) {
            closeLocked()
        }
    }

    private fun closeLocked() {
        isLoaded = false
        try {
            session?.close()
        } catch (_: Exception) {}
        session = null
        reusablePixels = null
        reusableFloats = null
        reusableDirectInput = null
        reusableScaled?.recycle()
        reusableScaled = null
    }
}
