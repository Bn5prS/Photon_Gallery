@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class
)

package com.inferno.gallery.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.request.crossfade
import com.inferno.gallery.R
import com.inferno.gallery.data.SettingsRepository
import com.inferno.gallery.data.ai.FaceClusteringManager
import com.inferno.gallery.data.ai.FaceRecognitionEngine
import com.inferno.gallery.data.ai.FaceScanHelper
import com.inferno.gallery.data.db.DatabaseProvider
import com.inferno.gallery.data.model.ExifStripAction
import com.inferno.gallery.ui.GalleryItem
import com.inferno.gallery.ui.theme.ShapeEdgeTop
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.ShapeSmall
import com.inferno.gallery.ui.utils.ExifStripperHelper
import com.inferno.gallery.ui.utils.formatFileSize
import com.inferno.gallery.ui.utils.formatMediaDuration
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ── Detailed EXIF Data Model ──────────────────────────────────────────────────

@Composable
fun ExifDetailsSheet(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    galleryItem: GalleryItem?,
    exifData: DetailedExifData?,
    isUltraHdr: Boolean = false,
    onPersonClick: ((Long) -> Unit)? = null,
    onStripComplete: ((Uri?, Boolean) -> Unit)? = null
) {
    if (!isOpen || galleryItem == null) return
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDeepMetadataSheet by remember { mutableStateOf(false) }
    var showStripConfirmDialog by remember { mutableStateOf(false) }
    var isStripping by remember { mutableStateOf(false) }
    var localExifData by remember(exifData) { mutableStateOf(exifData) }

    val settingsRepo = remember { SettingsRepository.getInstance(context) }
    val stripActionPreference by settingsRepo.exifStripActionFlow.collectAsState(initial = ExifStripAction.ASK_EVERY_TIME)

    val db = remember { DatabaseProvider.getDatabase(context) }
    val resolvedMediaId by produceState<Long?>(initialValue = galleryItem.id.toLongOrNull(), galleryItem) {
        val directId = galleryItem.id.toLongOrNull()
        if (directId != null && directId > 0) {
            value = directId
        } else {
            value = withContext(Dispatchers.IO) {
                db.mediaDao().getMediaByUri(galleryItem.uri.toString())?.id
                    ?: db.mediaDao().getMediaByPath(galleryItem.path)?.id
            }
        }
    }
    val peopleInPhoto by remember(resolvedMediaId) {
        if (resolvedMediaId != null) db.faceDao().observePeopleForMedia(resolvedMediaId!!)
        else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    LaunchedEffect(resolvedMediaId, galleryItem.uri, peopleInPhoto.isEmpty()) {
        val mid = resolvedMediaId ?: return@LaunchedEffect
        if (galleryItem.isVideo) return@LaunchedEffect
        if (peopleInPhoto.isNotEmpty()) return@LaunchedEffect
        if (FaceScanHelper.scannedSessionIds.contains(mid)) return@LaunchedEffect

        withContext(Dispatchers.IO) {
            val faceEnabled = settingsRepo.faceRecognitionEnabledFlow.first()
            val engine = FaceRecognitionEngine.getInstance(context)
            if (faceEnabled && engine.isModelDownloaded()) {
                FaceScanHelper.scannedSessionIds.add(mid)
                val clusteringManager = FaceClusteringManager.getInstance(context)
                FaceScanHelper.scanSingleMedia(
                    context = context,
                    mediaId = mid,
                    filePath = galleryItem.path,
                    uri = galleryItem.uri,
                    database = db,
                    engine = engine,
                    clusteringManager = clusteringManager
                )
            }
        }
    }

    val onTriggerStrip = {
        when (stripActionPreference) {
            ExifStripAction.ASK_EVERY_TIME -> {
                showStripConfirmDialog = true
            }

            ExifStripAction.SAVE_AS_COPY -> {
                coroutineScope.launch {
                    isStripping = true
                    val result = withContext(Dispatchers.IO) {
                        ExifStripperHelper.stripSaveCopy(context, galleryItem)
                    }
                    isStripping = false
                    when (result) {
                        is ExifStripperHelper.StripResult.Success -> {
                            Toast.makeText(context, resources.getString(R.string.exif_strip_success_copy), Toast.LENGTH_SHORT).show()
                            onStripComplete?.invoke(result.newUri, true)
                        }

                        is ExifStripperHelper.StripResult.Error -> {
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            ExifStripAction.OVERWRITE_ORIGINAL -> {
                coroutineScope.launch {
                    isStripping = true
                    val result = withContext(Dispatchers.IO) {
                        ExifStripperHelper.stripOverwrite(context, galleryItem)
                    }
                    isStripping = false
                    when (result) {
                        is ExifStripperHelper.StripResult.Success -> {
                            Toast.makeText(context, resources.getString(R.string.exif_strip_success_overwrite), Toast.LENGTH_SHORT).show()
                            val refreshed = withContext(Dispatchers.IO) {
                                extractDetailedExif(context, galleryItem)
                            }
                            localExifData = refreshed
                            onStripComplete?.invoke(galleryItem.uri, false)
                        }

                        is ExifStripperHelper.StripResult.Error -> {
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    if (showStripConfirmDialog) {
        StripExifConfirmationDialog(
            onDismiss = { showStripConfirmDialog = false },
            onConfirm = { action, rememberChoice ->
                showStripConfirmDialog = false
                coroutineScope.launch {
                    if (rememberChoice) {
                        settingsRepo.setExifStripAction(action)
                    }
                    isStripping = true
                    val result = withContext(Dispatchers.IO) {
                        if (action == ExifStripAction.SAVE_AS_COPY) {
                            ExifStripperHelper.stripSaveCopy(context, galleryItem)
                        } else {
                            ExifStripperHelper.stripOverwrite(context, galleryItem)
                        }
                    }
                    isStripping = false
                    when (result) {
                        is ExifStripperHelper.StripResult.Success -> {
                            val msg = if (result.isCopy) resources.getString(R.string.exif_strip_success_copy)
                            else resources.getString(R.string.exif_strip_success_overwrite)
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            if (!result.isCopy) {
                                val refreshed = withContext(Dispatchers.IO) {
                                    extractDetailedExif(context, galleryItem)
                                }
                                localExifData = refreshed
                            }
                            onStripComplete?.invoke(result.newUri ?: galleryItem.uri, result.isCopy)
                        }

                        is ExifStripperHelper.StripResult.Error -> {
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )
    }

    val isHdr = isUltraHdr || localExifData?.isUltraHdr == true
    val copyFieldValue: (String, String) -> Unit = { label, value ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, resources.getString(R.string.exif_field_copied, label), Toast.LENGTH_SHORT).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = ShapeEdgeTop,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        val listState = rememberLazyListState()
        val isScrolled by remember {
            derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // ── Pinned Header (never clips close button on scroll) ───────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.exif_details_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = galleryItem.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(ShapeSmall)
                                .clickable {
                                    copyFieldValue(resources.getString(R.string.exif_details_title), galleryItem.name)
                                }
                        )
                        if (isHdr) {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.badge_ultra_hdr),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 10.5.sp
                                    ),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                FilledTonalIconButton(
                    onClick = onDismiss,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                        contentDescription = stringResource(R.string.action_close),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (isScrolled) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)
            ) {
                // ── Camera & Shot Hero Strip ─────────────────────────────────
                val cameraDisplayName = formatCameraDisplayName(
                    localExifData?.cameraMaker,
                    localExifData?.cameraModel
                )
                val heroMetrics = buildList {
                    localExifData?.aperture?.let { add(it to resources.getString(R.string.exif_stat_aperture)) }
                    localExifData?.shutterSpeed?.let { add(it to resources.getString(R.string.exif_stat_shutter)) }
                    localExifData?.iso?.let { add(it to resources.getString(R.string.exif_stat_iso)) }
                    (localExifData?.focalLength35mm ?: localExifData?.focalLength)?.let {
                        add(it to resources.getString(R.string.exif_stat_focal))
                    }
                }
                val videoHeroMetrics = if (galleryItem.isVideo) {
                    buildList {
                        localExifData?.durationMs?.takeIf { it > 0L }?.let {
                            add(formatMediaDuration(it) to resources.getString(R.string.exif_label_duration))
                        }
                        if ((localExifData?.width ?: 0) > 0 && (localExifData?.height ?: 0) > 0) {
                            add("${localExifData!!.width}×${localExifData!!.height}" to resources.getString(R.string.exif_dimensions))
                        }
                        localExifData?.bitrate?.takeIf { it > 0L }?.let {
                            add(formatBitrateText(it) to resources.getString(R.string.exif_label_bitrate))
                        }
                    }
                } else emptyList()

                val activeHeroStats = if (galleryItem.isVideo && videoHeroMetrics.isNotEmpty()) videoHeroMetrics else heroMetrics
                val summaryMeta = listOfNotNull(
                    localExifData?.megapixelsString?.takeIf { !galleryItem.isVideo && it.isNotBlank() },
                    formatFileSize(galleryItem.size)
                ).joinToString(" · ")

                if (cameraDisplayName.isNotBlank() || activeHeroStats.isNotEmpty()) {
                    item(key = "exif_hero_strip") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cameraDisplayName.ifBlank {
                                            localExifData?.formatDescription ?: stringResource(
                                                if (galleryItem.isVideo) R.string.exif_media_video else R.string.exif_media_image
                                            )
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    if (summaryMeta.isNotBlank()) {
                                        Text(
                                            text = summaryMeta,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }

                                if (activeHeroStats.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        activeHeroStats.forEach { (statVal, statLabel) ->
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { copyFieldValue(statLabel, statVal) }
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Text(
                                                        text = statVal,
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontWeight = FontWeight.Medium,
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Spacer(modifier = Modifier.height(1.dp))
                                                    Text(
                                                        text = statLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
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

                // ── People in this photo (Squircle portraits matching People screen) ──
                if (peopleInPhoto.isNotEmpty()) {
                    item(key = "exif_people_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (peopleInPhoto.size == 1) stringResource(R.string.exif_people_in_photo)
                                    else stringResource(R.string.exif_people_in_photo_plural),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${peopleInPhoto.size}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    items(peopleInPhoto, key = { it.faceId }) { person ->
                                        val hasTarget = person.personId != null
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(68.dp)
                                                .clip(ShapeMedium)
                                                .clickable(enabled = hasTarget) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onDismiss()
                                                    person.personId?.let { onPersonClick?.invoke(it) }
                                                }
                                        ) {
                                            Surface(
                                                modifier = Modifier.size(56.dp),
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                                            ) {
                                                val cropPath = person.cropPath
                                                if (!cropPath.isNullOrBlank() && File(cropPath).exists()) {
                                                    PhotonAsyncImage(
                                                        data = File(cropPath),
                                                        contentDescription = person.name ?: stringResource(R.string.person_fallback),
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize(),
                                                        crossfade = true,
                                                    )
                                                } else {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier.fillMaxSize()
                                                    ) {
                                                        Icon(
                                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(26.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = person.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed),
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (!person.name.isNullOrBlank()) FontWeight.Medium else FontWeight.Normal
                                                ),
                                                color = if (!person.name.isNullOrBlank()) MaterialTheme.colorScheme.onSurface
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Segmented Specs List (Tap any row to copy) ───────────────
                val specRows = buildList {
                    val createdDate = localExifData?.dateCreated
                    val modifiedDate = localExifData?.dateModified ?: (galleryItem.dateModified * 1000L)
                    val isModifiedDifferent = createdDate != null && kotlin.math.abs(modifiedDate - createdDate) > 60_000L

                    if (createdDate != null) {
                        add(resources.getString(R.string.exif_date_taken) to formatFullTimestamp(createdDate))
                    }
                    if (isModifiedDifferent || createdDate == null) {
                        add(resources.getString(R.string.exif_date_modified) to formatFullTimestamp(modifiedDate))
                    }

                    val resStr = localExifData?.resolutionString
                    val aspectStr = localExifData?.aspectRatioString
                    val dimValue = if (!resStr.isNullOrBlank()) {
                        val cleanRes = resStr.removeSuffix(" px")
                        if (!aspectStr.isNullOrBlank()) "$cleanRes · $aspectStr" else cleanRes
                    } else if ((localExifData?.width ?: 0) > 0 && (localExifData?.height ?: 0) > 0) {
                        "${localExifData!!.width} × ${localExifData!!.height}"
                    } else null
                    if (dimValue != null) {
                        add(resources.getString(R.string.exif_dimensions) to dimValue)
                    }

                    add(
                        resources.getString(R.string.exif_file_size) to
                            "${formatFileSize(galleryItem.size)} (${String.format(Locale.US, "%,d", galleryItem.size)} B)"
                    )

                    val colorSpace = localExifData?.colorSpace
                    val formatDesc = localExifData?.formatDescription ?: resources.getString(
                        if (galleryItem.isVideo) R.string.exif_media_video else R.string.exif_media_image
                    )
                    val formatParts = listOfNotNull(
                        colorSpace?.takeIf { !galleryItem.isVideo },
                        formatDesc,
                        if (isHdr) resources.getString(R.string.badge_ultra_hdr) else null
                    ).joinToString(" · ")
                    add(resources.getString(R.string.exif_label_format) to formatParts)

                    if (galleryItem.isVideo) {
                        localExifData?.durationMs?.takeIf { it > 0L }?.let {
                            add(resources.getString(R.string.exif_label_duration) to formatMediaDuration(it))
                        }
                        localExifData?.bitrate?.takeIf { it > 0L }?.let {
                            add(resources.getString(R.string.exif_label_bitrate) to formatBitrateText(it))
                        }
                    } else {
                        localExifData?.lensModel?.takeIf { it.isNotBlank() }?.let {
                            add(resources.getString(R.string.exif_lens_label) to it)
                        }
                        val focal = localExifData?.focalLength
                        val focal35 = localExifData?.focalLength35mm
                        val focalDisplay = when {
                            focal != null && focal35 != null && focal != focal35 ->
                                resources.getString(R.string.exif_focal_equiv, focal, focal35)

                            focal != null -> focal

                            else -> focal35
                        }
                        if (focalDisplay != null) {
                            add(resources.getString(R.string.exif_focal_length) to focalDisplay)
                        }
                        val flashWb = listOfNotNull(
                            localExifData?.flash?.takeIf { it.isNotBlank() },
                            localExifData?.whiteBalance?.takeIf { it.isNotBlank() }
                        ).joinToString(" · ")
                        if (flashWb.isNotBlank()) {
                            add(resources.getString(R.string.exif_label_flash_wb) to flashWb)
                        }
                        localExifData?.software?.takeIf { it.isNotBlank() }?.let {
                            add(resources.getString(R.string.exif_label_software) to it)
                        }
                    }
                }

                item(key = "exif_specs_segmented") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(
                                if (galleryItem.isVideo) R.string.exif_section_video_specs
                                else R.string.exif_section_photo_optics
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                        )
                        specRows.forEachIndexed { idx, (label, value) ->
                            val rowShape = when {
                                specRows.size == 1 -> RoundedCornerShape(18.dp)
                                idx == 0 -> RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                                idx == specRows.lastIndex -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                                else -> RoundedCornerShape(4.dp)
                            }
                            Surface(
                                shape = rowShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .clickable { copyFieldValue(label, value) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 12.dp)
                                    )
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // ── GPS Location Card (when geotagged) ───────────────────────
                val gpsLat = localExifData?.latitude
                val gpsLng = localExifData?.longitude
                val gpsFormatted = localExifData?.formattedCoordinates
                if (gpsLat != null && gpsLng != null && !gpsFormatted.isNullOrBlank()) {
                    item(key = "exif_gps_location") {
                        val altSuffix = localExifData?.altitude?.let { " · ${formatCleanDecimal(it, maxDecimals = 0)} m" } ?: ""
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Coordinates", gpsFormatted))
                                Toast.makeText(context, resources.getString(R.string.exif_coords_copied), Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_location_on),
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.exif_section_location),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = gpsFormatted + altSuffix,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val geoUri = Uri.parse(
                                            "geo:$gpsLat,$gpsLng?q=$gpsLat,$gpsLng(${Uri.encode(galleryItem.name)})"
                                        )
                                        val mapIntent = Intent(Intent.ACTION_VIEW, geoUri)
                                        try {
                                            context.startActivity(mapIntent)
                                        } catch (_: Exception) {
                                            Toast.makeText(context, resources.getString(R.string.exif_no_map_app), Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = ShapeFull,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.exif_open_map),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
                                        )
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_open_in_new),
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Compact Storage Path Card with Inline Copy Icon ──────────
                item(key = "exif_storage_path") {
                    val albumLabel = localExifData?.albumName
                        ?: galleryItem.path.substringBeforeLast("/", "").substringAfterLast("/", "Device")
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.exif_section_storage, albumLabel),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                SelectionContainer {
                                    Text(
                                        text = galleryItem.path,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            lineHeight = 17.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            FilledTonalIconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("File Path", galleryItem.path))
                                    Toast.makeText(context, resources.getString(R.string.exif_path_copied), Toast.LENGTH_SHORT).show()
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_content_copy),
                                    contentDescription = stringResource(R.string.exif_copy_path),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // ── Privacy Clean Status Banner ──────────────────────────────
                if (localExifData?.hasSensitiveMetadata == false && !galleryItem.isVideo) {
                    item(key = "exif_clean_banner") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check_circle),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.exif_clean_banner),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                                )
                            }
                        }
                    }
                }

                // ── Calm Action Buttons Row ──────────────────────────────────
                val isImageOnly = !galleryItem.isVideo
                val canStrip = localExifData?.hasSensitiveMetadata != false
                val tagCount = localExifData?.allTags?.size ?: 0
                if (isImageOnly || tagCount > 0) {
                    item(key = "exif_bottom_actions") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isImageOnly) {
                                FilledTonalButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onTriggerStrip()
                                    },
                                    enabled = !isStripping && canStrip,
                                    shape = ShapeFull,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    if (isStripping) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    } else {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_cleaning_services),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.exif_strip_metadata_btn),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            if (tagCount > 0) {
                                FilledTonalButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        showDeepMetadataSheet = true
                                    },
                                    shape = ShapeFull,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_code),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.exif_all_tags_count, tagCount),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ── Deep Metadata Inspector Modal ─────────────────────────────────────────
    if (showDeepMetadataSheet && localExifData != null) {
        DeepMetadataInspectorSheet(
            allTags = localExifData!!.allTags,
            onDismiss = { showDeepMetadataSheet = false }
        )
    }
}

// ── Strip EXIF Confirmation Dialog ───────────────────────────────────────────
