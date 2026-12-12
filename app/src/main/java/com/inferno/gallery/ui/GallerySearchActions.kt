package com.inferno.gallery.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.filter
import androidx.paging.map
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.R
import com.inferno.gallery.data.MotionPhotoHelper
import com.inferno.gallery.data.SearchFilterQueryBuilder
import com.inferno.gallery.data.SearchFilterState
import com.inferno.gallery.data.SearchMediaTypeFilter
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.addRecentSearch
import com.inferno.gallery.data.ai.AiIndexingFeature
import com.inferno.gallery.data.ai.AiIndexingQueryBuilder
import com.inferno.gallery.data.ai.SemanticSearchScorer
import com.inferno.gallery.data.ai.SmartSearchEngine
import com.inferno.gallery.data.clearRecentSearches
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.dismissTip
import com.inferno.gallery.data.removeRecentSearch
import com.inferno.gallery.workers.SmartSearchIndexWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun GalleryViewModel.dismissSearchAiBanner() {
    viewModelScope.launch {
        settingsRepository.dismissTip(SettingsRepository.TIP_SEARCH_OFFLINE_AI)
    }
}

internal fun GalleryViewModel.addRecentSearch(query: String) {
    viewModelScope.launch(Dispatchers.IO) {
        settingsRepository.addRecentSearch(query)
    }
}

internal fun GalleryViewModel.removeRecentSearch(query: String) {
    viewModelScope.launch(Dispatchers.IO) {
        settingsRepository.removeRecentSearch(query)
    }
}

internal fun GalleryViewModel.clearRecentSearches() {
    viewModelScope.launch(Dispatchers.IO) {
        settingsRepository.clearRecentSearches()
    }
}

internal fun GalleryViewModel.updateSearchFilters(transform: (SearchFilterState) -> SearchFilterState) {
    val next = transform(_searchFilters.value)
    if (next == _searchFilters.value) return
    _searchFilters.value = next
    val currentQuery = _searchQuery.value
    searchJob?.cancel()
    if (currentQuery.isBlank() && !next.isActive) {
        _ftsSearchResults.value = emptyList()
        _smartSearchResults.value = emptyList()
        _isSearching.value = false
        return
    }
    searchJob = viewModelScope.launch {
        performUnifiedSearch(currentQuery, next)
    }
}

internal fun GalleryViewModel.clearSearchFilters() {
    updateSearchFilters { it.clearAll() }
}

internal fun GalleryViewModel.updateSearchQuery(query: String) {
    _searchQuery.value = query
    val filters = _searchFilters.value
    if (query.isBlank() && !filters.isActive) {
        _ftsSearchResults.value = emptyList()
        _smartSearchResults.value = emptyList()
        _isSearching.value = false
        searchJob?.cancel()
        return
    }
    // Debounce: wait 300ms after user stops typing, then fire searches without polluting history.
    searchJob?.cancel()
    searchJob = viewModelScope.launch {
        delay(if (query.isBlank()) 0L else 300L)
        performUnifiedSearch(query, filters)
    }
}

internal fun GalleryViewModel.submitSearch(query: String) {
    val trimmed = query.trim()
    _searchQuery.value = trimmed
    val filters = _searchFilters.value
    searchJob?.cancel()
    if (trimmed.isBlank() && !filters.isActive) {
        _ftsSearchResults.value = emptyList()
        _smartSearchResults.value = emptyList()
        _isSearching.value = false
        return
    }
    if (trimmed.isNotBlank()) addRecentSearch(trimmed)
    searchJob = viewModelScope.launch {
        performUnifiedSearch(trimmed, filters)
    }
}

internal fun GalleryViewModel.startSmartSearchIndexing() {
    val request = OneTimeWorkRequestBuilder<SmartSearchIndexWorker>()
        .build()
    WorkManager.getInstance(getApplication()).enqueueUniqueWork(
        "SmartSearchIndexWorker",
        ExistingWorkPolicy.KEEP,
        request
    )
}

internal suspend fun GalleryViewModel.executeLocalMetadataFilter(
    filters: SearchFilterState,
    excluded: Set<String>,
    candidateIds: Collection<Long>? = null
): List<GalleryItem> = withContext(Dispatchers.IO) {
    val favLongIds = favoriteIds.value.mapNotNull { it.toLongOrNull() }.toSet()
    val queryLimit = if (filters.mediaType == SearchMediaTypeFilter.MOTION_PHOTOS) 1500 else 600
    val built = SearchFilterQueryBuilder.buildFilteredMediaQuery(
        filters = filters,
        excludedBuckets = excluded,
        favoriteIds = favLongIds,
        candidateIds = candidateIds,
        limit = queryLimit
    )
    val entities = database.mediaDao().getMediaEntitiesRaw(
        SimpleSQLiteQuery(built.sql, built.args.toTypedArray())
    )
    val app = getApplication<Application>()
    val results = entities.mapNotNull { entity ->
        val uri = Uri.parse(entity.uriString)
        val (exists, resolved) = resolveItemFields(uri, entity.filePath, entity.bucketName)
        val item = GalleryItem(
            id = entity.id.toString(),
            uri = uri,
            bucketName = entity.bucketName,
            dateAdded = entity.dateAdded,
            size = entity.size,
            name = entity.name,
            dateModified = entity.dateModified,
            path = entity.filePath,
            isVideo = entity.isVideo,
            durationMs = entity.durationMs,
            localExists = exists,
            resolvedUri = resolved,
            matchType = null
        )
        if (filters.mediaType == SearchMediaTypeFilter.MOTION_PHOTOS) {
            if (MotionPhotoHelper.isMotionPhotoFast(app, item)) item else null
        } else {
            item
        }
    }
    if (filters.mediaType == SearchMediaTypeFilter.MOTION_PHOTOS) {
        results.sortedByDescending { it.dateAdded }
    } else {
        results
    }
}

internal suspend fun GalleryViewModel.performUnifiedSearch(
    query: String,
    filters: SearchFilterState = _searchFilters.value
) {
    _isSearching.value = true
    val currentExcluded = excludedFolders.value

    // Pure metadata filter mode (no text query): execute single 100% local SQL query
    if (query.isBlank() && filters.isActive) {
        try {
            val filteredItems = executeLocalMetadataFilter(filters, currentExcluded)
            if (query == _searchQuery.value && filters == _searchFilters.value) {
                searchMatchMap.clear()
                _ftsSearchResults.value = filteredItems
                _smartSearchResults.value = emptyList()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            android.util.Log.e("GalleryViewModel", "Metadata filter search failed: ${e.message}")
        } finally {
            if (query == _searchQuery.value && filters == _searchFilters.value) {
                _isSearching.value = false
            }
        }
        return
    }

    val aiConfig = settingsRepository.aiIndexingFolderConfigFlow.first()
    val ocrBucketFilter = AiIndexingQueryBuilder.buildBucketInclusionCondition(
        alias = "cm",
        rule = aiConfig.ruleFor(AiIndexingFeature.OCR_TEXT),
        galleryExcluded = currentExcluded,
        respectGalleryExcluded = aiConfig.respectGalleryExcluded
    )
    try {
        coroutineScope {
            val ftsDeferred = async(Dispatchers.IO) {
                try {
                    val ftsEntities = if (query.isNotBlank()) {
                        DatabaseProvider.searchMedia(
                            db = database,
                            query = query,
                            excluded = currentExcluded,
                            ocrBucketFilter = ocrBucketFilter,
                            isOcrBucketEligible = { bucket ->
                                aiConfig.isBucketEligible(
                                    AiIndexingFeature.OCR_TEXT,
                                    bucket,
                                    currentExcluded
                                )
                            }
                        )
                    } else {
                        emptyList()
                    }
                    ftsEntities.map { searchRes ->
                        val entity = searchRes.entity
                        val uri = Uri.parse(entity.uriString)
                        val (exists, resolved) = resolveItemFields(uri, entity.filePath, entity.bucketName)
                        GalleryItem(
                            id = entity.id.toString(),
                            uri = uri,
                            bucketName = entity.bucketName,
                            dateAdded = entity.dateAdded,
                            size = entity.size,
                            name = entity.name,
                            dateModified = entity.dateModified,
                            path = entity.filePath,
                            isVideo = entity.isVideo,
                            durationMs = entity.durationMs,
                            localExists = exists,
                            resolvedUri = resolved,
                            matchType = searchRes.matchType,
                            matchSnippet = searchRes.matchSnippet
                        )
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    android.util.Log.e("GalleryViewModel", "FTS search failed: ${e.message}")
                    emptyList()
                }
            }

            val smartDeferred = async(Dispatchers.Default) {
                try {
                    val cleanQuery = query.trim()
                    val searchEngine = SmartSearchEngine.getInstance(getApplication())
                    if (cleanQuery.length >= 2 && searchEngine.isModelDownloaded()) {
                        searchEngine.loadTextModel()
                        val queryVector = searchEngine.encodeText(cleanQuery)
                        val allEmbeddings = database.embeddingDao().getAllEmbeddings()
                        if (allEmbeddings.isEmpty()) return@async emptyList()

                        val scored = allEmbeddings.map { record ->
                            record.mediaId to searchEngine.dotProduct(queryVector, record.embedding)
                        }
                        val scoringResult = SemanticSearchScorer.filterMatches(
                            scored = scored,
                            query = cleanQuery
                        )
                        android.util.Log.i(
                            "GalleryViewModel",
                            "Smart search '$cleanQuery': total=${allEmbeddings.size}, top=${scoringResult.topScore}, median=${scoringResult.baselineMedian}, threshold=${scoringResult.threshold}, matches=${scoringResult.matches.size}"
                        )

                        val matched = scoringResult.matches
                        if (matched.isNotEmpty()) {
                            val matchMap = matched.associateBy { it.mediaId }
                            val matchedIds = matched.map { it.mediaId }
                            withContext(Dispatchers.IO) {
                                val entitiesMap = database.mediaDao().getMediaByIdsListChunked(matchedIds).associateBy { it.id }
                                val orderedEntities = matchedIds.mapNotNull { entitiesMap[it] }
                                    .filter {
                                        !currentExcluded.contains(it.bucketName) &&
                                            aiConfig.isBucketEligible(
                                                AiIndexingFeature.SMART_SEARCH,
                                                it.bucketName,
                                                currentExcluded
                                            )
                                    }

                                orderedEntities.map { entity ->
                                    val uri = Uri.parse(entity.uriString)
                                    val (exists, resolved) = resolveItemFields(uri, entity.filePath, entity.bucketName)
                                    val scoredMatch = matchMap[entity.id]
                                    val snippet = scoredMatch?.let {
                                        getApplication<Application>().getString(
                                            R.string.semantic_confidence_match,
                                            it.confidencePercent
                                        )
                                    }
                                    GalleryItem(
                                        id = entity.id.toString(),
                                        uri = uri,
                                        bucketName = entity.bucketName,
                                        dateAdded = entity.dateAdded,
                                        size = entity.size,
                                        name = entity.name,
                                        dateModified = entity.dateModified,
                                        path = entity.filePath,
                                        isVideo = entity.isVideo,
                                        durationMs = entity.durationMs,
                                        searchScore = scoredMatch?.score,
                                        localExists = exists,
                                        resolvedUri = resolved,
                                        matchType = "SEMANTIC",
                                        matchSnippet = snippet
                                    )
                                }
                            }
                        } else {
                            emptyList()
                        }
                    } else {
                        emptyList()
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    android.util.Log.e("GalleryViewModel", "Smart search failed: ${e.message}")
                    emptyList()
                }
            }

            val ftsResults = ftsDeferred.await().distinctBy { it.id }.toMutableList()
            val smartResults = smartDeferred.await().distinctBy { it.id }
            val ftsIds = ftsResults.map { it.id }.toSet()
            val unclassifiedSmart = smartResults.filterNot { it.id in ftsIds }
            val smartScoreMap = smartResults.associate { it.id to (it.searchScore ?: 0f) }

            val cleanQ = query.trim()
            val queryTokens = cleanQ.split(Regex("[\\s_\\-\\.]+")).filter { it.isNotBlank() }
            val filteredSmartResults = mutableListOf<GalleryItem>()

            if (unclassifiedSmart.isNotEmpty() && cleanQ.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    val rawDb = database.openHelper.readableDatabase
                    val chunks = unclassifiedSmart.chunked(100)
                    for (chunk in chunks) {
                        val placeholders = chunk.joinToString(",") { "?" }
                        val checkSql = "SELECT mediaId, extractedText FROM image_fts WHERE mediaId IN ($placeholders)"
                        val ocrMap = mutableMapOf<String, String>()
                        try {
                            rawDb.query(checkSql, chunk.map { it.id }.toTypedArray()).use { c ->
                                val mIdCol = c.getColumnIndex("mediaId")
                                val textCol = c.getColumnIndex("extractedText")
                                while (c.moveToNext()) {
                                    val mId = if (mIdCol >= 0) c.getString(mIdCol) else null
                                    val text = if (textCol >= 0 && !c.isNull(textCol)) c.getString(textCol) else null
                                    if (mId != null && !text.isNullOrBlank()) {
                                        ocrMap[mId] = text
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("GalleryViewModel", "Failed to check smart OCR text: ${e.message}", e)
                        }

                        for (item in chunk) {
                            val isOcrAllowed = aiConfig.isBucketEligible(
                                AiIndexingFeature.OCR_TEXT,
                                item.bucketName,
                                currentExcluded
                            )
                            val ocrText = if (isOcrAllowed) ocrMap[item.id] else null
                            val matchesOcr = if (!ocrText.isNullOrBlank()) {
                                ocrText.contains(cleanQ, ignoreCase = true) ||
                                    (queryTokens.size > 1 && queryTokens.all { t -> ocrText.contains(t, ignoreCase = true) })
                            } else false

                            if (matchesOcr) {
                                val snippet = DatabaseProvider.extractOcrSnippet(ocrText!!, cleanQ)
                                ftsResults.add(
                                    item.copy(
                                        matchType = "OCR",
                                        matchSnippet = snippet
                                    )
                                )
                            } else {
                                filteredSmartResults.add(item)
                            }
                        }
                    }
                }
            } else {
                filteredSmartResults.addAll(unclassifiedSmart)
            }

            // Sort FTS results AFTER promoting OCR+semantic dual matches so high-confidence
            // dual matches consistently float to the top of direct matches.
            ftsResults.sortByDescending { item ->
                val semanticScore = smartScoreMap[item.id] ?: 0f
                if (semanticScore > 0f) 10f + semanticScore else 1f
            }

            // Intersect FTS + Smart matches with any active composable metadata filters (#53)
            val finalFts: List<GalleryItem>
            val finalSmart: List<GalleryItem>
            if (filters.isActive) {
                val allCandidateLongIds = (
                    ftsResults.mapNotNull { it.id.toLongOrNull() } +
                        filteredSmartResults.mapNotNull { it.id.toLongOrNull() }
                    ).distinct()
                val allowedIdSet = if (allCandidateLongIds.isEmpty()) {
                    emptySet()
                } else {
                    // Chunk in groups of 400 to stay comfortably under SQLite bind-arg limits
                    allCandidateLongIds.chunked(400)
                        .flatMap { chunk -> executeLocalMetadataFilter(filters, currentExcluded, chunk) }
                        .mapTo(HashSet()) { it.id }
                }
                finalFts = ftsResults.filter { it.id in allowedIdSet }
                finalSmart = filteredSmartResults.filter { it.id in allowedIdSet }
            } else {
                finalFts = ftsResults
                finalSmart = filteredSmartResults
            }

            searchMatchMap.clear()
            finalFts.forEach { item ->
                item.matchType?.let { type ->
                    searchMatchMap[item.id] = type to item.matchSnippet
                }
            }
            finalSmart.forEach { item ->
                item.matchType?.let { type ->
                    searchMatchMap[item.id] = type to item.matchSnippet
                }
            }

            if (query == _searchQuery.value && filters == _searchFilters.value) {
                _ftsSearchResults.value = finalFts
                _smartSearchResults.value = finalSmart
            }
        }
    } finally {
        if (query == _searchQuery.value && filters == _searchFilters.value) {
            _isSearching.value = false
        }
    }
}
