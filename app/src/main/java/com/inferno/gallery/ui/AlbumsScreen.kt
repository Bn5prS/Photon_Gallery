@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class,
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3Api::class
)

package com.inferno.gallery.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.AlbumLayoutMode
import com.inferno.gallery.ui.components.AlbumShapePickerSheet
import com.inferno.gallery.ui.components.RenameAlbumDialog
import com.inferno.gallery.ui.theme.AlbumShapes
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.utils.ResponsiveLayoutHelper
import com.inferno.gallery.ui.utils.rememberScreenWidthDp
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlbumsScreen(
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    viewModel: GalleryViewModel = viewModel(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onAlbumClick: (String) -> Unit = {},
    onPersonClick: (String) -> Unit = {},
    onNavigateToVault: () -> Unit = {},
    onNavigateToDuplicateCleaner: () -> Unit = {},
    onNavigateToPhotoMap: () -> Unit = {},
    onNavigateToPlacesList: () -> Unit = {},
    onNavigateToPeople: () -> Unit = {},
    onNavigateToAllAlbums: () -> Unit = {},
    onNavigateToPinnedAlbums: () -> Unit = {},
    onCreateCollage: (List<String>) -> Unit = {},
    onCreateStitch: (List<String>) -> Unit = {},
    onOpenEditor: (String) -> Unit = {},
    onChangeCover: (String) -> Unit = {},
    onDeleteCover: (String) -> Unit = {}
) {
    val albums by viewModel.allAlbums.collectAsState()
    val userPinnedAlbums by viewModel.userPinnedAlbums.collectAsState()
    val userPinnedNames by viewModel.userPinnedFolderNames.collectAsState()
    val albumSortOrder by viewModel.albumSortOrder.collectAsState()
    val albumLayoutMode by viewModel.albumLayoutMode.collectAsState()
    val showAlbumSize by viewModel.showAlbumSize.collectAsState()
    val customCovers by viewModel.albumCustomCovers.collectAsState()
    val customShapes by viewModel.albumCustomShapes.collectAsState()
    var shapePickerBucket by remember { mutableStateOf<AlbumBucket?>(null) }
    var albumToRename by remember { mutableStateOf<String?>(null) }
    var albumToDelete by remember { mutableStateOf<AlbumBucket?>(null) }
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    val showEmptyAlbums by viewModel.showEmptyAlbums.collectAsState()
    val screenWidthDp = rememberScreenWidthDp()
    val baseAlbumsGridCellsCount by viewModel.albumsGridCellsCount.collectAsState()
    val albumsGridCellsCount = remember(baseAlbumsGridCellsCount, screenWidthDp) {
        ResponsiveLayoutHelper.adaptiveAlbumGridColumns(baseAlbumsGridCellsCount, screenWidthDp)
    }
    val albumColumnBoost = albumsGridCellsCount - baseAlbumsGridCellsCount
    val pinnedAlbumsStyle by viewModel.pinnedAlbumsStyle.collectAsState()
    var isPinching by remember { mutableStateOf(false) }
    val livePinchScaleAnim = remember { Animatable(1f) }
    val pinchScaleScope = rememberCoroutineScope()

    val unpinnedAlbums = remember(albums, userPinnedNames, showEmptyAlbums) {
        albums.filter {
            it.bucketName != "Favorites" && it.bucketName != "Trash" && it.bucketName != "All" && it.bucketName !in userPinnedNames && (it.itemCount > 0 || showEmptyAlbums)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.setTopBarCollapsed(false)
    }

    Box(modifier = modifier.fillMaxSize()) {
        key(albumLayoutMode, albumSortOrder) {
            val lazyGridState = rememberLazyGridState()

            // Ensure clean top alignment when albums populate or if previously pushed up
            var initialTopResetDone by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(unpinnedAlbums.isNotEmpty()) {
                if (unpinnedAlbums.isNotEmpty() && !initialTopResetDone) {
                    initialTopResetDone = true
                    if (!lazyGridState.isScrollInProgress && lazyGridState.firstVisibleItemIndex > 0) {
                        lazyGridState.scrollToItem(0, 0)
                    }
                }
            }

            LaunchedEffect(viewModel) {
                viewModel.albumsScrollToTopTrigger.collect {
                    lazyGridState.animateScrollToItem(0, 0)
                }
            }

            LaunchedEffect(lazyGridState) {
                snapshotFlow {
                    lazyGridState.firstVisibleItemIndex > 0 || lazyGridState.firstVisibleItemScrollOffset > 32
                }
                    .distinctUntilChanged()
                    .collect { isScrolled ->
                        viewModel.setTopBarCollapsed(isScrolled)
                    }
            }

            val isRefreshing by viewModel.isRefreshing.collectAsState()
            val pullToRefreshState = rememberPullToRefreshState()

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.refreshMedia()
                },
                modifier = Modifier.fillMaxSize(),
                state = pullToRefreshState,
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullToRefreshState,
                        isRefreshing = isRefreshing,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = contentPadding.calculateTopPadding())
                    )
                }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .albumsGridPinchZoom(
                            gridCellsCount = albumsGridCellsCount,
                            onGridCountChange = { newCols ->
                                viewModel.updateAlbumsGridCellsCount((newCols - albumColumnBoost).coerceIn(2, 4))
                            },
                            enabled = albumLayoutMode == AlbumLayoutMode.GRID,
                            haptic = haptic,
                            onPinchScaleChange = { scale ->
                                isPinching = true
                                pinchScaleScope.launch {
                                    livePinchScaleAnim.snapTo(scale.coerceIn(0.75f, 1.30f))
                                }
                            },
                            onPinchEnd = {
                                pinchScaleScope.launch {
                                    livePinchScaleAnim.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = 0.80f,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                    isPinching = false
                                }
                            }
                        )
                ) {
                    LazyVerticalGrid(
                        columns = if (albumLayoutMode == AlbumLayoutMode.LIST) GridCells.Fixed(1) else GridCells.Fixed(albumsGridCellsCount),
                        state = lazyGridState,
                        contentPadding = PaddingValues(
                            start = SpacingTokens.L,
                            end = SpacingTokens.L,
                            top = contentPadding.calculateTopPadding() + SpacingTokens.M,
                            bottom = contentPadding.calculateBottomPadding() + SpacingTokens.XXL
                        ),
                        verticalArrangement = if (albumLayoutMode == AlbumLayoutMode.LIST) {
                            Arrangement.spacedBy(SpacingTokens.S)
                        } else if (screenWidthDp >= 600) {
                            Arrangement.spacedBy(18.dp)
                        } else {
                            Arrangement.spacedBy(SpacingTokens.L)
                        },
                        horizontalArrangement = Arrangement.spacedBy(
                            if (screenWidthDp >= 600) SpacingTokens.M
                            else if (albumsGridCellsCount >= 4) SpacingTokens.S
                            else SpacingTokens.M
                        ),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (albumLayoutMode == AlbumLayoutMode.GRID) {
                                    scaleX = livePinchScaleAnim.value
                                    scaleY = livePinchScaleAnim.value
                                }
                            }
                    ) {
                        if (userPinnedAlbums.isNotEmpty()) {
                            item(key = "section_pinned_shelf", span = { GridItemSpan(maxLineSpan) }) {
                                PinnedAlbumsShelf(
                                    pinnedAlbums = userPinnedAlbums,
                                    customShapes = customShapes,
                                    customCovers = customCovers,
                                    showAlbumSize = showAlbumSize,
                                    gridCellsCount = albumsGridCellsCount,
                                    style = pinnedAlbumsStyle,
                                    onAlbumClick = onAlbumClick,
                                    onSeeAllClick = onNavigateToPinnedAlbums,
                                    onTogglePin = { bucketName ->
                                        viewModel.togglePinAlbum(bucketName) { success ->
                                            if (!success) {
                                                Toast.makeText(context, resources.getString(R.string.toast_max_pinned_albums), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    onChangeCover = { bucketName -> onChangeCover(bucketName) },
                                    onDeleteCover = { bucketName -> onDeleteCover(bucketName) },
                                    onChangeShape = { bucket -> shapePickerBucket = bucket },
                                    onResetShape = { bucketName -> viewModel.removeAlbumCustomShape(bucketName) },
                                    onRename = { bucketName -> albumToRename = bucketName },
                                    onDelete = { bucket -> albumToDelete = bucket },
                                    onHideAlbum = { bucketName ->
                                        viewModel.toggleExcludedFolder(bucketName)
                                        Toast.makeText(context, resources.getString(R.string.toast_album_hidden, bucketName), Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }

                            item(key = "section_all_albums_header", span = { GridItemSpan(maxLineSpan) }) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = SpacingTokens.S, bottom = SpacingTokens.XS),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.section_albums),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val formattedAlbumCount = remember(unpinnedAlbums.size) {
                                        NumberFormat.getInstance(Locale.getDefault()).format(unpinnedAlbums.size)
                                    }
                                    val countText = if (unpinnedAlbums.size == 1) {
                                        stringResource(R.string.album_count_one)
                                    } else {
                                        stringResource(R.string.album_count_many_str, formattedAlbumCount)
                                    }
                                    Text(
                                        text = countText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (albumLayoutMode == AlbumLayoutMode.LIST) {
                            items(
                                items = unpinnedAlbums,
                                key = { "album_${it.bucketName}" },
                                contentType = { "album_list_row" }
                            ) { bucket ->
                                val screenRecName = stringResource(R.string.album_screen_recordings)
                                val displayBucketName = when (bucket.bucketName) {
                                    "Screenrecordings", "Screenrecords", "ScreenRecord" -> screenRecName
                                    else -> bucket.bucketName
                                }
                                val isPinned = bucket.bucketName in userPinnedNames
                                var showCardMenu by remember { mutableStateOf(false) }

                                val albumShape = remember(customShapes, bucket.bucketName) {
                                    AlbumShapes.getShape(customShapes[bucket.bucketName])
                                }

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    AlbumListRow(
                                        bucket = if (displayBucketName == bucket.bucketName) bucket else bucket.copy(bucketName = displayBucketName),
                                        showAlbumSize = showAlbumSize,
                                        customShape = albumShape,
                                        isPinned = isPinned,
                                        onClick = { onAlbumClick(bucket.bucketName) },
                                        onLongPress = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            showCardMenu = true
                                        }
                                    )

                                    // Context menu composed only when opened to avoid per-row overhead while scrolling
                                    if (showCardMenu) {
                                        AlbumDropdownMenu(
                                            expanded = true,
                                            onDismissRequest = { showCardMenu = false },
                                            bucketName = bucket.bucketName,
                                            isUserPinned = isPinned,
                                            hasCustomCover = customCovers.containsKey(bucket.bucketName),
                                            hasCustomShape = customShapes.containsKey(bucket.bucketName),
                                            onTogglePin = {
                                                viewModel.togglePinAlbum(bucket.bucketName) { success ->
                                                    if (!success) {
                                                        Toast.makeText(context, resources.getString(R.string.toast_max_pinned_albums), Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            onChangeCover = { onChangeCover(bucket.bucketName) },
                                            onDeleteCover = { onDeleteCover(bucket.bucketName) },
                                            onChangeShape = { shapePickerBucket = bucket },
                                            onResetShape = { viewModel.removeAlbumCustomShape(bucket.bucketName) },
                                            onRename = { albumToRename = bucket.bucketName },
                                            onDelete = { albumToDelete = bucket },
                                            onHideAlbum = {
                                                viewModel.toggleExcludedFolder(bucket.bucketName)
                                                Toast.makeText(context, resources.getString(R.string.toast_album_hidden, bucket.bucketName), Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            items(
                                items = unpinnedAlbums,
                                key = { "album_${it.bucketName}" },
                                contentType = { "album_grid_card" }
                            ) { bucket ->
                                val screenRecName = stringResource(R.string.album_screen_recordings)
                                val displayBucketName = when (bucket.bucketName) {
                                    "Screenrecordings", "Screenrecords", "ScreenRecord" -> screenRecName
                                    else -> bucket.bucketName
                                }
                                val isPinned = bucket.bucketName in userPinnedNames
                                var showCardMenu by remember { mutableStateOf(false) }

                                val albumShape = remember(customShapes, bucket.bucketName) {
                                    AlbumShapes.getShape(customShapes[bucket.bucketName])
                                }

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    AlbumCard(
                                        sharedTransitionScope = sharedTransitionScope,
                                        animatedVisibilityScope = animatedVisibilityScope,
                                        bucket = if (displayBucketName == bucket.bucketName) bucket else bucket.copy(bucketName = displayBucketName),
                                        sharedKey = "album_container_${bucket.bucketName}",
                                        showAlbumSize = showAlbumSize && albumsGridCellsCount < 4,
                                        customShape = albumShape,
                                        isCompact = albumsGridCellsCount >= 3,
                                        isPinned = isPinned,
                                        onClick = { onAlbumClick(bucket.bucketName) },
                                        onLongPress = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            showCardMenu = true
                                        }
                                    )

                                    if (showCardMenu) {
                                        AlbumDropdownMenu(
                                            expanded = true,
                                            onDismissRequest = { showCardMenu = false },
                                            bucketName = bucket.bucketName,
                                            isUserPinned = isPinned,
                                            hasCustomCover = customCovers.containsKey(bucket.bucketName),
                                            hasCustomShape = customShapes.containsKey(bucket.bucketName),
                                            onTogglePin = {
                                                viewModel.togglePinAlbum(bucket.bucketName) { success ->
                                                    if (!success) {
                                                        Toast.makeText(context, resources.getString(R.string.toast_max_pinned_albums), Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            onChangeCover = { onChangeCover(bucket.bucketName) },
                                            onDeleteCover = { onDeleteCover(bucket.bucketName) },
                                            onChangeShape = { shapePickerBucket = bucket },
                                            onResetShape = { viewModel.removeAlbumCustomShape(bucket.bucketName) },
                                            onRename = { albumToRename = bucket.bucketName },
                                            onDelete = { albumToDelete = bucket },
                                            onHideAlbum = {
                                                viewModel.toggleExcludedFolder(bucket.bucketName)
                                                Toast.makeText(context, resources.getString(R.string.toast_album_hidden, bucket.bucketName), Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val pickerBucket = shapePickerBucket
        if (pickerBucket != null) {
            AlbumShapePickerSheet(
                bucket = pickerBucket,
                currentShapeId = customShapes[pickerBucket.bucketName],
                onShapeSelected = { shapeId ->
                    viewModel.setAlbumCustomShape(pickerBucket.bucketName, shapeId)
                },
                onResetShape = {
                    viewModel.removeAlbumCustomShape(pickerBucket.bucketName)
                },
                onDismissRequest = {
                    shapePickerBucket = null
                }
            )
        }

        albumToRename?.let { targetAlbum ->
            RenameAlbumDialog(
                currentName = targetAlbum,
                onDismissRequest = { albumToRename = null },
                onConfirm = { newName ->
                    viewModel.renameAlbum(targetAlbum, newName)
                }
            )
        }

        albumToDelete?.let { targetAlbum ->
            DeleteAlbumConfirmationDialog(
                bucket = targetAlbum,
                onDismissRequest = { albumToDelete = null },
                onConfirm = {
                    viewModel.deleteAlbum(targetAlbum.bucketName)
                    albumToDelete = null
                }
            )
        }
    }
}

// ── Utility Hub Data Item ──
