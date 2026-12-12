package com.inferno.gallery.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.inferno.gallery.MainActivity
import com.inferno.gallery.ui.components.MediaTransitionRegistry
import com.inferno.gallery.ui.editor.PhotonEditorScreen
import com.inferno.gallery.ui.people.PeopleScreen
import com.inferno.gallery.ui.people.PersonDetailScreen
import com.inferno.gallery.ui.settings.CustomizeToolbarsScreen
import com.inferno.gallery.ui.settings.ToolbarCustomizationTarget
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.utils.decodeNavUriList
import com.inferno.gallery.ui.utils.encodeNavUriList
import com.inferno.gallery.ui.utils.popBackStackSafely
import com.inferno.gallery.ui.vault.PrivateSpaceScreen

/**
 * Top-level navigation graph for Photon Gallery.
 *
 * CRITICAL M3 EXPRESSIVE RULE: The entire [NavHost] is wrapped inside a
 * [SharedTransitionLayout] so that shared element transitions (shape-morphing)
 * work seamlessly between the gallery grid and the detail screen.
 *
 * Both [SharedTransitionScope] and [AnimatedVisibilityScope] are forwarded
 * into each screen composable, enabling [Modifier.sharedElement()] to
 * coordinate the cross-destination animation.
 */
private data class DetailOverlayArgs(
    val mediaId: String,
    val bucketName: String?,
    val highlightText: String?
)

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NavigationGraph(
    isLoading: Boolean,
    settingsViewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()

    val startDest = "gallery"

    if (isLoading) {
        Box(modifier = modifier.fillMaxSize().background(Color.Black))
        return
    }

    val galleryViewModel: GalleryViewModel = viewModel()
    val pendingVaultHideDelete by galleryViewModel.pendingVaultHideDelete.collectAsState()
    val vaultHideDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        galleryViewModel.resolvePendingVaultHideDelete(result.resultCode == android.app.Activity.RESULT_OK)
    }
    LaunchedEffect(pendingVaultHideDelete) {
        val pending = pendingVaultHideDelete
        if (pending != null) {
            vaultHideDeleteLauncher.launch(
                IntentSenderRequest.Builder(pending.intentSender).build()
            )
        }
    }
    val context = LocalContext.current
    val mainActivity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
        .filterIsInstance<MainActivity>()
        .firstOrNull()
    val viewIntentUri by mainActivity?.viewIntentUri?.collectAsState() ?: remember { mutableStateOf(null) }
    val isEditIntent by mainActivity?.isEditIntent?.collectAsState() ?: remember { mutableStateOf(false) }

    SharedTransitionLayout(modifier = modifier) {
        var detailOverlay by remember {
            mutableStateOf<DetailOverlayArgs?>(null)
        }

        LaunchedEffect(viewIntentUri, isLoading) {
            val uri = viewIntentUri
            if (uri != null && !isLoading) {
                val editMode = isEditIntent
                val encoded = android.net.Uri.encode(uri.toString())
                detailOverlay = null
                MediaTransitionRegistry.clear()
                navController.popBackStack("gallery", inclusive = false)
                if (editMode) {
                    navController.navigate("editor?uri=$encoded")
                } else {
                    navController.navigate("detail/$encoded?bucket=External")
                }
                mainActivity?.consumeViewIntentUri()
                mainActivity?.consumeEditIntent()
            }
        }
        NavHost(
            navController = navController,
            startDestination = startDest,
            enterTransition = {
                if (MotionTokens.isStandardMotion) {
                    slideInHorizontally(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.StandardEasing),
                        initialOffsetX = { it }
                    ) + fadeIn(
                        animationSpec = tween(MotionTokens.Durations.SHORT, easing = MotionTokens.StandardEasing)
                    )
                } else {
                    slideInHorizontally(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.EmphasizedEasing),
                        initialOffsetX = { (it * 0.25f).toInt() }
                    ) + fadeIn(
                        animationSpec = tween(MotionTokens.Durations.MEDIUM, MotionTokens.Durations.SHORT, easing = MotionTokens.EmphasizedDecelerateEasing)
                    ) + scaleIn(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.EmphasizedAccelerateEasing),
                        initialScale = 0.94f
                    )
                }
            },
            exitTransition = {
                if (MotionTokens.isStandardMotion) {
                    slideOutHorizontally(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.StandardEasing),
                        targetOffsetX = { -(it * 0.33f).toInt() }
                    ) + fadeOut(
                        animationSpec = tween(MotionTokens.Durations.SHORT, easing = MotionTokens.StandardEasing)
                    )
                } else {
                    slideOutHorizontally(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.EmphasizedEasing),
                        targetOffsetX = { -(it * 0.12f).toInt() }
                    ) + fadeOut(
                        animationSpec = tween(MotionTokens.Durations.SHORT, easing = MotionTokens.EmphasizedDecelerateEasing)
                    ) + scaleOut(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.EmphasizedAccelerateEasing),
                        targetScale = 0.94f
                    )
                }
            },
            popEnterTransition = {
                if (MotionTokens.isStandardMotion) {
                    slideInHorizontally(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.StandardEasing),
                        initialOffsetX = { -(it * 0.33f).toInt() }
                    ) + fadeIn(
                        animationSpec = tween(MotionTokens.Durations.SHORT, easing = MotionTokens.StandardEasing)
                    )
                } else {
                    slideInHorizontally(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.EmphasizedEasing),
                        initialOffsetX = { -(it * 0.12f).toInt() }
                    ) + fadeIn(
                        animationSpec = tween(MotionTokens.Durations.MEDIUM, MotionTokens.Durations.SHORT, easing = MotionTokens.EmphasizedDecelerateEasing)
                    )
                }
            },
            popExitTransition = {
                if (MotionTokens.isStandardMotion) {
                    slideOutHorizontally(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.StandardEasing),
                        targetOffsetX = { (it * 0.35f).toInt() }
                    ) + scaleOut(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.StandardEasing),
                        targetScale = 0.90f
                    ) + fadeOut(
                        animationSpec = tween(MotionTokens.Durations.SHORT, easing = MotionTokens.StandardEasing)
                    )
                } else {
                    slideOutHorizontally(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.EmphasizedEasing),
                        targetOffsetX = { (it * 0.25f).toInt() }
                    ) + fadeOut(
                        animationSpec = tween(MotionTokens.Durations.SHORT, easing = MotionTokens.EmphasizedDecelerateEasing)
                    ) + scaleOut(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.EmphasizedAccelerateEasing),
                        targetScale = 0.90f
                    )
                }
            }
        ) {
            composable(
                route = "gallery",
                enterTransition = { fadeIn(animationSpec = MotionTokens.snappySpring()) },
                exitTransition = {
                    if (MediaTransitionRegistry.activeLaunchBounds != null) {
                        ExitTransition.None
                    } else {
                        scaleOut(
                            targetScale = 0.93f,
                            animationSpec = MotionTokens.snappySpring()
                        ) + fadeOut(animationSpec = MotionTokens.snappySpring())
                    }
                },
                popEnterTransition = {
                    if (MediaTransitionRegistry.activeLaunchBounds != null) {
                        EnterTransition.None
                    } else {
                        scaleIn(
                            initialScale = 0.93f,
                            animationSpec = MotionTokens.snappySpring()
                        ) + fadeIn(animationSpec = MotionTokens.snappySpring())
                    }
                },
                popExitTransition = {
                    scaleOut(
                        targetScale = 0.93f,
                        animationSpec = MotionTokens.snappySpring()
                    ) + fadeOut(animationSpec = MotionTokens.snappySpring())
                }
            ) {
                MainAppLayout(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@composable,
                    onPhotoClick = { mediaId, bucket, query ->
                        val highlight = if (bucket == "search_text" || bucket == "search_smart") query else null
                        detailOverlay = DetailOverlayArgs(
                            mediaId = mediaId,
                            bucketName = bucket,
                            highlightText = highlight
                        )
                    },
                    onCreateCollage = { uriStrings ->
                        val encoded = encodeNavUriList(uriStrings)
                        navController.navigate("collage?uris=$encoded")
                    },
                    onCreateStitch = { uriStrings ->
                        val encoded = encodeNavUriList(uriStrings)
                        navController.navigate("stitch?uris=$encoded")
                    },
                    onOpenEditor = { uri ->
                        val encoded = android.net.Uri.encode(uri)
                        navController.navigate("editor?uri=$encoded")
                    },
                    onNavigateToVault = { navController.navigate("vault") },
                    onNavigateToCustomizeToolbars = { navController.navigate("customize_toolbars?target=selection") },
                    viewModel = galleryViewModel
                )
            }

            composable(
                route = "detail/{mediaId}?bucket={bucketName}&highlight={highlightText}",
                arguments = listOf(
                    navArgument("mediaId") { type = NavType.StringType },
                    navArgument("bucketName") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("highlightText") { type = NavType.StringType; nullable = true; defaultValue = null }
                ),
                enterTransition = {
                    if (MediaTransitionRegistry.activeLaunchBounds != null) {
                        EnterTransition.None
                    } else {
                        fadeIn(
                            animationSpec = tween(
                                durationMillis = MotionTokens.Durations.SHORT,
                                easing = MotionTokens.EmphasizedDecelerateEasing
                            )
                        )
                    }
                },
                exitTransition = {
                    slideOutHorizontally(
                        animationSpec = MotionTokens.snappySpring(),
                        targetOffsetX = { -(it * 0.15f).toInt() }
                    ) + fadeOut(animationSpec = MotionTokens.snappySpring())
                },
                popEnterTransition = {
                    slideInHorizontally(
                        animationSpec = MotionTokens.snappySpring(),
                        initialOffsetX = { -(it * 0.15f).toInt() }
                    ) + fadeIn(animationSpec = MotionTokens.snappySpring())
                },
                popExitTransition = {
                    if (MediaTransitionRegistry.activeLaunchBounds != null) {
                        ExitTransition.None
                    } else {
                        fadeOut(
                            animationSpec = tween(
                                durationMillis = MotionTokens.Durations.SHORT,
                                easing = MotionTokens.EmphasizedAccelerateEasing
                            )
                        )
                    }
                }
            ) { backStackEntry ->
                val rawMediaId = backStackEntry.arguments?.getString("mediaId") ?: return@composable
                val mediaId = if (rawMediaId.contains("://")) {
                    rawMediaId
                } else {
                    try { android.net.Uri.decode(rawMediaId) } catch (e: Exception) { rawMediaId }
                }
                val bucketName = backStackEntry.arguments?.getString("bucketName")
                val highlightText = backStackEntry.arguments?.getString("highlightText")

                LaunchedEffect(mediaId, bucketName) {
                    galleryViewModel.loadDetailMedia(mediaId, bucketName)
                }

                val useFullScreen by settingsViewModel.useFullScreen.collectAsState()
                DetailScreen(
                    mediaId = mediaId,
                    bucketName = bucketName,
                    highlightText = highlightText,
                    useFullScreenGlobal = useFullScreen,
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@composable,
                    onBack = { navController.popBackStackSafely(backStackEntry) },
                    onNavigateToEditor = { editUri ->
                        val encoded = android.net.Uri.encode(editUri.toString())
                        navController.navigate("editor?uri=$encoded")
                    },
                    onNavigateToFrameExtractor = { videoUri ->
                        val encoded = android.net.Uri.encode(videoUri.toString())
                        navController.navigate("frame_extractor?uri=$encoded")
                    },
                    onNavigateToVideoTrimmer = { videoUri ->
                        val encoded = android.net.Uri.encode(videoUri.toString())
                        navController.navigate("video_trimmer?uri=$encoded")
                    },
                    onNavigateToPerson = { personId ->
                        navController.navigate("person/$personId")
                    },
                    onNavigateToCustomizeToolbars = { navController.navigate("customize_toolbars?target=viewer") },
                    viewModel = galleryViewModel
                )
            }

            composable(
                route = "collage?uris={uris}",
                arguments = listOf(
                    navArgument("uris") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val uris = decodeNavUriList(backStackEntry.arguments?.getString("uris"))
                CollageScreen(
                    initialUris = uris,
                    onBack = { navController.popBackStackSafely(backStackEntry) }
                )
            }
            composable(
                route = "stitch?uris={uris}",
                arguments = listOf(
                    navArgument("uris") { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val uris = decodeNavUriList(backStackEntry.arguments?.getString("uris"))
                StitchScreen(
                    initialUris = uris,
                    onBack = { navController.popBackStackSafely(backStackEntry) }
                )
            }

            composable(
                route = "editor?uri={uri}",
                arguments = listOf(
                    navArgument("uri") { type = NavType.StringType }
                ),
                enterTransition = {
                    slideInVertically(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.EmphasizedEasing),
                        initialOffsetY = { (it * 0.3f).toInt() }
                    ) + fadeIn(MotionTokens.fastEffectsSpec())
                },
                exitTransition = {
                    slideOutVertically(
                        animationSpec = tween(MotionTokens.Durations.MEDIUM, easing = MotionTokens.EmphasizedEasing),
                        targetOffsetY = { (it * 0.3f).toInt() }
                    ) + fadeOut(MotionTokens.fastEffectsSpec())
                },
                popEnterTransition = { fadeIn(MotionTokens.fastEffectsSpec()) },
                popExitTransition = {
                    slideOutVertically(
                        animationSpec = tween(MotionTokens.Durations.MEDIUM, easing = MotionTokens.EmphasizedEasing),
                        targetOffsetY = { (it * 0.3f).toInt() }
                    ) + fadeOut(MotionTokens.fastEffectsSpec())
                }
            ) { backStackEntry ->
                val uriString = backStackEntry.arguments?.getString("uri") ?: ""
                val uri = android.net.Uri.parse(android.net.Uri.decode(uriString))
                PhotonEditorScreen(
                    imageUri = uri,
                    onBack = { navController.popBackStackSafely(backStackEntry) },
                    onSaved = { savedUri ->
                        galleryViewModel.notifyMediaItemEdited(savedUri, isOverwrite = (savedUri == uri))
                    }
                )
            }

            composable(
                route = "frame_extractor?uri={uri}",
                arguments = listOf(
                    navArgument("uri") { type = NavType.StringType }
                ),
                enterTransition = {
                    slideInVertically(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.EmphasizedEasing),
                        initialOffsetY = { (it * 0.3f).toInt() }
                    ) + fadeIn(MotionTokens.fastEffectsSpec())
                },
                exitTransition = {
                    slideOutVertically(
                        animationSpec = tween(MotionTokens.Durations.MEDIUM, easing = MotionTokens.EmphasizedEasing),
                        targetOffsetY = { (it * 0.3f).toInt() }
                    ) + fadeOut(MotionTokens.fastEffectsSpec())
                },
                popEnterTransition = { fadeIn(MotionTokens.fastEffectsSpec()) },
                popExitTransition = {
                    slideOutVertically(
                        animationSpec = tween(MotionTokens.Durations.MEDIUM, easing = MotionTokens.EmphasizedEasing),
                        targetOffsetY = { (it * 0.3f).toInt() }
                    ) + fadeOut(MotionTokens.fastEffectsSpec())
                }
            ) { backStackEntry ->
                val uriString = backStackEntry.arguments?.getString("uri") ?: ""
                val uri = android.net.Uri.parse(android.net.Uri.decode(uriString))
                VideoFrameExtractorScreen(
                    videoUri = uri,
                    onBack = { navController.popBackStackSafely(backStackEntry) }
                )
            }

            composable(
                route = "video_trimmer?uri={uri}",
                arguments = listOf(
                    navArgument("uri") { type = NavType.StringType }
                ),
                enterTransition = {
                    slideInVertically(
                        animationSpec = tween(MotionTokens.Durations.LONG, easing = MotionTokens.EmphasizedEasing),
                        initialOffsetY = { (it * 0.3f).toInt() }
                    ) + fadeIn(MotionTokens.fastEffectsSpec())
                },
                exitTransition = {
                    slideOutVertically(
                        animationSpec = tween(MotionTokens.Durations.MEDIUM, easing = MotionTokens.EmphasizedEasing),
                        targetOffsetY = { (it * 0.3f).toInt() }
                    ) + fadeOut(MotionTokens.fastEffectsSpec())
                },
                popEnterTransition = { fadeIn(MotionTokens.fastEffectsSpec()) },
                popExitTransition = {
                    slideOutVertically(
                        animationSpec = tween(MotionTokens.Durations.MEDIUM, easing = MotionTokens.EmphasizedEasing),
                        targetOffsetY = { (it * 0.3f).toInt() }
                    ) + fadeOut(MotionTokens.fastEffectsSpec())
                }
            ) { backStackEntry ->
                val uriString = backStackEntry.arguments?.getString("uri") ?: ""
                val uri = android.net.Uri.parse(android.net.Uri.decode(uriString))
                VideoTrimmerScreen(
                    videoUri = uri,
                    onBack = { navController.popBackStackSafely(backStackEntry) },
                    onSaved = { savedUri, isOverwrite ->
                        galleryViewModel.notifyMediaItemEdited(savedUri, isOverwrite = isOverwrite)
                    }
                )
            }

            composable("vault") {
                PrivateSpaceScreen(
                    viewModel = galleryViewModel,
                    onNavigateBack = { navController.popBackStackSafely() }
                )
            }

            composable("people") {
                PeopleScreen(
                    onBack = { navController.popBackStackSafely() },
                    onPersonClick = { personId -> navController.navigate("person/$personId") },
                    onStartScan = { settingsViewModel.startFaceIndexing() },
                    onNavigateToSettings = {
                        navController.navigate("settings")
                    }
                )
            }

            composable(
                route = "person/{personId}",
                arguments = listOf(
                    navArgument("personId") { type = NavType.LongType }
                )
            ) { backStackEntry ->
                val personId = backStackEntry.arguments?.getLong("personId") ?: return@composable
                PersonDetailScreen(
                    personId = personId,
                    onBack = { navController.popBackStackSafely(backStackEntry) },
                    onMediaClick = { media ->
                        val uri = android.net.Uri.parse(media.uriString)
                        val bucket = "person:$personId"
                        galleryViewModel.setInitialDetailItem(
                            GalleryItem(
                                id = media.id.toString(),
                                uri = uri,
                                bucketName = media.bucketName,
                                dateAdded = media.dateAdded,
                                size = media.size,
                                name = media.name,
                                dateModified = media.dateModified,
                                path = media.filePath,
                                isVideo = media.isVideo,
                                durationMs = media.durationMs,
                                localExists = true,
                                resolvedUri = uri,
                                latitude = media.latitude,
                                longitude = media.longitude
                            ),
                            bucket
                        )
                        detailOverlay = DetailOverlayArgs(
                            mediaId = media.id.toString(),
                            bucketName = bucket,
                            highlightText = null
                        )
                    },
                    onCreateCollage = { uris ->
                        val encoded = encodeNavUriList(uris)
                        navController.navigate("collage?uris=$encoded")
                    },
                    onCreateStitch = { uris ->
                        val encoded = encodeNavUriList(uris)
                        navController.navigate("stitch?uris=$encoded")
                    }
                )
            }

            composable(
                route = "customize_toolbars?target={target}",
                arguments = listOf(
                    navArgument("target") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = "viewer"
                    }
                )
            ) { backStackEntry ->
                val targetArg = backStackEntry.arguments?.getString("target") ?: "viewer"
                val initialTarget = if (targetArg.equals("selection", ignoreCase = true)) {
                    ToolbarCustomizationTarget.SELECTION_DOCK
                } else {
                    ToolbarCustomizationTarget.VIEWER
                }
                CustomizeToolbarsScreen(
                    onBackClick = { navController.popBackStackSafely(backStackEntry) },
                    settingsViewModel = settingsViewModel,
                    initialTarget = initialTarget,
                    showTopBar = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                )
            }
        }

        AnimatedVisibility(
            visible = detailOverlay != null,
            enter = if (MediaTransitionRegistry.activeLaunchBounds != null) {
                EnterTransition.None
            } else {
                fadeIn(
                    animationSpec = tween(
                        durationMillis = MotionTokens.Durations.SHORT,
                        easing = MotionTokens.EmphasizedDecelerateEasing
                    )
                )
            },
            exit = if (MediaTransitionRegistry.activeLaunchBounds != null) {
                ExitTransition.None
            } else {
                fadeOut(
                    animationSpec = tween(
                        durationMillis = MotionTokens.Durations.SHORT,
                        easing = MotionTokens.EmphasizedAccelerateEasing
                    )
                )
            }
        ) {
            val args = detailOverlay
            if (args != null) {
                key(args.mediaId, args.bucketName, args.highlightText) {
                    LaunchedEffect(args.mediaId, args.bucketName) {
                        galleryViewModel.loadDetailMedia(args.mediaId, args.bucketName)
                    }
                    val useFullScreen by settingsViewModel.useFullScreen.collectAsState()
                    DetailScreen(
                        mediaId = args.mediaId,
                        bucketName = args.bucketName,
                        highlightText = args.highlightText,
                        useFullScreenGlobal = useFullScreen,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this@AnimatedVisibility,
                        onBack = { detailOverlay = null },
                        onNavigateToEditor = { editUri ->
                            detailOverlay = null
                            val encoded = android.net.Uri.encode(editUri.toString())
                            navController.navigate("editor?uri=$encoded")
                        },
                        onNavigateToFrameExtractor = { videoUri ->
                            detailOverlay = null
                            val encoded = android.net.Uri.encode(videoUri.toString())
                            navController.navigate("frame_extractor?uri=$encoded")
                        },
                        onNavigateToVideoTrimmer = { videoUri ->
                            detailOverlay = null
                            val encoded = android.net.Uri.encode(videoUri.toString())
                            navController.navigate("video_trimmer?uri=$encoded")
                        },
                        onNavigateToPerson = { personId ->
                            detailOverlay = null
                            navController.navigate("person/$personId")
                        },
                        onNavigateToCustomizeToolbars = {
                            detailOverlay = null
                            navController.navigate("customize_toolbars?target=viewer")
                        },
                        viewModel = galleryViewModel
                    )
                }
            }
        }
    }
}
