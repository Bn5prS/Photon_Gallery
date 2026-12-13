package com.inferno.gallery.data.cloud

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/**
 * One entry returned by a WebDAV `PROPFIND` response from Copyparty or any RFC 4918 server.
 */
data class WebDavResource(
    val href: String,
    val decodedPath: String,
    val displayName: String,
    val isCollection: Boolean,
    val contentLength: Long,
    val etag: String?,
    val contentType: String?,
    val lastModifiedEpochSec: Long
)

/**
 * High-performance streaming SAX RFC 4918 WebDAV multistatus XML parser.
 *
 * Uses a single-pass SAX handler with tag-state filtering and a zero-allocation ASCII
 * RFC-1123 date parser to minimize CPU & GC overhead on multi-thousand-photo libraries.
 */
object WebDavXmlParser {

    private const val TAG_NONE = 0
    private const val TAG_HREF = 1
    private const val TAG_CONTENT_LENGTH = 2
    private const val TAG_ETAG = 3
    private const val TAG_CONTENT_TYPE = 4
    private const val TAG_LAST_MODIFIED = 5
    private const val TAG_CREATION_DATE = 6
    private const val TAG_DISPLAY_NAME = 7
    private const val TAG_STATUS = 8

    private val FALLBACK_DATE_FORMATS = arrayOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ssXXX"
    )

    private val THREAD_LOCAL_FORMATS: ThreadLocal<Array<SimpleDateFormat>> = ThreadLocal.withInitial {
        val gmt = TimeZone.getTimeZone("GMT")
        Array(FALLBACK_DATE_FORMATS.size) { i ->
            SimpleDateFormat(FALLBACK_DATE_FORMATS[i], Locale.US).apply { timeZone = gmt }
        }
    }

    private val SAX_FACTORY: SAXParserFactory by lazy {
        SAXParserFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
    }

    fun parseMultiStatus(xml: String): List<WebDavResource> {
        if (xml.isBlank()) return emptyList()
        return parseMultiStatus(ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8)))
    }

    /**
     * Streams directly from an HTTP [InputStream] without materializing the full XML response as a String.
     */
    fun parseMultiStatus(inputStream: InputStream): List<WebDavResource> {
        val results = ArrayList<WebDavResource>(256)
        val handler = MultiStatusSaxHandler(results)
        SAX_FACTORY.newSAXParser().parse(inputStream, handler)
        return results
    }

    private class MultiStatusSaxHandler(
        private val results: MutableList<WebDavResource>
    ) : DefaultHandler() {

        private val textBuf = StringBuilder(128)
        private var activeTag = TAG_NONE
        private var inResponse = false
        private var inPropstat = false
        private var inProp = false
        private var inResourceType = false

        private var href: String? = null
        private var hasOkProp = false

        private var psStatus: String? = null
        private var psIsCollection = false
        private var psContentLength = 0L
        private var psEtag: String? = null
        private var psContentType: String? = null
        private var psLastModRaw: String? = null
        private var psCreationDateRaw: String? = null
        private var psDisplayName: String? = null

        private var winIsCollection = false
        private var winContentLength = 0L
        private var winEtag: String? = null
        private var winContentType: String? = null
        private var winLastModRaw: String? = null
        private var winCreationDateRaw: String? = null
        private var winDisplayName: String? = null
        private var hasAnyProp = false

        private fun localOf(localName: String?, qName: String?): String {
            if (!localName.isNullOrEmpty()) return localName
            if (qName.isNullOrEmpty()) return ""
            val colon = qName.indexOf(':')
            return if (colon >= 0) qName.substring(colon + 1) else qName
        }

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
            val name = localOf(localName, qName)
            activeTag = TAG_NONE
            val len = name.length

            if (!inResponse) {
                if (len == 8 && name.equals("response", ignoreCase = true)) {
                    inResponse = true
                    href = null
                    hasOkProp = false
                    hasAnyProp = false
                    winIsCollection = false
                    winContentLength = 0L
                    winEtag = null
                    winContentType = null
                    winLastModRaw = null
                    winCreationDateRaw = null
                    winDisplayName = null
                }
                return
            }

            if (inProp) {
                if (inResourceType) {
                    if (len == 10 && name.equals("collection", ignoreCase = true)) {
                        psIsCollection = true
                    }
                    return
                }
                when (len) {
                    7 -> if (name.equals("getetag", ignoreCase = true)) {
                        activeTag = TAG_ETAG; textBuf.setLength(0)
                    }
                    11 -> if (name.equals("displayname", ignoreCase = true)) {
                        activeTag = TAG_DISPLAY_NAME; textBuf.setLength(0)
                    }
                    12 -> when {
                        name.equals("resourcetype", ignoreCase = true) -> inResourceType = true
                        name.equals("creationdate", ignoreCase = true) -> {
                            activeTag = TAG_CREATION_DATE; textBuf.setLength(0)
                        }
                    }
                    14 -> if (name.equals("getcontenttype", ignoreCase = true)) {
                        activeTag = TAG_CONTENT_TYPE; textBuf.setLength(0)
                    }
                    15 -> if (name.equals("getlastmodified", ignoreCase = true)) {
                        activeTag = TAG_LAST_MODIFIED; textBuf.setLength(0)
                    }
                    16 -> if (name.equals("getcontentlength", ignoreCase = true)) {
                        activeTag = TAG_CONTENT_LENGTH; textBuf.setLength(0)
                    }
                }
            } else if (inPropstat) {
                when (len) {
                    4 -> if (name.equals("prop", ignoreCase = true)) inProp = true
                    6 -> if (name.equals("status", ignoreCase = true)) {
                        activeTag = TAG_STATUS; textBuf.setLength(0)
                    }
                }
            } else {
                when (len) {
                    4 -> if (name.equals("href", ignoreCase = true)) {
                        activeTag = TAG_HREF; textBuf.setLength(0)
                    }
                    8 -> if (name.equals("propstat", ignoreCase = true)) {
                        inPropstat = true
                        psStatus = null
                        psIsCollection = false
                        psContentLength = 0L
                        psEtag = null
                        psContentType = null
                        psLastModRaw = null
                        psCreationDateRaw = null
                        psDisplayName = null
                    }
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (activeTag != TAG_NONE) {
                textBuf.append(ch, start, length)
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            if (!inResponse) return
            val tag = activeTag
            if (tag != TAG_NONE) {
                activeTag = TAG_NONE
                when (tag) {
                    TAG_HREF -> href = textBuf.toString().trim()
                    TAG_CONTENT_LENGTH -> psContentLength = parseLongFast(textBuf)
                    TAG_ETAG -> psEtag = textBuf.toString().trim().trim('"').takeIf { it.isNotBlank() }
                    TAG_CONTENT_TYPE -> psContentType = textBuf.toString().trim().takeIf { it.isNotBlank() }
                    TAG_LAST_MODIFIED -> psLastModRaw = textBuf.toString().trim().takeIf { it.isNotBlank() }
                    TAG_CREATION_DATE -> psCreationDateRaw = textBuf.toString().trim().takeIf { it.isNotBlank() }
                    TAG_DISPLAY_NAME -> psDisplayName = textBuf.toString().trim().takeIf { it.isNotBlank() }
                    TAG_STATUS -> psStatus = textBuf.toString().trim()
                }
                return
            }

            val name = localOf(localName, qName)
            when (name.length) {
                4 -> if (inProp && name.equals("prop", ignoreCase = true)) inProp = false
                12 -> if (inResourceType && name.equals("resourcetype", ignoreCase = true)) inResourceType = false
                8 -> when {
                    inPropstat && name.equals("propstat", ignoreCase = true) -> {
                        inPropstat = false
                        val isOk = psStatus?.contains("200") == true
                        if (isOk || !hasAnyProp) {
                            if (!hasOkProp || isOk) {
                                winIsCollection = psIsCollection
                                winContentLength = psContentLength
                                winEtag = psEtag
                                winContentType = psContentType
                                winLastModRaw = psLastModRaw
                                winCreationDateRaw = psCreationDateRaw
                                winDisplayName = psDisplayName
                                hasAnyProp = true
                                if (isOk) hasOkProp = true
                            }
                        }
                    }
                    !inPropstat && name.equals("response", ignoreCase = true) -> {
                        inResponse = false
                        val rawHref = href
                        if (!rawHref.isNullOrBlank()) {
                            val decodedPath = decodeHrefPath(rawHref)
                            val isCollection = winIsCollection || rawHref.endsWith("/")
                            val lastMod = parseHttpDateToEpochSec(winLastModRaw ?: winCreationDateRaw)
                            val displayName = winDisplayName
                                ?: decodedPath.trimEnd('/').substringAfterLast('/').ifBlank { "/" }
                            results.add(
                                WebDavResource(
                                    href = rawHref,
                                    decodedPath = decodedPath,
                                    displayName = displayName,
                                    isCollection = isCollection,
                                    contentLength = winContentLength,
                                    etag = winEtag,
                                    contentType = winContentType,
                                    lastModifiedEpochSec = lastMod
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun parseLongFast(sb: StringBuilder): Long {
        var result = 0L
        var seenDigit = false
        for (i in 0 until sb.length) {
            val c = sb[i]
            if (c in '0'..'9') {
                result = result * 10L + (c - '0')
                seenDigit = true
            } else if (seenDigit && c != ' ' && c != '\t' && c != '\r' && c != '\n') {
                return 0L
            }
        }
        return result
    }

    internal fun decodeHrefPath(href: String): String {
        val pathPart = if (href.startsWith("http://", true) || href.startsWith("https://", true)) {
            val schemeEnd = href.indexOf("://")
            val slashAfterHost = href.indexOf('/', schemeEnd + 3)
            if (slashAfterHost >= 0) href.substring(slashAfterHost) else "/"
        } else {
            href
        }.substringBefore('?').substringBefore('#')

        val pctIdx = pathPart.indexOf('%')
        val decoded = if (pctIdx < 0) {
            pathPart
        } else {
            decodePercentFast(pathPart, pctIdx)
        }
        return CloudUriContract.normalizeRemotePath(decoded)
    }

    private fun decodePercentFast(s: String, firstPct: Int): String {
        val len = s.length
        // Fast ASCII-only percent decode (handles %20, %28, %29, etc. without URLDecoder/ByteArray overhead);
        // falls back to URLDecoder if any multi-byte UTF-8 percent sequence (>= 0x80) is encountered.
        val sb = StringBuilder(len)
        sb.append(s, 0, firstPct)
        var i = firstPct
        while (i < len) {
            val c = s[i]
            if (c == '%' && i + 2 < len) {
                val hi = hexVal(s[i + 1])
                val lo = hexVal(s[i + 2])
                if (hi >= 0 && lo >= 0) {
                    val b = (hi shl 4) or lo
                    if (b < 0x80) {
                        sb.append(b.toChar())
                        i += 3
                        continue
                    } else {
                        // Multi-byte UTF-8 sequence -> delegate to URLDecoder preserving '+'
                        return try {
                            val safe = if (s.indexOf('+') >= 0) s.replace("+", "%2B") else s
                            URLDecoder.decode(safe, StandardCharsets.UTF_8.name())
                        } catch (_: Exception) {
                            s
                        }
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private fun hexVal(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'A'..'F' -> c - 'A' + 10
        in 'a'..'f' -> c - 'a' + 10
        else -> -1
    }

    internal fun parseHttpDateToEpochSec(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val trimmed = raw.trim()

        // Zero-allocation fast path for standard RFC 1123 GMT dates: "Mon, 01 Nov 2026 12:34:56 GMT"
        val fast = parseRfc1123GmtFast(trimmed)
        if (fast > 0L) return fast

        // Second fast path: java.time ISO-8601 or RFC-1123 with timezone offsets
        try {
            return if (trimmed.length >= 20 && trimmed[4] == '-') {
                ZonedDateTime.parse(trimmed, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toEpochSecond()
            } else {
                ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME).toEpochSecond()
            }
        } catch (_: Exception) {
        }

        // Fallback: thread-local cached SimpleDateFormat instances
        val formats = THREAD_LOCAL_FORMATS.get() ?: return 0L
        for (fmt in formats) {
            try {
                val parsed = fmt.parse(trimmed)
                if (parsed != null) return parsed.time / 1000L
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private fun parseRfc1123GmtFast(s: String): Long {
        // Expected: "EEE, dd MMM yyyy HH:mm:ss GMT" (29 chars) or single-digit day (28 chars)
        val len = s.length
        if (len != 29 && len != 28) return 0L
        if (s[3] != ',' || s[4] != ' ') return 0L
        if (!s.endsWith(" GMT")) return 0L

        val offset = if (len == 29) 0 else -1
        val day = if (len == 29) parse2Digits(s, 5) else (s[5] - '0')
        if (day !in 1..31) return 0L
        val monthIdx = 8 + offset
        val month = parseMonth3(s, monthIdx)
        if (month !in 1..12) return 0L
        val year = parse4Digits(s, 12 + offset)
        if (year !in 1970..2100) return 0L
        val hour = parse2Digits(s, 17 + offset)
        val min = parse2Digits(s, 20 + offset)
        val sec = parse2Digits(s, 23 + offset)
        if (hour !in 0..23 || min !in 0..59 || sec !in 0..59) return 0L

        val epochDay = LocalDate.of(year, month, day).toEpochDay()
        return epochDay * 86_400L + hour * 3_600L + min * 60L + sec
    }

    private fun parse2Digits(s: String, idx: Int): Int {
        val d1 = s[idx] - '0'
        val d2 = s[idx + 1] - '0'
        if (d1 !in 0..9 || d2 !in 0..9) return -1
        return d1 * 10 + d2
    }

    private fun parse4Digits(s: String, idx: Int): Int {
        val d1 = s[idx] - '0'
        val d2 = s[idx + 1] - '0'
        val d3 = s[idx + 2] - '0'
        val d4 = s[idx + 3] - '0'
        if (d1 !in 0..9 || d2 !in 0..9 || d3 !in 0..9 || d4 !in 0..9) return -1
        return d1 * 1000 + d2 * 100 + d3 * 10 + d4
    }

    private fun parseMonth3(s: String, idx: Int): Int {
        val c0 = s[idx]
        val c1 = s[idx + 1]
        val c2 = s[idx + 2]
        return when (c0) {
            'J' -> when {
                c1 == 'a' && c2 == 'n' -> 1
                c1 == 'u' && c2 == 'n' -> 6
                c1 == 'u' && c2 == 'l' -> 7
                else -> -1
            }
            'F' -> if (c1 == 'e' && c2 == 'b') 2 else -1
            'M' -> when {
                c1 == 'a' && c2 == 'r' -> 3
                c1 == 'a' && c2 == 'y' -> 5
                else -> -1
            }
            'A' -> when {
                c1 == 'p' && c2 == 'r' -> 4
                c1 == 'u' && c2 == 'g' -> 8
                else -> -1
            }
            'S' -> if (c1 == 'e' && c2 == 'p') 9 else -1
            'O' -> if (c1 == 'c' && c2 == 't') 10 else -1
            'N' -> if (c1 == 'o' && c2 == 'v') 11 else -1
            'D' -> if (c1 == 'e' && c2 == 'c') 12 else -1
            else -> -1
        }
    }
}
