@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.inferno.gallery.ui

import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.inferno.gallery.data.BucketNames
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.annotation.DrawableRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.inferno.gallery.data.AlbumLayoutMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Size
import com.inferno.gallery.R
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.theme.ShapeLargeIncreased
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.ShapeSmall
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.theme.AlbumShapes
import com.inferno.gallery.ui.components.AlbumShapePickerSheet
import com.inferno.gallery.ui.components.FloatingTipCard
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.inferno.gallery.ui.utils.pressScale
import com.inferno.gallery.ui.components.PinnedQuadCover
import com.inferno.gallery.ui.theme.photonColors
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlbumsScreen(
    modifier: Modifier = Modifier,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope? = null,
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
    val resources = androidx.compose.ui.platform.LocalResources.current
    val haptic = LocalHapticFeedback.current
    val showEmptyAlbums by viewModel.showEmptyAlbums.collectAsState()
    val albumsGridCellsCount by viewModel.albumsGridCellsCount.collectAsState()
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
            val pullToRefreshState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()

            androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.refreshMedia()
                },
                modifier = Modifier.fillMaxSize(),
                state = pullToRefreshState,
                indicator = {
                    androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator(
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
                                viewModel.updateAlbumsGridCellsCount(newCols.coerceIn(2, 4))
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
                        } else {
                            Arrangement.spacedBy(SpacingTokens.L)
                        },
                        horizontalArrangement = Arrangement.spacedBy(if (albumsGridCellsCount >= 4) SpacingTokens.S else SpacingTokens.M),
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
                            onDelete = { bucket -> albumToDelete = bucket }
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
                                    onDelete = { albumToDelete = bucket }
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
                                    onDelete = { albumToDelete = bucket }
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
        com.inferno.gallery.ui.components.RenameAlbumDialog(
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

    val tipAlbumsDismissed by viewModel.settingsRepository.tipAlbumsCustomizeDismissedFlow.collectAsState(initial = true)
    val coroutineScope = rememberCoroutineScope()

    if (!tipAlbumsDismissed) {
        FloatingTipCard(
            title = stringResource(R.string.quick_tip),
            message = stringResource(R.string.tip_albums_customize),
            iconResId = R.drawable.ic_ms_auto_fix_high,
            onDismiss = {
                coroutineScope.launch {
                    viewModel.settingsRepository.dismissTip(com.inferno.gallery.data.SettingsRepository.TIP_ALBUMS_CUSTOMIZE)
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + SpacingTokens.M)
        )
    }
}
}

// ── Utility Hub Data Item ──

data class UtilityItem(
    val title: String,
    @DrawableRes val iconRes: Int,
    val count: Int? = null,
    val subtitle: String? = null,
    val iconTint: Color? = null,
    val iconBgColor: Color? = null,
    val subtitleColor: Color? = null,
    val onClick: () -> Unit
)

@Composable
fun UtilityGrid(
    items: List<UtilityItem>,
    modifier: Modifier = Modifier
) {
    val rows = items.chunked(2)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { item ->
                    UtilityGridCard(
                        item = item,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowItems.size < 2) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun UtilityGridCard(
    item: UtilityItem,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = item.onClick,
        modifier = modifier
            .height(56.dp)
            .pressScale(pressedScale = 0.96f),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(item.iconRes),
                contentDescription = item.title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun UtilityBentoPod(
    items: List<UtilityItem>,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    tileColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    showLabel: Boolean = true,
    labelColor: Color = MaterialTheme.colorScheme.onSurface
) {
    UtilityGrid(items = items, modifier = modifier)
}

@Composable
fun UtilityCardRow(
    items: List<UtilityItem>,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = SpacingTokens.XS),
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
    ) {
        items.forEachIndexed { index, item ->
            val cardShape = when (index) {
                0 -> RoundedCornerShape(
                    topStart = 16.dp,
                    bottomStart = 16.dp,
                    topEnd = 12.dp,
                    bottomEnd = 12.dp
                )
                items.lastIndex -> RoundedCornerShape(
                    topStart = 12.dp,
                    bottomStart = 12.dp,
                    topEnd = 16.dp,
                    bottomEnd = 16.dp
                )
                else -> ShapeMedium
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(0.88f)
                    .pressScale(pressedScale = 0.96f)
                    .clip(cardShape)
                    .clickable { item.onClick() },
                shape = cardShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = 0.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = ShapeFull,
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 0.dp
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(item.iconRes),
                                    contentDescription = item.title,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(IconSizeTokens.L)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(SpacingTokens.XS))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.15).sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }

                    item.count?.let { count ->
                        Surface(
                            shape = ShapeFull,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(
                                    top = if (index == items.lastIndex) 8.dp else 6.dp,
                                    end = if (index == items.lastIndex) 10.dp else 6.dp
                                )
                        ) {
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrashRow(
    trashCount: Int,
    onAlbumClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = { onAlbumClick("Trash") },
        shape = ShapeLarge,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .pressScale(pressedScale = 0.98f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = ShapeFull,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                shadowElevation = 0.dp
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                        contentDescription = stringResource(R.string.album_trash),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.album_trash),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            if (trashCount > 0) {
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    Text(
                        text = "$trashCount",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.size(IconSizeTokens.M)
            )
        }
    }
}

// ── Shared M3 Expressive Album Card (28dp Squircle, Single Thumbnail) ──

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AlbumCard(
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: androidx.compose.animation.AnimatedVisibilityScope? = null,
    bucket: AlbumBucket,
    modifier: Modifier = Modifier,
    sharedKey: String? = null,
    showAlbumSize: Boolean = false,
    customShape: Shape? = null,
    isCompact: Boolean = false,
    isPinned: Boolean = false,
    onClick: () -> Unit = {},
    onLongPress: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val cardShape = if (isCompact) ShapeLarge else ShapeLargeIncreased
    val defaultCoverShape = if (isCompact) ShapeSmall else ShapeMedium
    val tileShape = customShape ?: defaultCoverShape

    var loadFailed by remember(bucket.coverUri) { mutableStateOf(false) }

    val effectiveUri = if (loadFailed && bucket.defaultCoverUri != Uri.EMPTY) {
        bucket.defaultCoverUri
    } else {
        bucket.coverUri
    }

    val request = remember<ImageRequest>(effectiveUri) {
        val cacheKey = "album_card_${effectiveUri}@360"
        ImageRequest.Builder(context)
            .data(effectiveUri)
            .size(Size(360, 360))
            .precision(Precision.INEXACT)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .crossfade(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    val resolvedSharedKey = sharedKey ?: "album_container_${bucket.bucketName}"
    val albumSharedModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key = resolvedSharedKey),
                animatedVisibilityScope = animatedVisibilityScope,
                enter = fadeIn(MotionTokens.fastEffectsSpec()),
                exit = fadeOut(MotionTokens.fastEffectsSpec()),
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alignment = Alignment.TopCenter
                ),
                clipInOverlayDuringTransition = OverlayClip(cardShape),
                boundsTransform = { _, _ -> MotionTokens.sharedElementSpring() }
            )
        }
    } else {
        Modifier
    }

    // Outer Card Container (Enclosed card — clean tonal, single clip via Surface)
    Surface(
        modifier = modifier
            .then(albumSharedModifier)
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress
            ),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isCompact) 6.dp else 8.dp,
                    top = if (isCompact) 6.dp else 8.dp,
                    end = if (isCompact) 6.dp else 8.dp,
                    bottom = if (isCompact) 8.dp else 10.dp
                ),
            horizontalAlignment = Alignment.Start
        ) {
            // Inner Media Thumbnail Container (Surface already clips to tileShape — avoid redundant path clips)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                shape = tileShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 0.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (effectiveUri == Uri.EMPTY) {
                        val icon = if (bucket.bucketName == "Favorites") {
                            ImageVector.vectorResource(R.drawable.ic_ms_favorite)
                        } else {
                            ImageVector.vectorResource(R.drawable.ic_ms_photo_album)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.size(if (isCompact) 32.dp else 40.dp),
                                shadowElevation = 0.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = bucket.bucketName,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(if (isCompact) IconSizeTokens.S else IconSizeTokens.M)
                                    )
                                }
                            }
                        }
                    } else {
                        AsyncImage(
                            model = request,
                            contentDescription = bucket.bucketName,
                            contentScale = ContentScale.Crop,
                            onError = {
                                if (!loadFailed && bucket.defaultCoverUri != Uri.EMPTY && bucket.defaultCoverUri != bucket.coverUri) {
                                    loadFailed = true
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.XS))

            // Title (Outfit Bold / SemiBold)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
            ) {
                Text(
                    text = bucket.bucketName,
                    style = if (isCompact) {
                        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    } else {
                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    },
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isPinned) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_pin),
                        contentDescription = stringResource(R.string.cd_pinned),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(IconSizeTokens.S)
                    )
                }
            }

            // Metadata: Count and Size (Plus Jakarta Sans)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
            ) {
                val countText = if (bucket.itemCount == 1) {
                    stringResource(R.string.media_count_single, 1)
                } else {
                    stringResource(R.string.media_count_multiple, bucket.itemCount)
                }

                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (showAlbumSize && bucket.totalSizeBytes > 0) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                    Text(
                        text = Formatter.formatShortFileSize(context, bucket.totalSizeBytes),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ── Shared M3 Expressive Album List Row (Full-width list item) ──

@Composable
fun AlbumListRow(
    bucket: AlbumBucket,
    modifier: Modifier = Modifier,
    showAlbumSize: Boolean = false,
    customShape: Shape? = null,
    isPinned: Boolean = false,
    onClick: () -> Unit = {},
    onLongPress: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val tileShape = if (customShape == null || customShape == ShapeLarge) ShapeMedium else customShape

    var loadFailed by remember(bucket.coverUri) { mutableStateOf(false) }

    val effectiveUri = if (loadFailed && bucket.defaultCoverUri != Uri.EMPTY) {
        bucket.defaultCoverUri
    } else {
        bucket.coverUri
    }

    val request = remember<ImageRequest>(effectiveUri) {
        val cacheKey = "album_row_${effectiveUri}@200"
        ImageRequest.Builder(context)
            .data(effectiveUri)
            .size(Size(200, 200))
            .precision(Precision.INEXACT)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .crossfade(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    Surface(
        shape = ShapeLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SpacingTokens.S),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Leading square thumbnail (56x56dp)
            Surface(
                modifier = Modifier.size(56.dp),
                shape = tileShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                if (effectiveUri == Uri.EMPTY) {
                    val icon = if (bucket.bucketName == "Favorites") {
                        ImageVector.vectorResource(R.drawable.ic_ms_favorite)
                    } else {
                        ImageVector.vectorResource(R.drawable.ic_ms_photo_album)
                    }
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = icon,
                            contentDescription = bucket.bucketName,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(IconSizeTokens.M)
                        )
                    }
                } else {
                    AsyncImage(
                        model = request,
                        contentDescription = bucket.bucketName,
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (!loadFailed && bucket.defaultCoverUri != Uri.EMPTY && bucket.defaultCoverUri != bucket.coverUri) {
                                loadFailed = true
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(SpacingTokens.M))

            // Metadata text column
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
                ) {
                    Text(
                        text = bucket.bucketName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isPinned) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_pin),
                            contentDescription = stringResource(R.string.cd_pinned),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(IconSizeTokens.S)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
                ) {
                    val countText = if (bucket.itemCount == 1) {
                        stringResource(R.string.media_count_single, 1)
                    } else {
                        stringResource(R.string.media_count_multiple, bucket.itemCount)
                    }
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                    )

                    if (showAlbumSize && bucket.totalSizeBytes > 0) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        )
                        Text(
                            text = Formatter.formatShortFileSize(context, bucket.totalSizeBytes),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        )
                    }
                }
            }

        }
    }
}

// ── Pinned Albums 1-Tap Horizontal Shelf ─────────────────────────────────────

@Composable
fun PinnedAlbumsShelf(
    pinnedAlbums: List<AlbumBucket>,
    customShapes: Map<String, String>,
    customCovers: Map<String, String>,
    showAlbumSize: Boolean = false,
    gridCellsCount: Int = 3,
    style: com.inferno.gallery.data.PinnedAlbumsStyle = com.inferno.gallery.data.PinnedAlbumsStyle.DEFAULT,
    onAlbumClick: (String) -> Unit,
    onSeeAllClick: () -> Unit,
    onTogglePin: (String) -> Unit,
    onChangeCover: (String) -> Unit,
    onDeleteCover: (String) -> Unit,
    onChangeShape: (AlbumBucket) -> Unit,
    onResetShape: (String) -> Unit,
    onRename: ((String) -> Unit)? = null,
    onDelete: ((AlbumBucket) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cardWidth = when (gridCellsCount) {
        2 -> 160.dp
        3 -> 116.dp
        else -> 88.dp
    }

    val shelfSpacing = if (gridCellsCount >= 4) SpacingTokens.S else SpacingTokens.M

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.S)
    ) {
        // Shelf Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_pin),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(IconSizeTokens.S)
                )
                Text(
                    text = stringResource(R.string.section_pinned),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (pinnedAlbums.size > 5) {
                androidx.compose.material3.TextButton(
                    onClick = onSeeAllClick,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.see_all_count, pinnedAlbums.size),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                val countText = if (pinnedAlbums.size == 1) {
                    stringResource(R.string.album_count_one)
                } else {
                    stringResource(R.string.album_count_many, pinnedAlbums.size)
                }
                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (style) {
            com.inferno.gallery.data.PinnedAlbumsStyle.PORTRAIT -> {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S),
                    contentPadding = PaddingValues(horizontal = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(
                        items = pinnedAlbums,
                        key = { "shelf_portrait_${it.bucketName}" }
                    ) { bucket ->
                        PinnedAlbumOverlayCard(
                            bucket = bucket,
                            showAlbumSize = showAlbumSize,
                            customCovers = customCovers,
                            customShapes = customShapes,
                            isPortrait = true,
                            onAlbumClick = onAlbumClick,
                            onTogglePin = onTogglePin,
                            onChangeCover = onChangeCover,
                            onDeleteCover = onDeleteCover,
                            onChangeShape = onChangeShape,
                            onResetShape = onResetShape,
                            onRename = onRename,
                            modifier = Modifier
                                .width(116.dp)
                                .height(160.dp)
                        )
                    }
                }
            }

            com.inferno.gallery.data.PinnedAlbumsStyle.SPOTLIGHT -> {
                val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { pinnedAlbums.size })
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        pageSpacing = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(188.dp)
                    ) { page ->
                        val bucket = pinnedAlbums.getOrNull(page) ?: return@HorizontalPager
                        PinnedAlbumOverlayCard(
                            bucket = bucket,
                            showAlbumSize = showAlbumSize,
                            customCovers = customCovers,
                            customShapes = customShapes,
                            isPortrait = false,
                            onAlbumClick = onAlbumClick,
                            onTogglePin = onTogglePin,
                            onChangeCover = onChangeCover,
                            onDeleteCover = onDeleteCover,
                            onChangeShape = onChangeShape,
                            onResetShape = onResetShape,
                            onRename = onRename,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (pinnedAlbums.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            pinnedAlbums.forEachIndexed { index, _ ->
                                val isSelected = pagerState.currentPage == index
                                Surface(
                                    shape = ShapeFull,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    tonalElevation = 0.dp,
                                    shadowElevation = 0.dp,
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .size(width = if (isSelected) 18.dp else 6.dp, height = 6.dp)
                                ) {}
                            }
                        }
                    }
                }
            }

            com.inferno.gallery.data.PinnedAlbumsStyle.DEFAULT -> {
                // Horizontal Scrolling Shelf
                LazyRow(
            horizontalArrangement = Arrangement.spacedBy(shelfSpacing),
            contentPadding = PaddingValues(horizontal = 0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(
                items = pinnedAlbums,
                key = { "shelf_pinned_${it.bucketName}" },
                contentType = { "pinned_shelf_card" }
            ) { bucket ->
                val screenRecName = stringResource(R.string.album_screen_recordings)
                val displayBucketName = when (bucket.bucketName) {
                    "Screenrecordings", "Screenrecords", "ScreenRecord" -> screenRecName
                    else -> bucket.bucketName
                }
                var showCardMenu by remember { mutableStateOf(false) }
                val albumShape = remember(customShapes, bucket.bucketName) {
                    AlbumShapes.getShape(customShapes[bucket.bucketName])
                }

                Box {
                    PinnedShelfCard(
                        bucket = if (displayBucketName == bucket.bucketName) bucket else bucket.copy(bucketName = displayBucketName),
                        customShape = albumShape,
                        showAlbumSize = showAlbumSize,
                        cardWidth = cardWidth,
                        gridCellsCount = gridCellsCount,
                        onClick = { onAlbumClick(bucket.bucketName) },
                        onLongPress = { showCardMenu = true }
                    )

                    if (showCardMenu) {
                        AlbumDropdownMenu(
                            expanded = true,
                            onDismissRequest = { showCardMenu = false },
                            bucketName = bucket.bucketName,
                            isUserPinned = true,
                            hasCustomCover = customCovers.containsKey(bucket.bucketName),
                            hasCustomShape = customShapes.containsKey(bucket.bucketName),
                            onTogglePin = { onTogglePin(bucket.bucketName) },
                            onChangeCover = { onChangeCover(bucket.bucketName) },
                            onDeleteCover = { onDeleteCover(bucket.bucketName) },
                            onChangeShape = { onChangeShape(bucket) },
                            onResetShape = { onResetShape(bucket.bucketName) },
                            onRename = onRename?.let { cb -> { cb(bucket.bucketName) } },
                            onDelete = onDelete?.let { cb -> { cb(bucket) } }
                        )
                    }
                }
            }
        }
        }
        }
    }
}

@Composable
private fun PinnedAlbumOverlayCard(
    bucket: AlbumBucket,
    showAlbumSize: Boolean,
    customCovers: Map<String, String>,
    customShapes: Map<String, String>,
    isPortrait: Boolean,
    onAlbumClick: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onChangeCover: (String) -> Unit,
    onDeleteCover: (String) -> Unit,
    onChangeShape: (AlbumBucket) -> Unit,
    onResetShape: (String) -> Unit,
    onRename: ((String) -> Unit)?,
    onDelete: ((AlbumBucket) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val haptic = LocalHapticFeedback.current
    var showCardMenu by remember { mutableStateOf(false) }

    val displayBucketName = when (bucket.bucketName) {
        "Screenrecordings", "Screenrecords", "ScreenRecord" -> stringResource(R.string.album_screen_recordings)
        else -> bucket.bucketName
    }

    val cornerRadius = if (isPortrait) 22.dp else 26.dp
    val imageRequest = remember<ImageRequest>(bucket.coverUri, isPortrait) {
        ImageRequest.Builder(context)
            .data(bucket.coverUri)
            .size(if (isPortrait) 400 else 800, 600)
            .crossfade(true)
            .build()
    }

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(cornerRadius),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(cornerRadius))
                .combinedClickable(
                    onClick = { onAlbumClick(bucket.bucketName) },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showCardMenu = true
                    }
                )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = displayBucketName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isPortrait) 68.dp else 84.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                colors = listOf(
                                    androidx.compose.ui.graphics.Color.Transparent,
                                    androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.75f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(
                            horizontal = if (isPortrait) 10.dp else 16.dp,
                            vertical = if (isPortrait) 10.dp else 14.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = displayBucketName,
                        style = (if (isPortrait) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium)
                            .copy(fontWeight = FontWeight.Bold),
                        color = androidx.compose.ui.graphics.Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val itemText = if (bucket.itemCount == 1) {
                        stringResource(R.string.media_count_single, 1)
                    } else {
                        stringResource(R.string.media_count_multiple, bucket.itemCount)
                    }
                    val subtitle = buildString {
                        append(itemText)
                        if (showAlbumSize && bucket.totalSizeBytes > 0L) {
                            append(" • ")
                            append(Formatter.formatShortFileSize(context, bucket.totalSizeBytes))
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        AlbumDropdownMenu(
            expanded = showCardMenu,
            onDismissRequest = { showCardMenu = false },
            bucketName = bucket.bucketName,
            isUserPinned = true,
            hasCustomCover = customCovers.containsKey(bucket.bucketName),
            hasCustomShape = customShapes.containsKey(bucket.bucketName),
            onTogglePin = { onTogglePin(bucket.bucketName) },
            onChangeCover = { onChangeCover(bucket.bucketName) },
            onDeleteCover = { onDeleteCover(bucket.bucketName) },
            onChangeShape = { onChangeShape(bucket) },
            onResetShape = { onResetShape(bucket.bucketName) },
            onRename = onRename?.let { cb -> { cb(bucket.bucketName) } },
            onDelete = onDelete?.let { cb -> { cb(bucket) } }
        )
    }
}

@Composable
fun PinnedShelfCard(
    bucket: AlbumBucket,
    modifier: Modifier = Modifier,
    customShape: Shape? = null,
    showAlbumSize: Boolean = false,
    cardWidth: Dp = 116.dp,
    gridCellsCount: Int = 3,
    onClick: () -> Unit = {},
    onLongPress: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val haptic = LocalHapticFeedback.current
    val cardShape = if (gridCellsCount >= 4) ShapeLarge else ShapeLargeIncreased
    val defaultCoverShape = ShapeMedium
    val tileShape = customShape ?: defaultCoverShape
    val isLarge = gridCellsCount == 2
    val isCompact = gridCellsCount >= 4

    var loadFailed by remember(bucket.coverUri) { mutableStateOf(false) }
    val effectiveUri = if (loadFailed && bucket.defaultCoverUri != Uri.EMPTY) {
        bucket.defaultCoverUri
    } else {
        bucket.coverUri
    }

    val request = remember<ImageRequest>(effectiveUri) {
        val cacheKey = "album_card_${effectiveUri}@360"
        ImageRequest.Builder(context)
            .data(effectiveUri)
            .size(Size(360, 360))
            .precision(Precision.INEXACT)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .crossfade(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    Surface(
        modifier = modifier
            .width(cardWidth)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress?.invoke()
                }
            ),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(7.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                shape = tileShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 0.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (effectiveUri == Uri.EMPTY) {
                        val icon = if (bucket.bucketName == "Favorites") {
                            ImageVector.vectorResource(R.drawable.ic_ms_favorite)
                        } else {
                            ImageVector.vectorResource(R.drawable.ic_ms_photo_album)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = bucket.bucketName,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(IconSizeTokens.M)
                            )
                        }
                    } else {
                        AsyncImage(
                            model = request,
                            contentDescription = bucket.bucketName,
                            contentScale = ContentScale.Crop,
                            onError = {
                                if (!loadFailed && bucket.defaultCoverUri != Uri.EMPTY && bucket.defaultCoverUri != bucket.coverUri) {
                                    loadFailed = true
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Pinned icon badge in top-right of cover
                    Surface(
                        shape = ShapeFull,
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(20.dp),
                        shadowElevation = 1.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_pin),
                                contentDescription = stringResource(R.string.cd_pinned),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.XS))

            // Album title
            Text(
                text = bucket.bucketName,
                style = when {
                    isLarge -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    isCompact -> MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, fontSize = 11.sp)
                    else -> MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                },
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp)
            )

            // Item count
            val countText = if (bucket.itemCount == 1) {
                stringResource(R.string.media_count_single, 1)
            } else {
                stringResource(R.string.media_count_multiple, bucket.itemCount)
            }
            Text(
                text = countText,
                style = when {
                    isLarge -> MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Normal, fontSize = 13.sp)
                    isCompact -> MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal, fontSize = 10.sp)
                    else -> MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal, fontSize = 11.sp)
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }
}

// ── Pinned Albums Collection Hub Card & Row ──

@Composable
fun PinnedHubCard(
    pinnedAlbums: List<AlbumBucket>,
    modifier: Modifier = Modifier,
    isCompact: Boolean = true,
    onClick: () -> Unit = {}
) {
    val cardShape = if (isCompact) ShapeLarge else ShapeLargeIncreased
    val defaultCoverShape = if (isCompact) ShapeSmall else ShapeMedium

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(pressedScale = 0.96f)
            .clip(cardShape)
            .clickable(onClick = onClick),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isCompact) 6.dp else 8.dp,
                    top = if (isCompact) 6.dp else 8.dp,
                    end = if (isCompact) 6.dp else 8.dp,
                    bottom = if (isCompact) 8.dp else 10.dp
                ),
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(defaultCoverShape)
            ) {
                PinnedQuadCover(
                    pinnedAlbums = pinnedAlbums,
                    tileShape = defaultCoverShape,
                    showPinBadge = true
                )
            }

            Spacer(modifier = Modifier.height(SpacingTokens.XS))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
            ) {
                Text(
                    text = stringResource(R.string.section_pinned),
                    style = if (isCompact) {
                        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    } else {
                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    },
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_pin),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(IconSizeTokens.S)
                )
            }

            val countText = if (pinnedAlbums.size == 1) {
                stringResource(R.string.album_count_one)
            } else {
                stringResource(R.string.album_count_many, pinnedAlbums.size)
            }
            Text(
                text = countText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }
}

@Composable
fun PinnedHubListRow(
    pinnedAlbums: List<AlbumBucket>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    Surface(
        shape = ShapeLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .pressScale(pressedScale = 0.98f)
            .clip(ShapeLarge)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SpacingTokens.S),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(ShapeMedium)
            ) {
                PinnedQuadCover(
                    pinnedAlbums = pinnedAlbums,
                    tileShape = ShapeMedium,
                    showPinBadge = false
                )
            }

            Spacer(modifier = Modifier.width(SpacingTokens.M))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
                ) {
                    Text(
                        text = stringResource(R.string.section_pinned),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_pin),
                        contentDescription = stringResource(R.string.cd_pinned),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(IconSizeTokens.S)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                val countText = if (pinnedAlbums.size == 1) {
                    stringResource(R.string.album_count_one)
                } else {
                    stringResource(R.string.album_count_many, pinnedAlbums.size)
                }
                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(IconSizeTokens.M)
            )
        }
    }
}

// ── Reusable Album Context Menu ──

@Composable
fun AlbumDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    bucketName: String,
    isUserPinned: Boolean,
    hasCustomCover: Boolean,
    hasCustomShape: Boolean,
    onTogglePin: () -> Unit,
    onChangeCover: () -> Unit,
    onDeleteCover: () -> Unit,
    onChangeShape: () -> Unit,
    onResetShape: () -> Unit,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = ShapeExtraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        if (bucketName != "All") {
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
                    onDismissRequest()
                    onTogglePin()
                }
            )
        }
        if (com.inferno.gallery.data.BucketNames.isRenameableAlbum(bucketName) && onRename != null) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_rename_album), style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_edit),
                        contentDescription = null,
                        modifier = Modifier.size(IconSizeTokens.M)
                    )
                },
                onClick = {
                    onDismissRequest()
                    onRename()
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
                onDismissRequest()
                onChangeCover()
            }
        )
        if (hasCustomCover) {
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
                    onDismissRequest()
                    onDeleteCover()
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
                onDismissRequest()
                onChangeShape()
            }
        )
        if (hasCustomShape) {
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
                    onDismissRequest()
                    onResetShape()
                }
            )
        }
        if (com.inferno.gallery.data.BucketNames.isRenameableAlbum(bucketName) && onDelete != null) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.action_delete_album),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(IconSizeTokens.M)
                    )
                },
                onClick = {
                    onDismissRequest()
                    onDelete()
                }
            )
        }
    }
}

@Composable
fun DeleteAlbumConfirmationDialog(
    bucket: AlbumBucket,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        shape = ShapeExtraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.dialog_delete_album_title, bucket.bucketName),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            val contentsDesc = when {
                bucket.itemCount == 1 -> stringResource(R.string.dialog_delete_album_contents_one)
                bucket.itemCount > 1 -> stringResource(R.string.dialog_delete_album_contents_many, bucket.itemCount)
                else -> stringResource(R.string.dialog_delete_album_contents_generic)
            }
            Text(
                text = stringResource(R.string.dialog_delete_album_msg, contentsDesc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = ShapeFull,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(stringResource(R.string.action_delete_permanently), fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest, shape = ShapeFull) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

// ── Albums Control Bar (Layout Switcher & Custom Sorting) ──

@Composable
fun AlbumsControlBar(
    currentLayout: AlbumLayoutMode,
    onLayoutChange: (AlbumLayoutMode) -> Unit,
    currentSort: SortOrder,
    onSortChange: (SortOrder) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSortMenu by remember { mutableStateOf(false) }

    val sortLabel = stringResource(
        when (currentSort) {
            SortOrder.NameAsc -> R.string.sort_name_a_to_z
            SortOrder.NameDesc -> R.string.sort_name_z_to_a
            SortOrder.NewToOld -> R.string.sort_date_taken_newest
            SortOrder.OldToNew -> R.string.sort_date_taken_oldest
            SortOrder.DateModifiedNewToOld -> R.string.sort_date_added_newest
            SortOrder.DateModifiedOldToNew -> R.string.sort_date_added_oldest
            SortOrder.CountDesc -> R.string.sort_count_most_short
            SortOrder.CountAsc -> R.string.sort_count_least_short
            SortOrder.BigToSmall -> R.string.sort_size_largest_short
            SortOrder.SmallToBig -> R.string.sort_size_smallest_short
        }
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = SpacingTokens.XS),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Sort Dropdown Pill Button
        Box {
            Surface(
                onClick = { showSortMenu = true },
                shape = ShapeFull,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .height(34.dp)
                    .pressScale(0.96f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = SpacingTokens.M, vertical = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_sort),
                        contentDescription = stringResource(R.string.cd_sort_albums),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(IconSizeTokens.S)
                    )
                    Text(
                        text = sortLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_keyboard_arrow_down),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = showSortMenu,
                onDismissRequest = { showSortMenu = false },
                shape = ShapeExtraLarge,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                // Name Sorts
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_name_a_to_z_short), style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = {
                        RadioButton(selected = currentSort == SortOrder.NameAsc, onClick = null)
                    },
                    onClick = {
                        onSortChange(SortOrder.NameAsc)
                        showSortMenu = false
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_name_z_to_a_short), style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = {
                        RadioButton(selected = currentSort == SortOrder.NameDesc, onClick = null)
                    },
                    onClick = {
                        onSortChange(SortOrder.NameDesc)
                        showSortMenu = false
                    }
                )
                // Date Added / Modified Sorts
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_date_added_newest), style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = {
                        RadioButton(selected = currentSort == SortOrder.DateModifiedNewToOld, onClick = null)
                    },
                    onClick = {
                        onSortChange(SortOrder.DateModifiedNewToOld)
                        showSortMenu = false
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_date_added_oldest), style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = {
                        RadioButton(selected = currentSort == SortOrder.DateModifiedOldToNew, onClick = null)
                    },
                    onClick = {
                        onSortChange(SortOrder.DateModifiedOldToNew)
                        showSortMenu = false
                    }
                )
                // Date Taken Sorts
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_date_taken_newest), style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = {
                        RadioButton(selected = currentSort == SortOrder.NewToOld, onClick = null)
                    },
                    onClick = {
                        onSortChange(SortOrder.NewToOld)
                        showSortMenu = false
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_date_taken_oldest), style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = {
                        RadioButton(selected = currentSort == SortOrder.OldToNew, onClick = null)
                    },
                    onClick = {
                        onSortChange(SortOrder.OldToNew)
                        showSortMenu = false
                    }
                )
                // Item Count Sorts
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_count_most), style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = {
                        RadioButton(selected = currentSort == SortOrder.CountDesc, onClick = null)
                    },
                    onClick = {
                        onSortChange(SortOrder.CountDesc)
                        showSortMenu = false
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sort_count_least), style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = {
                        RadioButton(selected = currentSort == SortOrder.CountAsc, onClick = null)
                    },
                    onClick = {
                        onSortChange(SortOrder.CountAsc)
                        showSortMenu = false
                    }
                )
            }
        }

        // Layout Toggle Pill Group (2-col, 3-col, List)
        Surface(
            shape = ShapeFull,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.height(34.dp)
        ) {
            Row(
                modifier = Modifier.padding(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Grid Button (3 Columns)
                LayoutPillOption(
                    isSelected = currentLayout == AlbumLayoutMode.GRID,
                    iconRes = R.drawable.ic_ms_grid_view,
                    description = stringResource(R.string.layout_grid_view),
                    onClick = { onLayoutChange(AlbumLayoutMode.GRID) }
                )

                // List Button
                LayoutPillOption(
                    isSelected = currentLayout == AlbumLayoutMode.LIST,
                    iconRes = R.drawable.ic_ms_list,
                    description = stringResource(R.string.layout_list_view),
                    onClick = { onLayoutChange(AlbumLayoutMode.LIST) }
                )
            }
        }
    }
}

@Composable
private fun LayoutPillOption(
    isSelected: Boolean,
    @DrawableRes iconRes: Int,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = ShapeFull,
        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(30.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = ImageVector.vectorResource(iconRes),
                contentDescription = description,
                modifier = Modifier.size(IconSizeTokens.S)
            )
        }
    }
}

// ── Segmented Collections Grid (Single Card Divided into Blocks) ──

data class CollectionBlockItem(
    val title: String,
    @DrawableRes val iconRes: Int,
    val count: Int? = null,
    val onClick: () -> Unit
)

@Composable
fun SegmentedCollectionsGrid(
    items: List<CollectionBlockItem>,
    modifier: Modifier = Modifier,
    outerRadius: androidx.compose.ui.unit.Dp = 16.dp,
    innerRadius: androidx.compose.ui.unit.Dp = 6.dp,
    gap: androidx.compose.ui.unit.Dp = 4.dp
) {
    val rows = remember(items) { items.chunked(2) }
    val totalRows = rows.size

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        rows.forEachIndexed { rowIndex, rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                rowItems.forEachIndexed { colIndex, item ->
                    val isTop = (rowIndex == 0)
                    val isBottom = (rowIndex == totalRows - 1)
                    val isLeft = (colIndex == 0)
                    val isRight = (colIndex == 1)

                    val cellShape = RoundedCornerShape(
                        topStart = if (isTop && isLeft) outerRadius else innerRadius,
                        topEnd = if (isTop && isRight) outerRadius else innerRadius,
                        bottomStart = if (isBottom && isLeft) outerRadius else innerRadius,
                        bottomEnd = if (isBottom && isRight) outerRadius else innerRadius
                    )

                    Surface(
                        onClick = item.onClick,
                        shape = cellShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .pressScale(pressedScale = 0.97f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(item.iconRes),
                                contentDescription = item.title,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.1).sp
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            item.count?.let { count ->
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = ShapeFull,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ) {
                                    Text(
                                        text = "$count",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (rowItems.size < 2) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

// ── Expressive Section Header ──

@Composable
fun SectionHeader(
    title: String,
    count: Int? = null,
    isExpanded: Boolean = true,
    isCollapsible: Boolean = true,
    seeAllText: String = stringResource(R.string.action_show_all),
    onToggle: () -> Unit = {},
    onSeeAll: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(top = SpacingTokens.S, bottom = SpacingTokens.XS),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .then(
                    if (isCollapsible) {
                        Modifier
                            .clip(ShapeMedium)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggle()
                            }
                            .padding(horizontal = SpacingTokens.XS, vertical = SpacingTokens.XS)
                    } else {
                        Modifier.padding(horizontal = SpacingTokens.XS, vertical = SpacingTokens.XS)
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            if (count != null && count > 0) {
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.padding(start = 2.dp)
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = SpacingTokens.S, vertical = 2.dp)
                    )
                }
            }

            if (isCollapsible) {
                val rotation by animateFloatAsState(
                    targetValue = if (isExpanded) 180f else 0f,
                    animationSpec = MotionTokens.snappySpring(),
                    label = "sectionChevronRotation"
                )
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_keyboard_arrow_down),
                    contentDescription = stringResource(R.string.cd_expand_collapse),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(IconSizeTokens.M)
                        .rotate(rotation)
                )
            }
        }

        if (onSeeAll != null) {
            FilledTonalButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSeeAll()
                },
                shape = ShapeFull,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                contentPadding = PaddingValues(horizontal = SpacingTokens.L, vertical = 0.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text(
                    text = seeAllText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
                )
            }
        }
    }
}

/**
 * Smooth two-finger pinch-to-zoom gesture detector for Albums grid (min 2, max 4 columns).
 * Spreading fingers decreases columns (zooms in: 4 -> 3 -> 2),
 * pinching fingers increases columns (zooms out: 2 -> 3 -> 4).
 */
internal fun Modifier.albumsGridPinchZoom(
    gridCellsCount: Int,
    onGridCountChange: (Int) -> Unit,
    enabled: Boolean,
    haptic: HapticFeedback,
    onPinchScaleChange: (scale: Float) -> Unit,
    onPinchEnd: () -> Unit
): Modifier = composed {
    val currentGridCount by rememberUpdatedState(gridCellsCount)
    val currentOnGridCountChange by rememberUpdatedState(onGridCountChange)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnPinchScaleChange by rememberUpdatedState(onPinchScaleChange)
    val currentOnPinchEnd by rememberUpdatedState(onPinchEnd)

    Modifier.pointerInput(Unit) {
        val touchSlop = viewConfiguration.touchSlop

        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)

            if (!currentEnabled) return@awaitEachGesture

            var initialDistance = -1f
            var pinchActive = false
            var pinchEverActivated = false
            var accumulatedScale = 1.0f
            var lastChangeTime = 0L

            try {
                do {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val changes = event.changes

                    if (changes.size < 2 && !pinchEverActivated) {
                        continue
                    }

                    val pressedChanges = changes.filter { it.pressed }

                    if (pressedChanges.size >= 2) {
                        val p1 = pressedChanges[0]
                        val p2 = pressedChanges[1]

                        val currDist = kotlin.math.hypot(p1.position.x - p2.position.x, p1.position.y - p2.position.y)

                        if (initialDistance <= 0f) {
                            initialDistance = currDist
                        } else {
                            val distDiff = kotlin.math.abs(currDist - initialDistance)
                            val rawScale = currDist / initialDistance

                            if (!pinchActive && distDiff > touchSlop * 1.25f && (rawScale > 1.05f || rawScale < 0.95f)) {
                                pinchActive = true
                                pinchEverActivated = true
                            }

                            if (pinchActive) {
                                event.changes.forEach { it.consume() }

                                if (p1.previousPressed && p2.previousPressed) {
                                    val prevDist = kotlin.math.hypot(p1.previousPosition.x - p2.previousPosition.x, p1.previousPosition.y - p2.previousPosition.y)
                                    if (prevDist > 1f && currDist > 1f) {
                                        val zoomDelta = currDist / prevDist
                                        if (zoomDelta in 0.6f..1.6f) {
                                            accumulatedScale *= zoomDelta
                                            currentOnPinchScaleChange(accumulatedScale)

                                            val now = System.currentTimeMillis()
                                            // Spreading fingers apart -> fewer columns (zooms in: 4 -> 3 -> 2, min 2)
                                            if (accumulatedScale >= 1.15f && now - lastChangeTime > 240L) {
                                                val currentCols = currentGridCount
                                                if (currentCols > 2) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    currentOnGridCountChange(currentCols - 1)
                                                    lastChangeTime = now
                                                    accumulatedScale = 1.0f
                                                    initialDistance = currDist
                                                    currentOnPinchScaleChange(1.0f)
                                                }
                                            }
                                            // Pinching fingers together -> more columns (zooms out: 2 -> 3 -> 4, max 4)
                                            else if (accumulatedScale <= 0.85f && now - lastChangeTime > 240L) {
                                                val currentCols = currentGridCount
                                                if (currentCols < 4) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    currentOnGridCountChange(currentCols + 1)
                                                    lastChangeTime = now
                                                    accumulatedScale = 1.0f
                                                    initialDistance = currDist
                                                    currentOnPinchScaleChange(1.0f)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (pinchEverActivated) {
                            event.changes.forEach { it.consume() }
                        }
                        pinchActive = false
                        initialDistance = -1f
                    }
                } while (event.changes.any { it.pressed })
            } finally {
                if (pinchEverActivated) {
                    currentOnPinchEnd()
                }
            }
        }
    }
}
