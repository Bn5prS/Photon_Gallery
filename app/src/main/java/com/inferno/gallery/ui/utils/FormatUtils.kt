package com.inferno.gallery.ui.utils

import java.util.Locale

/**
 * Human-readable media duration: `m:ss`, or `h:mm:ss` once the clip passes an hour.
 * Returns an empty string when the duration is unknown or non-positive.
 */
fun formatMediaDuration(millis: Long?): String {
    if (millis == null || millis <= 0L) return ""
    val totalSeconds = millis / 1000L
    val seconds = totalSeconds % 60L
    val minutes = (totalSeconds / 60L) % 60L
    val hours = totalSeconds / 3600L
    return if (hours > 0L) {
        "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    } else {
        "$minutes:${seconds.toString().padStart(2, '0')}"
    }
}

/**
 * Player clock used while scrubbing: always two-digit minutes, for example `02:05`.
 */
fun formatPlayerTime(millis: Long): String {
    val totalSeconds = (millis / 1000L).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

/**
 * Frame-accurate clock used by the frame extractor: `mm:ss.mmm`.
 */
fun formatTimecode(millis: Long): String {
    val safeMs = millis.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val millisPart = safeMs % 1000L
    return String.format(Locale.US, "%02d:%02d.%03d", minutes, seconds, millisPart)
}

/**
 * Trim timeline clock with tenths: `mm:ss.t`, or `h:mm:ss.t` once the clip passes an hour.
 */
fun formatTrimTime(millis: Long): String {
    val safeMs = millis.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val tenths = (safeMs % 1000L) / 100L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, seconds, tenths)
    } else {
        String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }
}

/**
 * File size with binary units: `512 B`, `2.4 KB`, `18.75 MB`, `1.20 GB`.
 */
fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}

/**
 * Formats a byte count in megabytes (e.g. `"12.4 MB"`).
 */
fun formatBytesMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

/**
 * Formats a transfer rate into `"KB/s"` or `"MB/s"`, falling back to [calculatingLabel] when non-positive.
 */
fun formatTransferSpeed(bytesPerSec: Long, calculatingLabel: String): String {
    if (bytesPerSec <= 0L) return calculatingLabel
    val mbPerSec = bytesPerSec.toDouble() / (1024.0 * 1024.0)
    return if (mbPerSec >= 1.0) {
        String.format(Locale.US, "%.1f MB/s", mbPerSec)
    } else {
        val kbPerSec = bytesPerSec.toDouble() / 1024.0
        String.format(Locale.US, "%.0f KB/s", kbPerSec)
    }
}
