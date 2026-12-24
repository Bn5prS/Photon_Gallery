package com.inferno.gallery.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class MediaPersonInfo(
    val faceId: Long,
    val personId: Long?,
    val name: String?,
    val cropPath: String?,
    val faceCount: Int
)

data class MediaFaceQuality(
    val mediaId: Long,
    val maxQuality: Float
)

@Dao
interface FaceDao {

    // ── Person Operations ──

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPerson(person: PersonEntity): Long

    @Update
    suspend fun updatePerson(person: PersonEntity)

    @Query("DELETE FROM persons WHERE id = :id")
    suspend fun deletePerson(id: Long)

    @Query("SELECT * FROM persons WHERE id = :id")
    suspend fun getPersonById(id: Long): PersonEntity?

    @Query("""
        SELECT p.name FROM faces f
        INNER JOIN persons p ON f.personId = p.id
        WHERE f.mediaId IN (:mediaIds)
          AND p.name IS NOT NULL AND p.name != ''
          AND p.isHidden = 0
        GROUP BY p.id
        ORDER BY COUNT(DISTINCT f.mediaId) DESC
        LIMIT 1
    """)
    suspend fun getTopNamedPersonForMediaIds(mediaIds: List<Long>): String?

    @Query("""
        SELECT * FROM (
            SELECT p.id, p.name, p.coverCropPath, NULL AS centroid, p.isPromoted, p.isHidden, p.isFavorite, p.createdAt,
                   (SELECT COUNT(DISTINCT f.mediaId) FROM faces f 
                    INNER JOIN core_media c ON f.mediaId = c.id 
                    WHERE f.personId = p.id AND c.bucketName != 'Trash' 
                      AND c.uriString NOT IN (SELECT originalUri FROM vault_media)
                      AND c.filePath NOT IN (SELECT originalPath FROM vault_media)) AS faceCount
            FROM persons p
            WHERE p.isPromoted = 1 AND p.isHidden = 0
        )
        WHERE faceCount > 0
        ORDER BY isFavorite DESC, faceCount DESC
    """)
    fun observePromotedPersons(): Flow<List<PersonEntity>>

    @Query("""
        SELECT * FROM (
            SELECT p.id, p.name, p.coverCropPath, NULL AS centroid, p.isPromoted, p.isHidden, p.isFavorite, p.createdAt,
                   (SELECT COUNT(DISTINCT f.mediaId) FROM faces f 
                    INNER JOIN core_media c ON f.mediaId = c.id 
                    WHERE f.personId = p.id AND c.bucketName != 'Trash' 
                      AND c.uriString NOT IN (SELECT originalUri FROM vault_media)
                      AND c.filePath NOT IN (SELECT originalPath FROM vault_media)) AS faceCount
            FROM persons p
            WHERE p.isHidden = 0
        )
        WHERE faceCount > 0
        ORDER BY isFavorite DESC, faceCount DESC
    """)
    fun observeAllVisiblePersons(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM persons WHERE centroid IS NOT NULL")
    suspend fun getAllPersonsWithCentroids(): List<PersonEntity>

    @Query("""
        SELECT * FROM (
            SELECT p.id, p.name, p.coverCropPath, NULL AS centroid, p.isPromoted, p.isHidden, p.isFavorite, p.createdAt,
                   (SELECT COUNT(DISTINCT f.mediaId) FROM faces f 
                    INNER JOIN core_media c ON f.mediaId = c.id 
                    WHERE f.personId = p.id AND c.bucketName != 'Trash' 
                      AND c.uriString NOT IN (SELECT originalUri FROM vault_media)
                      AND c.filePath NOT IN (SELECT originalPath FROM vault_media)) AS faceCount
            FROM persons p
            WHERE p.isHidden = 1
        )
        WHERE faceCount > 0
        ORDER BY faceCount DESC
    """)
    fun observeHiddenPersons(): Flow<List<PersonEntity>>

    @Query("""
        SELECT * FROM (
            SELECT p.id, p.name, p.coverCropPath, NULL AS centroid, p.isPromoted, p.isHidden, p.isFavorite, p.createdAt,
                   (SELECT COUNT(DISTINCT f.mediaId) FROM faces f 
                    INNER JOIN core_media c ON f.mediaId = c.id 
                    WHERE f.personId = p.id AND c.bucketName != 'Trash' 
                      AND c.uriString NOT IN (SELECT originalUri FROM vault_media)
                      AND c.filePath NOT IN (SELECT originalPath FROM vault_media)) AS faceCount
            FROM persons p
        )
        WHERE faceCount > 0
        ORDER BY isFavorite DESC, isHidden ASC, faceCount DESC
    """)
    fun observeAllPersonsIncludingHidden(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM persons WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) AND id != :excludePersonId LIMIT 1")
    suspend fun findPersonByName(name: String, excludePersonId: Long): PersonEntity?

    @Query("""
        SELECT * FROM (
            SELECT p.id, p.name, p.coverCropPath, NULL AS centroid, p.isPromoted, p.isHidden, p.isFavorite, p.createdAt,
                   (SELECT COUNT(DISTINCT f.mediaId) FROM faces f 
                    INNER JOIN core_media c ON f.mediaId = c.id 
                    WHERE f.personId = p.id AND c.bucketName != 'Trash' 
                      AND c.uriString NOT IN (SELECT originalUri FROM vault_media)
                      AND c.filePath NOT IN (SELECT originalPath FROM vault_media)) AS faceCount
            FROM persons p
            WHERE p.name IS NOT NULL AND LOWER(p.name) LIKE '%' || LOWER(:query) || '%' AND p.isHidden = 0
        )
        WHERE faceCount > 0
        ORDER BY faceCount DESC
    """)
    suspend fun searchPersonsByName(query: String): List<PersonEntity>

    @Query("UPDATE persons SET name = :name WHERE id = :id")
    suspend fun setPersonName(id: Long, name: String?)

    @Query("UPDATE persons SET coverCropPath = :cropPath WHERE id = :id")
    suspend fun setPersonCover(id: Long, cropPath: String)

    @Query("UPDATE persons SET isHidden = :hidden WHERE id = :id")
    suspend fun setPersonHidden(id: Long, hidden: Boolean)

    @Query("UPDATE persons SET isFavorite = :favorite WHERE id = :id")
    suspend fun setPersonFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE persons SET faceCount = :count WHERE id = :personId")
    suspend fun updatePersonFaceCount(personId: Long, count: Int)

    @Query("SELECT COUNT(*) FROM faces WHERE personId = :personId")
    suspend fun getFaceCountForPerson(personId: Long): Int

    @Query("UPDATE faces SET personId = NULL WHERE mediaId IN (:mediaIds) AND personId = :personId")
    suspend fun unassignFacesFromPerson(mediaIds: List<Long>, personId: Long)

    @Transaction
    suspend fun unassignFacesFromPersonChunked(mediaIds: List<Long>, personId: Long) {
        if (mediaIds.isEmpty()) return
        mediaIds.distinct().chunked(500).forEach { chunk ->
            unassignFacesFromPerson(chunk, personId)
        }
    }

    @Query("SELECT cropCachePath FROM faces WHERE mediaId = :mediaId AND personId = :personId LIMIT 1")
    suspend fun getCropCachePathForMedia(mediaId: Long, personId: Long): String?

    @Query("SELECT * FROM faces WHERE mediaId = :mediaId AND personId = :personId LIMIT 1")
    suspend fun getFaceForMediaAndPerson(mediaId: Long, personId: Long): FaceEntity?

    @Query("""
        SELECT DISTINCT p.id, p.name, p.coverCropPath, NULL AS centroid, p.isPromoted, p.isHidden, p.isFavorite, p.faceCount, p.createdAt FROM persons p
        INNER JOIN faces f ON p.id = f.personId
        WHERE f.mediaId = :mediaId AND p.isHidden = 0
    """)
    fun observePersonsForMedia(mediaId: Long): Flow<List<PersonEntity>>

    @Query("""
        SELECT DISTINCT p.id, p.name, p.coverCropPath, NULL AS centroid, p.isPromoted, p.isHidden, p.isFavorite, p.faceCount, p.createdAt FROM persons p
        INNER JOIN faces f ON p.id = f.personId
        WHERE f.mediaId = :mediaId AND p.isHidden = 0
    """)
    suspend fun getPersonsForMedia(mediaId: Long): List<PersonEntity>

    @Query("""
        SELECT 
            f.id AS faceId,
            f.personId AS personId,
            p.name AS name,
            COALESCE(f.cropCachePath, p.coverCropPath) AS cropPath,
            COALESCE((
                SELECT COUNT(DISTINCT f2.mediaId) 
                FROM faces f2 
                INNER JOIN core_media c ON f2.mediaId = c.id 
                WHERE f2.personId = p.id AND c.bucketName != 'Trash' 
                  AND c.uriString NOT IN (SELECT originalUri FROM vault_media)
                  AND c.filePath NOT IN (SELECT originalPath FROM vault_media)
            ), 1) AS faceCount
        FROM faces f
        LEFT JOIN persons p ON f.personId = p.id
        WHERE f.mediaId = :mediaId AND (p.isHidden IS NULL OR p.isHidden = 0)
        GROUP BY COALESCE(f.personId, -f.id)
    """)
    fun observePeopleForMedia(mediaId: Long): Flow<List<MediaPersonInfo>>

    // ── Face Operations ──

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFace(face: FaceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFaces(faces: List<FaceEntity>): List<Long>

    @Update
    suspend fun updateFace(face: FaceEntity)

    @Query("DELETE FROM faces WHERE id = :id")
    suspend fun deleteFaceById(id: Long)

    @Query("SELECT * FROM faces WHERE id = :id")
    suspend fun getFaceById(id: Long): FaceEntity?

    @Query("SELECT * FROM faces WHERE mediaId = :mediaId")
    suspend fun getFacesByMediaId(mediaId: Long): List<FaceEntity>

    @Query("SELECT * FROM faces WHERE personId = :personId")
    suspend fun getFacesByPersonId(personId: Long): List<FaceEntity>

    @Query("SELECT * FROM faces WHERE personId = :personId AND isExemplar = 1 ORDER BY id ASC LIMIT 10")
    suspend fun getExemplarFacesForPerson(personId: Long): List<FaceEntity>

    @Query("SELECT * FROM faces WHERE personId IS NULL")
    suspend fun getUnassignedFaces(): List<FaceEntity>

    @Query("""
        SELECT COUNT(DISTINCT f.mediaId) FROM faces f 
        INNER JOIN core_media c ON f.mediaId = c.id 
        WHERE f.personId = :personId 
          AND c.bucketName != 'Trash' 
          AND c.uriString NOT IN (SELECT originalUri FROM vault_media)
          AND c.filePath NOT IN (SELECT originalPath FROM vault_media)
    """)
    suspend fun countDistinctMediaForPerson(personId: Long): Int

    @Query("""
        UPDATE persons SET faceCount = COALESCE((
            SELECT COUNT(DISTINCT f.mediaId) FROM faces f 
            INNER JOIN core_media c ON f.mediaId = c.id 
            WHERE f.personId = persons.id AND c.bucketName != 'Trash' 
              AND c.uriString NOT IN (SELECT originalUri FROM vault_media)
              AND c.filePath NOT IN (SELECT originalPath FROM vault_media)
        ), 0)
    """)
    suspend fun recalculateAllPersonFaceCounts()

    @Query("""
        SELECT DISTINCT c.* FROM core_media c
        INNER JOIN faces f ON c.id = f.mediaId
        WHERE f.personId = :personId
          AND c.bucketName != 'Trash'
          AND c.uriString NOT IN (SELECT originalUri FROM vault_media)
          AND c.filePath NOT IN (SELECT originalPath FROM vault_media)
        ORDER BY c.dateAdded DESC
    """)
    fun observeMediaForPerson(personId: Long): Flow<List<CoreMediaEntity>>

    @Query("""
        SELECT DISTINCT c.* FROM core_media c
        INNER JOIN faces f ON c.id = f.mediaId
        WHERE f.personId = :personId
          AND c.bucketName != 'Trash'
          AND c.uriString NOT IN (SELECT originalUri FROM vault_media)
          AND c.filePath NOT IN (SELECT originalPath FROM vault_media)
        ORDER BY c.dateAdded DESC
    """)
    suspend fun getMediaForPerson(personId: Long): List<CoreMediaEntity>

    @Query("SELECT COUNT(*) FROM faces")
    suspend fun getFaceCount(): Int

    @Query("SELECT DISTINCT mediaId FROM faces")
    suspend fun getIndexedMediaIds(): List<Long>

    @Query("""
        SELECT id FROM core_media 
        WHERE (isVideo = 0 OR (isVideo = 1 AND (durationMs IS NULL OR durationMs <= 900000)))
          AND bucketName != 'Trash' 
          AND uriString NOT IN (SELECT originalUri FROM vault_media)
          AND filePath NOT IN (SELECT originalPath FROM vault_media)
          AND id NOT IN (SELECT mediaId FROM media_face_status)
        ORDER BY isVideo ASC, dateAdded DESC
    """)
    suspend fun getUnindexedMediaIds(): List<Long>

    @Query("""
        SELECT COUNT(id) FROM core_media 
        WHERE (isVideo = 0 OR (isVideo = 1 AND (durationMs IS NULL OR durationMs <= 900000)))
          AND bucketName != 'Trash' 
          AND uriString NOT IN (SELECT originalUri FROM vault_media)
          AND filePath NOT IN (SELECT originalPath FROM vault_media)
          AND id NOT IN (SELECT mediaId FROM media_face_status)
    """)
    fun observeUnindexedCount(): Flow<Int>

    @androidx.room.RawQuery(observedEntities = [CoreMediaEntity::class, MediaFaceStatusEntity::class, VaultMediaEntity::class, FaceEntity::class])
    fun observeFaceIntRaw(query: androidx.sqlite.db.SupportSQLiteQuery): Flow<Int>

    @androidx.room.RawQuery(observedEntities = [CoreMediaEntity::class, MediaFaceStatusEntity::class, VaultMediaEntity::class, FaceEntity::class])
    suspend fun getFaceIntRaw(query: androidx.sqlite.db.SupportSQLiteQuery): Int

    @androidx.room.RawQuery(observedEntities = [CoreMediaEntity::class, MediaFaceStatusEntity::class, VaultMediaEntity::class, FaceEntity::class])
    suspend fun getFaceLongListRaw(query: androidx.sqlite.db.SupportSQLiteQuery): List<Long>

    @Query("SELECT cropCachePath FROM faces WHERE mediaId IN (:mediaIds) AND cropCachePath IS NOT NULL")
    suspend fun getCropPathsForMediaIds(mediaIds: List<Long>): List<String>

    @Transaction
    suspend fun getCropPathsForMediaIdsChunked(mediaIds: List<Long>): List<String> {
        val paths = mutableListOf<String>()
        mediaIds.chunked(500).forEach { chunk ->
            paths.addAll(getCropPathsForMediaIds(chunk))
        }
        return paths
    }

    @Query("UPDATE faces SET mediaId = :newMediaId WHERE mediaId = :oldMediaId")
    suspend fun reassignFacesMediaId(oldMediaId: Long, newMediaId: Long)

    @Query("UPDATE OR REPLACE media_face_status SET mediaId = :newMediaId WHERE mediaId = :oldMediaId")
    suspend fun reassignFaceStatusMediaId(oldMediaId: Long, newMediaId: Long)

    @Query("DELETE FROM faces WHERE mediaId IN (:mediaIds)")
    suspend fun deleteFacesByMediaIds(mediaIds: List<Long>)

    @Transaction
    suspend fun deleteFacesByMediaIdsChunked(mediaIds: List<Long>) {
        mediaIds.chunked(500).forEach { chunk ->
            deleteFacesByMediaIds(chunk)
        }
    }

    @Query("DELETE FROM media_face_status WHERE mediaId IN (:mediaIds)")
    suspend fun deleteFaceStatusesByMediaIds(mediaIds: List<Long>)

    @Transaction
    suspend fun deleteFaceStatusesByMediaIdsChunked(mediaIds: List<Long>) {
        mediaIds.chunked(500).forEach { chunk ->
            deleteFaceStatusesByMediaIds(chunk)
        }
    }

    @Query("SELECT * FROM persons WHERE faceCount <= 0 AND (name IS NULL OR TRIM(name) = '')")
    suspend fun getUnnamedEmptyPersons(): List<PersonEntity>

    @Query("SELECT id, name, coverCropPath, NULL AS centroid, isPromoted, isHidden, isFavorite, faceCount, createdAt FROM persons WHERE faceCount > 0")
    suspend fun getNonEmptyPersonsBasic(): List<PersonEntity>

    @Query("SELECT cropCachePath FROM faces WHERE personId = :personId AND cropCachePath IS NOT NULL LIMIT 1")
    suspend fun getFirstCropPathForPerson(personId: Long): String?

    @Query("DELETE FROM persons WHERE id IN (:personIds)")
    suspend fun deletePersonsByIds(personIds: List<Long>)

    @Transaction
    suspend fun deletePersonsByIdsChunked(personIds: List<Long>) {
        personIds.chunked(500).forEach { chunk ->
            deletePersonsByIds(chunk)
        }
    }

    @Query("DELETE FROM person_merge_suggestions WHERE personIdA IN (:personIds) OR personIdB IN (:personIds)")
    suspend fun deleteMergeSuggestionsForPersons(personIds: List<Long>)

    @Transaction
    suspend fun deleteMergeSuggestionsForPersonsChunked(personIds: List<Long>) {
        if (personIds.isEmpty()) return
        // Query binds :personIds twice (personIdA OR personIdB), so 450 * 2 = 900 <= SQLite's 999 limit.
        personIds.distinct().chunked(450).forEach { chunk ->
            deleteMergeSuggestionsForPersons(chunk)
        }
    }

    // ── Face Scan Status Operations ──

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFaceStatus(status: MediaFaceStatusEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFaceStatuses(statuses: List<MediaFaceStatusEntity>)

    @Query("DELETE FROM media_face_status WHERE mediaId = :mediaId")
    suspend fun deleteFaceStatus(mediaId: Long)

    @Query("DELETE FROM media_face_status")
    suspend fun clearAllFaceStatuses()

    @Query("DELETE FROM media_face_status WHERE faceCount = 0")
    suspend fun clearZeroFaceStatuses(): Int

    @Query("DELETE FROM media_face_status WHERE faceCount > 0 OR mediaId IN (SELECT DISTINCT mediaId FROM faces)")
    suspend fun clearNonZeroFaceStatuses(): Int

    @Query("UPDATE faces SET personId = :targetPersonId WHERE personId = :sourcePersonId")
    suspend fun reassignFaces(sourcePersonId: Long, targetPersonId: Long)

    @Query("UPDATE faces SET personId = :targetPersonId WHERE mediaId IN (:mediaIds) AND personId = :sourcePersonId")
    suspend fun reassignFacesForMedia(mediaIds: List<Long>, sourcePersonId: Long, targetPersonId: Long)

    @Transaction
    suspend fun reassignFacesForMediaChunked(mediaIds: List<Long>, sourcePersonId: Long, targetPersonId: Long) {
        if (mediaIds.isEmpty()) return
        mediaIds.distinct().chunked(500).forEach { chunk ->
            reassignFacesForMedia(chunk, sourcePersonId, targetPersonId)
        }
    }

    @Query("""
        SELECT COUNT(id) FROM core_media 
        WHERE isVideo = 0 
          AND bucketName != 'Trash' 
          AND uriString NOT IN (SELECT originalUri FROM vault_media)
          AND filePath NOT IN (SELECT originalPath FROM vault_media)
    """)
    suspend fun getTotalNonVaultMediaCount(): Int

    @Transaction
    suspend fun mergePersons(
        sourcePersonId: Long,
        targetPersonId: Long,
        mergedCentroid: FloatArray,
        faceCount: Int,
        coverCropPath: String?
    ) {
        val source = getPersonById(sourcePersonId)
        val target = getPersonById(targetPersonId) ?: return
        deleteMergeSuggestionsForPerson(sourcePersonId)
        reassignFaces(sourcePersonId, targetPersonId)
        val distinctPhotoCount = countDistinctMediaForPerson(targetPersonId)
        val finalName = if (!target.name.isNullOrBlank()) target.name else source?.name
        val updated = target.copy(
            name = finalName,
            centroid = mergedCentroid,
            faceCount = distinctPhotoCount,
            coverCropPath = coverCropPath ?: target.coverCropPath ?: source?.coverCropPath,
            isPromoted = true
        )
        updatePerson(updated)
        deletePerson(sourcePersonId)
    }

    @Query("DELETE FROM faces")
    suspend fun clearAllFaces()

    @Query("DELETE FROM persons")
    suspend fun clearAllPersons()

    @Query("SELECT * FROM faces WHERE personId IN (:personIds)")
    suspend fun getFacesByPersonIds(personIds: List<Long>): List<FaceEntity>

    @Transaction
    suspend fun getFacesByPersonIdsChunked(personIds: List<Long>): List<FaceEntity> {
        if (personIds.isEmpty()) return emptyList()
        return personIds.distinct().chunked(500).flatMap { getFacesByPersonIds(it) }
    }

    @Query("SELECT * FROM faces WHERE mediaId IN (:mediaIds) AND personId = :personId")
    suspend fun getFacesForMediaAndPerson(mediaIds: List<Long>, personId: Long): List<FaceEntity>

    @Transaction
    suspend fun getFacesForMediaAndPersonChunked(mediaIds: List<Long>, personId: Long): List<FaceEntity> {
        if (mediaIds.isEmpty()) return emptyList()
        return mediaIds.distinct().chunked(500).flatMap { getFacesForMediaAndPerson(it, personId) }
    }

    @Query("DELETE FROM faces WHERE personId IN (:personIds)")
    suspend fun deleteFacesByPersonIds(personIds: List<Long>)

    @Transaction
    suspend fun deleteFacesByPersonIdsChunked(personIds: List<Long>) {
        if (personIds.isEmpty()) return
        personIds.distinct().chunked(500).forEach { chunk ->
            deleteFacesByPersonIds(chunk)
        }
    }

    @Query("DELETE FROM faces WHERE mediaId IN (:mediaIds) AND personId = :personId")
    suspend fun deleteFacesForMediaAndPerson(mediaIds: List<Long>, personId: Long)

    @Transaction
    suspend fun deleteFacesForMediaAndPersonChunked(mediaIds: List<Long>, personId: Long) {
        if (mediaIds.isEmpty()) return
        mediaIds.distinct().chunked(500).forEach { chunk ->
            deleteFacesForMediaAndPerson(chunk, personId)
        }
    }

    // ── Ignored Non-Face Exemplars ──

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIgnoredFaceExemplars(exemplars: List<IgnoredFaceExemplarEntity>)

    @Query("SELECT * FROM ignored_face_exemplars ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getIgnoredFaceExemplars(limit: Int = 500): List<IgnoredFaceExemplarEntity>

    @Query("SELECT COUNT(*) FROM ignored_face_exemplars")
    fun observeIgnoredFaceCount(): Flow<Int>

    @Query("DELETE FROM ignored_face_exemplars")
    suspend fun clearIgnoredFaceExemplars()

    @Query("""
        DELETE FROM ignored_face_exemplars
        WHERE id NOT IN (
            SELECT id FROM ignored_face_exemplars ORDER BY createdAt DESC LIMIT :maxKeep
        )
    """)
    suspend fun pruneIgnoredFaceExemplars(maxKeep: Int = 500)

    // ── Merge Suggestions ──

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMergeSuggestions(suggestions: List<PersonMergeSuggestionEntity>)

    @Query("UPDATE person_merge_suggestions SET status = :status WHERE personIdA = :personIdA AND personIdB = :personIdB")
    suspend fun setMergeSuggestionStatus(personIdA: Long, personIdB: Long, status: String)

    @Query("SELECT status FROM person_merge_suggestions WHERE personIdA = :personIdA AND personIdB = :personIdB LIMIT 1")
    suspend fun getExistingSuggestionStatus(personIdA: Long, personIdB: Long): String?

    @Query("DELETE FROM person_merge_suggestions WHERE personIdA = :personId OR personIdB = :personId")
    suspend fun deleteMergeSuggestionsForPerson(personId: Long)

    @Transaction
    @Query("""
        SELECT s.* FROM person_merge_suggestions s
        INNER JOIN persons pa ON s.personIdA = pa.id
        INNER JOIN persons pb ON s.personIdB = pb.id
        WHERE s.status = 'PENDING'
          AND pa.isHidden = 0 AND pb.isHidden = 0
          AND EXISTS (
              SELECT 1 FROM faces fa
              INNER JOIN core_media ca ON fa.mediaId = ca.id
              WHERE fa.personId = pa.id AND ca.bucketName != 'Trash'
                AND ca.uriString NOT IN (SELECT originalUri FROM vault_media)
                AND ca.filePath NOT IN (SELECT originalPath FROM vault_media)
          )
          AND EXISTS (
              SELECT 1 FROM faces fb
              INNER JOIN core_media cb ON fb.mediaId = cb.id
              WHERE fb.personId = pb.id AND cb.bucketName != 'Trash'
                AND cb.uriString NOT IN (SELECT originalUri FROM vault_media)
                AND cb.filePath NOT IN (SELECT originalPath FROM vault_media)
          )
        ORDER BY s.similarity DESC
    """)
    fun observePendingMergeSuggestions(): Flow<List<MergeSuggestionWithPersons>>

    @Query("""
        SELECT f.mediaId AS mediaId, MAX(f.qualityScore) AS maxQuality
        FROM faces f
        LEFT JOIN persons p ON f.personId = p.id
        WHERE p.id IS NULL OR p.isHidden = 0
        GROUP BY f.mediaId
    """)
    fun observeMediaFaceQualities(): Flow<List<MediaFaceQuality>>
}

