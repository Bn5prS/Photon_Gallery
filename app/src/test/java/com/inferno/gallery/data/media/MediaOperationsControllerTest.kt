package com.inferno.gallery.data.media

import android.content.ContentValues
import android.content.IntentSender
import android.net.FakeUri
import android.net.Uri
import android.os.Environment
import com.inferno.gallery.data.MediaUriUtils
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaOperationsControllerTest {

    private class FakeMediaStoreGateway(
        var manageMediaGranted: Boolean = false
    ) : MediaStoreGateway {
        var partitionResult = MediaUriUtils.UriActionPartition(emptyList(), emptyList(), emptyList(), emptyList())
        val updatedCalls = mutableListOf<Pair<Uri, ContentValues>>()
        val deletedUris = mutableListOf<Uri>()
        val insertedCalls = mutableListOf<Pair<Uri, ContentValues>>()
        var updateExceptionForUri: ((Uri) -> Throwable?)? = null
        var deleteExceptionForUri: ((Uri) -> Throwable?)? = null
        var displayInfo: Pair<String?, String?> = "photo.jpg" to "image/jpeg"
        var sourceBytes: ByteArray = byteArrayOf(1, 2, 3, 4)
        val writtenOutputs = mutableMapOf<String, ByteArrayOutputStream>()

        var trashRequestCalls = 0
        var deleteRequestCalls = 0
        var writeRequestCalls = 0
        var favoriteRequestCalls = 0
        var lastRequestUris: List<Uri> = emptyList()
        var lastTrashFlag: Boolean? = null
        var lastFavoriteFlag: Boolean? = null

        override fun canManageMedia(): Boolean = manageMediaGranted

        override fun partitionUris(uris: Collection<Uri>): MediaUriUtils.UriActionPartition = partitionResult

        override fun normalizeUri(uri: Uri): Uri =
            FakeUri(MediaUriUtils.normalizeUriString(uri.toString()))

        override fun update(uri: Uri, values: ContentValues): Int {
            updateExceptionForUri?.invoke(uri)?.let { throw it }
            updatedCalls.add(uri to values)
            return 1
        }

        override fun delete(uri: Uri): Int {
            deleteExceptionForUri?.invoke(uri)?.let { throw it }
            deletedUris.add(uri)
            return 1
        }

        override fun collectionUri(isVideo: Boolean): Uri =
            FakeUri(if (isVideo) "content://media/external/video/media" else "content://media/external/images/media")

        override fun insert(collectionUri: Uri, values: ContentValues): Uri {
            insertedCalls.add(collectionUri to values)
            return FakeUri("content://media/external/images/media/999")
        }

        override fun queryDisplayInfo(uri: Uri): Pair<String?, String?> = displayInfo

        override fun openInputStream(uri: Uri): InputStream = ByteArrayInputStream(sourceBytes)

        override fun openOutputStream(uri: Uri): OutputStream =
            ByteArrayOutputStream().also { writtenOutputs[uri.toString()] = it }

        override fun createTrashIntentSender(uris: List<Uri>, trashed: Boolean): IntentSender {
            trashRequestCalls++
            lastRequestUris = uris
            lastTrashFlag = trashed
            return dummyIntentSender()
        }

        override fun createDeleteIntentSender(uris: List<Uri>): IntentSender {
            deleteRequestCalls++
            lastRequestUris = uris
            return dummyIntentSender()
        }

        override fun createWriteIntentSender(uris: List<Uri>): IntentSender {
            writeRequestCalls++
            lastRequestUris = uris
            return dummyIntentSender()
        }

        override fun createFavoriteIntentSender(uris: List<Uri>, favorite: Boolean): IntentSender {
            favoriteRequestCalls++
            lastRequestUris = uris
            lastFavoriteFlag = favorite
            return dummyIntentSender()
        }

        private fun dummyIntentSender(): IntentSender {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val field = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
            val unsafe = field.get(null)
            val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
            return allocate.invoke(unsafe, IntentSender::class.java) as IntentSender
        }
    }

    @Test
    fun `trash and restore execute directly when canManageMedia is true`() {
        val gateway = FakeMediaStoreGateway(manageMediaGranted = true)
        val uri = FakeUri("content://media/external/images/media/42")
        val ghost = FakeUri("content://media/external/images/media/404")
        gateway.partitionResult = MediaUriUtils.UriActionPartition(
            mediaStoreRequestUris = listOf(uri),
            requestDbUriStrings = listOf(uri.toString()),
            directFileEntries = emptyList(),
            ghostUris = listOf(ghost)
        )
        val controller = MediaOperationsController(gateway)

        val trashRes = controller.trash(listOf(uri, ghost), trashed = true)
        assertTrue(trashRes is MediaOpResult.Completed)
        trashRes as MediaOpResult.Completed
        assertEquals(listOf(uri.toString()), trashRes.affectedUris.map { it.toString() })
        assertEquals(listOf(ghost.toString()), trashRes.dbCleanupUris)
        assertEquals(0, gateway.trashRequestCalls)
        assertEquals(1, gateway.updatedCalls.size)

        val restoreRes = controller.trash(listOf(uri), trashed = false)
        assertTrue(restoreRes is MediaOpResult.Completed)
        assertEquals(0, gateway.trashRequestCalls)
        assertEquals(2, gateway.updatedCalls.size)
    }

    @Test
    fun `trash and restore return NeedsConsent when canManageMedia is false`() {
        val gateway = FakeMediaStoreGateway(manageMediaGranted = false)
        val uri = FakeUri("content://media/external/images/media/10")
        gateway.partitionResult = MediaUriUtils.UriActionPartition(
            mediaStoreRequestUris = listOf(uri),
            requestDbUriStrings = listOf(uri.toString()),
            directFileEntries = emptyList(),
            ghostUris = emptyList()
        )
        val controller = MediaOperationsController(gateway)

        val trashRes = controller.trash(listOf(uri), trashed = true)
        assertTrue(trashRes is MediaOpResult.NeedsConsent)
        assertEquals(1, gateway.trashRequestCalls)
        assertEquals(true, gateway.lastTrashFlag)
        assertEquals(listOf(uri.toString()), gateway.lastRequestUris.map { it.toString() })

        val restoreRes = controller.trash(listOf(uri), trashed = false)
        assertTrue(restoreRes is MediaOpResult.NeedsConsent)
        assertEquals(2, gateway.trashRequestCalls)
        assertEquals(false, gateway.lastTrashFlag)
    }

    @Test
    fun `trash falls back to NeedsConsent when SecurityException occurs despite canManageMedia`() {
        val gateway = FakeMediaStoreGateway(manageMediaGranted = true)
        val okUri = FakeUri("content://media/external/images/media/1")
        val restrictedUri = FakeUri("content://media/external/images/media/2")
        gateway.partitionResult = MediaUriUtils.UriActionPartition(
            mediaStoreRequestUris = listOf(okUri, restrictedUri),
            requestDbUriStrings = listOf(okUri.toString(), restrictedUri.toString()),
            directFileEntries = emptyList(),
            ghostUris = emptyList()
        )
        gateway.updateExceptionForUri = { u ->
            if (u.toString() == restrictedUri.toString()) SecurityException("denied") else null
        }
        val controller = MediaOperationsController(gateway)

        val res = controller.trash(listOf(okUri, restrictedUri), trashed = true)
        assertTrue(res is MediaOpResult.NeedsConsent)
        res as MediaOpResult.NeedsConsent
        assertEquals(listOf(restrictedUri.toString()), res.pendingUris.map { it.toString() })
        assertEquals(1, gateway.trashRequestCalls)
    }

    @Test
    fun `deletePermanently handles direct File rows, canManageMedia fast path, and NeedsConsent fallback`() {
        val gateway = FakeMediaStoreGateway(manageMediaGranted = true)
        val canonical = FakeUri("content://media/external/images/media/7")
        val filesUri = FakeUri("content://media/external/file/9")
        val origDirect = FakeUri("content://media/external_primary/images/media/9")
        val ghost = FakeUri("content://media/external/images/media/88")
        gateway.partitionResult = MediaUriUtils.UriActionPartition(
            mediaStoreRequestUris = listOf(canonical),
            requestDbUriStrings = listOf(canonical.toString()),
            directFileEntries = listOf(MediaUriUtils.DirectMediaEntry(origDirect, filesUri, "/tmp/ignored.jpg")),
            ghostUris = listOf(ghost)
        )
        val controller = MediaOperationsController(gateway)

        val directRes = controller.deletePermanently(listOf(canonical, origDirect, ghost))
        assertTrue(directRes is MediaOpResult.Completed)
        directRes as MediaOpResult.Completed
        assertEquals(listOf(canonical.toString()), directRes.affectedUris.map { it.toString() })
        assertTrue(ghost.toString() in directRes.dbCleanupUris)
        assertTrue(filesUri.toString() in directRes.dbCleanupUris)
        assertEquals(listOf(filesUri.toString(), canonical.toString()), gateway.deletedUris.map { it.toString() })
        assertEquals(0, gateway.deleteRequestCalls)

        gateway.manageMediaGranted = false
        val consentRes = controller.deletePermanently(listOf(canonical))
        assertTrue(consentRes is MediaOpResult.NeedsConsent)
        assertEquals(1, gateway.deleteRequestCalls)
        assertEquals(listOf(canonical.toString()), gateway.lastRequestUris.map { it.toString() })

        gateway.manageMediaGranted = true
        gateway.deleteExceptionForUri = { u ->
            if (u.toString() == canonical.toString()) SecurityException("denied") else null
        }
        val fallbackRes = controller.deletePermanently(listOf(canonical))
        assertTrue(fallbackRes is MediaOpResult.NeedsConsent)
        assertEquals(2, gateway.deleteRequestCalls)
    }

    @Test
    fun `setFavorite and requestWrite respect canManageMedia and fall back to system requests`() {
        val gateway = FakeMediaStoreGateway(manageMediaGranted = true)
        val uri = FakeUri("content://media/external/images/media/12")
        gateway.partitionResult = MediaUriUtils.UriActionPartition(
            mediaStoreRequestUris = listOf(uri),
            requestDbUriStrings = listOf(uri.toString()),
            directFileEntries = emptyList(),
            ghostUris = emptyList()
        )
        val controller = MediaOperationsController(gateway)

        assertTrue(controller.setFavorite(listOf(uri), true) is MediaOpResult.Completed)
        assertTrue(controller.requestWrite(listOf(uri)) is MediaOpResult.Completed)
        assertEquals(0, gateway.favoriteRequestCalls)
        assertEquals(0, gateway.writeRequestCalls)

        gateway.manageMediaGranted = false
        val favConsent = controller.setFavorite(listOf(uri), false)
        assertTrue(favConsent is MediaOpResult.NeedsConsent)
        assertEquals(1, gateway.favoriteRequestCalls)
        assertEquals(false, gateway.lastFavoriteFlag)

        val writeConsent = controller.requestWrite(listOf(uri))
        assertTrue(writeConsent is MediaOpResult.NeedsConsent)
        assertEquals(1, gateway.writeRequestCalls)
    }

    @Test
    fun `rename and move fall back to write request on SecurityException`() {
        val gateway = FakeMediaStoreGateway(manageMediaGranted = false)
        val uri = FakeUri("content://media/external_primary/images/media/55")
        val controller = MediaOperationsController(gateway)

        val renameOk = controller.rename(uri, "sunset.jpg")
        assertTrue(renameOk is MediaOpResult.Completed)
        assertEquals("content://media/external/images/media/55", gateway.updatedCalls.last().first.toString())

        gateway.updateExceptionForUri = { SecurityException("not owner") }
        val renameConsent = controller.rename(uri, "sunset.jpg")
        assertTrue(renameConsent is MediaOpResult.NeedsConsent)
        assertEquals(1, gateway.writeRequestCalls)

        val moveConsent = controller.move(listOf(uri), "Pictures/Vacation/")
        assertTrue(moveConsent is MediaOpResult.NeedsConsent)
        assertEquals(2, gateway.writeRequestCalls)
    }

    @Test
    fun `copy streams bytes into MediaStore insert and clears IS_PENDING`() {
        val gateway = FakeMediaStoreGateway(manageMediaGranted = false)
        val src = FakeUri("content://media/external/images/media/77")
        val payload = byteArrayOf(10, 20, 30, 40, 50)
        gateway.sourceBytes = payload
        val controller = MediaOperationsController(gateway)

        val res = controller.copy(listOf(src), "Pictures/Exports")
        assertTrue(res is MediaOpResult.Completed)
        res as MediaOpResult.Completed
        assertEquals(1, res.affectedUris.size)
        assertEquals(1, gateway.insertedCalls.size)
        assertEquals(1, gateway.updatedCalls.size)
        assertArrayEquals(payload, gateway.writtenOutputs[res.affectedUris.first().toString()]?.toByteArray())
    }

    @Test
    fun `normalizeRelativePath and albumRelativePath format paths consistently`() {
        assertEquals("Pictures/Trips/", MediaOperationsController.normalizeRelativePath("Pictures/Trips"))
        assertEquals("DCIM/Camera/", MediaOperationsController.normalizeRelativePath("/DCIM/Camera/"))
        assertEquals(
            "${Environment.DIRECTORY_PICTURES}/Wallpapers",
            MediaOperationsController.albumRelativePath("Wallpapers")
        )
    }
}
