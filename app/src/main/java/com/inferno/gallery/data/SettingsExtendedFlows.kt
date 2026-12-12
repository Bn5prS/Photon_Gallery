package com.inferno.gallery.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.inferno.gallery.data.SettingsRepository.Companion.ALBUMS_EXPANDED_DOCUMENTS
import com.inferno.gallery.data.SettingsRepository.Companion.ALBUMS_EXPANDED_MEDIA_TYPES
import com.inferno.gallery.data.SettingsRepository.Companion.ALBUMS_EXPANDED_MORE
import com.inferno.gallery.data.SettingsRepository.Companion.ALBUMS_EXPANDED_PEOPLE
import com.inferno.gallery.data.SettingsRepository.Companion.ALBUMS_EXPANDED_PINNED
import com.inferno.gallery.data.SettingsRepository.Companion.ALBUMS_EXPANDED_PLACES
import com.inferno.gallery.data.SettingsRepository.Companion.ALBUMS_EXPANDED_UTILITIES
import com.inferno.gallery.data.SettingsRepository.Companion.ALBUM_CUSTOM_COVERS
import com.inferno.gallery.data.SettingsRepository.Companion.ALBUM_CUSTOM_SHAPES
import com.inferno.gallery.data.SettingsRepository.Companion.AUTO_CHECK_UPDATES
import com.inferno.gallery.data.SettingsRepository.Companion.DOC_CLASSIFIER_VERSION
import com.inferno.gallery.data.SettingsRepository.Companion.HDR_DISPLAY_ENABLED
import com.inferno.gallery.data.SettingsRepository.Companion.LAST_UPDATE_CHECK_TIMESTAMP
import com.inferno.gallery.data.SettingsRepository.Companion.MOTION_STYLE
import com.inferno.gallery.data.SettingsRepository.Companion.RECENT_SEARCHES
import com.inferno.gallery.data.SettingsRepository.Companion.SHOW_ALBUM_SIZE
import com.inferno.gallery.data.SettingsRepository.Companion.STORY_MUSIC_MUTED
import com.inferno.gallery.data.SettingsRepository.Companion.TIP_ALBUMS_CUSTOMIZE
import com.inferno.gallery.data.SettingsRepository.Companion.TIP_MARKUP_GESTURES
import com.inferno.gallery.data.SettingsRepository.Companion.TIP_MOTION_PHOTO
import com.inferno.gallery.data.SettingsRepository.Companion.TIP_PEOPLE_COVER
import com.inferno.gallery.data.SettingsRepository.Companion.TIP_SEARCH_OFFLINE_AI
import com.inferno.gallery.data.SettingsRepository.Companion.VIEWER_BLUR_EFFECT
import com.inferno.gallery.data.SettingsRepository.Companion.VIEWER_DYNAMIC_COLOR
import com.inferno.gallery.data.SettingsRepository.Companion.VIEWER_FILMSTRIP_ENABLED
import com.inferno.gallery.data.SettingsRepository.Companion.VIEWER_TEXT_SELECTION_ENABLED
import com.inferno.gallery.data.SettingsRepository.Companion.VIEWER_ZOOM_MINIMAP_ENABLED
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

fun SettingsRepository.isTipDismissed(tipKey: String): Flow<Boolean> = context.dataStore.data
    .map { preferences -> preferences[booleanPreferencesKey(tipKey)] ?: false }

suspend fun SettingsRepository.dismissTip(tipKey: String) {
    context.dataStore.edit { preferences ->
        preferences[booleanPreferencesKey(tipKey)] = true
    }
}

val SettingsRepository.tipAlbumsCustomizeDismissedFlow: Flow<Boolean> get() = isTipDismissed(TIP_ALBUMS_CUSTOMIZE)
val SettingsRepository.tipPeopleCoverDismissedFlow: Flow<Boolean> get() = isTipDismissed(TIP_PEOPLE_COVER)
val SettingsRepository.tipMotionPhotoDismissedFlow: Flow<Boolean> get() = isTipDismissed(TIP_MOTION_PHOTO)
val SettingsRepository.tipMarkupGesturesDismissedFlow: Flow<Boolean> get() = isTipDismissed(TIP_MARKUP_GESTURES)
val SettingsRepository.searchAiBannerDismissedFlow: Flow<Boolean> get() = isTipDismissed(TIP_SEARCH_OFFLINE_AI)

val SettingsRepository.autoCheckUpdatesFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences -> preferences[AUTO_CHECK_UPDATES] ?: true }

suspend fun SettingsRepository.updateAutoCheckUpdates(enabled: Boolean) {
    context.dataStore.edit { preferences -> preferences[AUTO_CHECK_UPDATES] = enabled }
}

val SettingsRepository.lastUpdateCheckTimestampFlow: Flow<Long> get() = context.dataStore.data
    .map { preferences -> preferences[LAST_UPDATE_CHECK_TIMESTAMP] ?: 0L }

suspend fun SettingsRepository.updateLastUpdateCheckTimestamp(timestamp: Long) {
    context.dataStore.edit { preferences -> preferences[LAST_UPDATE_CHECK_TIMESTAMP] = timestamp }
}

val SettingsRepository.albumsExpandedPinnedFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences -> preferences[ALBUMS_EXPANDED_PINNED] ?: true }

val SettingsRepository.albumsExpandedMoreFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences -> preferences[ALBUMS_EXPANDED_MORE] ?: true }

val SettingsRepository.albumsExpandedPeopleFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences -> preferences[ALBUMS_EXPANDED_PEOPLE] ?: true }

val SettingsRepository.albumsExpandedPlacesFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences -> preferences[ALBUMS_EXPANDED_PLACES] ?: true }

val SettingsRepository.albumsExpandedMediaTypesFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences -> preferences[ALBUMS_EXPANDED_MEDIA_TYPES] ?: true }

val SettingsRepository.albumsExpandedDocumentsFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences -> preferences[ALBUMS_EXPANDED_DOCUMENTS] ?: true }

val SettingsRepository.albumsExpandedUtilitiesFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences -> preferences[ALBUMS_EXPANDED_UTILITIES] ?: true }

suspend fun SettingsRepository.updateAlbumsExpandedPinned(expanded: Boolean) {
    context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_PINNED] = expanded }
}

suspend fun SettingsRepository.updateAlbumsExpandedMore(expanded: Boolean) {
    context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_MORE] = expanded }
}

suspend fun SettingsRepository.updateAlbumsExpandedPeople(expanded: Boolean) {
    context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_PEOPLE] = expanded }
}

suspend fun SettingsRepository.updateAlbumsExpandedPlaces(expanded: Boolean) {
    context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_PLACES] = expanded }
}

suspend fun SettingsRepository.updateAlbumsExpandedMediaTypes(expanded: Boolean) {
    context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_MEDIA_TYPES] = expanded }
}

suspend fun SettingsRepository.updateAlbumsExpandedDocuments(expanded: Boolean) {
    context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_DOCUMENTS] = expanded }
}

suspend fun SettingsRepository.updateAlbumsExpandedUtilities(expanded: Boolean) {
    context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_UTILITIES] = expanded }
}

val SettingsRepository.docClassifierVersionFlow: Flow<Int> get() = context.dataStore.data
    .map { preferences -> preferences[DOC_CLASSIFIER_VERSION] ?: 0 }

suspend fun SettingsRepository.updateDocClassifierVersion(version: Int) {
    context.dataStore.edit { preferences -> preferences[DOC_CLASSIFIER_VERSION] = version }
}

val SettingsRepository.viewerBlurEffectFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences ->
        preferences[VIEWER_BLUR_EFFECT] ?: false
    }

suspend fun SettingsRepository.updateViewerBlurEffect(enabled: Boolean) {
    context.dataStore.edit { preferences ->
        preferences[VIEWER_BLUR_EFFECT] = enabled
    }
}

val SettingsRepository.viewerDynamicColorFlow: Flow<Boolean> get() = flowOf(false)

suspend fun SettingsRepository.updateViewerDynamicColor(enabled: Boolean) {
    context.dataStore.edit { preferences ->
        preferences[VIEWER_DYNAMIC_COLOR] = enabled
    }
}

val SettingsRepository.viewerFilmstripEnabledFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences ->
        preferences[VIEWER_FILMSTRIP_ENABLED] ?: false
    }

suspend fun SettingsRepository.updateViewerFilmstripEnabled(enabled: Boolean) {
    context.dataStore.edit { preferences ->
        preferences[VIEWER_FILMSTRIP_ENABLED] = enabled
    }
}

val SettingsRepository.viewerZoomMinimapEnabledFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences ->
        preferences[VIEWER_ZOOM_MINIMAP_ENABLED] ?: true
    }

suspend fun SettingsRepository.updateViewerZoomMinimapEnabled(enabled: Boolean) {
    context.dataStore.edit { preferences ->
        preferences[VIEWER_ZOOM_MINIMAP_ENABLED] = enabled
    }
}

val SettingsRepository.viewerTextSelectionEnabledFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences ->
        preferences[VIEWER_TEXT_SELECTION_ENABLED] ?: true
    }

suspend fun SettingsRepository.updateViewerTextSelectionEnabled(enabled: Boolean) {
    context.dataStore.edit { preferences ->
        preferences[VIEWER_TEXT_SELECTION_ENABLED] = enabled
    }
}

val SettingsRepository.hdrDisplayEnabledFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences ->
        preferences[HDR_DISPLAY_ENABLED] ?: true
    }

suspend fun SettingsRepository.updateHdrDisplayEnabled(enabled: Boolean) {
    context.dataStore.edit { preferences ->
        preferences[HDR_DISPLAY_ENABLED] = enabled
    }
}

val SettingsRepository.albumCustomCoversFlow: Flow<Map<String, String>> get() = context.dataStore.data
    .map { preferences ->
        val str = preferences[ALBUM_CUSTOM_COVERS] ?: ""
        if (str.isBlank()) emptyMap()
        else str.split("|||")
            .filter { it.contains("==>") }
            .associate { pair ->
                val idx = pair.indexOf("==>")
                pair.substring(0, idx) to pair.substring(idx + 3)
            }
    }

suspend fun SettingsRepository.setAlbumCustomCover(bucketName: String, uriString: String) {
    context.dataStore.edit { preferences ->
        val current = (preferences[ALBUM_CUSTOM_COVERS] ?: "")
            .split("|||")
            .filter { it.contains("==>") }
            .associate { pair ->
                val idx = pair.indexOf("==>")
                pair.substring(0, idx) to pair.substring(idx + 3)
            }.toMutableMap()
        current[bucketName] = uriString
        preferences[ALBUM_CUSTOM_COVERS] = current.entries.joinToString("|||") { (k, v) -> "$k==>$v" }
    }
}

suspend fun SettingsRepository.removeAlbumCustomCover(bucketName: String) {
    context.dataStore.edit { preferences ->
        val current = (preferences[ALBUM_CUSTOM_COVERS] ?: "")
            .split("|||")
            .filter { it.contains("==>") }
            .associate { pair ->
                val idx = pair.indexOf("==>")
                pair.substring(0, idx) to pair.substring(idx + 3)
            }.toMutableMap()
        if (current.remove(bucketName) != null) {
            preferences[ALBUM_CUSTOM_COVERS] = current.entries.joinToString("|||") { (k, v) -> "$k==>$v" }
        }
    }
}

// ── Album Custom Shapes ──
// Stored as "bucketName==>shapeId|||..."
val SettingsRepository.albumCustomShapesFlow: Flow<Map<String, String>> get() = context.dataStore.data
    .map { preferences ->
        val str = preferences[ALBUM_CUSTOM_SHAPES] ?: ""
        if (str.isBlank()) emptyMap()
        else str.split("|||")
            .filter { it.contains("==>") }
            .associate { pair ->
                val idx = pair.indexOf("==>")
                pair.substring(0, idx) to pair.substring(idx + 3)
            }
    }

suspend fun SettingsRepository.setAlbumCustomShape(bucketName: String, shapeId: String) {
    context.dataStore.edit { preferences ->
        val current = (preferences[ALBUM_CUSTOM_SHAPES] ?: "")
            .split("|||")
            .filter { it.contains("==>") }
            .associate { pair ->
                val idx = pair.indexOf("==>")
                pair.substring(0, idx) to pair.substring(idx + 3)
            }.toMutableMap()
        current[bucketName] = shapeId
        preferences[ALBUM_CUSTOM_SHAPES] = current.entries.joinToString("|||") { (k, v) -> "$k==>$v" }
    }
}

suspend fun SettingsRepository.removeAlbumCustomShape(bucketName: String) {
    context.dataStore.edit { preferences ->
        val current = (preferences[ALBUM_CUSTOM_SHAPES] ?: "")
            .split("|||")
            .filter { it.contains("==>") }
            .associate { pair ->
                val idx = pair.indexOf("==>")
                pair.substring(0, idx) to pair.substring(idx + 3)
            }.toMutableMap()
        if (current.remove(bucketName) != null) {
            preferences[ALBUM_CUSTOM_SHAPES] = current.entries.joinToString("|||") { (k, v) -> "$k==>$v" }
        }
    }
}

val SettingsRepository.showAlbumSizeFlow: Flow<Boolean> get() = context.dataStore.data
    .map { preferences ->
        preferences[SHOW_ALBUM_SIZE] ?: true
    }

suspend fun SettingsRepository.updateShowAlbumSize(show: Boolean) {
    context.dataStore.edit { preferences ->
        preferences[SHOW_ALBUM_SIZE] = show
    }
}

suspend fun SettingsRepository.updateStoryMusicMuted(muted: Boolean) {
    context.dataStore.edit { preferences ->
        preferences[STORY_MUSIC_MUTED] = muted
    }
}

val SettingsRepository.recentSearchesFlow: Flow<List<String>> get() = context.dataStore.data
    .map { preferences ->
        val str = preferences[RECENT_SEARCHES] ?: ""
        if (str.isBlank()) emptyList()
        else str.split("|||")
    }

suspend fun SettingsRepository.addRecentSearch(query: String) {
    if (query.isBlank()) return
    context.dataStore.edit { preferences ->
        val current = (preferences[RECENT_SEARCHES] ?: "").split("|||").filter { it.isNotBlank() }.toMutableList()
        current.remove(query)
        current.add(0, query)
        if (current.size > 5) {
            current.subList(5, current.size).clear()
        }
        preferences[RECENT_SEARCHES] = current.joinToString("|||")
    }
}

suspend fun SettingsRepository.removeRecentSearch(query: String) {
    if (query.isBlank()) return
    context.dataStore.edit { preferences ->
        val current = (preferences[RECENT_SEARCHES] ?: "").split("|||").filter { it.isNotBlank() }.toMutableList()
        current.remove(query)
        preferences[RECENT_SEARCHES] = current.joinToString("|||")
    }
}

suspend fun SettingsRepository.clearRecentSearches() {
    context.dataStore.edit { preferences ->
        preferences[RECENT_SEARCHES] = ""
    }
}

// ── Advanced Theming Updaters ──

val SettingsRepository.motionStyleFlow: Flow<String> get() = context.dataStore.data
    .map { it[MOTION_STYLE] ?: "expressive" }

suspend fun SettingsRepository.updateMotionStyle(style: String) {
    context.dataStore.edit { it[MOTION_STYLE] = style }
}
