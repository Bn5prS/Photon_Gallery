package com.inferno.gallery.ui.components

import com.inferno.gallery.data.NativeTimelineItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YearScrubberHelperTest {

    @Test
    fun `extractYearMarkers returns distinct spaced year markers from headers`() {
        val items = mutableListOf<NativeTimelineItem>()
        repeat(10) { idx ->
            items.add(NativeTimelineItem.Header("h2026_$idx", "December 2026", 1796000000L - idx))
        }
        repeat(10) { idx ->
            items.add(NativeTimelineItem.Header("h2025_$idx", "August 2025", 1755000000L - idx))
        }
        repeat(10) { idx ->
            items.add(NativeTimelineItem.Header("h2024_$idx", "January 2024", 1705000000L - idx))
        }

        val markers = YearScrubberHelper.extractYearMarkers(items)
        assertEquals(listOf("2026", "2025", "2024"), markers.map { it.year })
        assertTrue(markers[1].fraction > markers[0].fraction)
        assertTrue(markers[2].fraction > markers[1].fraction)
    }

    @Test
    fun `activeMarkerIndex tracks drag progress across years`() {
        val markers = listOf(
            YearMarker("2026", 0.0f, 0),
            YearMarker("2025", 0.4f, 40),
            YearMarker("2024", 0.8f, 80)
        )
        assertEquals(0, YearScrubberHelper.activeMarkerIndex(markers, 0.10f))
        assertEquals(1, YearScrubberHelper.activeMarkerIndex(markers, 0.45f))
        assertEquals(2, YearScrubberHelper.activeMarkerIndex(markers, 0.90f))
    }
}
