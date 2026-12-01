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
}
