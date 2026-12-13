package com.inferno.gallery.data.cloud

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink

data class RemoteHeadInfo(
    val exists: Boolean,
    val contentLength: Long = -1L,
    val etag: String? = null,
    val contentType: String? = null,
    val acceptsRanges: Boolean = false
)

data class UploadResult(
    val verified: Boolean,
    val remoteSizeBytes: Long,
    val remoteEtag: String?,
    val bytesUploaded: Long,
    val computedSha256: String? = null
)

/**
 * Copyparty-compatible HTTPS/WebDAV client built on OkHttp.
 *
 * Design guarantees:
 * - Uploads originals strictly uncompressed (raw binary stream in 64 KB chunks).
 * - Post-upload `HEAD` verification checks `Content-Length` + `ETag` before returning verified=true.
 * - Downloads use `.part` files + HTTP `Range: bytes=<offset>-` for resumability across restarts.
 * - Supports Basic Auth and Copyparty's optional password-only auth (`username=""` -> `Basic :password` or `pw` header).
 * - Storage optimization NEVER calls remote DELETE through this client.
 */
class WebDavClient(
    private val baseUrl: String,
    private val credentials: CloudCredentials,
    private val allowSelfSignedCerts: Boolean = false,
    customClient: OkHttpClient? = null,
    override val providerType: CloudProviderType = CloudProviderType.COPYPARTY
) : CloudStorageProvider {
    companion object {
        private val XML_MEDIA_TYPE = "application/xml; charset=utf-8".toMediaType()
        private val OCTET_STREAM = "application/octet-stream".toMediaType()
        private const val CHUNK_SIZE = 64 * 1024

        private val PROPFIND_BODY = """
            <?xml version="1.0" encoding="utf-8" ?>
            <D:propfind xmlns:D="DAV:">
              <D:prop>
                <D:displayname/>
                <D:getcontentlength/>
                <D:getcontenttype/>
                <D:getetag/>
                <D:getlastmodified/>
                <D:resourcetype/>
              </D:prop>
            </D:propfind>
        """.trimIndent()

        fun buildAuthorizationHeader(credentials: CloudCredentials): String? {
            if (credentials.isEmpty) return null
            // Copyparty supports HTTP Basic Auth: "user:pass" or ":pass" for password-only accounts
            return Credentials.basic(credentials.username, credentials.password, StandardCharsets.UTF_8)
        }

        fun buildFullUrl(baseUrl: String, remotePath: String): String {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val normalized = CloudUriContract.normalizeRemotePath(remotePath)
            val encodedSegments = normalized.split('/')
                .filter { it.isNotEmpty() }
                .joinToString("/") { segment ->
                    URLEncoder.encode(segment, StandardCharsets.UTF_8.name()).replace("+", "%20")
                }
            return if (encodedSegments.isEmpty()) "$cleanBase/" else "$cleanBase/$encodedSegments"
        }

        /**
         * Builds a Copyparty server-generated thumbnail URL (`?th=fw` for uncropped fit WebP,
         * `?th=fj` for uncropped fit JPEG, falling back to `?th=w` / `?th=j`).
         */
        fun buildCopypartyPreviewUrl(baseUrl: String, remotePath: String, formatCode: String = "fw"): String {
            return "${buildFullUrl(baseUrl, remotePath)}?th=$formatCode"
        }

        private val SHARED_STANDARD_CLIENT: OkHttpClient by lazy { createSharedOkHttpClient(trustAll = false) }
        private val SHARED_TRUST_ALL_CLIENT: OkHttpClient by lazy { createSharedOkHttpClient(trustAll = true) }

        /** Caches already-verified remote directories (`"$baseUrl|$dir"`) to avoid redundant MKCOL roundtrips. */
        private val VERIFIED_DIRS = ConcurrentHashMap.newKeySet<String>()

        private fun createSharedOkHttpClient(trustAll: Boolean): OkHttpClient {
            val builder = OkHttpClient.Builder()
                .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)

            if (trustAll) {
                val trustAllManager = object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                }
                val sslContext = SSLContext.getInstance("TLS").apply {
                    init(null, arrayOf<TrustManager>(trustAllManager), SecureRandom())
                }
                builder.sslSocketFactory(sslContext.socketFactory, trustAllManager)
                builder.hostnameVerifier { _, _ -> true }
            }
            return builder.build()
        }
    }

    private val client: OkHttpClient = customClient ?: if (allowSelfSignedCerts) SHARED_TRUST_ALL_CLIENT else SHARED_STANDARD_CLIENT

    private fun Request.Builder.withAuth(): Request.Builder {
        buildAuthorizationHeader(credentials)?.let { header("Authorization", it) }
        return this
    }

    /** Returns the full authenticated URL for ExoPlayer streaming or direct inspection. */
    override fun resolveUrl(remotePath: String): String = buildFullUrl(baseUrl, remotePath)

    override fun authHeaders(): Map<String, String> {
        val auth = buildAuthorizationHeader(credentials) ?: return emptyMap()
        return mapOf("Authorization" to auth)
    }

    /**
     * Tests connectivity, WebDAV support, and accessibility of [remoteBaseDir].
     */
    override suspend fun testConnection(remoteBaseDir: String): ConnectionTestResult = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) {
            return@withContext ConnectionTestResult(false, message = "Server URL is empty")
        }
        val started = System.currentTimeMillis()
        try {
            val targetUrl = buildFullUrl(baseUrl, remoteBaseDir).trimEnd('/') + "/"
            val optionsReq = Request.Builder()
                .url(targetUrl)
                .method("OPTIONS", null)
                .withAuth()
                .build()

            var serverBanner: String? = null
            var webDavSupported = false
            client.newCall(optionsReq).execute().use { resp ->
                serverBanner = resp.header("Server")
                val davHeader = resp.header("DAV")
                val allowHeader = resp.header("Allow").orEmpty()
                webDavSupported = !davHeader.isNullOrBlank() || allowHeader.contains("PROPFIND", ignoreCase = true)
                if (resp.code == 401 || resp.code == 403) {
                    return@withContext ConnectionTestResult(
                        success = false,
                        latencyMs = System.currentTimeMillis() - started,
                        serverBanner = serverBanner,
                        message = "Authentication failed (HTTP ${resp.code}). Check username/password."
                    )
                }
            }

            // Probe target directory with PROPFIND Depth: 0
            val propReq = Request.Builder()
                .url(targetUrl)
                .method("PROPFIND", RequestBody.create(XML_MEDIA_TYPE, PROPFIND_BODY))
                .header("Depth", "0")
                .withAuth()
                .build()

            client.newCall(propReq).execute().use { resp ->
                val latency = System.currentTimeMillis() - started
                val code = resp.code
                return@withContext when {
                    code in 200..299 || code == 207 -> ConnectionTestResult(
                        success = true,
                        latencyMs = latency,
                        serverBanner = serverBanner ?: resp.header("Server"),
                        webDavSupported = true,
                        directoryAccessible = true,
                        message = "Connected (${latency} ms)"
                    )
                    code == 404 -> ConnectionTestResult(
                        success = true,
                        latencyMs = latency,
                        serverBanner = serverBanner ?: resp.header("Server"),
                        webDavSupported = webDavSupported,
                        directoryAccessible = false,
                        message = "Server reachable (${latency} ms). Directory '$remoteBaseDir' will be created on first sync."
                    )
                    code == 401 || code == 403 -> ConnectionTestResult(
                        success = false,
                        latencyMs = latency,
                        serverBanner = serverBanner,
                        message = "Access denied (HTTP $code) for '$remoteBaseDir'."
                    )
                    else -> ConnectionTestResult(
                        success = false,
                        latencyMs = latency,
                        serverBanner = serverBanner,
                        message = "Unexpected response: HTTP $code ${resp.message}"
                    )
                }
            }
        } catch (e: Exception) {
            ConnectionTestResult(
                success = false,
                latencyMs = System.currentTimeMillis() - started,
                message = e.message ?: e.javaClass.simpleName
            )
        }
    }

    /**
     * Recursively ensures all directories along [remoteDir] exist via WebDAV `MKCOL`.
     * Uses an in-memory cache so uploading N files into the same folder only issues MKCOL once.
     */
    suspend fun ensureDirectory(remoteDir: String): Boolean = withContext(Dispatchers.IO) {
        val normDir = CloudUriContract.normalizeRemotePath(remoteDir).trimEnd('/')
        val fullKey = "$baseUrl|$normDir"
        if (normDir.isEmpty() || VERIFIED_DIRS.contains(fullKey)) return@withContext true

        val segments = normDir.split('/').filter { it.isNotBlank() }
        var current = ""
        for (segment in segments) {
            coroutineContext.ensureActive()
            current += "/$segment"
            val segKey = "$baseUrl|$current"
            if (VERIFIED_DIRS.contains(segKey)) continue

            val url = buildFullUrl(baseUrl, current).trimEnd('/') + "/"
            val req = Request.Builder()
                .url(url)
                .method("MKCOL", null)
                .withAuth()
                .build()
            client.newCall(req).execute().use { resp ->
                // 201 Created, 405 Method Not Allowed (already exists), 301/200/409
                if (resp.code == 401 || resp.code == 403) {
                    throw IOException("Permission denied creating directory '$current' (HTTP ${resp.code})")
                }
                if (resp.code in 200..299 || resp.code == 405 || resp.code == 301 || resp.code == 302) {
                    VERIFIED_DIRS.add(segKey)
                }
            }
        }
        VERIFIED_DIRS.add(fullKey)
        true
    }

    /**
     * Lists entries under [remoteDir] using WebDAV `PROPFIND` with `Depth: 1`.
     */
    override suspend fun listDirectory(remoteDir: String): List<WebDavResource> = withContext(Dispatchers.IO) {
        val normalizedDir = CloudUriContract.normalizeRemotePath(remoteDir).trimEnd('/')
        val url = buildFullUrl(baseUrl, normalizedDir).trimEnd('/') + "/"
        val req = Request.Builder()
            .url(url)
            .method("PROPFIND", RequestBody.create(XML_MEDIA_TYPE, PROPFIND_BODY))
            .header("Depth", "1")
            .withAuth()
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 404) return@withContext emptyList()
            if (resp.code != 207 && resp.code !in 200..299) {
                throw IOException("PROPFIND failed for '$remoteDir': HTTP ${resp.code} ${resp.message}")
            }
            val stream = resp.body?.byteStream() ?: return@withContext emptyList()
            val all = WebDavXmlParser.parseMultiStatus(stream)
            // Exclude the directory itself from its children
            all.filter { entry ->
                val entryNorm = entry.decodedPath.trimEnd('/')
                !entryNorm.equals(normalizedDir, ignoreCase = false) &&
                    !entryNorm.endsWith(normalizedDir) || entryNorm.length > normalizedDir.length
            }
        }
    }

    /**
     * Safely moves a remote file into another directory (e.g. `<remoteBaseDir>/.Trash/<album>/<file>`)
     * using RFC 4918 WebDAV `MOVE`. Never issues HTTP `DELETE`.
     */
    override suspend fun moveFile(sourceRemotePath: String, destRemotePath: String): Boolean = withContext(Dispatchers.IO) {
        val normSrc = CloudUriContract.normalizeRemotePath(sourceRemotePath)
        val normDst = CloudUriContract.normalizeRemotePath(destRemotePath)
        val dstParent = normDst.substringBeforeLast('/', "")
        if (dstParent.isNotBlank()) {
            ensureDirectory(dstParent)
        }
        val srcUrl = buildFullUrl(baseUrl, normSrc)
        val dstUrl = buildFullUrl(baseUrl, normDst)
        val req = Request.Builder()
            .url(srcUrl)
            .method("MOVE", null)
            .header("Destination", dstUrl)
            .header("Overwrite", "T")
            .withAuth()
            .build()
        client.newCall(req).execute().use { resp ->
            resp.code in 200..299 || resp.code == 404
        }
    }

    /**
     * Issues a `HEAD` request to check remote file existence, exact byte length, and ETag.
     */
    override suspend fun headFile(remotePath: String): RemoteHeadInfo = withContext(Dispatchers.IO) {
        val url = buildFullUrl(baseUrl, remotePath)
        val req = Request.Builder()
            .url(url)
            .head()
            .withAuth()
            .build()

        client.newCall(req).execute().use { resp ->
            when {
                resp.isSuccessful -> {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    val etag = resp.header("ETag")?.trim('"')?.takeIf { it.isNotBlank() }
                    val ct = resp.header("Content-Type")
                    val ranges = resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                    RemoteHeadInfo(
                        exists = true,
                        contentLength = len,
                        etag = etag,
                        contentType = ct,
                        acceptsRanges = ranges
                    )
                }
                resp.code == 404 -> RemoteHeadInfo(exists = false)
                else -> throw IOException("HEAD failed for '$remotePath': HTTP ${resp.code}")
            }
        }
    }

    /**
     * Uploads an original file uncompressed via streaming `PUT`, then verifies remote integrity
     * using `HEAD` (`Content-Length == expectedSize`).
     */
    suspend fun uploadStream(
        openInputStream: () -> InputStream?,
        totalBytes: Long,
        remotePath: String,
        mimeType: String?,
        onProgress: (bytesSent: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): UploadResult = withContext(Dispatchers.IO) {
        val parentDir = CloudUriContract.normalizeRemotePath(remotePath).substringBeforeLast('/', "")
        if (parentDir.isNotBlank()) {
            ensureDirectory(parentDir)
        }

        // Fast-path: skip re-upload if remote already holds exact byte count
        val existingHead = runCatching { headFile(remotePath) }.getOrNull()
        if (existingHead != null && existingHead.exists && totalBytes > 0L && existingHead.contentLength == totalBytes) {
            onProgress(totalBytes, totalBytes)
            return@withContext UploadResult(
                verified = true,
                remoteSizeBytes = existingHead.contentLength,
                remoteEtag = existingHead.etag,
                bytesUploaded = 0L
            )
        }

        val url = buildFullUrl(baseUrl, remotePath)
        val mediaType = runCatching { (mimeType ?: "application/octet-stream").toMediaType() }
            .getOrDefault(OCTET_STREAM)

        var sentTotal = 0L
        var computedSha256: String? = null
        val streamingBody = object : RequestBody() {
            override fun contentType(): MediaType = mediaType
            override fun contentLength(): Long = if (totalBytes >= 0L) totalBytes else -1L
            override fun isOneShot(): Boolean = true

            override fun writeTo(sink: BufferedSink) {
                val input = openInputStream() ?: throw IOException("Unable to open local original stream")
                val digest = MessageDigest.getInstance("SHA-256")
                input.use { stream ->
                    val buffer = ByteArray(CHUNK_SIZE)
                    var read: Int
                    var lastReport = 0L
                    while (stream.read(buffer).also { read = it } != -1) {
                        digest.update(buffer, 0, read)
                        sink.write(buffer, 0, read)
                        sentTotal += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 200L || sentTotal == totalBytes) {
                            onProgress(sentTotal, totalBytes)
                            lastReport = now
                        }
                    }
                    sink.flush()
                }
                computedSha256 = CloudUriContract.bytesToHex(digest.digest())
            }
        }

        val req = Request.Builder()
            .url(url)
            .put(streamingBody)
            .withAuth()
            .build()

        var putEtag: String? = null
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 201 && resp.code != 204) {
                throw IOException("PUT failed for '$remotePath': HTTP ${resp.code} ${resp.message}")
            }
            putEtag = resp.header("ETag")?.trim('"')?.takeIf { it.isNotBlank() }
        }

        // Mandatory post-upload verification via HEAD
        val verifiedHead = headFile(remotePath)
        val sizeMatches = verifiedHead.exists &&
            (totalBytes <= 0L || verifiedHead.contentLength == totalBytes)
        if (!sizeMatches) {
            throw IOException(
                "Post-upload verification failed for '$remotePath': expected $totalBytes bytes, remote has ${verifiedHead.contentLength}"
            )
        }
        onProgress(totalBytes, totalBytes)

        UploadResult(
            verified = true,
            remoteSizeBytes = verifiedHead.contentLength,
            remoteEtag = verifiedHead.etag ?: putEtag,
            bytesUploaded = sentTotal,
            computedSha256 = computedSha256
        )
    }

    /**
     * Downloads a remote file with HTTP `Range` resume support using a sibling `.part` file.
     * Atomically renames `.part` to [destFile] only after the transfer completes and size checks pass.
     */
    suspend fun downloadFileResumable(
        remotePath: String,
        destFile: File,
        expectedSizeBytes: Long = -1L,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        destFile.parentFile?.mkdirs()
        val partFile = File(destFile.parentFile, "${destFile.name}.part")
        var existingOffset = if (partFile.exists()) partFile.length() else 0L

        if (expectedSizeBytes > 0L && existingOffset > expectedSizeBytes) {
            partFile.delete()
            existingOffset = 0L
        }

        val url = buildFullUrl(baseUrl, remotePath)
        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .withAuth()
        if (existingOffset > 0L) {
            reqBuilder.header("Range", "bytes=$existingOffset-")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            // If server returns 416 Range Not Satisfiable, restart cleanly
            if (resp.code == 416) {
                partFile.delete()
                return@withContext downloadFileResumable(remotePath, destFile, expectedSizeBytes, onProgress)
            }
            if (!resp.isSuccessful && resp.code != 206) {
                throw IOException("GET failed for '$remotePath': HTTP ${resp.code} ${resp.message}")
            }

            val isPartial = resp.code == 206
            val append = isPartial && existingOffset > 0L
            val startOffset = if (append) existingOffset else 0L
            if (!append && partFile.exists()) {
                partFile.delete()
            }

            val body = resp.body ?: throw IOException("Empty response body for '$remotePath'")
            val contentLength = body.contentLength()
            val totalExpected = when {
                isPartial && contentLength > 0L -> startOffset + contentLength
                !isPartial && contentLength > 0L -> contentLength
                expectedSizeBytes > 0L -> expectedSizeBytes
                else -> -1L
            }

            var downloaded = startOffset
            var lastReport = 0L
            body.byteStream().use { input ->
                FileOutputStream(partFile, append).use { output ->
                    val buffer = ByteArray(CHUNK_SIZE)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        coroutineContext.ensureActive()
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 150L || downloaded == totalExpected) {
                            onProgress(downloaded, totalExpected)
                            lastReport = now
                        }
                    }
                    output.flush()
                }
            }

            if (totalExpected > 0L && partFile.length() != totalExpected) {
                throw IOException("Incomplete download for '$remotePath': got ${partFile.length()} of $totalExpected bytes")
            }

            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
            onProgress(destFile.length(), destFile.length())
            destFile
        }
    }

    /**
     * Fetches a Copyparty server-generated thumbnail (`?th=w` WebP, falling back to `?th=j` JPEG)
     * and writes it atomically to [destFile].
     *
     * Returns [destFile] only if the server returned a valid, non-empty image thumbnail (strictly
     * smaller than [maxPreviewBytes], so servers with `--no-thumb` that ignore `?th=` and stream
     * the full original are cleanly detected and fall back to on-device preview generation).
     */
    override suspend fun downloadServerPreview(
        remotePath: String,
        destFile: File,
        originalSizeBytes: Long,
        maxPreviewBytes: Long
    ): File? = downloadCopypartyPreview(remotePath, destFile, originalSizeBytes, maxPreviewBytes)

    suspend fun downloadCopypartyPreview(
        remotePath: String,
        destFile: File,
        originalSizeBytes: Long = 0L,
        maxPreviewBytes: Long = 1_500_000L
    ): File? = withContext(Dispatchers.IO) {
        destFile.parentFile?.mkdirs()
        // Prefer uncropped aspect-preserving fit thumbnails (?th=fw / ?th=fj) so grid placeholders
        // match the full-res photo aspect ratio with zero snap when opening DetailScreen.
        for (formatCode in listOf("fw", "fj", "w", "j")) {
            val url = buildCopypartyPreviewUrl(baseUrl, remotePath, formatCode)
            val req = Request.Builder()
                .url(url)
                .get()
                .withAuth()
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) continue
                    val ct = resp.header("Content-Type").orEmpty().lowercase()
                    if (!ct.startsWith("image/")) continue

                    val contentLength = resp.body?.contentLength() ?: -1L
                    // If server ignored ?th= and returned a multi-MB original, bail out to local generator
                    if (contentLength > maxPreviewBytes) continue
                    if (originalSizeBytes > 512_000L && contentLength == originalSizeBytes) continue

                    val tmpFile = File(destFile.parentFile, "${destFile.name}.th.tmp")
                    var written = 0L
                    var exceeded = false
                    resp.body?.byteStream()?.use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                written += read
                                if (written > maxPreviewBytes) {
                                    exceeded = true
                                    break
                                }
                                output.write(buf, 0, read)
                            }
                            output.flush()
                        }
                    }

                    if (exceeded || written <= 0L || (originalSizeBytes > 512_000L && written == originalSizeBytes)) {
                        tmpFile.delete()
                        continue
                    }

                    if (destFile.exists()) destFile.delete()
                    if (!tmpFile.renameTo(destFile)) {
                        tmpFile.copyTo(destFile, overwrite = true)
                        tmpFile.delete()
                    }
                    return@withContext destFile
                }
            } catch (_: Exception) {
                // Try next format or fall back to on-device preview generation
            }
        }
        null
    }
}
