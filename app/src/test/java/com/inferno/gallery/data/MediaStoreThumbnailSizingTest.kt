package com.inferno.gallery.data

import com.inferno.gallery.ui.components.thumbnailTargetPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStoreThumbnailSizingTest {

    @Test
    fun thumbnailTargetPx_scalesSharplyPerDensityBucket() {
        assertEquals(576, thumbnailTargetPx(1))
        assertEquals(576, thumbnailTargetPx(2))
        assertEquals(384, thumbnailTargetPx(3))
        assertEquals(288, thumbnailTargetPx(4))
        assertEquals(224, thumbnailTargetPx(5))
        assertEquals(192, thumbnailTargetPx(6))
        assertEquals(160, thumbnailTargetPx(7))
        assertEquals(160, thumbnailTargetPx(8))
    }

    @Test
    fun computeProviderRequestDim_enforcesSharpMinimumAndBounds() {
        assertEquals(512, MediaStoreThumbnailFetcher.computeProviderRequestDim(160))
        assertEquals(512, MediaStoreThumbnailFetcher.computeProviderRequestDim(288))
        assertEquals(576, MediaStoreThumbnailFetcher.computeProviderRequestDim(384))
        assertEquals(768, MediaStoreThumbnailFetcher.computeProviderRequestDim(576))
    }

    @Test
    fun computeRightSizedDimensions_preservesShortSideDetailForPortraitAndScreenshots() {
        // 3:4 portrait 512x682 for 288px 4-col cell: shorter side stays >= 288px instead of shrinking to 216px
        val portrait = MediaStoreThumbnailFetcher.computeRightSizedDimensions(512, 682, 288)
        assertNotNull(portrait)
        assertTrue(minOf(portrait!!.first, portrait.second) >= 287)

        // 9:20 screenshot 540x1200 for 288px cell: stays crisp without over-shrinking short edge
        val screenshot = MediaStoreThumbnailFetcher.computeRightSizedDimensions(540, 1200, 288)
        assertNotNull(screenshot)
        assertTrue(minOf(screenshot!!.first, screenshot.second) >= 287)
        assertTrue(maxOf(screenshot.first, screenshot.second) <= 768)

        // 320x426 for 288px cell is within budget (320 <= 360, 426 <= 768) -> no wasted rescale
        assertNull(MediaStoreThumbnailFetcher.computeRightSizedDimensions(320, 426, 288))
    }

    @Test
    fun computeInSampleSize_keepsShortSideCrispOnScreenshotsAndCapsPanoramas() {
        // 1080x2400 screenshot for 288px cell -> inSampleSize=2 (540x1200) instead of 4 (270x600)
        assertEquals(2, MediaStoreThumbnailFetcher.computeInSampleSize(1080, 2400, 288))

        // 4000x3000 4:3 photo for 288px cell -> inSampleSize=8 (500x375)
        assertEquals(8, MediaStoreThumbnailFetcher.computeInSampleSize(4000, 3000, 288))

        // Extreme panorama 12000x1200 for 288px cell -> capped longest side <= 1440 (inSampleSize >= 16)
        val panoSample = MediaStoreThumbnailFetcher.computeInSampleSize(12000, 1200, 288)
        assertTrue(12000 / panoSample <= 1440)
    }

    @Test
    fun isUnderResolvedExtremeAspect_flagsBlurryLongScreenshotsOnly() {
        // 1080x26359 long screenshot scaled by MediaProvider into 512 box -> 21x512 sliver
        assertTrue(MediaStoreThumbnailFetcher.isUnderResolvedExtremeAspect(21, 512, 288))
        assertTrue(MediaStoreThumbnailFetcher.isUnderResolvedExtremeAspect(92, 512, 288))

        // Ultra-wide panorama 512x32 sliver
        assertTrue(MediaStoreThumbnailFetcher.isUnderResolvedExtremeAspect(512, 32, 288))

        // Normal 9:20 phone screenshot 230x512 -> crisp enough, do not trigger extra region decode
        assertEquals(false, MediaStoreThumbnailFetcher.isUnderResolvedExtremeAspect(230, 512, 288))

        // Standard 4:3 photo 512x384 -> untouched
        assertEquals(false, MediaStoreThumbnailFetcher.isUnderResolvedExtremeAspect(512, 384, 288))
    }

    @Test
    fun computeExtremeAspectCropRect_cropsTopOfLongScreenshotsAndCentersPanoramas() {
        // 1080x26359 Android long screenshot (0 deg): top-anchored 1080x1620 region
        val tall = MediaStoreThumbnailFetcher.computeExtremeAspectCropRect(1080, 26359, rotationDegrees = 0)
        assertEquals(0, tall[0])
        assertEquals(0, tall[1])
        assertEquals(1080, tall[2])
        assertEquals(1620, tall[3])
        // Cropped region decodes with inSampleSize=2 -> 540x810 sharp thumbnail!
        assertEquals(2, MediaStoreThumbnailFetcher.computeInSampleSize(tall[2] - tall[0], tall[3] - tall[1], 288))

        // 26359x1080 ultra-wide panorama: horizontally centered 1620x1080 region
        val wide = MediaStoreThumbnailFetcher.computeExtremeAspectCropRect(26359, 1080, rotationDegrees = 0)
        assertEquals(1620, wide[2] - wide[0])
        assertEquals(0, wide[1])
        assertEquals(1080, wide[3])
        assertTrue(wide[0] > 12000)

        // Rotated 90 deg tall image (raw 26359x1080 -> visual 1080x26359): top of visual maps to raw left [0..1620]
        val rot90 = MediaStoreThumbnailFetcher.computeExtremeAspectCropRect(26359, 1080, rotationDegrees = 90)
        assertEquals(0, rot90[0])
        assertEquals(0, rot90[1])
        assertEquals(1620, rot90[2])
        assertEquals(1080, rot90[3])
    }

    @Test
    fun computeImageDecoderTargetSize_keepsShortSideSharp() {
        // 3000x4000 3:4 portrait photo for 3-col grid (384px): short side stays 384px (384x512)
        assertEquals(Pair(384, 512), MediaStoreThumbnailFetcher.computeImageDecoderTargetSize(3000, 4000, 384))
        // 4000x3000 landscape photo for 4-col grid (288px): short side stays 288px (384x288)
        assertEquals(Pair(384, 288), MediaStoreThumbnailFetcher.computeImageDecoderTargetSize(4000, 3000, 288))
        // Small image already <= targetMinSidePx is not upscaled
        assertEquals(Pair(240, 320), MediaStoreThumbnailFetcher.computeImageDecoderTargetSize(240, 320, 384))
    }
}
