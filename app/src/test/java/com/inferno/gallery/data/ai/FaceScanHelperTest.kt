package com.inferno.gallery.data.ai

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException

class FaceScanHelperTest {

    @Test
    fun shouldRunTileScan_triggersOnlyForGroupOrSmallFaces() {
        // 0 faces (scenery/receipt): never waste CPU on tiles
        assertFalse(FaceScanHelper.shouldRunTileScan(2048, 1536, emptyList()))

        // 1 large closeup/selfie face (400px on 2048px image = 19.5%): no tiles needed
        val selfie = listOf(FaceBox2D(800f, 400f, 1200f, 900f))
        assertFalse(FaceScanHelper.shouldRunTileScan(2048, 1536, selfie))

        // 2+ faces detected: group photo -> run tiles so smaller/back-row faces aren't missed
        val twoFaces = listOf(
            FaceBox2D(300f, 400f, 500f, 650f),
            FaceBox2D(900f, 420f, 1080f, 640f)
        )
        assertTrue(FaceScanHelper.shouldRunTileScan(2048, 1536, twoFaces))

        // 1 small distant face (120px wide on 2048px wide shot = 5.8%): likely wider group/scene
        val distantFace = listOf(FaceBox2D(500f, 500f, 620f, 650f))
        assertTrue(FaceScanHelper.shouldRunTileScan(2048, 1536, distantFace))

        // 1 medium half-body face (320px tall on 2048px wide shot = 15.6%): check background companions
        val mediumPortrait = listOf(FaceBox2D(700f, 300f, 960f, 620f))
        assertTrue(FaceScanHelper.shouldRunTileScan(2048, 1536, mediumPortrait))
    }

    @Test
    fun computeScanTiles_enclosesCenterAndCornerFacesWithoutSplitting() {
        val tiles = FaceScanHelper.computeScanTiles(2048, 1536)
        assertTrue("Expected overlapping tiles for high-res frame", tiles.size in 4..6)

        val sampleFaces = listOf(
            FaceBox2D(960f, 700f, 1080f, 840f),   // Dead center straddling X=1024, Y=768
            FaceBox2D(80f, 120f, 180f, 240f),     // Top-left corner
            FaceBox2D(1820f, 1280f, 1940f, 1420f) // Bottom-right corner
        )

        for (face in sampleFaces) {
            val enclosed = tiles.any { tile ->
                face.left >= tile.left && face.top >= tile.top &&
                    face.right <= tile.right && face.bottom <= tile.bottom
            }
            assertTrue("Face $face must sit completely uncut inside at least one scan tile", enclosed)
        }
    }

    @Test
    fun deduplicateBoxes_mergesDuplicateTileHitsWhileKeepingAdjacentCrowdFaces() {
        // Same face found in full-frame (rankScore=30) and sharper tile pass (rankScore=52),
        // plus a neighbor standing shoulder-to-shoulder right next to them.
        val candidates = listOf(
            RankedFaceBox(index = 0, box = FaceBox2D(400f, 300f, 500f, 420f), score = 30f),
            RankedFaceBox(index = 1, box = FaceBox2D(406f, 304f, 496f, 416f), score = 52f),
            RankedFaceBox(index = 2, box = FaceBox2D(515f, 305f, 610f, 422f), score = 48f)
        )

        val kept = FaceScanHelper.deduplicateRankedBoxes(candidates)
        assertEquals(listOf(1, 2), kept.map { it.index })
    }

    @Test
    fun isCropLightingUsable_rejectsDarkBlownOutAndFlatCropsWhileKeepingRealFaces() {
        // Pitch-black shadow blob
        val pitchBlack = FloatArray(200) { i -> if (i % 10 == 0) 18f else 4f }
        assertFalse(FaceScanHelper.isCropLightingUsable(pitchBlack))

        // Blown-out white glare
        val blownOutWhite = FloatArray(200) { i -> if (i % 10 == 0) 238f else 253f }
        assertFalse(FaceScanHelper.isCropLightingUsable(blownOutWhite))

        // Featureless flat gray wall
        val flatWall = FloatArray(200) { i -> 120f + (i % 5).toFloat() }
        assertFalse(FaceScanHelper.isCropLightingUsable(flatWall))

        // Dim indoor real face (still has eyes/skin contrast)
        val dimRealFace = FloatArray(200) { i ->
            when (i % 4) {
                0 -> 28f
                1 -> 48f
                2 -> 64f
                else -> 76f
            }
        }
        assertTrue(FaceScanHelper.isCropLightingUsable(dimRealFace))

        // Bright sunlit real face (bright highlights + shaded eyes/mouth)
        val brightRealFace = FloatArray(200) { i ->
            when (i % 4) {
                0 -> 150f
                1 -> 205f
                2 -> 230f
                else -> 244f
            }
        }
        assertTrue(FaceScanHelper.isCropLightingUsable(brightRealFace))
    }

    @Test
    fun areLandmarksGeometricallyValid_rejectsBackOfHeadAndCollapsedLandmarks() {
        // Real upright face inside [100, 100, 220, 240] (120x140)
        assertTrue(
            FaceScanHelper.areLandmarksGeometricallyValid(
                left = 100f, top = 100f, right = 220f, bottom = 240f,
                leftEye = FacePoint(138f, 152f),
                rightEye = FacePoint(182f, 152f),
                nose = FacePoint(160f, 178f),
                mouthLeft = FacePoint(142f, 206f),
                mouthRight = FacePoint(178f, 206f),
                yawDeg = 5f,
                rollDeg = 0f
            )
        )

        // Back-of-head / collapsed texture blob where all 5 landmarks cluster in 12px
        assertFalse(
            FaceScanHelper.areLandmarksGeometricallyValid(
                left = 100f, top = 100f, right = 220f, bottom = 240f,
                leftEye = FacePoint(155f, 165f),
                rightEye = FacePoint(162f, 165f),
                nose = FacePoint(159f, 170f),
                mouthLeft = FacePoint(156f, 174f),
                mouthRight = FacePoint(161f, 174f),
                yawDeg = 5f,
                rollDeg = 0f
            )
        )

        // Out-of-box scattered pareidolia landmarks
        assertFalse(
            FaceScanHelper.areLandmarksGeometricallyValid(
                left = 100f, top = 100f, right = 220f, bottom = 240f,
                leftEye = FacePoint(40f, 150f),
                rightEye = FacePoint(280f, 150f),
                nose = FacePoint(160f, 178f),
                mouthLeft = FacePoint(142f, 280f),
                mouthRight = FacePoint(178f, 280f),
                yawDeg = 0f,
                rollDeg = 0f
            )
        )

        // Candid pitched/smiling face near edge with slightly tight bbox padding passes
        assertTrue(
            FaceScanHelper.areLandmarksGeometricallyValid(
                left = 100f, top = 100f, right = 220f, bottom = 240f,
                leftEye = FacePoint(138f, 130f),
                rightEye = FacePoint(180f, 132f),
                nose = FacePoint(162f, 180f),
                mouthLeft = FacePoint(140f, 246f),
                mouthRight = FacePoint(182f, 246f),
                yawDeg = 12f,
                rollDeg = 4f
            )
        )
    }

    @Test
    fun computeVideoSampleTimestampsUs_respectsSparseBudgetAndSkipsLongVideos() {
        assertEquals(listOf(0L), FaceScanHelper.computeVideoSampleTimestampsUs(0L))
        assertEquals(2, FaceScanHelper.computeVideoSampleTimestampsUs(3_000L).size)
        assertEquals(3, FaceScanHelper.computeVideoSampleTimestampsUs(20_000L).size)
        assertEquals(4, FaceScanHelper.computeVideoSampleTimestampsUs(90_000L).size)
        assertEquals(5, FaceScanHelper.computeVideoSampleTimestampsUs(10 * 60_000L).size)
        assertTrue(
            FaceScanHelper.computeVideoSampleTimestampsUs(FaceScanHelper.MAX_VIDEO_DURATION_MS + 1L)
                .isEmpty()
        )
    }

    @Test
    fun selectDistinctVideoFaceIndices_keepsHighestQualityPerIdentityAndCapsCount() {
        val personALow = floatArrayOf(1f, 0f, 0f, 0f)
        val personAHigh = floatArrayOf(0.99f, 0.1f, 0f, 0f)
        val personB = floatArrayOf(0f, 1f, 0f, 0f)
        val personC = floatArrayOf(0f, 0f, 1f, 0f)

        val kept = FaceScanHelper.selectDistinctVideoFaceIndices(
            samples = listOf(
                VideoFaceSample(personALow, qualityScore = 0.42f),
                VideoFaceSample(personB, qualityScore = 0.70f),
                VideoFaceSample(personAHigh, qualityScore = 0.89f),
                VideoFaceSample(personC, qualityScore = 0.65f)
            )
        )

        // Ordered by qualityScore: personAHigh (idx 2), personB (idx 1), personC (idx 3); personALow (idx 0) dropped
        assertEquals(listOf(2, 1, 3), kept)

        val capped = FaceScanHelper.selectDistinctVideoFaceIndices(
            samples = listOf(
                VideoFaceSample(personALow, qualityScore = 0.42f),
                VideoFaceSample(personB, qualityScore = 0.70f),
                VideoFaceSample(personAHigh, qualityScore = 0.89f),
                VideoFaceSample(personC, qualityScore = 0.65f)
            ),
            maxFacesPerVideo = 2
        )
        assertEquals(listOf(2, 1), capped)
    }

    @Test
    fun isTransientScanFailure_protectsCancelledAndTransientErrorsFromZeroFaceLockout() {
        assertTrue(FaceScanHelper.isTransientScanFailure(CancellationException("cancelled")))
        assertTrue(FaceScanHelper.isTransientScanFailure(SecurityException("permission revoked")))
        assertTrue(FaceScanHelper.isTransientScanFailure(IOException("transient io")))
        assertTrue(FaceScanHelper.isTransientScanFailure(OutOfMemoryError("oom")))

        assertFalse(
            "Missing files must be treated as non-transient so scans do not retry indefinitely",
            FaceScanHelper.isTransientScanFailure(FileNotFoundException("deleted"))
        )
        assertFalse(
            FaceScanHelper.isTransientScanFailure(IllegalArgumentException("bad image"))
        )
    }
}
