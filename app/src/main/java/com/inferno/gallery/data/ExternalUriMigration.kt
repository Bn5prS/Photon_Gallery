package com.inferno.gallery.data

import android.content.Context
import android.util.Log
import com.inferno.gallery.data.db.MediaDao

/**
 * One-time rewrite of legacy `content://media/external_primary/` URIs.
 *
 * The UPDATE touches every matching row, so it must not run on every launch.
 * A preference flag keeps it idempotent across both the startup path and the
 * background full sync.
 */
internal object ExternalUriMigration {
    private const val TAG = "ExternalUriMigration"
    private const val PREFS_NAME = "photon_sync"
    private const val KEY_DONE = "external_primary_normalized_v1"

    suspend fun runIfNeeded(context: Context, mediaDao: MediaDao) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DONE, false)) return
        try {
            mediaDao.normalizeExternalPrimaryUris()
            prefs.edit().putBoolean(KEY_DONE, true).apply()
        } catch (e: Exception) {
            Log.w(TAG, "Legacy URI normalization will retry later: ${e.message}")
        }
    }
}
