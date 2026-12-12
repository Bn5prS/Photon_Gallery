package com.inferno.gallery.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.removeAlbumCustomCover
import com.inferno.gallery.data.setAlbumCustomCover
import com.inferno.gallery.ui.people.PeopleScreen
import com.inferno.gallery.ui.people.PeopleViewModel
import com.inferno.gallery.ui.people.PersonDetailScreen
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeLargeIncreased
import com.inferno.gallery.ui.utils.popBackStackSafely
import kotlinx.coroutines.launch

@Composable
internal fun MainNavHost(
    nestedNavController: androidx.navigation.NavHostController,
    viewModel: GalleryViewModel,
    settingsViewModel: SettingsViewModel,
    peopleViewModel: com.inferno.gallery.ui.people.PeopleViewModel,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    topBarOffsetY: Float,
    topBarHeightPx: Float,
    isCollapsibleTopBarActive: Boolean,
    initialStartDestination: String,
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    navigateToSettingsSection: (String) -> Unit,
    onPhotoClick: (String, String?, String?) -> Unit,
    onCreateCollage: (List<String>) -> Unit,
    onCreateStitch: (List<String>) -> Unit,
    onOpenEditor: (String) -> Unit,
    onNavigateToVault: () -> Unit
) {
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    NavHost(
        navController = nestedNavController,
        startDestination = initialStartDestination,
        enterTransition = { getEnterTransition(initialState.destination.route, targetState.destination.route) },
        exitTransition = { getExitTransition(initialState.destination.route, targetState.destination.route) },
        popEnterTransition = { getEnterTransition(initialState.destination.route, targetState.destination.route) },
        popExitTransition = { getExitTransition(initialState.destination.route, targetState.destination.route) }
    ) {
        composable("photos") {
            GalleryScreen(
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                onPhotoClick = onPhotoClick,
                viewModel = viewModel,
                contentPadding = contentPadding,
                isMainTab = true,
                topBarCollapseFractionProvider = {
                    if (isCollapsibleTopBarActive && topBarHeightPx > 0f) {
                        (-topBarOffsetY / topBarHeightPx).coerceIn(0f, 1f)
                    } else 0f
                },
                onNavigateToSettings = {
                    nestedNavController.navigate("settings") {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable("videos") {
            GalleryScreen(
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                onPhotoClick = onPhotoClick,
                viewModel = viewModel,
                contentPadding = contentPadding,
                bucketName = BucketNames.VIDEOS,
                isMainTab = true,
                topBarCollapseFractionProvider = {
                    if (isCollapsibleTopBarActive && topBarHeightPx > 0f) {
                        (-topBarOffsetY / topBarHeightPx).coerceIn(0f, 1f)
                    } else 0f
                },
                onNavigateToSettings = {
                    nestedNavController.navigate("settings") {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(
            route = "albums",
            enterTransition = {
                when {
                    initialState.destination.route?.startsWith("album/") == true -> albumClosePopEnterTransition()
                    initialState.destination.route == "all_albums" || initialState.destination.route == "pinned_albums" -> subScreenPopEnterTransition()
                    else -> getEnterTransition(initialState.destination.route, targetState.destination.route)
                }
            },
            exitTransition = {
                when {
                    targetState.destination.route?.startsWith("album/") == true -> albumOpenExitTransition()
                    targetState.destination.route == "all_albums" || targetState.destination.route == "pinned_albums" -> subScreenExitTransition()
                    else -> getExitTransition(initialState.destination.route, targetState.destination.route)
                }
            },
            popEnterTransition = {
                when {
                    initialState.destination.route?.startsWith("album/") == true -> albumClosePopEnterTransition()
                    initialState.destination.route == "all_albums" || initialState.destination.route == "pinned_albums" -> subScreenPopEnterTransition()
                    else -> getEnterTransition(initialState.destination.route, targetState.destination.route)
                }
            },
            popExitTransition = {
                when {
                    targetState.destination.route?.startsWith("album/") == true -> albumOpenExitTransition()
                    targetState.destination.route == "all_albums" || targetState.destination.route == "pinned_albums" -> subScreenExitTransition()
                    else -> getExitTransition(initialState.destination.route, targetState.destination.route)
                }
            }
        ) {
            var pendingCoverAlbumName by remember { mutableStateOf<String?>(null) }
            val pickCoverLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) {
                    val albumName = pendingCoverAlbumName
                    if (albumName != null) {
                        viewModel.setAlbumCustomCover(albumName, uri.toString())
                    }
                }
                pendingCoverAlbumName = null
            }

            AlbumsScreen(
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = this,
                viewModel = viewModel,
                contentPadding = contentPadding,
                onAlbumClick = { bucketName ->
                    viewModel.resetGridScrollPosition(bucketName)
                    viewModel.setBucket(bucketName)
                    val encoded = android.net.Uri.encode(bucketName)
                    nestedNavController.navigate("album/$encoded")
                },
                onNavigateToVault = onNavigateToVault,
                onNavigateToDuplicateCleaner = { nestedNavController.navigate("duplicate_cleaner") },
                onNavigateToPhotoMap = { nestedNavController.navigate("photo_map") },
                onNavigateToPlacesList = { nestedNavController.navigate("places_list") },
                onNavigateToPeople = { nestedNavController.navigate("people_list") },
                onPersonClick = { personId -> nestedNavController.navigate("person_detail/$personId") },
                onNavigateToAllAlbums = { nestedNavController.navigate("all_albums") },
                onNavigateToPinnedAlbums = { nestedNavController.navigate("pinned_albums") },
                onCreateCollage = onCreateCollage,
                onCreateStitch = onCreateStitch,
                onOpenEditor = onOpenEditor,
                onChangeCover = { albumName ->
                    pendingCoverAlbumName = albumName
                    pickCoverLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onDeleteCover = { albumName ->
                    viewModel.removeAlbumCustomCover(albumName)
                }
            )
        }

        composable(
            route = "collections",
            enterTransition = {
                val from = initialState.destination.route
                if (from in listOf("places_list", "photo_map", "duplicate_cleaner", "people_list", "people") ||
                    from?.startsWith("person") == true ||
                    from?.startsWith("album/") == true
                ) {
                    collectionsSubScreenPopEnterTransition()
                } else {
                    getEnterTransition(from, targetState.destination.route)
                }
            },
            exitTransition = {
                val to = targetState.destination.route
                if (to in listOf("places_list", "photo_map", "duplicate_cleaner", "people_list", "people") ||
                    to?.startsWith("person") == true ||
                    to?.startsWith("album/") == true
                ) {
                    collectionsSubScreenExitTransition()
                } else {
                    getExitTransition(initialState.destination.route, to)
                }
            },
            popEnterTransition = {
                val from = initialState.destination.route
                if (from in listOf("places_list", "photo_map", "duplicate_cleaner", "people_list", "people") ||
                    from?.startsWith("person") == true ||
                    from?.startsWith("album/") == true
                ) {
                    collectionsSubScreenPopEnterTransition()
                } else {
                    getEnterTransition(from, targetState.destination.route)
                }
            },
            popExitTransition = {
                val to = targetState.destination.route
                if (to in listOf("places_list", "photo_map", "duplicate_cleaner", "people_list", "people") ||
                    to?.startsWith("person") == true ||
                    to?.startsWith("album/") == true
                ) {
                    collectionsSubScreenExitTransition()
                } else {
                    getExitTransition(initialState.destination.route, to)
                }
            }
        ) {
            CollectionsScreen(
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = this,
                viewModel = viewModel,
                contentPadding = contentPadding,
                onAlbumClick = { bucketName ->
                    viewModel.resetGridScrollPosition(bucketName)
                    viewModel.setBucket(bucketName)
                    val encoded = android.net.Uri.encode(bucketName)
                    nestedNavController.navigate("album/$encoded")
                },
                onPersonClick = { personId -> nestedNavController.navigate("person_detail/$personId") },
                onNavigateToVault = onNavigateToVault,
                onNavigateToDuplicateCleaner = { nestedNavController.navigate("duplicate_cleaner") },
                onNavigateToPhotoMap = { nestedNavController.navigate("photo_map") },
                onNavigateToPlacesList = { nestedNavController.navigate("places_list") },
                onNavigateToPeople = { nestedNavController.navigate("people_list") },
                onCreateCollage = onCreateCollage,
                onCreateStitch = onCreateStitch,
                onOpenEditor = onOpenEditor
            )
        }

        composable(
            route = "places_list",
            enterTransition = {
                if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                else subScreenEnterTransition()
            },
            exitTransition = { subScreenExitTransition() },
            popEnterTransition = { subScreenPopEnterTransition() },
            popExitTransition = {
                if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                else subScreenPopExitTransition()
            }
        ) {
            PlacesListScreen(
                viewModel = viewModel,
                onNavigateUp = { nestedNavController.popBackStackSafely() },
                onNavigateToMap = { nestedNavController.navigate("photo_map") },
                onPlaceClick = { placeName ->
                    val target = if (placeName.startsWith("place:")) placeName else "place:$placeName"
                    val encoded = android.net.Uri.encode(target)
                    nestedNavController.navigate("album/$encoded")
                }
            )
        }

        composable(
            route = "duplicate_cleaner",
            enterTransition = {
                if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                else subScreenEnterTransition()
            },
            exitTransition = { subScreenExitTransition() },
            popEnterTransition = { subScreenPopEnterTransition() },
            popExitTransition = {
                if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                else subScreenPopExitTransition()
            }
        ) {
            DuplicateCleanerScreen(
                viewModel = viewModel,
                onNavigateBack = { nestedNavController.popBackStackSafely() }
            )
        }

        composable(
            route = "people_list",
            enterTransition = {
                if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                else subScreenEnterTransition()
            },
            exitTransition = { subScreenExitTransition() },
            popEnterTransition = { subScreenPopEnterTransition() },
            popExitTransition = {
                if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                else subScreenPopExitTransition()
            }
        ) {
            PeopleScreen(
                onBack = { nestedNavController.popBackStackSafely() },
                onPersonClick = { personId -> nestedNavController.navigate("person_detail/$personId") },
                onStartScan = { settingsViewModel.startFaceIndexing() },
                onNavigateToSettings = {
                    navigateToSettingsSection("Smart Search & OCR")
                },
                viewModel = peopleViewModel
            )
        }

        composable(
            route = "people",
            enterTransition = {
                if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                else subScreenEnterTransition()
            },
            exitTransition = { subScreenExitTransition() },
            popEnterTransition = { subScreenPopEnterTransition() },
            popExitTransition = {
                if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                else subScreenPopExitTransition()
            }
        ) {
            PeopleScreen(
                onBack = { nestedNavController.popBackStackSafely() },
                onPersonClick = { personId -> nestedNavController.navigate("person_detail/$personId") },
                onStartScan = { settingsViewModel.startFaceIndexing() },
                onNavigateToSettings = {
                    navigateToSettingsSection("Smart Search & OCR")
                },
                viewModel = peopleViewModel
            )
        }

        composable(
            route = "person_detail/{personId}",
            arguments = listOf(
                navArgument("personId") { type = NavType.LongType }
            ),
            enterTransition = {
                if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                else subScreenEnterTransition()
            },
            exitTransition = { subScreenExitTransition() },
            popEnterTransition = { subScreenPopEnterTransition() },
            popExitTransition = {
                if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                else subScreenPopExitTransition()
            }
        ) { backStackEntry ->
            val personId = backStackEntry.arguments?.getLong("personId") ?: return@composable
            PersonDetailScreen(
                personId = personId,
                onBack = { nestedNavController.popBackStackSafely(backStackEntry) },
                onMediaClick = { media -> onPhotoClick(media.id.toString(), "person:$personId", null) },
                onCreateCollage = onCreateCollage,
                onCreateStitch = onCreateStitch
            )
        }

        composable(
            route = "person/{personId}",
            arguments = listOf(
                navArgument("personId") { type = NavType.LongType }
            ),
            enterTransition = {
                if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                else subScreenEnterTransition()
            },
            exitTransition = { subScreenExitTransition() },
            popEnterTransition = { subScreenPopEnterTransition() },
            popExitTransition = {
                if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                else subScreenPopExitTransition()
            }
        ) { backStackEntry ->
            val personId = backStackEntry.arguments?.getLong("personId") ?: return@composable
            PersonDetailScreen(
                personId = personId,
                onBack = { nestedNavController.popBackStackSafely(backStackEntry) },
                onMediaClick = { media -> onPhotoClick(media.id.toString(), "person:$personId", null) },
                onCreateCollage = onCreateCollage,
                onCreateStitch = onCreateStitch
            )
        }

        composable(
            route = "album/{bucketName}",
            enterTransition = {
                if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                else albumOpenEnterTransition()
            },
            exitTransition = { albumOpenExitTransition() },
            popEnterTransition = { albumClosePopEnterTransition() },
            popExitTransition = {
                if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                else albumClosePopExitTransition()
            }
        ) { backStackEntry ->
            val rawBucketName = backStackEntry.arguments?.getString("bucketName") ?: ""
            val bucketName = try { android.net.Uri.decode(rawBucketName) } catch (e: Exception) { rawBucketName }
            val openedFromCollections = remember(backStackEntry) {
                nestedNavController.previousBackStackEntry?.destination?.route == "collections"
            }
            key(bucketName) {
                val albumContainerModifier = if (openedFromCollections) {
                    Modifier
                } else {
                    with(sharedTransitionScope) {
                        Modifier.sharedBounds(
                            sharedContentState = rememberSharedContentState(key = "album_container_$bucketName"),
                            animatedVisibilityScope = this@composable,
                            enter = fadeIn(MotionTokens.fastEffectsSpec()),
                            exit = fadeOut(MotionTokens.fastEffectsSpec()),
                            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter
                            ),
                            clipInOverlayDuringTransition = OverlayClip(ShapeLargeIncreased),
                            boundsTransform = { _, _ -> MotionTokens.sharedElementSpring() }
                        )
                    }
                }
                val albumContentPadding = PaddingValues(
                    start = contentPadding.calculateStartPadding(layoutDirection),
                    top = 0.dp,
                    end = contentPadding.calculateEndPadding(layoutDirection),
                    bottom = contentPadding.calculateBottomPadding()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = contentPadding.calculateTopPadding())
                        .then(albumContainerModifier)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    GalleryScreen(
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onPhotoClick = onPhotoClick,
                        viewModel = viewModel,
                        contentPadding = albumContentPadding,
                        bucketName = bucketName,
                        topBarCollapseFractionProvider = {
                            if (isCollapsibleTopBarActive && topBarHeightPx > 0f) {
                                (-topBarOffsetY / topBarHeightPx).coerceIn(0f, 1f)
                            } else 0f
                        }
                    )
                }
            }
        }
        composable("search") {
            SearchScreen(
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                onPhotoClick = onPhotoClick,
                viewModel = viewModel,
                contentPadding = contentPadding,
                onAlbumClick = { bucketName ->
                    viewModel.resetGridScrollPosition(bucketName)
                    viewModel.setBucket(bucketName)
                    val encoded = android.net.Uri.encode(bucketName)
                    nestedNavController.navigate("album/$encoded")
                },
                onPersonClick = { personId ->
                    nestedNavController.navigate("person/$personId")
                },
                onOpenSmartSearchSettings = {
                    navigateToSettingsSection("Smart Search & OCR")
                }
            )
        }
        composable(
            route = "settings",
            enterTransition = { subScreenEnterTransition() },
            exitTransition = { subScreenExitTransition() },
            popEnterTransition = { subScreenPopEnterTransition() },
            popExitTransition = { subScreenPopExitTransition() }
        ) { backStackEntry ->
            SettingsScreen(
                contentPadding = PaddingValues(0.dp),
                galleryViewModel = viewModel,
                onBackClick = { nestedNavController.popBackStackSafely(backStackEntry) },
                onNavigateToVault = onNavigateToVault,
                activeSection = null,
                onActiveSectionChange = { nextSection ->
                    if (nextSection != null) {
                        navigateToSettingsSection(nextSection)
                    }
                }
            )
        }
        composable(
            route = "settings/{section}",
            arguments = listOf(
                navArgument("section") {
                    type = NavType.StringType
                }
            ),
            enterTransition = { subScreenEnterTransition() },
            exitTransition = { subScreenExitTransition() },
            popEnterTransition = { subScreenPopEnterTransition() },
            popExitTransition = { subScreenPopExitTransition() }
        ) { backStackEntry ->
            val rawSection = backStackEntry.arguments?.getString("section") ?: return@composable
            val decodedSection = try {
                android.net.Uri.decode(rawSection)
            } catch (_: Exception) {
                rawSection
            }
            SettingsScreen(
                contentPadding = PaddingValues(0.dp),
                galleryViewModel = viewModel,
                onBackClick = { nestedNavController.popBackStackSafely(backStackEntry) },
                onNavigateToVault = onNavigateToVault,
                activeSection = decodedSection,
                onActiveSectionChange = { nextSection ->
                    if (nextSection == null) {
                        nestedNavController.popBackStackSafely(backStackEntry)
                    } else {
                        navigateToSettingsSection(nextSection)
                    }
                }
            )
        }

        composable(
            route = "photo_map",
            enterTransition = {
                if (initialState.destination.route == "collections") collectionsSubScreenEnterTransition()
                else subScreenEnterTransition()
            },
            exitTransition = { subScreenExitTransition() },
            popEnterTransition = { subScreenPopEnterTransition() },
            popExitTransition = {
                if (targetState.destination.route == "collections") collectionsSubScreenPopExitTransition()
                else subScreenPopExitTransition()
            }
        ) {
            PhotoMapScreen(
                galleryViewModel = viewModel,
                onPhotoClick = onPhotoClick,
                onBackClick = { nestedNavController.popBackStackSafely() }
            )
        }
        composable(
            route = "all_albums",
            enterTransition = { subScreenEnterTransition() },
            exitTransition = {
                if (targetState.destination.route?.startsWith("album/") == true) albumOpenExitTransition()
                else subScreenExitTransition()
            },
            popEnterTransition = {
                if (initialState.destination.route?.startsWith("album/") == true) albumClosePopEnterTransition()
                else subScreenPopEnterTransition()
            },
            popExitTransition = { subScreenPopExitTransition() }
        ) {
            var pendingCoverAlbumName by remember { mutableStateOf<String?>(null) }
            val pickCoverLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) {
                    val albumName = pendingCoverAlbumName
                    if (albumName != null) {
                        viewModel.setAlbumCustomCover(albumName, uri.toString())
                    }
                }
                pendingCoverAlbumName = null
            }
            AllAlbumsScreen(
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = this,
                galleryViewModel = viewModel,
                onBackClick = { nestedNavController.popBackStackSafely() },
                onAlbumClick = { bucketName ->
                    viewModel.resetGridScrollPosition(bucketName)
                    viewModel.setBucket(bucketName)
                    val encoded = android.net.Uri.encode(bucketName)
                    nestedNavController.navigate("album/$encoded")
                },
                onChangeCover = { bucketName ->
                    pendingCoverAlbumName = bucketName
                    pickCoverLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onDeleteCover = { bucketName ->
                    viewModel.removeAlbumCustomCover(bucketName)
                }
            )
        }
        composable(
            route = "pinned_albums",
            enterTransition = { subScreenEnterTransition() },
            exitTransition = {
                if (targetState.destination.route?.startsWith("album/") == true) albumOpenExitTransition()
                else subScreenExitTransition()
            },
            popEnterTransition = {
                if (initialState.destination.route?.startsWith("album/") == true) albumClosePopEnterTransition()
                else subScreenPopEnterTransition()
            },
            popExitTransition = { subScreenPopExitTransition() }
        ) {
            var pendingCoverAlbumName by remember { mutableStateOf<String?>(null) }
            val pickCoverLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) {
                    val albumName = pendingCoverAlbumName
                    if (albumName != null) {
                        viewModel.setAlbumCustomCover(albumName, uri.toString())
                    }
                }
                pendingCoverAlbumName = null
            }
            PinnedAlbumsScreen(
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = this,
                galleryViewModel = viewModel,
                onBackClick = { nestedNavController.popBackStackSafely() },
                onAlbumClick = { bucketName ->
                    viewModel.resetGridScrollPosition(bucketName)
                    viewModel.setBucket(bucketName)
                    val encoded = android.net.Uri.encode(bucketName)
                    nestedNavController.navigate("album/$encoded")
                },
                onChangeCover = { bucketName ->
                    pendingCoverAlbumName = bucketName
                    pickCoverLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onDeleteCover = { bucketName ->
                    viewModel.removeAlbumCustomCover(bucketName)
                }
            )
        }
    }
}
