@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class
)

package com.inferno.gallery.ui

import android.app.Activity
import android.text.format.Formatter
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inferno.gallery.R
import com.inferno.gallery.data.media.MediaOpResult
import com.inferno.gallery.ui.components.ExpressiveFilledIconButton
import com.inferno.gallery.ui.components.PhotonEmptyState
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.WavyProgressTokens
import com.inferno.gallery.ui.utils.ResponsiveLayoutHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CleanerCategory(
    @param:StringRes val titleRes: Int
) {
    SIMILAR(R.string.cleaner_section_similar),
    EXACT(R.string.cleaner_section_exact),
    BLURRY(R.string.cleaner_section_blurry)
}

internal data class InspectPhotoTarget(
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

    fun onCleanerTrashSuccess(toTrash: List<String>) {
        if (toTrash.isNotEmpty()) {
            viewModel.trashSelectedMedia(toTrash)
        }
        selectedItemIds.clear()
        comparingGroup = null
        inspectingPhoto = null
        viewModel.scanForDuplicates()
    }

    val trashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onCleanerTrashSuccess(pendingCleanerTrashUris)
        }
        pendingCleanerTrashUris = emptyList()
    }

    fun executeTrashSelected() {
        val urisToDelete = selectedItemsList.map { it.uri }
        val uriStrings = urisToDelete.map { it.toString() }
        pendingCleanerTrashUris = uriStrings
        if (urisToDelete.isNotEmpty()) {
            coroutineScope.launch(Dispatchers.IO) {
                val result = viewModel.mediaOps.trash(urisToDelete, trashed = true)
                withContext(Dispatchers.Main) {
                    when (result) {
                        is MediaOpResult.Completed -> {
                            pendingCleanerTrashUris = emptyList()
                            onCleanerTrashSuccess(uriStrings)
                        }

                        is MediaOpResult.NeedsConsent -> {
                            pendingCleanerTrashUris = result.pendingDbUris
                            trashLauncher.launch(IntentSenderRequest.Builder(result.intentSender).build())
                        }

                        is MediaOpResult.NothingToDo -> {
                            pendingCleanerTrashUris = emptyList()
                            onCleanerTrashSuccess(result.dbCleanupUris)
                        }

                        is MediaOpResult.Failed -> {
                            pendingCleanerTrashUris = emptyList()
                            Log.e("DuplicateCleaner", "Failed to move media to the bin: ${result.message}", result.cause)
                        }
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
                                    .widthIn(max = ResponsiveLayoutHelper.TabletContentMaxWidth)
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
                                    .widthIn(max = ResponsiveLayoutHelper.TabletContentMaxWidth)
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
