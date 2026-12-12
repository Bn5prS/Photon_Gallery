package com.inferno.gallery.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext

val Context.favoritesDataStore: DataStore<Preferences> by preferencesDataStore(name = "gallery_preferences")

class FavoritesManager(private val context: Context) {
    companion object {
        val FAVORITES_KEY = stringSetPreferencesKey("favorite_ids")
        val UNFAVORITES_KEY = stringSetPreferencesKey("unfavorite_ids")
    }

    private val contentResolver: ContentResolver = context.contentResolver

    /**
     * Queries Android system MediaStore for all photos and videos marked with IS_FAVORITE = 1.
     * Uses a single query against MediaStore.Files filtered to IMAGE/VIDEO rows.
     */
    fun queryMediaStoreFavorites(): Set<String> {
        val mediaStoreFavorites = mutableSetOf<String>()
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?) AND ${MediaStore.MediaColumns.IS_FAVORITE} = 1"
        val selectionArgs = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()
        )
        try {
            contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                if (idColumn != -1) {
                    while (cursor.moveToNext()) {
                        mediaStoreFavorites.add(cursor.getLong(idColumn).toString())
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("FavoritesManager", "Failed to query MediaStore favorites: ${e.message}")
        }
        return mediaStoreFavorites
    }

    /**
     * Observes MediaStore external storage changes so that whenever another external app
     * favorites or unfavorites an item, Photon Gallery immediately reacts in real time.
     */
    @OptIn(FlowPreview::class)
    private val mediaStoreFavoritesFlow: Flow<Set<String>> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }

        contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, observer)

        awaitClose {
            contentResolver.unregisterContentObserver(observer)
        }
    }
        .conflate()
        .debounce(400L)
        .onStart { emit(Unit) }
        .map { queryMediaStoreFavorites() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    /**
     * Unified favorites flow:
     * (MediaStore system favorites + locally favorited items) - locally unfavorited items.
     * Emits instantly and updates whenever local preference or MediaStore changes.
     */
    val favoritesFlow: Flow<Set<String>> = combine(
        mediaStoreFavoritesFlow,
        context.favoritesDataStore.data
    ) { mediaStoreFavs, preferences ->
        val localFavs = preferences[FAVORITES_KEY] ?: emptySet()
        val localUnfavs = preferences[UNFAVORITES_KEY] ?: emptySet()
        (mediaStoreFavs + localFavs) - localUnfavs
    }.distinctUntilChanged().flowOn(Dispatchers.IO)

    suspend fun toggleFavorite(id: String) {
        val mediaStoreFavs = withContext(Dispatchers.IO) { queryMediaStoreFavorites() }
        val isCurrentlyMediaStoreFav = mediaStoreFavs.contains(id)
        var newFavoriteState = false

        context.favoritesDataStore.edit { preferences ->
            val localFavs = preferences[FAVORITES_KEY] ?: emptySet()
            val localUnfavs = preferences[UNFAVORITES_KEY] ?: emptySet()

            val isCurrentlyEffectiveFav = (isCurrentlyMediaStoreFav || localFavs.contains(id)) && !localUnfavs.contains(id)
            newFavoriteState = !isCurrentlyEffectiveFav

            if (isCurrentlyEffectiveFav) {
                // Removing favorite
                preferences[FAVORITES_KEY] = localFavs - id
                if (isCurrentlyMediaStoreFav) {
                    preferences[UNFAVORITES_KEY] = localUnfavs + id
                }
            } else {
                // Adding favorite
                preferences[FAVORITES_KEY] = localFavs + id
                preferences[UNFAVORITES_KEY] = localUnfavs - id
            }
        }

        // Best-effort sync back to Android MediaStore (succeeds directly with MANAGE_MEDIA or app-owned items)
        withContext(Dispatchers.IO) {
            try {
                val mediaId = id.toLongOrNull()
                if (mediaId != null) {
                    val mediaUri = ContentUris.withAppendedId(
                        MediaStore.Files.getContentUri("external"),
                        mediaId
                    )
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_FAVORITE, if (newFavoriteState) 1 else 0)
                    }
                    contentResolver.update(mediaUri, values, null, null)
                }
            } catch (e: SecurityException) {
                Log.d("FavoritesManager", "MediaStore favorite update requires consent for id=$id: ${e.message}")
            } catch (e: Exception) {
                Log.w("FavoritesManager", "MediaStore favorite update failed for id=$id: ${e.message}")
            }
        }
    }

    suspend fun removeFavorites(ids: Set<String>) {
        if (ids.isEmpty()) return
        context.favoritesDataStore.edit { preferences ->
            val localFavs = preferences[FAVORITES_KEY] ?: emptySet()
            val localUnfavs = preferences[UNFAVORITES_KEY] ?: emptySet()
            preferences[FAVORITES_KEY] = localFavs - ids
            preferences[UNFAVORITES_KEY] = localUnfavs + ids
        }
    }
}
