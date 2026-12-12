package com.inferno.gallery.ui.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatUtilsTest {

    @Test
    fun `media duration handles unknown and sub-minute values`() {
        assertEquals("", formatMediaDuration(null))
        assertEquals("", formatMediaDuration(0L))
        assertEquals("", formatMediaDuration(-1_000L))
        assertEquals("0:00", formatMediaDuration(999L))
        assertEquals("0:08", formatMediaDuration(8_400L))
    }

    @Test
    fun `media duration keeps minutes compact and pads seconds`() {
        assertEquals("1:05", formatMediaDuration(65_000L))
        assertEquals("59:59", formatMediaDuration(3_599_000L))
        assertEquals("1:00:00", formatMediaDuration(3_600_000L))
        assertEquals("2:03:04", formatMediaDuration(7_384_000L))
    }

    @Test
    fun `player time always pads minutes`() {
        assertEquals("00:00", formatPlayerTime(0L))
        assertEquals("00:08", formatPlayerTime(8_400L))
        assertEquals("01:05", formatPlayerTime(65_000L))
    }

    @Test
    fun `timecode includes milliseconds`() {
        assertEquals("00:00.000", formatTimecode(0L))
        assertEquals("01:05.250", formatTimecode(65_250L))
        assertEquals("00:00.000", formatTimecode(-500L))
    }

    @Test
    fun `trim time includes tenths and hours`() {
        assertEquals("00:00.0", formatTrimTime(0L))
        assertEquals("00:08.4", formatTrimTime(8_450L))
        assertEquals("01:05.2", formatTrimTime(65_200L))
        assertEquals("1:01:02.9", formatTrimTime(3_662_900L))
    }

    @Test
    fun `file size uses binary units`() {
        assertEquals("512 B", formatFileSize(512L))
        assertEquals("1.0 KB", formatFileSize(1_024L))
        assertEquals("1.50 MB", formatFileSize(1_572_864L))
        assertEquals("1.00 GB", formatFileSize(1_073_741_824L))
    }
}
