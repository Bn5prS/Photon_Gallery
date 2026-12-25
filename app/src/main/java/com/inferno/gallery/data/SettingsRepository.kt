package com.inferno.gallery.data

import com.inferno.gallery.data.ai.AiFeatureFolderRule
import com.inferno.gallery.data.ai.AiFolderScopeMode
import com.inferno.gallery.data.ai.AiIndexingFeature
import com.inferno.gallery.data.ai.AiIndexingFolderConfig
import com.inferno.gallery.data.model.ExifStripAction
import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

enum class DockStyle { PILL, FULL_WIDTH }
enum class DockPosition { BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT }
enum class PillLabelMode { ICONS_ONLY, ACTIVE_LABEL, ALL_LABELS }
enum class TimelineLayoutMode { STANDARD_GRID, EDITORIAL_MOSAIC }
enum class AlbumLayoutMode { GRID, LIST }
enum class AiIndexingSchedule { ANYTIME, CHARGING_ONLY, AT_NIGHT }
enum class MemoriesCarouselStyle(val id: String) {
    STORIES("stories"),
    SPOTLIGHT("spotlight");

    companion object {
        fun fromId(id: String?): MemoriesCarouselStyle = when (id) {
            "stories", "compact" -> STORIES
            "spotlight", "peek" -> SPOTLIGHT
            else -> SPOTLIGHT
        }
    }
}

enum class PinnedAlbumsStyle(val id: String) {
    DEFAULT("default"),
    PORTRAIT("portrait"),
    SPOTLIGHT("spotlight");

    companion object {
        fun fromId(id: String?): PinnedAlbumsStyle = when (id) {
            "portrait", "vertical" -> PORTRAIT
            "spotlight", "horizontal" -> SPOTLIGHT
            else -> DEFAULT
        }
    }
}

enum class SmartSearchBackend(val id: String) {
    MOBILECLIP2("mobileclip2"),
    EMBEDDING_GEMMA2("embedding_gemma2");

    companion object {
        fun fromId(id: String?): SmartSearchBackend = MOBILECLIP2
    }
}

val Context.dataStore by preferencesDataStore(name = "user_settings")

class SettingsRepository private constructor(private val context: Context) {
    sealed interface TypedSettingValue {
        data class BoolVal(val value: Boolean) : TypedSettingValue
        data class IntVal(val value: Int) : TypedSettingValue
        data class LongVal(val value: Long) : TypedSettingValue
        data class FloatVal(val value: Float) : TypedSettingValue
        data class StringVal(val value: String) : TypedSettingValue
        data class StringSetVal(val value: Set<String>) : TypedSettingValue
    }

    companion object {
        @Volatile
        private var INSTANCE: SettingsRepository? = null

        fun getInstance(context: Context): SettingsRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SettingsRepository(context.applicationContext).also { INSTANCE = it }
            }
        }

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VIEW_MODE = stringPreferencesKey("view_mode")
        val TIMELINE_GROUP_BY = stringPreferencesKey("timeline_group_by")
        val TIMELINE_LAYOUT_MODE = stringPreferencesKey("timeline_layout_mode")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val ALBUM_SORT_ORDER = stringPreferencesKey("album_sort_order")
        val ALBUM_LAYOUT_MODE = stringPreferencesKey("album_layout_mode")
        val PINNED_ALBUMS_STYLE = stringPreferencesKey("pinned_albums_style")
        val DOCK_STYLE = stringPreferencesKey("dock_style")
        val DOCK_POSITION = stringPreferencesKey("dock_position")
        val SHOW_VIDEOS_IN_DOCK = booleanPreferencesKey("show_videos_in_dock")
        val SHOW_PILL_LABELS = booleanPreferencesKey("show_pill_labels")
        val PILL_LABEL_MODE = stringPreferencesKey("pill_label_mode")
        val DEFAULT_STARTUP_TAB = stringPreferencesKey("default_startup_tab")
        val VALID_STARTUP_TABS = setOf("photos", "videos", "albums", "collections")
        val VIEWER_TOOLBAR_ACTIONS = stringPreferencesKey("viewer_toolbar_actions")
        val SELECTION_DOCK_ACTIONS = stringPreferencesKey("selection_dock_actions")
        val USE_MATERIAL_YOU = booleanPreferencesKey("use_material_you")
        val USE_AMOLED_BLACK = booleanPreferencesKey("use_amoled_black")
        val GRID_AUTO_PLAY = booleanPreferencesKey("grid_auto_play")
        val SELECTED_FILTER_INDEX = androidx.datastore.preferences.core.intPreferencesKey("selected_filter_index")
        val GRID_CELLS_COUNT = androidx.datastore.preferences.core.intPreferencesKey("grid_cells_count")
        val THUMBNAIL_CORNER_RADIUS = floatPreferencesKey("thumbnail_corner_radius")
        val USE_FULL_SCREEN = booleanPreferencesKey("use_full_screen")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ONBOARDING_V210_COMPLETED = booleanPreferencesKey("onboarding_v210_completed")
        val STRIP_METADATA_ON_SHARE = booleanPreferencesKey("strip_metadata_on_share")
        val PREF_EXIF_STRIP_ACTION = stringPreferencesKey("pref_exif_strip_action")
        val SMART_SEARCH_AUTO_INDEX = booleanPreferencesKey("smart_search_auto_index")
        val FACE_RECOGNITION_ENABLED = booleanPreferencesKey("face_recognition_enabled")
        val FACE_AUTO_INDEX = booleanPreferencesKey("face_auto_index")
        val FACE_SCAN_VIDEOS_ENABLED = booleanPreferencesKey("face_scan_videos_enabled")
        val PARALLEL_SCANNING_ENABLED = booleanPreferencesKey("parallel_scanning_enabled")
        val USE_SYSTEM_FONT = booleanPreferencesKey("use_system_font")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val TYPOGRAPHY_STYLE = stringPreferencesKey("typography_style")
        val SECURE_RECENTS_ENABLED = booleanPreferencesKey("secure_recents_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val HAPTICS_STRENGTH = floatPreferencesKey("haptics_strength")

        val CONFIRM_DELETE_ENABLED = booleanPreferencesKey("confirm_delete_enabled")
        val AUTOPLAY_WITH_SOUND_ENABLED = booleanPreferencesKey("autoplay_with_sound_enabled")
        val AUTO_LOOP_VIDEOS_ENABLED = booleanPreferencesKey("auto_loop_videos_enabled")
        val AUTO_CLEAN_TRASH_ENABLED = booleanPreferencesKey("auto_clean_trash_enabled")
        val AUTO_CLEAN_TRASH_DAYS = androidx.datastore.preferences.core.intPreferencesKey("auto_clean_trash_days")
        val MAX_BRIGHTNESS_ENABLED = booleanPreferencesKey("max_brightness_enabled")
        

        val EXCLUDED_FOLDERS = stringPreferencesKey("excluded_folders")
        val EXCLUDED_PATH_RULES = stringPreferencesKey("excluded_path_rules")
        val MEMORIES_EXCLUDED_FOLDERS = stringPreferencesKey("memories_excluded_folders")
        val AI_RESPECT_GALLERY_EXCLUDED = booleanPreferencesKey("ai_respect_gallery_excluded")
        val AI_SMART_FOLDER_MODE = stringPreferencesKey("ai_smart_folder_mode")
        val AI_SMART_EXCLUDED_FOLDERS = stringSetPreferencesKey("ai_smart_excluded_folders")
        val AI_SMART_INCLUDED_FOLDERS = stringSetPreferencesKey("ai_smart_included_folders")
        val AI_FACE_FOLDER_MODE = stringPreferencesKey("ai_face_folder_mode")
        val AI_FACE_EXCLUDED_FOLDERS = stringSetPreferencesKey("ai_face_excluded_folders")
        val AI_FACE_INCLUDED_FOLDERS = stringSetPreferencesKey("ai_face_included_folders")
        val AI_OCR_FOLDER_MODE = stringPreferencesKey("ai_ocr_folder_mode")
        val AI_OCR_EXCLUDED_FOLDERS = stringSetPreferencesKey("ai_ocr_excluded_folders")
        val AI_OCR_INCLUDED_FOLDERS = stringSetPreferencesKey("ai_ocr_included_folders")

        private data class AiFeatureKeys(
            val modeKey: androidx.datastore.preferences.core.Preferences.Key<String>,
            val excludedKey: androidx.datastore.preferences.core.Preferences.Key<Set<String>>,
            val includedKey: androidx.datastore.preferences.core.Preferences.Key<Set<String>>
        )

        private val AI_FEATURE_KEYS = mapOf(
            AiIndexingFeature.SMART_SEARCH to AiFeatureKeys(AI_SMART_FOLDER_MODE, AI_SMART_EXCLUDED_FOLDERS, AI_SMART_INCLUDED_FOLDERS),
            AiIndexingFeature.FACE_RECOGNITION to AiFeatureKeys(AI_FACE_FOLDER_MODE, AI_FACE_EXCLUDED_FOLDERS, AI_FACE_INCLUDED_FOLDERS),
            AiIndexingFeature.OCR_TEXT to AiFeatureKeys(AI_OCR_FOLDER_MODE, AI_OCR_EXCLUDED_FOLDERS, AI_OCR_INCLUDED_FOLDERS)
        )
        val AI_INDEXING_SCHEDULE = stringPreferencesKey("ai_indexing_schedule")
        val HDR_DISPLAY_ENABLED = booleanPreferencesKey("hdr_display_enabled")
        const val MAX_PINNED_FOLDERS = 15
        val PINNED_FOLDERS = stringPreferencesKey("pinned_folders")
        val PINNED_FOLDERS_ORDER = stringPreferencesKey("pinned_folders_order")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        val SHOW_HIDDEN_ALBUMS = booleanPreferencesKey("show_hidden_albums")
        val SHOW_EMPTY_ALBUMS = booleanPreferencesKey("show_empty_albums")
        val VIEWER_BLUR_EFFECT = booleanPreferencesKey("viewer_blur_effect")
        val VIEWER_DYNAMIC_COLOR = booleanPreferencesKey("viewer_dynamic_color")
        val VIEWER_FILMSTRIP_ENABLED = booleanPreferencesKey("viewer_filmstrip_enabled")
        val VIEWER_ZOOM_MINIMAP_ENABLED = booleanPreferencesKey("viewer_zoom_minimap_enabled")
        val VIEWER_TEXT_SELECTION_ENABLED = booleanPreferencesKey("viewer_text_selection_enabled")
        val VIEWER_SUBJECT_CUTOUT_ENABLED = booleanPreferencesKey("viewer_subject_cutout_enabled")
        val SMART_SEARCH_BACKEND = stringPreferencesKey("smart_search_backend")
        val ALBUM_CUSTOM_COVERS = stringPreferencesKey("album_custom_covers")
        val ALBUM_CUSTOM_SHAPES = stringPreferencesKey("album_custom_shapes")
        val SHOW_ALBUM_SIZE = booleanPreferencesKey("show_album_size")
        val MERGE_DUPLICATE_ALBUMS = booleanPreferencesKey("merge_duplicate_albums")
        val OCR_INDEXING_ENABLED = booleanPreferencesKey("ocr_indexing_enabled")
        val STORY_MUSIC_MUTED = booleanPreferencesKey("story_music_muted")
        val SHOW_MEMORIES = booleanPreferencesKey("show_memories")
        val MEMORIES_DISMISSED = booleanPreferencesKey("memories_dismissed")
        val MEMORIES_CAROUSEL_STYLE = stringPreferencesKey("memories_carousel_style")
        val PHOTO_STACKS_ENABLED = booleanPreferencesKey("photo_stacks_enabled")
        val PHOTO_STACK_BEST_OVERRIDES = stringPreferencesKey("photo_stack_best_overrides")
        val PHOTO_STACK_UNSTACKED_IDS = stringSetPreferencesKey("photo_stack_unstacked_ids")
        val PHOTO_STACK_MANUAL_GROUPS = stringPreferencesKey("photo_stack_manual_groups")
        val PEOPLE_MERGE_CARD_DISMISSED = booleanPreferencesKey("people_merge_card_dismissed")
        val PEOPLE_GRID_CELLS_COUNT = intPreferencesKey("people_grid_cells_count")
        val PERSON_DETAIL_GRID_CELLS_COUNT = intPreferencesKey("person_detail_grid_cells_count")
        val ALBUMS_GRID_CELLS_COUNT = intPreferencesKey("albums_grid_cells_count")
        val PINNED_PEOPLE_ORDER = stringPreferencesKey("pinned_people_order")

        val ALBUMS_EXPANDED_PINNED = booleanPreferencesKey("albums_expanded_pinned")
        val ALBUMS_EXPANDED_MORE = booleanPreferencesKey("albums_expanded_more")
        val ALBUMS_EXPANDED_PEOPLE = booleanPreferencesKey("albums_expanded_people")
        val ALBUMS_EXPANDED_PLACES = booleanPreferencesKey("albums_expanded_places")
        val ALBUMS_EXPANDED_MEDIA_TYPES = booleanPreferencesKey("albums_expanded_media_types")
        val ALBUMS_EXPANDED_DOCUMENTS = booleanPreferencesKey("albums_expanded_documents")
        val ALBUMS_EXPANDED_UTILITIES = booleanPreferencesKey("albums_expanded_utilities")
        val DOC_CLASSIFIER_VERSION = intPreferencesKey("doc_classifier_version")

        // Theme Customization
        val APP_SEED_COLOR = intPreferencesKey("app_seed_color")
        val THEME_PALETTE_STYLE = stringPreferencesKey("theme_palette_style")
        val THEME_CONTRAST_LEVEL = floatPreferencesKey("theme_contrast_level")
        val INVERT_THEME_COLORS = booleanPreferencesKey("invert_theme_colors")

        // Advanced Theming (MaterialKolor)
        val COLOR_PRESET_NAME = stringPreferencesKey("color_preset_name")          // "Material You" | "Lavender Dream" | "Custom" etc.
        val SECONDARY_COLOR_OVERRIDE = intPreferencesKey("secondary_color_override") // -1 = auto (derived from seed)
        val TERTIARY_COLOR_OVERRIDE = intPreferencesKey("tertiary_color_override")   // -1 = auto (derived from seed)
        val CONTRAST_PRESET = stringPreferencesKey("contrast_preset")               // "Reduced" | "Default" | "Medium" | "High"
        val ANIMATE_THEME_TRANSITIONS = booleanPreferencesKey("animate_theme_transitions")
        val MOTION_STYLE = stringPreferencesKey("motion_style")

        // Auto Updates
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val LAST_UPDATE_CHECK_TIMESTAMP = androidx.datastore.preferences.core.longPreferencesKey("last_update_check_timestamp")

        // Migration flags
        val THEME_DEFAULT_MIGRATED_V210 = booleanPreferencesKey("theme_default_migrated_v210")
        val OCR_MIGRATION_PROMPT_SHOWN = booleanPreferencesKey("ocr_migration_prompt_shown")

        // App Lock
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_BIOMETRIC_ENABLED = booleanPreferencesKey("app_lock_biometric_enabled")
        val APP_LOCK_TIMEOUT_SECONDS = intPreferencesKey("app_lock_timeout_seconds")

        // One-time Feature Discovery Tips
        const val TIP_ALBUMS_CUSTOMIZE = "tip_albums_customize"
        const val TIP_PEOPLE_COVER = "tip_people_cover"
        const val TIP_MOTION_PHOTO = "tip_motion_photo"
        const val TIP_MARKUP_GESTURES = "tip_markup_gestures"
        const val TIP_SEARCH_OFFLINE_AI = "tip_search_offline_ai"

        val EXCLUDED_BACKUP_KEYS = setOf(
            ONBOARDING_COMPLETED.name,
            ONBOARDING_V210_COMPLETED.name,
            LAST_UPDATE_CHECK_TIMESTAMP.name,
            DOC_CLASSIFIER_VERSION.name,
            THEME_DEFAULT_MIGRATED_V210.name,
            APP_LOCK_ENABLED.name
        )

        fun sanitizeStartupTab(tab: String?, showVideosInDock: Boolean = true): String {
            val normalized = tab?.trim()?.lowercase() ?: "photos"
            if (normalized !in VALID_STARTUP_TABS) return "photos"
            if (normalized == "videos" && !showVideosInDock) return "photos"
            return normalized
        }

        fun encodeSettingsMapToJson(entries: Map<String, Any?>, exportedAtMs: Long = System.currentTimeMillis()): String {
            val settingsObj = JSONObject()
            for ((key, rawVal) in entries.entries.sortedBy { it.key }) {
                if (key in EXCLUDED_BACKUP_KEYS || rawVal == null) continue
                val itemObj = when (rawVal) {
                    is Boolean -> JSONObject().put("type", "boolean").put("value", rawVal)
                    is Int -> JSONObject().put("type", "int").put("value", rawVal)
                    is Long -> JSONObject().put("type", "long").put("value", rawVal)
                    is Float -> JSONObject().put("type", "float").put("value", rawVal.toDouble())
                    is Double -> JSONObject().put("type", "float").put("value", rawVal)
                    is String -> JSONObject().put("type", "string").put("value", rawVal)
                    is Set<*> -> {
                        val arr = JSONArray()
                        rawVal.filterIsInstance<String>().sorted().forEach { arr.put(it) }
                        JSONObject().put("type", "string_set").put("value", arr)
                    }
                    else -> null
                }
                if (itemObj != null) {
                    settingsObj.put(key, itemObj)
                }
            }
            return JSONObject()
                .put("schemaVersion", 1)
                .put("app", "PhotonGallery")
                .put("exportedAt", exportedAtMs)
                .put("settings", settingsObj)
                .toString(2)
        }

        fun decodeSettingsJsonToTypedMap(jsonString: String): Map<String, TypedSettingValue> {
            val root = try {
                JSONObject(jsonString)
            } catch (e: Exception) {
                throw IllegalArgumentException("Invalid JSON backup file", e)
            }
            if (root.optString("app") != "PhotonGallery" || !root.has("settings")) {
                throw IllegalArgumentException("Not a valid Photon Gallery settings backup file")
            }
            val settingsObj = root.getJSONObject("settings")
            val result = LinkedHashMap<String, TypedSettingValue>()
            val keys = settingsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key in EXCLUDED_BACKUP_KEYS) continue
                val itemObj = settingsObj.optJSONObject(key) ?: continue
                when (itemObj.optString("type")) {
                    "boolean" -> if (itemObj.has("value")) result[key] = TypedSettingValue.BoolVal(itemObj.getBoolean("value"))
                    "int" -> if (itemObj.has("value")) result[key] = TypedSettingValue.IntVal(itemObj.getInt("value"))
                    "long" -> if (itemObj.has("value")) result[key] = TypedSettingValue.LongVal(itemObj.getLong("value"))
                    "float" -> if (itemObj.has("value")) result[key] = TypedSettingValue.FloatVal(itemObj.getDouble("value").toFloat())
                    "string" -> if (itemObj.has("value")) result[key] = TypedSettingValue.StringVal(itemObj.getString("value"))
                    "string_set" -> {
                        val arr = itemObj.optJSONArray("value")
                        if (arr != null) {
                            val set = LinkedHashSet<String>(arr.length())
                            for (i in 0 until arr.length()) {
                                set.add(arr.optString(i))
                            }
                            result[key] = TypedSettingValue.StringSetVal(set)
                        }
                    }
                }
            }
            return result
        }
    }

    fun isTipDismissed(tipKey: String): Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[booleanPreferencesKey(tipKey)] ?: false }

    suspend fun dismissTip(tipKey: String) {
        context.dataStore.edit { preferences ->
            preferences[booleanPreferencesKey(tipKey)] = true
        }
    }

    val tipAlbumsCustomizeDismissedFlow: Flow<Boolean> = isTipDismissed(TIP_ALBUMS_CUSTOMIZE)
    val tipPeopleCoverDismissedFlow: Flow<Boolean> = isTipDismissed(TIP_PEOPLE_COVER)
    val tipMotionPhotoDismissedFlow: Flow<Boolean> = isTipDismissed(TIP_MOTION_PHOTO)
    val tipMarkupGesturesDismissedFlow: Flow<Boolean> = isTipDismissed(TIP_MARKUP_GESTURES)
    val searchAiBannerDismissedFlow: Flow<Boolean> = isTipDismissed(TIP_SEARCH_OFFLINE_AI)

    val autoCheckUpdatesFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[AUTO_CHECK_UPDATES] ?: true }

    suspend fun updateAutoCheckUpdates(enabled: Boolean) {
        context.dataStore.edit { preferences -> preferences[AUTO_CHECK_UPDATES] = enabled }
    }

    val lastUpdateCheckTimestampFlow: Flow<Long> = context.dataStore.data
        .map { preferences -> preferences[LAST_UPDATE_CHECK_TIMESTAMP] ?: 0L }

    suspend fun updateLastUpdateCheckTimestamp(timestamp: Long) {
        context.dataStore.edit { preferences -> preferences[LAST_UPDATE_CHECK_TIMESTAMP] = timestamp }
    }

    val albumsExpandedPinnedFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[ALBUMS_EXPANDED_PINNED] ?: true }

    val albumsExpandedMoreFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[ALBUMS_EXPANDED_MORE] ?: true }

    val albumsExpandedPeopleFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[ALBUMS_EXPANDED_PEOPLE] ?: true }

    val albumsExpandedPlacesFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[ALBUMS_EXPANDED_PLACES] ?: true }

    val albumsExpandedMediaTypesFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[ALBUMS_EXPANDED_MEDIA_TYPES] ?: true }

    val albumsExpandedDocumentsFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[ALBUMS_EXPANDED_DOCUMENTS] ?: true }

    val albumsExpandedUtilitiesFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[ALBUMS_EXPANDED_UTILITIES] ?: true }

    suspend fun updateAlbumsExpandedPinned(expanded: Boolean) {
        context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_PINNED] = expanded }
    }

    suspend fun updateAlbumsExpandedMore(expanded: Boolean) {
        context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_MORE] = expanded }
    }

    suspend fun updateAlbumsExpandedPeople(expanded: Boolean) {
        context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_PEOPLE] = expanded }
    }

    suspend fun updateAlbumsExpandedPlaces(expanded: Boolean) {
        context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_PLACES] = expanded }
    }

    suspend fun updateAlbumsExpandedMediaTypes(expanded: Boolean) {
        context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_MEDIA_TYPES] = expanded }
    }

    suspend fun updateAlbumsExpandedDocuments(expanded: Boolean) {
        context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_DOCUMENTS] = expanded }
    }

    suspend fun updateAlbumsExpandedUtilities(expanded: Boolean) {
        context.dataStore.edit { preferences -> preferences[ALBUMS_EXPANDED_UTILITIES] = expanded }
    }

    val docClassifierVersionFlow: Flow<Int> = context.dataStore.data
        .map { preferences -> preferences[DOC_CLASSIFIER_VERSION] ?: 0 }

    suspend fun updateDocClassifierVersion(version: Int) {
        context.dataStore.edit { preferences -> preferences[DOC_CLASSIFIER_VERSION] = version }
    }


    val themeModeFlow: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[THEME_MODE] ?: "DARK"
        }

    val viewModeFlow: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[VIEW_MODE] ?: "Grouped"
        }

    val timelineGroupByFlow: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[TIMELINE_GROUP_BY] ?: "Day"
        }

    val sortOrderFlow: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[SORT_ORDER] ?: "NewToOld"
        }

    val albumSortOrderFlow: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[ALBUM_SORT_ORDER] ?: "NameAsc"
        }

    val albumLayoutModeFlow: Flow<AlbumLayoutMode> = context.dataStore.data
        .map { preferences ->
            when (preferences[ALBUM_LAYOUT_MODE]) {
                AlbumLayoutMode.LIST.name -> AlbumLayoutMode.LIST
                else -> AlbumLayoutMode.GRID
            }
        }

    val dockStyleFlow: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[DOCK_STYLE] ?: DockStyle.PILL.name
        }

    val dockPositionFlow: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[DOCK_POSITION] ?: DockPosition.BOTTOM_CENTER.name
        }

    val showVideosInDockFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SHOW_VIDEOS_IN_DOCK] ?: false
        }

    val showPillLabelsFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SHOW_PILL_LABELS] ?: false
        }

    val pillLabelModeFlow: Flow<PillLabelMode> = context.dataStore.data
        .map { preferences ->
            val raw = preferences[PILL_LABEL_MODE]
            if (raw != null) {
                try {
                    PillLabelMode.valueOf(raw)
                } catch (_: IllegalArgumentException) {
                    PillLabelMode.ICONS_ONLY
                }
            } else if (preferences[SHOW_PILL_LABELS] == true) {
                PillLabelMode.ALL_LABELS
            } else {
                PillLabelMode.ICONS_ONLY
            }
        }

    val viewerToolbarActionsFlow: Flow<List<String>> = context.dataStore.data
        .map { preferences ->
            val raw = preferences[VIEWER_TOOLBAR_ACTIONS]
            if (raw.isNullOrBlank()) {
                com.inferno.gallery.ui.model.ViewerToolbarAction.DEFAULTS
            } else {
                val list = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                com.inferno.gallery.ui.model.ViewerToolbarAction.sanitize(list)
            }
        }

    val selectionDockActionsFlow: Flow<List<String>> = context.dataStore.data
        .map { preferences ->
            val raw = preferences[SELECTION_DOCK_ACTIONS]
            if (raw.isNullOrBlank()) {
                com.inferno.gallery.ui.model.SelectionDockAction.DEFAULTS
            } else {
                val list = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                com.inferno.gallery.ui.model.SelectionDockAction.sanitize(list)
            }
        }

    val useMaterialYouFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[USE_MATERIAL_YOU] ?: (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        }

    val useAmoledBlackFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[USE_AMOLED_BLACK] ?: true
        }

    val appSeedColorFlow: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[APP_SEED_COLOR] ?: 0xFF6750A4.toInt() // Default M3 Purple
        }

    val themePaletteStyleFlow: Flow<String> = context.dataStore.data
        .map { preferences ->
            val stored = preferences[THEME_PALETTE_STYLE]
            if (stored == null || stored.equals("Expressive", ignoreCase = true)) {
                "TonalSpot"
            } else {
                stored
            }
        }

    val themeContrastLevelFlow: Flow<Float> = context.dataStore.data
        .map { preferences ->
            preferences[THEME_CONTRAST_LEVEL] ?: 0f
        }

    val invertThemeColorsFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[INVERT_THEME_COLORS] ?: false
        }

    // ── Advanced Theming Flows ──
    val colorPresetNameFlow: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[COLOR_PRESET_NAME] ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "dynamic" else "default_blue"
        }

    val secondaryColorOverrideFlow: Flow<Int> = context.dataStore.data
        .map { it[SECONDARY_COLOR_OVERRIDE] ?: -1 }

    val tertiaryColorOverrideFlow: Flow<Int> = context.dataStore.data
        .map { it[TERTIARY_COLOR_OVERRIDE] ?: -1 }

    val contrastPresetFlow: Flow<String> = context.dataStore.data
        .map { it[CONTRAST_PRESET] ?: "Default" }

    val animateThemeTransitionsFlow: Flow<Boolean> = context.dataStore.data
        .map { it[ANIMATE_THEME_TRANSITIONS] ?: true }

    val smartSearchAutoIndexFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SMART_SEARCH_AUTO_INDEX] ?: true
        }

    val faceAutoIndexFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[FACE_AUTO_INDEX] ?: true
        }

    val faceScanVideosEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[FACE_SCAN_VIDEOS_ENABLED] ?: false
        }

    /** Scans several photos at once, slowing down when the phone gets hot. Off: one photo at a time. */
    val parallelScanningEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PARALLEL_SCANNING_ENABLED] ?: false
        }

    val confirmDeleteEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[CONFIRM_DELETE_ENABLED] ?: true
        }

    val autoplayWithSoundEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[AUTOPLAY_WITH_SOUND_ENABLED] ?: true
        }

    val autoLoopVideosEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[AUTO_LOOP_VIDEOS_ENABLED] ?: false
        }

    val autoCleanTrashEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[AUTO_CLEAN_TRASH_ENABLED] ?: false
        }

    val autoCleanTrashDaysFlow: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[AUTO_CLEAN_TRASH_DAYS] ?: 30
        }


    val maxBrightnessEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[MAX_BRIGHTNESS_ENABLED] ?: false
        }

    val showMemoriesFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SHOW_MEMORIES] ?: false
        }

    suspend fun updateShowMemories(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SHOW_MEMORIES] = enabled
            if (enabled) {
                preferences[MEMORIES_DISMISSED] = false
            }
        }
    }

    val memoriesDismissedFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[MEMORIES_DISMISSED] ?: false
        }

    suspend fun updateMemoriesDismissed(dismissed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[MEMORIES_DISMISSED] = dismissed
        }
    }

    val memoriesCarouselStyleFlow: Flow<MemoriesCarouselStyle> = context.dataStore.data
        .map { preferences ->
            MemoriesCarouselStyle.fromId(preferences[MEMORIES_CAROUSEL_STYLE])
        }

    suspend fun updateMemoriesCarouselStyle(style: MemoriesCarouselStyle) {
        context.dataStore.edit { preferences ->
            preferences[MEMORIES_CAROUSEL_STYLE] = style.id
        }
    }

    val photoStacksEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PHOTO_STACKS_ENABLED] ?: true
        }

    suspend fun updatePhotoStacksEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PHOTO_STACKS_ENABLED] = enabled
        }
    }

    val photoStackBestOverridesFlow: Flow<Map<Long, Long>> = context.dataStore.data
        .map { preferences ->
            val raw = preferences[PHOTO_STACK_BEST_OVERRIDES] ?: return@map emptyMap()
            runCatching {
                val obj = JSONObject(raw)
                val out = HashMap<Long, Long>(obj.length())
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val id = key.toLongOrNull() ?: continue
                    out[id] = obj.optLong(key, 0L)
                }
                out
            }.getOrDefault(emptyMap())
        }

    suspend fun setPhotoStackBestShot(mediaId: Long, stackMemberIds: List<Long>) {
        context.dataStore.edit { preferences ->
            val current = runCatching {
                JSONObject(preferences[PHOTO_STACK_BEST_OVERRIDES] ?: "{}")
            }.getOrElse { JSONObject() }
            // Clear previous overrides within the same stack so only the chosen cover remains recorded
            for (memberId in stackMemberIds) {
                current.remove(memberId.toString())
            }
            current.put(mediaId.toString(), System.currentTimeMillis())
            preferences[PHOTO_STACK_BEST_OVERRIDES] = current.toString()
        }
    }

    val photoStackUnstackedIdsFlow: Flow<Set<Long>> = context.dataStore.data
        .map { preferences ->
            preferences[PHOTO_STACK_UNSTACKED_IDS]
                ?.mapNotNull { it.toLongOrNull() }
                ?.toSet()
                ?: emptySet()
        }

    val photoStackManualGroupsFlow: Flow<List<List<Long>>> = context.dataStore.data
        .map { preferences ->
            parseManualStackGroups(preferences[PHOTO_STACK_MANUAL_GROUPS])
        }

    private fun parseManualStackGroups(raw: String?): List<List<Long>> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val outer = JSONArray(raw)
            val result = ArrayList<List<Long>>(outer.length())
            for (i in 0 until outer.length()) {
                val arr = outer.optJSONArray(i) ?: continue
                val group = ArrayList<Long>(arr.length())
                for (j in 0 until arr.length()) {
                    val id = arr.optLong(j, -1L)
                    if (id >= 0L) group.add(id)
                }
                val distinct = group.distinct()
                if (distinct.size >= 2) result.add(distinct)
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun serializeManualStackGroups(groups: List<List<Long>>): String {
        val outer = JSONArray()
        for (group in groups) {
            if (group.size < 2) continue
            val inner = JSONArray()
            for (id in group) inner.put(id)
            outer.put(inner)
        }
        return outer.toString()
    }

    suspend fun unstackPhotos(memberIds: List<Long>) {
        if (memberIds.isEmpty()) return
        val idSet = memberIds.toSet()
        context.dataStore.edit { preferences ->
            val existingManual = parseManualStackGroups(preferences[PHOTO_STACK_MANUAL_GROUPS])
            if (existingManual.isNotEmpty()) {
                val prunedManual = existingManual
                    .map { group -> group.filter { it !in idSet } }
                    .filter { it.size >= 2 }
                preferences[PHOTO_STACK_MANUAL_GROUPS] = serializeManualStackGroups(prunedManual)
            }
            val updated = (preferences[PHOTO_STACK_UNSTACKED_IDS] ?: emptySet()).toMutableSet()
            for (id in idSet) {
                updated.add(id.toString())
            }
            preferences[PHOTO_STACK_UNSTACKED_IDS] = updated

            val existingOverrides = preferences[PHOTO_STACK_BEST_OVERRIDES]
            if (!existingOverrides.isNullOrBlank()) {
                val overrides = runCatching { JSONObject(existingOverrides) }.getOrNull()
                if (overrides != null) {
                    var changed = false
                    for (id in idSet) {
                        if (overrides.has(id.toString())) {
                            overrides.remove(id.toString())
                            changed = true
                        }
                    }
                    if (changed) {
                        preferences[PHOTO_STACK_BEST_OVERRIDES] = overrides.toString()
                    }
                }
            }
        }
    }

    /**
     * Detaches a single photo [mediaId] from its stack so it returns to the normal timeline
     * while preserving the remaining members as a stack (or dissolving if only 2 remained).
     */
    suspend fun removePhotoFromStack(mediaId: Long, stackMemberIds: List<Long>) {
        if (stackMemberIds.size <= 2) {
            unstackPhotos(stackMemberIds)
            return
        }
        context.dataStore.edit { preferences ->
            val existingManual = parseManualStackGroups(preferences[PHOTO_STACK_MANUAL_GROUPS])
            if (existingManual.isNotEmpty()) {
                val prunedManual = existingManual
                    .map { group -> group.filter { it != mediaId } }
                    .filter { it.size >= 2 }
                preferences[PHOTO_STACK_MANUAL_GROUPS] = serializeManualStackGroups(prunedManual)
            }
            val updated = (preferences[PHOTO_STACK_UNSTACKED_IDS] ?: emptySet()).toMutableSet()
            updated.add(mediaId.toString())
            preferences[PHOTO_STACK_UNSTACKED_IDS] = updated

            val existingOverrides = preferences[PHOTO_STACK_BEST_OVERRIDES]
            if (!existingOverrides.isNullOrBlank()) {
                val overrides = runCatching { JSONObject(existingOverrides) }.getOrNull()
                if (overrides != null && overrides.has(mediaId.toString())) {
                    overrides.remove(mediaId.toString())
                    preferences[PHOTO_STACK_BEST_OVERRIDES] = overrides.toString()
                }
            }
        }
    }

    suspend fun createManualStack(memberIds: List<Long>, preferredBestShotId: Long? = null) {
        val cleanIds = memberIds.distinct()
        if (cleanIds.size < 2) return
        val idSet = cleanIds.toSet()
        context.dataStore.edit { preferences ->
            val unstacked = (preferences[PHOTO_STACK_UNSTACKED_IDS] ?: emptySet()).toMutableSet()
            for (id in idSet) {
                unstacked.remove(id.toString())
            }
            preferences[PHOTO_STACK_UNSTACKED_IDS] = unstacked

            val existingManual = parseManualStackGroups(preferences[PHOTO_STACK_MANUAL_GROUPS])
            val prunedManual = existingManual
                .map { group -> group.filter { it !in idSet } }
                .filter { it.size >= 2 }
                .toMutableList()
            prunedManual.add(cleanIds)
            preferences[PHOTO_STACK_MANUAL_GROUPS] = serializeManualStackGroups(prunedManual)

            if (preferredBestShotId != null && preferredBestShotId in idSet) {
                val overrides = runCatching {
                    JSONObject(preferences[PHOTO_STACK_BEST_OVERRIDES] ?: "{}")
                }.getOrElse { JSONObject() }
                for (id in idSet) overrides.remove(id.toString())
                overrides.put(preferredBestShotId.toString(), System.currentTimeMillis())
                preferences[PHOTO_STACK_BEST_OVERRIDES] = overrides.toString()
            }
        }
    }

    suspend fun restackPhotos(memberIds: List<Long>) {
        if (memberIds.isEmpty()) return
        context.dataStore.edit { preferences ->
            val updated = (preferences[PHOTO_STACK_UNSTACKED_IDS] ?: emptySet()).toMutableSet()
            for (id in memberIds) {
                updated.remove(id.toString())
            }
            preferences[PHOTO_STACK_UNSTACKED_IDS] = updated
        }
    }

    suspend fun clearAllUnstackedPhotos() {
        context.dataStore.edit { preferences ->
            preferences.remove(PHOTO_STACK_UNSTACKED_IDS)
        }
    }

    val pinnedAlbumsStyleFlow: Flow<PinnedAlbumsStyle> = context.dataStore.data
        .map { preferences ->
            PinnedAlbumsStyle.fromId(preferences[PINNED_ALBUMS_STYLE])
        }

    suspend fun updatePinnedAlbumsStyle(style: PinnedAlbumsStyle) {
        context.dataStore.edit { preferences ->
            preferences[PINNED_ALBUMS_STYLE] = style.id
        }
    }

    val peopleMergeCardDismissedFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PEOPLE_MERGE_CARD_DISMISSED] ?: false
        }

    suspend fun updatePeopleMergeCardDismissed(dismissed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PEOPLE_MERGE_CARD_DISMISSED] = dismissed
        }
    }

    val typographyStyleFlow: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[TYPOGRAPHY_STYLE] ?: if (preferences[USE_SYSTEM_FONT] == true) "system" else "expressive"
        }

    suspend fun updateTypographyStyle(style: String) {
        context.dataStore.edit { preferences ->
            preferences[TYPOGRAPHY_STYLE] = style
            preferences[USE_SYSTEM_FONT] = (style == "system")
        }
    }

    val useSystemFontFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[USE_SYSTEM_FONT] ?: false
        }

    suspend fun updateUseSystemFont(use: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[USE_SYSTEM_FONT] = use
            preferences[TYPOGRAPHY_STYLE] = if (use) "system" else "expressive"
        }
    }

    val fontScaleFlow: Flow<Float> = context.dataStore.data
        .map { preferences ->
            preferences[FONT_SCALE] ?: 1.0f
        }

    suspend fun updateFontScale(scale: Float) {
        context.dataStore.edit { preferences ->
            preferences[FONT_SCALE] = scale
        }
    }

    val secureRecentsEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SECURE_RECENTS_ENABLED] ?: false
        }

    suspend fun updateSecureRecentsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SECURE_RECENTS_ENABLED] = enabled
        }
    }

    val hapticsEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[HAPTICS_ENABLED] ?: true
        }

    suspend fun updateHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[HAPTICS_ENABLED] = enabled
        }
    }

    val hapticsStrengthFlow: Flow<Float> = context.dataStore.data
        .map { preferences ->
            preferences[HAPTICS_STRENGTH] ?: 0.5f
        }

    suspend fun updateHapticsStrength(strength: Float) {
        context.dataStore.edit { preferences ->
            preferences[HAPTICS_STRENGTH] = strength
        }
    }

    suspend fun updateThemeMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[THEME_MODE] = mode
        }
    }

    suspend fun updateViewMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[VIEW_MODE] = mode
        }
    }

    suspend fun updateTimelineGroupBy(groupBy: String) {
        context.dataStore.edit { preferences ->
            preferences[TIMELINE_GROUP_BY] = groupBy
        }
    }

    val aiIndexingScheduleFlow: Flow<AiIndexingSchedule> = context.dataStore.data
        .map { preferences ->
            when (preferences[AI_INDEXING_SCHEDULE]) {
                AiIndexingSchedule.CHARGING_ONLY.name -> AiIndexingSchedule.CHARGING_ONLY
                AiIndexingSchedule.AT_NIGHT.name -> AiIndexingSchedule.AT_NIGHT
                else -> AiIndexingSchedule.ANYTIME
            }
        }

    suspend fun updateAiIndexingSchedule(schedule: AiIndexingSchedule) {
        context.dataStore.edit { preferences ->
            preferences[AI_INDEXING_SCHEDULE] = schedule.name
        }
    }

    val timelineLayoutModeFlow: Flow<TimelineLayoutMode> = context.dataStore.data
        .map { preferences ->
            when (preferences[TIMELINE_LAYOUT_MODE]) {
                TimelineLayoutMode.EDITORIAL_MOSAIC.name -> TimelineLayoutMode.EDITORIAL_MOSAIC
                else -> TimelineLayoutMode.STANDARD_GRID
            }
        }

    suspend fun updateTimelineLayoutMode(mode: TimelineLayoutMode) {
        context.dataStore.edit { preferences ->
            preferences[TIMELINE_LAYOUT_MODE] = mode.name
        }
    }

    suspend fun updateSortOrder(order: String) {
        context.dataStore.edit { preferences ->
            preferences[SORT_ORDER] = order
        }
    }

    suspend fun updateAlbumSortOrder(order: String) {
        context.dataStore.edit { preferences ->
            preferences[ALBUM_SORT_ORDER] = order
        }
    }

    suspend fun updateAlbumLayoutMode(mode: AlbumLayoutMode) {
        context.dataStore.edit { preferences ->
            preferences[ALBUM_LAYOUT_MODE] = mode.name
        }
    }

    suspend fun updateDockStyle(style: DockStyle) {
        context.dataStore.edit { preferences ->
            preferences[DOCK_STYLE] = style.name
        }
    }

    suspend fun updateDockPosition(position: DockPosition) {
        context.dataStore.edit { preferences ->
            preferences[DOCK_POSITION] = position.name
        }
    }

    suspend fun updateShowVideosInDock(show: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SHOW_VIDEOS_IN_DOCK] = show
        }
    }

    suspend fun updateShowPillLabels(show: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SHOW_PILL_LABELS] = show
            preferences[PILL_LABEL_MODE] = if (show) PillLabelMode.ALL_LABELS.name else PillLabelMode.ICONS_ONLY.name
        }
    }

    suspend fun updatePillLabelMode(mode: PillLabelMode) {
        context.dataStore.edit { preferences ->
            preferences[PILL_LABEL_MODE] = mode.name
            preferences[SHOW_PILL_LABELS] = (mode == PillLabelMode.ALL_LABELS)
        }
    }

    suspend fun updateViewerToolbarActions(actions: List<String>) {
        val sanitized = com.inferno.gallery.ui.model.ViewerToolbarAction.sanitize(actions)
        context.dataStore.edit { preferences ->
            preferences[VIEWER_TOOLBAR_ACTIONS] = sanitized.joinToString(",")
        }
    }

    suspend fun updateSelectionDockActions(actions: List<String>) {
        val sanitized = com.inferno.gallery.ui.model.SelectionDockAction.sanitize(actions)
        context.dataStore.edit { preferences ->
            preferences[SELECTION_DOCK_ACTIONS] = sanitized.joinToString(",")
        }
    }

    suspend fun resetViewerToolbarActions() {
        updateViewerToolbarActions(com.inferno.gallery.ui.model.ViewerToolbarAction.DEFAULTS)
    }

    suspend fun resetSelectionDockActions() {
        updateSelectionDockActions(com.inferno.gallery.ui.model.SelectionDockAction.DEFAULTS)
    }


    suspend fun updateUseMaterialYou(use: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[USE_MATERIAL_YOU] = use
            if (use) {
                preferences[COLOR_PRESET_NAME] = "dynamic"
            } else if (preferences[COLOR_PRESET_NAME] == "dynamic" || preferences[COLOR_PRESET_NAME] == null) {
                preferences[COLOR_PRESET_NAME] = "default_blue"
            }
        }
    }

    suspend fun updateUseAmoledBlack(use: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[USE_AMOLED_BLACK] = use
        }
    }

    suspend fun updateAppSeedColor(color: Int) {
        context.dataStore.edit { preferences ->
            preferences[APP_SEED_COLOR] = color
        }
    }

    suspend fun updateThemePaletteStyle(style: String) {
        context.dataStore.edit { preferences ->
            preferences[THEME_PALETTE_STYLE] = style
        }
    }

    suspend fun updateThemeContrastLevel(level: Float) {
        context.dataStore.edit { preferences ->
            preferences[THEME_CONTRAST_LEVEL] = level
        }
    }

    suspend fun updateInvertThemeColors(invert: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[INVERT_THEME_COLORS] = invert
        }
    }





    val selectedFilterIndexFlow: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[SELECTED_FILTER_INDEX] ?: 0
        }

    suspend fun updateSelectedFilterIndex(index: Int) {
        context.dataStore.edit { preferences ->
            preferences[SELECTED_FILTER_INDEX] = index
        }
    }

    val gridCellsCountFlow: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[GRID_CELLS_COUNT] ?: 4
        }

    suspend fun updateGridCellsCount(count: Int) {
        context.dataStore.edit { preferences ->
            preferences[GRID_CELLS_COUNT] = count
        }
    }

    val peopleGridCellsCountFlow: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[PEOPLE_GRID_CELLS_COUNT] ?: 3
        }

    suspend fun updatePeopleGridCellsCount(count: Int) {
        context.dataStore.edit { preferences ->
            preferences[PEOPLE_GRID_CELLS_COUNT] = count
        }
    }

    val personDetailGridCellsCountFlow: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[PERSON_DETAIL_GRID_CELLS_COUNT] ?: 3
        }

    suspend fun updatePersonDetailGridCellsCount(count: Int) {
        context.dataStore.edit { preferences ->
            preferences[PERSON_DETAIL_GRID_CELLS_COUNT] = count
        }
    }

    val albumsGridCellsCountFlow: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[ALBUMS_GRID_CELLS_COUNT] ?: 3
        }

    suspend fun updateAlbumsGridCellsCount(count: Int) {
        context.dataStore.edit { preferences ->
            preferences[ALBUMS_GRID_CELLS_COUNT] = count.coerceIn(2, 4)
        }
    }

    val pinnedPeopleOrderFlow: Flow<List<Long>> = context.dataStore.data
        .map { preferences ->
            val str = preferences[PINNED_PEOPLE_ORDER] ?: ""
            if (str.isEmpty()) emptyList()
            else str.split(",").mapNotNull { it.trim().toLongOrNull() }
        }

    suspend fun recordPersonFavorited(personId: Long, isFavorite: Boolean) {
        context.dataStore.edit { preferences ->
            val currentStr = preferences[PINNED_PEOPLE_ORDER] ?: ""
            val currentList = if (currentStr.isEmpty()) emptyList()
            else currentStr.split(",").mapNotNull { it.trim().toLongOrNull() }
            val newList = if (isFavorite) {
                listOf(personId) + (currentList - personId)
            } else {
                currentList - personId
            }
            preferences[PINNED_PEOPLE_ORDER] = newList.joinToString(",")
        }
    }

    val thumbnailCornerRadiusFlow: Flow<Float> = context.dataStore.data
        .map { preferences ->
            (preferences[THUMBNAIL_CORNER_RADIUS] ?: 0f).coerceIn(0f, 16f)
        }

    suspend fun updateThumbnailCornerRadius(radius: Float) {
        context.dataStore.edit { preferences ->
            preferences[THUMBNAIL_CORNER_RADIUS] = radius.coerceIn(0f, 16f)
        }
    }

    val useFullScreenFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[USE_FULL_SCREEN] ?: false
        }

    suspend fun updateUseFullScreen(use: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[USE_FULL_SCREEN] = use
        }
    }

    val ocrIndexingEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[OCR_INDEXING_ENABLED] ?: true
        }

    suspend fun updateOcrIndexingEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[OCR_INDEXING_ENABLED] = enabled
        }
    }

    val ocrMigrationPromptShownFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[OCR_MIGRATION_PROMPT_SHOWN] ?: false
        }

    suspend fun markOcrMigrationPromptShown() {
        context.dataStore.edit { preferences ->
            preferences[OCR_MIGRATION_PROMPT_SHOWN] = true
        }
    }

    val onboardingCompletedFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[ONBOARDING_COMPLETED] ?: false
        }

    val onboardingV210CompletedFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[ONBOARDING_V210_COMPLETED] ?: false
        }

    suspend fun updateOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[ONBOARDING_COMPLETED] = completed
            preferences[ONBOARDING_V210_COMPLETED] = completed
        }
    }

    suspend fun updateOnboardingV210Completed(completed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[ONBOARDING_V210_COMPLETED] = completed
            preferences[ONBOARDING_COMPLETED] = completed
            if (completed) {
                preferences[OCR_MIGRATION_PROMPT_SHOWN] = true
            }
        }
    }

    val stripMetadataOnShareFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[STRIP_METADATA_ON_SHARE] ?: true
        }

    suspend fun updateStripMetadataOnShare(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[STRIP_METADATA_ON_SHARE] = enabled
        }
    }

    val exifStripActionFlow: Flow<ExifStripAction> = context.dataStore.data
        .map { preferences ->
            ExifStripAction.fromId(preferences[PREF_EXIF_STRIP_ACTION] ?: ExifStripAction.ASK_EVERY_TIME.id)
        }

    suspend fun setExifStripAction(action: ExifStripAction) {
        context.dataStore.edit { preferences ->
            preferences[PREF_EXIF_STRIP_ACTION] = action.id
        }
    }

    suspend fun updateSmartSearchAutoIndex(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SMART_SEARCH_AUTO_INDEX] = enabled
        }
    }

    val faceRecognitionEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[FACE_RECOGNITION_ENABLED] ?: true
        }

    suspend fun updateFaceRecognitionEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[FACE_RECOGNITION_ENABLED] = enabled
        }
    }

    suspend fun updateFaceAutoIndex(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[FACE_AUTO_INDEX] = enabled
        }
    }

    suspend fun updateFaceScanVideosEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[FACE_SCAN_VIDEOS_ENABLED] = enabled
        }
    }

    suspend fun updateParallelScanningEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PARALLEL_SCANNING_ENABLED] = enabled
        }
    }



    suspend fun updateConfirmDeleteEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[CONFIRM_DELETE_ENABLED] = enabled
        }
    }

    suspend fun updateAutoplayWithSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[AUTOPLAY_WITH_SOUND_ENABLED] = enabled
        }
    }

    suspend fun updateAutoLoopVideosEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[AUTO_LOOP_VIDEOS_ENABLED] = enabled
        }
    }

    suspend fun updateAutoCleanTrashEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[AUTO_CLEAN_TRASH_ENABLED] = enabled
        }
    }

    suspend fun updateAutoCleanTrashDays(days: Int) {
        context.dataStore.edit { preferences ->
            preferences[AUTO_CLEAN_TRASH_DAYS] = days
        }
    }


    suspend fun updateMaxBrightnessEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[MAX_BRIGHTNESS_ENABLED] = enabled
        }
    }

    val excludedFoldersFlow: Flow<Set<String>> = context.dataStore.data
        .map { preferences ->
            val foldersStr = preferences[EXCLUDED_FOLDERS] ?: ""
            if (foldersStr.isBlank()) emptySet() else foldersStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }

    suspend fun updateExcludedFolders(folders: Set<String>) {
        context.dataStore.edit { preferences ->
            preferences[EXCLUDED_FOLDERS] = folders.joinToString(",")
        }
    }

    val excludedPathRulesFlow: Flow<List<ExcludedPathRule>> = context.dataStore.data
        .map { preferences ->
            ExcludedFolderMatcher.deserializeRules(preferences[EXCLUDED_PATH_RULES])
        }

    suspend fun updateExcludedPathRules(rules: List<ExcludedPathRule>) {
        context.dataStore.edit { preferences ->
            preferences[EXCLUDED_PATH_RULES] = ExcludedFolderMatcher.serializeRules(rules)
        }
    }

    val memoriesExcludedFoldersFlow: Flow<Set<String>> = context.dataStore.data
        .map { preferences ->
            val raw = preferences[MEMORIES_EXCLUDED_FOLDERS] ?: ""
            if (raw.isBlank()) emptySet() else raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }

    suspend fun updateMemoriesExcludedFolders(folders: Set<String>) {
        context.dataStore.edit { preferences ->
            preferences[MEMORIES_EXCLUDED_FOLDERS] = folders.joinToString(",")
        }
    }

    val aiIndexingFolderConfigFlow: Flow<AiIndexingFolderConfig> = context.dataStore.data
        .map { prefs ->
            val rules = AiIndexingFeature.entries.associateWith { feature ->
                val keys = AI_FEATURE_KEYS.getValue(feature)
                AiFeatureFolderRule(
                    mode = AiFolderScopeMode.fromStorage(prefs[keys.modeKey]),
                    excludedFolders = prefs[keys.excludedKey] ?: emptySet(),
                    includedFolders = prefs[keys.includedKey] ?: emptySet()
                )
            }
            AiIndexingFolderConfig(
                respectGalleryExcluded = prefs[AI_RESPECT_GALLERY_EXCLUDED] ?: true,
                rules = rules,
                scanFaceVideos = prefs[FACE_SCAN_VIDEOS_ENABLED] ?: false,
                galleryExcludedPaths = ExcludedFolderMatcher.deserializeRules(prefs[EXCLUDED_PATH_RULES])
            )
        }

    suspend fun updateAiRespectGalleryExcluded(respect: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[AI_RESPECT_GALLERY_EXCLUDED] = respect
        }
    }

    suspend fun setAiFolderIncluded(feature: AiIndexingFeature?, folderName: String, included: Boolean) {
        val targets = if (feature != null) listOf(feature) else AiIndexingFeature.entries
        context.dataStore.edit { prefs ->
            for (target in targets) {
                val keys = AI_FEATURE_KEYS.getValue(target)
                val currentRule = AiFeatureFolderRule(
                    mode = AiFolderScopeMode.fromStorage(prefs[keys.modeKey]),
                    excludedFolders = prefs[keys.excludedKey] ?: emptySet(),
                    includedFolders = prefs[keys.includedKey] ?: emptySet()
                )
                val updated = currentRule.withBucketIncluded(folderName, included)
                prefs[keys.excludedKey] = updated.excludedFolders
                prefs[keys.includedKey] = updated.includedFolders
            }
        }
    }

    suspend fun updateAiAutoScanNewFolders(enabled: Boolean, knownBuckets: Collection<String>) {
        val targetMode = if (enabled) AiFolderScopeMode.EXCLUDE_SELECTED else AiFolderScopeMode.ONLY_SELECTED
        context.dataStore.edit { prefs ->
            for (target in AiIndexingFeature.entries) {
                val keys = AI_FEATURE_KEYS.getValue(target)
                val currentRule = AiFeatureFolderRule(
                    mode = AiFolderScopeMode.fromStorage(prefs[keys.modeKey]),
                    excludedFolders = prefs[keys.excludedKey] ?: emptySet(),
                    includedFolders = prefs[keys.includedKey] ?: emptySet()
                )
                val updated = currentRule.convertingModePreservingSelection(targetMode, knownBuckets)
                prefs[keys.modeKey] = updated.mode.storageValue
                prefs[keys.excludedKey] = updated.excludedFolders
                prefs[keys.includedKey] = updated.includedFolders
            }
        }
    }

    suspend fun setAllAiFoldersSelection(scanAll: Boolean) {
        val targetMode = if (scanAll) AiFolderScopeMode.EXCLUDE_SELECTED else AiFolderScopeMode.ONLY_SELECTED
        context.dataStore.edit { prefs ->
            for (target in AiIndexingFeature.entries) {
                val keys = AI_FEATURE_KEYS.getValue(target)
                prefs[keys.modeKey] = targetMode.storageValue
                if (scanAll) {
                    prefs[keys.excludedKey] = emptySet()
                } else {
                    prefs[keys.includedKey] = emptySet()
                }
            }
        }
    }

    val pinnedFoldersFlow: Flow<Set<String>> = context.dataStore.data
        .map { preferences ->
            val str = preferences[PINNED_FOLDERS] ?: ""
            if (str.isBlank()) emptySet() else str.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }

    suspend fun togglePinnedFolder(folder: String): Boolean {
        var success = true
        context.dataStore.edit { preferences ->
            val current = (preferences[PINNED_FOLDERS] ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
            if (current.contains(folder)) {
                current.remove(folder)
            } else {
                if (current.size >= MAX_PINNED_FOLDERS) {
                    success = false
                } else {
                    current.add(folder)
                }
            }
            if (success) {
                preferences[PINNED_FOLDERS] = current.joinToString(",")
            }
        }
        return success
    }

    val pinnedFoldersOrderFlow: Flow<List<String>> = context.dataStore.data
        .map { preferences ->
            val str = preferences[PINNED_FOLDERS_ORDER] ?: ""
            if (str.isBlank()) emptyList() else str.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }

    suspend fun savePinnedFoldersOrder(order: List<String>) {
        context.dataStore.edit { preferences ->
            preferences[PINNED_FOLDERS_ORDER] = order.joinToString(",")
        }
    }

    suspend fun renamePinnedFolder(oldName: String, newName: String) {
        context.dataStore.edit { preferences ->
            val currentPinned = (preferences[PINNED_FOLDERS] ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
            val idx = currentPinned.indexOf(oldName)
            if (idx != -1) {
                currentPinned[idx] = newName
                preferences[PINNED_FOLDERS] = currentPinned.distinct().joinToString(",")
            }
            val currentOrder = (preferences[PINNED_FOLDERS_ORDER] ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
            val orderIdx = currentOrder.indexOf(oldName)
            if (orderIdx != -1) {
                currentOrder[orderIdx] = newName
                preferences[PINNED_FOLDERS_ORDER] = currentOrder.joinToString(",")
            }
        }
    }

    val showHiddenAlbumsFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SHOW_HIDDEN_ALBUMS] ?: false
        }

    suspend fun updateShowHiddenAlbums(show: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SHOW_HIDDEN_ALBUMS] = show
        }
    }

    val showEmptyAlbumsFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SHOW_EMPTY_ALBUMS] ?: false
        }

    suspend fun updateShowEmptyAlbums(show: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SHOW_EMPTY_ALBUMS] = show
        }
    }

    val viewerBlurEffectFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[VIEWER_BLUR_EFFECT] ?: false
        }

    suspend fun updateViewerBlurEffect(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[VIEWER_BLUR_EFFECT] = enabled
        }
    }

    val viewerDynamicColorFlow: Flow<Boolean> = kotlinx.coroutines.flow.flowOf(false)

    suspend fun updateViewerDynamicColor(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[VIEWER_DYNAMIC_COLOR] = enabled
        }
    }

    val viewerFilmstripEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[VIEWER_FILMSTRIP_ENABLED] ?: false
        }

    suspend fun updateViewerFilmstripEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[VIEWER_FILMSTRIP_ENABLED] = enabled
        }
    }

    val viewerZoomMinimapEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[VIEWER_ZOOM_MINIMAP_ENABLED] ?: true
        }

    suspend fun updateViewerZoomMinimapEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[VIEWER_ZOOM_MINIMAP_ENABLED] = enabled
        }
    }

    val viewerTextSelectionEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[VIEWER_TEXT_SELECTION_ENABLED] ?: true
        }

    suspend fun updateViewerTextSelectionEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[VIEWER_TEXT_SELECTION_ENABLED] = enabled
        }
    }

    val viewerSubjectCutoutEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[VIEWER_SUBJECT_CUTOUT_ENABLED] ?: true
        }

    suspend fun updateViewerSubjectCutoutEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[VIEWER_SUBJECT_CUTOUT_ENABLED] = enabled
        }
    }

    val smartSearchBackendFlow: Flow<SmartSearchBackend> = context.dataStore.data
        .map { preferences ->
            SmartSearchBackend.fromId(preferences[SMART_SEARCH_BACKEND])
        }

    suspend fun updateSmartSearchBackend(backend: SmartSearchBackend) {
        context.dataStore.edit { preferences ->
            preferences[SMART_SEARCH_BACKEND] = backend.id
        }
    }

    val hdrDisplayEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[HDR_DISPLAY_ENABLED] ?: true
        }

    suspend fun updateHdrDisplayEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[HDR_DISPLAY_ENABLED] = enabled
        }
    }

    // ── Album Custom Covers ──
    // Stored as a comma-separated list of "bucketName=uriString" pairs.
    val albumCustomCoversFlow: Flow<Map<String, String>> = context.dataStore.data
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

    suspend fun setAlbumCustomCover(bucketName: String, uriString: String) {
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

    suspend fun removeAlbumCustomCover(bucketName: String) {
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
    val albumCustomShapesFlow: Flow<Map<String, String>> = context.dataStore.data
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

    suspend fun setAlbumCustomShape(bucketName: String, shapeId: String) {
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

    suspend fun removeAlbumCustomShape(bucketName: String) {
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

    val showAlbumSizeFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[SHOW_ALBUM_SIZE] ?: true
        }

    suspend fun updateShowAlbumSize(show: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SHOW_ALBUM_SIZE] = show
        }
    }

    val mergeDuplicateAlbumsFlow: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[MERGE_DUPLICATE_ALBUMS] ?: false
        }

    suspend fun updateMergeDuplicateAlbums(merge: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[MERGE_DUPLICATE_ALBUMS] = merge
        }
    }



    suspend fun updateStoryMusicMuted(muted: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[STORY_MUSIC_MUTED] = muted
        }
    }

    val recentSearchesFlow: Flow<List<String>> = context.dataStore.data
        .map { preferences ->
            val str = preferences[RECENT_SEARCHES] ?: ""
            if (str.isBlank()) emptyList()
            else str.split("|||")
        }

    suspend fun addRecentSearch(query: String) {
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

    suspend fun removeRecentSearch(query: String) {
        if (query.isBlank()) return
        context.dataStore.edit { preferences ->
            val current = (preferences[RECENT_SEARCHES] ?: "").split("|||").filter { it.isNotBlank() }.toMutableList()
            current.remove(query)
            preferences[RECENT_SEARCHES] = current.joinToString("|||")
        }
    }

    suspend fun clearRecentSearches() {
        context.dataStore.edit { preferences ->
            preferences[RECENT_SEARCHES] = ""
        }
    }

    // ── Advanced Theming Updaters ──
    suspend fun updateColorPresetName(name: String) {
        context.dataStore.edit {
            it[COLOR_PRESET_NAME] = name
            if (name == "dynamic") {
                it[USE_MATERIAL_YOU] = true
            } else {
                it[USE_MATERIAL_YOU] = false
            }
        }
    }

    suspend fun migrateThemeDefaultsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.dataStore.edit { preferences ->
                val alreadyMigrated = preferences[THEME_DEFAULT_MIGRATED_V210] ?: false
                if (!alreadyMigrated) {
                    val currentPreset = preferences[COLOR_PRESET_NAME]
                    if (currentPreset == null || currentPreset == "default_blue") {
                        preferences[COLOR_PRESET_NAME] = "dynamic"
                        preferences[USE_MATERIAL_YOU] = true
                    }
                    preferences[THEME_DEFAULT_MIGRATED_V210] = true
                }
            }
        }

    }

    suspend fun updateSecondaryColorOverride(color: Int) {
        context.dataStore.edit { it[SECONDARY_COLOR_OVERRIDE] = color }
    }

    suspend fun updateTertiaryColorOverride(color: Int) {
        context.dataStore.edit { it[TERTIARY_COLOR_OVERRIDE] = color }
    }

    suspend fun updateContrastPreset(preset: String) {
        // Also sync the legacy Float key so older codepaths stay compatible
        val level = when (preset) {
            "Reduced" -> -1f
            "Medium"  -> 0.5f
            "High"    -> 1f
            else      -> 0f   // "Default"
        }
        context.dataStore.edit {
            it[CONTRAST_PRESET] = preset
            it[THEME_CONTRAST_LEVEL] = level
        }
    }

    suspend fun updateAnimateThemeTransitions(animate: Boolean) {
        context.dataStore.edit { it[ANIMATE_THEME_TRANSITIONS] = animate }
    }

    val motionStyleFlow: Flow<String> = context.dataStore.data
        .map { it[MOTION_STYLE] ?: "expressive" }

    suspend fun updateMotionStyle(style: String) {
        context.dataStore.edit { it[MOTION_STYLE] = style }
    }

    val appLockEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { it[APP_LOCK_ENABLED] ?: false }

    suspend fun updateAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[APP_LOCK_ENABLED] = enabled }
    }

    val appLockBiometricEnabledFlow: Flow<Boolean> = context.dataStore.data
        .map { it[APP_LOCK_BIOMETRIC_ENABLED] ?: true }

    suspend fun updateAppLockBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[APP_LOCK_BIOMETRIC_ENABLED] = enabled }
    }

    val appLockTimeoutSecondsFlow: Flow<Int> = context.dataStore.data
        .map { it[APP_LOCK_TIMEOUT_SECONDS] ?: 0 }

    suspend fun updateAppLockTimeoutSeconds(seconds: Int) {
        context.dataStore.edit { it[APP_LOCK_TIMEOUT_SECONDS] = seconds.coerceAtLeast(0) }
    }

    val defaultStartupTabFlow: Flow<String> = context.dataStore.data
        .map { sanitizeStartupTab(it[DEFAULT_STARTUP_TAB], it[SHOW_VIDEOS_IN_DOCK] ?: false) }

    suspend fun updateDefaultStartupTab(tab: String) {
        context.dataStore.edit { prefs ->
            val showVideos = prefs[SHOW_VIDEOS_IN_DOCK] ?: false
            prefs[DEFAULT_STARTUP_TAB] = sanitizeStartupTab(tab, showVideos)
        }
    }

    suspend fun exportSettingsToJson(): String {
        val prefs = context.dataStore.data.first()
        val rawMap = prefs.asMap().entries.associate { (k, v) -> k.name to v }
        return encodeSettingsMapToJson(rawMap)
    }

    suspend fun importSettingsFromJson(jsonString: String): Int {
        val decoded = decodeSettingsJsonToTypedMap(jsonString)
        context.dataStore.edit { prefs ->
            for ((key, typedVal) in decoded) {
                when (typedVal) {
                    is TypedSettingValue.BoolVal -> prefs[booleanPreferencesKey(key)] = typedVal.value
                    is TypedSettingValue.IntVal -> prefs[intPreferencesKey(key)] = typedVal.value
                    is TypedSettingValue.LongVal -> prefs[longPreferencesKey(key)] = typedVal.value
                    is TypedSettingValue.FloatVal -> prefs[floatPreferencesKey(key)] = typedVal.value
                    is TypedSettingValue.StringVal -> prefs[stringPreferencesKey(key)] = typedVal.value
                    is TypedSettingValue.StringSetVal -> prefs[stringSetPreferencesKey(key)] = typedVal.value
                }
            }
        }
        return decoded.size
    }
}
