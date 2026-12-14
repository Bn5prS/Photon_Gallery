package com.inferno.gallery.ui

import androidx.compose.ui.res.stringResource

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import com.inferno.gallery.ui.utils.rememberExistingFile
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.ui.theme.ShapeMedium
import java.io.File
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.ui.components.PhotonEmptyState
import com.inferno.gallery.ui.components.PhotonSectionHeader
import com.inferno.gallery.ui.theme.ExpressiveShapes
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import androidx.compose.ui.res.vectorResource
import com.inferno.gallery.R
import androidx.compose.ui.graphics.vector.ImageVector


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
    val requestNotificationPermission =
        com.inferno.gallery.ui.components.rememberNotificationPermissionRequest()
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
        mutableStateOf<com.inferno.gallery.ui.components.SearchFilterSheetPage?>(null)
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
                androidx.compose.foundation.text.BasicTextField(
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
                            filterSheetPage = com.inferno.gallery.ui.components.SearchFilterSheetPage.MAIN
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
                            filterSheetPage = com.inferno.gallery.ui.components.SearchFilterSheetPage.MAIN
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
            com.inferno.gallery.ui.components.ActiveSearchFilterStrip(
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
                (fadeIn(MotionTokens.gentleSpring()) +
                    scaleIn(MotionTokens.gentleSpring(), initialScale = 0.95f))
                    .togetherWith(fadeOut(MotionTokens.gentleSpring()) +
                        scaleOut(MotionTokens.gentleSpring(), targetScale = 0.95f))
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
                    onStartIndexing = {
                        requestNotificationPermission()
                        viewModel.startSmartSearchIndexing()
                    },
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
                    onStartIndexing = {
                        requestNotificationPermission()
                        viewModel.startSmartSearchIndexing()
                    }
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
                    onStartIndexing = {
                        requestNotificationPermission()
                        viewModel.startSmartSearchIndexing()
                    },
                    query = query,
                    viewModel = viewModel
                )
            }
        }
    }

    filterSheetPage?.let { initialPage ->
        com.inferno.gallery.ui.components.SearchFiltersSheet(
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

@Composable
private fun EmptySearchState(
    recentSearches: List<String>,
    topPeople: List<PersonEntity>,
    smartSearchStatus: SmartSearchStatus,
    onPersonClick: (Long) -> Unit,
    onRecentSearchClick: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onOpenSmartSearchSettings: () -> Unit,
    onStartIndexing: () -> Unit,
    viewModel: GalleryViewModel
) {
    val haptic = LocalHapticFeedback.current
    val isSearchAiBannerDismissed by viewModel.isSearchAiBannerDismissed.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!smartSearchStatus.modelDownloaded && !smartSearchStatus.isModelDownloading) {
            if (!isSearchAiBannerDismissed) {
                item(key = "offline_scene_search_pill") {
                    OfflineSceneSearchPill(
                        onSetupClick = onOpenSmartSearchSettings,
                        onDismissClick = { viewModel.dismissSearchAiBanner() }
                    )
                }
            }
        } else if (smartSearchStatus.isModelDownloading || smartSearchStatus.isIndexing ||
            (smartSearchStatus.totalCount > 0 && smartSearchStatus.indexedCount < smartSearchStatus.totalCount)
        ) {
            item(key = "semantic_status_banner") {
                SemanticStatusBanner(
                    status = smartSearchStatus,
                    onOpenSettings = onOpenSmartSearchSettings,
                    onStartIndexing = onStartIndexing
                )
            }
        }

        // ── People (Squircle portraits matching redesigned People screen) ────
        if (topPeople.isNotEmpty()) {
            item(key = "people_header") {
                Text(
                    text = stringResource(R.string.people_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
            }
            item(key = "people_row") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(topPeople, key = { it.id }) { person ->
                        PersonSearchCard(
                            person = person,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                person.name?.takeIf { it.isNotBlank() }?.let { viewModel.addRecentSearch(it) }
                                onPersonClick(person.id)
                            }
                        )
                    }
                }
            }
        }

        // ── Recent Searches (M3E Segmented List + Per-Item Remove) ───────────
        if (recentSearches.isNotEmpty()) {
            item(key = "recent_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.search_recent_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.clearRecentSearches()
                        },
                        shape = ShapeFull,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_clear_all),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            item(key = "recent_segmented_list") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    recentSearches.forEachIndexed { index, recentQuery ->
                        val rowShape = when {
                            recentSearches.size == 1 -> androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
                            index == 0 -> androidx.compose.foundation.shape.RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                            index == recentSearches.lastIndex -> androidx.compose.foundation.shape.RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                            else -> androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
                        }
                        Surface(
                            shape = rowShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRecentSearchClick(recentQuery)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_history),
                                    contentDescription = stringResource(R.string.cd_recent),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = recentQuery,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.updateSearchQuery(recentQuery)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_north_west),
                                        contentDescription = stringResource(R.string.cd_insert_query),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onRemoveRecentSearch(recentQuery)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                        contentDescription = stringResource(R.string.cd_remove_recent),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (recentSearches.isEmpty() && topPeople.isEmpty()) {
            item(key = "search_empty_fallback") {
                PhotonEmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_search),
                    title = stringResource(R.string.search_empty_title),
                    subtitle = stringResource(R.string.search_empty_subtitle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp)
                )
            }
        }
    }
}

@Composable
private fun OfflineSceneSearchPill(
    onSetupClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = ShapeFull,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_search_sparkle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.search_pill_offline_ai),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.search_banner_btn_setup),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(ShapeFull)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSetupClick()
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDismissClick()
                },
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                    contentDescription = stringResource(R.string.action_close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun SemanticStatusBanner(
    status: SmartSearchStatus,
    onOpenSettings: () -> Unit,
    onStartIndexing: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val progress = if (status.totalCount > 0) {
        (status.indexedCount.toFloat() / status.totalCount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = ShapeLarge,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = ImageVector.vectorResource(
                                if (!status.modelDownloaded) R.drawable.ic_ms_download else R.drawable.ic_ms_search_sparkle
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val title = when {
                        status.isModelDownloading -> stringResource(R.string.search_banner_downloading_title)
                        !status.modelDownloaded -> stringResource(R.string.search_banner_not_setup_title)
                        status.isIndexing -> stringResource(R.string.search_banner_indexing_title)
                        status.indexedCount == 0 -> stringResource(R.string.search_banner_unindexed_title)
                        else -> stringResource(R.string.search_banner_partial_title, status.indexedCount, status.totalCount)
                    }
                    val subtitle = when {
                        status.isModelDownloading -> stringResource(R.string.search_banner_downloading_sub, status.modelDownloadProgress)
                        !status.modelDownloaded -> stringResource(R.string.search_banner_not_setup_sub)
                        status.isIndexing -> stringResource(R.string.search_banner_indexing_sub, status.indexedCount, status.totalCount, (progress * 100).toInt())
                        status.indexedCount == 0 -> stringResource(R.string.search_banner_unindexed_sub)
                        else -> stringResource(R.string.search_banner_partial_sub, status.totalCount - status.indexedCount)
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!status.isModelDownloading && !status.isIndexing) {
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (!status.modelDownloaded) onOpenSettings() else onStartIndexing()
                        },
                        shape = ShapeFull,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(if (!status.modelDownloaded) R.string.search_banner_btn_setup else R.string.search_banner_btn_index),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }

            if (status.isModelDownloading || status.isIndexing) {
                LinearProgressIndicator(
                    progress = {
                        if (status.isModelDownloading) (status.modelDownloadProgress / 100f).coerceIn(0f, 1f)
                        else progress
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchingState() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ContainedLoadingIndicator(
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = stringResource(R.string.search_in_progress),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NoResultsState(
    query: String,
    activeFilterCount: Int = 0,
    smartSearchStatus: SmartSearchStatus,
    onClear: () -> Unit,
    onOpenSmartSearchSettings: () -> Unit,
    onStartIndexing: () -> Unit
) {
    val customSubtitle = when {
        activeFilterCount > 0 && query.isBlank() ->
            stringResource(R.string.search_empty_filters_only, activeFilterCount)
        activeFilterCount > 0 ->
            if (activeFilterCount == 1) stringResource(R.string.search_empty_query_with_filters_one, query)
            else stringResource(R.string.search_empty_query_with_filters_many, query, activeFilterCount)
        !smartSearchStatus.modelDownloaded ->
            stringResource(R.string.search_empty_no_model, query)
        smartSearchStatus.totalCount > 0 && smartSearchStatus.indexedCount == 0 && !smartSearchStatus.isIndexing ->
            stringResource(R.string.search_empty_not_indexed)
        smartSearchStatus.isIndexing ->
            stringResource(R.string.search_empty_still_indexing, smartSearchStatus.indexedCount, smartSearchStatus.totalCount)
        else -> stringResource(R.string.search_no_results_subtitle)
    }

    PhotonEmptyState(
        icon = ImageVector.vectorResource(R.drawable.ic_ms_search),
        title = if (query.isBlank() && activeFilterCount > 0) stringResource(R.string.search_empty_no_matching_media) else stringResource(R.string.search_no_results_title, query),
        subtitle = customSubtitle,
        shape = ExpressiveShapes.Clover8Leaf,
        modifier = Modifier.fillMaxSize(),
        action = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = onClear,
                    shape = ShapeFull
                ) {
                    Text(
                        text = stringResource(R.string.search_clear_button),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
                if (!smartSearchStatus.modelDownloaded && !smartSearchStatus.isModelDownloading) {
                    FilledTonalButton(
                        onClick = onOpenSmartSearchSettings,
                        shape = ShapeFull,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.search_btn_setup_ai),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                } else if (smartSearchStatus.modelDownloaded && !smartSearchStatus.isIndexing &&
                    smartSearchStatus.totalCount > 0 && smartSearchStatus.indexedCount < smartSearchStatus.totalCount
                ) {
                    FilledTonalButton(
                        onClick = onStartIndexing,
                        shape = ShapeFull,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.search_btn_index_photos),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    )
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

    val visibleCellBounds = remember { mutableMapOf<String, androidx.compose.ui.geometry.Rect>() }
    val onCellBoundsChanged = remember {
        { key: String, rect: androidx.compose.ui.geometry.Rect ->
            visibleCellBounds[key] = rect
        }
    }
    DisposableEffect(Unit) {
        val resolver: (String) -> androidx.compose.ui.geometry.Rect? = { key -> visibleCellBounds[key] }
        com.inferno.gallery.ui.components.MediaTransitionRegistry.registerResolver(resolver)
        onDispose {
            com.inferno.gallery.ui.components.MediaTransitionRegistry.unregisterResolver(resolver)
        }
    }

    val onFtsClick = remember(onPhotoClick, query, viewModel, isSelectionMode) {
        { item: GalleryItem ->
            if (isSelectionMode) {
                viewModel.toggleSelection(item.uri.toString())
            } else {
                query.trim().takeIf { it.isNotBlank() }?.let { viewModel.addRecentSearch(it) }
                viewModel.setInitialDetailItem(item, com.inferno.gallery.data.BucketNames.SEARCH_TEXT)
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
                viewModel.setInitialDetailItem(item, com.inferno.gallery.data.BucketNames.SEARCH_SMART)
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

    val screenWidthDp = com.inferno.gallery.ui.utils.rememberScreenWidthDp()
    val searchCols = com.inferno.gallery.ui.utils.ResponsiveLayoutHelper.adaptiveMediaGridColumns(4, screenWidthDp)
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
                    items(
                        items = if (showFullDirectGrid) ftsResults else ftsResults.take(12),
                        key = { "fts_grid_${it.id}" }
                    ) { item ->
                        val isSelected = selectedUris.contains(item.uri.toString())
                        val isFav = favoriteIds.contains(item.id)
                        com.inferno.gallery.ui.components.OptimizedThumbnailCell(
                            item = item,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onClick = onFtsClick,
                            onLongClick = onLongClickItem,
                            isSelected = isSelected,
                            favoriteIconVector = favoriteIconVector,
                            isFavorite = isFav,
                            showMatchBadge = showMixedMatchBadges || item.matchType in setOf("OCR", "SEMANTIC", "LOCATION"),
                            useContainerTransform = true,
                            onBoundsChanged = onCellBoundsChanged
                        )
                    }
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
                    items(
                        items = smartResults.take(inlineSemanticLimit),
                        key = { "smart_grid_${it.id}" }
                    ) { item ->
                        val isSelected = selectedUris.contains(item.uri.toString())
                        val isFav = favoriteIds.contains(item.id)
                        com.inferno.gallery.ui.components.OptimizedThumbnailCell(
                            item = item,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onClick = onSmartClick,
                            onLongClick = onLongClickItem,
                            isSelected = isSelected,
                            favoriteIconVector = favoriteIconVector,
                            isFavorite = isFav,
                            showMatchBadge = true,
                            useContainerTransform = true,
                            onBoundsChanged = onCellBoundsChanged
                        )
                    }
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
                    else -> smartSearchStatus.totalCount > 0 &&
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
                items(
                    items = ocrItems,
                    key = { "ocr_filter_${it.id}" }
                ) { item ->
                    val isSelected = selectedUris.contains(item.uri.toString())
                    val isFav = favoriteIds.contains(item.id)
                    com.inferno.gallery.ui.components.OptimizedThumbnailCell(
                        item = item,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onFtsClick,
                        onLongClick = onLongClickItem,
                        isSelected = isSelected,
                        favoriteIconVector = favoriteIconVector,
                        isFavorite = isFav,
                        showMatchBadge = true,
                        useContainerTransform = true,
                        onBoundsChanged = onCellBoundsChanged
                    )
                }
            }
            "NAME" -> {
                items(
                    items = nameItems,
                    key = { "name_filter_${it.id}" }
                ) { item ->
                    val isSelected = selectedUris.contains(item.uri.toString())
                    val isFav = favoriteIds.contains(item.id)
                    com.inferno.gallery.ui.components.OptimizedThumbnailCell(
                        item = item,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onFtsClick,
                        onLongClick = onLongClickItem,
                        isSelected = isSelected,
                        favoriteIconVector = favoriteIconVector,
                        isFavorite = isFav,
                        showMatchBadge = true,
                        useContainerTransform = true,
                        onBoundsChanged = onCellBoundsChanged
                    )
                }
            }
            "FORMAT" -> {
                items(
                    items = formatItems,
                    key = { "format_filter_${it.id}" }
                ) { item ->
                    val isSelected = selectedUris.contains(item.uri.toString())
                    val isFav = favoriteIds.contains(item.id)
                    com.inferno.gallery.ui.components.OptimizedThumbnailCell(
                        item = item,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onFtsClick,
                        onLongClick = onLongClickItem,
                        isSelected = isSelected,
                        favoriteIconVector = favoriteIconVector,
                        isFavorite = isFav,
                        showMatchBadge = true,
                        useContainerTransform = true,
                        onBoundsChanged = onCellBoundsChanged
                    )
                }
            }
            "SEMANTIC" -> {
                items(
                    items = allSemanticItems,
                    key = { "semantic_filter_${it.id}" }
                ) { item ->
                    val isSelected = selectedUris.contains(item.uri.toString())
                    val isFav = favoriteIds.contains(item.id)
                    com.inferno.gallery.ui.components.OptimizedThumbnailCell(
                        item = item,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onSmartClick,
                        onLongClick = onLongClickItem,
                        isSelected = isSelected,
                        favoriteIconVector = favoriteIconVector,
                        isFavorite = isFav,
                        showMatchBadge = true,
                        useContainerTransform = true,
                        onBoundsChanged = onCellBoundsChanged
                    )
                }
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
                    items(
                        items = albumMedia,
                        key = { "album_media_${it.id}" }
                    ) { item ->
                        val isSelected = selectedUris.contains(item.uri.toString())
                        val isFav = favoriteIds.contains(item.id)
                        com.inferno.gallery.ui.components.OptimizedThumbnailCell(
                            item = item,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onClick = onFtsClick,
                            onLongClick = onLongClickItem,
                            isSelected = isSelected,
                            favoriteIconVector = favoriteIconVector,
                            isFavorite = isFav,
                            showMatchBadge = true,
                            useContainerTransform = true,
                            onBoundsChanged = onCellBoundsChanged
                        )
                    }
                }
            }
            "LOCATION" -> {
                items(
                    items = locItems,
                    key = { "location_filter_${it.id}" }
                ) { item ->
                    val isSelected = selectedUris.contains(item.uri.toString())
                    val isFav = favoriteIds.contains(item.id)
                    com.inferno.gallery.ui.components.OptimizedThumbnailCell(
                        item = item,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onFtsClick,
                        onLongClick = onLongClickItem,
                        isSelected = isSelected,
                        favoriteIconVector = favoriteIconVector,
                        isFavorite = isFav,
                        showMatchBadge = true,
                        useContainerTransform = true,
                        onBoundsChanged = onCellBoundsChanged
                    )
                }
            }
            "DATE" -> {
                items(
                    items = dateItems,
                    key = { "date_filter_${it.id}" }
                ) { item ->
                    val isSelected = selectedUris.contains(item.uri.toString())
                    val isFav = favoriteIds.contains(item.id)
                    com.inferno.gallery.ui.components.OptimizedThumbnailCell(
                        item = item,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onClick = onFtsClick,
                        onLongClick = onLongClickItem,
                        isSelected = isSelected,
                        favoriteIconVector = favoriteIconVector,
                        isFavorite = isFav,
                        showMatchBadge = true,
                        useContainerTransform = true,
                        onBoundsChanged = onCellBoundsChanged
                    )
                }
            }
        }
    }

    com.inferno.gallery.ui.components.ExpressiveScrollBar(
        gridState = lazyGridState,
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(top = 4.dp, bottom = 96.dp)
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
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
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
                                androidx.compose.ui.graphics.Color.Transparent,
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.78f)
                            )
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Column {
                    Text(
                        text = album.bucketName,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = androidx.compose.ui.graphics.Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (album.itemCount == 1) stringResource(R.string.media_count_single, 1)
                        else stringResource(R.string.media_count_multiple, album.itemCount),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonSearchCard(
    person: PersonEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .width(84.dp)
            .height(100.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val context = LocalContext.current
            val cropFile = rememberExistingFile(person.coverCropPath)
            if (cropFile != null) {
                val request = remember(cropFile) {
                    ImageRequest.Builder(context)
                        .data(cropFile)
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = person.name ?: stringResource(R.string.person_fallback),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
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
                                androidx.compose.ui.graphics.Color.Transparent,
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.78f)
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
                        color = androidx.compose.ui.graphics.Color.White,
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
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}


