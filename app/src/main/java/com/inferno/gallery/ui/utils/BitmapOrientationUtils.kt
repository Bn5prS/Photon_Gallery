package com.inferno.gallery.ui.utils

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface

/**
 * Rotates and/or flips [bitmap] to match [orientation] (an `ExifInterface.ORIENTATION_*` tag).
 * Recycles [bitmap] when a distinct transformed copy is allocated; returns [bitmap] unchanged
 * if no transformation is required or allocation fails.
 */
fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)

        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)

        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)

        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)

        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)

        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }

        else -> return bitmap
    }

    return try {
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed !== bitmap && !bitmap.isRecycled) {
            bitmap.recycle()
        }
        transformed
    } catch (_: Exception) {
        bitmap
    }
}
