package com.inferno.gallery.ui.components

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MotionPhotoTrackTest {

    private fun videoTrack(width: Int, frameRate: Float, support: Int = C.FORMAT_HANDLED): Tracks.Group {
        val format = Format.Builder()
            .setSampleMimeType("video/hevc")
            .setWidth(width)
            .setFrameRate(frameRate)
            .build()
        return Tracks.Group(TrackGroup(format), false, intArrayOf(support), booleanArrayOf(false))
    }

    private fun motionWidth(vararg groups: Tracks.Group): Int? =
        findMotionTrack(Tracks(groups.toList()))?.getTrackFormat(0)?.width

    @Test
    fun picksMovingClipOverLargerStillFrame() {
        val clip = videoTrack(width = 1440, frameRate = 25f)
        val still = videoTrack(width = 2048, frameRate = Format.NO_VALUE.toFloat())
        assertEquals(1440, motionWidth(clip, still))
        assertEquals(1440, motionWidth(still, clip))
    }

    @Test
    fun ignoresTracksThePhoneCannotPlay() {
        val unsupported = videoTrack(width = 3840, frameRate = 60f, support = C.FORMAT_UNSUPPORTED_SUBTYPE)
        assertEquals(1440, motionWidth(unsupported, videoTrack(width = 1440, frameRate = 25f)))
        assertNull(motionWidth(unsupported))
    }
}
