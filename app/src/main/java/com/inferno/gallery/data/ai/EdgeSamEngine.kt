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
    const val MODEL_DIR = "edgesam_models"
    const val ENCODER_MODEL_NAME = "edge_sam_3x_encoder.onnx"
    const val DECODER_MODEL_NAME = "edge_sam_3x_decoder.onnx"
    const val ENCODER_MODEL_URL = "https://huggingface.co/tonyyang2000/EdgeSAM/resolve/main/edge_sam_3x_encoder.onnx"
    const val DECODER_MODEL_URL = "https://huggingface.co/tonyyang2000/EdgeSAM/resolve/main/edge_sam_3x_decoder.onnx"
    const val TOTAL_MODEL_SIZE = 38_800_000L
    const val DISPLAY_SIZE_TEXT = "38 MB"
}

data class SubjectCutoutResult(
    val cutoutBitmap: Bitmap,
    val boundsInSource: Rect,
    val normalizedContour: List<Pair<Float, Float>>
)

/**
 * On-demand subject segmentation engine powered by EdgeSAM (ONNX Runtime).
 * Runs only when the user taps and holds a person or object in the photo viewer.
 */
class EdgeSamEngine private constructor(private val context: Context) {

    companion object {
        private const val TAG = "EdgeSamEngine"
        private const val SAM_INPUT_SIZE = 1024
        private val SAM_MEAN = floatArrayOf(123.675f, 116.28f, 103.53f)
        const val MIN_VALID_BYTES = 1_000_000L
        private val SAM_STD = floatArrayOf(58.395f, 57.12f, 57.375f)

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

    private val encoderFile: File get() = File(modelDir, EdgeSamModelRegistry.ENCODER_MODEL_NAME)
    private val decoderFile: File get() = File(modelDir, EdgeSamModelRegistry.DECODER_MODEL_NAME)

    private val sessionMutex = Mutex()
    private var env: OrtEnvironment? = null
    private var encoderSession: OrtSession? = null
    private var decoderSession: OrtSession? = null

    private data class CachedEmbedding(
        val cacheKey: String,
        val embeddings: FloatArray,
        val embeddingShape: LongArray,
        val resizedWidth: Int,
        val resizedHeight: Int,
        val sourceWidth: Int,
        val sourceHeight: Int
    )

    private var cachedEmbedding: CachedEmbedding? = null

    fun isModelDownloaded(): Boolean {
        return encoderFile.exists() && encoderFile.length() > MIN_VALID_BYTES &&
            decoderFile.exists() && decoderFile.length() > MIN_VALID_BYTES
    }

    fun getDownloadedSizeBytes(): Long {
        if (!isModelDownloaded()) return 0L
        return encoderFile.length() + decoderFile.length()
    }

    suspend fun deleteModels() = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            runCatching { encoderSession?.close() }
            runCatching { decoderSession?.close() }
            encoderSession = null
            decoderSession = null
            cachedEmbedding = null
            runCatching { encoderFile.delete() }
            runCatching { decoderFile.delete() }
            runCatching { File(modelDir, "${EdgeSamModelRegistry.ENCODER_MODEL_NAME}.tmp").delete() }
            runCatching { File(modelDir, "${EdgeSamModelRegistry.DECODER_MODEL_NAME}.tmp").delete() }
        }
    }

    suspend fun warmUpIfDownloaded(): Boolean = withContext(Dispatchers.IO) {
        if (!isModelDownloaded()) return@withContext false
        sessionMutex.withLock { ensureSessionsLocked() }
    }

    private fun ensureSessionsLocked(): Boolean {
        if (!isModelDownloaded()) return false
        if (encoderSession != null && decoderSession != null) return true
        return try {
            val environment = env ?: OrtEnvironment.getEnvironment().also { env = it }
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
            OrtSession.SessionOptions().use { options ->
                options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                options.setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
                options.setIntraOpNumThreads(threads)
                options.setInterOpNumThreads(1)
                options.addConfigEntry("session.intra_op.allow_spinning", "0")

                if (encoderSession == null) {
                    encoderSession = environment.createSession(encoderFile.absolutePath, options)
                }
                if (decoderSession == null) {
                    decoderSession = environment.createSession(decoderFile.absolutePath, options)
                }
            }
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to initialize EdgeSAM sessions", e)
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

        val maskAndMeta = sessionMutex.withLock {
            if (!ensureSessionsLocked()) return@withLock null
            val environment = env ?: return@withLock null
            val enc = encoderSession ?: return@withLock null
            val dec = decoderSession ?: return@withLock null

            val embedding = getOrComputeEmbeddingLocked(environment, enc, sourceBitmap, cacheKey)
                ?: return@withLock null

            val scale = min(
                SAM_INPUT_SIZE.toFloat() / sourceBitmap.width.toFloat(),
                SAM_INPUT_SIZE.toFloat() / sourceBitmap.height.toFloat()
            )
            val promptX = (imageX * scale).coerceIn(0f, (embedding.resizedWidth - 1).coerceAtLeast(0).toFloat())
            val promptY = (imageY * scale).coerceIn(0f, (embedding.resizedHeight - 1).coerceAtLeast(0).toFloat())

            runDecoderLocked(environment, dec, embedding, promptX, promptY)
        } ?: return@withContext null

        val (maskLogits, maskW, maskH, resizedW, resizedH) = maskAndMeta
        buildCutoutFromMask(
            sourceBitmap = sourceBitmap,
            maskLogits = maskLogits,
            maskW = maskW,
            maskH = maskH,
            resizedW = resizedW,
            resizedH = resizedH
        )
    }

    private fun getOrComputeEmbeddingLocked(
        environment: OrtEnvironment,
        enc: OrtSession,
        sourceBitmap: Bitmap,
        cacheKey: String
    ): CachedEmbedding? {
        val existing = cachedEmbedding
        if (existing != null &&
            existing.cacheKey == cacheKey &&
            existing.sourceWidth == sourceBitmap.width &&
            existing.sourceHeight == sourceBitmap.height
        ) {
            return existing
        }

        val scale = min(
            SAM_INPUT_SIZE.toFloat() / sourceBitmap.width.toFloat(),
            SAM_INPUT_SIZE.toFloat() / sourceBitmap.height.toFloat()
        )
        val resizedW = (sourceBitmap.width * scale).roundToInt().coerceIn(1, SAM_INPUT_SIZE)
        val resizedH = (sourceBitmap.height * scale).roundToInt().coerceIn(1, SAM_INPUT_SIZE)

        val scaledBitmap = Bitmap.createScaledBitmap(sourceBitmap, resizedW, resizedH, true)
        val pixels = IntArray(resizedW * resizedH)
        scaledBitmap.getPixels(pixels, 0, resizedW, 0, 0, resizedW, resizedH)
        if (scaledBitmap !== sourceBitmap && !scaledBitmap.isRecycled) {
            scaledBitmap.recycle()
        }

        val planeSize = SAM_INPUT_SIZE * SAM_INPUT_SIZE
        val inputFloats = FloatArray(3 * planeSize)
        for (y in 0 until resizedH) {
            val rowSrc = y * resizedW
            val rowDst = y * SAM_INPUT_SIZE
            for (x in 0 until resizedW) {
                val c = pixels[rowSrc + x]
                val r = ((c shr 16) and 0xFF).toFloat()
                val g = ((c shr 8) and 0xFF).toFloat()
                val b = (c and 0xFF).toFloat()
                val idx = rowDst + x
                inputFloats[idx] = (r - SAM_MEAN[0]) / SAM_STD[0]
                inputFloats[planeSize + idx] = (g - SAM_MEAN[1]) / SAM_STD[1]
                inputFloats[2 * planeSize + idx] = (b - SAM_MEAN[2]) / SAM_STD[2]
            }
        }

        val inputName = enc.inputNames.firstOrNull() ?: "images"
        val tensorShape = longArrayOf(1L, 3L, SAM_INPUT_SIZE.toLong(), SAM_INPUT_SIZE.toLong())

        return OnnxTensor.createTensor(environment, FloatBuffer.wrap(inputFloats), tensorShape).use { inputTensor ->
            enc.run(mapOf(inputName to inputTensor)).use { result ->
                val outTensor = result[0] as? OnnxTensor ?: return@use null
                val shape = outTensor.info.shape
                val fb = outTensor.floatBuffer
                val flat = FloatArray(fb.remaining())
                fb.get(flat)
                CachedEmbedding(
                    cacheKey = cacheKey,
                    embeddings = flat,
                    embeddingShape = shape,
                    resizedWidth = resizedW,
                    resizedHeight = resizedH,
                    sourceWidth = sourceBitmap.width,
                    sourceHeight = sourceBitmap.height
                ).also { cachedEmbedding = it }
            }
        }
    }

    private data class DecoderMaskResult(
        val maskLogits: FloatArray,
        val maskW: Int,
        val maskH: Int,
        val resizedW: Int,
        val resizedH: Int
    )

    private fun runDecoderLocked(
        environment: OrtEnvironment,
        dec: OrtSession,
        embedding: CachedEmbedding,
        promptX: Float,
        promptY: Float
    ): DecoderMaskResult? {
        val tensorsToClose = mutableListOf<OnnxTensor>()
        return try {
            val inputs = mutableMapOf<String, OnnxTensor>()
            val decInputs = dec.inputNames

            val embName = decInputs.firstOrNull { it.contains("embed", ignoreCase = true) } ?: "image_embeddings"
            val embTensor = OnnxTensor.createTensor(
                environment,
                FloatBuffer.wrap(embedding.embeddings),
                embedding.embeddingShape
            ).also { tensorsToClose.add(it) }
            inputs[embName] = embTensor

            val coordsName = decInputs.firstOrNull { it.contains("coord", ignoreCase = true) } ?: "point_coords"
            val coordsTensor = OnnxTensor.createTensor(
                environment,
                FloatBuffer.wrap(floatArrayOf(promptX, promptY)),
                longArrayOf(1L, 1L, 2L)
            ).also { tensorsToClose.add(it) }
            inputs[coordsName] = coordsTensor

            val labelsName = decInputs.firstOrNull { it.contains("label", ignoreCase = true) } ?: "point_labels"
            val labelsTensor = OnnxTensor.createTensor(
                environment,
                FloatBuffer.wrap(floatArrayOf(1f)),
                longArrayOf(1L, 1L)
            ).also { tensorsToClose.add(it) }
            inputs[labelsName] = labelsTensor

            decInputs.firstOrNull { it == "mask_input" }?.let { name ->
                val maskIn = OnnxTensor.createTensor(
                    environment,
                    FloatBuffer.wrap(FloatArray(256 * 256)),
                    longArrayOf(1L, 1L, 256L, 256L)
                ).also { tensorsToClose.add(it) }
                inputs[name] = maskIn
            }

            decInputs.firstOrNull { it == "has_mask_input" }?.let { name ->
                val hasMask = OnnxTensor.createTensor(
                    environment,
                    FloatBuffer.wrap(floatArrayOf(0f)),
                    longArrayOf(1L)
                ).also { tensorsToClose.add(it) }
                inputs[name] = hasMask
            }

            decInputs.firstOrNull { it == "orig_im_size" }?.let { name ->
                val origSize = OnnxTensor.createTensor(
                    environment,
                    FloatBuffer.wrap(floatArrayOf(SAM_INPUT_SIZE.toFloat(), SAM_INPUT_SIZE.toFloat())),
                    longArrayOf(2L)
                ).also { tensorsToClose.add(it) }
                inputs[name] = origSize
            }

            dec.run(inputs).use { result ->
                val outputNames = dec.outputNames.toList()
                val lowResIdx = outputNames.indexOfFirst { it.contains("low_res", ignoreCase = true) }
                val masksIdx = if (lowResIdx >= 0) lowResIdx else {
                    outputNames.indexOfFirst { it.contains("mask", ignoreCase = true) }.coerceAtLeast(0)
                }
                val iouIdx = outputNames.indexOfFirst {
                    it.contains("iou", ignoreCase = true) || it.contains("score", ignoreCase = true)
                }

                val maskTensor = result[masksIdx] as? OnnxTensor ?: return null
                val maskShape = maskTensor.info.shape
                if (maskShape.size < 4) return null
                val numMasks = maskShape[1].toInt().coerceAtLeast(1)
                val maskH = maskShape[2].toInt()
                val maskW = maskShape[3].toInt()

                val maskFb = maskTensor.floatBuffer
                val allMasks = FloatArray(maskFb.remaining())
                maskFb.get(allMasks)
                val maskStride = maskH * maskW

                val scores = FloatArray(numMasks) { 1f }
                if (iouIdx >= 0) {
                    val iouTensor = result[iouIdx] as? OnnxTensor
                    val iouBuf = iouTensor?.floatBuffer
                    if (iouBuf != null) {
                        for (i in 0 until min(numMasks, iouBuf.remaining())) {
                            scores[i] = iouBuf.get()
                        }
                    }
                }

                val validW = ((embedding.resizedWidth.toFloat() / SAM_INPUT_SIZE.toFloat()) * maskW).roundToInt().coerceIn(1, maskW)
                val validH = ((embedding.resizedHeight.toFloat() / SAM_INPUT_SIZE.toFloat()) * maskH).roundToInt().coerceIn(1, maskH)
                val validPixels = (validW * validH).coerceAtLeast(1)
                val areaRatios = FloatArray(numMasks)
                for (m in 0 until numMasks) {
                    val base = m * maskStride
                    if (base + maskStride > allMasks.size) continue
                    var fg = 0
                    for (y in 0 until validH) {
                        val row = base + y * maskW
                        for (x in 0 until validW) {
                            if (allMasks[row + x] > 0f) fg++
                        }
                    }
                    areaRatios[m] = fg.toFloat() / validPixels.toFloat()
                }

                // SAM/EdgeSAM outputs multiple granularity masks (sub-part -> part -> whole object).
                // Pick the largest plausible whole-object mask among high-confidence candidates so
                // tapping a shirt/face/wheel selects the whole person/object instead of a single part.
                val bestMaskIdx = if (numMasks > 1) {
                    val maxScore = scores.maxOrNull() ?: 1f
                    val wholeCandidates = (0 until numMasks).filter { i ->
                        areaRatios[i] in 0.003f..0.72f && scores[i] >= maxScore - 0.15f
                    }
                    wholeCandidates.maxByOrNull { areaRatios[it] }
                        ?: (0 until numMasks).maxByOrNull { scores[it] }
                        ?: 0
                } else {
                    0
                }

                val offset = bestMaskIdx * maskStride
                if (offset + maskStride > allMasks.size) return null

                val selectedMask = allMasks.copyOfRange(offset, offset + maskStride)
                DecoderMaskResult(
                    maskLogits = selectedMask,
                    maskW = maskW,
                    maskH = maskH,
                    resizedW = embedding.resizedWidth,
                    resizedH = embedding.resizedHeight
                )
            }
        } catch (e: Throwable) {
            Log.e(TAG, "EdgeSAM decoder inference failed", e)
            null
        } finally {
            tensorsToClose.forEach { runCatching { it.close() } }
        }
    }

    private fun buildCutoutFromMask(
        sourceBitmap: Bitmap,
        maskLogits: FloatArray,
        maskW: Int,
        maskH: Int,
        resizedW: Int,
        resizedH: Int
    ): SubjectCutoutResult? {
        val srcW = sourceBitmap.width
        val srcH = sourceBitmap.height
        val validMaskW = (resizedW.toFloat() / SAM_INPUT_SIZE.toFloat()) * maskW
        val validMaskH = (resizedH.toFloat() / SAM_INPUT_SIZE.toFloat()) * maskH

        // Find bounding box in source coordinates via smooth alpha sampling
        val alphaRow = ByteArray(srcW)
        val alphaFull = IntArray(srcW * srcH)
        var minX = srcW
        var minY = srcH
        var maxX = -1
        var maxY = -1

        for (y in 0 until srcH) {
            val my = (y.toFloat() / srcH.toFloat()) * validMaskH
            val y0 = my.toInt().coerceIn(0, maskH - 1)
            val y1 = (y0 + 1).coerceIn(0, maskH - 1)
            val wy = (my - y0).coerceIn(0f, 1f)
            val row0 = y0 * maskW
            val row1 = y1 * maskW

            for (x in 0 until srcW) {
                val mx = (x.toFloat() / srcW.toFloat()) * validMaskW
                val x0 = mx.toInt().coerceIn(0, maskW - 1)
                val x1 = (x0 + 1).coerceIn(0, maskW - 1)
                val wx = (mx - x0).coerceIn(0f, 1f)

                val v00 = maskLogits[row0 + x0]
                val v10 = maskLogits[row0 + x1]
                val v01 = maskLogits[row1 + x0]
                val v11 = maskLogits[row1 + x1]
                val logit = (v00 * (1f - wx) + v10 * wx) * (1f - wy) +
                    (v01 * (1f - wx) + v11 * wx) * wy

                // Soft anti-aliased edge around logit = 0
                val alpha = ((logit + 0.35f) / 0.70f).coerceIn(0f, 1f)
                val aInt = (alpha * 255f).roundToInt()
                alphaFull[y * srcW + x] = aInt
                if (aInt >= 128) {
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

        // Extract normalized contour points around the subject for the shimmer outline
        val contour = extractNormalizedContour(alphaFull, srcW, srcH, minX, minY, maxX, maxY)

        return SubjectCutoutResult(
            cutoutBitmap = cutoutBitmap,
            boundsInSource = Rect(cropLeft, cropTop, cropRight, cropBottom),
            normalizedContour = contour
        )
    }

    private fun extractNormalizedContour(
        alphaFull: IntArray,
        srcW: Int,
        srcH: Int,
        minX: Int,
        minY: Int,
        maxX: Int,
        maxY: Int
    ): List<Pair<Float, Float>> {
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val step = max(2, min(srcW, srcH) / 140)
        val borderPts = ArrayList<Pair<Float, Float>>(96)
        for (y in minY..maxY step step) {
            for (x in minX..maxX step step) {
                val idx = y * srcW + x
                if (alphaFull[idx] < 128) continue
                val leftOff = x - step < 0 || alphaFull[y * srcW + (x - step)] < 128
                val rightOff = x + step >= srcW || alphaFull[y * srcW + (x + step)] < 128
                val topOff = y - step < 0 || alphaFull[(y - step) * srcW + x] < 128
                val bottomOff = y + step >= srcH || alphaFull[(y + step) * srcW + x] < 128
                if (leftOff || rightOff || topOff || bottomOff) {
                    borderPts.add(x.toFloat() / srcW to y.toFloat() / srcH)
                }
            }
        }
        return borderPts.sortedBy { (nx, ny) ->
            atan2((ny * srcH - cy).toDouble(), (nx * srcW - cx).toDouble())
        }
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
