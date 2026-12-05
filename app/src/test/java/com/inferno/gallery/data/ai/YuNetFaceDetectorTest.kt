package com.inferno.gallery.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

class YuNetFaceDetectorTest {

    @Test
    fun padToMultipleOf32_roundsUpExactAndNonMultiples() {
        assertEquals(32, YuNetDecoder.padToMultipleOf32(1))
        assertEquals(32, YuNetDecoder.padToMultipleOf32(32))
        assertEquals(64, YuNetDecoder.padToMultipleOf32(33))
        assertEquals(480, YuNetDecoder.padToMultipleOf32(480))
        assertEquals(512, YuNetDecoder.padToMultipleOf32(500))
        assertEquals(640, YuNetDecoder.padToMultipleOf32(640))
    }

    @Test
    fun estimateHeadPose_frontalCanonicalFace_isNearZero() {
        val pts = FaceNormalizer.CANONICAL_POINTS
        val pose = YuNetDecoder.estimateHeadPose(
            leftEye = pts[0],
            rightEye = pts[1],
            nose = pts[2],
            mouthLeft = pts[3],
            mouthRight = pts[4]
        )
        assertTrue("Frontal yaw should be near 0, got ${pose.yawDeg}", abs(pose.yawDeg) < 2f)
        assertTrue("Frontal pitch should be near 0, got ${pose.pitchDeg}", abs(pose.pitchDeg) < 2f)
        assertTrue("Frontal roll should be near 0, got ${pose.rollDeg}", abs(pose.rollDeg) < 1f)
    }

    @Test
    fun estimateHeadPose_threeQuarterProfile_triggersProfileRange() {
        // Shift nose horizontally toward the right eye by ~30% of inter-eye distance
        val pts = FaceNormalizer.CANONICAL_POINTS
        val shiftedNose = FacePoint(pts[2].x + 12f, pts[2].y)
        val pose = YuNetDecoder.estimateHeadPose(
            leftEye = pts[0],
            rightEye = pts[1],
            nose = shiftedNose,
            mouthLeft = pts[3],
            mouthRight = pts[4]
        )
        assertTrue("3/4 profile yaw should exceed 20 deg, got ${pose.yawDeg}", pose.yawDeg > 20f)
        assertTrue("3/4 profile yaw should stay under 60 deg, got ${pose.yawDeg}", pose.yawDeg < 60f)
    }

    @Test
    fun estimateHeadPose_rolledFrontalFace_recoversExactRollWithoutFalseYaw() {
        val angleDeg = 22.0
        val rad = Math.toRadians(angleDeg)
        val cx = 200f
        val cy = 200f
        fun rotate(p: FacePoint): FacePoint {
            val dx = p.x - 56f
            val dy = p.y - 72f
            return FacePoint(
                x = cx + (dx * cos(rad) - dy * sin(rad)).toFloat(),
                y = cy + (dx * sin(rad) + dy * cos(rad)).toFloat()
            )
        }
        val pts = FaceNormalizer.CANONICAL_POINTS.map(::rotate)
        val pose = YuNetDecoder.estimateHeadPose(pts[0], pts[1], pts[2], pts[3], pts[4])

        assertEquals(angleDeg.toFloat(), pose.rollDeg, 0.75f)
        assertTrue("De-rolled frontal yaw should remain near 0, got ${pose.yawDeg}", abs(pose.yawDeg) < 2.5f)
        assertTrue("De-rolled frontal pitch should remain near 0, got ${pose.pitchDeg}", abs(pose.pitchDeg) < 2.5f)
    }

    @Test
    fun decodeOutputs_decodesMultiStrideDetectionsAndSuppressesOverlapWithNms() {
        val padW = 64
        val padH = 64
        // Strides: 8 -> 8x8=64 cells, 16 -> 4x4=16 cells, 32 -> 2x2=4 cells
        val cls8 = FloatArray(64)
        val obj8 = FloatArray(64)
        val bbox8 = FloatArray(64 * 4)
        val kps8 = FloatArray(64 * 10)

        val cls16 = FloatArray(16)
        val obj16 = FloatArray(16)
        val bbox16 = FloatArray(16 * 4)
        val kps16 = FloatArray(16 * 10)

        val cls32 = FloatArray(4)
        val obj32 = FloatArray(4)
        val bbox32 = FloatArray(4 * 4)
        val kps32 = FloatArray(4 * 10)

        // Strong face at stride 16, grid cell (r=2, c=2) -> center (32, 32), size 24x28 -> box [20, 18, 44, 46]
        val idx16 = 2 * 4 + 2
        cls16[idx16] = 0.90f
        obj16[idx16] = 0.90f // score = sqrt(0.81) = 0.90
        bbox16[idx16 * 4 + 0] = 0f // cx = (2 + 0) * 16 = 32
        bbox16[idx16 * 4 + 1] = 0f // cy = (2 + 0) * 16 = 32
        bbox16[idx16 * 4 + 2] = ln(24f / 16f)
        bbox16[idx16 * 4 + 3] = ln(28f / 16f)
        // Landmarks relative to (c=2, r=2) * 16 = (32, 32)
        val kOff16 = idx16 * 10
        kps16[kOff16 + 0] = -0.35f; kps16[kOff16 + 1] = -0.30f // leftEye  (26.4, 27.2)
        kps16[kOff16 + 2] = 0.35f;  kps16[kOff16 + 3] = -0.30f // rightEye (37.6, 27.2)
        kps16[kOff16 + 4] = 0.00f;  kps16[kOff16 + 5] = 0.05f  // nose     (32.0, 32.8)
        kps16[kOff16 + 6] = -0.25f; kps16[kOff16 + 7] = 0.40f  // mouthL   (28.0, 38.4)
        kps16[kOff16 + 8] = 0.25f;  kps16[kOff16 + 9] = 0.40f  // mouthR   (36.0, 38.4)

        // Lower-confidence duplicate at stride 8, cell (r=4, c=4) -> same center (32, 32), should be suppressed by NMS
        val idx8 = 4 * 8 + 4
        cls8[idx8] = 0.85f
        obj8[idx8] = 0.85f
        bbox8[idx8 * 4 + 2] = ln(24f / 8f)
        bbox8[idx8 * 4 + 3] = ln(28f / 8f)

        // Scale = 0.5 means src image is 128x128 -> coordinates double
        val detections = YuNetDecoder.decodeOutputs(
            clsByStride = listOf(cls8, cls16, cls32),
            objByStride = listOf(obj8, obj16, obj32),
            bboxByStride = listOf(bbox8, bbox16, bbox32),
            kpsByStride = listOf(kps8, kps16, kps32),
            padWidth = padW,
            padHeight = padH,
            scaleX = 0.5f,
            scaleY = 0.5f,
            srcWidth = 128,
            srcHeight = 128
        )

        assertEquals("NMS should keep only the higher-scoring face", 1, detections.size)
        val face = detections[0]
        assertEquals(0.90f, face.confidence, 0.01f)
        assertEquals(40f, face.box.left, 0.5f)
        assertEquals(36f, face.box.top, 0.5f)
        assertEquals(88f, face.box.right, 0.5f)
        assertEquals(92f, face.box.bottom, 0.5f)
        assertTrue("Viewer left eye should sit left of right eye", face.leftEye.x < face.rightEye.x)
        assertTrue("Eyes should sit above nose", face.leftEye.y < face.nose.y)
        assertTrue("Nose should sit above mouth", face.nose.y < face.mouthLeft.y)
    }

    @Test
    fun yunetModelConstants_matchVerifiedAsset() {
        assertEquals("models/face_detection_yunet_2026may.onnx", YuNetFaceDetector.MODEL_ASSET_PATH)
        assertEquals(229_738L, YuNetFaceDetector.MODEL_SIZE)
        assertEquals(
            "ebafce4e3c118d6554634be5c27ab333b4c047a9a8c3faf1d7cf93101c22f0f0",
            YuNetFaceDetector.MODEL_SHA256
        )
        assertTrue(YuNetDecoder.DEFAULT_SCORE_THRESHOLD in 0.55f..0.70f)
        assertTrue(YuNetDecoder.MAX_INPUT_DIM >= 1280)
    }
}
