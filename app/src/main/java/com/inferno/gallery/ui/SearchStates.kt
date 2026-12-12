package com.inferno.gallery.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.addRecentSearch
import com.inferno.gallery.data.clearRecentSearches
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.ui.components.PhotonEmptyState
import com.inferno.gallery.ui.theme.ExpressiveShapes
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge

@Composable
internal fun EmptySearchState(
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
                            recentSearches.size == 1 -> RoundedCornerShape(18.dp)
                            index == 0 -> RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                            index == recentSearches.lastIndex -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                            else -> RoundedCornerShape(4.dp)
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
internal fun OfflineSceneSearchPill(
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
internal fun SemanticStatusBanner(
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
internal fun SearchingState() {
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
internal fun NoResultsState(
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
