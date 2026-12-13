package com.inferno.gallery.data.cloud

import android.content.Context
import com.inferno.gallery.data.db.DatabaseProvider
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class IndexBundleSummary(
    val entriesProcessed: Int,
    val previewsIncluded: Int
)

/**
 * Pure JSON codec for the portable preview library + metadata index bundle.
 * Designed so desktop preprocessing scripts can generate a ZIP containing `index.json`
 * and `previews/<cloudId>.webp` for instant bulk import on Android.
 */
object CloudIndexJsonCodec {
    const val SCHEMA_VERSION = 1

    fun encodeIndex(items: List<CloudMediaEntity>): String {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("exportedAtMs", System.currentTimeMillis())

        val arr = JSONArray()
        for (item in items) {
            val obj = JSONObject()
            obj.put("cloudId", item.cloudId)
            obj.put("remotePath", item.remotePath)
            obj.put("bucketName", item.bucketName)
            obj.put("fileName", item.fileName)
            item.mimeType?.let { obj.put("mimeType", it) }
            obj.put("isVideo", item.isVideo)
            item.durationMs?.let { obj.put("durationMs", it) }
            obj.put("sizeBytes", item.sizeBytes)
            obj.put("dateAdded", item.dateAdded)
            obj.put("dateModified", item.dateModified)
            item.sha256?.let { obj.put("sha256", it) }
            item.remoteEtag?.let { obj.put("remoteEtag", it) }
            item.remoteSizeBytes?.let { obj.put("remoteSizeBytes", it) }
            obj.put("isPinned", item.isPinned)
            item.latitude?.let { obj.put("latitude", it) }
            item.longitude?.let { obj.put("longitude", it) }
            item.width?.let { obj.put("width", it) }
            item.height?.let { obj.put("height", it) }
            if (!item.previewPath.isNullOrBlank()) {
                obj.put("previewFile", "${item.cloudId}.webp")
            }
            arr.put(obj)
        }
        root.put("items", arr)
        return root.toString(2)
    }

    fun decodeIndex(json: String): List<CloudMediaEntity> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("items") ?: return emptyList()
        val result = ArrayList<CloudMediaEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val remotePath = CloudUriContract.normalizeRemotePath(obj.optString("remotePath", ""))
            if (remotePath == "/") continue
            val cloudId = obj.optString("cloudId", "").ifBlank {
                CloudUriContract.cloudIdForRemotePath(remotePath)
            }
            val fileName = obj.optString("fileName", "").ifBlank {
                remotePath.substringAfterLast('/')
            }
            val bucketName = obj.optString("bucketName", "").ifBlank { "Cloud" }
            val sizeBytes = obj.optLong("sizeBytes", 0L)
            result.add(
                CloudMediaEntity(
                    cloudId = cloudId,
                    localMediaId = null,
                    syntheticMediaId = CloudUriContract.syntheticMediaIdFor(cloudId),
                    remotePath = remotePath,
                    bucketName = bucketName,
                    fileName = fileName,
                    mimeType = obj.optString("mimeType", "").takeIf { it.isNotBlank() },
                    isVideo = obj.optBoolean("isVideo", false),
                    durationMs = if (obj.has("durationMs") && !obj.isNull("durationMs")) obj.optLong("durationMs") else null,
                    sizeBytes = sizeBytes,
                    dateAdded = obj.optLong("dateAdded", System.currentTimeMillis() / 1000L),
                    dateModified = obj.optLong("dateModified", System.currentTimeMillis() / 1000L),
                    sha256 = obj.optString("sha256", "").takeIf { it.isNotBlank() },
                    remoteEtag = obj.optString("remoteEtag", "").takeIf { it.isNotBlank() },
                    remoteSizeBytes = if (obj.has("remoteSizeBytes") && !obj.isNull("remoteSizeBytes")) obj.optLong("remoteSizeBytes") else sizeBytes,
                    previewPath = obj.optString("previewFile", "").takeIf { it.isNotBlank() },
                    syncState = CloudSyncState.REMOTE_ONLY.name,
                    isPinned = obj.optBoolean("isPinned", false),
                    latitude = if (obj.has("latitude") && !obj.isNull("latitude")) obj.optDouble("latitude") else null,
                    longitude = if (obj.has("longitude") && !obj.isNull("longitude")) obj.optDouble("longitude") else null,
                    width = if (obj.has("width") && !obj.isNull("width")) obj.optInt("width") else null,
                    height = if (obj.has("height") && !obj.isNull("height")) obj.optInt("height") else null
                )
            )
        }
        return result
    }
}

/**
 * Exports and imports the persistent WebP preview library and metadata index as a portable ZIP bundle.
 */
class CloudIndexTransferManager(private val appContext: Context) {

    private val db get() = DatabaseProvider.getDatabase(appContext)
    private val previewGenerator by lazy { PreviewGenerator(appContext) }

    suspend fun exportBundle(outputStream: OutputStream): IndexBundleSummary = withContext(Dispatchers.IO) {
        val items = db.cloudMediaDao().getAll()
        val indexJson = CloudIndexJsonCodec.encodeIndex(items)
        var previewsCount = 0

        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            zos.putNextEntry(ZipEntry("index.json"))
            zos.write(indexJson.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()

            for (item in items) {
                val p = item.previewPath ?: continue
                val file = File(p)
                if (!file.exists() || !file.isFile || file.length() == 0L) continue
                zos.putNextEntry(ZipEntry("previews/${item.cloudId}.webp"))
                FileInputStream(file).use { fis -> fis.copyTo(zos) }
                zos.closeEntry()
                previewsCount++
            }
        }
        IndexBundleSummary(entriesProcessed = items.size, previewsIncluded = previewsCount)
    }

    suspend fun importBundle(inputStream: InputStream): IndexBundleSummary = withContext(Dispatchers.IO) {
        val previewsDir = previewGenerator.previewsDir
        var indexJson: String? = null
        val extractedPreviews = HashMap<String, File>()

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.replace('\\', '/')
                    // Guard against Zip Slip path traversal
                    if (!name.contains("..")) {
                        if (name == "index.json") {
                            indexJson = zis.readBytes().toString(StandardCharsets.UTF_8)
                        } else if (name.startsWith("previews/") && name.endsWith(".webp")) {
                            val fileName = name.substringAfterLast('/')
                            if (fileName.isNotBlank() && !fileName.contains('/')) {
                                val outFile = File(previewsDir, fileName)
                                FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                                extractedPreviews[fileName] = outFile
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val parsed = indexJson?.let { CloudIndexJsonCodec.decodeIndex(it) } ?: emptyList()
        if (parsed.isEmpty()) {
            return@withContext IndexBundleSummary(0, extractedPreviews.size)
        }

        val localMedia = db.mediaDao().getAllMedia().filter { !CloudUriContract.isSyntheticMediaId(it.id) }
        val localByHash = localMedia.mapNotNull { m -> m.fileHash?.let { it to m } }.toMap()
        val localByKey = localMedia.associateBy { "${it.bucketName.lowercase()}|${it.name.lowercase()}|${it.size}" }

        var processed = 0
        for (item in parsed) {
            val previewFileName = item.previewPath ?: "${item.cloudId}.webp"
            val previewFile = extractedPreviews[previewFileName]
                ?: File(previewsDir, previewFileName).takeIf { it.exists() && it.length() > 0L }

            val localMatch = item.sha256?.let { localByHash[it] }
                ?: localByKey["${item.bucketName.lowercase()}|${item.fileName.lowercase()}|${item.sizeBytes}"]

            val finalEntity = item.copy(
                localMediaId = localMatch?.id,
                previewPath = previewFile?.absolutePath,
                previewSizeBytes = previewFile?.length() ?: 0L,
                syncState = if (localMatch != null) CloudSyncState.SYNCED.name else CloudSyncState.REMOTE_ONLY.name,
                lastSyncedAt = System.currentTimeMillis()
            )
            db.cloudMediaDao().upsert(finalEntity)
            if (localMatch == null) {
                db.mediaDao().insert(StorageOptimizer.buildSyntheticCoreMedia(finalEntity))
            }
            processed++
        }

        IndexBundleSummary(entriesProcessed = processed, previewsIncluded = extractedPreviews.size)
    }
}
