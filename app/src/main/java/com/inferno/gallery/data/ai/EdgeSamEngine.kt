package com.inferno.gallery.data.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object EdgeSamModelRegistry {
    const val MODEL_DIR = "rmbg_cutout_models"
    const val RMBG_MODEL_NAME = "rmbg14_q.onnx"
    const val RMBG_MODEL_URL = "https://huggingface.co/briaai/RMBG-1.4/resolve/main/onnx/model_quantized.onnx"
    const val TOTAL_MODEL_SIZE = 44_400_000L
    const val DISPLAY_SIZE_TEXT = "44 MB"
}

data class SubjectCutoutResult(
    val cutoutBitmap: Bitmap,
    val boundsInSource: Rect,
    val normalizedContour: List<Pair<Float, Float>>
)

/**
 * On-demand whole-subject cutout engine powered by BriaAI RMBG-1.4 (44.4 MB quantized ONNX)
 * with tapped connected-component isolation so composite subjects (e.g. person on a bike)
 * cut out as one cohesive sticker while separate subjects can still be picked individually.
 */
class EdgeSamEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "EdgeSamEngine"
        private const val RMBG_INPUT_SIZE = 1024
        const val MIN_VALID_BYTES = 10_000_000L

        @Volatile
        private var instance: EdgeSamEngine? = null

        fun getInstance(context: Context): EdgeSamEngine {
            return instance ?: synchronized(this) {
                instance ?: EdgeSamEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val modelDir: File by lazy {
        File(context.filesDir, EdgeSamModelRegistry.MODEL_DIR).apply { if (!exists()) mkdirs() }
    }

    private val modelFile: File get() = File(modelDir, EdgeSamModelRegistry.RMBG_MODEL_NAME)

    private val sessionMutex = Mutex()
    private var env: OrtEnvironment? = null
    private var rmbgSession: OrtSession? = null

    private data class CachedMatte(
        val cacheKey: String,
        val matte1024: FloatArray,
        val sourceWidth: Int,
        val sourceHeight: Int
    )

    private var cachedMatte: CachedMatte? = null

    fun isModelDownloaded(): Boolean {
        return modelFile.exists() && modelFile.length() > MIN_VALID_BYTES
    }

    fun getDownloadedSizeBytes(): Long {
        if (!isModelDownloaded()) return 0L
        return modelFile.length()
    }

    suspend fun deleteModels() = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            runCatching { rmbgSession?.close() }
            rmbgSession = null
            cachedMatte = null
            runCatching { modelFile.delete() }
            runCatching { File(modelDir, "${EdgeSamModelRegistry.RMBG_MODEL_NAME}.tmp").delete() }
            // Clean up legacy EdgeSAM files if present
            runCatching { File(context.filesDir, "edgesam_models").deleteRecursively() }
        }
    }

    fun hasCachedMatte(cacheKey: String): Boolean {
        return cachedMatte?.cacheKey == cacheKey
    }

    suspend fun precomputeMatte(
        sourceBitmap: Bitmap,
        cacheKey: String
    ): Boolean = withContext(Dispatchers.Default) {
        if (sourceBitmap.isRecycled || sourceBitmap.width <= 0 || sourceBitmap.height <= 0) return@withContext false
        if (cachedMatte?.cacheKey == cacheKey) return@withContext true
        sessionMutex.withLock {
            if (cachedMatte?.cacheKey == cacheKey) return@withLock true
            if (!ensureSessionsLocked()) return@withLock false
            val environment = env ?: return@withLock false
            val session = rmbgSession ?: return@withLock false
            getOrComputeMatteLocked(environment, session, sourceBitmap, cacheKey) != null
        }
    }

    suspend fun warmUpIfDownloaded(): Boolean = withContext(Dispatchers.IO) {
        if (!isModelDownloaded()) return@withContext false
        sessionMutex.withLock { ensureSessionsLocked() }
    }

    private fun ensureSessionsLocked(): Boolean {
        if (!isModelDownloaded()) return false
        if (rmbgSession != null) return true
        return try {
            val environment = env ?: OrtEnvironment.getEnvironment().also { env = it }
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
            OrtSession.SessionOptions().use { options ->
                options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                options.setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
                options.setIntraOpNumThreads(threads)
                options.setInterOpNumThreads(1)
                options.addConfigEntry("session.intra_op.allow_spinning", "0")
                rmbgSession = environment.createSession(modelFile.absolutePath, options)
            }
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to initialize RMBG-1.4 session", e)
            false
        }
    }

    suspend fun segmentAtPoint(
        sourceBitmap: Bitmap,
        imageX: Float,
        imageY: Float,
        cacheKey: String
    ): SubjectCutoutResult? = withContext(Dispatchers.Default) {
        if (sourceBitmap.isRecycled || sourceBitmap.width <= 0 || sourceBitmap.height <= 0) return@withContext null

        val matte = sessionMutex.withLock {
            if (!ensureSessionsLocked()) return@withLock null
            val environment = env ?: return@withLock null
            val session = rmbgSession ?: return@withLock null
            getOrComputeMatteLocked(environment, session, sourceBitmap, cacheKey)
        } ?: return@withContext null

        val isolatedMatte = isolateTappedComponent(
            matte1024 = matte.matte1024,
            tapNormX = (imageX / sourceBitmap.width.toFloat()).coerceIn(0f, 1f),
            tapNormY = (imageY / sourceBitmap.height.toFloat()).coerceIn(0f, 1f)
        )

        buildCutoutFromMatte(
            sourceBitmap = sourceBitmap,
            matte1024 = isolatedMatte
        )
    }

    private fun getOrComputeMatteLocked(
        environment: OrtEnvironment,
        session: OrtSession,
        sourceBitmap: Bitmap,
        cacheKey: String
    ): CachedMatte? {
        val existing = cachedMatte
        if (existing != null &&
            existing.cacheKey == cacheKey &&
            existing.sourceWidth == sourceBitmap.width &&
            existing.sourceHeight == sourceBitmap.height
        ) {
            return existing
        }

        val scaledBitmap = Bitmap.createScaledBitmap(sourceBitmap, RMBG_INPUT_SIZE, RMBG_INPUT_SIZE, true)
        val pixels = IntArray(RMBG_INPUT_SIZE * RMBG_INPUT_SIZE)
        scaledBitmap.getPixels(pixels, 0, RMBG_INPUT_SIZE, 0, 0, RMBG_INPUT_SIZE, RMBG_INPUT_SIZE)
        if (scaledBitmap !== sourceBitmap && !scaledBitmap.isRecycled) {
            scaledBitmap.recycle()
        }

        val planeSize = RMBG_INPUT_SIZE * RMBG_INPUT_SIZE
        val inputFloats = FloatArray(3 * planeSize)
        for (i in 0 until planeSize) {
            val c = pixels[i]
            inputFloats[i] = ((c shr 16) and 0xFF) / 255f - 0.5f
            inputFloats[planeSize + i] = ((c shr 8) and 0xFF) / 255f - 0.5f
            inputFloats[2 * planeSize + i] = (c and 0xFF) / 255f - 0.5f
        }

        val inputName = session.inputNames.firstOrNull() ?: "input"
        val tensorShape = longArrayOf(1L, 3L, RMBG_INPUT_SIZE.toLong(), RMBG_INPUT_SIZE.toLong())

        return try {
            OnnxTensor.createTensor(environment, FloatBuffer.wrap(inputFloats), tensorShape).use { inputTensor ->
                session.run(mapOf(inputName to inputTensor)).use { result ->
                    val outTensor = result[0] as? OnnxTensor ?: return@use null
                    val fb = outTensor.floatBuffer
                    val raw = FloatArray(fb.remaining())
                    fb.get(raw)
                    if (raw.size < planeSize) return@use null

                    var mi = Float.MAX_VALUE
                    var ma = -Float.MAX_VALUE
                    for (i in 0 until planeSize) {
                        val v = raw[i]
                        if (v < mi) mi = v
                        if (v > ma) ma = v
                    }
                    val span = (ma - mi).coerceAtLeast(1e-5f)
                    val norm = FloatArray(planeSize) { i -> ((raw[i] - mi) / span).coerceIn(0f, 1f) }
                    CachedMatte(
                        cacheKey = cacheKey,
                        matte1024 = norm,
                        sourceWidth = sourceBitmap.width,
                        sourceHeight = sourceBitmap.height
                    ).also { cachedMatte = it }
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "RMBG-1.4 inference failed", e)
            null
        }
    }

    /**
     * Isolates the connected foreground component under the user's tap so separate subjects
     * (e.g. two people standing apart) can be picked individually, while touching parts
     * (e.g. person sitting on a bike) remain one unified component.
     */
    private fun isolateTappedComponent(
        matte1024: FloatArray,
        tapNormX: Float,
        tapNormY: Float
    ): FloatArray {
        val g = 256
        val step = RMBG_INPUT_SIZE / g // 4
        val fg = BooleanArray(g * g)
        for (gy in 0 until g) {
            val row1024 = (gy * step + 1) * RMBG_INPUT_SIZE
            val rowG = gy * g
            for (gx in 0 until g) {
                fg[rowG + gx] = matte1024[row1024 + gx * step + 1] >= 0.38f
            }
        }

        val tapGX = (tapNormX * g).toInt().coerceIn(0, g - 1)
        val tapGY = (tapNormY * g).toInt().coerceIn(0, g - 1)
        var seedIdx = tapGY * g + tapGX

        // If user tapped slightly outside edge, snap to nearest foreground pixel within 18 grid cells
        if (!fg[seedIdx]) {
            var bestDist = Int.MAX_VALUE
            var bestSeed = -1
            val r = 18
            for (dy in -r..r) {
                val ny = tapGY + dy
                if (ny !in 0 until g) continue
                for (dx in -r..r) {
                    val nx = tapGX + dx
                    if (nx !in 0 until g) continue
                    val idx = ny * g + nx
                    if (fg[idx]) {
                        val d = dx * dx + dy * dy
                        if (d < bestDist) {
                            bestDist = d
                            bestSeed = idx
                        }
                    }
                }
            }
            if (bestSeed >= 0) {
                seedIdx = bestSeed
            } else {
                // Tapped far from any subject: keep the whole salient matte
                return matte1024
            }
        }

        // Flood-fill the tapped connected component
        val keep = BooleanArray(g * g)
        val queue = IntArray(g * g)
        var head = 0
        var tail = 0
        queue[tail++] = seedIdx
        keep[seedIdx] = true
        while (head < tail) {
            val cur = queue[head++]
            val cy = cur / g
            val cx = cur % g
            if (cy > 0) {
                val n = (cy - 1) * g + cx
                if (fg[n] && !keep[n]) { keep[n] = true; queue[tail++] = n }
            }
            if (cy < g - 1) {
                val n = (cy + 1) * g + cx
                if (fg[n] && !keep[n]) { keep[n] = true; queue[tail++] = n }
            }
            if (cx > 0) {
                val n = cy * g + (cx - 1)
                if (fg[n] && !keep[n]) { keep[n] = true; queue[tail++] = n }
            }
            if (cx < g - 1) {
                val n = cy * g + (cx + 1)
                if (fg[n] && !keep[n]) { keep[n] = true; queue[tail++] = n }
            }
        }

        // Dilate kept component by 2 grid cells (8 px in 1024 space) to preserve soft hair/fur edges
        val keepDilated = BooleanArray(g * g)
        for (y in 0 until g) {
            for (x in 0 until g) {
                var hit = false
                loop@ for (dy in -2..2) {
                    val ny = y + dy
                    if (ny !in 0 until g) continue
                    for (dx in -2..2) {
                        val nx = x + dx
                        if (nx in 0 until g && keep[ny * g + nx]) {
                            hit = true
                            break@loop
                        }
                    }
                }
                keepDilated[y * g + x] = hit
            }
        }

        return FloatArray(RMBG_INPUT_SIZE * RMBG_INPUT_SIZE) { idx ->
            val y1024 = idx / RMBG_INPUT_SIZE
            val x1024 = idx % RMBG_INPUT_SIZE
            val gIdx = (y1024 / step) * g + (x1024 / step)
            if (keepDilated[gIdx]) matte1024[idx] else 0f
        }
    }

    private fun buildCutoutFromMatte(
        sourceBitmap: Bitmap,
        matte1024: FloatArray
    ): SubjectCutoutResult? {
        val srcW = sourceBitmap.width
        val srcH = sourceBitmap.height
        val alphaFull = IntArray(srcW * srcH)
        var minX = srcW
        var minY = srcH
        var maxX = -1
        var maxY = -1

        for (y in 0 until srcH) {
            val my = (y.toFloat() / srcH.toFloat()) * (RMBG_INPUT_SIZE - 1)
            val y0 = my.toInt().coerceIn(0, RMBG_INPUT_SIZE - 1)
            val y1 = (y0 + 1).coerceIn(0, RMBG_INPUT_SIZE - 1)
            val wy = (my - y0).coerceIn(0f, 1f)
            val row0 = y0 * RMBG_INPUT_SIZE
            val row1 = y1 * RMBG_INPUT_SIZE

            for (x in 0 until srcW) {
                val mx = (x.toFloat() / srcW.toFloat()) * (RMBG_INPUT_SIZE - 1)
                val x0 = mx.toInt().coerceIn(0, RMBG_INPUT_SIZE - 1)
                val x1 = (x0 + 1).coerceIn(0, RMBG_INPUT_SIZE - 1)
                val wx = (mx - x0).coerceIn(0f, 1f)

                val v00 = matte1024[row0 + x0]
                val v10 = matte1024[row0 + x1]
                val v01 = matte1024[row1 + x0]
                val v11 = matte1024[row1 + x1]
                val m = (v00 * (1f - wx) + v10 * wx) * (1f - wy) +
                    (v01 * (1f - wx) + v11 * wx) * wy

                // Crisp anti-aliased alpha contrast curve
                val alpha = ((m - 0.12f) / 0.76f).coerceIn(0f, 1f)
                val aInt = (alpha * 255f).roundToInt()
                alphaFull[y * srcW + x] = aInt
                if (aInt >= 120) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (maxX <= minX || maxY <= minY) return null

        val pad = 4
        val cropLeft = (minX - pad).coerceAtLeast(0)
        val cropTop = (minY - pad).coerceAtLeast(0)
        val cropRight = (maxX + pad + 1).coerceAtMost(srcW)
        val cropBottom = (maxY + pad + 1).coerceAtMost(srcH)
        val cropW = cropRight - cropLeft
        val cropH = cropBottom - cropTop
        if (cropW <= 2 || cropH <= 2) return null

        val srcPixels = IntArray(cropW * cropH)
        sourceBitmap.getPixels(srcPixels, 0, cropW, cropLeft, cropTop, cropW, cropH)

        for (y in 0 until cropH) {
            val sy = cropTop + y
            val rowSrc = sy * srcW
            val rowOut = y * cropW
            for (x in 0 until cropW) {
                val a = alphaFull[rowSrc + cropLeft + x]
                val rgb = srcPixels[rowOut + x] and 0x00FFFFFF
                srcPixels[rowOut + x] = (a shl 24) or rgb
            }
        }

        val cutoutBitmap = Bitmap.createBitmap(cropW, cropH, Bitmap.Config.ARGB_8888)
        cutoutBitmap.setPixels(srcPixels, 0, cropW, 0, 0, cropW, cropH)

        val contour = extractNormalizedContour(alphaFull, srcW, srcH, minX, minY, maxX, maxY)

        return SubjectCutoutResult(
            cutoutBitmap = cutoutBitmap,
            boundsInSource = Rect(cropLeft, cropTop, cropRight, cropBottom),
            normalizedContour = contour
        )
    }

    /**
     * Extracts a smooth, spike-free outer contour using Moore-Neighbor boundary tracing on the
     * largest connected foreground component followed by Chaikin corner-cutting smoothing.
     * Avoids atan2 radial sorting, which creates cross-concavity spikes on arms, legs, etc.
     */
    private fun extractNormalizedContour(
        alphaFull: IntArray,
        srcW: Int,
        srcH: Int,
        minX: Int,
        minY: Int,
        maxX: Int,
        maxY: Int
    ): List<Pair<Float, Float>> {
        val boxW = (maxX - minX + 1).coerceAtLeast(1)
        val boxH = (maxY - minY + 1).coerceAtLeast(1)
        val targetGrid = 160
        val scale = min(targetGrid.toFloat() / max(srcW, srcH).toFloat(), 1f)
        val gw = (srcW * scale).roundToInt().coerceIn(16, targetGrid)
        val gh = (srcH * scale).roundToInt().coerceIn(16, targetGrid)
        if (boxW < 4 || boxH < 4) return emptyList()

        val padW = gw + 2
        val padH = gh + 2
        val raw = BooleanArray(padW * padH)
        for (gy in 0 until gh) {
            val sy = ((gy + 0.5f) / gh * srcH).toInt().coerceIn(0, srcH - 1)
            val srcRow = sy * srcW
            val dstRow = (gy + 1) * padW
            for (gx in 0 until gw) {
                val sx = ((gx + 0.5f) / gw * srcW).toInt().coerceIn(0, srcW - 1)
                raw[dstRow + gx + 1] = alphaFull[srcRow + sx] >= 128
            }
        }

        // 3x3 morphological close (dilate then erode) to bridge 1-cell gaps
        val dilated = BooleanArray(padW * padH)
        for (y in 1..gh) {
            for (x in 1..gw) {
                var hit = false
                loop@ for (dy in -1..1) {
                    val r = (y + dy) * padW
                    for (dx in -1..1) {
                        if (raw[r + x + dx]) {
                            hit = true
                            break@loop
                        }
                    }
                }
                dilated[y * padW + x] = hit
            }
        }
        val closed = BooleanArray(padW * padH)
        for (y in 1..gh) {
            for (x in 1..gw) {
                var all = true
                loop@ for (dy in -1..1) {
                    val r = (y + dy) * padW
                    for (dx in -1..1) {
                        if (!dilated[r + x + dx]) {
                            all = false
                            break@loop
                        }
                    }
                }
                closed[y * padW + x] = all
            }
        }

        // Keep only the largest 4-connected foreground component
        val visited = BooleanArray(padW * padH)
        val queue = IntArray(padW * padH)
        var bestComp: IntArray? = null
        var bestSize = 0
        for (y in 1..gh) {
            for (x in 1..gw) {
                val startIdx = y * padW + x
                if (!closed[startIdx] || visited[startIdx]) continue
                var head = 0
                var tail = 0
                queue[tail++] = startIdx
                visited[startIdx] = true
                while (head < tail) {
                    val cur = queue[head++]
                    val cy = cur / padW
                    val cx = cur % padW
                    val n1 = (cy - 1) * padW + cx
                    val n2 = (cy + 1) * padW + cx
                    val n3 = cy * padW + (cx - 1)
                    val n4 = cy * padW + (cx + 1)
                    if (closed[n1] && !visited[n1]) { visited[n1] = true; queue[tail++] = n1 }
                    if (closed[n2] && !visited[n2]) { visited[n2] = true; queue[tail++] = n2 }
                    if (closed[n3] && !visited[n3]) { visited[n3] = true; queue[tail++] = n3 }
                    if (closed[n4] && !visited[n4]) { visited[n4] = true; queue[tail++] = n4 }
                }
                if (tail > bestSize) {
                    bestSize = tail
                    bestComp = queue.copyOfRange(0, tail)
                }
            }
        }
        val comp = bestComp ?: return emptyList()
        if (comp.size < 4) return emptyList()

        val compMask = BooleanArray(padW * padH)
        var startCell = comp[0]
        for (idx in comp) {
            compMask[idx] = true
            if (idx < startCell) startCell = idx
        }

        // Moore-Neighbor boundary trace (clockwise: W, NW, N, NE, E, SE, S, SW)
        val dyDirs = intArrayOf(0, -1, -1, -1, 0, 1, 1, 1)
        val dxDirs = intArrayOf(-1, -1, 0, 1, 1, 1, 0, -1)
        val sy = startCell / padW
        val sx = startCell % padW
        val rawBoundary = ArrayList<Pair<Float, Float>>(256)
        rawBoundary.add(((sx - 0.5f) / gw) to ((sy - 0.5f) / gh))

        var cy = sy
        var cx = sx
        var backDir = 0
        val maxSteps = (gw + gh) * 8
        for (step in 0 until maxSteps) {
            var moved = false
            for (k in 0 until 8) {
                val idx = (backDir + 1 + k) and 7
                val ny = cy + dyDirs[idx]
                val nx = cx + dxDirs[idx]
                if (compMask[ny * padW + nx]) {
                    val prevEmpty = (idx + 7) and 7
                    val ey = cy + dyDirs[prevEmpty] - ny
                    val ex = cx + dxDirs[prevEmpty] - nx
                    var newBack = (idx + 4) and 7
                    for (d in 0 until 8) {
                        if (dyDirs[d] == ey && dxDirs[d] == ex) {
                            newBack = d
                            break
                        }
                    }
                    backDir = newBack
                    cy = ny
                    cx = nx
                    if (cy == sy && cx == sx && rawBoundary.size > 2) {
                        moved = false
                    } else {
                        rawBoundary.add(((cx - 0.5f) / gw) to ((cy - 0.5f) / gh))
                        moved = true
                    }
                    break
                }
            }
            if (!moved) break
        }
        if (rawBoundary.size < 6) return emptyList()

        // Uniformly resample to <= 88 vertices, then apply 3 Chaikin corner-cutting passes
        val targetVertices = (rawBoundary.size / 3).coerceIn(24, 88)
        val sampleStep = rawBoundary.size.toFloat() / targetVertices.toFloat()
        var pts: List<Pair<Float, Float>> = List(targetVertices) { i ->
            rawBoundary[(i * sampleStep).toInt() % rawBoundary.size]
        }
        repeat(3) {
            val next = ArrayList<Pair<Float, Float>>(pts.size * 2)
            val n = pts.size
            for (i in 0 until n) {
                val (x0, y0) = pts[i]
                val (x1, y1) = pts[(i + 1) % n]
                next.add((0.75f * x0 + 0.25f * x1) to (0.75f * y0 + 0.25f * y1))
                next.add((0.25f * x0 + 0.75f * x1) to (0.25f * y0 + 0.75f * y1))
            }
            pts = next
        }
        return pts
    }

    fun createStickerBitmap(cutoutBitmap: Bitmap, withWhiteBorder: Boolean): Bitmap {
        if (!withWhiteBorder) return cutoutBitmap
        val borderPx = (max(cutoutBitmap.width, cutoutBitmap.height) * 0.032f).roundToInt().coerceIn(8, 28)
        val outW = cutoutBitmap.width + borderPx * 2
        val outH = cutoutBitmap.height + borderPx * 2
        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)

        // Build solid white silhouette expanded via BlurMaskFilter + alpha threshold
        val alphaMask = cutoutBitmap.extractAlpha()
        val silhouette = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val silCanvas = Canvas(silhouette)
        val dilatePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            maskFilter = BlurMaskFilter(borderPx * 0.72f, BlurMaskFilter.Blur.NORMAL)
        }
        silCanvas.drawBitmap(alphaMask, borderPx.toFloat(), borderPx.toFloat(), dilatePaint)
        alphaMask.recycle()

        val silPixels = IntArray(outW * outH)
        silhouette.getPixels(silPixels, 0, outW, 0, 0, outW, outH)
        for (i in silPixels.indices) {
            val a = (silPixels[i] ushr 24) and 0xFF
            silPixels[i] = if (a > 24) Color.WHITE else Color.TRANSPARENT
        }
        silhouette.setPixels(silPixels, 0, outW, 0, 0, outW, outH)

        canvas.drawBitmap(silhouette, 0f, 0f, null)
        silhouette.recycle()
        canvas.drawBitmap(cutoutBitmap, borderPx.toFloat(), borderPx.toFloat(), null)
        return result
    }

    fun writeCutoutPngToCache(bitmap: Bitmap): Uri? {
        return try {
            val dir = File(context.cacheDir, "cutouts").apply { if (!exists()) mkdirs() }
            dir.listFiles()?.forEach { old ->
                if (System.currentTimeMillis() - old.lastModified() > 3600_000L) {
                    runCatching { old.delete() }
                }
            }
            val file = File(dir, "cutout_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to write cutout PNG to cache", e)
            null
        }
    }

    fun copyCutoutToClipboard(bitmap: Bitmap): Boolean {
        val uri = writeCutoutPngToCache(bitmap) ?: return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        val clip = ClipData.newUri(context.contentResolver, "Subject Cutout", uri)
        clipboard.setPrimaryClip(clip)
        return true
    }

    fun saveStickerToGallery(bitmap: Bitmap): Uri? {
        return try {
            val fileName = "Sticker_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/Stickers"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to save sticker to gallery", e)
            null
        }
    }
}
