package com.inferno.gallery.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inferno.gallery.R
import com.inferno.gallery.data.AlbumMediaFilter
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.ui.components.PhotonBackButton
import com.inferno.gallery.ui.components.PhotonCloseButton
import com.inferno.gallery.ui.components.PhotonHeaderIconButton
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.mainScreenTitleStyle

@Composable
internal fun MainTopBar(
    isMainScreen: Boolean,
    isAlbumScreen: Boolean,
    isSelectionMode: Boolean,
    isDragSelecting: Boolean,
    selectedUris: Set<String>,
    albumNameArg: String?,
    currentRoute: String,
    isCollapsibleTopBarActive: Boolean,
    topBarOffsetY: Float,
    topBarHeightPx: Float,
    showAlbumOptionsMenu: Boolean,
    viewModel: GalleryViewModel,
    onBackFromAlbum: () -> Unit,
    onOpenSettings: () -> Unit,
    onCreateAlbum: () -> Unit,
    onOpenDisplaySort: () -> Unit,
    onTopBarHeightChanged: (Float) -> Unit,
    onShowAlbumOptionsMenuChange: (Boolean) -> Unit,
    onEmptyTrash: () -> Unit,
    onOpenAlbumFilter: () -> Unit,
    onRenameAlbum: () -> Unit
) {
    val isTopBarCollapsed by viewModel.isTopBarCollapsed.collectAsState()
    val albumMediaFilter by viewModel.albumMediaFilter.collectAsState()
    val trashCount by viewModel.trashCount.collectAsState()
    if (isMainScreen || isAlbumScreen) {
        val isTopBarCollapsed by viewModel.isTopBarCollapsed.collectAsState()
        val albumMediaFilter by viewModel.albumMediaFilter.collectAsState()
        val trashCount by viewModel.trashCount.collectAsState()
        val topBarColor by animateColorAsState(
            targetValue = when {
                isSelectionMode -> MaterialTheme.colorScheme.surfaceContainerHigh
                isTopBarCollapsed -> MaterialTheme.colorScheme.surfaceContainer
                else -> MaterialTheme.colorScheme.surface
            },
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "topBarColor"
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = if (isCollapsibleTopBarActive) topBarOffsetY else 0f
                    alpha = if (isCollapsibleTopBarActive && topBarHeightPx > 0f) {
                        (1f + topBarOffsetY / (topBarHeightPx * 0.7f)).coerceIn(0f, 1f)
                    } else 1f
                }
                .background(topBarColor)
                .statusBarsPadding()
                .onGloballyPositioned { coords ->
                    if (coords.size.height > 0) {
                        onTopBarHeightChanged(coords.size.height.toFloat())
                    }
                }
        ) {
            if (isSelectionMode) {
                Surface(
                    color = topBarColor,
                    shadowElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PhotonCloseButton(
                            onClick = { viewModel.clearSelection() },
                            contentDescription = stringResource(R.string.cd_clear_selection)
                        )
                        val selectionCount = selectedUris.size
                        var lastCountChangeTime by remember { mutableLongStateOf(0L) }
                        var isRapidUpdate by remember { mutableStateOf(false) }

                        LaunchedEffect(selectionCount) {
                            val now = android.os.SystemClock.uptimeMillis()
                            isRapidUpdate = (now - lastCountChangeTime) < 180L
                            lastCountChangeTime = now
                        }

                        Row(
                            modifier = Modifier
                                .padding(start = 16.dp)
                                .weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AnimatedContent(
                                targetState = selectionCount,
                                transitionSpec = {
                                    if (isDragSelecting || isRapidUpdate) {
                                        EnterTransition.None togetherWith ExitTransition.None
                                    } else {
                                        val direction = if (targetState > initialState) 1 else -1
                                        (
                                            slideInVertically(animationSpec = tween(120, easing = FastOutSlowInEasing)) { (it * 0.35f).toInt() * -direction } +
                                                fadeIn(animationSpec = tween(100))
                                            ) togetherWith
                                            (
                                                slideOutVertically(animationSpec = tween(90, easing = FastOutSlowInEasing)) { (it * 0.35f).toInt() * direction } +
                                                    fadeOut(animationSpec = tween(70))
                                                )
                                    }
                                },
                                label = "selectionCountNumber"
                            ) { count ->
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Text(
                                text = stringResource(R.string.selection_selected_label),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            onClick = { viewModel.toggleSelectAll() },
                            shape = ShapeFull,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_select_all),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_select_all),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            } else if (currentRoute == "album/{bucketName}") {
                Surface(
                    color = topBarColor,
                    shadowElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PhotonBackButton(
                            onClick = { onBackFromAlbum() }
                        )
                        val friendlyTitle = when {
                            albumNameArg == "search_text" -> stringResource(R.string.album_title_search_results)
                            albumNameArg == "search_smart" -> stringResource(R.string.album_title_semantic_matches)
                            albumNameArg == BucketNames.MEDIA_TYPE_RAW -> stringResource(R.string.mode_raw)
                            albumNameArg == BucketNames.MEDIA_TYPE_PANORAMAS -> stringResource(R.string.mode_panoramas)
                            albumNameArg == BucketNames.MEDIA_TYPE_SLOW_MO -> stringResource(R.string.mode_slow_mo)
                            albumNameArg == BucketNames.MEDIA_TYPE_ANIMATIONS -> stringResource(R.string.mode_animations)
                            albumNameArg == BucketNames.MEDIA_TYPE_NIGHT -> stringResource(R.string.mode_night)
                            albumNameArg == BucketNames.MEDIA_TYPE_PHOTO_SPHERE -> stringResource(R.string.mode_photo_sphere)
                            albumNameArg == BucketNames.MEDIA_TYPE_PORTRAIT -> stringResource(R.string.mode_portrait)
                            albumNameArg == BucketNames.MEDIA_TYPE_MACRO -> stringResource(R.string.mode_macro)
                            albumNameArg == BucketNames.MEDIA_TYPE_TIMELAPSE -> stringResource(R.string.mode_timelapse)
                            albumNameArg == BucketNames.DOC_BOOKS_MAGAZINES -> stringResource(R.string.doc_books_magazines)
                            albumNameArg == BucketNames.DOC_EVENTS -> stringResource(R.string.doc_events)
                            albumNameArg == BucketNames.DOC_IDS -> stringResource(R.string.doc_ids)
                            albumNameArg == BucketNames.DOC_NOTES -> stringResource(R.string.doc_notes)
                            albumNameArg == BucketNames.DOC_PAYMENTS -> stringResource(R.string.doc_payments)
                            albumNameArg == BucketNames.DOC_RECEIPTS -> stringResource(R.string.doc_receipts)
                            albumNameArg == BucketNames.DOC_SOCIAL -> stringResource(R.string.doc_social)
                            albumNameArg?.startsWith("place:") == true -> albumNameArg.removePrefix("place:")
                            else -> albumNameArg ?: stringResource(R.string.nav_album_fallback)
                        }
                        Text(
                            friendlyTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(start = 16.dp, end = 8.dp)
                                .weight(1f)
                        )

                        val isTrashAlbum = albumNameArg == BucketNames.TRASH
                        val canRenameAlbum = remember(albumNameArg) {
                            BucketNames.isRenameableAlbum(albumNameArg)
                        }
                        val canFilterAlbum = remember(albumNameArg) {
                            BucketNames.supportsAlbumMediaFilter(albumNameArg)
                        }

                        if (isTrashAlbum) {
                            if (trashCount > 0) {
                                Surface(
                                    onClick = { onEmptyTrash() },
                                    shape = ShapeFull,
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(end = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.action_empty_trash),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        } else {
                            // Active filter pill indicator
                            if (canFilterAlbum && albumMediaFilter != AlbumMediaFilter.ALL) {
                                Surface(
                                    onClick = { onOpenAlbumFilter() },
                                    shape = ShapeFull,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .height(28.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(albumMediaFilter.labelRes),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                            contentDescription = stringResource(R.string.cd_clear_filter),
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable { viewModel.setAlbumMediaFilter(AlbumMediaFilter.ALL) }
                                        )
                                    }
                                }
                            }

                            // 3-dot overflow options menu
                            if (canRenameAlbum || canFilterAlbum) {
                                Box {
                                    IconButton(
                                        onClick = { onShowAlbumOptionsMenuChange(true) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_more_vert),
                                            contentDescription = stringResource(R.string.cd_album_options),
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showAlbumOptionsMenu,
                                        onDismissRequest = { onShowAlbumOptionsMenuChange(false) },
                                        shape = ShapeExtraLarge,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        if (canRenameAlbum) {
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
                                                    onShowAlbumOptionsMenuChange(false)
                                                    onRenameAlbum()
                                                }
                                            )
                                            if (canFilterAlbum) {
                                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                            }
                                        }

                                        if (canFilterAlbum) {
                                            DropdownMenuItem(
                                                text = {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(stringResource(R.string.action_filter_album), style = MaterialTheme.typography.bodyMedium)
                                                        if (albumMediaFilter != AlbumMediaFilter.ALL) {
                                                            Text(
                                                                text = albumMediaFilter.label,
                                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                                color = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.padding(start = 8.dp)
                                                            )
                                                        }
                                                    }
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_tune),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(IconSizeTokens.M)
                                                    )
                                                },
                                                onClick = {
                                                    onShowAlbumOptionsMenuChange(false)
                                                    onOpenAlbumFilter()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    color = topBarColor,
                    shadowElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val titleText = when (currentRoute) {
                            "photos" -> stringResource(R.string.nav_photos)
                            "videos" -> stringResource(R.string.album_videos)
                            "albums" -> stringResource(R.string.nav_albums)
                            "collections" -> stringResource(R.string.nav_collections)
                            "search" -> stringResource(R.string.nav_search)
                            else -> stringResource(R.string.app_name)
                        }
                        Text(
                            titleText,
                            style = mainScreenTitleStyle(),
                            modifier = Modifier.padding(start = 12.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            if (currentRoute == "albums") {
                                PhotonHeaderIconButton(
                                    onClick = { onCreateAlbum() }
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_create_new_folder),
                                        contentDescription = stringResource(R.string.new_album),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (currentRoute == "photos" || currentRoute == "videos" || currentRoute == "albums" || currentRoute == null) {
                                PhotonHeaderIconButton(
                                    onClick = { onOpenDisplaySort() }
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_sort),
                                        contentDescription = stringResource(R.string.menu_view_mode) + " & " + stringResource(R.string.menu_sort_order),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (currentRoute == "photos" || currentRoute == "videos" || currentRoute == "albums" || currentRoute == "collections" || currentRoute == "search" || currentRoute == null) {
                                PhotonHeaderIconButton(
                                    onClick = {
                                        onOpenSettings()
                                    }
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_settings),
                                        contentDescription = stringResource(R.string.settings_title),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
