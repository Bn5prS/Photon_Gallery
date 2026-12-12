package com.inferno.gallery.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.inferno.gallery.data.DockPosition
import com.inferno.gallery.data.DockStyle
import com.inferno.gallery.data.PillLabelMode

@Composable
internal fun MainBottomBar(
    isMainScreen: Boolean,
    isSelectionMode: Boolean,
    currentRoute: String,
    dockStyle: DockStyle,
    dockPosition: DockPosition,
    wideScreen: Boolean,
    showVideosInDock: Boolean,
    pillLabelMode: PillLabelMode,
    viewModel: GalleryViewModel,
    navController: NavHostController
) {
    val isFastScrolling by viewModel.isFastScrolling.collectAsState()
    val isDockVisible = isMainScreen && !isSelectionMode && !isFastScrolling
    val nestedNavController = navController
    AnimatedVisibility(
        visible = isDockVisible,
        enter = slideInVertically(initialOffsetY = { it }),
        exit = slideOutVertically(targetOffsetY = { it })
    ) {
        val onNavigateToPhotos = {
            if (nestedNavController.currentDestination?.route == "photos") {
                viewModel.triggerPhotosScrollToTop()
            } else {
                nestedNavController.navigate("photos") {
                    popUpTo(nestedNavController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
        val onNavigateToVideos = {
            if (nestedNavController.currentDestination?.route == "videos") {
                viewModel.triggerVideosScrollToTop()
            } else {
                nestedNavController.navigate("videos") {
                    popUpTo(nestedNavController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
        val onNavigateToAlbums = {
            if (nestedNavController.currentDestination?.route == "albums") {
                viewModel.triggerAlbumsScrollToTop()
            } else {
                nestedNavController.navigate("albums") {
                    popUpTo(nestedNavController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
        val onNavigateToCollections = {
            if (nestedNavController.currentDestination?.route == "collections") {
                viewModel.triggerCollectionsScrollToTop()
            } else {
                nestedNavController.navigate("collections") {
                    popUpTo(nestedNavController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
        val onNavigateToSearch = {
            nestedNavController.navigate("search") {
                popUpTo(nestedNavController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        if (dockStyle == DockStyle.PILL) {
            val effectivePos = if (wideScreen) dockPosition else DockPosition.BOTTOM_CENTER
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(
                        start = if (effectivePos == DockPosition.BOTTOM_LEFT) 24.dp else 16.dp,
                        end = if (effectivePos == DockPosition.BOTTOM_RIGHT) 24.dp else 16.dp,
                        bottom = 14.dp
                    ),
                contentAlignment = when (effectivePos) {
                    DockPosition.BOTTOM_LEFT -> Alignment.BottomStart
                    DockPosition.BOTTOM_CENTER -> Alignment.BottomCenter
                    DockPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                }
            ) {
                FloatingNavigationPill(
                    currentRoute = currentRoute,
                    showVideosTab = showVideosInDock,
                    labelMode = pillLabelMode,
                    pillAlignment = when (effectivePos) {
                        DockPosition.BOTTOM_LEFT -> Alignment.CenterStart
                        DockPosition.BOTTOM_CENTER -> Alignment.Center
                        DockPosition.BOTTOM_RIGHT -> Alignment.CenterEnd
                    },
                    onNavigateToPhotos = onNavigateToPhotos,
                    onNavigateToVideos = onNavigateToVideos,
                    onNavigateToAlbums = onNavigateToAlbums,
                    onNavigateToCollections = onNavigateToCollections,
                    onNavigateToSearch = onNavigateToSearch
                )
            }
        } else {
            FullWidthNavigationBar(
                currentRoute = currentRoute,
                showVideosTab = showVideosInDock,
                onNavigateToPhotos = onNavigateToPhotos,
                onNavigateToVideos = onNavigateToVideos,
                onNavigateToAlbums = onNavigateToAlbums,
                onNavigateToCollections = onNavigateToCollections,
                onNavigateToSearch = onNavigateToSearch
            )
        }
    }
}
