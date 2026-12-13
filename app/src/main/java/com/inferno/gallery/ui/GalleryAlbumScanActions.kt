package com.inferno.gallery.ui

import android.app.Application
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class EmptyAlbumEntry(
    val name: String,
    val createdAtSec: Long
)

private const val EMPTY_ALBUMS_PREFS = "photon_empty_albums"
private const val KEY_ENTRIES = "entries"

private fun readEmptyAlbumEntries(context: Context): MutableList<EmptyAlbumEntry> {
    val prefs = context.getSharedPreferences(EMPTY_ALBUMS_PREFS, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_ENTRIES, null) ?: return mutableListOf()
    val result = mutableListOf<EmptyAlbumEntry>()
    runCatching {
        val array = JSONArray(raw)
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            val createdAt = obj.optLong("createdAtSec", 0L)
            if (name.isNotEmpty()) {
                result.add(EmptyAlbumEntry(name = name, createdAtSec = createdAt))
            }
        }
    }
    return result
}

private fun writeEmptyAlbumEntries(context: Context, entries: List<EmptyAlbumEntry>) {
    val array = JSONArray()
    for (entry in entries) {
        array.put(
            JSONObject().apply {
                put("name", entry.name)
                put("createdAtSec", entry.createdAtSec)
            }
        )
    }
    context.getSharedPreferences(EMPTY_ALBUMS_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_ENTRIES, array.toString())
        .apply()
}

internal fun addEmptyAlbum(context: Context, name: String) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    val current = readEmptyAlbumEntries(context)
    if (current.any { it.name.equals(clean, ignoreCase = true) }) return
    current.add(EmptyAlbumEntry(name = clean, createdAtSec = System.currentTimeMillis() / 1000L))
    writeEmptyAlbumEntries(context, current)
}

internal fun removeEmptyAlbum(context: Context, name: String) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    val current = readEmptyAlbumEntries(context)
    val filtered = current.filterNot { it.name.equals(clean, ignoreCase = true) }
    if (filtered.size != current.size) {
        writeEmptyAlbumEntries(context, filtered)
    }
}

internal fun renameEmptyAlbum(context: Context, oldName: String, newName: String): Boolean {
    val cleanOld = oldName.trim()
    val cleanNew = newName.trim()
    if (cleanOld.isEmpty() || cleanNew.isEmpty()) return false
    val current = readEmptyAlbumEntries(context)
    var found = false
    val updated = current.map { entry ->
        if (entry.name.equals(cleanOld, ignoreCase = true)) {
            found = true
            entry.copy(name = cleanNew)
        } else {
            entry
        }
    }
    if (found) {
        writeEmptyAlbumEntries(context, updated)
    }
    return found
}

internal fun hasEmptyAlbum(context: Context, name: String): Boolean {
    val clean = name.trim()
    if (clean.isEmpty()) return false
    return readEmptyAlbumEntries(context).any { it.name.equals(clean, ignoreCase = true) }
}

internal fun GalleryViewModel.refreshEmptyAlbums() {
    _emptyAlbumsRefreshTrigger.value = System.currentTimeMillis()
}

internal fun GalleryViewModel.loadEmptyAlbums(
    showHidden: Boolean,
    existingBucketNames: Set<String>
): List<EmptyAlbumEntry> {
    val context = getApplication<Application>()
    val existingLower = existingBucketNames.map { it.lowercase() }.toSet()
    val stored = readEmptyAlbumEntries(context)
    val pruned = stored.filterNot { existingLower.contains(it.name.lowercase()) }
    if (pruned.size != stored.size) {
        writeEmptyAlbumEntries(context, pruned)
    }
    return pruned.filter { showHidden || !it.name.startsWith(".") }
}
