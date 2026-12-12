@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)

package com.inferno.gallery.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.data.AlbumLayoutMode
import com.inferno.gallery.ui.components.AlbumShapePickerSheet
import com.inferno.gallery.ui.components.ExpressiveFilledIconButton
import com.inferno.gallery.ui.components.ExpressiveScrollBar
import com.inferno.gallery.ui.theme.AlbumShapes
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.utils.ResponsiveLayoutHelper
import com.inferno.gallery.ui.utils.rememberScreenWidthDp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllAlbumsScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    galleryViewModel: GalleryViewModel,
    onBackClick: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onChangeCover: (String) -> Unit,
    onDeleteCover: (String) -> Unit
) {
    val albums by galleryViewModel.allAlbums.collectAsState()
    val userPinnedAlbums by galleryViewModel.userPinnedAlbums.collectAsState()
    val userPinnedNames by galleryViewModel.userPinnedFolderNames.collectAsState()
    val albumSortOrder by galleryViewModel.albumSortOrder.collectAsState()
    val albumLayoutMode by galleryViewModel.albumLayoutMode.collectAsState()
    val albumsGridCellsCount by galleryViewModel.albumsGridCellsCount.collectAsState()
    val showAlbumSize by galleryViewModel.showAlbumSize.collectAsState()
    val customCovers by galleryViewModel.albumCustomCovers.collectAsState()
    val customShapes by galleryViewModel.albumCustomShapes.collectAsState()
    var shapePickerBucket by remember { mutableStateOf<AlbumBucket?>(null) }
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    val showEmptyAlbums by galleryViewModel.showEmptyAlbums.collectAsState()

    val unpinnedAlbums = remember(albums, userPinnedNames, showEmptyAlbums) {
        albums.filter { it.bucketName != "Favorites" && it.bucketName != "Trash" && it.bucketName != "All" && it.bucketName !in userPinnedNames && (it.itemCount > 0 || showEmptyAlbums) }
    }

    // Unified albums: user pinned folders first (if any), then all other albums sorted according to selected sort order
    val allDisplayAlbums = remember(userPinnedAlbums, unpinnedAlbums, showEmptyAlbums) {
        (userPinnedAlbums + unpinnedAlbums)
            .filter { it.itemCount > 0 || showEmptyAlbums }
            .distinctBy { it.bucketName }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                    ) {
                        Text(
                            text = stringResource(R.string.all_albums),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        if (allDisplayAlbums.isNotEmpty()) {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = allDisplayAlbums.size.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = SpacingTokens.S, vertical = 2.dp)
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    ExpressiveFilledIconButton(
                        onClick = onBackClick,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                            modifier = Modifier.size(IconSizeTokens.L)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            )
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize()) {
            key(albumLayoutMode) {
                val gridState = rememberLazyGridState()

                // Ensure clean top alignment when albums populate
                var initialTopResetDone by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(allDisplayAlbums.isNotEmpty()) {
                    if (allDisplayAlbums.isNotEmpty() && !initialTopResetDone) {
                        initialTopResetDone = true
                        if (!gridState.isScrollInProgress && gridState.firstVisibleItemIndex > 0) {
                            gridState.scrollToItem(0, 0)
                        }
                    }
                }

                val screenWidthDp = rememberScreenWidthDp()
                val effectiveAlbumsGridCellsCount = remember(albumsGridCellsCount, screenWidthDp) {
                    ResponsiveLayoutHelper.adaptiveAlbumGridColumns(albumsGridCellsCount, screenWidthDp)
                }

                LazyVerticalGrid(
                    columns = if (albumLayoutMode == AlbumLayoutMode.LIST) GridCells.Fixed(1) else GridCells.Fixed(effectiveAlbumsGridCellsCount),
                    state = gridState,
                    contentPadding = PaddingValues(
                        start = SpacingTokens.L,
                        end = SpacingTokens.L,
                        top = paddingValues.calculateTopPadding() + SpacingTokens.M,
                        bottom = paddingValues.calculateBottomPadding() + SpacingTokens.XXL
                    ),
                    verticalArrangement = if (albumLayoutMode == AlbumLayoutMode.LIST) {
                        Arrangement.spacedBy(SpacingTokens.S)
                    } else {
                        Arrangement.spacedBy(SpacingTokens.L)
                    },
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.M),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "all_albums_controls_bar", span = { GridItemSpan(maxLineSpan) }) {
                        AlbumsControlBar(
                            currentLayout = albumLayoutMode,
                            onLayoutChange = { newLayout ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                galleryViewModel.setAlbumLayoutMode(newLayout)
                            },
                            currentSort = albumSortOrder,
                            onSortChange = { newSort ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                galleryViewModel.setAlbumSortOrder(newSort)
                            }
                        )
                    }

                    items(
                        items = allDisplayAlbums,
                        key = { "all_folder_${it.bucketName}" }
                    ) { bucket ->
                        val isPinned = bucket.bucketName in userPinnedNames
                        val displayBucketName = when (bucket.bucketName) {
                            "Screenrecordings", "Screenrecords", "ScreenRecord" -> stringResource(R.string.album_screen_recordings)
                            else -> bucket.bucketName
                        }
                        val albumShape = remember(customShapes, bucket.bucketName) {
                            AlbumShapes.getShape(customShapes[bucket.bucketName])
                        }
                        Box(modifier = Modifier.fillMaxWidth()) {
                            var showPinMenu by remember { mutableStateOf(false) }
                            if (albumLayoutMode == AlbumLayoutMode.LIST) {
                                AlbumListRow(
                                    bucket = bucket.copy(bucketName = displayBucketName),
                                    showAlbumSize = showAlbumSize,
                                    customShape = albumShape,
                                    isPinned = isPinned,
                                    onClick = { onAlbumClick(bucket.bucketName) },
                                    onLongPress = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        showPinMenu = true
                                    }
                                )
                            } else {
                                AlbumCard(
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    bucket = bucket.copy(bucketName = displayBucketName),
                                    sharedKey = "album_container_${bucket.bucketName}",
                                    showAlbumSize = showAlbumSize && albumsGridCellsCount < 4,
                                    customShape = albumShape,
                                    isCompact = albumsGridCellsCount >= 3,
                                    isPinned = isPinned,
                                    onClick = { onAlbumClick(bucket.bucketName) },
                                    onLongPress = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        showPinMenu = true
                                    }
                                )
                            }

                            DropdownMenu(
                                expanded = showPinMenu,
                                onDismissRequest = { showPinMenu = false },
                                shape = ShapeExtraLarge,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                if (bucket.bucketName != "All") {
                                    val isUserPinned = bucket.bucketName in userPinnedNames
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(if (isUserPinned) R.string.action_unpin_album else R.string.action_pin_album),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(if (isUserPinned) R.drawable.ic_ms_pin_off else R.drawable.ic_ms_pin),
                                                contentDescription = null,
                                                modifier = Modifier.size(IconSizeTokens.M)
                                            )
                                        },
                                        onClick = {
                                            showPinMenu = false
                                            galleryViewModel.togglePinAlbum(bucket.bucketName) { success ->
                                                if (!success) {
                                                    Toast.makeText(context, resources.getString(R.string.toast_max_pinned_albums), Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_change_cover), style = MaterialTheme.typography.bodyMedium) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_image),
                                            contentDescription = null,
                                            modifier = Modifier.size(IconSizeTokens.M)
                                        )
                                    },
                                    onClick = {
                                        showPinMenu = false
                                        onChangeCover(bucket.bucketName)
                                    }
                                )
                                if (customCovers.containsKey(bucket.bucketName)) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_reset_cover), style = MaterialTheme.typography.bodyMedium) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                                                contentDescription = null,
                                                modifier = Modifier.size(IconSizeTokens.M)
                                            )
                                        },
                                        onClick = {
                                            showPinMenu = false
                                            onDeleteCover(bucket.bucketName)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_change_shape), style = MaterialTheme.typography.bodyMedium) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_auto_fix_high),
                                            contentDescription = null,
                                            modifier = Modifier.size(IconSizeTokens.M)
                                        )
                                    },
                                    onClick = {
                                        showPinMenu = false
                                        shapePickerBucket = bucket
                                    }
                                )
                                if (customShapes.containsKey(bucket.bucketName)) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_reset_shape), style = MaterialTheme.typography.bodyMedium) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_refresh),
                                                contentDescription = null,
                                                modifier = Modifier.size(IconSizeTokens.M)
                                            )
                                        },
                                        onClick = {
                                            showPinMenu = false
                                            galleryViewModel.removeAlbumCustomShape(bucket.bucketName)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                ExpressiveScrollBar(
                    gridState = gridState,
                    totalItemsCount = allDisplayAlbums.size,
                    labelProvider = { index ->
                        allDisplayAlbums.getOrNull(index)?.bucketName
                    },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(
                            top = paddingValues.calculateTopPadding(),
                            bottom = paddingValues.calculateBottomPadding()
                        )
                )
            }
        }
    }

    val pickerBucket = shapePickerBucket
    if (pickerBucket != null) {
        AlbumShapePickerSheet(
            bucket = pickerBucket,
            currentShapeId = customShapes[pickerBucket.bucketName],
            onShapeSelected = { shapeId ->
                galleryViewModel.setAlbumCustomShape(pickerBucket.bucketName, shapeId)
            },
            onResetShape = {
                galleryViewModel.removeAlbumCustomShape(pickerBucket.bucketName)
            },
            onDismissRequest = {
                shapePickerBucket = null
            }
        )
    }
}
