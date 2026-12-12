package com.inferno.gallery.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import com.inferno.gallery.data.ExcludedFolderMatcher
import com.inferno.gallery.data.ExcludedPathRule
import kotlinx.coroutines.flow.Flow

@Dao
interface PlacesDao {
    @Query("SELECT mediaId FROM geocoded_locations")
    suspend fun getAllGeocodedMediaIds(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGeocodedLocations(locations: List<GeocodedLocation>)

    @Query(
        """
        SELECT gl.placeName as bucketName, 
               COUNT(DISTINCT gl.mediaId) as itemCount, 
               MAX(cm2.uriString) as representativeUri 
        FROM geocoded_locations gl
        INNER JOIN core_media cm2 ON gl.mediaId = cm2.id
        WHERE cm2.bucketName != 'Trash'
          AND cm2.uriString NOT IN (SELECT originalUri FROM vault_media)
          AND cm2.filePath NOT IN (SELECT originalPath FROM vault_media)
          AND gl.placeName IS NOT NULL AND gl.placeName != ''
        GROUP BY gl.placeName
        ORDER BY itemCount DESC
    """
    )
    fun observePlaceClusters(): Flow<List<BucketInfo>>

    @RawQuery(observedEntities = [GeocodedLocation::class, CoreMediaEntity::class, VaultMediaEntity::class])
    fun observePlaceClustersRaw(query: SupportSQLiteQuery): Flow<List<BucketInfo>>

    @Query("SELECT * FROM geocoded_locations WHERE placeName IS NOT NULL AND placeName != ''")
    fun observeAllGeocodedLocations(): Flow<List<GeocodedLocation>>
}

object PlaceClusterQueryBuilder {
    private const val SQL_IN_CHUNK_SIZE = 400

    fun buildPlaceClustersQuery(
        excludedFolders: Set<String>,
        excludedPaths: List<ExcludedPathRule> = emptyList()
    ): SimpleSQLiteQuery {
        val clauses = mutableListOf(
            "cm2.bucketName != 'Trash'",
            "cm2.uriString NOT IN (SELECT originalUri FROM vault_media)",
            "cm2.filePath NOT IN (SELECT originalPath FROM vault_media)",
            "gl.placeName IS NOT NULL",
            "gl.placeName != ''"
        )
        val args = mutableListOf<Any>()
        val cleanExcluded = excludedFolders.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
        for (chunk in cleanExcluded.chunked(SQL_IN_CHUNK_SIZE)) {
            val placeholders = chunk.joinToString(",") { "?" }
            clauses.add("cm2.bucketName NOT IN ($placeholders)")
            args.addAll(chunk)
        }
        if (excludedPaths.isNotEmpty()) {
            ExcludedFolderMatcher.appendExcludedPathSql(
                clauses = clauses,
                args = args,
                columnName = "cm2.filePath",
                rules = excludedPaths
            )
        }
        val sql = """
            SELECT gl.placeName as bucketName,
                   COUNT(DISTINCT gl.mediaId) as itemCount,
                   MAX(cm2.uriString) as representativeUri
            FROM geocoded_locations gl
            INNER JOIN core_media cm2 ON gl.mediaId = cm2.id
            WHERE ${clauses.joinToString(" AND ")}
            GROUP BY gl.placeName
            ORDER BY itemCount DESC
        """.trimIndent()
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }
}
