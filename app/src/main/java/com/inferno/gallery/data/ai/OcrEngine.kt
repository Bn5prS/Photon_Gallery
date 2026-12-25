package com.inferno.gallery.data.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.util.Log
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class OcrTextWord(
    val text: String,
    val boundingBox: Rect
)

data class OcrTextLine(
    val text: String,
    val confidence: Float,
    val boundingBox: Rect,
    val words: List<OcrTextWord>
)

data class OcrResult(
    val fullText: String,
    val lines: List<OcrTextLine>,
    val imageWidth: Int,
    val imageHeight: Int
)

/**
 * 100% FOSS, on-device ONNX Runtime OCR engine powered by PaddleOCR PP-OCRv5 Mobile
 * (Apache License 2.0, zero Google Play Services / ML Kit dependencies).
 *
 * Pipeline:
 * 1. DBNet text detection (`ppocrv5_mobile_det.onnx`, BGR ImageNet norm, max side 960)
 * 2. Perspective crop & upright alignment via Skia `Matrix.setPolyToPoly`
 * 3. Batched SVTR/CTC recognition (`ppocrv5_mobile_rec.onnx`, height 48, BGR `[-1, 1]`)
 * 4. Reading-order text reconstruction + word-level bounding boxes for viewer highlighting
 */
class OcrEngine private constructor(private val context: Context, private val threads: Int? = null) {

    companion object {
        private const val TAG = "OcrEngine"

        // Official PaddleOCR det ImageNet mean/std applied to BGR channels [0, 1, 2]
        private val DET_MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        private val DET_STD = floatArrayOf(0.229f, 0.224f, 0.225f)

        @Volatile
        private var INSTANCE: OcrEngine? = null

        fun isSupported(): Boolean {
            return Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "x86_64" }
        }

        /** A separate single-core engine for scanning photos in parallel. The caller must call [unloadModels]. */
        fun createForScan(context: Context) = OcrEngine(context.applicationContext, threads = 1)

        fun getInstance(context: Context): OcrEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: OcrEngine(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val modelDirFile = File(context.filesDir, OcrModelRegistry.MODEL_DIR)
    private val sessionLock = Any()

    @Volatile
    private var env: OrtEnvironment? = null
    private var detSession: OrtSession? = null
    private var recSession: OrtSession? = null
    private var vocab: List<String>? = null

    @Volatile
    private var isLoaded = false
    private val uiPriorityWaiters = java.util.concurrent.atomic.AtomicInteger(0)
    private val highlightCache = android.util.LruCache<String, OcrResult>(12)

    private class InFlightOcrCall {
        val latch = java.util.concurrent.CountDownLatch(1)
        @Volatile var result: OcrResult? = null
    }
    private val inFlightCalls = HashMap<String, InFlightOcrCall>()
    private var reusableDetPixels: IntArray? = null
    private var reusableDetFloatData: FloatArray? = null
    private var reusableDetProbMap: FloatArray? = null
    private var reusableRecBatchFloatData: FloatArray? = null
    private var reusableRecCropPixels: IntArray? = null
    private var reusableRecProbMap: FloatArray? = null
    private var reusableDirectInput: FloatBuffer? = null

    /** ONNX Runtime copies a heap buffer into a new direct one on every run; one reused direct buffer avoids that churn. */
    private fun directInput(data: FloatArray, count: Int): FloatBuffer {
        val buffer = reusableDirectInput?.takeIf { it.capacity() >= count }
            ?: java.nio.ByteBuffer.allocateDirect(count * 4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer()
                .also { reusableDirectInput = it }
        buffer.clear()
        buffer.put(data, 0, count)
        buffer.flip()
        return buffer
    }

    fun hasUiPriorityRequest(): Boolean = uiPriorityWaiters.get() > 0

    fun warmUpIfDownloaded(): Boolean = loadModels()

    fun getDetModelFile(): File = File(modelDirFile, OcrModelRegistry.DET_MODEL_NAME)
    fun getRecModelFile(): File = File(modelDirFile, OcrModelRegistry.REC_MODEL_NAME)

    fun isModelDownloaded(): Boolean {
        if (!isSupported()) return false
        val detFile = getDetModelFile()
        val recFile = getRecModelFile()
        return detFile.exists() && detFile.length() > 2 * 1024 * 1024L &&
            recFile.exists() && recFile.length() > 8 * 1024 * 1024L
    }

    fun loadModels(): Boolean = synchronized(sessionLock) {
        if (isLoaded && detSession != null && recSession != null && vocab != null) return true
        if (!isSupported() || !isModelDownloaded()) return false

        try {
            val loadedVocab = vocab ?: loadVocabularyFromAssets().also { vocab = it }
            if (loadedVocab.size < OcrModelRegistry.DICT_CHAR_COUNT) {
                Log.e(TAG, "PP-OCRv5 dictionary asset invalid (${loadedVocab.size} entries).")
                return false
            }

            val environment = env ?: OrtEnvironment.getEnvironment().also { env = it }
            // Cap to 2 intra-op threads to prevent multi-core thermal runaway (>40°C) during background OCR
            val numThreads = threads ?: Runtime.getRuntime().availableProcessors().coerceIn(1, 2)
            OrtSession.SessionOptions().use { options ->
                options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                options.setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
                options.setIntraOpNumThreads(numThreads)
                options.setInterOpNumThreads(1)
                options.addConfigEntry("session.intra_op.allow_spinning", "0")

                if (detSession == null) {
                    detSession = environment.createSession(getDetModelFile().absolutePath, options)
                }
                if (recSession == null) {
                    recSession = environment.createSession(getRecModelFile().absolutePath, options)
                }
            }
            isLoaded = true
            Log.d(
                TAG,
                "PP-OCRv5 Mobile ONNX loaded (det=${getDetModelFile().length() / 1024} KB, " +
                    "rec=${getRecModelFile().length() / 1024} KB, vocab=${loadedVocab.size})."
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load PP-OCRv5 ONNX models: ${e.message}", e)
            closeLocked()
            false
        }
    }

    private fun loadVocabularyFromAssets(): List<String> {
        val dictLines = context.assets.open(OcrModelRegistry.DICT_ASSET_PATH).bufferedReader(Charsets.UTF_8).use { reader ->
            reader.readLines()
        }
        return OcrPostProcessor.buildVocabulary(dictLines)
    }

    /**
     * Runs full PP-OCRv5 detection + recognition on [bitmap].
     *
     * @return `null` if OCR models are not downloaded/supported or an inference error occurs
     * (so callers know not to mark the image as indexed); otherwise an [OcrResult] whose [OcrResult.fullText]
     * may be empty if the image contains no text.
     */
    fun recognize(
        bitmap: Bitmap,
        rotationDegrees: Int = 0,
        detLimitSideLen: Int = OcrModelRegistry.DET_LIMIT_SIDE_LEN,
        detBoxThresh: Float = OcrModelRegistry.DET_BOX_THRESH,
        detMaxCandidates: Int = OcrModelRegistry.DET_MAX_CANDIDATES,
        recScoreThreshold: Float = OcrModelRegistry.REC_SCORE_THRESH,
        recBatchSize: Int = OcrModelRegistry.REC_BATCH_SIZE,
        recMaxWidth: Int = OcrModelRegistry.REC_MAX_WIDTH,
        isUiPriority: Boolean = false
    ): OcrResult? {
        if (bitmap.isRecycled || bitmap.width < 8 || bitmap.height < 8) {
            return OcrResult("", emptyList(), bitmap.width, bitmap.height)
        }
        if (!isSupported() || !isModelDownloaded()) return null

        val upright = rotateIfNeeded(bitmap, rotationDegrees)
        return try {
            runPipelineYieldable(
                bitmap = upright,
                detLimitSideLen = detLimitSideLen,
                detBoxThresh = detBoxThresh,
                detMaxCandidates = detMaxCandidates,
                recScoreThreshold = recScoreThreshold,
                recBatchSize = recBatchSize,
                recMaxWidth = recMaxWidth,
                isUiPriority = isUiPriority
            )
        } finally {
            if (upright !== bitmap && !upright.isRecycled) {
                upright.recycle()
            }
        }
    }

    /**
     * Low-latency on-demand OCR for interactive fullscreen viewer text selection & first-pass highlight.
     * Uses a tight detection resolution, smaller aspect-coherent batches, and bounded recognition
     * width while still populating the shared result cache for instant re-entry.
     */
    fun recognizeUriForViewer(
        context: Context,
        uri: Uri,
        filePath: String = ""
    ): OcrResult? = recognizeUri(
        context = context,
        uri = uri,
        filePath = filePath,
        maxDim = OcrModelRegistry.VIEWER_MAX_DIM,
        detLimitSideLen = OcrModelRegistry.VIEWER_DET_LIMIT_SIDE_LEN,
        detBoxThresh = OcrModelRegistry.VIEWER_DET_BOX_THRESH,
        detMaxCandidates = OcrModelRegistry.VIEWER_DET_MAX_CANDIDATES,
        recScoreThreshold = OcrModelRegistry.VIEWER_REC_SCORE_THRESH,
        longAspectDetLimit = OcrModelRegistry.VIEWER_LONG_ASPECT_DET_LIMIT,
        recBatchSize = OcrModelRegistry.VIEWER_REC_BATCH_SIZE,
        recMaxWidth = OcrModelRegistry.VIEWER_REC_MAX_WIDTH
    )

    /**
     * Convenience entry point for on-demand UI OCR (e.g. search-term highlighting in `DetailScreen`).
     */
    fun recognizeUri(
        context: Context,
        uri: Uri,
        filePath: String = "",
        maxDim: Int = 2048,
        detLimitSideLen: Int = OcrModelRegistry.DET_LIMIT_SIDE_LEN,
        detBoxThresh: Float = OcrModelRegistry.HIGHLIGHT_DET_BOX_THRESH,
        detMaxCandidates: Int = OcrModelRegistry.HIGHLIGHT_DET_MAX_CANDIDATES,
        recScoreThreshold: Float = OcrModelRegistry.HIGHLIGHT_REC_SCORE_THRESH,
        longAspectDetLimit: Int = OcrModelRegistry.HIGHLIGHT_LONG_ASPECT_DET_LIMIT,
        recBatchSize: Int = OcrModelRegistry.REC_BATCH_SIZE,
        recMaxWidth: Int = OcrModelRegistry.REC_MAX_WIDTH
    ): OcrResult? {
        if (!isSupported() || !isModelDownloaded()) return null
        val cacheKey = "${uri}|${maxDim}|${detLimitSideLen}|${recScoreThreshold}|${recMaxWidth}"
        synchronized(highlightCache) {
            highlightCache.get(cacheKey)?.let { return it }
        }
        var existingCall: InFlightOcrCall? = null
        var ownedCall: InFlightOcrCall? = null
        synchronized(inFlightCalls) {
            synchronized(highlightCache) {
                highlightCache.get(cacheKey)?.let { return it }
            }
            existingCall = inFlightCalls[cacheKey]
            if (existingCall == null) {
                ownedCall = InFlightOcrCall().also { inFlightCalls[cacheKey] = it }
            }
        }
        if (existingCall != null) {
            uiPriorityWaiters.incrementAndGet()
            return try {
                existingCall!!.latch.await()
                existingCall!!.result
            } finally {
                uiPriorityWaiters.decrementAndGet()
            }
        }
        val activeCall = ownedCall!!
        uiPriorityWaiters.incrementAndGet()
        return try {
            val bitmap = FaceScanHelper.decodeSampledBitmap(context, filePath, uri, maxDim) ?: return null
            try {
                val minSide = min(bitmap.width, bitmap.height).coerceAtLeast(1).toFloat()
                val maxSide = max(bitmap.width, bitmap.height).toFloat()
                val effectiveDetLimit = if (maxSide / minSide > 2.2f) {
                    max(detLimitSideLen, longAspectDetLimit)
                } else {
                    detLimitSideLen
                }
                val result = recognize(
                    bitmap = bitmap,
                    rotationDegrees = 0,
                    detLimitSideLen = effectiveDetLimit,
                    detBoxThresh = detBoxThresh,
                    detMaxCandidates = detMaxCandidates,
                    recScoreThreshold = recScoreThreshold,
                    recBatchSize = recBatchSize,
                    recMaxWidth = recMaxWidth,
                    isUiPriority = true
                )
                if (result != null) {
                    synchronized(highlightCache) {
                        highlightCache.put(cacheKey, result)
                    }
                    activeCall.result = result
                }
                result
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        } finally {
            uiPriorityWaiters.decrementAndGet()
            synchronized(inFlightCalls) {
                inFlightCalls.remove(cacheKey)
            }
            activeCall.latch.countDown()
        }
    }

    private fun rotateIfNeeded(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
        val normalized = ((rotationDegrees % 360) + 360) % 360
        if (normalized == 0) return bitmap
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Throwable) {
            bitmap
        }
    }

    private data class WarpedLineCrop(
        val originalIndex: Int,
        val quad: OcrQuad,
        val bitmap: Bitmap,
        val isVerticalRotated: Boolean,
        val whRatio: Float
    )

    private fun runPipelineYieldable(
        bitmap: Bitmap,
        detLimitSideLen: Int,
        detBoxThresh: Float,
        detMaxCandidates: Int,
        recScoreThreshold: Float,
        recBatchSize: Int,
        recMaxWidth: Int,
        isUiPriority: Boolean
    ): OcrResult? {
        val imgW = bitmap.width
        val imgH = bitmap.height

        // 1. Run DBNet text detection
        val quads = synchronized(sessionLock) {
            if (!loadModels()) return null
            val currentEnv = env ?: return null
            val currentDet = detSession ?: return null
            runDetectionLocked(
                bitmap = bitmap,
                currentEnv = currentEnv,
                currentDet = currentDet,
                detLimitSideLen = detLimitSideLen,
                detBoxThresh = detBoxThresh,
                detMaxCandidates = detMaxCandidates
            )
        } ?: return null
        if (quads.isEmpty()) {
            return OcrResult("", emptyList(), imgW, imgH)
        }

        // 2. Perspective-warp every detected text quad directly into a 48px-tall upright line bitmap
        val crops = ArrayList<WarpedLineCrop>(quads.size)
        for ((idx, quad) in quads.withIndex()) {
            val (cropBmp, isVertical) = warpQuadToBitmap(bitmap, quad, recMaxWidth) ?: continue
            val ratio = cropBmp.width.toFloat() / cropBmp.height.coerceAtLeast(1).toFloat()
            crops.add(WarpedLineCrop(idx, quad, cropBmp, isVertical, ratio))
        }
        if (crops.isEmpty()) {
            return OcrResult("", emptyList(), imgW, imgH)
        }

        // 3. Sort by width and run aspect-coherent mini-batched recognition (yielding between batches to UI OCR)
        val sortedByWidth = crops.sortedBy { it.bitmap.width }
        val recognizedByOrigIndex = arrayOfNulls<OcrTextLine>(quads.size)

        try {
            val batchSize = recBatchSize.coerceAtLeast(1)
            var batchStart = 0
            while (batchStart < sortedByWidth.size) {
                if (!isUiPriority && uiPriorityWaiters.get() > 0) {
                    runCatching { Thread.sleep(20) }
                }
                val firstWidth = sortedByWidth[batchStart].bitmap.width
                val maxAllowedWidth = max(firstWidth + 64, (firstWidth * 1.45f).toInt())
                var batchEnd = batchStart + 1
                while (batchEnd < sortedByWidth.size &&
                    (batchEnd - batchStart) < batchSize &&
                    sortedByWidth[batchEnd].bitmap.width <= maxAllowedWidth
                ) {
                    batchEnd++
                }
                val batch = sortedByWidth.subList(batchStart, batchEnd)
                synchronized(sessionLock) {
                    if (loadModels()) {
                        val currentEnv = env
                        val currentRec = recSession
                        val currentVocab = vocab
                        if (currentEnv != null && currentRec != null && currentVocab != null) {
                            runRecognitionBatchLocked(
                                batch = batch,
                                imgW = imgW,
                                imgH = imgH,
                                currentEnv = currentEnv,
                                currentRec = currentRec,
                                currentVocab = currentVocab,
                                recScoreThreshold = recScoreThreshold,
                                recMaxWidth = recMaxWidth,
                                outByOrigIndex = recognizedByOrigIndex
                            )
                        }
                    }
                }
                batchStart = batchEnd
            }
        } finally {
            for (c in crops) {
                if (!c.bitmap.isRecycled) c.bitmap.recycle()
            }
        }

        // 4. Reassemble in reading order
        val finalLines = ArrayList<OcrTextLine>(quads.size)
        for (line in recognizedByOrigIndex) {
            if (line != null && line.text.isNotBlank()) {
                finalLines.add(line)
            }
        }
        val fullText = finalLines.joinToString("\n") { it.text }
        return OcrResult(fullText = fullText, lines = finalLines, imageWidth = imgW, imageHeight = imgH)
    }

    private fun runDetectionLocked(
        bitmap: Bitmap,
        currentEnv: OrtEnvironment,
        currentDet: OrtSession,
        detLimitSideLen: Int,
        detBoxThresh: Float,
        detMaxCandidates: Int
    ): List<OcrQuad>? {
        val srcW = bitmap.width
        val srcH = bitmap.height
        val (resizeW, resizeH) = OcrPostProcessor.computeDetResizeDims(srcW, srcH, detLimitSideLen)

        val resized = if (resizeW != srcW || resizeH != srcH) {
            Bitmap.createScaledBitmap(bitmap, resizeW, resizeH, true)
        } else {
            bitmap
        }

        val planeSize = resizeW * resizeH
        val pixels = reusableDetPixels?.takeIf { it.size >= planeSize }
            ?: IntArray(planeSize).also { reusableDetPixels = it }
        try {
            resized.getPixels(pixels, 0, resizeW, 0, 0, resizeW, resizeH)
        } finally {
            if (resized !== bitmap && !resized.isRecycled) {
                resized.recycle()
            }
        }

        // Official PP-OCRv5_mobile_det preprocessing:
        // BGR channel order, scale 1/255, mean [0.485, 0.456, 0.406], std [0.229, 0.224, 0.225]
        val neededFloat = 3 * planeSize
        val floatData = reusableDetFloatData?.takeIf { it.size >= neededFloat }
            ?: FloatArray(neededFloat).also { reusableDetFloatData = it }
        val inv255 = 1f / 255f
        val mean0 = DET_MEAN[0]; val invStd0 = 1f / DET_STD[0]
        val mean1 = DET_MEAN[1]; val invStd1 = 1f / DET_STD[1]
        val mean2 = DET_MEAN[2]; val invStd2 = 1f / DET_STD[2]

        for (i in 0 until planeSize) {
            val p = pixels[i]
            val b = (p and 0xFF) * inv255
            val g = ((p shr 8) and 0xFF) * inv255
            val r = ((p shr 16) and 0xFF) * inv255
            floatData[i] = (b - mean0) * invStd0
            floatData[i + planeSize] = (g - mean1) * invStd1
            floatData[i + 2 * planeSize] = (r - mean2) * invStd2
        }

        val inputShape = longArrayOf(1, 3, resizeH.toLong(), resizeW.toLong())
        val inputName = currentDet.inputNames.firstOrNull() ?: "x"
        val tensor = OnnxTensor.createTensor(currentEnv, directInput(floatData, neededFloat), inputShape)

        return try {
            currentDet.run(mapOf(inputName to tensor)).use { results ->
                val outTensor = runCatching { results.get(0) as? OnnxTensor }.getOrNull()
                    ?: (results.firstOrNull()?.value as? OnnxTensor)
                    ?: return@use emptyList()
                val info = outTensor.info
                val shape = info.shape
                val outH = if (shape.size >= 4) shape[2].toInt() else resizeH
                val outW = if (shape.size >= 4) shape[3].toInt() else resizeW
                val buf = outTensor.floatBuffer ?: return@use emptyList()
                val ro = buf.asReadOnlyBuffer()
                ro.rewind()
                val neededProb = ro.remaining()
                val probMap = reusableDetProbMap?.takeIf { it.size >= neededProb }
                    ?: FloatArray(neededProb).also { reusableDetProbMap = it }
                ro.get(probMap, 0, neededProb)

                OcrPostProcessor.extractTextBoxes(
                    probMap = probMap,
                    mapW = outW,
                    mapH = outH,
                    srcW = srcW,
                    srcH = srcH,
                    boxThresh = detBoxThresh,
                    maxCandidates = detMaxCandidates
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "PP-OCRv5 detection error: ${e.message}", e)
            null
        } finally {
            tensor.close()
        }
    }

    private fun warpQuadToBitmap(
        source: Bitmap,
        quad: OcrQuad,
        recMaxWidth: Int
    ): Pair<Bitmap, Boolean>? {
        val rawW = quad.cropWidth.coerceIn(4, 2400)
        val rawH = quad.cropHeight.coerceIn(4, 2400)
        val isVertical = rawH >= rawW * 1.5f

        val dstH = OcrModelRegistry.REC_IMG_HEIGHT
        val uprightW = if (isVertical) rawH.toFloat() else rawW.toFloat()
        val uprightH = if (isVertical) rawW.toFloat() else rawH.toFloat()
        val dstW = OcrPostProcessor.computeRecTargetWidth(
            rawWidth = uprightW,
            rawHeight = uprightH,
            recHeight = dstH,
            recMaxWidth = recMaxWidth
        )

        val srcPts = floatArrayOf(
            quad.tl.x, quad.tl.y,
            quad.tr.x, quad.tr.y,
            quad.br.x, quad.br.y,
            quad.bl.x, quad.bl.y
        )
        // If vertical text, map quad rotated 90° clockwise directly into exact 48px recognition height
        // in a single perspective pass (eliminating intermediate Bitmap.createScaledBitmap allocation).
        val dstPts = if (!isVertical) {
            floatArrayOf(
                0f, 0f,
                dstW.toFloat(), 0f,
                dstW.toFloat(), dstH.toFloat(),
                0f, dstH.toFloat()
            )
        } else {
            floatArrayOf(
                dstW.toFloat(), 0f,
                dstW.toFloat(), dstH.toFloat(),
                0f, dstH.toFloat(),
                0f, 0f
            )
        }

        return try {
            val matrix = Matrix()
            if (!matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) {
                return null
            }
            val out = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            canvas.drawBitmap(source, matrix, paint)
            out to isVertical
        } catch (_: Throwable) {
            null
        }
    }

    private fun runRecognitionBatchLocked(
        batch: List<WarpedLineCrop>,
        imgW: Int,
        imgH: Int,
        currentEnv: OrtEnvironment,
        currentRec: OrtSession,
        currentVocab: List<String>,
        recScoreThreshold: Float,
        recMaxWidth: Int,
        outByOrigIndex: Array<OcrTextLine?>
    ) {
        if (batch.isEmpty()) return

        val recH = OcrModelRegistry.REC_IMG_HEIGHT
        val safeMaxW = recMaxWidth.coerceAtLeast(32)
        var maxItemW = OcrModelRegistry.REC_DEFAULT_WIDTH
        for (item in batch) {
            if (item.bitmap.width > maxItemW) maxItemW = item.bitmap.width
        }
        val batchW = maxItemW.coerceIn(32, safeMaxW)
        val batchSize = batch.size
        val planeSize = recH * batchW
        val sampleStride = 3 * planeSize
        val totalFloats = batchSize * sampleStride
        val batchData = reusableRecBatchFloatData?.takeIf { it.size >= totalFloats }
            ?: FloatArray(totalFloats).also { reusableRecBatchFloatData = it }
        java.util.Arrays.fill(batchData, 0, totalFloats, 0f)
        val validRatios = FloatArray(batchSize)

        for ((bIdx, item) in batch.withIndex()) {
            val resizedW = item.bitmap.width.coerceIn(1, batchW)
            validRatios[bIdx] = resizedW.toFloat() / batchW.toFloat()

            val scaled = if (item.bitmap.width != resizedW || item.bitmap.height != recH) {
                Bitmap.createScaledBitmap(item.bitmap, resizedW, recH, true)
            } else {
                item.bitmap
            }
            val neededCropPixels = resizedW * recH
            val pixels = reusableRecCropPixels?.takeIf { it.size >= neededCropPixels }
                ?: IntArray(neededCropPixels).also { reusableRecCropPixels = it }
            try {
                scaled.getPixels(pixels, 0, resizedW, 0, 0, resizedW, recH)
            } finally {
                if (scaled !== item.bitmap && !scaled.isRecycled) {
                    scaled.recycle()
                }
            }

            // Official PP-OCRv5_mobile_rec preprocessing:
            // BGR channel order, (pixel / 255.0 - 0.5) / 0.5 = pixel / 127.5 - 1.0, right zero-padded
            val baseOffset = bIdx * sampleStride
            val inv127_5 = 1f / 127.5f
            for (y in 0 until recH) {
                val srcRow = y * resizedW
                val dstRow = y * batchW
                for (x in 0 until resizedW) {
                    val p = pixels[srcRow + x]
                    val d = dstRow + x
                    batchData[baseOffset + d] = (p and 0xFF) * inv127_5 - 1f
                    batchData[baseOffset + planeSize + d] = ((p shr 8) and 0xFF) * inv127_5 - 1f
                    batchData[baseOffset + 2 * planeSize + d] = ((p shr 16) and 0xFF) * inv127_5 - 1f
                }
            }
        }

        val inputShape = longArrayOf(batchSize.toLong(), 3, recH.toLong(), batchW.toLong())
        val inputName = currentRec.inputNames.firstOrNull() ?: "x"
        val tensor = OnnxTensor.createTensor(currentEnv, directInput(batchData, totalFloats), inputShape)

        try {
            currentRec.run(mapOf(inputName to tensor)).use { results ->
                val outTensor = runCatching { results.get(0) as? OnnxTensor }.getOrNull()
                    ?: (results.firstOrNull()?.value as? OnnxTensor)
                    ?: return
                val shape = outTensor.info.shape
                if (shape.size < 3) return
                val outBatch = shape[0].toInt()
                val timeSteps = shape[1].toInt()
                val vocabSize = shape[2].toInt()

                val buf = outTensor.floatBuffer ?: return
                val ro = buf.asReadOnlyBuffer()
                ro.rewind()
                val neededProbs = ro.remaining()
                val flatProbs = reusableRecProbMap?.takeIf { it.size >= neededProbs }
                    ?: FloatArray(neededProbs).also { reusableRecProbMap = it }
                ro.get(flatProbs, 0, neededProbs)

                val sampleProbStride = timeSteps * vocabSize
                val count = min(batchSize, outBatch)
                for (bIdx in 0 until count) {
                    val decoded = OcrPostProcessor.decodeCtc(
                        probs = flatProbs,
                        offset = bIdx * sampleProbStride,
                        timeSteps = timeSteps,
                        vocabSize = vocabSize,
                        vocab = currentVocab,
                        validWidthRatio = validRatios[bIdx]
                    )
                    if (decoded.text.isBlank() || decoded.confidence < recScoreThreshold) {
                        continue
                    }
                    val item = batch[bIdx]
                    val lineBox = item.quad.boundingRect(imgW, imgH).toAndroidRect()
                    val wordBoxes = decoded.words.map { w ->
                        val rect = item.quad.subSpanRect(
                            startFrac = w.startFraction,
                            endFrac = w.endFraction,
                            imageWidth = imgW,
                            imageHeight = imgH,
                            isVerticalRotated = item.isVerticalRotated
                        ).toAndroidRect()
                        OcrTextWord(text = w.text, boundingBox = rect)
                    }
                    outByOrigIndex[item.originalIndex] = OcrTextLine(
                        text = decoded.text,
                        confidence = decoded.confidence,
                        boundingBox = lineBox,
                        words = wordBoxes
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "PP-OCRv5 recognition batch error: ${e.message}", e)
        } finally {
            tensor.close()
        }
    }

    private fun OcrRect.toAndroidRect(): Rect = Rect(left, top, right, bottom)

    fun unloadModels() {
        synchronized(sessionLock) {
            closeLocked()
        }
    }

    fun deleteModels() {
        synchronized(sessionLock) {
            closeLocked()
            highlightCache.evictAll()
            runCatching { modelDirFile.deleteRecursively() }
        }
    }

    private fun closeLocked() {
        isLoaded = false
        try { detSession?.close() } catch (_: Exception) {}
        try { recSession?.close() } catch (_: Exception) {}
        detSession = null
        recSession = null
        reusableDetPixels = null
        reusableDetFloatData = null
        reusableDetProbMap = null
        reusableRecBatchFloatData = null
        reusableRecCropPixels = null
        reusableRecProbMap = null
        reusableDirectInput = null
    }
}
