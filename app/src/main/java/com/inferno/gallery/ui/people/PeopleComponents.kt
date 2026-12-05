@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.inferno.gallery.ui.people

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
import com.inferno.gallery.R
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.data.db.MergeSuggestionWithPersons
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.utils.pressScale
import java.io.File

private fun segmentedListShape(index: Int, count: Int): Shape = when {
    count <= 1 -> RoundedCornerShape(16.dp)
    index == 0 -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
    index == count - 1 -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    else -> RoundedCornerShape(4.dp)
}

@Composable
private fun SheetHeaderRow(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit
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
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        FilledTonalIconButton(
            onClick = onDismiss,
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
}

@Composable
private fun PeopleSheetSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        },
        leadingIcon = {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_search),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                        contentDescription = stringResource(R.string.cd_clear_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        singleLine = true,
        shape = ShapeFull,
        modifier = modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = Color.Transparent
        )
    )
}

/**
 * Bottom sheet to pick another person to merge into.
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
    val unnamedLabel = stringResource(R.string.people_unnamed)

    val candidatePeople = remember(people, currentPersonId, searchQuery, similarityScores, unnamedLabel) {
        val base = people.filter { it.id != currentPersonId }
            .filter { person ->
                if (searchQuery.isBlank()) true
                else {
                    val display = person.name?.takeIf { it.isNotBlank() } ?: unnamedLabel
                    display.contains(searchQuery, ignoreCase = true)
                }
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
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SheetHeaderRow(
                    title = title,
                    subtitle = subtitle,
                    onDismiss = onDismissRequest
                )

                PeopleSheetSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = stringResource(R.string.people_search_hint)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (onCreateNewPerson != null) {
                    item(key = "create_new_person_tile") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .pressScale(pressedScale = 0.98f)
                                .clickable { showCreateNewDialog = true }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_add),
                                            contentDescription = stringResource(R.string.people_new_person_cd),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.people_new_person),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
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
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp)
                        )
                    }
                    itemsIndexed(
                        items = closestMatches,
                        key = { _, p -> "closest_picker_${p.id}" }
                    ) { index, person ->
                        MergePickerPersonRow(
                            person = person,
                            similarity = similarityScores[person.id],
                            shape = segmentedListShape(index, closestMatches.size),
                            onClick = { onSelectTargetPerson(person) }
                        )
                    }
                    if (otherPeople.isNotEmpty()) {
                        item(key = "header_other_people") {
                            Text(
                                text = stringResource(R.string.people_other_people),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp)
                            )
                        }
                    }
                }

                itemsIndexed(
                    items = otherPeople,
                    key = { _, p -> "target_picker_${p.id}" }
                ) { index, person ->
                    MergePickerPersonRow(
                        person = person,
                        similarity = null,
                        shape = segmentedListShape(index, otherPeople.size),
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
    shape: Shape,
    onClick: () -> Unit
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(44.dp)
            ) {
                val coverFile = person.coverCropPath?.let { File(it) }
                if (coverFile != null && coverFile.exists()) {
                    AsyncImage(
                        model = coverFile,
                        contentDescription = person.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = person.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    ),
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
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (similarity != null) {
                Text(
                    text = "${(similarity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_merge),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Bottom sheet to show & hide faces across the gallery.
 */
@Composable
fun HideShowFacesSheet(
    people: List<PersonEntity>,
    onDismissRequest: () -> Unit,
    onToggleVisibility: (personId: Long, isCurrentlyHidden: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    val unnamedLabel = stringResource(R.string.people_unnamed)

    val filteredPeople = remember(people, searchQuery, unnamedLabel) {
        if (searchQuery.isBlank()) people
        else people.filter {
            val display = it.name?.takeIf { n -> n.isNotBlank() } ?: unnamedLabel
            display.contains(searchQuery, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SheetHeaderRow(
                    title = stringResource(R.string.people_hide_show_faces),
                    subtitle = stringResource(R.string.people_hide_faces_sub),
                    onDismiss = onDismissRequest
                )

                PeopleSheetSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = stringResource(R.string.people_search_hint)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(
                    items = filteredPeople,
                    key = { _, p -> "hide_show_${p.id}" }
                ) { index, person ->
                    Surface(
                        shape = segmentedListShape(index, filteredPeople.size),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleVisibility(person.id, person.isHidden) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .size(44.dp)
                                    .graphicsLayer { alpha = if (person.isHidden) 0.5f else 1f }
                            ) {
                                val coverFile = person.coverCropPath?.let { File(it) }
                                if (coverFile != null && coverFile.exists()) {
                                    AsyncImage(
                                        model = coverFile,
                                        contentDescription = person.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = person.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = if (person.isHidden) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                    else MaterialTheme.colorScheme.onSurface,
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
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = { onToggleVisibility(person.id, person.isHidden) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(
                                        if (person.isHidden) R.drawable.ic_ms_visibility_off else R.drawable.ic_ms_visibility
                                    ),
                                    contentDescription = stringResource(
                                        if (person.isHidden) R.string.people_cd_unhide_face else R.string.people_cd_hide_face
                                    ),
                                    tint = if (person.isHidden) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_merge),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.people_same_person_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.weight(1f))

                if (suggestions.size > 1) {
                    Text(
                        text = stringResource(R.string.people_suggestion_counter, safeIndex + 1, suggestions.size),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = { if (safeIndex > 0) currentIndex = safeIndex - 1 },
                        enabled = safeIndex > 0,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
                            contentDescription = stringResource(R.string.people_cd_prev_suggestion),
                            tint = if (safeIndex > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                            modifier = Modifier
                                .size(18.dp)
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
                            tint = if (safeIndex < suggestions.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onCloseCard,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                        contentDescription = stringResource(R.string.people_cd_close_suggestions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                PersonAvatarColumn(
                    person = personA,
                    modifier = Modifier.weight(1f)
                )

                val similarityPct = ((currentSuggestion.suggestion.similarity) * 100).toInt()
                Text(
                    text = stringResource(R.string.people_similarity_match, similarityPct),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                PersonAvatarColumn(
                    person = personB,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onDismiss(currentSuggestion) },
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    shape = ShapeFull,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = stringResource(R.string.people_suggestion_different),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Button(
                    onClick = { onMerge(currentSuggestion) },
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    shape = ShapeFull,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = stringResource(R.string.people_suggestion_merge),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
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
            fontFeatureSettings = "tnum"
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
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
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(64.dp)
        ) {
            val coverFile = person.coverCropPath?.let { File(it) }
            if (coverFile != null && coverFile.exists()) {
                AsyncImage(
                    model = coverFile,
                    contentDescription = person.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(IconSizeTokens.XL)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = person.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.people_unnamed),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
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
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                SheetHeaderRow(
                    title = stringResource(R.string.people_change_feature_photo),
                    subtitle = if (!person.name.isNullOrBlank()) {
                        stringResource(R.string.people_choose_feature_named, person.name)
                    } else {
                        stringResource(R.string.people_choose_feature_unnamed)
                    },
                    onDismiss = onDismissRequest
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (photos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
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
                        .heightIn(max = 460.dp)
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(
                        count = photos.size,
                        key = { photos[it].id }
                    ) { index ->
                        val media = photos[index]
                        val isCurrent = currentCoverMediaId == media.id
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = if (isCurrent) {
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            } else null,
                            modifier = Modifier
                                .aspectRatio(1f)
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
                                            .padding(8.dp)
                                            .size(22.dp)
                                            .align(Alignment.TopEnd)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                                                contentDescription = stringResource(R.string.people_cd_current_feature),
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }

                                if (media.isVideo) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                            .size(22.dp)
                                            .clip(ShapeFull)
                                            .background(Color.Black.copy(alpha = 0.62f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_play_arrow),
                                            contentDescription = stringResource(R.string.cd_video),
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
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

