package com.inferno.gallery.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Tracks when media items entered the Trash so [com.inferno.gallery.workers.AutoCleanTrashWorker]
 * expires items by actual time-in-trash rather than file `dateModified` (which would
 * immediately purge older photos moved into Trash).
 */
object TrashRetentionTracker {

    private const val PREFS_NAME = "photon_trash_timestamps"
    private const val SECONDS_PER_DAY = 86_400L

    data class TrashMediaStoreStatus(
        val existsInMediaStore: Boolean,
        val isTrashed: Boolean,
        val dateExpiresSec: Long?
    )

    enum class TrashEvaluationOutcome {
        KEEP_NOT_EXPIRED,
        SKIP_RESTORED_EXTERNALLY,
        DELETE_EXPIRED,
        PRUNE_MISSING_ORPHAN
    }

    internal fun evaluateTrashItem(
        nowSec: Long,
        retentionDays: Int,
        recordedTrashedAtSec: Long?,
        mediaStoreStatus: TrashMediaStoreStatus?,
        fileExistsOnDisk: Boolean
    ): TrashEvaluationOutcome {
        if (mediaStoreStatus != null) {
            if (mediaStoreStatus.existsInMediaStore && !mediaStoreStatus.isTrashed) {
                return TrashEvaluationOutcome.SKIP_RESTORED_EXTERNALLY
            }
            if (!mediaStoreStatus.existsInMediaStore && !fileExistsOnDisk) {
                return TrashEvaluationOutcome.PRUNE_MISSING_ORPHAN
            }
            val dateExpires = mediaStoreStatus.dateExpiresSec
            if (dateExpires != null && dateExpires > 0L && nowSec >= dateExpires) {
                return TrashEvaluationOutcome.DELETE_EXPIRED
            }
        }
        if (retentionDays <= 0) {
            return TrashEvaluationOutcome.KEEP_NOT_EXPIRED
        }
        val trashedAt = recordedTrashedAtSec ?: return TrashEvaluationOutcome.KEEP_NOT_EXPIRED
        val retentionSec = retentionDays.toLong() * SECONDS_PER_DAY
        return if ((nowSec - trashedAt) >= retentionSec) {
            TrashEvaluationOutcome.DELETE_EXPIRED
        } else {
            TrashEvaluationOutcome.KEEP_NOT_EXPIRED
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun recordTrashedIfAbsent(
        context: Context,
        mediaIds: Collection<Long>,
        timestampSec: Long = System.currentTimeMillis() / 1000L
    ) {
        if (mediaIds.isEmpty()) return
        val p = prefs(context)
        var editor: SharedPreferences.Editor? = null
        for (id in mediaIds) {
            val key = id.toString()
            if (!p.contains(key)) {
                val e = editor ?: p.edit().also { editor = it }
                e.putLong(key, timestampSec)
            }
        }
        editor?.apply()
    }

    @Synchronized
    fun getRecordedTrashedAtSec(context: Context, mediaId: Long): Long? {
        val p = prefs(context)
        val key = mediaId.toString()
        return if (p.contains(key)) p.getLong(key, 0L).takeIf { it > 0L } else null
    }

    @Synchronized
    fun removeTrashed(context: Context, mediaIds: Collection<Long>) {
        if (mediaIds.isEmpty()) return
        val p = prefs(context)
        var editor: SharedPreferences.Editor? = null
        for (id in mediaIds) {
            val key = id.toString()
            if (p.contains(key)) {
                val e = editor ?: p.edit().also { editor = it }
                e.remove(key)
            }
        }
        editor?.apply()
    }

    @Synchronized
    fun retainActiveIds(context: Context, activeTrashIds: Set<Long>) {
        val p = prefs(context)
        val keys = p.all.keys
        if (keys.isEmpty()) return
        var editor: SharedPreferences.Editor? = null
        for (key in keys) {
            val id = key.toLongOrNull()
            if (id == null || id !in activeTrashIds) {
                val e = editor ?: p.edit().also { editor = it }
                e.remove(key)
            }
        }
        editor?.apply()
    }
}
