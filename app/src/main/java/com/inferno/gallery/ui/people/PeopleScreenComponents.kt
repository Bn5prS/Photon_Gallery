@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.inferno.gallery.ui.people

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.inferno.gallery.R
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.utils.pressScale
import java.io.File

@Composable
internal fun PeopleSelectionDockAction(
    iconRes: Int,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Column(
        modifier = modifier
            .clip(ShapeFull)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(iconRes),
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun PersonGridCard(
    person: PersonEntity,
    gridCols: Int,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAddName: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val selectedScale by animateFloatAsState(
        targetValue = if (isSelected) 0.94f else 1f,
        animationSpec = tween(durationMillis = 160),
        label = "personCardScale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = selectedScale
                scaleY = selectedScale
            }
            .pressScale(pressedScale = 0.96f, interactionSource = interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = if (isSelected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val coverFile = person.coverCropPath?.let { File(it) }
                    if (coverFile != null && coverFile.exists()) {
                        AsyncImage(
                            model = coverFile,
                            contentDescription = person.name ?: stringResource(R.string.person_fallback),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!person.name.isNullOrBlank()) {
                                Text(
                                    text = person.name.take(1).uppercase(),
                                    style = if (gridCols <= 3) MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium)
                                    else MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(if (gridCols <= 3) IconSizeTokens.XL else IconSizeTokens.L)
                                )
                            }
                        }
                    }

                    // Subtle neutral dim when selected
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.24f))
                        )
                    }
                }
            }

            // Bottom-end favorite star badge nestled on the circle rim
            if (person.isFavorite && !isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (gridCols <= 3) 2.dp else 0.dp)
                        .size(if (gridCols <= 3) 24.dp else 20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_star_filled),
                        contentDescription = stringResource(R.string.cd_favorite),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(if (gridCols <= 3) 13.dp else 11.dp)
                    )
                }
            }

            // Top-end selection check / ring in selection mode
            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(if (gridCols <= 3) 2.dp else 0.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
                        )
                        .border(
                            width = 1.5.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                            contentDescription = stringResource(R.string.cd_selected),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (gridCols <= 3) 8.dp else 6.dp))

        if (!person.name.isNullOrBlank()) {
            Text(
                text = person.name,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = if (gridCols <= 3) 13.5.sp else 11.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
            )
        } else {
            Surface(
                shape = ShapeFull,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(ShapeFull)
                    .clickable {
                        if (isSelectionMode) onClick() else onAddName()
                    }
            ) {
                Text(
                    text = stringResource(R.string.people_name_short),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (gridCols <= 3) 11.5.sp else 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(
                        horizontal = if (gridCols <= 3) 10.dp else 8.dp,
                        vertical = if (gridCols <= 3) 3.dp else 2.dp
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        PersonPhotoCountText(
            count = person.faceCount,
            baseFontSizeSp = initialPhotoCountFontSp(gridCols)
        )
    }
}

/**
 * Smooth two-finger pinch-to-zoom gesture detector for People grid.
 * Spreading fingers decreases columns (zooms in: 5 -> 4 -> 3 -> 2),
 * pinching fingers increases columns (zooms out: 2 -> 3 -> 4 -> 5).
 */
internal fun Modifier.peopleGridPinchZoom(
    gridCellsCount: Int,
    onGridCountChange: (Int) -> Unit,
    isSelectionMode: Boolean,
    haptic: HapticFeedback,
    onPinchScaleChange: (scale: Float) -> Unit,
    onPinchEnd: () -> Unit
): Modifier = composed {
    val currentGridCount by rememberUpdatedState(gridCellsCount)
    val currentOnGridCountChange by rememberUpdatedState(onGridCountChange)
    val currentIsSelectionMode by rememberUpdatedState(isSelectionMode)
    val currentOnPinchScaleChange by rememberUpdatedState(onPinchScaleChange)
    val currentOnPinchEnd by rememberUpdatedState(onPinchEnd)

    Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)

            if (currentIsSelectionMode) return@awaitEachGesture

            var pinchActive = false
            var accumulatedScale = 1.0f
            var lastChangeTime = 0L

            try {
                do {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val pressedChanges = event.changes.filter { it.pressed }

                    if (pressedChanges.size >= 2) {
                        pinchActive = true
                        // Intercept immediately so LazyVerticalGrid scroll and card clicks don't fire
                        event.changes.forEach { it.consume() }

                        val p1 = pressedChanges[0]
                        val p2 = pressedChanges[1]

                        if (p1.previousPressed && p2.previousPressed) {
                            val currDist = kotlin.math.hypot(p1.position.x - p2.position.x, p1.position.y - p2.position.y)
                            val prevDist = kotlin.math.hypot(p1.previousPosition.x - p2.previousPosition.x, p1.previousPosition.y - p2.previousPosition.y)

                            if (prevDist > 1f && currDist > 1f) {
                                val zoomDelta = currDist / prevDist
                                if (zoomDelta in 0.6f..1.6f) {
                                    accumulatedScale *= zoomDelta
                                    currentOnPinchScaleChange(accumulatedScale)

                                    val now = System.currentTimeMillis()
                                    // Spreading fingers -> fewer columns (zooms in: e.g. 5 -> 4 -> 3 -> 2)
                                    if (accumulatedScale >= 1.15f && now - lastChangeTime > 240L) {
                                        val currentCols = currentGridCount
                                        if (currentCols > 2) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            currentOnGridCountChange(currentCols - 1)
                                            lastChangeTime = now
                                            accumulatedScale = 1.0f
                                            currentOnPinchScaleChange(1.0f)
                                        }
                                    }
                                    // Pinching fingers together -> more columns (zooms out: e.g. 2 -> 3 -> 4 -> 5)
                                    else if (accumulatedScale <= 0.85f && now - lastChangeTime > 240L) {
                                        val currentCols = currentGridCount
                                        if (currentCols < 5) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            currentOnGridCountChange(currentCols + 1)
                                            lastChangeTime = now
                                            accumulatedScale = 1.0f
                                            currentOnPinchScaleChange(1.0f)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (pinchActive) {
                        // While lifting fingers after pinch, consume until all fingers are up to prevent flinging
                        event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            } finally {
                if (pinchActive) {
                    currentOnPinchEnd()
                }
            }
        }
    }
}

@Composable
internal fun FilterCountSheet(
    currentThreshold: Int,
    allPeople: List<PersonEntity>,
    onDismissRequest: () -> Unit,
    onApplyThreshold: (Int) -> Unit
) {
    val presets = listOf(1, 2, 3, 5, 10)
    var tempThreshold by remember { mutableIntStateOf(currentThreshold) }
    val matchedCount = remember(allPeople, tempThreshold) {
        allPeople.count {
            it.faceCount > 0 && (
                tempThreshold <= 1 ||
                    it.faceCount >= tempThreshold ||
                    !it.name.isNullOrBlank() ||
                    it.isFavorite
                )
        }
    }
    val hiddenCount = (allPeople.size - matchedCount).coerceAtLeast(0)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.people_filter_sheet_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (tempThreshold <= 1) {
                            stringResource(R.string.people_filter_showing_all, allPeople.size)
                        } else {
                            stringResource(R.string.people_filter_showing_matched, matchedCount, hiddenCount)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalIconButton(
                    onClick = onDismissRequest,
                    modifier = Modifier.size(36.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                        contentDescription = stringResource(R.string.cd_close),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Single crisp M3E preset selector row (replaces redundant 20-dot slider + info box + clipped chips)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    val selected = tempThreshold == preset
                    Surface(
                        onClick = { tempThreshold = preset },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (preset == 1) {
                                    stringResource(R.string.people_filter_preset_all)
                                } else {
                                    stringResource(R.string.people_filter_preset_n, preset)
                                },
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.people_filter_named_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = {
                    onApplyThreshold(tempThreshold)
                    onDismissRequest()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = ShapeFull,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = if (tempThreshold <= 1) {
                        stringResource(R.string.people_show_all_faces, allPeople.size)
                    } else {
                        stringResource(R.string.people_filter_apply_n, tempThreshold, matchedCount)
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}
