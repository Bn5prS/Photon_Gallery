package com.inferno.gallery.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "core_media",
    indices = [
        Index(value = ["dateAdded", "id"]),
        Index(value = ["bucketName", "dateAdded", "id"]),
        Index(value = ["uriString"]),
        Index(value = ["filePath"]),
        Index(value = ["isVideo", "bucketName"])
    ]
)
data class CoreMediaEntity(
    @PrimaryKey val id: Long,
    val uriString: String,
    val filePath: String,
    val bucketName: String,
    val dateAdded: Long,
    val dateModified: Long,
    val size: Long,
    val name: String,
    val mimeType: String?,
    val isVideo: Boolean,
    val durationMs: Long?,
    @ColumnInfo(name = "is_indexed_ocr") val isIndexedOcr: Boolean = false,
    @ColumnInfo(name = "is_indexed_faces") val isIndexedFaces: Boolean = false,
    val pHash: Long? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val fileHash: String? = null,
    // Deprecated, no longer populated or used by the app.
    // Kept to avoid complex Room DB table-recreation migrations.
    val faceFocalX: Float? = null,
    val faceFocalY: Float? = null,
    val trashedAt: Long = 0L
) {
    /** False once the file content was edited. Moving or renaming keeps both values. */
    fun isSameVersion(dateModified: Long, size: Long): Boolean =
        this.dateModified == dateModified && this.size == size
}

typealias MediaEntity = CoreMediaEntity



// NOTE: ImageFtsEntity / @Fts5 are intentionally absent.
// The image_fts FTS5 virtual table is created via raw SQL in DatabaseProvider's
// RoomDatabase.Callback.onCreate() hook, bypassing Room's KSP annotation processor
// which has a KSP 2.2.x incompatibility with @Fts5. All FTS reads/writes go through
// DatabaseProvider.insertFtsRow() and DatabaseProvider.searchFts() using openHelper directly.



data class BucketMetadata(
    val bucketName: String,
    val itemCount: Int,
    val totalSizeBytes: Long,
    val maxDate: Long,
    val coverUriString: String?,
    val isVideo: Boolean?,
    val sampleFilePath: String? = null
)

data class MediaPathEntry(
    val bucketName: String,
    val filePath: String,
    val uriString: String,
    val dateAdded: Long,
    val size: Long,
    val isVideo: Boolean
)

data class MediaAggregateStats(
    val itemCount: Int,
    val totalSizeBytes: Long,
    val maxDate: Long,
    val coverUriString: String?
)

data class BucketInfo(
    val bucketName: String,
    val itemCount: Int,
    val representativeUri: String
)

data class BucketImageCount(
    val bucketName: String,
    val photoCount: Int
)



@Entity(tableName = "geocoded_locations")
data class GeocodedLocation(
    @PrimaryKey val mediaId: Long,
    val placeName: String,
    val adminArea: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "photo_spheres")
data class PhotoSphereEntity(
    @PrimaryKey val mediaId: Long,
    val isSphere: Boolean
)

data class SphereCandidate(
    val id: Long,
    val filePath: String,
    val uriString: String
)

// CoreMediaProjection: thin projection returned by the paging DAO query (SELECT cm.*).
// All fields map directly to core_media columns.
data class CoreMediaProjection(
    val id: Long,
    val uriString: String,
    val filePath: String,
    val bucketName: String,
    val dateAdded: Long,
    val dateModified: Long,
    val size: Long,
    val name: String,
    val mimeType: String?,
    val isVideo: Boolean,
    val durationMs: Long?,
    @ColumnInfo(name = "is_indexed_ocr") val isIndexedOcr: Boolean = false,
    val pHash: Long? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Entity(
    tableName = "document_classifications",
    primaryKeys = ["mediaId", "category"],
    indices = [
        Index(value = ["category"]),
        Index(value = ["mediaId"])
    ]
)
data class DocumentClassificationEntity(
    val mediaId: Long,
    val category: String
)

/**
 * Persists serialized OCR line/word bounding geometry per indexed media item so fullscreen text
 * selection and search-term highlight overlays open immediately without re-running PP-OCRv5.
 */
@Entity(tableName = "ocr_layouts")
data class OcrLayoutEntity(
    @PrimaryKey val mediaId: Long,
    val dateModified: Long,
    val imageWidth: Int,
    val imageHeight: Int,
    val layoutBlob: ByteArray,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OcrLayoutEntity) return false
        return mediaId == other.mediaId &&
            dateModified == other.dateModified &&
            imageWidth == other.imageWidth &&
            imageHeight == other.imageHeight &&
            updatedAtMs == other.updatedAtMs &&
            layoutBlob.contentEquals(other.layoutBlob)
    }

    override fun hashCode(): Int {
        var result = mediaId.hashCode()
        result = 31 * result + dateModified.hashCode()
        result = 31 * result + imageWidth
        result = 31 * result + imageHeight
        result = 31 * result + layoutBlob.contentHashCode()
        result = 31 * result + updatedAtMs.hashCode()
        return result
    }
}

