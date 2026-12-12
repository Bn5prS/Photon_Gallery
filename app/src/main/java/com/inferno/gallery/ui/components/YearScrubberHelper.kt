package com.inferno.gallery.ui.components

import com.inferno.gallery.data.NativeTimelineItem
import java.util.Calendar

data class YearMarker(
    val year: String,
    val fraction: Float,
    val itemIndex: Int
)

object YearScrubberHelper {
    private val YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")

    /**
     * Extracts proportional year markers from [items] once per dataset update.
     * Enforces [minFractionGap] so adjacent year chips never overlap on screen.
     */
    fun extractYearMarkers(
        items: List<NativeTimelineItem>,
        minFractionGap: Float = 0.065f
    ): List<YearMarker> {
        val total = items.size
        if (total < 2) return emptyList()

        val currentYear = Calendar.getInstance().get(Calendar.YEAR).toString()
        val cal = Calendar.getInstance()
        val rawMarkers = ArrayList<YearMarker>(16)
        var lastYear: String? = null

        for (i in 0 until total) {
            val year = when (val entry = items[i]) {
                is NativeTimelineItem.Header -> {
                    val match = YEAR_REGEX.find(entry.title)?.value
                    when {
                        match != null -> match

                        entry.title == "Today" || entry.title == "Yesterday" -> currentYear

                        else -> {
                            // Month-only headers ("December", "March") belong to the current year
                            if (lastYear == null) currentYear else null
                        }
                    }
                }

                is NativeTimelineItem.Media -> {
                    val ms = if (entry.dateAdded > 100_000_000_000L) entry.dateAdded else entry.dateAdded * 1000L
                    cal.timeInMillis = ms
                    cal.get(Calendar.YEAR).toString()
                }
            } ?: continue

            if (year != lastYear && rawMarkers.none { it.year == year }) {
                lastYear = year
                val fraction = (i.toFloat() / (total - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
                rawMarkers.add(YearMarker(year = year, fraction = fraction, itemIndex = i))
            }
        }

        if (rawMarkers.size < 2) return emptyList()

        val spaced = ArrayList<YearMarker>(rawMarkers.size)
        for (marker in rawMarkers) {
            val prev = spaced.lastOrNull()
            if (prev == null || (marker.fraction - prev.fraction) >= minFractionGap) {
                spaced.add(marker)
            }
        }
        // Always ensure the final year marker is included if spaced away enough from the previous
        val lastRaw = rawMarkers.last()
        if (spaced.lastOrNull()?.year != lastRaw.year && spaced.size >= 2) {
            val secondLast = spaced[spaced.size - 2]
            if ((lastRaw.fraction - secondLast.fraction) >= minFractionGap) {
                spaced[spaced.size - 1] = lastRaw
            }
        }
        return if (spaced.size >= 2) spaced else emptyList()
    }

    fun activeMarkerIndex(markers: List<YearMarker>, progress: Float): Int {
        if (markers.isEmpty()) return -1
        var bestIdx = 0
        for (i in markers.indices) {
            if (markers[i].fraction <= progress + 0.02f) {
                bestIdx = i
            } else {
                break
            }
        }
        return bestIdx
    }
}
