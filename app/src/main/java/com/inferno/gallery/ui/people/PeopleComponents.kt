@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.inferno.gallery.ui.people

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import com.inferno.gallery.R
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.data.db.MergeSuggestionWithPersons
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.ShapeEdgeTop
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.utils.pressScale
import java.io.File

/**
 * Bottom sheet to pick another person to merge into (Center-aligned style).
 */
@Composable
fun MergePersonPickerSheet(
    people: List<PersonEntity>,
    currentPersonId: Long,
    title: String = stringResource(R.string.people_merge_into_title),
    subtitle: String = stringResource(R.string.people_merge_into_sub),
    similarityScores: Map<Long, Float> = emptyMap(),
    onDismissRequest: () -> Unit,
    onSelectTargetPerson: (PersonEntity) -> Unit,
    onCreateNewPerson: ((String) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var showCreateNewDialog by remember { mutableStateOf(false) }
    val personWord = stringResource(R.string.person_fallback)

    val candidatePeople = remember(people, currentPersonId, searchQuery, similarityScores, personWord) {
        val base = people.filter { it.id != currentPersonId }
            .filter { person ->
                if (searchQuery.isBlank()) true
                else person.name?.contains(searchQuery, ignoreCase = true) == true ||
                        "Person #${person.id}".contains(searchQuery, ignoreCase = true) ||
                        "$personWord #${person.id}".contains(searchQuery, ignoreCase = true)
            }
        if (searchQuery.isNotBlank() && similarityScores.isNotEmpty()) {
            base.sortedByDescending { similarityScores[it.id] ?: -1f }
        } else {
            base
        }
    }

    val (closestMatches, otherPeople) = remember(candidatePeople, searchQuery, similarityScores) {
        if (searchQuery.isNotBlank() || similarityScores.isEmpty()) {
            emptyList<PersonEntity>() to candidatePeople
        } else {
            com.inferno.gallery.data.ai.FaceClusteringManager.partitionCandidatesBySimilarity(
                candidates = candidatePeople,
                idSelector = { it.id },
                similarityScores = similarityScores
            )
        }
    }

    if (showCreateNewDialog) {
        NamePersonDialog(
            initialName = if (searchQuery.isNotBlank() && candidatePeople.none { it.name.equals(searchQuery, ignoreCase = true) }) searchQuery else null,
            onDismissRequest = { showCreateNewDialog = false },
            onConfirm = { newName ->
                showCreateNewDialog = false
                onCreateNewPerson?.invoke(newName)
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = ShapeEdgeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = SpacingTokens.XXL)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.L, vertical = SpacingTokens.M),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.S)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.people_search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_search),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(IconSizeTokens.M)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(IconSizeTokens.S)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = ShapeMedium,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp),
                contentPadding = PaddingValues(horizontal = SpacingTokens.L, vertical = SpacingTokens.XS),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
            ) {
                if (onCreateNewPerson != null) {
                    item(key = "create_new_person_tile") {
                        Surface(
                            shape = ShapeMedium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressScale(pressedScale = 0.98f)
                                .clickable { showCreateNewDialog = true }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = SpacingTokens.M, vertical = SpacingTokens.S),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.M)
                            ) {
                                Surface(
                                    shape = ShapeFull,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_add),
                                            contentDescription = stringResource(R.string.people_new_person_cd),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(IconSizeTokens.M)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.people_new_person),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = stringResource(R.string.people_new_person_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (closestMatches.isNotEmpty()) {
                    item(key = "header_closest_matches") {
                        Text(
                            text = stringResource(R.string.people_closest_matches),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = SpacingTokens.XS, bottom = SpacingTokens.XS)
                        )
                    }
                    items(
                        items = closestMatches,
                        key = { "closest_picker_${it.id}" }
                    ) { person ->
                        MergePickerPersonRow(
                            person = person,
                            similarity = similarityScores[person.id],
                            onClick = { onSelectTargetPerson(person) }
                        )
                    }
                    if (otherPeople.isNotEmpty()) {
                        item(key = "header_other_people") {
                            Text(
                                text = stringResource(R.string.people_other_people),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = SpacingTokens.M, bottom = SpacingTokens.XS)
                            )
                        }
                    }
                }

                items(
                    items = otherPeople,
                    key = { "target_picker_${it.id}" }
                ) { person ->
                    MergePickerPersonRow(
                        person = person,
                        similarity = null,
                        onClick = { onSelectTargetPerson(person) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MergePickerPersonRow(
    person: PersonEntity,
    similarity: Float?,
    onClick: () -> Unit
) {
    Surface(
        shape = ShapeMedium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(pressedScale = 0.98f)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpacingTokens.M, vertical = SpacingTokens.S),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.M)
        ) {
            Surface(
                shape = ShapeFull,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(48.dp)
            ) {
                val coverFile = person.coverCropPath?.let { File(it) }
                if (coverFile != null && coverFile.exists()) {
                    AsyncImage(
                        model = coverFile,
                        contentDescription = person.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(IconSizeTokens.M)
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = person.name ?: stringResource(R.string.search_filter_person_numbered, person.id),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (person.faceCount == 1) {
                        stringResource(R.string.photo_count_single, person.faceCount)
                    } else {
                        stringResource(R.string.photo_count_multiple, person.faceCount)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (similarity != null) {
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Text(
                        text = "${(similarity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_merge),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(IconSizeTokens.M)
            )
        }
    }
}

/**
 * Bottom sheet to show & hide faces across the gallery (Center-aligned style).
 */
@Composable
fun HideShowFacesSheet(
    people: List<PersonEntity>,
    onDismissRequest: () -> Unit,
    onToggleVisibility: (personId: Long, isCurrentlyHidden: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    val personWord = stringResource(R.string.person_fallback)

    val filteredPeople = remember(people, searchQuery, personWord) {
        if (searchQuery.isBlank()) people
        else people.filter {
            it.name?.contains(searchQuery, ignoreCase = true) == true ||
                    "Person #${it.id}".contains(searchQuery, ignoreCase = true) ||
                    "$personWord #${it.id}".contains(searchQuery, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = ShapeEdgeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = SpacingTokens.XXL)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.L, vertical = SpacingTokens.M),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.S)
            ) {
                Text(
                    text = stringResource(R.string.people_hide_show_faces),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.people_hide_faces_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.people_search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_search),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(IconSizeTokens.M)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(IconSizeTokens.S)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = ShapeMedium,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp),
                contentPadding = PaddingValues(horizontal = SpacingTokens.L, vertical = SpacingTokens.XS),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
            ) {
                items(
                    items = filteredPeople,
                    key = { "hide_show_${it.id}" }
                ) { person ->
                    Surface(
                        shape = ShapeMedium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SpacingTokens.M, vertical = SpacingTokens.S),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.M)
                        ) {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(48.dp)
                            ) {
                                val coverFile = person.coverCropPath?.let { File(it) }
                                if (coverFile != null && coverFile.exists()) {
                                    AsyncImage(
                                        model = coverFile,
                                        contentDescription = person.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(IconSizeTokens.M)
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = person.name ?: stringResource(R.string.search_filter_person_numbered, person.id),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (person.isHidden) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        person.isHidden && person.faceCount == 1 -> stringResource(R.string.people_hidden_photos_count_one)
                                        person.isHidden -> stringResource(R.string.people_hidden_photos_count_many, person.faceCount)
                                        person.faceCount == 1 -> stringResource(R.string.photo_count_single, person.faceCount)
                                        else -> stringResource(R.string.photo_count_multiple, person.faceCount)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = { onToggleVisibility(person.id, person.isHidden) }
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(
                                        if (person.isHidden) R.drawable.ic_ms_visibility_off else R.drawable.ic_ms_visibility
                                    ),
                                    contentDescription = stringResource(
                                        if (person.isHidden) R.string.people_cd_unhide_face else R.string.people_cd_hide_face
                                    ),
                                    tint = if (person.isHidden) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(IconSizeTokens.L)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Hero card displayed at the top of PeopleScreen proposing proactive cluster merges.
 */
@Composable
fun MergeSuggestionHeroCard(
    suggestions: List<MergeSuggestionWithPersons>,
    onMerge: (MergeSuggestionWithPersons) -> Unit,
    onDismiss: (MergeSuggestionWithPersons) -> Unit,
    onCloseCard: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (suggestions.isEmpty()) return

    var currentIndex by rememberSaveable(suggestions.size) { mutableIntStateOf(0) }
    val safeIndex = currentIndex.coerceIn(0, suggestions.lastIndex)
    val currentSuggestion = suggestions[safeIndex]
    val personA = currentSuggestion.personA
    val personB = currentSuggestion.personB

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SpacingTokens.L, vertical = SpacingTokens.S),
        shape = ShapeLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SpacingTokens.L)
        ) {
            // Header: Merge icon + Title + Carousel Navigation
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_merge),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(IconSizeTokens.M)
                )
                Spacer(modifier = Modifier.width(SpacingTokens.S))
                Text(
                    text = stringResource(R.string.people_same_person_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.weight(1f))

                if (suggestions.size > 1) {
                    Text(
                        text = stringResource(R.string.people_suggestion_counter, safeIndex + 1, suggestions.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(SpacingTokens.XS))
                    IconButton(
                        onClick = { if (safeIndex > 0) currentIndex = safeIndex - 1 },
                        enabled = safeIndex > 0,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
                            contentDescription = stringResource(R.string.people_cd_prev_suggestion),
                            tint = if (safeIndex > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                            modifier = Modifier
                                .size(IconSizeTokens.M)
                                .graphicsLayer { rotationZ = 180f }
                        )
                    }
                    IconButton(
                        onClick = { if (safeIndex < suggestions.lastIndex) currentIndex = safeIndex + 1 },
                        enabled = safeIndex < suggestions.lastIndex,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
                            contentDescription = stringResource(R.string.people_cd_next_suggestion),
                            tint = if (safeIndex < suggestions.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                            modifier = Modifier.size(IconSizeTokens.M)
                        )
                    }
                    Spacer(modifier = Modifier.width(SpacingTokens.XS))
                }

                IconButton(
                    onClick = onCloseCard,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                        contentDescription = stringResource(R.string.people_cd_close_suggestions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(IconSizeTokens.M)
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.M))

            // Comparison row: Person A <-> Match Pill <-> Person B
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                PersonAvatarColumn(
                    person = personA,
                    modifier = Modifier.weight(1f)
                )

                // Match Percentage Pill
                val similarityPct = ((currentSuggestion.suggestion.similarity) * 100).toInt()
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.padding(horizontal = SpacingTokens.S)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = SpacingTokens.S, vertical = SpacingTokens.XS),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_swap_horiz),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(IconSizeTokens.S)
                        )
                        Text(
                            text = stringResource(R.string.people_similarity_match, similarityPct),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                PersonAvatarColumn(
                    person = personB,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(SpacingTokens.L))

            // Action buttons row: Different vs Yes, Merge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.M)
            ) {
                OutlinedButton(
                    onClick = { onDismiss(currentSuggestion) },
                    modifier = Modifier.weight(1f),
                    shape = ShapeFull
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                        contentDescription = null,
                        modifier = Modifier.size(IconSizeTokens.S)
                    )
                    Spacer(modifier = Modifier.width(SpacingTokens.XS))
                    Text(
                        text = stringResource(R.string.people_suggestion_different),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Button(
                    onClick = { onMerge(currentSuggestion) },
                    modifier = Modifier.weight(1f),
                    shape = ShapeFull,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                        contentDescription = null,
                        modifier = Modifier.size(IconSizeTokens.S)
                    )
                    Spacer(modifier = Modifier.width(SpacingTokens.XS))
                    Text(
                        text = stringResource(R.string.people_suggestion_merge),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

internal fun computePersonGridSpacingDp(gridCols: Int): Pair<Float, Float> = when {
    gridCols <= 3 -> 16f to 12f
    gridCols == 4 -> 12f to 8f
    else -> 8f to 6f
}

internal fun initialPhotoCountFontSp(gridCols: Int): Float = when {
    gridCols <= 2 -> 12f
    gridCols == 3 -> 11.5f
    gridCols == 4 -> 10.5f
    else -> 9.5f
}

internal fun nextFittedPhotoCountFontSp(
    currentSp: Float,
    didOverflowWidth: Boolean,
    minFontSp: Float = 8.0f
): Float {
    if (!didOverflowWidth || currentSp <= minFontSp) return currentSp
    return (currentSp - 0.5f).coerceAtLeast(minFontSp)
}

/**
 * Single-line photo count subtitle for person cluster cards.
 * Uses `softWrap = false` so Compose never breaks between multi-digit numbers and "photos",
 * and smoothly steps down font size down to [minFontSizeSp] if narrow columns or large font
 * scales still overflow horizontally.
 */
@Composable
internal fun PersonPhotoCountText(
    count: Int,
    baseFontSizeSp: Float = 11.5f,
    minFontSizeSp: Float = 8.0f,
    modifier: Modifier = Modifier
) {
    val label = if (count == 1) {
        stringResource(R.string.photo_count_single, 1)
    } else {
        stringResource(R.string.photo_count_multiple, count)
    }
    var fontSizeSp by remember(label, baseFontSizeSp) { mutableFloatStateOf(baseFontSizeSp) }

    Text(
        text = label,
        style = MaterialTheme.typography.bodySmall.copy(
            fontWeight = FontWeight.Normal,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 3f).sp,
            letterSpacing = if (fontSizeSp < 11f) (-0.15).sp else 0.sp
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        onTextLayout = { layoutResult ->
            val nextSp = nextFittedPhotoCountFontSp(fontSizeSp, layoutResult.didOverflowWidth, minFontSizeSp)
            if (nextSp != fontSizeSp) {
                fontSizeSp = nextSp
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun PersonAvatarColumn(
    person: PersonEntity,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = ShapeFull,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.size(64.dp)
        ) {
            val coverFile = person.coverCropPath?.let { File(it) }
            if (coverFile != null && coverFile.exists()) {
                AsyncImage(
                    model = coverFile,
                    contentDescription = person.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(IconSizeTokens.XL)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.XS))

        Text(
            text = person.name ?: stringResource(R.string.search_filter_person_numbered, person.id),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        PersonPhotoCountText(
            count = person.faceCount,
            baseFontSizeSp = 11.5f
        )
    }
}

/**
 * Bottom sheet allowing the user to select one of this person's photos to be used as their feature/cover photo.
 */
@Composable
fun FeaturePhotoPickerSheet(
    person: PersonEntity,
    photos: List<CoreMediaEntity>,
    onDismissRequest: () -> Unit,
    onPhotoSelected: (CoreMediaEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val haptic = LocalHapticFeedback.current

    val currentCoverMediaId = remember(person.coverCropPath) {
        person.coverCropPath?.let { path ->
            val filename = path.substringAfterLast('/')
            Regex("""face_(\d+)_""").find(filename)?.groupValues?.getOrNull(1)?.toLongOrNull()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = ShapeEdgeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = SpacingTokens.XXL)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.L, vertical = SpacingTokens.S),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.people_change_feature_photo),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (!person.name.isNullOrBlank()) {
                            stringResource(R.string.people_choose_feature_named, person.name)
                        } else {
                            stringResource(R.string.people_choose_feature_unnamed)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalIconButton(
                    onClick = onDismissRequest,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                        contentDescription = stringResource(R.string.cd_close),
                        modifier = Modifier.size(IconSizeTokens.M)
                    )
                }
            }

            if (photos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.people_no_photos_for_person),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 500.dp),
                    contentPadding = PaddingValues(
                        start = SpacingTokens.M,
                        end = SpacingTokens.M,
                        top = SpacingTokens.S,
                        bottom = SpacingTokens.L
                    ),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
                ) {
                    items(
                        count = photos.size,
                        key = { photos[it].id }
                    ) { index ->
                        val media = photos[index]
                        val isCurrent = currentCoverMediaId == media.id
                        Surface(
                            shape = ShapeMedium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = if (isCurrent) {
                                BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
                            } else null,
                            modifier = Modifier
                                .aspectRatio(1f)
                                .pressScale(pressedScale = 0.95f)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onPhotoSelected(media)
                                }
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = android.net.Uri.parse(media.uriString),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )

                                if (isCurrent) {
                                    Surface(
                                        shape = ShapeFull,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(6.dp)
                                            .size(24.dp)
                                            .align(Alignment.TopStart)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                                                contentDescription = stringResource(R.string.people_cd_current_feature),
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }

                                if (media.isVideo) {
                                    Surface(
                                        shape = ShapeFull,
                                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .size(24.dp)
                                            .align(Alignment.BottomEnd)
                                            .padding(3.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_play_arrow),
                                                contentDescription = stringResource(R.string.cd_video),
                                                tint = MaterialTheme.colorScheme.surfaceContainerLowest,
                                                modifier = Modifier.size(IconSizeTokens.S)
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
}

