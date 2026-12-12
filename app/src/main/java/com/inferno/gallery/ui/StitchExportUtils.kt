package com.inferno.gallery.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.pdf.PdfDocument
import android.provider.MediaStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.workers.MediaSyncWorker
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun drawStitchBackdropToCanvas(
    canvas: android.graphics.Canvas,
    width: Int,
    height: Int,
    background: StitchBackground,
    isFilmStyle: Boolean,
    orientation: StitchOrientation,
    scaleFactor: Float
) {
    when (background) {
        is StitchBackground.Solid -> canvas.drawColor(background.color.toArgb())

        is StitchBackground.Gradient -> {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    background.start.toArgb(), background.end.toArgb(),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        }

        is StitchBackground.Pattern -> {
            canvas.drawColor(background.baseColor.toArgb())
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = background.dotColor.toArgb()
                strokeWidth = 1f * scaleFactor
            }
            val step = 16f * scaleFactor
            if (background.isGrid) {
                var x = step
                while (x < width) {
                    canvas.drawLine(x, 0f, x, height.toFloat(), p)
                    x += step
                }
                var y = step
                while (y < height) {
                    canvas.drawLine(0f, y, width.toFloat(), y, p)
                    y += step
                }
            } else {
                var x = step / 2f
                while (x < width) {
                    var y = step / 2f
                    while (y < height) {
                        canvas.drawCircle(x, y, 1.6f * scaleFactor, p)
                        y += step
                    }
                    x += step
                }
            }
        }
    }

    if (isFilmStyle) {
        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(210, 255, 255, 255)
        }
        val holeLen = 8f * scaleFactor
        val holeThick = 5f * scaleFactor
        val step = 16f * scaleFactor
        val edge = 5f * scaleFactor
        if (orientation == StitchOrientation.VERTICAL) {
            val leftX = edge
            val rightX = width - edge - holeThick
            var y = 10f * scaleFactor
            while (y + holeLen < height - 6f * scaleFactor) {
                canvas.drawRoundRect(RectF(leftX, y, leftX + holeThick, y + holeLen), 1.5f * scaleFactor, 1.5f * scaleFactor, holePaint)
                canvas.drawRoundRect(RectF(rightX, y, rightX + holeThick, y + holeLen), 1.5f * scaleFactor, 1.5f * scaleFactor, holePaint)
                y += step
            }
        } else {
            val topY = edge
            val botY = height - edge - holeThick
            var x = 10f * scaleFactor
            while (x + holeLen < width - 6f * scaleFactor) {
                canvas.drawRoundRect(RectF(x, topY, x + holeLen, topY + holeThick), 1.5f * scaleFactor, 1.5f * scaleFactor, holePaint)
                canvas.drawRoundRect(RectF(x, botY, x + holeLen, botY + holeThick), 1.5f * scaleFactor, 1.5f * scaleFactor, holePaint)
                x += step
            }
        }
    }
}

internal suspend fun saveStitchedImage(
    context: Context,
    items: List<StitchItem>,
    orientation: StitchOrientation,
    style: StitchStyle,
    spacingPx: Float,
    outerMarginPx: Float,
    cornerRadiusPx: Float,
    borderWidthPx: Float,
    alignment: StitchAlignment,
    scaleMode: StitchScaleMode,
    background: StitchBackground,
    format: String
) = withContext(Dispatchers.IO) {
    val maxDimension = 4096
    val density = context.resources.displayMetrics.density

    val boundsList = items.map { item ->
        val (bw, bh) = readExifOrientedDimensions(context, item.uri) ?: return@map null
        val (rw, rh) = if (item.rotation % 180 != 0) Pair(bh, bw) else Pair(bw, bh)
        val keep = (1f - item.trimStart - item.trimEnd).coerceIn(0.4f, 1f)
        if (orientation == StitchOrientation.VERTICAL) {
            Pair(rw, (rh * keep).roundToInt().coerceAtLeast(1))
        } else {
            Pair((rw * keep).roundToInt().coerceAtLeast(1), rh)
        }
    }
    val validBounds = boundsList.filterNotNull()
    if (validBounds.isEmpty()) throw Exception("Could not read image dimensions")

    if (format == "PDF") {
        val pdfDocument = PdfDocument()
        try {
            items.forEachIndexed { pageIndex, item ->
                val (origW, origH) = boundsList.getOrNull(pageIndex) ?: return@forEachIndexed
                val scale = minOf(595f / origW, 842f / origH, 1f)
                val pageW = (origW * scale).roundToInt().coerceAtLeast(1)
                val pageH = (origH * scale).roundToInt().coerceAtLeast(1)

                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageIndex + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                drawStitchBackdropToCanvas(page.canvas, pageW, pageH, background, false, orientation, 1f)

                val bmp = decodeTransformedClipBitmap(context, item, pageW, pageH, orientation)
                if (bmp != null) {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    page.canvas.drawBitmap(
                        bmp,
                        android.graphics.Rect(0, 0, bmp.width, bmp.height),
                        android.graphics.Rect(0, 0, pageW, pageH),
                        paint
                    )
                    bmp.recycle()
                }
                pdfDocument.finishPage(page)
            }

            val filename = "stitch_${System.currentTimeMillis()}.pdf"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOCUMENTS + "/PhotonGallery_Stitch")
            }
            val resolver = context.contentResolver
            val outputUri = resolver.insert(MediaStore.Files.getContentUri("external"), values)
                ?: throw Exception("Failed to create PDF MediaStore entry")
            resolver.openOutputStream(outputUri)?.use { stream ->
                pdfDocument.writeTo(stream)
            } ?: throw Exception("Failed to open PDF output stream")
        } finally {
            pdfDocument.close()
        }
        return@withContext
    }

    // Export scale multiplier relative to preview dp -> high-res pixels (~1200..3000px)
    val exportScale = (
        maxOf(
            if (orientation == StitchOrientation.VERTICAL) validBounds.maxOf { it.first } else validBounds.maxOf { it.second },
            1080
        ).coerceAtMost(maxDimension) / (360f * density)
        ).coerceAtLeast(1f)

    val scaledGap = spacingPx * exportScale
    val scaledMargin = outerMarginPx * exportScale
    val scaledCorner = cornerRadiusPx * exportScale
    val scaledBorder = borderWidthPx * exportScale
    val filmSidePad = if (style == StitchStyle.FILM && orientation == StitchOrientation.VERTICAL) 16f * density * exportScale else 0f
    val filmVertPad = if (style == StitchStyle.FILM && orientation == StitchOrientation.HORIZONTAL) 16f * density * exportScale else 0f

    val padH = scaledMargin + filmSidePad
    val padV = scaledMargin + filmVertPad
    val totalGap = scaledGap * (validBounds.size - 1).coerceAtLeast(0)

    val isPolaroid = style == StitchStyle.POLAROID
    val isElevated = style == StitchStyle.SHADOW_CARDS

    val framePadL = if (isPolaroid || isElevated) maxOf(scaledBorder, if (isPolaroid) 4f * density * exportScale else 0f) else 0f
    val framePadB = if (isPolaroid) maxOf(scaledBorder, 4f * density * exportScale) * 2.8f else framePadL

    var (canvasWidth, canvasHeight) = if (orientation == StitchOrientation.VERTICAL) {
        val innerW = minOf(validBounds.maxOf { it.first }, maxDimension)
        val slotHeights = items.mapIndexedNotNull { idx, _ ->
            val (iw, ih) = boundsList[idx] ?: return@mapIndexedNotNull null
            val drawW = if (scaleMode == StitchScaleMode.FIT) minOf(iw, innerW) else innerW
            val picW = (drawW - framePadL * 2f).coerceAtLeast(1f)
            val picH = picW / iw.toFloat() * ih.toFloat()
            (picH + framePadL + framePadB).roundToInt()
        }
        val finalW = (innerW + padH * 2f).roundToInt().coerceAtLeast(1)
        val finalH = minOf((slotHeights.sum() + totalGap + padV * 2f).roundToInt(), maxDimension * 2).coerceAtLeast(1)
        Pair(finalW, finalH)
    } else {
        val innerH = minOf(validBounds.maxOf { it.second }, maxDimension)
        val slotWidths = items.mapIndexedNotNull { idx, _ ->
            val (iw, ih) = boundsList[idx] ?: return@mapIndexedNotNull null
            val drawH = if (scaleMode == StitchScaleMode.FIT) minOf(ih, innerH) else innerH
            val picH = (drawH - framePadL - framePadB).coerceAtLeast(1f)
            val picW = picH / ih.toFloat() * iw.toFloat()
            (picW + framePadL * 2f).roundToInt()
        }
        val finalW = minOf((slotWidths.sum() + totalGap + padH * 2f).roundToInt(), maxDimension * 2).coerceAtLeast(1)
        val finalH = (innerH + padV * 2f).roundToInt().coerceAtLeast(1)
        Pair(finalW, finalH)
    }

    val maxPixels = 16_777_216L
    val currentPixels = canvasWidth.toLong() * canvasHeight.toLong()
    val downscale = if (currentPixels > maxPixels) {
        kotlin.math.sqrt(maxPixels.toDouble() / currentPixels.toDouble()).toFloat()
    } else 1f
    canvasWidth = (canvasWidth * downscale).roundToInt().coerceAtLeast(1)
    canvasHeight = (canvasHeight * downscale).roundToInt().coerceAtLeast(1)

    val bitmap = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    drawStitchBackdropToCanvas(canvas, canvasWidth, canvasHeight, background, style == StitchStyle.FILM, orientation, density * exportScale * downscale)

    val effGap = scaledGap * downscale
    val effPadH = padH * downscale
    val effPadV = padV * downscale
    val effCorner = scaledCorner * downscale
    val effBorder = scaledBorder * downscale
    val effFramePadL = framePadL * downscale
    val effFramePadB = framePadB * downscale

    val innerContentW = (canvasWidth - effPadH * 2f).coerceAtLeast(1f)
    val innerContentH = (canvasHeight - effPadV * 2f).coerceAtLeast(1f)
    val maxValidCross = if (orientation == StitchOrientation.VERTICAL) validBounds.maxOf { it.first } else validBounds.maxOf { it.second }

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    var cursor = if (orientation == StitchOrientation.VERTICAL) effPadV else effPadH

    items.forEachIndexed { index, item ->
        val (origW, origH) = boundsList.getOrNull(index) ?: return@forEachIndexed

        val outerRect: RectF
        val picRect: RectF
        if (orientation == StitchOrientation.VERTICAL) {
            val slotW = if (scaleMode == StitchScaleMode.FIT) {
                innerContentW * (origW.toFloat() / maxValidCross.toFloat()).coerceIn(0.25f, 1f)
            } else innerContentW
            val picW = (slotW - effFramePadL * 2f).coerceAtLeast(1f)
            val picH = picW / origW.toFloat() * origH.toFloat()
            val slotH = picH + effFramePadL + effFramePadB

            val left = effPadH + when (alignment) {
                StitchAlignment.START -> 0f
                StitchAlignment.CENTER -> (innerContentW - slotW) / 2f
                StitchAlignment.END -> innerContentW - slotW
            }
            outerRect = RectF(left, cursor, left + slotW, cursor + slotH)
            picRect = RectF(left + effFramePadL, cursor + effFramePadL, left + slotW - effFramePadL, cursor + effFramePadL + picH)
            cursor += slotH + effGap
        } else {
            val slotH = if (scaleMode == StitchScaleMode.FIT) {
                innerContentH * (origH.toFloat() / maxValidCross.toFloat()).coerceIn(0.25f, 1f)
            } else innerContentH
            val picH = (slotH - effFramePadL - effFramePadB).coerceAtLeast(1f)
            val picW = picH / origH.toFloat() * origW.toFloat()
            val slotW = picW + effFramePadL * 2f

            val top = effPadV + when (alignment) {
                StitchAlignment.START -> 0f
                StitchAlignment.CENTER -> (innerContentH - slotH) / 2f
                StitchAlignment.END -> innerContentH - slotH
            }
            outerRect = RectF(cursor, top, cursor + slotW, top + slotH)
            picRect = RectF(cursor + effFramePadL, top + effFramePadL, cursor + effFramePadL + picW, top + effFramePadL + picH)
            cursor += slotW + effGap
        }

        if (isPolaroid || isElevated) {
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                setShadowLayer(
                    (if (isElevated) 8f else 4f) * density * exportScale * downscale,
                    0f,
                    2f * density * exportScale * downscale,
                    android.graphics.Color.argb(65, 0, 0, 0)
                )
            }
            canvas.drawRoundRect(outerRect, effCorner, effCorner, cardPaint)
        }

        val clipPath = Path().apply {
            addRoundRect(picRect, effCorner, effCorner, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        val bmp = decodeTransformedClipBitmap(context, item, picRect.width().roundToInt().coerceAtLeast(1), picRect.height().roundToInt().coerceAtLeast(1), orientation)
        if (bmp != null) {
            canvas.drawBitmap(
                bmp,
                android.graphics.Rect(0, 0, bmp.width, bmp.height),
                RectF(picRect),
                paint
            )
            bmp.recycle()
        }
        canvas.restore()

        if (!isPolaroid && !isElevated && effBorder > 0.5f) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = effBorder
                color = android.graphics.Color.WHITE
            }
            canvas.drawRoundRect(picRect, effCorner, effCorner, borderPaint)
        }
    }

    val mimeType = if (format == "PNG") "image/png" else "image/jpeg"
    val extension = if (format == "PNG") "png" else "jpg"
    val compressFormat = if (format == "PNG") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
    val quality = if (format == "PNG") 100 else 95

    val filename = "stitch_${System.currentTimeMillis()}.$extension"
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/PhotonGallery_Stitch")
    }
    val resolver = context.contentResolver
    val outputUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw Exception("Failed to create MediaStore entry")
    resolver.openOutputStream(outputUri)?.use { stream ->
        if (!bitmap.compress(compressFormat, quality, stream)) {
            throw Exception("Failed to compress bitmap to output stream")
        }
    } ?: throw Exception("Failed to open output stream")
    bitmap.recycle()

    val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>().build()
    WorkManager.getInstance(context).enqueueUniqueWork(
        "MediaSyncWorker",
        ExistingWorkPolicy.REPLACE,
        syncWorkRequest
    )
}
