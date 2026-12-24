package com.inferno.gallery.data.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.JsonReader
import android.util.JsonToken
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Optional multilingual multimodal semantic search engine powered by EmbeddingGemma-2 (q4 ONNX)
 * with Matryoshka Representation Learning (MRL) 256-d truncated L2-normalized embeddings.
 *
 * Designed for 8 GB+ RAM devices as an opt-in backend alongside the default MobileCLIP2-S2.
 */
class EmbeddingGemmaEngine private constructor(context: Context) {

    companion object {
        private const val TAG = "EmbeddingGemmaEngine"
        const val MODEL_DIR = "embedding_gemma2_q4"

        const val VISION_MODEL_NAME = "vision_encoder_q4.onnx"
        const val VISION_DATA_NAME = "vision_encoder_q4.onnx_data"
        const val AUDIO_MODEL_NAME = "audio_encoder_q4.onnx"
        const val AUDIO_DATA_NAME = "audio_encoder_q4.onnx_data"
        const val TEXT_MODEL_NAME = "model_q4.onnx"
        const val TEXT_DATA_NAME = "model_q4.onnx_data"
        const val TOKENIZER_NAME = "tokenizer.json"

        const val IMAGE_SIZE = 288
        const val PATCH_SIZE = 16
        const val GRID_SIZE = IMAGE_SIZE / PATCH_SIZE // 18
        const val NUM_PATCHES = GRID_SIZE * GRID_SIZE // 324
        const val POOL_KERNEL = 3
        const val NUM_IMAGE_TOKENS = (GRID_SIZE / POOL_KERNEL) * (GRID_SIZE / POOL_KERNEL) // 36
        const val VISION_FEAT_DIM = 512
        const val FULL_EMBED_DIM = 768
        const val MRL_DIM = 256
        private const val MAX_BATCH_IMAGES = 4

        @Volatile
        private var instance: EmbeddingGemmaEngine? = null

        fun getInstance(context: Context): EmbeddingGemmaEngine {
            return instance ?: synchronized(this) {
                instance ?: EmbeddingGemmaEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val appContext = context.applicationContext
    private val modelDir: File get() = File(appContext.filesDir, MODEL_DIR)

    private var ortEnv: OrtEnvironment? = null
    private var visionSession: OrtSession? = null
    private var audioSession: OrtSession? = null
    private var modelSession: OrtSession? = null
    private var tokenizer: GemmaBpeTokenizer? = null
    private var tokenizerHasBpe: Boolean = false
    private val lock = Any()

    // Reusable per-image & batch buffers (only accessed inside synchronized(lock))
    private val reusablePixels = IntArray(IMAGE_SIZE * IMAGE_SIZE)
    private val reusablePatchFloats = FloatArray(NUM_PATCHES * PATCH_SIZE * PATCH_SIZE * 3)
    private val reusablePosIds = LongArray(NUM_PATCHES * 2).apply {
        for (py in 0 until GRID_SIZE) {
            for (px in 0 until GRID_SIZE) {
                val idx = (py * GRID_SIZE + px) * 2
                this[idx] = px.toLong()
                this[idx + 1] = py.toLong()
            }
        }
    }
    private val reusableBatchPatches = FloatArray(MAX_BATCH_IMAGES * NUM_PATCHES * PATCH_SIZE * PATCH_SIZE * 3)
    private val reusableBatchPos = LongArray(MAX_BATCH_IMAGES * NUM_PATCHES * 2).apply {
        val singleLen = NUM_PATCHES * 2
        for (i in 0 until MAX_BATCH_IMAGES) {
            System.arraycopy(reusablePosIds, 0, this, i * singleLen, singleLen)
        }
    }
    private var cachedImagePromptIds: LongArray? = null
    private val cachedHannWindow: FloatArray by lazy {
        FloatArray(320) { i -> (0.5f * (1f - cos((2.0 * PI * i) / 320).toFloat())) }
    }
    private val cachedHtkMelBank: FloatArray by lazy {
        buildHtkMelFilterbank(16000f, 512, 128)
    }

    private fun buildSessionOptions(): OrtSession.SessionOptions {
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 3)
        return OrtSession.SessionOptions().apply {
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL)
            setIntraOpNumThreads(threads)
            setInterOpNumThreads(1)
            addConfigEntry("session.intra_op.allow_spinning", "0")
            addConfigEntry("session.set_denormal_as_zero", "1")
            addConfigEntry("session.use_env_allocators", "1")
        }
    }

    fun getModelFiles(): List<File> = listOf(
        File(modelDir, VISION_MODEL_NAME),
        File(modelDir, VISION_DATA_NAME),
        File(modelDir, AUDIO_MODEL_NAME),
        File(modelDir, AUDIO_DATA_NAME),
        File(modelDir, TEXT_MODEL_NAME),
        File(modelDir, TEXT_DATA_NAME),
        File(modelDir, TOKENIZER_NAME)
    )

    fun isModelDownloaded(): Boolean {
        val dir = modelDir
        if (!dir.exists()) return false
        return getModelFiles().all { it.exists() && it.length() > 1024L }
    }

    fun getModelSizeBytes(): Long = getModelFiles().sumOf { if (it.exists()) it.length() else 0L }

    fun deleteModels() {
        synchronized(lock) {
            runCatching { visionSession?.close() }
            runCatching { audioSession?.close() }
            runCatching { modelSession?.close() }
            visionSession = null
            audioSession = null
            modelSession = null
            tokenizer = null
            modelDir.deleteRecursively()
        }
    }

    fun ensureLoaded(needBpeTokenizer: Boolean = false): Boolean {
        synchronized(lock) {
            val tokReady = tokenizer != null && (!needBpeTokenizer || tokenizerHasBpe)
            if (visionSession != null && modelSession != null && tokReady) return true
            if (!isModelDownloaded()) return false
            return try {
                val env = ortEnv ?: OrtEnvironment.getEnvironment().also { ortEnv = it }
                buildSessionOptions().use { opts ->
                    if (visionSession == null) {
                        visionSession = env.createSession(File(modelDir, VISION_MODEL_NAME).absolutePath, opts)
                    }
                    if (modelSession == null) {
                        modelSession = env.createSession(File(modelDir, TEXT_MODEL_NAME).absolutePath, opts)
                    }
                }
                if (tokenizer == null || (needBpeTokenizer && !tokenizerHasBpe)) {
                    tokenizer = GemmaBpeTokenizer.fromFile(File(modelDir, TOKENIZER_NAME), loadBpe = needBpeTokenizer)
                    tokenizerHasBpe = needBpeTokenizer
                }
                true
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to load EmbeddingGemma-2 sessions", e)
                false
            }
        }
    }

    fun closeSessions() {
        synchronized(lock) {
            runCatching { visionSession?.close() }
            runCatching { audioSession?.close() }
            runCatching { modelSession?.close() }
            visionSession = null
            audioSession = null
            modelSession = null
        }
    }

    /**
     * Releases vision/audio indexing encoders while keeping the text model & tokenizer warm
     * so interactive search queries stay fast and avoid reloading 350 MB from disk.
     */
    fun releaseMediaEncoders() {
        synchronized(lock) {
            runCatching { visionSession?.close() }
            runCatching { audioSession?.close() }
            visionSession = null
            audioSession = null
        }
    }

    private fun fillPatchFloats(bitmap: Bitmap, dst: FloatArray, dstOffset: Int) {
        val scaled = if (bitmap.width == IMAGE_SIZE && bitmap.height == IMAGE_SIZE) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, IMAGE_SIZE, IMAGE_SIZE, true)
        }
        val pixels = reusablePixels
        scaled.getPixels(pixels, 0, IMAGE_SIZE, 0, 0, IMAGE_SIZE, IMAGE_SIZE)
        if (scaled !== bitmap && !scaled.isRecycled) {
            scaled.recycle()
        }
        var pIdx = dstOffset
        val inv255 = 1f / 255f
        for (py in 0 until GRID_SIZE) {
            val y0 = py * PATCH_SIZE
            for (px in 0 until GRID_SIZE) {
                val x0 = px * PATCH_SIZE
                for (dy in 0 until PATCH_SIZE) {
                    val rowOffset = (y0 + dy) * IMAGE_SIZE + x0
                    for (dx in 0 until PATCH_SIZE) {
                        val c = pixels[rowOffset + dx]
                        dst[pIdx++] = ((c shr 16) and 0xFF) * inv255
                        dst[pIdx++] = ((c shr 8) and 0xFF) * inv255
                        dst[pIdx++] = (c and 0xFF) * inv255
                    }
                }
            }
        }
    }

    /**
     * Batched image encoder (up to 4 images per ONNX pass) to amortize weight-streaming
     * across mobile LPDDR bandwidth.
     */
    fun encodeImagesBatch(bitmaps: List<Bitmap>): List<FloatArray?> {
        if (bitmaps.isEmpty()) return emptyList()
        if (bitmaps.size == 1) return listOf(encodeImage(bitmaps[0]))
        synchronized(lock) {
            if (!ensureLoaded(needBpeTokenizer = false)) return List(bitmaps.size) { null }
            val env = ortEnv ?: return List(bitmaps.size) { null }
            val vis = visionSession ?: return List(bitmaps.size) { null }
            val mod = modelSession ?: return List(bitmaps.size) { null }
            val tok = tokenizer ?: return List(bitmaps.size) { null }

            val b = bitmaps.size
            val singlePatchSize = NUM_PATCHES * PATCH_SIZE * PATCH_SIZE * 3
            val batchPatches = if (b <= MAX_BATCH_IMAGES) {
                reusableBatchPatches
            } else {
                FloatArray(b * singlePatchSize)
            }
            val batchPos = if (b <= MAX_BATCH_IMAGES) {
                reusableBatchPos
            } else {
                LongArray(b * NUM_PATCHES * 2).also { arr ->
                    for (i in 0 until b) {
                        System.arraycopy(reusablePosIds, 0, arr, i * NUM_PATCHES * 2, NUM_PATCHES * 2)
                    }
                }
            }
            for (i in 0 until b) {
                fillPatchFloats(bitmaps[i], batchPatches, i * singlePatchSize)
            }

            val tensors = mutableListOf<OnnxTensor>()
            return try {
                val pvTensor = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(batchPatches, 0, b * singlePatchSize),
                    longArrayOf(b.toLong(), NUM_PATCHES.toLong(), 768L)
                ).also { tensors.add(it) }
                val posTensor = OnnxTensor.createTensor(
                    env,
                    LongBuffer.wrap(batchPos, 0, b * NUM_PATCHES * 2),
                    longArrayOf(b.toLong(), NUM_PATCHES.toLong(), 2L)
                ).also { tensors.add(it) }

                val imgFeatures: FloatArray
                vis.run(mapOf("pixel_values" to pvTensor, "pixel_position_ids" to posTensor)).use { visOut ->
                    val featTensor = visOut[0] as? OnnxTensor ?: return List(b) { null }
                    val fb = featTensor.floatBuffer
                    imgFeatures = FloatArray(fb.remaining())
                    fb.get(imgFeatures)
                }

                val tokensPerImage = (imgFeatures.size / (b * VISION_FEAT_DIM)).coerceAtLeast(1)
                val singleIds = cachedImagePromptIds?.takeIf { it.size == tokensPerImage + 3 }
                    ?: tok.encodeImagePrompt(tokensPerImage).also { cachedImagePromptIds = it }
                val seqLen = singleIds.size
                val batchIds = LongArray(b * seqLen)
                for (i in 0 until b) {
                    System.arraycopy(singleIds, 0, batchIds, i * seqLen, seqLen)
                }
                val batchMask = LongArray(b * seqLen) { 1L }

                val idTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(batchIds), longArrayOf(b.toLong(), seqLen.toLong())).also { tensors.add(it) }
                val maskTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(batchMask), longArrayOf(b.toLong(), seqLen.toLong())).also { tensors.add(it) }
                val imgTensor = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(imgFeatures),
                    longArrayOf((b * tokensPerImage).toLong(), VISION_FEAT_DIM.toLong())
                ).also { tensors.add(it) }
                val emptyVid = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(FloatArray(0)),
                    longArrayOf(0L, VISION_FEAT_DIM.toLong())
                ).also { tensors.add(it) }
                val emptyAud = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(FloatArray(0)),
                    longArrayOf(0L, VISION_FEAT_DIM.toLong())
                ).also { tensors.add(it) }

                mod.run(
                    mapOf(
                        "input_ids" to idTensor,
                        "attention_mask" to maskTensor,
                        "image_features" to imgTensor,
                        "video_features" to emptyVid,
                        "audio_features" to emptyAud
                    )
                ).use { res ->
                    val outIdx = mod.outputNames.indexOfFirst { it.contains("sentence", ignoreCase = true) }
                        .let { if (it >= 0) it else (res.size() - 1).coerceAtLeast(0) }
                    val outTensor = res[outIdx] as? OnnxTensor ?: return List(b) { null }
                    val fb = outTensor.floatBuffer
                    val all = FloatArray(fb.remaining())
                    fb.get(all)
                    val stride = all.size / b
                    if (stride < MRL_DIM) return List(b) { null }
                    List(b) { i ->
                        val off = i * stride
                        val mrl = FloatArray(MRL_DIM) { j -> all[off + j] }
                        var normSq = 0f
                        for (v in mrl) normSq += v * v
                        val norm = sqrt(normSq)
                        if (norm > 1e-6f) {
                            for (j in mrl.indices) mrl[j] /= norm
                        }
                        mrl
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Batched encode failed (b=$b), falling back to single: ${e.message}")
                bitmaps.map { encodeImage(it) }
            } finally {
                tensors.forEach { runCatching { it.close() } }
            }
        }
    }

    fun encodeImage(bitmap: Bitmap): FloatArray? {
        synchronized(lock) {
            if (!ensureLoaded()) return null
            val env = ortEnv ?: return null
            val vis = visionSession ?: return null
            val mod = modelSession ?: return null
            val tok = tokenizer ?: return null

            fillPatchFloats(bitmap, reusablePatchFloats, 0)
            val patchFloats = reusablePatchFloats
            val posIds = reusablePosIds

            return try {
                val pvTensor = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(patchFloats),
                    longArrayOf(1L, NUM_PATCHES.toLong(), 768L)
                )
                val posTensor = OnnxTensor.createTensor(
                    env,
                    LongBuffer.wrap(posIds),
                    longArrayOf(1L, NUM_PATCHES.toLong(), 2L)
                )
                val imgFeatures: FloatArray
                pvTensor.use {
                    posTensor.use {
                        vis.run(mapOf("pixel_values" to pvTensor, "pixel_position_ids" to posTensor)).use { visOut ->
                            val featTensor = visOut[0] as? OnnxTensor ?: return null
                            val fb = featTensor.floatBuffer
                            imgFeatures = FloatArray(fb.remaining())
                            fb.get(imgFeatures)
                        }
                    }
                }

                val nTokens = (imgFeatures.size / VISION_FEAT_DIM).coerceAtLeast(1)
                val ids = cachedImagePromptIds?.takeIf { it.size == nTokens + 3 }
                    ?: tok.encodeImagePrompt(nTokens).also { cachedImagePromptIds = it }
                runTextModelLocked(env, mod, ids, imgFeatures, nTokens)
            } catch (e: Throwable) {
                Log.e(TAG, "EmbeddingGemma-2 image encode failed", e)
                null
            }
        }
    }

    fun encodeText(query: String): FloatArray? {
        synchronized(lock) {
            if (!ensureLoaded(needBpeTokenizer = true)) return null
            val env = ortEnv ?: return null
            val mod = modelSession ?: return null
            val tok = tokenizer ?: return null
            return try {
                val ids = tok.encodeQuery(query)
                runTextModelLocked(env, mod, ids, FloatArray(0), 0)
            } catch (e: Throwable) {
                Log.e(TAG, "EmbeddingGemma-2 text encode failed", e)
                null
            }
        }
    }

    /**
     * Indexes a video into the unified 256-d MRL space by sampling up to 5 keyframes
     * plus up to 8 seconds of its audio track (when an audio stream is present).
     */
    fun encodeVideo(context: Context, uriString: String, filePath: String): FloatArray? {
        val frames = mutableListOf<Bitmap>()
        val retriever = MediaMetadataRetriever()
        try {
            val file = File(filePath)
            if (file.exists() && file.canRead()) {
                retriever.setDataSource(filePath)
            } else {
                retriever.setDataSource(context, Uri.parse(uriString))
            }
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            // Balanced temporal sampling: 1..6 evenly spaced frames keeps video indexing fast & battery-friendly
            val numFrames = when {
                durMs <= 3_000L -> 1
                durMs <= 15_000L -> 2
                durMs <= 60_000L -> 4
                else -> 6
            }
            for (i in 1..numFrames) {
                val frac = i.toDouble() / (numFrames + 1).toDouble()
                val timeUs = (durMs.coerceAtLeast(1000L) * frac).toLong() * 1000L
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        IMAGE_SIZE,
                        IMAGE_SIZE
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (bmp != null) frames.add(bmp)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Video keyframe extraction failed for $filePath: ${e.message}")
        } finally {
            runCatching { retriever.release() }
        }

        val frameEmbeddings = try {
            if (frames.isNotEmpty()) {
                frames.chunked(4).flatMap { chunk -> encodeImagesBatch(chunk).filterNotNull() }
            } else {
                emptyList()
            }
        } finally {
            frames.forEach { if (!it.isRecycled) it.recycle() }
        }

        if (frameEmbeddings.isEmpty()) return null

        val visualAvg = FloatArray(MRL_DIM)
        for (vec in frameEmbeddings) {
            for (j in 0 until MRL_DIM) visualAvg[j] += vec[j]
        }
        l2NormalizeInPlace(visualAvg)

        val audioVec = encodeVideoAudioTrack(context, uriString, filePath) ?: return visualAvg
        val blended = FloatArray(MRL_DIM) { j -> 0.75f * visualAvg[j] + 0.25f * audioVec[j] }
        l2NormalizeInPlace(blended)
        return blended
    }

    private fun encodeVideoAudioTrack(context: Context, uriString: String, filePath: String): FloatArray? {
        val pcm = extractAudioPcm16k(context, uriString, filePath, maxSeconds = 6) ?: return null
        if (pcm.size < 1600) return null
        val mel = computeLogMel128(pcm)
        val numFrames = mel.size / 128
        if (numFrames < 4) return null

        synchronized(lock) {
            if (!ensureLoaded()) return null
            val env = ortEnv ?: return null
            if (audioSession == null && File(modelDir, AUDIO_MODEL_NAME).exists()) {
                audioSession = runCatching {
                    buildSessionOptions().use { opts ->
                        env.createSession(File(modelDir, AUDIO_MODEL_NAME).absolutePath, opts)
                    }
                }.getOrNull()
            }
            val aud = audioSession ?: return null
            val mod = modelSession ?: return null
            val tok = tokenizer ?: return null
            val tensors = mutableListOf<OnnxTensor>()
            return try {
                val melTensor = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(mel),
                    longArrayOf(1L, numFrames.toLong(), 128L)
                ).also { tensors.add(it) }
                val maskArr = Array(1) { BooleanArray(numFrames) { true } }
                val maskTensor = OnnxTensor.createTensor(
                    env,
                    maskArr
                ).also { tensors.add(it) }

                val audioFeats: FloatArray
                aud.run(mapOf("input_features" to melTensor, "input_features_mask" to maskTensor)).use { out ->
                    val ft = out[0] as? OnnxTensor ?: return null
                    val fb = ft.floatBuffer
                    audioFeats = FloatArray(fb.remaining())
                    fb.get(audioFeats)
                }
                val nAudTokens = (audioFeats.size / VISION_FEAT_DIM).coerceAtLeast(1)
                val ids = tok.encodeAudioPrompt(nAudTokens)
                runTextModelLocked(env, mod, ids, FloatArray(0), 0, audioFeats, nAudTokens)
            } catch (e: Throwable) {
                Log.w(TAG, "EmbeddingGemma-2 audio encode failed: ${e.message}")
                null
            } finally {
                tensors.forEach { runCatching { it.close() } }
            }
        }
    }

    private fun extractAudioPcm16k(context: Context, uriString: String, filePath: String, maxSeconds: Int): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            val file = File(filePath)
            if (file.exists() && file.canRead()) {
                extractor.setDataSource(filePath)
            } else {
                extractor.setDataSource(context, Uri.parse(uriString), null)
            }
            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    format = f
                    break
                }
            }
            if (audioTrack < 0 || format == null) return null
            extractor.selectTrack(audioTrack)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
            val c = MediaCodec.createDecoderByType(mime).also { codec = it }
            c.configure(format, null, null, 0)
            c.start()

            val targetSamples = 16000 * maxSeconds
            val outSamples = FloatArray(targetSamples)
            var outCount = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var accumRatio = 0.0
            val step = sampleRate.toDouble() / 16000.0

            while (outCount < targetSamples) {
                if (!inputDone) {
                    val inIdx = c.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val buf = c.getInputBuffer(inIdx) ?: continue
                        val sampleSize = extractor.readSampleData(buf, 0)
                        if (sampleSize < 0 || extractor.sampleTime > maxSeconds * 1_000_000L) {
                            c.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            c.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = c.dequeueOutputBuffer(info, 5000)
                if (outIdx >= 0) {
                    val outBuf = c.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.order(ByteOrder.LITTLE_ENDIAN)
                        val shortBuf = outBuf.asShortBuffer()
                        val totalFrames = shortBuf.remaining() / channels.coerceAtLeast(1)
                        while (accumRatio < totalFrames && outCount < targetSamples) {
                            val srcFrame = accumRatio.toInt()
                            var mono = 0f
                            for (ch in 0 until channels.coerceAtLeast(1)) {
                                mono += shortBuf.get(srcFrame * channels + ch) / 32768f
                            }
                            outSamples[outCount++] = mono / channels.coerceAtLeast(1)
                            accumRatio += step
                        }
                        accumRatio -= totalFrames
                    }
                    c.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    break
                }
            }
            if (outCount == 0) null else outSamples.copyOf(outCount)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun computeLogMel128(pcm: FloatArray): FloatArray {
        val fftSize = 512
        val winSize = 320
        val hop = 160
        val nBins = fftSize / 2 + 1
        val nMels = 128
        val numFrames = ((pcm.size - winSize) / hop + 1).coerceAtLeast(1)
        val hann = cachedHannWindow
        val melBank = cachedHtkMelBank
        val out = FloatArray(numFrames * nMels)
        val re = FloatArray(fftSize)
        val im = FloatArray(fftSize)

        for (f in 0 until numFrames) {
            val start = f * hop
            re.fill(0f)
            im.fill(0f)
            for (i in 0 until winSize) {
                val idx = start + i
                re[i] = if (idx < pcm.size) pcm[idx] * hann[i] else 0f
            }
            fftRadix2(re, im)
            val frameOffset = f * nMels
            for (m in 0 until nMels) {
                var energy = 0f
                val bankRow = m * nBins
                for (k in 0 until nBins) {
                    val w = melBank[bankRow + k]
                    if (w > 0f) {
                        val mag = re[k] * re[k] + im[k] * im[k]
                        energy += mag * w
                    }
                }
                out[frameOffset + m] = ln(energy.coerceAtLeast(0.001f))
            }
        }
        return out
    }

    private fun buildHtkMelFilterbank(sr: Float, nFft: Int, nMels: Int): FloatArray {
        val nBins = nFft / 2 + 1
        fun hzToMel(hz: Float) = 2595f * log10(1f + hz / 700f)
        fun melToHz(mel: Float) = 700f * (10f.pow(mel / 2595f) - 1f)
        val lowMel = hzToMel(0f)
        val highMel = hzToMel(sr / 2f)
        val bins = FloatArray(nMels + 2) { i ->
            val hz = melToHz(lowMel + (highMel - lowMel) * i / (nMels + 1))
            ((nFft + 1) * hz / sr)
        }
        val bank = FloatArray(nMels * nBins)
        for (m in 0 until nMels) {
            val left = bins[m]
            val center = bins[m + 1]
            val right = bins[m + 2]
            for (k in 0 until nBins) {
                val kf = k.toFloat()
                val w = when {
                    kf in left..center && center > left -> (kf - left) / (center - left)
                    kf in center..right && right > center -> (right - kf) / (right - center)
                    else -> 0f
                }
                bank[m * nBins + k] = w
            }
        }
        return bank
    }

    private fun fftRadix2(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenRe = cos(ang).toFloat()
            val wlenIm = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var wRe = 1f
                var wIm = 0f
                for (k in 0 until len / 2) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + len / 2] * wRe - im[i + k + len / 2] * wIm
                    val vIm = re[i + k + len / 2] * wIm + im[i + k + len / 2] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + len / 2] = uRe - vRe
                    im[i + k + len / 2] = uIm - vIm
                    val nextRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }

    private fun l2NormalizeInPlace(vec: FloatArray) {
        var normSq = 0f
        for (v in vec) normSq += v * v
        val norm = sqrt(normSq)
        if (norm > 1e-6f) {
            for (i in vec.indices) vec[i] /= norm
        }
    }

    private fun runTextModelLocked(
        env: OrtEnvironment,
        mod: OrtSession,
        ids: LongArray,
        imageFeatures: FloatArray,
        numImageTokens: Int,
        audioFeatures: FloatArray = FloatArray(0),
        numAudioTokens: Int = 0
    ): FloatArray? {
        val seqLen = ids.size.toLong()
        val mask = LongArray(ids.size) { 1L }
        val tensors = mutableListOf<OnnxTensor>()
        return try {
            val idTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1L, seqLen)).also { tensors.add(it) }
            val maskTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(mask), longArrayOf(1L, seqLen)).also { tensors.add(it) }
            val imgTensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(imageFeatures),
                longArrayOf(numImageTokens.toLong(), VISION_FEAT_DIM.toLong())
            ).also { tensors.add(it) }
            val emptyVid = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(FloatArray(0)),
                longArrayOf(0L, VISION_FEAT_DIM.toLong())
            ).also { tensors.add(it) }
            val audTensor = OnnxTensor.createTensor(
                env,
                FloatBuffer.wrap(audioFeatures),
                longArrayOf(numAudioTokens.toLong(), VISION_FEAT_DIM.toLong())
            ).also { tensors.add(it) }

            val inputs = mapOf(
                "input_ids" to idTensor,
                "attention_mask" to maskTensor,
                "image_features" to imgTensor,
                "video_features" to emptyVid,
                "audio_features" to audTensor
            )
            mod.run(inputs).use { res ->
                val outIdx = mod.outputNames.indexOfFirst { it.contains("sentence", ignoreCase = true) }
                    .let { if (it >= 0) it else (res.size() - 1).coerceAtLeast(0) }
                val outTensor = res[outIdx] as? OnnxTensor ?: return null
                val fb = outTensor.floatBuffer
                val full = FloatArray(fb.remaining())
                fb.get(full)
                if (full.size < MRL_DIM) return null
                // Matryoshka Representation Learning (MRL) 256-d truncation + L2 normalization
                val mrl = full.copyOf(MRL_DIM)
                var normSq = 0f
                for (v in mrl) normSq += v * v
                val norm = sqrt(normSq)
                if (norm > 1e-6f) {
                    for (i in mrl.indices) mrl[i] /= norm
                }
                mrl
            }
        } finally {
            tensors.forEach { runCatching { it.close() } }
        }
    }

    fun dotProduct(a: FloatArray, b: FloatArray): Float {
        val len = minOf(a.size, b.size)
        var sum = 0f
        for (i in 0 until len) sum += a[i] * b[i]
        return sum
    }
}

/**
 * Lightweight BPE tokenizer for Gemma-2 / Gemma-4 `tokenizer.json` supporting SentencePiece `▁`
 * space markers and special image tokens (`<bos>`, `<|image>`, `<|image|>`, `<image|>`).
 */
internal class GemmaBpeTokenizer private constructor(
    private val vocab: Map<String, Int>,
    private val addedTokens: Map<String, Int>,
    private val bpeRanks: Map<Pair<String, String>, Int>
) {
    private val bosId: Int = addedTokens["<bos>"] ?: vocab["<bos>"] ?: 2
    private val boiId: Int = addedTokens["<|image>"] ?: vocab["<|image>"] ?: 258879
    private val imgTokenId: Int = addedTokens["<|image|>"] ?: vocab["<|image|>"] ?: 258880
    private val eoiId: Int = addedTokens["<image|>"] ?: vocab["<image|>"] ?: 258881
    private val boaId: Int = addedTokens["<|audio>"] ?: vocab["<|audio>"] ?: 258882
    private val audTokenId: Int = addedTokens["<|audio|>"] ?: vocab["<|audio|>"] ?: 258883
    private val eoaId: Int = addedTokens["<audio|>"] ?: vocab["<audio|>"] ?: 258884
    private val unkId: Int = addedTokens["<unk>"] ?: vocab["<unk>"] ?: 3

    companion object {
        fun fromFile(file: File, loadBpe: Boolean): GemmaBpeTokenizer {
            val vocabMap = if (loadBpe) HashMap<String, Int>(262144) else emptyMap()
            val addedMap = HashMap<String, Int>(32)
            val ranks = if (loadBpe) HashMap<Pair<String, String>, Int>(300000) else emptyMap()

            JsonReader(file.bufferedReader()).use { reader ->
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "added_tokens" -> {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                reader.beginObject()
                                var content: String? = null
                                var id: Int? = null
                                while (reader.hasNext()) {
                                    when (reader.nextName()) {
                                        "content" -> content = reader.nextString()
                                        "id" -> id = reader.nextInt()
                                        else -> reader.skipValue()
                                    }
                                }
                                reader.endObject()
                                if (content != null && id != null) {
                                    addedMap[content] = id
                                }
                            }
                            reader.endArray()
                        }
                        "model" -> {
                            if (!loadBpe) {
                                reader.skipValue()
                            } else {
                                reader.beginObject()
                                while (reader.hasNext()) {
                                    when (reader.nextName()) {
                                        "vocab" -> {
                                            val mutVocab = vocabMap as HashMap<String, Int>
                                            reader.beginObject()
                                            while (reader.hasNext()) {
                                                val k = reader.nextName()
                                                val v = reader.nextInt()
                                                mutVocab[k] = v
                                            }
                                            reader.endObject()
                                        }
                                        "merges" -> {
                                            val mutRanks = ranks as HashMap<Pair<String, String>, Int>
                                            reader.beginArray()
                                            var idx = 0
                                            while (reader.hasNext()) {
                                                if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                                                    reader.beginArray()
                                                    val a = if (reader.hasNext()) reader.nextString() else null
                                                    val b = if (reader.hasNext()) reader.nextString() else null
                                                    while (reader.hasNext()) reader.skipValue()
                                                    reader.endArray()
                                                    if (a != null && b != null) mutRanks[a to b] = idx
                                                } else {
                                                    val s = reader.nextString()
                                                    val sp = s.indexOf(' ')
                                                    if (sp > 0) mutRanks[s.substring(0, sp) to s.substring(sp + 1)] = idx
                                                }
                                                idx++
                                            }
                                            reader.endArray()
                                        }
                                        else -> reader.skipValue()
                                    }
                                }
                                reader.endObject()
                            }
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
            }
            return GemmaBpeTokenizer(vocabMap, addedMap, ranks)
        }
    }

    fun encodeImagePrompt(numImageTokens: Int): LongArray {
        val ids = LongArray(numImageTokens + 3)
        ids[0] = bosId.toLong()
        ids[1] = boiId.toLong()
        for (i in 0 until numImageTokens) {
            ids[2 + i] = imgTokenId.toLong()
        }
        ids[numImageTokens + 2] = eoiId.toLong()
        return ids
    }

    fun encodeAudioPrompt(numAudioTokens: Int): LongArray {
        val ids = LongArray(numAudioTokens + 3)
        ids[0] = bosId.toLong()
        ids[1] = boaId.toLong()
        for (i in 0 until numAudioTokens) {
            ids[2 + i] = audTokenId.toLong()
        }
        ids[numAudioTokens + 2] = eoaId.toLong()
        return ids
    }

    fun encodeQuery(query: String): LongArray {
        val prompt = "task: search result | query: ${query.trim()}"
        val normalized = prompt.replace(' ', '\u2581')
        val out = ArrayList<Long>(64)
        out.add(bosId.toLong())

        // Split on whitespace/metacharacter boundaries while preserving ▁ prefixes
        val chunks = Regex("\u2581?[^\u2581]+").findAll(normalized).map { it.value }
        for (chunk in chunks) {
            for (piece in bpe(chunk)) {
                val directId = vocab[piece] ?: addedTokens[piece]
                if (directId != null) {
                    out.add(directId.toLong())
                } else {
                    // SentencePiece UTF-8 byte fallback (<0xXX>) so multilingual & emoji queries never collapse to <unk>
                    val bytes = piece.toByteArray(Charsets.UTF_8)
                    var emittedByte = false
                    for (b in bytes) {
                        val hex = "<0x%02X>".format(b.toInt() and 0xFF)
                        val byteId = vocab[hex]
                        if (byteId != null) {
                            out.add(byteId.toLong())
                            emittedByte = true
                        }
                    }
                    if (!emittedByte) {
                        out.add(unkId.toLong())
                    }
                }
            }
        }
        return out.toLongArray()
    }

    private fun bpe(token: String): List<String> {
        if (token.length <= 1) return listOf(token)
        var word = token.map { it.toString() }
        while (word.size > 1) {
            var bestRank = Int.MAX_VALUE
            var bestPair: Pair<String, String>? = null
            for (i in 0 until word.size - 1) {
                val pair = word[i] to word[i + 1]
                val rank = bpeRanks[pair] ?: Int.MAX_VALUE
                if (rank < bestRank) {
                    bestRank = rank
                    bestPair = pair
                }
            }
            val target = bestPair ?: break
            val next = ArrayList<String>(word.size)
            var i = 0
            while (i < word.size) {
                if (i < word.size - 1 && word[i] == target.first && word[i + 1] == target.second) {
                    next.add(target.first + target.second)
                    i += 2
                } else {
                    next.add(word[i])
                    i++
                }
            }
            word = next
        }
        return word
    }
}
