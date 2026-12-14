package com.inferno.gallery.ui.utils

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private val formatterCache = ConcurrentHashMap<String, DateTimeFormatter>()

/**
 * Returns a cached thread-safe [DateTimeFormatter] for [pattern] and the active default [Locale].
 */
fun cachedDateTimeFormatter(
    pattern: String,
    locale: Locale = Locale.getDefault()
): DateTimeFormatter = formatterCache.getOrPut("$pattern|${locale.toLanguageTag()}") {
    DateTimeFormatter.ofPattern(pattern, locale)
}

/**
 * Formats an epoch-millisecond timestamp using a cached [DateTimeFormatter].
 */
fun formatEpochMillis(epochMillis: Long, pattern: String): String =
    Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .format(cachedDateTimeFormatter(pattern))
