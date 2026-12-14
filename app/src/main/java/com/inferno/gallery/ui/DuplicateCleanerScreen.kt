@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)

package com.inferno.gallery.ui

import android.app.Activity
import android.provider.MediaStore
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.inferno.gallery.R
import com.inferno.gallery.data.media.MediaOpResult
import com.inferno.gallery.ui.components.ExpressiveFilledIconButton
import com.inferno.gallery.ui.components.PhotonEmptyState
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.WavyProgressTokens
import com.inferno.gallery.ui.utils.formatEpochMillis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class CleanerCategory(
    @param:androidx.annotation.StringRes val titleRes: Int
) {
    SIMILAR(R.string.cleaner_section_similar),
    EXACT(R.string.cleaner_section_exact),
    BLURRY(R.string.cleaner_section_blurry)
}

private data class InspectPhotoTarget(
    val item: GalleryItem,
    val pixelCount: Long = 0L,
    val sharpness: Float = 0f,
    val badge: String? = null
)

@Composable
fun DuplicateCleanerScreen(
    viewModel: GalleryViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val exactDuplicates by viewModel.duplicates.collectAsState()
    val similarGroups by viewModel.similarPhotoGroups.collectAsState()
    val blurryPhotos by viewModel.blurryPhotos.collectAsState()
    val totalReclaimableAvailable by viewModel.totalCleanupReclaimableBytes.collectAsState()
    val scanState by viewModel.duplicateScanState.collectAsState()

    var activeCategory by remember { mutableStateOf<CleanerCategory?>(null) }
    val selectedItemIds = remember { mutableStateListOf<String>() }
    var comparingGroup by remember { mutableStateOf<Pair<SimilarPhotoGroup, String?>?>(null) }
    var inspectingPhoto by remember { mutableStateOf<InspectPhotoTarget?>(null) }
    var showTrashConfirmDialog by remember { mutableStateOf(false) }

    // Start background exact + perceptual + sharpness scan on entry
    LaunchedEffect(Unit) {
        viewModel.scanForDuplicates()
    }

    val allKnownItemsById = remember(exactDuplicates, similarGroups, blurryPhotos) {
        val map = LinkedHashMap<String, GalleryItem>()
        exactDuplicates.forEach { g -> g.items.forEach { map[it.id] = it } }
        similarGroups.forEach { g -> g.items.forEach { map[it.item.id] = it.item } }
        blurryPhotos.forEach { map[it.item.id] = it.item }
        map
    }

    val similarPreviewItems = remember(similarGroups) {
        similarGroups.asSequence().flatMap { g -> g.items.asSequence().map { it.item } }.take(4).toList()
    }
    val similarTotalCount = remember(similarGroups) {
        similarGroups.sumOf { it.items.size }
    }
    val similarReclaimableBytes = remember(similarGroups) {
        similarGroups.sumOf { g -> g.items.filterNot { it.isBestShot }.sumOf { it.item.size } }
    }

    val exactPreviewItems = remember(exactDuplicates) {
        exactDuplicates.asSequence().flatMap { it.items.asSequence() }.take(4).toList()
    }
    val exactTotalCount = remember(exactDuplicates) {
        exactDuplicates.sumOf { it.items.size }
    }
    val exactReclaimableBytes = remember(exactDuplicates) {
        exactDuplicates.sumOf { g -> g.items.drop(1).sumOf { it.size } }
    }

    val blurryPreviewItems = remember(blurryPhotos) {
        blurryPhotos.take(4).map { it.item }
    }
    val blurryReclaimableBytes = remember(blurryPhotos) {
        blurryPhotos.sumOf { it.item.size }
    }

    // Automatically return to overview hub if the opened category is now completely clean
    LaunchedEffect(activeCategory, similarGroups.size, exactDuplicates.size, blurryPhotos.size) {
        val stillHasItems = when (activeCategory) {
            CleanerCategory.SIMILAR -> similarGroups.isNotEmpty()
            CleanerCategory.EXACT -> exactDuplicates.isNotEmpty()
            CleanerCategory.BLURRY -> blurryPhotos.isNotEmpty()
            null -> true
        }
        if (!stillHasItems) {
            activeCategory = null
            selectedItemIds.clear()
        }
    }

    BackHandler(enabled = activeCategory != null) {
        activeCategory = null
        selectedItemIds.clear()
    }

    // Smart Select: keeps original in exact duplicates + keeps Best Shot in every similar/burst group
    fun smartSelectRedundant(category: CleanerCategory) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        selectedItemIds.clear()
        val picked = LinkedHashSet<String>()
        when (category) {
            CleanerCategory.EXACT -> {
                exactDuplicates.forEach { group ->
                    group.items.drop(1).forEach { picked.add(it.id) }
                }
            }
            CleanerCategory.SIMILAR -> {
                similarGroups.forEach { group ->
                    group.items.filterNot { it.isBestShot }.forEach { picked.add(it.item.id) }
                }
            }
            CleanerCategory.BLURRY -> {
                blurryPhotos.forEach { picked.add(it.item.id) }
            }
        }
        selectedItemIds.addAll(picked)
    }

    fun openCategory(category: CleanerCategory, preselectRedundant: Boolean) {
        selectedItemIds.clear()
        activeCategory = category
        if (preselectRedundant) {
            smartSelectRedundant(category)
        }
    }

    fun toggleSelection(id: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (id in selectedItemIds) selectedItemIds.remove(id) else selectedItemIds.add(id)
    }

    val selectedItemsList = remember(selectedItemIds.size, allKnownItemsById) {
        selectedItemIds.mapNotNull { allKnownItemsById[it] }
    }
    val selectedReclaimableBytes = remember(selectedItemsList) {
        selectedItemsList.sumOf { it.size }
    }

    var pendingCleanerTrashUris by remember { mutableStateOf<List<String>>(emptyList()) }
    val coroutineScope = rememberCoroutineScope()

    val trashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val toTrash = pendingCleanerTrashUris
            if (toTrash.isNotEmpty()) {
                viewModel.trashSelectedMedia(toTrash)
            }
            selectedItemIds.clear()
            comparingGroup = null
            inspectingPhoto = null
            viewModel.scanForDuplicates()
        }
        pendingCleanerTrashUris = emptyList()
    }

    fun executeTrashSelected() {
        val urisToDelete = selectedItemsList.map { it.uri }
        pendingCleanerTrashUris = urisToDelete.map { it.toString() }
        if (urisToDelete.isNotEmpty()) {
            coroutineScope.launch(Dispatchers.IO) {
                when (val result = viewModel.mediaOps.trash(urisToDelete, trashed = true)) {
                    is MediaOpResult.Completed -> {
                        val toTrash = pendingCleanerTrashUris
                        if (toTrash.isNotEmpty()) {
                            viewModel.trashSelectedMedia(toTrash)
                        }
                        withContext(Dispatchers.Main) {
                            selectedItemIds.clear()
                            comparingGroup = null
                            inspectingPhoto = null
                            viewModel.scanForDuplicates()
                        }
                        pendingCleanerTrashUris = emptyList()
                    }

                    is MediaOpResult.NeedsConsent -> {
                        val request = IntentSenderRequest.Builder(result.intentSender).build()
                        withContext(Dispatchers.Main) {
                            trashLauncher.launch(request)
                        }
                    }

                    else -> {
                        pendingCleanerTrashUris = emptyList()
                    }
                }
            }
        }
    }

    val hasAnyFindings = exactDuplicates.isNotEmpty() || similarGroups.isNotEmpty() || blurryPhotos.isNotEmpty()
    val displayedReclaimableBytes = when (activeCategory) {
        CleanerCategory.SIMILAR -> similarReclaimableBytes
        CleanerCategory.EXACT -> exactReclaimableBytes
        CleanerCategory.BLURRY -> blurryReclaimableBytes
        null -> totalReclaimableAvailable
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = activeCategory?.let { stringResource(it.titleRes) }
                                ?: stringResource(R.string.utility_clean_up),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hasAnyFindings && displayedReclaimableBytes > 0L) {
                            Text(
                                text = stringResource(
                                    R.string.cleaner_reclaimable,
                                    Formatter.formatShortFileSize(context, displayedReclaimableBytes)
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                navigationIcon = {
                    ExpressiveFilledIconButton(
                        onClick = {
                            if (activeCategory != null) {
                                activeCategory = null
                                selectedItemIds.clear()
                            } else {
                                onNavigateBack()
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_arrow_back),
                            contentDescription = stringResource(R.string.cd_back),
                            modifier = Modifier.size(IconSizeTokens.L)
                        )
                    }
                },
                actions = {
                    val category = activeCategory
                    if (category != null) {
                        val hasSelection = selectedItemIds.isNotEmpty()
                        TextButton(
                            onClick = {
                                if (hasSelection) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedItemIds.clear()
                                } else {
                                    smartSelectRedundant(category)
                                }
                            },
                            shape = ShapeFull,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = when {
                                    hasSelection -> stringResource(R.string.action_clear)
                                    category == CleanerCategory.BLURRY -> stringResource(R.string.cleaner_select_all)
                                    else -> stringResource(R.string.cleaner_auto_pick)
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1
                            )
                        }
                        if (scanState is DuplicateScanState.Scanning) {
                            CircularWavyProgressIndicator(
                                wavelength = WavyProgressTokens.CircularWavelength,
                                waveSpeed = WavyProgressTokens.CalmWaveSpeed,
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .size(20.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else if (scanState is DuplicateScanState.Scanning) {
                        CircularWavyProgressIndicator(
                            wavelength = WavyProgressTokens.CircularWavelength,
                            waveSpeed = WavyProgressTokens.CalmWaveSpeed,
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .size(22.dp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        ExpressiveFilledIconButton(
                            onClick = { viewModel.scanForDuplicates() },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_refresh),
                                contentDescription = stringResource(R.string.cd_rescan),
                                modifier = Modifier.size(IconSizeTokens.L)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            AnimatedVisibility(
                visible = activeCategory != null && selectedItemIds.isNotEmpty(),
                enter = slideInVertically(tween(200)) { it } + fadeIn(tween(160)),
                exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(140))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = ShapeFull,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedItemIds.clear()
                                    }
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                        contentDescription = stringResource(R.string.cd_clear_selection),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.selected_count, selectedItemIds.size),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.cleaner_free_size,
                                            Formatter.formatShortFileSize(context, selectedReclaimableBytes)
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Button(
                                onClick = { showTrashConfirmDialog = true },
                                shape = ShapeFull,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    ImageVector.vectorResource(R.drawable.ic_ms_delete),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.dialog_move_to_trash_confirm),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                                )
                            }
                        }
                    }
                }
            }
        },
        modifier = modifier.fillMaxSize()
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = paddingValues.calculateTopPadding())
        ) {
            // Subtle inline progress strip when rescanning over existing findings
            if (scanState is DuplicateScanState.Scanning && hasAnyFindings) {
                val state = scanState as DuplicateScanState.Scanning
                val progress = if (state.total > 0) (state.processed.toFloat() / state.total).coerceIn(0f, 1f) else 0f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = state.stage.ifBlank { stringResource(R.string.cleaner_stage_analyzing_lib) },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.total > 0) {
                            Text(
                                text = "${state.processed}/${state.total}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    if (state.total > 0) {
                        LinearWavyProgressIndicator(
                            progress = { progress },
                            wavelength = WavyProgressTokens.LinearWavelength,
                            waveSpeed = WavyProgressTokens.CalmWaveSpeed,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    } else {
                        LinearWavyProgressIndicator(
                            wavelength = WavyProgressTokens.LinearWavelength,
                            waveSpeed = WavyProgressTokens.CalmWaveSpeed,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    }
                }
            }

            // Main Content or Scanning / Empty State
            if (!hasAnyFindings) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = paddingValues.calculateBottomPadding()),
                    contentAlignment = Alignment.Center
                ) {
                    if (scanState is DuplicateScanState.Scanning) {
                        val state = scanState as DuplicateScanState.Scanning
                        val progress = if (state.total > 0) (state.processed.toFloat() / state.total).coerceIn(0f, 1f) else 0f
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(horizontal = 32.dp)
                        ) {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(76.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    CircularWavyProgressIndicator(
                                        wavelength = WavyProgressTokens.CircularWavelength,
                                        waveSpeed = WavyProgressTokens.CalmWaveSpeed,
                                        modifier = Modifier.size(68.dp),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_cleaning_services),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            Text(
                                text = stringResource(R.string.cleaner_stage_scanning_lib),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Text(
                                text = if (state.total > 0) {
                                    stringResource(
                                        R.string.cleaner_stage_progress,
                                        state.stage.ifBlank { stringResource(R.string.cleaner_stage_analyzing) },
                                        state.processed,
                                        state.total
                                    )
                                } else {
                                    stringResource(R.string.cleaner_scanning_offline_sub)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )

                            if (state.total > 0) {
                                LinearWavyProgressIndicator(
                                    progress = { progress },
                                    wavelength = WavyProgressTokens.LinearWavelength,
                                    waveSpeed = WavyProgressTokens.CalmWaveSpeed,
                                    modifier = Modifier
                                        .fillMaxWidth(0.72f)
                                        .height(8.dp)
                                )
                            } else {
                                LinearWavyProgressIndicator(
                                    wavelength = WavyProgressTokens.LinearWavelength,
                                    waveSpeed = WavyProgressTokens.CalmWaveSpeed,
                                    modifier = Modifier
                                        .fillMaxWidth(0.72f)
                                        .height(8.dp)
                                )
                            }
                        }
                    } else {
                        PhotonEmptyState(
                            icon = ImageVector.vectorResource(R.drawable.ic_ms_check_circle),
                            title = stringResource(R.string.cleaner_empty_clean_title),
                            subtitle = stringResource(R.string.cleaner_empty_clean_sub)
                        )
                    }
                }
            } else {
                AnimatedContent(
                    targetState = activeCategory,
                    transitionSpec = {
                        if (targetState != null) {
                            (slideInHorizontally(tween(220)) { it / 5 } + fadeIn(tween(180)))
                                .togetherWith(slideOutHorizontally(tween(200)) { -it / 6 } + fadeOut(tween(140)))
                        } else {
                            (slideInHorizontally(tween(220)) { -it / 5 } + fadeIn(tween(180)))
                                .togetherWith(slideOutHorizontally(tween(200)) { it / 6 } + fadeOut(tween(140)))
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "cleanerCategoryContent"
                ) { currentCategory ->
                    if (currentCategory == null) {
                        // Category Suggestion Cards Hub (inspired by clean card-per-category layout)
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = paddingValues.calculateBottomPadding() + 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .widthIn(max = com.inferno.gallery.ui.utils.ResponsiveLayoutHelper.TabletContentMaxWidth)
                                .fillMaxSize()
                        ) {
                            if (similarGroups.isNotEmpty()) {
                                item(key = "card_similar") {
                                    CleanupCategoryCard(
                                        title = stringResource(R.string.cleaner_section_similar),
                                        totalCount = similarTotalCount,
                                        previewItems = similarPreviewItems,
                                        reclaimableBytes = similarReclaimableBytes,
                                        onOpen = { openCategory(CleanerCategory.SIMILAR, preselectRedundant = false) },
                                        onCleanUpNow = { openCategory(CleanerCategory.SIMILAR, preselectRedundant = true) }
                                    )
                                }
                            }
                            if (exactDuplicates.isNotEmpty()) {
                                item(key = "card_exact") {
                                    CleanupCategoryCard(
                                        title = stringResource(R.string.cleaner_section_exact),
                                        totalCount = exactTotalCount,
                                        previewItems = exactPreviewItems,
                                        reclaimableBytes = exactReclaimableBytes,
                                        onOpen = { openCategory(CleanerCategory.EXACT, preselectRedundant = false) },
                                        onCleanUpNow = { openCategory(CleanerCategory.EXACT, preselectRedundant = true) }
                                    )
                                }
                            }
                            if (blurryPhotos.isNotEmpty()) {
                                item(key = "card_blurry") {
                                    CleanupCategoryCard(
                                        title = stringResource(R.string.cleaner_section_blurry),
                                        totalCount = blurryPhotos.size,
                                        previewItems = blurryPreviewItems,
                                        reclaimableBytes = blurryReclaimableBytes,
                                        onOpen = { openCategory(CleanerCategory.BLURRY, preselectRedundant = false) },
                                        onCleanUpNow = { openCategory(CleanerCategory.BLURRY, preselectRedundant = true) }
                                    )
                                }
                            }
                        }
                        }
                    } else {
                        // Category Detail Review List
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = paddingValues.calculateBottomPadding() + if (selectedItemIds.isNotEmpty()) 96.dp else 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier
                                .widthIn(max = com.inferno.gallery.ui.utils.ResponsiveLayoutHelper.TabletContentMaxWidth)
                                .fillMaxSize()
                        ) {
                            when (currentCategory) {
                                CleanerCategory.SIMILAR -> {
                                    items(similarGroups, key = { it.id }) { group ->
                                        SimilarGroupSection(
                                            group = group,
                                            selectedItemIds = selectedItemIds,
                                            onToggleSelection = { toggleSelection(it.id) },
                                            onCompareClick = { focusId -> comparingGroup = group to focusId }
                                        )
                                    }
                                }
                                CleanerCategory.EXACT -> {
                                    items(exactDuplicates, key = { it.fileHash }) { group ->
                                        val badgeOriginalCopy = stringResource(R.string.cleaner_badge_original_copy)
                                        val badgeExactCopy = stringResource(R.string.cleaner_badge_exact_copy)
                                        ExactDuplicateSection(
                                            group = group,
                                            selectedItemIds = selectedItemIds,
                                            onToggleSelection = { toggleSelection(it.id) },
                                            onInspect = { item, isKeep ->
                                                inspectingPhoto = InspectPhotoTarget(
                                                    item = item,
                                                    badge = if (isKeep) badgeOriginalCopy else badgeExactCopy
                                                )
                                            }
                                        )
                                    }
                                }
                                CleanerCategory.BLURRY -> {
                                    val blurryRows = blurryPhotos.chunked(3)
                                    items(
                                        items = blurryRows,
                                        key = { row -> "blurry_row_${row.first().item.id}" }
                                    ) { rowItems ->
                                        val badgeLowSharpness = stringResource(R.string.cleaner_badge_low_sharpness)
                                        BlurryPhotoRow(
                                            rowItems = rowItems,
                                            selectedItemIds = selectedItemIds,
                                            onToggleSelection = { toggleSelection(it.id) },
                                            onInspect = { entry ->
                                                inspectingPhoto = InspectPhotoTarget(
                                                    item = entry.item,
                                                    pixelCount = entry.pixelCount,
                                                    sharpness = entry.sharpness,
                                                    badge = badgeLowSharpness
                                                )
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
        }
    }

    // Side-by-Side Comparison Sheet for Similar / Burst groups
    comparingGroup?.let { (group, initialCandidateId) ->
        val badgeBestShot = stringResource(R.string.stack_best_shot_cover)
        SimilarComparisonSheet(
            group = group,
            initialCandidateId = initialCandidateId,
            selectedItemIds = selectedItemIds,
            onToggleSelection = { toggleSelection(it.id) },
            onInspectFull = { entry ->
                inspectingPhoto = InspectPhotoTarget(
                    item = entry.item,
                    pixelCount = entry.pixelCount,
                    sharpness = entry.sharpness,
                    badge = if (entry.isBestShot) badgeBestShot else null
                )
            },
            onDismiss = { comparingGroup = null }
        )
    }

    // Quick Pinch-to-Zoom Inspect Sheet (long-press any photo to judge sharpness/details)
    inspectingPhoto?.let { target ->
        CleanupInspectSheet(
            target = target,
            isSelectedForTrash = target.item.id in selectedItemIds,
            onToggleTrash = { toggleSelection(target.item.id) },
            onDismiss = { inspectingPhoto = null }
        )
    }

    // Confirmation dialog before trashing selected cleanup items
    if (showTrashConfirmDialog && selectedItemIds.isNotEmpty()) {
        val count = selectedItemIds.size
        val sizeStr = Formatter.formatShortFileSize(context, selectedReclaimableBytes)
        AlertDialog(
            onDismissRequest = { showTrashConfirmDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = if (count == 1) {
                        stringResource(R.string.cleaner_confirm_trash_one)
                    } else {
                        stringResource(R.string.cleaner_confirm_trash_many, count)
                    },
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            },
            text = {
                Text(
                    text = if (count == 1) {
                        stringResource(R.string.cleaner_confirm_trash_sub_one, sizeStr)
                    } else {
                        stringResource(R.string.cleaner_confirm_trash_sub, sizeStr)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showTrashConfirmDialog = false
                        executeTrashSelected()
                    },
                    shape = ShapeFull,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(
                        text = stringResource(R.string.dialog_move_to_trash_confirm),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showTrashConfirmDialog = false },
                    shape = ShapeFull
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                    )
                }
            }
        )
    }
}

@Composable
private fun CleanupCategoryCard(
    title: String,
    totalCount: Int,
    previewItems: List<GalleryItem>,
    reclaimableBytes: Long,
    onOpen: () -> Unit,
    onCleanUpNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shown = previewItems.take(4)
    val overflow = (totalCount - shown.size).coerceAtLeast(0)

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = totalCount.toString(),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                shown.forEachIndexed { index, item ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(item.resolvedUri)
                                .size(280)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .build(),
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (index == 3 && overflow > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.52f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+$overflow",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
                repeat((4 - shown.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(
                onClick = onCleanUpNow,
                shape = ShapeFull,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (reclaimableBytes > 0L) {
                        stringResource(
                            R.string.cleaner_clean_up_now_size,
                            Formatter.formatShortFileSize(context, reclaimableBytes)
                        )
                    } else {
                        stringResource(R.string.cleaner_clean_up_now)
                    },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SimilarGroupSection(
    group: SimilarPhotoGroup,
    selectedItemIds: List<String>,
    onToggleSelection: (GalleryItem) -> Unit,
    onCompareClick: (focusId: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reclaimableBytes = remember(group) {
        group.items.filterNot { it.isBestShot }.sumOf { it.item.size }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (group.isBurst) {
                            stringResource(R.string.cleaner_burst_count, group.items.size)
                        } else {
                            stringResource(R.string.cleaner_similar_count, group.items.size)
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "· ${Formatter.formatShortFileSize(context, reclaimableBytes)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(
                    onClick = { onCompareClick(null) },
                    shape = ShapeFull,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_compare),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.cleaner_action_compare),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2-photo pairs split cleanly 50/50 edge-to-edge; 3+ groups scroll smoothly
            if (group.items.size == 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    group.items.forEach { entry ->
                        SimilarGroupTileItem(
                            entry = entry,
                            isSelected = entry.item.id in selectedItemIds,
                            onToggleSelection = onToggleSelection,
                            onCompareClick = onCompareClick,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(group.items, key = { it.item.id }) { entry ->
                        SimilarGroupTileItem(
                            entry = entry,
                            isSelected = entry.item.id in selectedItemIds,
                            onToggleSelection = onToggleSelection,
                            onCompareClick = onCompareClick,
                            modifier = Modifier.width(148.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SimilarGroupTileItem(
    entry: SimilarPhotoItem,
    isSelected: Boolean,
    onToggleSelection: (GalleryItem) -> Unit,
    onCompareClick: (focusId: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val item = entry.item
    val sharpLabel = formatSharpnessWord(entry.sharpness)
    val mpLabel = formatMegapixels(entry.pixelCount)
    val line1 = listOf(
        Formatter.formatShortFileSize(context, item.size),
        sharpLabel
    ).filter { it.isNotBlank() }.joinToString(" · ")
    val line2 = listOf(mpLabel, item.bucketName.ifBlank { null })
        .filterNotNull()
        .filter { it.isNotBlank() }
        .joinToString(" · ")

    CleanupPhotoColumnTile(
        uri = item.resolvedUri,
        contentDescription = item.name,
        isSelectedForTrash = isSelected,
        topBadge = if (entry.isBestShot && !isSelected) stringResource(R.string.cleaner_badge_best) else null,
        primaryLine = line1,
        secondaryLine = line2,
        onClick = { onToggleSelection(item) },
        onLongClick = { onCompareClick(if (entry.isBestShot) null else item.id) },
        modifier = modifier
    )
}

@Composable
private fun ExactDuplicateSection(
    group: DuplicateGroup,
    selectedItemIds: List<String>,
    onToggleSelection: (GalleryItem) -> Unit,
    onInspect: (GalleryItem, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reclaimableBytes = remember(group) {
        group.items.drop(1).sumOf { it.size }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cleaner_exact_copies_count, group.items.size),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(
                        R.string.cleaner_free_size,
                        Formatter.formatShortFileSize(context, reclaimableBytes)
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (group.items.size == 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    group.items.forEachIndexed { index, item ->
                        ExactDuplicateTileItem(
                            item = item,
                            isOriginal = index == 0,
                            isSelected = item.id in selectedItemIds,
                            onToggleSelection = onToggleSelection,
                            onInspect = onInspect,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(group.items, key = { it.id }) { item ->
                        ExactDuplicateTileItem(
                            item = item,
                            isOriginal = item == group.items.first(),
                            isSelected = item.id in selectedItemIds,
                            onToggleSelection = onToggleSelection,
                            onInspect = onInspect,
                            modifier = Modifier.width(148.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExactDuplicateTileItem(
    item: GalleryItem,
    isOriginal: Boolean,
    isSelected: Boolean,
    onToggleSelection: (GalleryItem) -> Unit,
    onInspect: (GalleryItem, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val folderLabel = item.bucketName.ifBlank { stringResource(R.string.cleaner_folder_device) }
    val dateLabel = formatShortDate(item.dateAdded)
    val metaLine = listOf(
        Formatter.formatShortFileSize(context, item.size),
        dateLabel
    ).filter { it.isNotBlank() }.joinToString(" · ")

    CleanupPhotoColumnTile(
        uri = item.resolvedUri,
        contentDescription = item.name,
        isSelectedForTrash = isSelected,
        topBadge = if (isOriginal && !isSelected) stringResource(R.string.cleaner_badge_keep) else null,
        primaryLine = folderLabel,
        secondaryLine = metaLine,
        onClick = { onToggleSelection(item) },
        onLongClick = { onInspect(item, isOriginal) },
        modifier = modifier
    )
}

@Composable
private fun BlurryPhotoRow(
    rowItems: List<BlurryPhotoItem>,
    selectedItemIds: List<String>,
    onToggleSelection: (GalleryItem) -> Unit,
    onInspect: (BlurryPhotoItem) -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rowItems.forEach { entry ->
            val item = entry.item
            val isSelected = item.id in selectedItemIds
            CleanupPhotoColumnTile(
                uri = item.resolvedUri,
                contentDescription = item.name,
                isSelectedForTrash = isSelected,
                topBadge = null,
                primaryLine = Formatter.formatShortFileSize(context, item.size),
                secondaryLine = item.bucketName.ifBlank { formatShortDate(item.dateAdded) },
                aspectRatio = 0.92f,
                onClick = { onToggleSelection(item) },
                onLongClick = { onInspect(entry) },
                modifier = Modifier.weight(1f)
            )
        }
        repeat(3 - rowItems.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

/**
 * Quiet photography-first tile: photo stays clean and readable with a subtle dim + corner check
 * when marked for Bin and a frosted Best/Keep corner tag; metadata sits neatly below.
 */
@Composable
private fun CleanupPhotoColumnTile(
    uri: android.net.Uri,
    contentDescription: String,
    isSelectedForTrash: Boolean,
    topBadge: String?,
    primaryLine: String,
    secondaryLine: String,
    aspectRatio: Float = 0.88f,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val imageScale by animateFloatAsState(
        targetValue = if (isSelectedForTrash) 0.975f else 1f,
        animationSpec = tween(durationMillis = 160),
        label = "cleanupTileScale"
    )

    Column(
        modifier = modifier
            .clip(ShapeMedium)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .graphicsLayer {
                    scaleX = imageScale
                    scaleY = imageScale
                }
                .clip(ShapeMedium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(uri)
                    .size(360)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Calm neutral dim when marked for Bin (keeps photograph legible without red alarm wash)
            if (isSelectedForTrash) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.34f))
                )
            }

            // Quiet frosted Best / Keep corner tag
            if (topBadge != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xBC0E0E12),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = topBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Clean selection circle (top-end)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelectedForTrash) MaterialTheme.colorScheme.error
                        else Color.Black.copy(alpha = 0.30f)
                    )
                    .border(
                        width = if (isSelectedForTrash) 0.dp else 1.5.dp,
                        color = if (isSelectedForTrash) Color.Transparent else Color.White.copy(alpha = 0.80f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelectedForTrash) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                        contentDescription = stringResource(R.string.cleaner_cd_marked_trash),
                        tint = MaterialTheme.colorScheme.onError,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = primaryLine,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = if (isSelectedForTrash) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (secondaryLine.isNotBlank()) {
                Text(
                    text = secondaryLine,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = if (isSelectedForTrash) 0.78f else 1f
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SimilarComparisonSheet(
    group: SimilarPhotoGroup,
    initialCandidateId: String?,
    selectedItemIds: List<String>,
    onToggleSelection: (GalleryItem) -> Unit,
    onInspectFull: (SimilarPhotoItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val bestShot = remember(group) { group.items.firstOrNull { it.isBestShot } ?: group.items.first() }
    val others = remember(group) { group.items.filter { it.item.id != bestShot.item.id } }
    var activeCandidate by remember(group, initialCandidateId) {
        mutableStateOf(
            others.firstOrNull { it.item.id == initialCandidateId }
                ?: others.firstOrNull()
                ?: bestShot
        )
    }
    val candidateNumber = remember(others, activeCandidate) {
        (others.indexOfFirst { it.item.id == activeCandidate.item.id }.takeIf { it >= 0 } ?: 0) + 2
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.cleaner_compare_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.cleaner_compare_sub, group.items.size),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    shape = ShapeFull
                ) {
                    Text(
                        text = stringResource(R.string.action_done),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                    )
                }
            }

            // Flat two-column comparison directly on the sheet surface (zero nested-card clutter)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ComparePhotoPanel(
                    entry = bestShot,
                    peer = activeCandidate,
                    label = stringResource(R.string.cleaner_badge_best),
                    isSelectedForTrash = bestShot.item.id in selectedItemIds,
                    onToggleTrash = { onToggleSelection(bestShot.item) },
                    onZoomInspect = { onInspectFull(bestShot) },
                    modifier = Modifier.weight(1f)
                )
                ComparePhotoPanel(
                    entry = activeCandidate,
                    peer = bestShot,
                    label = stringResource(R.string.cleaner_shot_index, candidateNumber),
                    isSelectedForTrash = activeCandidate.item.id in selectedItemIds,
                    onToggleTrash = { onToggleSelection(activeCandidate.item) },
                    onZoomInspect = { onInspectFull(activeCandidate) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Filmstrip when 3+ shots in the group
            if (others.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(others, key = { it.item.id }) { candidate ->
                        val isFocused = candidate.item.id == activeCandidate.item.id
                        val isMarked = candidate.item.id in selectedItemIds
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (isFocused) 2.dp else 1.dp,
                                    color = if (isFocused) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { activeCandidate = candidate }
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(candidate.item.resolvedUri)
                                    .size(160)
                                    .build(),
                                contentDescription = candidate.item.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isMarked) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.28f))
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.error),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onError,
                                        modifier = Modifier.size(10.dp)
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

@Composable
private fun ComparePhotoPanel(
    entry: SimilarPhotoItem,
    peer: SimilarPhotoItem,
    label: String,
    isSelectedForTrash: Boolean,
    onToggleTrash: () -> Unit,
    onZoomInspect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mpText = formatMegapixels(entry.pixelCount).ifBlank { "—" }
    val sharpnessWord = formatSharpnessWord(entry.sharpness).ifBlank { "—" }
    val isSharper = entry.sharpness > peer.sharpness + 1.5f
    val isHigherRes = entry.pixelCount > peer.pixelCount

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.80f)
                .clip(ShapeMedium)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .clickable(onClick = onZoomInspect)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(entry.item.resolvedUri)
                    .size(720)
                    .build(),
                contentDescription = entry.item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isSelectedForTrash) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                )
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xBC0E0E12),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CompareSpecRow(
                key = stringResource(R.string.cleaner_spec_size),
                value = Formatter.formatShortFileSize(context, entry.item.size),
                highlight = false
            )
            CompareSpecRow(
                key = stringResource(R.string.cleaner_spec_detail),
                value = "$mpText · $sharpnessWord",
                highlight = isSharper || isHigherRes
            )
            CompareSpecRow(
                key = stringResource(R.string.cleaner_spec_folder),
                value = entry.item.bucketName.ifBlank { stringResource(R.string.cleaner_folder_device) },
                highlight = false
            )
        }

        FilledTonalButton(
            onClick = onToggleTrash,
            shape = ShapeMedium,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = if (isSelectedForTrash) MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = if (isSelectedForTrash) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(
                    if (isSelectedForTrash) R.drawable.ic_ms_delete else R.drawable.ic_ms_check_circle
                ),
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(if (isSelectedForTrash) R.string.cleaner_action_trash else R.string.cleaner_badge_keep),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CompareSpecRow(
    key: String,
    value: String,
    highlight: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = key,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (highlight) FontWeight.Medium else FontWeight.Normal,
                fontFeatureSettings = "tnum"
            ),
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Pinch-to-zoom full photo inspection sheet (opened by long-pressing any cleanup tile or tapping
 * a photo inside Compare) so the user can check sharpness, details, and folder before binning.
 */
@Composable
private fun CleanupInspectSheet(
    target: InspectPhotoTarget,
    isSelectedForTrash: Boolean,
    onToggleTrash: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var zoomScale by remember(target.item.id) { mutableFloatStateOf(1f) }
    var panX by remember(target.item.id) { mutableFloatStateOf(0f) }
    var panY by remember(target.item.id) { mutableFloatStateOf(0f) }

    val folderLabel = target.item.bucketName.ifBlank { stringResource(R.string.cleaner_folder_device) }
    val dateLabel = formatShortDate(target.item.dateAdded)
    val headerTitle = listOf(folderLabel, dateLabel)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
        .ifBlank { target.item.name }
    val headerMeta = buildList {
        add(Formatter.formatShortFileSize(context, target.item.size))
        formatMegapixels(target.pixelCount).takeIf { it.isNotBlank() }?.let { add(it) }
        formatSharpnessWord(target.sharpness).takeIf { it.isNotBlank() }?.let { add(it) }
    }.joinToString(" · ")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (headerMeta.isNotBlank()) {
                        Text(
                            text = headerMeta,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    shape = ShapeFull
                ) {
                    Text(
                        text = stringResource(R.string.action_close),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                    )
                }
            }

            // Pinch-to-zoom preview frame
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.88f)
                    .clip(RoundedCornerShape(16.dp))
                    .clipToBounds()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .pointerInput(target.item.id) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                            zoomScale = nextScale
                            if (nextScale > 1.02f) {
                                val maxX = (size.width * (nextScale - 1f)) / 2f
                                val maxY = (size.height * (nextScale - 1f)) / 2f
                                panX = (panX + pan.x).coerceIn(-maxX, maxX)
                                panY = (panY + pan.y).coerceIn(-maxY, maxY)
                            } else {
                                panX = 0f
                                panY = 0f
                            }
                        }
                    }
                    .pointerInput(target.item.id) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (zoomScale > 1.15f) {
                                    zoomScale = 1f
                                    panX = 0f
                                    panY = 0f
                                } else {
                                    zoomScale = 2.5f
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(target.item.resolvedUri)
                        .size(1440)
                        .build(),
                    contentDescription = target.item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panX
                            translationY = panY
                        }
                )

                if (target.badge != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xBC0E0E12),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = target.badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (zoomScale > 1.05f) {
                    Surface(
                        onClick = {
                            zoomScale = 1f
                            panX = 0f
                            panY = 0f
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xBC0E0E12),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cleaner_zoom_reset, zoomScale),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = onToggleTrash,
                shape = ShapeFull,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (isSelectedForTrash) MaterialTheme.colorScheme.surfaceContainerHighest
                    else MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                    contentColor = if (isSelectedForTrash) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.error
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(
                        if (isSelectedForTrash) R.drawable.ic_ms_check_circle else R.drawable.ic_ms_delete
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (isSelectedForTrash) R.string.cleaner_keep_this_photo else R.string.cleaner_mark_for_trash
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                )
            }
        }
    }
}

private fun formatMegapixels(pixelCount: Long): String {
    if (pixelCount <= 0L) return ""
    return String.format(Locale.US, "%.1f MP", pixelCount / 1_000_000.0)
}

@Composable
private fun formatSharpnessWord(sharpness: Float): String = when {
    sharpness >= 32f -> stringResource(R.string.cleaner_sharpness_crisp)
    sharpness >= 16f -> stringResource(R.string.cleaner_sharpness_good)
    sharpness > 0f -> stringResource(R.string.cleaner_sharpness_soft)
    else -> ""
}

private fun formatShortDate(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return ""
    return try {
        formatEpochMillis(epochSeconds * 1000L, "MMM d")
    } catch (_: Throwable) {
        ""
    }
}
