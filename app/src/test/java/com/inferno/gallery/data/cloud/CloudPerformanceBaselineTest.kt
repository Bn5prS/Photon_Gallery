package com.inferno.gallery.data.cloud

import java.io.ByteArrayInputStream
import java.security.MessageDigest
import kotlin.system.measureNanoTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deterministic JVM performance benchmark suite for Photon Gallery's Cloud Sync engine.
 * Models a realistic 5,000-photo Copyparty library (~2.2 MB PROPFIND XML response).
 */
class CloudPerformanceBaselineTest {

    private fun buildRealisticPropfindXml(itemCount: Int): String {
        val sb = StringBuilder(itemCount * 460)
        sb.append("""<?xml version="1.0" encoding="utf-8"?><D:multistatus xmlns:D="DAV:">""")
        sb.append(
            """<D:response><D:href>/louis/Pixel%209%20Pro/Camera/</D:href>""" +
                """<D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype>""" +
                """<D:displayname>Camera</D:displayname></D:prop>""" +
                """<D:status>HTTP/1.1 200 OK</D:status></D:propstat></D:response>"""
        )
        for (i in 0 until itemCount) {
            val day = (i % 28) + 1
            val hour = i % 24
            val min = i % 60
            val sec = (i * 7) % 60
            val name = "PXL_202611%02d_%02d%02d%02d%03d.jpg".format(day, hour, min, sec, i % 1000)
            val size = 3_500_000L + (i * 1024L)
            sb.append("<D:response>")
            sb.append("<D:href>/louis/Pixel%209%20Pro/Camera/").append(name).append("</D:href>")
            sb.append("<D:propstat><D:prop>")
            sb.append("<D:displayname>").append(name).append("</D:displayname>")
            sb.append("<D:getcontentlength>").append(size).append("</D:getcontentlength>")
            sb.append("<D:getcontenttype>image/jpeg</D:getcontenttype>")
            sb.append("<D:getetag>\"etag-").append(i).append("\"</D:getetag>")
            sb.append("<D:getlastmodified>Mon, %02d Nov 2026 %02d:%02d:%02d GMT</D:getlastmodified>".format(day, hour, min, sec))
            sb.append("<D:resourcetype/>")
            sb.append("</D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat>")
            sb.append("</D:response>")
        }
        sb.append("</D:multistatus>")
        return sb.toString()
    }

    @Test
    fun benchmarkCloudEngineCoreOperations() {
        val itemCount = 5_000
        val xml = buildRealisticPropfindXml(itemCount)

        // Warmup JVM JIT
        WebDavXmlParser.parseMultiStatus(buildRealisticPropfindXml(200))

        // 1. WebDAV PROPFIND XML parsing (5,000 items, ~2.2 MB)
        var parsedCount = 0
        val parseRuns = 3
        var parseTotalNs = 0L
        var parsedResources: List<WebDavResource> = emptyList()
        repeat(parseRuns) {
            val ns = measureNanoTime {
                parsedResources = WebDavXmlParser.parseMultiStatus(xml)
                parsedCount = parsedResources.size
            }
            parseTotalNs += ns
        }
        val parseAvgMs = (parseTotalNs / parseRuns) / 1_000_000.0
        assertEquals(itemCount + 1, parsedCount)

        // 2. Path normalization + deterministic cloudId + syntheticMediaId + album inference (5,000 items)
        val fileResources = parsedResources.filter { !it.isCollection }
        val baseDir = "/louis/Pixel 9 Pro"
        val idTotalNs = measureNanoTime {
            var checksum = 0L
            for (res in fileResources) {
                val norm = CloudUriContract.normalizeRemotePath(res.decodedPath)
                val cid = CloudUriContract.cloudIdForRemotePath(norm)
                val syn = CloudUriContract.syntheticMediaIdFor(cid)
                val album = CloudUriContract.inferAlbumNameFromRemotePath(baseDir, norm)
                checksum += syn + album.length
            }
            assertTrue(checksum != 0L)
        }
        val idMs = idTotalNs / 1_000_000.0

        // 3. Preview quality search encode count & time (500 photos simulated)
        var totalEncodes = 0
        val qualityNs = measureNanoTime {
            for (i in 0 until 500) {
                val complexityFactor = 1200 + (i % 800)
                val (_, bytes) = PreviewQualityPlanner.searchQualityForTargetSize(
                    targetBytes = 100 * 1024,
                    encodeAtQuality = { q ->
                        totalEncodes++
                        // Simulated non-linear WebP size curve
                        val sz = ((q * q * complexityFactor) / 50).coerceAtLeast(8_000)
                        ByteArray(sz)
                    }
                )
                assertTrue(bytes.isNotEmpty())
            }
        }
        val qualityMs = qualityNs / 1_000_000.0
        val avgEncodesPerPhoto = totalEncodes / 500.0

        // 4. Storage optimization policy evaluation (5,000 items)
        val settings = CloudSettings(enabled = true, retentionDays = 30)
        val nowSec = 1_800_000_000L
        val sampleEntities = fileResources.mapIndexed { idx, res ->
            val cid = CloudUriContract.cloudIdForRemotePath(res.decodedPath)
            CloudMediaEntity(
                cloudId = cid,
                localMediaId = (idx + 1).toLong(),
                syntheticMediaId = CloudUriContract.syntheticMediaIdFor(cid),
                remotePath = res.decodedPath,
                bucketName = "Camera",
                fileName = res.displayName,
                sizeBytes = res.contentLength,
                dateAdded = nowSec - ((idx % 120) * 86_400L),
                syncState = CloudSyncState.SYNCED.name
            )
        }
        var eligible = 0
        val policyNs = measureNanoTime {
            for (e in sampleEntities) {
                if (StorageOptimizationPolicy.evaluateCandidate(e, null, settings, nowSec, true) == OffloadEligibility.ELIGIBLE) {
                    eligible++
                }
            }
        }
        val policyMs = policyNs / 1_000_000.0
        assertTrue(eligible > 0)

        // 5. SHA-256 streaming over 10 MB payload (single-pass during upload vs previous two-pass)
        val payload = ByteArray(10 * 1024 * 1024) { (it * 31).toByte() }
        val singlePassNs = measureNanoTime {
            val md = MessageDigest.getInstance("SHA-256")
            var uploaded = 0L
            ByteArrayInputStream(payload).use { inp ->
                val buf = ByteArray(64 * 1024)
                var r: Int
                while (inp.read(buf).also { r = it } != -1) {
                    md.update(buf, 0, r)
                    uploaded += r
                }
            }
            val hex = CloudUriContract.bytesToHex(md.digest())
            assertEquals(64, hex.length)
            assertEquals(payload.size.toLong(), uploaded)
        }
        val singlePassMs = singlePassNs / 1_000_000.0

        println("================ CLOUD PERFORMANCE BENCHMARK ================")
        println("XML_PARSE_5000_MS=%.2f (xmlSize=%.2f MB)".format(parseAvgMs, xml.length / (1024.0 * 1024.0)))
        println("PATH_AND_ID_5000_MS=%.2f".format(idMs))
        println("PREVIEW_QUALITY_500_MS=%.2f (avgEncodesPerPhoto=%.2f, totalEncodes=%d)".format(qualityMs, avgEncodesPerPhoto, totalEncodes))
        println("STORAGE_POLICY_5000_MS=%.2f (eligible=%d)".format(policyMs, eligible))
        println("SHA256_SINGLEPASS_10MB_MS=%.2f".format(singlePassMs))
        println("=============================================================")
    }
}
