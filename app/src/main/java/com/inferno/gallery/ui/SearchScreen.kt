package com.inferno.gallery.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.crossfade
import com.inferno.gallery.R
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.addRecentSearch
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.data.removeRecentSearch
import com.inferno.gallery.ui.components.ActiveSearchFilterStrip
import com.inferno.gallery.ui.components.ExpressiveScrollBar
import com.inferno.gallery.ui.components.MediaTransitionRegistry
import com.inferno.gallery.ui.components.OptimizedThumbnailCell
import com.inferno.gallery.ui.components.PhotonAsyncImage
import com.inferno.gallery.ui.components.PhotonSectionHeader
import com.inferno.gallery.ui.components.SearchFilterSheetPage
import com.inferno.gallery.ui.components.SearchFiltersSheet
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.utils.ResponsiveLayoutHelper
import com.inferno.gallery.ui.utils.rememberScreenWidthDp
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onPhotoClick: (String, String?, String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GalleryViewModel = viewModel(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onAlbumClick: (String) -> Unit = {},
    onPersonClick: (Long) -> Unit = {},
    onOpenSmartSearchSettings: () -> Unit = {}
) {
    val query by viewModel.searchQuery.collectAsState()
    val searchFilters by viewModel.searchFilters.collectAsState()
    val availablePeople by viewModel.availableSearchPeople.collectAsState()
    val availableAlbums by viewModel.allAlbums.collectAsState()
    val availableLocations by viewModel.availableSearchLocations.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()
    val ftsResults by viewModel.ftsSearchResults.collectAsState()
    val smartResults by viewModel.smartSearchResults.collectAsState()
    val matchingAlbums by viewModel.matchingAlbums.collectAsState()
    val matchingPeople by viewModel.matchingPeople.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val smartSearchStatus by viewModel.smartSearchStatus.collectAsState()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val isQueryOrFilterActive = query.isNotBlank() || searchFilters.isActive
    val hasAnyResults = ftsResults.isNotEmpty() || smartResults.isNotEmpty() ||
        (!searchFilters.isActive && matchingAlbums.isNotEmpty()) ||
        (query.isNotBlank() && !searchFilters.isActive && matchingPeople.isNotEmpty())
    var filterSheetPage by remember {
        mutableStateOf<SearchFilterSheetPage?>(null)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding)
    ) {
        // ── Active Search Bar (Filled Tonal Pill with integrated Filters trigger) ──
        val focusRequester = remember { FocusRequester() }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(54.dp),
            shape = ShapeFull,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_search),
                    contentDescription = stringResource(R.string.nav_search),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            if (query.isNotBlank()) {
                                viewModel.submitSearch(query)
                            }
                        }
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_bar_hint),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            innerTextField()
                        }
                    }
                )
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.updateSearchQuery("")
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                            contentDescription = stringResource(R.string.cd_clear_search),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(2.dp))
                // Compact Filters button inside search bar (shows active count pill when filtering)
                if (searchFilters.activeCount > 0) {
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            filterSheetPage = SearchFilterSheetPage.MAIN
                        },
                        shape = ShapeFull,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_tune),
                                contentDescription = stringResource(R.string.cd_filters),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${searchFilters.activeCount}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                } else {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            filterSheetPage = SearchFilterSheetPage.MAIN
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_tune),
                            contentDescription = stringResource(R.string.cd_filters),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // ── Active-Only Filter Pills (completely hidden until a filter is applied) ──
        AnimatedVisibility(
            visible = searchFilters.isActive,
            enter = expandVertically(MotionTokens.gentleSpring()) + fadeIn(),
            exit = shrinkVertically(MotionTokens.gentleSpring()) + fadeOut()
        ) {
            ActiveSearchFilterStrip(
                filters = searchFilters,
                availablePeople = availablePeople,
                onOpenSheet = { page ->
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    filterSheetPage = page
                },
                onUpdateFilters = { transform -> viewModel.updateSearchFilters(transform) },
                onClearAll = { viewModel.clearSearchFilters() }
            )
        }

        // Subtle inline refresh indicator while refining an active search without collapsing results.
        AnimatedVisibility(visible = isSearching && isQueryOrFilterActive && hasAnyResults) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                strokeCap = StrokeCap.Round
            )
        }

        // ── Results Area ────────────────────────────────────────────────────────
        AnimatedContent(
            targetState = Triple(!isQueryOrFilterActive, isSearching && !hasAnyResults, hasAnyResults),
            transitionSpec = {
                (
                    fadeIn(MotionTokens.gentleSpring()) +
                        scaleIn(MotionTokens.gentleSpring(), initialScale = 0.95f)
                    )
                    .togetherWith(
                        fadeOut(MotionTokens.gentleSpring()) +
                            scaleOut(MotionTokens.gentleSpring(), targetScale = 0.95f)
                    )
            },
            label = "searchContentTransition",
            modifier = Modifier.fillMaxSize()
        ) { (isEmptyQueryAndFilters, searchingEmpty, hasResults) ->
            when {
                isEmptyQueryAndFilters -> EmptySearchState(
                    recentSearches = recentSearches,
                    topPeople = matchingPeople,
                    smartSearchStatus = smartSearchStatus,
                    onPersonClick = onPersonClick,
                    onRecentSearchClick = { recent ->
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        viewModel.submitSearch(recent)
                    },
                    onRemoveRecentSearch = { recent ->
                        viewModel.removeRecentSearch(recent)
                    },
                    onOpenSmartSearchSettings = onOpenSmartSearchSettings,
                    onStartIndexing = { viewModel.startSmartSearchIndexing() },
                    viewModel = viewModel
                )

                searchingEmpty -> SearchingState()

                !hasResults -> NoResultsState(
                    query = query,
                    activeFilterCount = searchFilters.activeCount,
                    smartSearchStatus = smartSearchStatus,
                    onClear = {
                        viewModel.updateSearchQuery("")
                        viewModel.clearSearchFilters()
                    },
                    onOpenSmartSearchSettings = onOpenSmartSearchSettings,
                    onStartIndexing = { viewModel.startSmartSearchIndexing() }
                )

                else -> SearchResultsList(
                    ftsResults = ftsResults,
                    smartResults = smartResults,
                    matchingAlbums = if (searchFilters.isActive) emptyList() else matchingAlbums,
                    matchingPeople = if (searchFilters.isActive) emptyList() else matchingPeople,
                    activeFilterCount = searchFilters.activeCount,
                    smartSearchStatus = smartSearchStatus,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onPhotoClick = onPhotoClick,
                    onAlbumClick = onAlbumClick,
                    onPersonClick = onPersonClick,
                    onOpenSmartSearchSettings = onOpenSmartSearchSettings,
                    onStartIndexing = { viewModel.startSmartSearchIndexing() },
                    query = query,
                    viewModel = viewModel
                )
            }
        }
    }

    filterSheetPage?.let { initialPage ->
        SearchFiltersSheet(
            initialPage = initialPage,
            filters = searchFilters,
            availablePeople = availablePeople,
            availableAlbums = availableAlbums,
            availableLocations = availableLocations,
            onUpdateFilters = { transform -> viewModel.updateSearchFilters(transform) },
            onClearAll = { viewModel.clearSearchFilters() },
            onDismiss = { filterSheetPage = null }
        )
    }
}

private data class SearchFilterCategory(
    val key: String,
    val title: String,
    val count: Int
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SearchResultsList(
    ftsResults: List<GalleryItem>,
    smartResults: List<GalleryItem>,
    matchingAlbums: List<AlbumBucket>,
    matchingPeople: List<PersonEntity>,
    activeFilterCount: Int = 0,
    smartSearchStatus: SmartSearchStatus,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onPhotoClick: (String, String?, String?) -> Unit,
    onAlbumClick: (String) -> Unit,
    onPersonClick: (Long) -> Unit,
    onOpenSmartSearchSettings: () -> Unit,
    onStartIndexing: () -> Unit,
    query: String,
    viewModel: GalleryViewModel
) {
    val haptic = LocalHapticFeedback.current
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    val selectedUris by viewModel.selectedUris.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val isSearchAiBannerDismissed by viewModel.isSearchAiBannerDismissed.collectAsState()
    val favoriteIconVector = ImageVector.vectorResource(R.drawable.ic_ms_favorite_filled)

    var selectedFilter by remember(query, activeFilterCount) { mutableStateOf("ALL") }

    val visibleCellBounds = remember { mutableMapOf<String, Rect>() }
    val onCellBoundsChanged = remember {
        { key: String, rect: Rect ->
            visibleCellBounds[key] = rect
        }
    }
    DisposableEffect(Unit) {
        val resolver: (String) -> Rect? = { key -> visibleCellBounds[key] }
        MediaTransitionRegistry.registerResolver(resolver)
        onDispose {
            MediaTransitionRegistry.unregisterResolver(resolver)
        }
    }

    val onFtsClick = remember(onPhotoClick, query, viewModel, isSelectionMode) {
        { item: GalleryItem ->
            if (isSelectionMode) {
                viewModel.toggleSelection(item.uri.toString())
            } else {
                query.trim().takeIf { it.isNotBlank() }?.let { viewModel.addRecentSearch(it) }
                viewModel.setInitialDetailItem(item, BucketNames.SEARCH_TEXT)
                onPhotoClick(item.id, "search_text", query)
            }
        }
    }
    val onSmartClick = remember(onPhotoClick, query, viewModel, isSelectionMode) {
        { item: GalleryItem ->
            if (isSelectionMode) {
                viewModel.toggleSelection(item.uri.toString())
            } else {
                query.trim().takeIf { it.isNotBlank() }?.let { viewModel.addRecentSearch(it) }
                viewModel.setInitialDetailItem(item, BucketNames.SEARCH_SMART)
                onPhotoClick(item.id, "search_smart", query)
            }
        }
    }

    val onLongClickItem = remember(viewModel) {
        { item: GalleryItem ->
            viewModel.toggleSelection(item.uri.toString())
        }
    }

    val lazyGridState = rememberLazyGridState()

    val totalMatches = ftsResults.size + smartResults.size

    val ocrCount = remember(ftsResults) { ftsResults.count { it.matchType == "OCR" } }
    val nameCount = remember(ftsResults) { ftsResults.count { it.matchType == "NAME" } }
    val formatCount = remember(ftsResults) { ftsResults.count { it.matchType == "FORMAT" } }
    val semanticCount = remember(smartResults, ftsResults) {
        smartResults.size + ftsResults.count { it.matchType == "SEMANTIC" }
    }
    val albumCount = remember(matchingAlbums, ftsResults) {
        matchingAlbums.size + ftsResults.count { it.matchType == "ALBUM" }
    }
    val locationCount = remember(ftsResults) { ftsResults.count { it.matchType == "LOCATION" } }
    val dateCount = remember(ftsResults) { ftsResults.count { it.matchType == "DATE" } }

    val ocrItems = remember(ftsResults) { ftsResults.filter { it.matchType == "OCR" } }
    val nameItems = remember(ftsResults) { ftsResults.filter { it.matchType == "NAME" } }
    val formatItems = remember(ftsResults) { ftsResults.filter { it.matchType == "FORMAT" } }
    val allSemanticItems = remember(smartResults, ftsResults) {
        smartResults + ftsResults.filter { it.matchType == "SEMANTIC" }
    }
    val albumMedia = remember(ftsResults) { ftsResults.filter { it.matchType == "ALBUM" } }
    val locItems = remember(ftsResults) { ftsResults.filter { it.matchType == "LOCATION" } }
    val dateItems = remember(ftsResults) { ftsResults.filter { it.matchType == "DATE" } }

    val catAllLabel = stringResource(R.string.search_cat_all)
    val catPeopleLabel = stringResource(R.string.people_title)
    val catOcrLabel = stringResource(R.string.search_cat_ocr)
    val catNameLabel = stringResource(R.string.search_cat_file_name)
    val catFormatLabel = stringResource(R.string.search_cat_format)
    val catVisualLabel = stringResource(R.string.search_cat_visual)
    val catAlbumsLabel = stringResource(R.string.search_cat_albums)
    val catLocationLabel = stringResource(R.string.search_cat_location)
    val catDateLabel = stringResource(R.string.search_cat_date)

    val categories = remember(
        ocrCount, nameCount, formatCount, semanticCount, albumCount, locationCount, dateCount,
        totalMatches, matchingAlbums.size, matchingPeople.size,
        catAllLabel, catPeopleLabel, catOcrLabel, catNameLabel, catFormatLabel,
        catVisualLabel, catAlbumsLabel, catLocationLabel, catDateLabel
    ) {
        val list = mutableListOf<SearchFilterCategory>()
        val total = totalMatches + matchingAlbums.size + matchingPeople.size
        list.add(SearchFilterCategory("ALL", catAllLabel, total))
        if (matchingPeople.isNotEmpty()) list.add(SearchFilterCategory("PEOPLE", catPeopleLabel, matchingPeople.size))
        if (ocrCount > 0) list.add(SearchFilterCategory("OCR", catOcrLabel, ocrCount))
        if (nameCount > 0) list.add(SearchFilterCategory("NAME", catNameLabel, nameCount))
        if (formatCount > 0) list.add(SearchFilterCategory("FORMAT", catFormatLabel, formatCount))
        if (semanticCount > 0) list.add(SearchFilterCategory("SEMANTIC", catVisualLabel, semanticCount))
        if (albumCount > 0) list.add(SearchFilterCategory("ALBUM", catAlbumsLabel, albumCount))
        if (locationCount > 0) list.add(SearchFilterCategory("LOCATION", catLocationLabel, locationCount))
        if (dateCount > 0) list.add(SearchFilterCategory("DATE", catDateLabel, dateCount))
        list
    }

    val summaryText = when (selectedFilter) {
        "ALL" -> when {
            totalMatches > 0 && matchingAlbums.isNotEmpty() -> {
                val resText = if (totalMatches == 1) stringResource(R.string.search_result_one) else stringResource(R.string.search_result_many, totalMatches)
                val albText = if (matchingAlbums.size == 1) stringResource(R.string.album_count_one) else stringResource(R.string.album_count_many, matchingAlbums.size)
                stringResource(R.string.search_summary_all_with_albums, resText, albText)
            }

            totalMatches > 0 ->
                if (totalMatches == 1) stringResource(R.string.search_result_one) else stringResource(R.string.search_result_many, totalMatches)

            matchingPeople.isNotEmpty() ->
                if (matchingPeople.size == 1) stringResource(R.string.search_person_one) else stringResource(R.string.search_person_many, matchingPeople.size)

            else ->
                if (matchingAlbums.size == 1) stringResource(R.string.album_count_one) else stringResource(R.string.album_count_many, matchingAlbums.size)
        }

        "PEOPLE" -> if (matchingPeople.size == 1) stringResource(R.string.search_person_one) else stringResource(R.string.search_person_many, matchingPeople.size)

        "OCR" -> if (ocrCount == 1) stringResource(R.string.search_match_ocr_one) else stringResource(R.string.search_match_ocr_many, ocrCount)

        "NAME" -> if (nameCount == 1) stringResource(R.string.search_match_name_one) else stringResource(R.string.search_match_name_many, nameCount)

        "FORMAT" -> if (formatCount == 1) stringResource(R.string.search_match_format_one) else stringResource(R.string.search_match_format_many, formatCount)

        "SEMANTIC" -> if (semanticCount == 1) stringResource(R.string.search_match_visual_one) else stringResource(R.string.search_match_visual_many, semanticCount)

        "ALBUM" -> if (albumCount == 1) stringResource(R.string.search_match_album_one) else stringResource(R.string.search_match_album_many, albumCount)

        "LOCATION" -> if (locationCount == 1) stringResource(R.string.search_match_location_one) else stringResource(R.string.search_match_location_many, locationCount)

        "DATE" -> if (dateCount == 1) stringResource(R.string.search_match_date_one) else stringResource(R.string.search_match_date_many, dateCount)

        else -> if (totalMatches == 1) stringResource(R.string.search_result_one) else stringResource(R.string.search_result_many, totalMatches)
    }

    val showMixedMatchBadges = categories.size > 2

    val screenWidthDp = rememberScreenWidthDp()
    val searchCols = ResponsiveLayoutHelper.adaptiveMediaGridColumns(4, screenWidthDp)
    val searchSpacing = if (screenWidthDp >= 600) 5.dp else 2.dp

    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(searchCols),
            state = lazyGridState,
            verticalArrangement = Arrangement.spacedBy(searchSpacing),
            horizontalArrangement = Arrangement.spacedBy(searchSpacing),
            contentPadding = PaddingValues(start = searchSpacing, end = searchSpacing, top = 4.dp, bottom = 96.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Quiet single-line result count (no heavy banner card)
            item(span = { GridItemSpan(searchCols) }) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            // Lightweight match-source filter strip only when no metadata filters are active and 2+ match types exist
            if (activeFilterCount == 0 && categories.size > 2) {
                item(span = { GridItemSpan(4) }) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        items(categories, key = { it.key }) { cat ->
                            val isSelected = selectedFilter == cat.key
                            val containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
                            val contentColor = if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }

                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedFilter = cat.key
                                },
                                shape = ShapeFull,
                                color = containerColor,
                                contentColor = contentColor,
                                shadowElevation = 0.dp
                            ) {
                                Text(
                                    text = "${cat.title} · ${cat.count}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = contentColor,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ── Render Content based on selectedFilter ──
            when (selectedFilter) {
                "ALL" -> {
                    // Matching People Section
                    if (matchingPeople.isNotEmpty()) {
                        item(span = { GridItemSpan(4) }) {
                            PhotonSectionHeader(title = stringResource(R.string.search_section_people))
                        }
                        item(span = { GridItemSpan(4) }) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(matchingPeople, key = { it.id }) { person ->
                                    PersonSearchCard(
                                        person = person,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            person.name?.takeIf { it.isNotBlank() }?.let { viewModel.addRecentSearch(it) }; onPersonClick(person.id)
                                        }
                                    )
                                }
                            }
                        }
                        item(span = { GridItemSpan(4) }) {
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }

                    // Matching Albums Section
                    if (matchingAlbums.isNotEmpty()) {
                        item(span = { GridItemSpan(4) }) {
                            PhotonSectionHeader(title = stringResource(R.string.section_albums))
                        }
                        item(span = { GridItemSpan(4) }) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(matchingAlbums, key = { it.bucketName }) { album ->
                                    AlbumSearchCard(
                                        album = album,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            query.trim().takeIf { it.isNotBlank() }?.let { viewModel.addRecentSearch(it) }
                                            onAlbumClick(album.bucketName)
                                        }
                                    )
                                }
                            }
                        }
                        item(span = { GridItemSpan(4) }) {
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }

                    // Photos & Videos (Direct Matches or Composable Filter Results)
                    if (ftsResults.isNotEmpty()) {
                        val showFullDirectGrid = smartResults.isEmpty() && matchingAlbums.isEmpty() && matchingPeople.isEmpty()
                        if (!showFullDirectGrid) {
                            item(span = { GridItemSpan(4) }) {
                                PhotonSectionHeader(title = stringResource(R.string.nav_photos))
                            }
                        }
                        searchMediaGrid(
                            items = if (showFullDirectGrid) ftsResults else ftsResults.take(12),
                            keyPrefix = "fts_grid",
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onClick = onFtsClick,
                            onLongClick = onLongClickItem,
                            selectedUris = selectedUris,
                            favoriteIds = favoriteIds,
                            favoriteIconVector = favoriteIconVector,
                            showMatchBadge = { showMixedMatchBadges || it.matchType in setOf("OCR", "SEMANTIC", "LOCATION") },
                            onBoundsChanged = onCellBoundsChanged
                        )
                        if (!showFullDirectGrid && ftsResults.size > 12) {
                            item(span = { GridItemSpan(4) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            query.trim().takeIf { it.isNotBlank() }?.let { viewModel.addRecentSearch(it) }
                                            viewModel.setBucket("search_text")
                                            onAlbumClick("search_text")
                                        },
                                        shape = ShapeFull,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = stringResource(R.string.search_show_all_fts, ftsResults.size),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Separator
                    if (ftsResults.isNotEmpty() && smartResults.isNotEmpty()) {
                        item(span = { GridItemSpan(4) }) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                        }
                    }

                    // Semantic Matches
                    if (smartResults.isNotEmpty()) {
                        val inlineSemanticLimit = if (ftsResults.isEmpty() && matchingAlbums.isEmpty() && matchingPeople.isEmpty()) 24 else 12
                        item(span = { GridItemSpan(4) }) {
                            PhotonSectionHeader(title = stringResource(R.string.search_section_semantic))
                        }
                        searchMediaGrid(
                            items = smartResults.take(inlineSemanticLimit),
                            keyPrefix = "smart_grid",
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onClick = onSmartClick,
                            onLongClick = onLongClickItem,
                            selectedUris = selectedUris,
                            favoriteIds = favoriteIds,
                            favoriteIconVector = favoriteIconVector,
                            showMatchBadge = { true },
                            onBoundsChanged = onCellBoundsChanged
                        )
                        if (smartResults.size > inlineSemanticLimit) {
                            item(span = { GridItemSpan(4) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            query.trim().takeIf { it.isNotBlank() }?.let { viewModel.addRecentSearch(it) }
                                            viewModel.setBucket("search_smart")
                                            onAlbumClick("search_smart")
                                        },
                                        shape = ShapeFull,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = stringResource(R.string.search_show_all_semantic, smartResults.size),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Helpful coverage note when only partial / unindexed semantic coverage exists
                    val showSemanticStatus = when {
                        smartSearchStatus.isModelDownloading || smartSearchStatus.isIndexing -> true

                        !smartSearchStatus.modelDownloaded -> !isSearchAiBannerDismissed

                        else ->
                            smartSearchStatus.totalCount > 0 &&
                                smartSearchStatus.indexedCount < smartSearchStatus.totalCount &&
                                smartResults.isEmpty()
                    }
                    if (showSemanticStatus) {
                        item(span = { GridItemSpan(4) }) {
                            SemanticStatusBanner(
                                status = smartSearchStatus,
                                onOpenSettings = onOpenSmartSearchSettings,
                                onStartIndexing = onStartIndexing,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                "PEOPLE" -> {
                    item(span = { GridItemSpan(4) }) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(matchingPeople, key = { it.id }) { person ->
                                PersonSearchCard(
                                    person = person,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        person.name?.takeIf { it.isNotBlank() }?.let { viewModel.addRecentSearch(it) }; onPersonClick(person.id)
                                    }
                                )
                            }
                        }
                    }
                }

                "OCR" -> {
                    searchMediaGrid(
                        items = ocrItems,
                        keyPrefix = "ocr_filter",
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onFtsClick,
                        onLongClick = onLongClickItem,
                        selectedUris = selectedUris,
                        favoriteIds = favoriteIds,
                        favoriteIconVector = favoriteIconVector,
                        showMatchBadge = { true },
                        onBoundsChanged = onCellBoundsChanged
                    )
                }

                "NAME" -> {
                    searchMediaGrid(
                        items = nameItems,
                        keyPrefix = "name_filter",
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onFtsClick,
                        onLongClick = onLongClickItem,
                        selectedUris = selectedUris,
                        favoriteIds = favoriteIds,
                        favoriteIconVector = favoriteIconVector,
                        showMatchBadge = { true },
                        onBoundsChanged = onCellBoundsChanged
                    )
                }

                "FORMAT" -> {
                    searchMediaGrid(
                        items = formatItems,
                        keyPrefix = "format_filter",
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onFtsClick,
                        onLongClick = onLongClickItem,
                        selectedUris = selectedUris,
                        favoriteIds = favoriteIds,
                        favoriteIconVector = favoriteIconVector,
                        showMatchBadge = { true },
                        onBoundsChanged = onCellBoundsChanged
                    )
                }

                "SEMANTIC" -> {
                    searchMediaGrid(
                        items = allSemanticItems,
                        keyPrefix = "semantic_filter",
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onSmartClick,
                        onLongClick = onLongClickItem,
                        selectedUris = selectedUris,
                        favoriteIds = favoriteIds,
                        favoriteIconVector = favoriteIconVector,
                        showMatchBadge = { true },
                        onBoundsChanged = onCellBoundsChanged
                    )
                }

                "ALBUM" -> {
                    if (matchingAlbums.isNotEmpty()) {
                        item(span = { GridItemSpan(4) }) {
                            PhotonSectionHeader(title = stringResource(R.string.search_section_matching_albums))
                        }
                        item(span = { GridItemSpan(4) }) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(matchingAlbums, key = { it.bucketName }) { album ->
                                    AlbumSearchCard(
                                        album = album,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            query.trim().takeIf { it.isNotBlank() }?.let { viewModel.addRecentSearch(it) }
                                            onAlbumClick(album.bucketName)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (albumMedia.isNotEmpty()) {
                        item(span = { GridItemSpan(4) }) {
                            PhotonSectionHeader(title = stringResource(R.string.search_section_photos_in_albums))
                        }
                        searchMediaGrid(
                            items = albumMedia,
                            keyPrefix = "album_media",
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onClick = onFtsClick,
                            onLongClick = onLongClickItem,
                            selectedUris = selectedUris,
                            favoriteIds = favoriteIds,
                            favoriteIconVector = favoriteIconVector,
                            showMatchBadge = { true },
                            onBoundsChanged = onCellBoundsChanged
                        )
                    }
                }

                "LOCATION" -> {
                    searchMediaGrid(
                        items = locItems,
                        keyPrefix = "location_filter",
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onFtsClick,
                        onLongClick = onLongClickItem,
                        selectedUris = selectedUris,
                        favoriteIds = favoriteIds,
                        favoriteIconVector = favoriteIconVector,
                        showMatchBadge = { true },
                        onBoundsChanged = onCellBoundsChanged
                    )
                }

                "DATE" -> {
                    searchMediaGrid(
                        items = dateItems,
                        keyPrefix = "date_filter",
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onFtsClick,
                        onLongClick = onLongClickItem,
                        selectedUris = selectedUris,
                        favoriteIds = favoriteIds,
                        favoriteIconVector = favoriteIconVector,
                        showMatchBadge = { true },
                        onBoundsChanged = onCellBoundsChanged
                    )
                }
            }
        }

        ExpressiveScrollBar(
            gridState = lazyGridState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = 4.dp, bottom = 96.dp)
        )
    }
}

private fun LazyGridScope.searchMediaGrid(
    items: List<GalleryItem>,
    keyPrefix: String,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onClick: (GalleryItem) -> Unit,
    onLongClick: (GalleryItem) -> Unit,
    selectedUris: Set<String>,
    favoriteIds: Set<String>,
    favoriteIconVector: ImageVector,
    showMatchBadge: (GalleryItem) -> Boolean,
    onBoundsChanged: (String, Rect) -> Unit
) {
    items(items = items, key = { "${keyPrefix}_${it.id}" }) { item ->
        OptimizedThumbnailCell(
            item = item,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
            onClick = onClick,
            onLongClick = onLongClick,
            isSelected = selectedUris.contains(item.uri.toString()),
            favoriteIconVector = favoriteIconVector,
            isFavorite = favoriteIds.contains(item.id),
            showMatchBadge = showMatchBadge(item),
            useContainerTransform = true,
            onBoundsChanged = onBoundsChanged
        )
    }
}

@Composable
private fun AlbumSearchCard(
    album: AlbumBucket,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 0.dp,
        modifier = modifier
            .width(136.dp)
            .height(94.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (album.coverUri != android.net.Uri.EMPTY) {
                AsyncImage(
                    model = album.coverUri,
                    contentDescription = album.bucketName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_photo_album),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.78f)
                            )
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Column {
                    Text(
                        text = album.bucketName,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (album.itemCount == 1) stringResource(R.string.media_count_single, 1)
                        else stringResource(R.string.media_count_multiple, album.itemCount),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun PersonSearchCard(
    person: PersonEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .width(84.dp)
            .height(100.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val cropPath = person.coverCropPath
            if (!cropPath.isNullOrBlank() && File(cropPath).exists()) {
                PhotonAsyncImage(
                    data = File(cropPath),
                    contentDescription = person.name ?: stringResource(R.string.person_fallback),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    crossfade = true,
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.78f)
                            )
                        )
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = person.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 4.dp)
                    )
                    Text(
                        text = "${person.faceCount}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
