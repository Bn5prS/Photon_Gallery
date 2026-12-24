package com.inferno.gallery.data.media

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class EmptyAlbumEntry(
    val name: String,
    val createdAtSec: Long
)

/**
 * Persists user-created empty albums in SharedPreferences without creating direct folders on disk.
 */
internal object EmptyAlbumStore {
    private const val PREFS_NAME = "photon_empty_albums"
    private const val KEY_ENTRIES = "entries"

    private fun readEntries(context: Context): MutableList<EmptyAlbumEntry> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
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

    private fun writeEntries(context: Context, entries: List<EmptyAlbumEntry>) {
        val array = JSONArray()
        for (entry in entries) {
            array.put(
                JSONObject().apply {
                    put("name", entry.name)
                    put("createdAtSec", entry.createdAtSec)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENTRIES, array.toString())
            .apply()
    }

    fun add(context: Context, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val current = readEntries(context)
        if (current.any { it.name.equals(clean, ignoreCase = true) }) return
        current.add(EmptyAlbumEntry(name = clean, createdAtSec = System.currentTimeMillis() / 1000L))
        writeEntries(context, current)
    }

    fun remove(context: Context, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val current = readEntries(context)
        val filtered = current.filterNot { it.name.equals(clean, ignoreCase = true) }
        if (filtered.size != current.size) {
            writeEntries(context, filtered)
        }
    }

    fun rename(context: Context, oldName: String, newName: String): Boolean {
        val cleanOld = oldName.trim()
        val cleanNew = newName.trim()
        if (cleanOld.isEmpty() || cleanNew.isEmpty()) return false
        val current = readEntries(context)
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
            writeEntries(context, updated)
        }
        return found
    }

    fun contains(context: Context, name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        return readEntries(context).any { it.name.equals(clean, ignoreCase = true) }
    }

    fun loadVisible(
        context: Context,
        showHidden: Boolean,
        existingBucketNames: Set<String>
    ): List<EmptyAlbumEntry> {
        val existingLower = existingBucketNames.map { it.lowercase() }.toSet()
        val stored = readEntries(context)
        val pruned = stored.filterNot { existingLower.contains(it.name.lowercase()) }
        if (pruned.size != stored.size) {
            writeEntries(context, pruned)
        }
        return pruned.filter { showHidden || !it.name.startsWith(".") }
    }
}
