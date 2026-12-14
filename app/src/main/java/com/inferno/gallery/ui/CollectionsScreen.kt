@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.inferno.gallery.ui

import android.graphics.Matrix
import android.graphics.RectF
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.inferno.gallery.ui.utils.rememberExistingFile
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.inferno.gallery.R
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.db.BucketInfo
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.theme.ShapeLargeIncreased
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.SpacingTokens
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.File

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun CollectionsScreen(
    modifier: Modifier = Modifier,
    sharedTransitionScope: androidx.compose.animation.SharedTransitionScope? = null,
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
    onCreateCollage: (List<String>) -> Unit = {},
    onCreateStitch: (List<String>) -> Unit = {},
    onOpenEditor: (String) -> Unit = {}
) {
    val context = LocalContext.current

    // ── 1. People & Pets ──
    val peopleViewModel: com.inferno.gallery.ui.people.PeopleViewModel = run {
        var cur: Any? = LocalContext.current
        while (cur is android.content.ContextWrapper) {
            if (cur is androidx.lifecycle.ViewModelStoreOwner) break
            cur = cur.baseContext
        }
        androidx.lifecycle.viewmodel.compose.viewModel(
            viewModelStoreOwner = cur as androidx.lifecycle.ViewModelStoreOwner
        )
    }
    val allPeople by peopleViewModel.allPersons.collectAsState()
    val people = allPeople

    // ── 2. Places ──
    val placesClusters by viewModel.placesClusters.collectAsState()

    // ── 3. Documents ──
    val documentBuckets by viewModel.documentBuckets.collectAsState()

    // ── 4. Capture Modes ──
    val mediaTypeBuckets by viewModel.mediaTypeBuckets.collectAsState()

    // ── 5. Utilities & Tools ──
    val favoriteItems by viewModel.favoriteMedia.collectAsState()
    val trashCount by viewModel.trashCount.collectAsState()
    val vaultItemCount by viewModel.vaultItemCount.collectAsState()
    val videoCount by viewModel.videoCount.collectAsState()
    val albums by viewModel.allAlbums.collectAsState()
    val screenshotsCount = remember(albums) {
        albums.firstOrNull { it.bucketName.equals("Screenshots", ignoreCase = true) }?.itemCount
            ?: albums.filter { it.bucketName.contains("Screenshot", ignoreCase = true) }.sumOf { it.itemCount }
    }

    // ── Action Launchers ──
    val selectAtLeastTwoToast = stringResource(R.string.toast_select_at_least_two_photos)
    val pickCollageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9)
    ) { uris ->
        if (uris.size >= 2) {
            onCreateCollage(uris.map { it.toString() })
        } else if (uris.size == 1) {
            Toast.makeText(context, selectAtLeastTwoToast, Toast.LENGTH_SHORT).show()
        }
    }

    val pickStitchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.size >= 2) {
            onCreateStitch(uris.map { it.toString() })
        } else if (uris.size == 1) {
            Toast.makeText(context, selectAtLeastTwoToast, Toast.LENGTH_SHORT).show()
        }
    }

    val pickEditorLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onOpenEditor(uri.toString())
        }
    }

    val lazyListState = rememberLazyListState()

    LaunchedEffect(viewModel) {
        viewModel.collectionsScrollToTopTrigger.collect {
            lazyListState.animateScrollToItem(0, 0)
        }
    }

    LaunchedEffect(lazyListState) {
        snapshotFlow {
            lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 32
        }
            .distinctUntilChanged()
            .collect { isScrolled ->
                viewModel.setTopBarCollapsed(isScrolled)
            }
    }

    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val pullToRefreshState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            viewModel.refreshMedia()
        },
        modifier = modifier.fillMaxSize(),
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
        LazyColumn(
            state = lazyListState,
            contentPadding = PaddingValues(
                start = SpacingTokens.L,
                end = SpacingTokens.L,
                top = contentPadding.calculateTopPadding() + SpacingTokens.M,
                bottom = contentPadding.calculateBottomPadding() + SpacingTokens.XXL
            ),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.L),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = com.inferno.gallery.ui.utils.ResponsiveLayoutHelper.TabletContentMaxWidth)
                .fillMaxWidth()
                .fillMaxHeight()
        ) {
            // ── 1 & 2. People & Places Side-by-Side 2x2 Mosaic Cards ──
            item(key = "section_people_places_cards") {
                CollectionsPeoplePlacesRow(
                    people = people,
                    placesClusters = placesClusters,
                    onPeopleClick = onNavigateToPeople,
                    onPlacesClick = {
                        if (placesClusters.isNotEmpty()) {
                            onNavigateToPlacesList()
                        } else {
                            onNavigateToPhotoMap()
                        }
                    }
                )
            }

            // ── 3. Documents ──
            if (documentBuckets.isNotEmpty()) {
                item(key = "header_documents") {
                    SectionHeader(
                        title = stringResource(R.string.section_documents),
                        count = documentBuckets.size,
                        isCollapsible = false
                    )
                }

                item(key = "content_documents") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S),
                        contentPadding = PaddingValues(horizontal = SpacingTokens.XS)
                    ) {
                            items(documentBuckets, key = { "document_${it.bucketName}" }) { docBucket ->
                                val title = when (docBucket.bucketName) {
                                    BucketNames.DOC_BOOKS_MAGAZINES -> stringResource(R.string.doc_books_magazines)
                                    BucketNames.DOC_EVENTS -> stringResource(R.string.doc_events)
                                    BucketNames.DOC_IDS -> stringResource(R.string.doc_ids)
                                    BucketNames.DOC_NOTES -> stringResource(R.string.doc_notes)
                                    BucketNames.DOC_PAYMENTS -> stringResource(R.string.doc_payments)
                                    BucketNames.DOC_RECEIPTS -> stringResource(R.string.doc_receipts)
                                    BucketNames.DOC_SOCIAL -> stringResource(R.string.doc_social)
                                    else -> stringResource(R.string.doc_documents)
                                }
                                val iconRes = when (docBucket.bucketName) {
                                    BucketNames.DOC_BOOKS_MAGAZINES -> R.drawable.ic_ms_menu_book
                                    BucketNames.DOC_EVENTS -> R.drawable.ic_ms_confirmation_number
                                    BucketNames.DOC_IDS -> R.drawable.ic_ms_badge
                                    BucketNames.DOC_NOTES -> R.drawable.ic_ms_edit_note
                                    BucketNames.DOC_PAYMENTS -> R.drawable.ic_ms_payments
                                    BucketNames.DOC_RECEIPTS -> R.drawable.ic_ms_receipt_long
                                    BucketNames.DOC_SOCIAL -> R.drawable.ic_ms_share
                                    else -> R.drawable.ic_ms_description
                                }

                                val docInteraction = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = { onAlbumClick(docBucket.bucketName) },
                                    interactionSource = docInteraction,
                                    shape = ShapeLargeIncreased,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shadowElevation = 0.dp,
                                    modifier = Modifier
                                        .width(120.dp)
                                        .collectionsSmoothPressScale(docInteraction)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(ShapeMedium),
                                            shape = ShapeMedium,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            shadowElevation = 0.dp
                                        ) {
                                            if (docBucket.coverUri != Uri.EMPTY) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context)
                                                        .data(docBucket.coverUri)
                                                        .size(280)
                                                        .crossfade(true)
                                                        .build(),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Surface(
                                                        shape = ShapeFull,
                                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                        modifier = Modifier.size(36.dp),
                                                        shadowElevation = 0.dp
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = ImageVector.vectorResource(iconRes),
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(IconSizeTokens.M)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(SpacingTokens.XS))
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 2.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.media_count_multiple, docBucket.itemCount),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                }
            }

            // ── 4. Capture Modes ──
            if (mediaTypeBuckets.isNotEmpty()) {
                item(key = "header_media_types") {
                    SectionHeader(
                        title = stringResource(R.string.section_capture_modes),
                        count = mediaTypeBuckets.size,
                        isCollapsible = false
                    )
                }

                item(key = "content_media_types") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S),
                        contentPadding = PaddingValues(horizontal = SpacingTokens.XS)
                    ) {
                            items(mediaTypeBuckets, key = { "media_type_${it.bucketName}" }) { mediaType ->
                                val title = when (mediaType.bucketName) {
                                    BucketNames.MEDIA_TYPE_RAW -> stringResource(R.string.mode_raw)
                                    BucketNames.MEDIA_TYPE_PANORAMAS -> stringResource(R.string.mode_panoramas)
                                    BucketNames.MEDIA_TYPE_SLOW_MO -> stringResource(R.string.mode_slow_mo)
                                    BucketNames.MEDIA_TYPE_ANIMATIONS -> stringResource(R.string.mode_animations)
                                    BucketNames.MEDIA_TYPE_NIGHT -> stringResource(R.string.mode_night)
                                    BucketNames.MEDIA_TYPE_PHOTO_SPHERE -> stringResource(R.string.mode_photo_sphere)
                                    BucketNames.MEDIA_TYPE_PORTRAIT -> stringResource(R.string.mode_portrait)
                                    BucketNames.MEDIA_TYPE_MACRO -> stringResource(R.string.mode_macro)
                                    BucketNames.MEDIA_TYPE_TIMELAPSE -> stringResource(R.string.mode_timelapse)
                                    BucketNames.MEDIA_TYPE_MOTION_PHOTOS -> stringResource(R.string.mode_motion_photos)
                                    BucketNames.MEDIA_TYPE_BURSTS -> stringResource(R.string.mode_bursts)
                                    BucketNames.MEDIA_TYPE_ULTRA_HDR -> stringResource(R.string.mode_ultra_hdr)
                                    BucketNames.MEDIA_TYPE_SELFIES -> stringResource(R.string.mode_selfies)
                                    BucketNames.MEDIA_TYPE_STICKERS -> stringResource(R.string.mode_stickers)
                                    else -> stringResource(R.string.nav_photos)
                                }
                                val iconRes = when (mediaType.bucketName) {
                                    BucketNames.MEDIA_TYPE_RAW -> R.drawable.ic_ms_photo_camera
                                    BucketNames.MEDIA_TYPE_PANORAMAS -> R.drawable.ic_ms_aspect_ratio
                                    BucketNames.MEDIA_TYPE_SLOW_MO -> R.drawable.ic_ms_schedule
                                    BucketNames.MEDIA_TYPE_ANIMATIONS -> R.drawable.ic_ms_auto_fix_high
                                    BucketNames.MEDIA_TYPE_NIGHT -> R.drawable.ic_ms_wb_twilight
                                    BucketNames.MEDIA_TYPE_PHOTO_SPHERE -> R.drawable.ic_ms_vrpano
                                    BucketNames.MEDIA_TYPE_PORTRAIT -> R.drawable.ic_ms_person
                                    BucketNames.MEDIA_TYPE_MACRO -> R.drawable.ic_ms_filter_vintage
                                    BucketNames.MEDIA_TYPE_TIMELAPSE -> R.drawable.ic_ms_timelapse
                                    BucketNames.MEDIA_TYPE_MOTION_PHOTOS -> R.drawable.ic_ms_motion_photos_on
                                    BucketNames.MEDIA_TYPE_BURSTS -> R.drawable.ic_ms_burst_mode
                                    BucketNames.MEDIA_TYPE_ULTRA_HDR -> R.drawable.ic_ms_hdr_on
                                    BucketNames.MEDIA_TYPE_SELFIES -> R.drawable.ic_ms_face
                                    BucketNames.MEDIA_TYPE_STICKERS -> R.drawable.ic_ms_auto_fix_high
                                    else -> R.drawable.ic_ms_image
                                }

                                val mediaInteraction = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = { onAlbumClick(mediaType.bucketName) },
                                    interactionSource = mediaInteraction,
                                    shape = ShapeLargeIncreased,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shadowElevation = 0.dp,
                                    modifier = Modifier
                                        .width(160.dp)
                                        .collectionsSmoothPressScale(mediaInteraction)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f)
                                                .clip(ShapeMedium),
                                            shape = ShapeMedium,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            shadowElevation = 0.dp
                                        ) {
                                            if (mediaType.coverUri != Uri.EMPTY) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context)
                                                        .data(mediaType.coverUri)
                                                        .size(512)
                                                        .crossfade(true)
                                                        .build(),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Surface(
                                                        shape = ShapeFull,
                                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                        modifier = Modifier.size(36.dp),
                                                        shadowElevation = 0.dp
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = ImageVector.vectorResource(iconRes),
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(IconSizeTokens.M)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(SpacingTokens.XS))
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 2.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.media_count_multiple, mediaType.itemCount),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                }
            }

            // ── 5. Utilities (2×2 segmented spaces) ──
            item(key = "header_utilities") {
                SectionHeader(
                    title = stringResource(R.string.section_utilities_spaces),
                    isCollapsible = false
                )
            }

            item(key = "content_utilities") {
                val favTitle = stringResource(R.string.album_favorites)
                val screenTitle = stringResource(R.string.album_screenshots)
                val vidTitle = stringResource(R.string.album_videos)
                val vaultTitle = stringResource(R.string.album_vault)
                val vaultProtected = stringResource(R.string.vault_status_protected)
                val favSub = stringResource(
                    if (favoriteItems.size == 1) R.string.photo_count_single else R.string.photo_count_multiple,
                    favoriteItems.size
                )
                val screenSub = stringResource(
                    if (screenshotsCount == 1) R.string.media_count_single else R.string.media_count_multiple,
                    screenshotsCount
                )
                val vidSub = stringResource(
                    if (videoCount == 1) R.string.clip_count_single else R.string.clip_count_multiple,
                    videoCount
                )
                val usePinText = stringResource(R.string.auth_use_pin)

                val utilities = remember(
                    favoriteItems.size, screenshotsCount, videoCount, vaultItemCount,
                    favTitle, screenTitle, vidTitle, vaultTitle, vaultProtected,
                    favSub, screenSub, vidSub, usePinText
                ) {
                    listOf(
                        UtilityItem(
                            title = favTitle,
                            iconRes = R.drawable.ic_ms_star,
                            count = favoriteItems.size,
                            subtitle = favSub,
                            onClick = { onAlbumClick("Favorites") }
                        ),
                        UtilityItem(
                            title = screenTitle,
                            iconRes = R.drawable.ic_ms_aspect_ratio,
                            count = screenshotsCount,
                            subtitle = screenSub,
                            onClick = { onAlbumClick("Screenshots") }
                        ),
                        UtilityItem(
                            title = vidTitle,
                            iconRes = R.drawable.ic_ms_play_arrow,
                            count = videoCount,
                            subtitle = vidSub,
                            onClick = { onAlbumClick("Videos") }
                        ),
                        UtilityItem(
                            title = vaultTitle,
                            iconRes = R.drawable.ic_ms_lock,
                            count = vaultItemCount,
                            subtitle = vaultProtected,
                            onClick = {
                                val activity = context as? androidx.fragment.app.FragmentActivity
                                if (activity != null) {
                                    if (viewModel.vaultAuthManager.isPinConfigured(activity)) {
                                        if (viewModel.vaultAuthManager.canAuthenticateWithBiometrics(activity)) {
                                            viewModel.vaultAuthManager.authenticate(
                                                activity = activity,
                                                negativeButtonText = usePinText,
                                                onSuccess = onNavigateToVault,
                                                onNegativeButton = onNavigateToVault,
                                                onFailure = { onNavigateToVault() }
                                            )
                                        } else {
                                            onNavigateToVault()
                                        }
                                    } else {
                                        onNavigateToVault()
                                    }
                                } else {
                                    onNavigateToVault()
                                }
                            }
                        )
                    )
                }

                CollectionsSegmentedUtilityGrid(
                    items = utilities,
                    accentIcons = false
                )
            }

            // ── 6. Tools (Create & Clean 2×2) ──
            item(key = "header_tools") {
                SectionHeader(
                    title = stringResource(R.string.section_tools),
                    isCollapsible = false
                )
            }

            item(key = "content_tools") {
                val collageTitle = stringResource(R.string.action_collage)
                val stitchTitle = stringResource(R.string.action_stitch)
                val editorTitle = stringResource(R.string.action_edit)
                val cleanUpTitle = stringResource(R.string.utility_clean_up)
                val layoutsSub = stringResource(R.string.tool_sub_layouts)
                val mergeSub = stringResource(R.string.tool_sub_merge)
                val adjustSub = stringResource(R.string.tool_sub_adjust)
                val duplicatesSub = stringResource(R.string.tool_sub_duplicates)
                val reclaimableCleanupBytes by viewModel.totalCleanupReclaimableBytes.collectAsState()
                val formattedFreeSize = remember(reclaimableCleanupBytes) {
                    if (reclaimableCleanupBytes > 0L) {
                        android.text.format.Formatter.formatShortFileSize(context, reclaimableCleanupBytes)
                    } else ""
                }
                val cleanUpSubtitle = if (reclaimableCleanupBytes > 0L) {
                    stringResource(R.string.cleanup_can_free, formattedFreeSize)
                } else {
                    duplicatesSub
                }

                val tools = remember(
                    collageTitle, stitchTitle, editorTitle, cleanUpTitle,
                    layoutsSub, mergeSub, adjustSub, cleanUpSubtitle
                ) {
                    listOf(
                        UtilityItem(
                            title = collageTitle,
                            iconRes = R.drawable.ic_ms_dashboard,
                            subtitle = layoutsSub,
                            onClick = {
                                pickCollageLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ),
                        UtilityItem(
                            title = stitchTitle,
                            iconRes = R.drawable.ic_ms_merge,
                            subtitle = mergeSub,
                            onClick = {
                                pickStitchLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ),
                        UtilityItem(
                            title = editorTitle,
                            iconRes = R.drawable.ic_ms_tune,
                            subtitle = adjustSub,
                            onClick = {
                                pickEditorLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ),
                        UtilityItem(
                            title = cleanUpTitle,
                            iconRes = R.drawable.ic_ms_cleaning_services,
                            subtitle = cleanUpSubtitle,
                            onClick = onNavigateToDuplicateCleaner
                        )
                    )
                }

                CollectionsSegmentedUtilityGrid(
                    items = tools,
                    accentIcons = true,
                    accentSubtitleIndices = if (reclaimableCleanupBytes > 0L) setOf(3) else emptySet()
                )
            }

            // ── 7. Trash (Separated footer row at bottom) ──
            item(key = "footer_trash") {
                TrashRow(trashCount = trashCount, onAlbumClick = onAlbumClick)
            }
        }
    }
}

@Composable
private fun CollectionsSegmentedUtilityGrid(
    items: List<UtilityItem>,
    accentIcons: Boolean = false,
    accentSubtitleIndices: Set<Int> = emptySet(),
    modifier: Modifier = Modifier
) {
    val isExpanded = com.inferno.gallery.ui.utils.rememberScreenWidthDp() >= 840
    val rows = items.chunked(if (isExpanded) 4 else 2)
    val iconShape = if (accentIcons) RoundedCornerShape(12.dp) else ShapeFull
    val iconContainer = if (accentIcons) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val iconTint = if (accentIcons) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        rows.forEachIndexed { rowIndex, rowItems ->
            val isFirstRow = rowIndex == 0
            val isLastRow = rowIndex == rows.lastIndex
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                rowItems.forEachIndexed { colIndex, item ->
                    val flatIndex = rowIndex * 2 + colIndex
                    val outerRadius = 22.dp
                    val innerRadius = 8.dp
                    val tileShape = RoundedCornerShape(
                        topStart = if (isFirstRow && colIndex == 0) outerRadius else innerRadius,
                        topEnd = if (isFirstRow && colIndex == 1) outerRadius else innerRadius,
                        bottomStart = if (isLastRow && colIndex == 0) outerRadius else innerRadius,
                        bottomEnd = if (isLastRow && colIndex == 1) outerRadius else innerRadius
                    )
                    val tileInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = item.onClick,
                        interactionSource = tileInteraction,
                        shape = tileShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(62.dp)
                            .collectionsSmoothPressScale(tileInteraction)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = iconShape,
                                color = iconContainer,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(item.iconRes),
                                        contentDescription = item.title,
                                        tint = iconTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!item.subtitle.isNullOrBlank()) {
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.5.sp,
                                            letterSpacing = (-0.1).sp,
                                            fontWeight = if (flatIndex in accentSubtitleIndices) FontWeight.Medium else FontWeight.Normal
                                        ),
                                        color = if (flatIndex in accentSubtitleIndices) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

@Composable
private fun CollectionsPeoplePlacesRow(
    people: List<PersonEntity>,
    placesClusters: List<BucketInfo>,
    onPeopleClick: () -> Unit,
    onPlacesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CollectionsPeopleMosaicCard(
            people = people,
            onClick = onPeopleClick,
            modifier = Modifier.weight(1f)
        )
        CollectionsPlacesMosaicCard(
            placesClusters = placesClusters,
            onClick = onPlacesClick,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CollectionsPeopleMosaicCard(
    people: List<PersonEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val topPeople = remember(people) { people.take(4) }
    val cardShape = RoundedCornerShape(26.dp)
    val subtitle = when (people.size) {
        0 -> stringResource(R.string.collections_people_empty_sub)
        1 -> stringResource(R.string.collections_people_count_one)
        else -> stringResource(R.string.collections_people_count_many, people.size)
    }

    val placesInteraction = remember { MutableInteractionSource() }
    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 0.dp,
        modifier = modifier
            .collectionsSmoothPressScale(placesInteraction)
            .clip(cardShape)
            .clickable(
                interactionSource = placesInteraction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(4.dp)
            ) {
                when (topPeople.size) {
                    0 -> {
                        CollectionsPeoplePreviewTile(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                        )
                    }
                    1 -> {
                        PersonMosaicAvatarTile(
                            person = topPeople[0],
                            shape = CircleShape,
                            fallbackIconSize = 40.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                        )
                    }
                    2 -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PersonMosaicAvatarTile(
                                person = topPeople[0],
                                shape = CircleShape,
                                fallbackIconSize = 24.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                            PersonMosaicAvatarTile(
                                person = topPeople[1],
                                shape = CircleShape,
                                fallbackIconSize = 24.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                    3 -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PersonMosaicAvatarTile(
                                person = topPeople[0],
                                shape = CircleShape,
                                fallbackIconSize = 26.dp,
                                modifier = Modifier
                                    .weight(1.1f)
                                    .fillMaxHeight()
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PersonMosaicAvatarTile(
                                    person = topPeople[1],
                                    shape = CircleShape,
                                    fallbackIconSize = 20.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                                PersonMosaicAvatarTile(
                                    person = topPeople[2],
                                    shape = CircleShape,
                                    fallbackIconSize = 20.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            }
                        }
                    }
                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (rowIndex in 0..1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (colIndex in 0..1) {
                                        val person = topPeople[rowIndex * 2 + colIndex]
                                        PersonMosaicAvatarTile(
                                            person = person,
                                            shape = CircleShape,
                                            fallbackIconSize = 22.dp,
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CollectionsMosaicCardFooter(
                title = stringResource(R.string.people_title),
                subtitle = subtitle
            )
        }
    }
}

@Composable
private fun PersonMosaicAvatarTile(
    person: PersonEntity,
    shape: Shape,
    fallbackIconSize: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coverFile = rememberExistingFile(person.coverCropPath)
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        if (coverFile != null) {
            val request = remember(coverFile) {
                ImageRequest.Builder(context)
                    .data(coverFile)
                    .size(280)
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = person.name ?: stringResource(R.string.person_fallback),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (!person.name.isNullOrBlank()) {
            Text(
                text = person.name.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(fallbackIconSize)
            )
        }
    }
}

@Composable
private fun CollectionsPlacesMosaicCard(
    placesClusters: List<BucketInfo>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topPlaces = remember(placesClusters) { placesClusters.take(4) }
    val cardShape = RoundedCornerShape(26.dp)
    val thumbShape = RoundedCornerShape(16.dp)
    val subtitle = when (placesClusters.size) {
        0 -> stringResource(R.string.explore_map)
        1 -> stringResource(R.string.collections_places_count_one)
        else -> stringResource(R.string.collections_places_count_many, placesClusters.size)
    }

    val placesInteraction = remember { MutableInteractionSource() }
    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 0.dp,
        modifier = modifier
            .collectionsSmoothPressScale(placesInteraction)
            .clip(cardShape)
            .clickable(
                interactionSource = placesInteraction,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(4.dp)
            ) {
                when (topPlaces.size) {
                    0 -> {
                        CollectionsMapPreviewTile(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                        )
                    }
                    1 -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            PlaceMosaicThumbnail(
                                cluster = topPlaces[0],
                                shape = thumbShape,
                                modifier = Modifier
                                    .weight(1.65f)
                                    .fillMaxHeight()
                            )
                            CollectionsMapMiniStripTile(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(thumbShape)
                            )
                        }
                    }
                    2 -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            PlaceMosaicThumbnail(
                                cluster = topPlaces[0],
                                shape = thumbShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                            PlaceMosaicThumbnail(
                                cluster = topPlaces[1],
                                shape = thumbShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                    3 -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            PlaceMosaicThumbnail(
                                cluster = topPlaces[0],
                                shape = thumbShape,
                                modifier = Modifier
                                    .weight(1.15f)
                                    .fillMaxHeight()
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                PlaceMosaicThumbnail(
                                    cluster = topPlaces[1],
                                    shape = thumbShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                                PlaceMosaicThumbnail(
                                    cluster = topPlaces[2],
                                    shape = thumbShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            }
                        }
                    }
                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            for (rowIndex in 0..1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    for (colIndex in 0..1) {
                                        val cluster = topPlaces[rowIndex * 2 + colIndex]
                                        PlaceMosaicThumbnail(
                                            cluster = cluster,
                                            shape = thumbShape,
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CollectionsMosaicCardFooter(
                title = stringResource(R.string.section_places),
                subtitle = subtitle
            )
        }
    }
}

@Composable
private fun PlaceMosaicThumbnail(
    cluster: BucketInfo,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(Uri.parse(cluster.representativeUri))
                .size(280)
                .crossfade(true)
                .build(),
            contentDescription = cluster.bucketName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun CollectionsMosaicCardFooter(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun buildScaledM3ShapePath(
    polygon: RoundedPolygon,
    center: Offset,
    sizePx: Float
): Path {
    val androidPath = polygon.toPath()
    val bounds = RectF()
    androidPath.computeBounds(bounds, true)
    val maxDim = maxOf(bounds.width(), bounds.height()).coerceAtLeast(1e-4f)
    val ox = (maxDim - bounds.width()) / 2f
    val oy = (maxDim - bounds.height()) / 2f
    val scale = sizePx / maxDim
    val matrix = Matrix().apply {
        postTranslate(-bounds.left + ox, -bounds.top + oy)
        postScale(scale, scale)
        postTranslate(center.x - sizePx / 2f, center.y - sizePx / 2f)
    }
    androidPath.transform(matrix)
    return androidPath.asComposePath()
}

@Composable
private fun CollectionsPeoplePreviewTile(
    modifier: Modifier = Modifier
) {
    val bgColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val accentTopColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
    val waveColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.56f)
    val miniLeftColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val miniLeftDotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
    val miniRightColor = MaterialTheme.colorScheme.primaryContainer
    val miniRightDotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.82f)
    val shadowColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val heroColor = MaterialTheme.colorScheme.primary
    val portraitBgColor = MaterialTheme.colorScheme.onPrimary

    Spacer(
        modifier = modifier
            .background(bgColor)
            .drawWithCache {
                val s = minOf(size.width, size.height) / 160f
                val ox = (size.width - 160f * s) / 2f
                val oy = (size.height - 160f * s) / 2f
                fun px(x: Float) = ox + x * s
                fun py(y: Float) = oy + y * s

                val topAccentPath = Path().apply {
                    moveTo(px(86f), py(-8f))
                    lineTo(px(168f), py(-8f))
                    lineTo(px(168f), py(52f))
                    quadraticTo(px(146f), py(58f), px(124f), py(48f))
                    quadraticTo(px(92f), py(34f), px(86f), py(-8f))
                    close()
                }
                val bottomWavePath = Path().apply {
                    moveTo(px(-10f), py(120f))
                    quadraticTo(px(46f), py(98f), px(102f), py(116f))
                    quadraticTo(px(136f), py(128f), px(170f), py(102f))
                    lineTo(px(170f), py(170f))
                    lineTo(px(-10f), py(170f))
                    close()
                }
                val miniLeftCookie = buildScaledM3ShapePath(
                    polygon = MaterialShapes.Cookie4Sided,
                    center = Offset(px(34f), py(46f)),
                    sizePx = 26f * s
                )
                val miniRightCookie = buildScaledM3ShapePath(
                    polygon = MaterialShapes.Cookie6Sided,
                    center = Offset(px(127f), py(110f)),
                    sizePx = 28f * s
                )
                val heroCookie = buildScaledM3ShapePath(
                    polygon = MaterialShapes.Cookie9Sided,
                    center = Offset(px(80f), py(77f)),
                    sizePx = 84f * s
                )
                val portraitCenter = Offset(px(80f), py(77f))
                val portraitRadius = 23.5f * s
                val portraitClip = Path().apply {
                    addOval(Rect(center = portraitCenter, radius = portraitRadius))
                }
                val shouldersPath = Path().apply {
                    moveTo(px(59f), py(103f))
                    cubicTo(px(59f), py(87f), px(68f), py(81.5f), px(80f), py(81.5f))
                    cubicTo(px(92f), py(81.5f), px(101f), py(87f), px(101f), py(103f))
                    close()
                }

                onDrawBehind {
                    drawPath(path = topAccentPath, color = accentTopColor)
                    drawPath(path = bottomWavePath, color = waveColor)

                    drawPath(path = miniLeftCookie, color = miniLeftColor)
                    drawCircle(
                        color = miniLeftDotColor,
                        radius = 2.8f * s,
                        center = Offset(px(34f), py(45.5f))
                    )

                    drawPath(path = miniRightCookie, color = miniRightColor)
                    drawCircle(
                        color = miniRightDotColor,
                        radius = 3.0f * s,
                        center = Offset(px(127f), py(109.5f))
                    )

                    drawOval(
                        color = shadowColor,
                        topLeft = Offset(px(60f), py(120f)),
                        size = Size(40f * s, 10f * s)
                    )

                    drawPath(path = heroCookie, color = heroColor)
                    drawCircle(
                        color = portraitBgColor,
                        radius = portraitRadius,
                        center = portraitCenter
                    )

                    clipPath(portraitClip) {
                        drawCircle(
                            color = heroColor,
                            radius = 8.5f * s,
                            center = Offset(px(80f), py(70f))
                        )
                        drawPath(path = shouldersPath, color = heroColor)
                    }
                }
            }
    )
}

@Composable
private fun CollectionsMapPreviewTile(
    modifier: Modifier = Modifier
) {
    val mapBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val mapPark = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
    val mapWater = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
    val shadowColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val pinColor = MaterialTheme.colorScheme.primary
    val pinInner = MaterialTheme.colorScheme.onPrimary

    Spacer(
        modifier = modifier
            .background(mapBg)
            .drawWithCache {
                val s = minOf(size.width, size.height) / 160f
                val ox = (size.width - 160f * s) / 2f
                val oy = (size.height - 160f * s) / 2f
                fun px(x: Float) = ox + x * s
                fun py(y: Float) = oy + y * s

                val parkPath = Path().apply {
                    moveTo(px(-8f), py(-8f))
                    lineTo(px(76f), py(-8f))
                    quadraticTo(px(68f), py(38f), px(30f), py(52f))
                    quadraticTo(px(8f), py(60f), px(-8f), py(54f))
                    close()
                }
                val riverPath = Path().apply {
                    moveTo(px(-10f), py(124f))
                    quadraticTo(px(42f), py(96f), px(86f), py(112f))
                    quadraticTo(px(126f), py(126f), px(170f), py(86f))
                    lineTo(px(170f), py(112f))
                    quadraticTo(px(124f), py(148f), px(82f), py(132f))
                    quadraticTo(px(40f), py(116f), px(-10f), py(144f))
                    close()
                }
                val pinPath = Path().apply {
                    moveTo(px(80f), py(117f))
                    cubicTo(px(80f), py(117f), px(48f), py(85.5f), px(48f), py(61f))
                    arcTo(
                        rect = Rect(px(48f), py(29f), px(112f), py(93f)),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = false
                    )
                    cubicTo(px(112f), py(85.5f), px(80f), py(117f), px(80f), py(117f))
                    close()
                }
                val mountainPath = Path().apply {
                    moveTo(px(66.5f), py(69f))
                    lineTo(px(75f), py(57.5f))
                    lineTo(px(81.5f), py(65f))
                    lineTo(px(86f), py(60.5f))
                    lineTo(px(93.5f), py(69f))
                    close()
                }

                onDrawBehind {
                    drawPath(path = parkPath, color = mapPark)
                    drawPath(path = riverPath, color = mapWater)
                    drawOval(
                        color = shadowColor,
                        topLeft = Offset(px(62f), py(113.5f)),
                        size = Size(36f * s, 11f * s)
                    )
                    drawPath(path = pinPath, color = pinColor)
                    drawRoundRect(
                        color = pinInner,
                        topLeft = Offset(px(62f), py(44f)),
                        size = Size(36f * s, 30f * s),
                        cornerRadius = CornerRadius(7f * s, 7f * s)
                    )
                    drawCircle(
                        color = pinColor,
                        radius = 3.2f * s,
                        center = Offset(px(88.5f), py(53f))
                    )
                    drawPath(path = mountainPath, color = pinColor)
                }
            }
    )
}

@Composable
private fun CollectionsMapMiniStripTile(
    modifier: Modifier = Modifier
) {
    val mapBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val mapPark = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
    val mapWater = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    val contourColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val shadowColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val pinColor = MaterialTheme.colorScheme.primary
    val pinInner = MaterialTheme.colorScheme.surface

    Spacer(
        modifier = modifier
            .background(mapBg)
            .drawWithCache {
                val sx = size.width / 80f
                val sy = size.height / 160f
                val u = minOf(sx, sy)
                fun px(x: Float) = x * sx
                fun py(y: Float) = y * sy

                val parkPath = Path().apply {
                    moveTo(px(-4f), py(-4f))
                    lineTo(px(54f), py(-4f))
                    quadraticTo(px(48f), py(34f), px(20f), py(48f))
                    quadraticTo(px(4f), py(55f), px(-4f), py(50f))
                    close()
                }
                val riverPath = Path().apply {
                    moveTo(px(-6f), py(120f))
                    quadraticTo(px(28f), py(96f), px(58f), py(112f))
                    lineTo(px(86f), py(92f))
                    lineTo(px(86f), py(116f))
                    quadraticTo(px(56f), py(138f), px(26f), py(122f))
                    lineTo(px(-6f), py(142f))
                    close()
                }
                val contourTop = Path().apply {
                    moveTo(px(6f), py(22f))
                    quadraticTo(px(40f), py(42f), px(74f), py(24f))
                }
                val contourMid = Path().apply {
                    moveTo(px(4f), py(66f))
                    quadraticTo(px(44f), py(54f), px(78f), py(72f))
                }
                val pinCx = px(40f)
                val pinCy = py(62f)
                val pinR = 16f * u
                val pinTipY = py(96f)
                val pinPath = Path().apply {
                    moveTo(pinCx, pinTipY)
                    cubicTo(pinCx, pinTipY, pinCx - pinR, py(77f), pinCx - pinR, pinCy)
                    arcTo(
                        rect = Rect(pinCx - pinR, pinCy - pinR, pinCx + pinR, pinCy + pinR),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = false
                    )
                    cubicTo(pinCx + pinR, py(77f), pinCx, pinTipY, pinCx, pinTipY)
                    close()
                }

                onDrawBehind {
                    drawPath(path = parkPath, color = mapPark)
                    drawPath(path = riverPath, color = mapWater)
                    drawPath(path = contourTop, color = contourColor, style = Stroke(width = 1f * u))
                    drawPath(path = contourMid, color = contourColor, style = Stroke(width = 1f * u))
                    drawOval(
                        color = shadowColor,
                        topLeft = Offset(pinCx - 11f * u, py(95f)),
                        size = Size(22f * u, 7f * u)
                    )
                    drawPath(path = pinPath, color = pinColor)
                    drawCircle(
                        color = pinInner,
                        radius = 6.2f * u,
                        center = Offset(pinCx, pinCy)
                    )
                }
            }
    )
}

@Composable
private fun Modifier.collectionsSmoothPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "collectionsPressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
