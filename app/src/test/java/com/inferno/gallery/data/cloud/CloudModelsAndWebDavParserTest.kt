package com.inferno.gallery.data.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudModelsAndWebDavParserTest {

    @Test
    fun `syntheticMediaIdFor is always negative and deterministic`() {
        val id1 = CloudUriContract.cloudIdForRemotePath("/Photos/Camera/IMG_20260101.jpg")
        val id2 = CloudUriContract.cloudIdForRemotePath("//Photos//Camera/IMG_20260101.jpg")
        assertEquals(id1, id2)

        val mediaId1 = CloudUriContract.syntheticMediaIdFor(id1)
        val mediaId2 = CloudUriContract.syntheticMediaIdFor(id2)
        assertEquals(mediaId1, mediaId2)
        assertTrue("Synthetic ID must be <= -1000L", CloudUriContract.isSyntheticMediaId(mediaId1))

        val otherId = CloudUriContract.cloudIdForRemotePath("/Photos/Camera/IMG_20260102.jpg")
        assertNotEquals(mediaId1, CloudUriContract.syntheticMediaIdFor(otherId))
    }

    @Test
    fun `cloud URI round-trip extracts exact cloudId`() {
        val cloudId = "abcdef0123456789"
        val uri = CloudUriContract.buildUriString(cloudId)
        assertTrue(CloudUriContract.isCloudUri(uri))
        assertEquals(cloudId, CloudUriContract.extractCloudId(uri))
        assertFalse(CloudUriContract.isCloudUri("content://media/external/images/media/42"))
        assertNull(CloudUriContract.extractCloudId("content://media/external/images/media/42"))
    }

    @Test
    fun `buildFullUrl encodes spaces and special characters per segment`() {
        val url = WebDavClient.buildFullUrl(
            "https://files.example.com/dav/",
            "/Photos/Summer Vacation/IMG+001 (1).jpg"
        )
        assertEquals(
            "https://files.example.com/dav/Photos/Summer%20Vacation/IMG%2B001%20%281%29.jpg",
            url
        )

        val previewUrl = WebDavClient.buildCopypartyPreviewUrl(
            "https://files.example.com/dav/",
            "/Photos/Summer Vacation/IMG+001 (1).jpg",
            "w"
        )
        assertEquals(
            "https://files.example.com/dav/Photos/Summer%20Vacation/IMG%2B001%20%281%29.jpg?th=w",
            previewUrl
        )
    }

    @Test
    fun `resolveAlbumRemoteFilePath maps each album to its own folder or custom override`() {
        // Default: <baseDir>/<bucketName>/<fileName>
        assertEquals(
            "/Photos/Camera/IMG_001.jpg",
            CloudUriContract.resolveAlbumRemoteFilePath("/Photos", "Camera", "IMG_001.jpg", null)
        )
        assertEquals(
            "/Photos/Screenshots/shot.png",
            CloudUriContract.resolveAlbumRemoteFilePath("/Photos", "Screenshots", "shot.png", "")
        )
        // Relative custom folder under baseDir
        assertEquals(
            "/Photos/PhoneShots/shot.png",
            CloudUriContract.resolveAlbumRemoteFilePath("/Photos", "Screenshots", "shot.png", "PhoneShots")
        )
        // Absolute custom folder override
        assertEquals(
            "/Archive/WhatsApp/IMG_002.jpg",
            CloudUriContract.resolveAlbumRemoteFilePath("/Photos", "WhatsApp Images", "IMG_002.jpg", "/Archive/WhatsApp/")
        )
        // Base dir already ends with the album name -> do NOT duplicate /Camera/Camera
        assertEquals(
            "/louis/Pixel 9 Pro/Camera/PXL_20261207.jpg",
            CloudUriContract.resolveAlbumRemoteFilePath("/louis/Pixel 9 Pro/Camera/", "Camera", "PXL_20261207.jpg", null)
        )
        // Inferring album name for direct children of /louis/Pixel 9 Pro/Camera/ -> "Camera" (not "Cloud")
        assertEquals(
            "Camera",
            CloudUriContract.inferAlbumNameFromRemotePath("/louis/Pixel 9 Pro/Camera/", "/louis/Pixel 9 Pro/Camera/PXL_20261207.jpg")
        )
        assertEquals(
            "Screenshots",
            CloudUriContract.inferAlbumNameFromRemotePath("/Photos/", "/Photos/Screenshots/shot.png")
        )
    }

    @Test
    fun `CloudProgressEstimator calculates byte and item ETAs and formats cleanly`() {
        // 50 MB transferred out of 100 MB in 10 seconds -> 10s left
        val byteEta = CloudProgressEstimator.estimateRemainingSeconds(
            completedCount = 5,
            totalCount = 10,
            bytesTransferred = 50_000_000L,
            totalBytes = 100_000_000L,
            elapsedMs = 10_000L
        )
        assertEquals(10L, byteEta)
        assertEquals("10s left", CloudProgressEstimator.formatEta(byteEta))

        // Item-rate ETA when totalBytes == 0 (preview downloads): 20/100 done in 20s -> 80s left
        val itemEta = CloudProgressEstimator.estimateRemainingSeconds(
            completedCount = 20,
            totalCount = 100,
            bytesTransferred = 0L,
            totalBytes = 0L,
            elapsedMs = 20_000L
        )
        assertEquals(80L, itemEta)
        assertEquals("1m 20s left", CloudProgressEstimator.formatEta(itemEta))
        assertEquals("< 10s left", CloudProgressEstimator.formatEta(5L))
        assertEquals("1h 5m left", CloudProgressEstimator.formatEta(3900L))
    }

    @Test
    fun `MediaQueryBuilder restricts only homepage to homepageAlbums while keeping other albums intact`() {
        val homeQc = com.inferno.gallery.data.MediaQueryBuilder.buildMediaConditions(
            bucket = null,
            filterIndex = 0,
            homepageAlbums = setOf("Camera")
        )
        assertTrue(homeQc.conditions.any { it.contains("cm.bucketName IN (?)") })
        assertTrue(homeQc.args.contains("Camera"))

        // Opening a specific album like "WhatsApp Images" in Albums tab must NOT be blocked by homepageAlbums
        val albumQc = com.inferno.gallery.data.MediaQueryBuilder.buildMediaConditions(
            bucket = "WhatsApp Images",
            filterIndex = 0,
            homepageAlbums = setOf("Camera")
        )
        assertFalse(albumQc.conditions.any { it.contains("cm.bucketName IN") })
        assertTrue(albumQc.args.contains("WhatsApp Images"))
    }

    @Test
    fun `WebDavXmlParser parses Copyparty multistatus response`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <D:multistatus xmlns:D="DAV:">
              <D:response>
                <D:href>/Photos/Camera/</D:href>
                <D:propstat>
                  <D:prop>
                    <D:resourcetype><D:collection/></D:resourcetype>
                    <D:displayname>Camera</D:displayname>
                  </D:prop>
                  <D:status>HTTP/1.1 200 OK</D:status>
                </D:propstat>
              </D:response>
              <D:response>
                <D:href>/Photos/Camera/Summer%20Trip%2B1.jpg</D:href>
                <D:propstat>
                  <D:prop>
                    <D:displayname>Summer Trip+1.jpg</D:displayname>
                    <D:getcontentlength>4512345</D:getcontentlength>
                    <D:getcontenttype>image/jpeg</D:getcontenttype>
                    <D:getetag>"abc123etag"</D:getetag>
                    <D:getlastmodified>Mon, 07 Dec 2026 07:00:00 GMT</D:getlastmodified>
                    <D:resourcetype/>
                  </D:prop>
                  <D:status>HTTP/1.1 200 OK</D:status>
                </D:propstat>
              </D:response>
            </D:multistatus>
        """.trimIndent()

        val entries = WebDavXmlParser.parseMultiStatus(xml)
        assertEquals(2, entries.size)

        val dir = entries[0]
        assertTrue(dir.isCollection)
        assertEquals("Camera", dir.displayName)
        assertEquals("/Photos/Camera/", dir.decodedPath)

        val file = entries[1]
        assertFalse(file.isCollection)
        assertEquals("Summer Trip+1.jpg", file.displayName)
        assertEquals("/Photos/Camera/Summer Trip+1.jpg", file.decodedPath)
        assertEquals(4512345L, file.contentLength)
        assertEquals("abc123etag", file.etag)
        assertEquals("image/jpeg", file.contentType)
        assertTrue(file.lastModifiedEpochSec > 1700000000L)
    }
}
