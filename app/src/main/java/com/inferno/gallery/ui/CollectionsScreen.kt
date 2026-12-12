@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalSharedTransitionApi::class,
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3Api::class
)

package com.inferno.gallery.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.request.crossfade
import com.inferno.gallery.R
import com.inferno.gallery.data.BucketNames
import com.inferno.gallery.data.db.BucketInfo
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.ui.components.PhotonAsyncImage
import com.inferno.gallery.ui.people.PeopleViewModel
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLargeIncreased
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.utils.ResponsiveLayoutHelper
import com.inferno.gallery.ui.utils.rememberScreenWidthDp
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun CollectionsScreen(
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
    onCreateCollage: (List<String>) -> Unit = {},
    onCreateStitch: (List<String>) -> Unit = {},
    onOpenEditor: (String) -> Unit = {}
) {
    val context = LocalContext.current

    // ── 1. People & Pets ──
    val peopleViewModel: PeopleViewModel = run {
        var cur: Any? = LocalContext.current
        while (cur is android.content.ContextWrapper) {
            if (cur is ViewModelStoreOwner) break
            cur = cur.baseContext
        }
        viewModel(
            viewModelStoreOwner = cur as ViewModelStoreOwner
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
    val pullToRefreshState = rememberPullToRefreshState()
    val haptic = LocalHapticFeedback.current

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            viewModel.refreshMedia()
        },
        modifier = modifier.fillMaxSize(),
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
                .widthIn(max = ResponsiveLayoutHelper.TabletContentMaxWidth)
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
                                            PhotonAsyncImage(
                                                data = docBucket.coverUri,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                                size = 280,
                                                crossfade = true,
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
                                            PhotonAsyncImage(
                                                data = mediaType.coverUri,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                                size = 512,
                                                crossfade = true,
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
                                val activity = context as? FragmentActivity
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
    val isExpanded = rememberScreenWidthDp() >= 840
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
