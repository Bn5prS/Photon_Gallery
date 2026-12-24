package com.inferno.gallery.data.db

import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceDaoChunkingTest {

    private class RecordingFaceDao : FaceDao {
        val deleteMergeSuggestionBatchSizes = mutableListOf<Int>()
        val unassignMediaBatchSizes = mutableListOf<Int>()
        val reassignMediaBatchSizes = mutableListOf<Int>()
        val getFacesByPersonBatchSizes = mutableListOf<Int>()
        val getFacesForMediaAndPersonBatchSizes = mutableListOf<Int>()

        override suspend fun deleteMergeSuggestionsForPersons(personIds: List<Long>) {
            deleteMergeSuggestionBatchSizes.add(personIds.size)
        }

        override suspend fun unassignFacesFromPerson(mediaIds: List<Long>, personId: Long) {
            unassignMediaBatchSizes.add(mediaIds.size)
        }

        override suspend fun reassignFacesForMedia(mediaIds: List<Long>, sourcePersonId: Long, targetPersonId: Long) {
            reassignMediaBatchSizes.add(mediaIds.size)
        }

        override suspend fun reassignFacesMediaId(oldMediaId: Long, newMediaId: Long) {}

        override suspend fun reassignFaceStatusMediaId(oldMediaId: Long, newMediaId: Long) {}

        override suspend fun getFacesByPersonIds(personIds: List<Long>): List<FaceEntity> {
            getFacesByPersonBatchSizes.add(personIds.size)
            return personIds.map { pid ->
                FaceEntity(id = pid, mediaId = pid, personId = pid, bboxLeft = 0f, bboxTop = 0f, bboxRight = 1f, bboxBottom = 1f, embedding = floatArrayOf())
            }
        }

        override suspend fun getFacesForMediaAndPerson(mediaIds: List<Long>, personId: Long): List<FaceEntity> {
            getFacesForMediaAndPersonBatchSizes.add(mediaIds.size)
            return mediaIds.map { mid ->
                FaceEntity(id = mid, mediaId = mid, personId = personId, bboxLeft = 0f, bboxTop = 0f, bboxRight = 1f, bboxBottom = 1f, embedding = floatArrayOf())
            }
        }

        override suspend fun insertPerson(person: PersonEntity): Long = 0L
        override suspend fun updatePerson(person: PersonEntity) {}
        override suspend fun deletePerson(id: Long) {}
        override suspend fun getPersonById(id: Long): PersonEntity? = null
        override suspend fun getTopNamedPersonForMediaIds(mediaIds: List<Long>): String? = null
        override fun observePromotedPersons(): Flow<List<PersonEntity>> = emptyFlow()
        override fun observeAllVisiblePersons(): Flow<List<PersonEntity>> = emptyFlow()
        override suspend fun getAllPersonsWithCentroids(): List<PersonEntity> = emptyList()
        override fun observeHiddenPersons(): Flow<List<PersonEntity>> = emptyFlow()
        override fun observeAllPersonsIncludingHidden(): Flow<List<PersonEntity>> = emptyFlow()
        override suspend fun findPersonByName(name: String, excludePersonId: Long): PersonEntity? = null
        override suspend fun searchPersonsByName(query: String): List<PersonEntity> = emptyList()
        override suspend fun setPersonName(id: Long, name: String?) {}
        override suspend fun setPersonCover(id: Long, cropPath: String) {}
        override suspend fun setPersonHidden(id: Long, hidden: Boolean) {}
        override suspend fun setPersonFavorite(id: Long, favorite: Boolean) {}
        override suspend fun updatePersonFaceCount(personId: Long, count: Int) {}
        override suspend fun getFaceCountForPerson(personId: Long): Int = 0
        override suspend fun getCropCachePathForMedia(mediaId: Long, personId: Long): String? = null
        override suspend fun getFaceForMediaAndPerson(mediaId: Long, personId: Long): FaceEntity? = null
        override fun observePersonsForMedia(mediaId: Long): Flow<List<PersonEntity>> = emptyFlow()
        override suspend fun getPersonsForMedia(mediaId: Long): List<PersonEntity> = emptyList()
        override fun observePeopleForMedia(mediaId: Long): Flow<List<MediaPersonInfo>> = emptyFlow()
        override suspend fun insertFace(face: FaceEntity): Long = 0L
        override suspend fun insertFaces(faces: List<FaceEntity>): List<Long> = emptyList()
        override suspend fun updateFace(face: FaceEntity) {}
        override suspend fun deleteFaceById(id: Long) {}
        override suspend fun getFaceById(id: Long): FaceEntity? = null
        override suspend fun getFacesByMediaId(mediaId: Long): List<FaceEntity> = emptyList()
        override suspend fun getFacesByPersonId(personId: Long): List<FaceEntity> = emptyList()
        override suspend fun getExemplarFacesForPerson(personId: Long): List<FaceEntity> = emptyList()
        override suspend fun getUnassignedFaces(): List<FaceEntity> = emptyList()
        override suspend fun countDistinctMediaForPerson(personId: Long): Int = 0
        override suspend fun recalculateAllPersonFaceCounts() {}
        override fun observeMediaForPerson(personId: Long): Flow<List<CoreMediaEntity>> = emptyFlow()
        override suspend fun getMediaForPerson(personId: Long): List<CoreMediaEntity> = emptyList()
        override suspend fun getFaceCount(): Int = 0
        override suspend fun getIndexedMediaIds(): List<Long> = emptyList()
        override suspend fun getUnindexedMediaIds(): List<Long> = emptyList()
        override fun observeUnindexedCount(): Flow<Int> = emptyFlow()
        override fun observeFaceIntRaw(query: SupportSQLiteQuery): Flow<Int> = emptyFlow()
        override suspend fun getFaceIntRaw(query: SupportSQLiteQuery): Int = 0
        override suspend fun getFaceLongListRaw(query: SupportSQLiteQuery): List<Long> = emptyList()
        override suspend fun getCropPathsForMediaIds(mediaIds: List<Long>): List<String> = emptyList()
        override suspend fun deleteFacesByMediaIds(mediaIds: List<Long>) {}
        override suspend fun deleteFaceStatusesByMediaIds(mediaIds: List<Long>) {}
        override suspend fun getUnnamedEmptyPersons(): List<PersonEntity> = emptyList()
        override suspend fun getNonEmptyPersonsBasic(): List<PersonEntity> = emptyList()
        override suspend fun getFirstCropPathForPerson(personId: Long): String? = null
        override suspend fun deletePersonsByIds(personIds: List<Long>) {}
        override suspend fun insertFaceStatus(status: MediaFaceStatusEntity) {}
        override suspend fun insertFaceStatuses(statuses: List<MediaFaceStatusEntity>) {}
        override suspend fun deleteFaceStatus(mediaId: Long) {}
        override suspend fun clearAllFaceStatuses() {}
        override suspend fun clearZeroFaceStatuses(): Int = 0
        override suspend fun clearNonZeroFaceStatuses(): Int = 0
        override suspend fun reassignFaces(sourcePersonId: Long, targetPersonId: Long) {}
        override suspend fun getTotalNonVaultMediaCount(): Int = 0
        override suspend fun clearAllFaces() {}
        override suspend fun clearAllPersons() {}
        override suspend fun deleteFacesByPersonIds(personIds: List<Long>) {}
        override suspend fun deleteFacesForMediaAndPerson(mediaIds: List<Long>, personId: Long) {}
        override suspend fun insertIgnoredFaceExemplars(exemplars: List<IgnoredFaceExemplarEntity>) {}
        override suspend fun getIgnoredFaceExemplars(limit: Int): List<IgnoredFaceExemplarEntity> = emptyList()
        override fun observeIgnoredFaceCount(): Flow<Int> = emptyFlow()
        override suspend fun clearIgnoredFaceExemplars() {}
        override suspend fun pruneIgnoredFaceExemplars(maxKeep: Int) {}
        override suspend fun insertMergeSuggestions(suggestions: List<PersonMergeSuggestionEntity>) {}
        override suspend fun setMergeSuggestionStatus(personIdA: Long, personIdB: Long, status: String) {}
        override suspend fun getExistingSuggestionStatus(personIdA: Long, personIdB: Long): String? = null
        override suspend fun deleteMergeSuggestionsForPerson(personId: Long) {}
        override fun observePendingMergeSuggestions(): Flow<List<MergeSuggestionWithPersons>> = emptyFlow()
        override fun observeMediaFaceQualities(): Flow<List<MediaFaceQuality>> = emptyFlow()
    }

    @Test
    fun deleteMergeSuggestionsForPersonsChunked_neverExceedsSqliteBindLimit() = runBlocking {
        val dao = RecordingFaceDao()
        val idsWithDuplicates = (1L..1000L).toList() + (1L..100L).toList()

        dao.deleteMergeSuggestionsForPersonsChunked(idsWithDuplicates)

        assertEquals(listOf(450, 450, 100), dao.deleteMergeSuggestionBatchSizes)
        assertTrue(
            "Each batch binds :personIds twice (personIdA OR personIdB), so batch * 2 must be <= 999",
            dao.deleteMergeSuggestionBatchSizes.all { it * 2 <= 999 }
        )
    }

    @Test
    fun chunkedFaceHelpers_respectBatchLimitsAndHandleEmptyLists() = runBlocking {
        val dao = RecordingFaceDao()
        val mediaIds = (1L..1200L).toList() + (1L..50L).toList()

        dao.unassignFacesFromPersonChunked(emptyList(), personId = 7L)
        dao.reassignFacesForMediaChunked(emptyList(), sourcePersonId = 1L, targetPersonId = 2L)
        assertTrue(dao.getFacesByPersonIdsChunked(emptyList()).isEmpty())
        assertTrue(dao.getFacesForMediaAndPersonChunked(emptyList(), personId = 7L).isEmpty())
        assertTrue(dao.unassignMediaBatchSizes.isEmpty())
        assertTrue(dao.reassignMediaBatchSizes.isEmpty())

        dao.unassignFacesFromPersonChunked(mediaIds, personId = 7L)
        dao.reassignFacesForMediaChunked(mediaIds, sourcePersonId = 1L, targetPersonId = 2L)
        val byPersons = dao.getFacesByPersonIdsChunked(mediaIds)
        val byMediaAndPerson = dao.getFacesForMediaAndPersonChunked(mediaIds, personId = 7L)

        assertEquals(listOf(500, 500, 200), dao.unassignMediaBatchSizes)
        assertEquals(listOf(500, 500, 200), dao.reassignMediaBatchSizes)
        assertEquals(listOf(500, 500, 200), dao.getFacesByPersonBatchSizes)
        assertEquals(listOf(500, 500, 200), dao.getFacesForMediaAndPersonBatchSizes)
        assertEquals(1200, byPersons.size)
        assertEquals(1200, byMediaAndPerson.size)
    }
}
