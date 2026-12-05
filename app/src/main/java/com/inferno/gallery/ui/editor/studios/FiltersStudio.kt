package com.inferno.gallery.ui.editor.studios

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.ui.editor.components.EditorRulerSlider
import com.inferno.gallery.ui.editor.model.FilterPreset

/**
 * Filters Studio for comprehensive filter workflow:
 *
 * 1. Browsing Mode:
 *    - Horizontal carousel of squircle thumbnails displaying live user photo with filter applied.
 *    - Filter name below thumbnail (e.g. "Original", "Playa").
 *    - Vertical divider between "Lite" and "Playa".
 *    - Selected filter shows checkmark or current strength number (e.g. "100") inside the card.
 *    - Bottom "Done" pill button.
 *
 * 2. Scrubbing Mode (opened when tapping selected filter again):
 *    - Header with chevron `<` collapse button and filter title.
 *    - [EditorRulerSlider] (0..100) with tactile haptics, reset button, and Done action.
 */
@Composable
fun FiltersStudio(
    previewBitmap: Bitmap?,
    selectedFilter: FilterPreset,
    filterStrength: Float,
    onSelectFilter: (FilterPreset) -> Unit,
    onFilterStrengthChange: (Float) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isScrubbing by rememberSaveable { mutableStateOf(false) }
    val presets = remember { FilterPreset.entries }
    val listState = rememberLazyListState()
    val view = LocalView.current
    val scaledImageBitmap = remember(previewBitmap) {
        previewBitmap?.let { bmp ->
            val maxSide = maxOf(bmp.width, bmp.height)
            val scaled = if (maxSide <= 220 || bmp.width <= 0 || bmp.height <= 0) {
                bmp
            } else {
                val scale = 220f / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            }
            scaled.asImageBitmap()
        }
    }

    // Scroll selected filter into view when returning to carousel
    LaunchedEffect(isScrubbing) {
        if (!isScrubbing) {
            val index = presets.indexOf(selectedFilter).coerceAtLeast(0)
            listState.animateScrollToItem(index)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isScrubbing,
            transitionSpec = {
                if (targetState) {
                    (fadeIn() + slideInHorizontally { it / 4 }) togetherWith (fadeOut() + slideOutHorizontally { -it / 4 })
                } else {
                    (fadeIn() + slideInHorizontally { -it / 4 }) togetherWith (fadeOut() + slideOutHorizontally { it / 4 })
                }
            },
            label = "FiltersStudioModeTransition"
        ) { scrubbing ->
            if (!scrubbing) {
                // Mode 1: Browsing Carousel View
                FilterBrowsingView(
                    presets = presets,
                    previewImageBitmap = scaledImageBitmap,
                    selectedPreset = selectedFilter,
                    filterStrength = filterStrength,
                    onSelectPreset = { preset ->
                        if (preset == selectedFilter && preset != FilterPreset.ORIGINAL) {
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            isScrubbing = true
                        } else {
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            onSelectFilter(preset)
                        }
                    },
                    listState = listState,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                // Mode 2: Scrubbing View with Ruler Slider & Chevron collapse button
                FilterScrubbingView(
                    selectedPreset = selectedFilter,
                    filterStrength = filterStrength,
                    onFilterStrengthChange = onFilterStrengthChange,
                    onCollapse = { isScrubbing = false },
                    onDone = {
                        isScrubbing = false
                        onDone()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * Overload for index-based callers:
 * `FiltersStudio(previewBitmap, selectedFilterIndex, filterStrength, onSelectFilter, onFilterStrengthChange, onDone)`
 */
@Composable
fun FiltersStudio(
    previewBitmap: Bitmap?,
    selectedFilterIndex: Int,
    filterStrength: Float,
    onSelectFilter: (Int) -> Unit,
    onFilterStrengthChange: (Float) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val presets = remember { FilterPreset.entries }
    val currentPreset = presets.getOrElse(selectedFilterIndex) { FilterPreset.ORIGINAL }
    FiltersStudio(
        previewBitmap = previewBitmap,
        selectedFilter = currentPreset,
        filterStrength = filterStrength,
        onSelectFilter = { preset ->
            onSelectFilter(presets.indexOf(preset).coerceAtLeast(0))
        },
        onFilterStrengthChange = onFilterStrengthChange,
        onDone = onDone,
        modifier = modifier
    )
}

/**
 * Horizontal browsing carousel of filter thumbnails with divider between Lite and Playa.
 */
@Composable
private fun FilterBrowsingView(
    presets: List<FilterPreset>,
    previewImageBitmap: ImageBitmap?,
    selectedPreset: FilterPreset,
    filterStrength: Float,
    onSelectPreset: (FilterPreset) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier = Modifier
) {
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(presets, key = { _, preset -> preset.name }) { _, preset ->
            if (preset == FilterPreset.PLAYA) {
                // Distinct divider between Lite and Playa
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(52.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                )
            }

            FilterThumbnailItem(
                preset = preset,
                previewImageBitmap = previewImageBitmap,
                isSelected = preset == selectedPreset,
                filterStrength = if (preset == selectedPreset) filterStrength else 100f,
                onClick = { onSelectPreset(preset) }
            )
        }
    }
}

/**
 * Individual squircle filter thumbnail with live preview and selection badge.
 */
@Composable
private fun FilterThumbnailItem(
    preset: FilterPreset,
    previewImageBitmap: ImageBitmap?,
    isSelected: Boolean,
    filterStrength: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val matrix = remember(preset, filterStrength, isSelected) {
        if (isSelected) {
            preset.interpolate(filterStrength)
        } else {
            preset.colorMatrix
        }
    }

    Column(
        modifier = modifier
            .width(66.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Squircle Thumbnail Container
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(RoundedCornerShape(18.dp))
                .then(
                    if (isSelected) {
                        Modifier.border(
                            BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary),
                            RoundedCornerShape(18.dp)
                        )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (previewImageBitmap != null) {
                Image(
                    bitmap = previewImageBitmap,
                    contentDescription = preset.localizedLabel(),
                    contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.colorMatrix(matrix),
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
            }

            // Selection Badge inside Card
            if (isSelected) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                ) {
                    if (preset == FilterPreset.ORIGINAL || filterStrength >= 99.5f) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_ms_thin_tune),
                            contentDescription = stringResource(R.string.cd_selected),
                            modifier = Modifier
                                .padding(4.dp)
                                .size(13.dp)
                        )
                    } else {
                        Text(
                            text = filterStrength.toInt().toString(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Preset Label Below Thumbnail
        Text(
            text = preset.localizedLabel(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Filter intensity scrubbing view with title header, collapse chevron, and compact Ruler Slider.
 */
@Composable
private fun FilterScrubbingView(
    selectedPreset: FilterPreset,
    filterStrength: Float,
    onFilterStrengthChange: (Float) -> Unit,
    onCollapse: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Inline Header: Back to filters + Title & % + Done check
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onCollapse,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_ms_thin_arrow_back),
                    contentDescription = stringResource(R.string.editor_cd_collapse_intensity),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = selectedPreset.localizedLabel(),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${filterStrength.toInt()}%",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = onDone,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_ms_thin_check),
                    contentDescription = stringResource(R.string.editor_action_done),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Dedicated 0..100 Ruler Slider without duplicate Done button
        EditorRulerSlider(
            value = filterStrength,
            onValueChange = onFilterStrengthChange,
            range = 0f..100f,
            step = 1f,
            defaultValue = 100f,
            iconRes = R.drawable.ic_ms_thin_palette,
            title = null,
            onReset = { onFilterStrengthChange(100f) },
            showDoneButton = false
        )
    }
}

@Composable
private fun FilterPreset.localizedLabel(): String = when (this) {
    FilterPreset.ORIGINAL -> stringResource(R.string.editor_action_original)
    FilterPreset.LITE -> stringResource(R.string.filter_lite)
    FilterPreset.PLAYA -> stringResource(R.string.filter_playa)
    FilterPreset.HONEY -> stringResource(R.string.filter_honey)
    FilterPreset.ISLA -> stringResource(R.string.filter_isla)
    FilterPreset.DESERT -> stringResource(R.string.filter_desert)
    FilterPreset.CLAY -> stringResource(R.string.filter_clay)
    FilterPreset.PALMA -> stringResource(R.string.filter_palma)
    FilterPreset.METRO -> stringResource(R.string.filter_metro)
    FilterPreset.EIFFEL -> stringResource(R.string.filter_eiffel)
    FilterPreset.MODENA -> stringResource(R.string.filter_modena)
    FilterPreset.BREEZE -> stringResource(R.string.filter_breeze)
    FilterPreset.VOGUE -> stringResource(R.string.filter_vogue)
    FilterPreset.ONYX -> stringResource(R.string.filter_onyx)
}
