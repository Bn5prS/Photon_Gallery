@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.inferno.gallery.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import com.drew.imaging.ImageMetadataReader
import com.inferno.gallery.R
import com.inferno.gallery.data.model.ExifStripAction
import com.inferno.gallery.ui.GalleryItem
import com.inferno.gallery.ui.theme.ShapeEdgeTop
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.theme.ShapeSmall
import com.inferno.gallery.ui.utils.formatFileSize
import java.io.BufferedInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeepExifTag(
    val category: String,
    val tag: String,
    val value: String
)

data class DetailedExifData(
    // File & Format
    val fileName: String,
    val fileSizeBytes: Long,
    val mimeType: String?,
    val formatDescription: String,
    val dateCreated: Long?,
    val dateModified: Long?,
    val storagePath: String,
    val albumName: String,

    // Resolution & Geometry
    val width: Int,
    val height: Int,
    val resolutionString: String,
    val megapixelsString: String,
    val aspectRatioString: String,
    val colorSpace: String?,
    val orientation: String?,
    val isUltraHdr: Boolean = false,

    // Camera & Optics
    val cameraMaker: String?,
    val cameraModel: String?,
    val lensModel: String?,
    val software: String?,
    val aperture: String?,
    val iso: String?,
    val shutterSpeed: String?,
    val focalLength: String?,
    val focalLength35mm: String?,
    val flash: String?,
    val whiteBalance: String?,
    val exposureMode: String?,
    val meteringMode: String?,

    // GPS & Location
    val latitude: Double?,
    val longitude: Double?,
    val altitude: Double?,
    val formattedCoordinates: String?,

    // Video Specific (if video)
    val isVideo: Boolean,
    val durationMs: Long?,
    val bitrate: Long?,

    // All extracted raw tags
    val allTags: List<DeepExifTag>,
    val hasSensitiveMetadata: Boolean = true
)

internal fun isSensitiveMetadataCategory(category: String): Boolean {
    return category.startsWith("Exif", ignoreCase = true) ||
        category.startsWith("GPS", ignoreCase = true) ||
        category.startsWith("MakerNote", ignoreCase = true) ||
        category.startsWith("XMP", ignoreCase = true) ||
        category.startsWith("IPTC", ignoreCase = true) ||
        category.startsWith("Photoshop", ignoreCase = true) ||
        category.startsWith("Thumbnail", ignoreCase = true) ||
        category.startsWith("Color & ICC", ignoreCase = true)
}

internal fun mapDirectoryCategory(rawName: String): String {
    val lower = rawName.lowercase(Locale.ROOT)
    return when {
        lower.contains("subifd") -> "Exif SubIFD (Optics & Shot)"

        lower.contains("ifd0") -> "Exif IFD0 (Device & Hardware)"

        lower.contains("gps") -> "GPS & Location"

        lower.contains("makernote") -> {
            val brand = rawName.replace("Makernote", "", ignoreCase = true)
                .replace("Maker Note", "", ignoreCase = true).trim()
            if (brand.isNotBlank()) "MakerNote ($brand)" else "MakerNote"
        }

        lower.contains("xmp") -> "XMP & Computational Photo"

        lower.contains("icc") -> "Color & ICC Profile"

        lower.contains("iptc") -> "IPTC & Editorial"

        lower.contains("photoshop") -> "Photoshop & Adjustments"

        lower.contains("mp4") || lower.contains("quicktime") -> "Video & Audio Tracks"

        lower.contains("thumbnail") -> "Thumbnail Metadata"

        lower.contains("file type") || lower.contains("file") -> "File & Format"

        else -> rawName.trim()
    }
}

// ── Extraction Helper ─────────────────────────────────────────────────────────

suspend fun extractDetailedExif(context: Context, item: GalleryItem): DetailedExifData = withContext(Dispatchers.IO) {
    val uri = item.uri
    val allTagsList = mutableListOf<DeepExifTag>()
    val seenTagKeys = mutableSetOf<String>()

    fun addTag(category: String, tag: String, value: String) {
        val cleanCat = category.trim()
        val cleanTag = tag.trim()
        val cleanVal = value.trim()
        if (cleanVal.isBlank()) return
        val key = "${cleanCat.lowercase(Locale.ROOT)}_${cleanTag.lowercase(Locale.ROOT)}"
        if (seenTagKeys.add(key)) {
            allTagsList.add(DeepExifTag(cleanCat, cleanTag, cleanVal))
        }
    }

    var make: String? = null
    var model: String? = null
    var lensModel: String? = null
    var software: String? = null
    var aperture: String? = null
    var iso: String? = null
    var shutterSpeed: String? = null
    var focalLength: String? = null
    var focalLength35mm: String? = null
    var flash: String? = null
    var whiteBalance: String? = null
    var exposureMode: String? = null
    var meteringMode: String? = null
    var colorSpaceStr: String? = null
    var orientationStr: String? = null
    var lat: Double? = null
    var lng: Double? = null
    var alt: Double? = null
    var dateCreatedParsed: Long? = null
    var imgW = 0
    var imgH = 0

    // 1. Surgical deep metadata extraction via Drew Noakes metadata-extractor
    try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedInputStream(stream).use { buffered ->
                val metadata = ImageMetadataReader.readMetadata(buffered)
                for (directory in metadata.directories) {
                    val category = mapDirectoryCategory(directory.name)
                    for (tag in directory.tags) {
                        val tagName = tag.tagName?.trim() ?: "Tag 0x${Integer.toHexString(tag.tagType)}"
                        val desc = tag.description?.trim()
                        if (!desc.isNullOrBlank()) {
                            addTag(category, tagName, desc)

                            // Pick up high-value metadata values directly with rich decoded descriptions
                            when {
                                category.contains("SubIFD") && tagName.contains("Flash", ignoreCase = true) && flash == null -> flash = desc
                                category.contains("SubIFD") && tagName.contains("White Balance", ignoreCase = true) && whiteBalance == null -> whiteBalance = desc
                                category.contains("SubIFD") && tagName.contains("Exposure Mode", ignoreCase = true) && exposureMode == null -> exposureMode = desc
                                category.contains("SubIFD") && tagName.contains("Metering Mode", ignoreCase = true) && meteringMode == null -> meteringMode = desc
                                category.contains("SubIFD") && (tagName.contains("Lens Model", ignoreCase = true) || tagName.contains("Lens Specification", ignoreCase = true)) && lensModel == null -> lensModel = desc
                                category.contains("Color") && tagName.contains("Profile Description", ignoreCase = true) && colorSpaceStr == null -> colorSpaceStr = desc
                            }
                        }
                    }
                }
            }
        }
    } catch (_: Exception) {}

    // 2. Video track, codec & color standard extraction via MediaMetadataRetriever (if video)
    var videoDurationMs: Long? = null
    var videoBitrate: Long? = null
    if (item.isVideo) {
        try {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                val cat = "Video & Audio Tracks"

                videoDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                videoBitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
                if (imgW <= 0) imgW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                if (imgH <= 0) imgH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0

                fun addVideoTag(tag: String, keyCode: Int, transform: ((String) -> String)? = null) {
                    retriever.extractMetadata(keyCode)?.trim()?.takeIf { it.isNotBlank() }?.let { v ->
                        val display = transform?.invoke(v) ?: v
                        addTag(cat, tag, display)
                    }
                }

                addVideoTag(context.getString(R.string.exif_vtag_duration), MediaMetadataRetriever.METADATA_KEY_DURATION) { ms ->
                    val sec = (ms.toLongOrNull() ?: 0L) / 1000
                    String.format(Locale.US, "%02d:%02d (%s ms)", sec / 60, sec % 60, ms)
                }
                addVideoTag(context.getString(R.string.exif_vtag_resolution), MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH) { w ->
                    val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT) ?: "?"
                    "$w × $h px"
                }
                addVideoTag(context.getString(R.string.exif_vtag_bitrate), MediaMetadataRetriever.METADATA_KEY_BITRATE) { bps ->
                    val kbps = (bps.toLongOrNull() ?: 0L) / 1000
                    "$kbps kbps"
                }
                addVideoTag(context.getString(R.string.exif_vtag_rotation), MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) { "$it°" }
                addVideoTag(context.getString(R.string.exif_vtag_mime), MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                addVideoTag(context.getString(R.string.exif_vtag_fps), MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE) { "$it fps" }
                addVideoTag(context.getString(R.string.exif_vtag_date), MediaMetadataRetriever.METADATA_KEY_DATE)
                addVideoTag(context.getString(R.string.exif_vtag_location), MediaMetadataRetriever.METADATA_KEY_LOCATION)
                addVideoTag(context.getString(R.string.exif_vtag_tracks), MediaMetadataRetriever.METADATA_KEY_NUM_TRACKS)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    addVideoTag(context.getString(R.string.exif_vtag_color_std), MediaMetadataRetriever.METADATA_KEY_COLOR_STANDARD)
                    addVideoTag(context.getString(R.string.exif_vtag_color_transfer), MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)
                    addVideoTag(context.getString(R.string.exif_vtag_color_range), MediaMetadataRetriever.METADATA_KEY_COLOR_RANGE)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    addVideoTag(context.getString(R.string.exif_vtag_frame_count), MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                }
            }
        } catch (_: Exception) {}
    }

    // 3. AndroidX ExifInterface for standard fields & GPS coordinates
    try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)

            if (make == null) make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()
            if (model == null) model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()
            if (lensModel == null) lensModel = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)?.trim()
            if (software == null) software = exif.getAttribute(ExifInterface.TAG_SOFTWARE)?.trim()

            if (aperture == null) {
                val fNum = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
                aperture = if (fNum > 0.0) {
                    "f/${formatCleanDecimal(fNum)}"
                } else {
                    exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
                        val parsed = parseExifRationalOrDouble(raw)
                        if (parsed != null && parsed > 0.0) "f/${formatCleanDecimal(parsed)}" else "f/$raw"
                    }
                }
            }
            if (iso == null) {
                iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                    ?.trim()
                    ?.removePrefix("ISO")
                    ?.removePrefix("iso")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }

            val exposureTime = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)
            if (exposureTime > 0.0 && shutterSpeed == null) {
                shutterSpeed = when {
                    exposureTime < 1.0 -> "1/${(1.0 / exposureTime).roundToInt().coerceAtLeast(1)}s"
                    else -> "${formatCleanDecimal(exposureTime)}s"
                }
            }

            if (focalLength == null) {
                val flVal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0)
                focalLength = if (flVal > 0.0) {
                    "${formatCleanDecimal(flVal, maxDecimals = 1)} mm"
                } else {
                    exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.trim()?.let { raw ->
                        val parsed = parseExifRationalOrDouble(raw)
                        if (parsed != null && parsed > 0.0) "${formatCleanDecimal(parsed, maxDecimals = 1)} mm" else null
                    }
                }
            }
            if (focalLength35mm == null) {
                val fl35 = exif.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, 0)
                focalLength35mm = if (fl35 > 0) "$fl35 mm" else null
            }

            val flashVal = exif.getAttributeInt(ExifInterface.TAG_FLASH, -1)
            if (flashVal != -1 && flash == null) {
                flash = context.getString(if (flashVal and 1 != 0) R.string.exif_flash_fired else R.string.exif_flash_no_fire)
            }

            val wbVal = exif.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1)
            if (wbVal != -1 && whiteBalance == null) {
                whiteBalance = context.getString(
                    if (wbVal == ExifInterface.WHITE_BALANCE_AUTO.toInt()) R.string.exif_val_auto
                    else R.string.exif_val_manual
                )
            }

            val expModeVal = exif.getAttributeInt(ExifInterface.TAG_EXPOSURE_MODE, -1)
            if (expModeVal != -1 && exposureMode == null) {
                exposureMode = context.getString(
                    when (expModeVal) {
                        ExifInterface.EXPOSURE_MODE_AUTO.toInt() -> R.string.exif_exp_auto
                        ExifInterface.EXPOSURE_MODE_MANUAL.toInt() -> R.string.exif_exp_manual
                        else -> R.string.exif_exp_bracket
                    }
                )
            }

            val meterVal = exif.getAttributeInt(ExifInterface.TAG_METERING_MODE, -1)
            if (meterVal != -1 && meteringMode == null) {
                meteringMode = context.getString(
                    when (meterVal) {
                        1 -> R.string.exif_meter_avg
                        2 -> R.string.exif_meter_center
                        3 -> R.string.exif_meter_spot
                        4 -> R.string.exif_meter_multispot
                        5 -> R.string.exif_meter_pattern
                        6 -> R.string.exif_meter_partial
                        else -> R.string.exif_meter_other
                    }
                )
            }

            val csVal = exif.getAttributeInt(ExifInterface.TAG_COLOR_SPACE, -1)
            if (csVal != -1 && colorSpaceStr == null) {
                colorSpaceStr = if (csVal == 1) "sRGB" else "Adobe RGB"
            }

            val orientVal = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
            orientationStr = when (orientVal) {
                ExifInterface.ORIENTATION_NORMAL -> context.getString(R.string.exif_orient_normal_0)
                ExifInterface.ORIENTATION_ROTATE_90 -> context.getString(R.string.exif_orient_cw_90)
                ExifInterface.ORIENTATION_ROTATE_180 -> "180°"
                ExifInterface.ORIENTATION_ROTATE_270 -> context.getString(R.string.exif_orient_cw_270)
                else -> context.getString(R.string.exif_orient_normal)
            }

            if (imgW <= 0) imgW = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
            if (imgH <= 0) imgH = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)

            val latLong = exif.latLong
            if (latLong != null && latLong.size >= 2) {
                lat = latLong[0]
                lng = latLong[1]
            }
            alt = exif.getAltitude(0.0).takeIf { it != 0.0 }

            val dateOrigStr = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            if (dateOrigStr != null) {
                try {
                    val sdf = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
                    dateCreatedParsed = sdf.parse(dateOrigStr)?.time
                } catch (_: Exception) {}
            }
        }
    } catch (_: Exception) {}

    // Fallback image dimensions from BitmapFactory or MediaStore if EXIF was empty
    if (imgW <= 0 || imgH <= 0) {
        try {
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                android.graphics.BitmapFactory.decodeStream(it, null, opts)
            }
            imgW = opts.outWidth
            imgH = opts.outHeight
        } catch (_: Exception) {}
    }

    val resStr = if (imgW > 0 && imgH > 0) "$imgW × $imgH px" else context.getString(R.string.exif_unknown_resolution)
    val mpStr = if (imgW > 0 && imgH > 0) {
        val mp = (imgW.toLong() * imgH.toLong()) / 1_000_000.0
        String.format(Locale.US, "%.1f MP", mp)
    } else ""

    val aspectStr = if (imgW > 0 && imgH > 0) {
        val gcd = computeGcd(imgW, imgH)
        val wRatio = imgW / gcd
        val hRatio = imgH / gcd
        if (wRatio <= 20 && hRatio <= 20) "$wRatio:$hRatio" else String.format(Locale.US, "%.2f:1", imgW.toFloat() / imgH.toFloat())
    } else ""

    val extension = item.name.substringAfterLast(".", "").uppercase(Locale.US)
    val formatDesc = when {
        item.isVideo -> context.getString(R.string.exif_fmt_video, extension)
        extension in listOf("JPG", "JPEG") -> context.getString(R.string.exif_fmt_jpeg)
        extension == "PNG" -> context.getString(R.string.exif_fmt_png)
        extension == "WEBP" -> context.getString(R.string.exif_fmt_webp)
        extension == "HEIC" -> context.getString(R.string.exif_fmt_heic)
        extension in listOf("DNG", "RAW", "CR2", "NEF") -> context.getString(R.string.exif_fmt_raw)
        extension == "GIF" -> context.getString(R.string.exif_fmt_gif)
        else -> context.getString(R.string.exif_fmt_file, extension)
    }

    val album = item.path.substringBeforeLast("/", "").substringAfterLast("/", "Gallery")

    val finalLat = lat
    val finalLng = lng
    val formattedCoords = if (finalLat != null && finalLng != null) {
        val latDir = if (finalLat >= 0) "N" else "S"
        val lngDir = if (finalLng >= 0) "E" else "W"
        "${String.format(Locale.US, "%.5f", kotlin.math.abs(finalLat))}° $latDir, ${String.format(Locale.US, "%.5f", kotlin.math.abs(finalLng))}° $lngDir"
    } else null

    val isGainmapPresent = allTagsList.any {
        it.tag.contains("GainMap", ignoreCase = true) ||
            it.value.contains("GainMap", ignoreCase = true) ||
            it.value.contains("hdr-gain-map", ignoreCase = true) ||
            it.value.contains("hdrgm", ignoreCase = true)
    }

    // Populate fallback tags from ExifInterface & file metadata so Deep Metadata Inspector
    // is never empty ("0") when metadata-extractor skips an Ultra HDR / gainmap stream.
    make?.let { addTag("Exif IFD0 (Device & Hardware)", "Make", it) }
    model?.let { addTag("Exif IFD0 (Device & Hardware)", "Model", it) }
    software?.let { addTag("Exif IFD0 (Device & Hardware)", "Software", it) }
    orientationStr?.let { addTag("Exif IFD0 (Device & Hardware)", "Orientation", it) }
    lensModel?.let { addTag("Exif SubIFD (Optics & Shot)", "Lens Model", it) }
    aperture?.let { addTag("Exif SubIFD (Optics & Shot)", "Aperture", it) }
    shutterSpeed?.let { addTag("Exif SubIFD (Optics & Shot)", "Exposure Time", it) }
    iso?.let { addTag("Exif SubIFD (Optics & Shot)", "ISO Speed Ratings", it) }
    focalLength?.let { addTag("Exif SubIFD (Optics & Shot)", "Focal Length", it) }
    focalLength35mm?.let { addTag("Exif SubIFD (Optics & Shot)", "Focal Length (35mm)", it) }
    flash?.let { addTag("Exif SubIFD (Optics & Shot)", "Flash", it) }
    whiteBalance?.let { addTag("Exif SubIFD (Optics & Shot)", "White Balance", it) }
    exposureMode?.let { addTag("Exif SubIFD (Optics & Shot)", "Exposure Mode", it) }
    meteringMode?.let { addTag("Exif SubIFD (Optics & Shot)", "Metering Mode", it) }
    colorSpaceStr?.let { addTag("Color & ICC Profile", "Color Space", it) }
    formattedCoords?.let { addTag("GPS & Location", "Coordinates", it) }
    alt?.let { addTag("GPS & Location", "Altitude", "${formatCleanDecimal(it, maxDecimals = 1)} m") }
    addTag("File & Format", "File Name", item.name)
    addTag("File & Format", "Format", formatDesc)
    if (imgW > 0 && imgH > 0) addTag("File & Format", "Dimensions", resStr)
    addTag("File & Format", "File Size", formatFileSize(item.size))

    val hasSensitive = allTagsList.any { isSensitiveMetadataCategory(it.category) } ||
        make != null || model != null || lensModel != null || software != null ||
        aperture != null || iso != null || shutterSpeed != null || focalLength != null ||
        lat != null || lng != null || dateCreatedParsed != null

    DetailedExifData(
        fileName = item.name,
        fileSizeBytes = item.size,
        mimeType = if (item.isVideo) "video/*" else "image/${extension.lowercase()}",
        formatDescription = formatDesc,
        dateCreated = dateCreatedParsed ?: (if (item.dateAdded > 0) item.dateAdded * 1000L else item.dateModified * 1000L),
        dateModified = if (item.dateModified > 0) item.dateModified * 1000L else item.dateAdded * 1000L,
        storagePath = item.path,
        albumName = album,
        width = imgW,
        height = imgH,
        resolutionString = resStr,
        megapixelsString = mpStr,
        aspectRatioString = aspectStr,
        colorSpace = colorSpaceStr,
        orientation = orientationStr,
        isUltraHdr = isGainmapPresent,
        cameraMaker = make,
        cameraModel = model,
        lensModel = lensModel,
        software = software,
        aperture = aperture,
        iso = iso,
        shutterSpeed = shutterSpeed,
        focalLength = focalLength,
        focalLength35mm = focalLength35mm,
        flash = flash,
        whiteBalance = whiteBalance,
        exposureMode = exposureMode,
        meteringMode = meteringMode,
        latitude = lat,
        longitude = lng,
        altitude = alt,
        formattedCoordinates = formattedCoords,
        isVideo = item.isVideo,
        durationMs = videoDurationMs,
        bitrate = videoBitrate,
        allTags = allTagsList,
        hasSensitiveMetadata = hasSensitive
    )
}

internal fun parseExifRationalOrDouble(raw: String): Double? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val slashIdx = trimmed.indexOf('/')
    if (slashIdx > 0 && slashIdx < trimmed.lastIndex) {
        val num = trimmed.substring(0, slashIdx).trim().toDoubleOrNull() ?: return null
        val den = trimmed.substring(slashIdx + 1).trim().toDoubleOrNull() ?: return null
        if (den == 0.0) return null
        return num / den
    }
    return trimmed.toDoubleOrNull()
}

internal fun formatCleanDecimal(value: Double, maxDecimals: Int = 2): String {
    val pattern = "%.${maxDecimals}f"
    return String.format(Locale.US, pattern, value)
        .trimEnd('0')
        .trimEnd('.')
}

internal fun formatCameraDisplayName(maker: String?, model: String?): String {
    fun stripRedundantParen(s: String): String {
        val trimmed = s.trim()
        val match = Regex("""^(.+?)\s*\(([^)]+)\)$""").matchEntire(trimmed) ?: return trimmed
        val base = match.groupValues[1].trim()
        val inner = match.groupValues[2].trim()
        return if (base.equals(inner, ignoreCase = true)) base else trimmed
    }

    val cleanMaker = maker?.let(::stripRedundantParen)?.takeIf { it.isNotBlank() }
    val cleanModel = model?.let(::stripRedundantParen)?.takeIf { it.isNotBlank() }
    return when {
        cleanMaker == null && cleanModel == null -> ""

        cleanMaker == null -> cleanModel!!

        cleanModel == null -> cleanMaker

        cleanModel.contains(cleanMaker, ignoreCase = true) -> cleanModel

        cleanMaker.contains(cleanModel, ignoreCase = true) -> cleanMaker

        // Some OEM/GCam EXIF headers swap Make & Model (e.g. Make="I2214", Model="vivo")
        cleanMaker.any { it.isDigit() } && cleanModel.none { it.isDigit() } -> "$cleanModel $cleanMaker"

        else -> "$cleanMaker $cleanModel"
    }
}

internal fun formatBitrateText(bps: Long): String {
    return if (bps >= 1_000_000L) {
        "${formatCleanDecimal(bps / 1_000_000.0, maxDecimals = 1)} Mbps"
    } else {
        "${(bps / 1000L).coerceAtLeast(1L)} kbps"
    }
}

internal fun computeGcd(a: Int, b: Int): Int {
    var n1 = a
    var n2 = b
    while (n2 != 0) {
        val temp = n2
        n2 = n1 % n2
        n1 = temp
    }
    return if (n1 > 0) n1 else 1
}

// ── ExifDetailsSheet Composable ───────────────────────────────────────────────

@Composable
fun StripExifConfirmationDialog(
    onDismiss: () -> Unit,
    onConfirm: (action: ExifStripAction, rememberChoice: Boolean) -> Unit
) {
    var selectedOption by remember { mutableStateOf(ExifStripAction.SAVE_AS_COPY) }
    var rememberChoice by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ShapeExtraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = stringResource(R.string.dialog_exif_strip_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.dialog_exif_strip_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Option 1: Save as copy
                Surface(
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    color = if (selectedOption == ExifStripAction.SAVE_AS_COPY)
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        .clickable { selectedOption = ExifStripAction.SAVE_AS_COPY }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedOption == ExifStripAction.SAVE_AS_COPY,
                            onClick = { selectedOption = ExifStripAction.SAVE_AS_COPY }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.dialog_exif_strip_option_copy),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.dialog_exif_strip_option_copy_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Option 2: Overwrite original
                Surface(
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
                    color = if (selectedOption == ExifStripAction.OVERWRITE_ORIGINAL)
                        MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                        .clickable { selectedOption = ExifStripAction.OVERWRITE_ORIGINAL }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedOption == ExifStripAction.OVERWRITE_ORIGINAL,
                            onClick = { selectedOption = ExifStripAction.OVERWRITE_ORIGINAL }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.dialog_exif_strip_option_overwrite),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.dialog_exif_strip_option_overwrite_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Checkbox: Remember my choice
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ShapeSmall)
                        .clickable { rememberChoice = !rememberChoice }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = rememberChoice,
                        onCheckedChange = { rememberChoice = it }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.dialog_exif_strip_remember),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedOption, rememberChoice) },
                shape = ShapeFull,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedOption == ExifStripAction.OVERWRITE_ORIGINAL)
                        MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                )
            ) {
                Text(
                    text = stringResource(
                        if (selectedOption == ExifStripAction.OVERWRITE_ORIGINAL) R.string.exif_strip_btn_overwrite
                        else R.string.exif_strip_btn_copy
                    ),
                    fontWeight = FontWeight.Medium
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

// ── Deep Metadata Inspector Modal Sheet (Approach A) ─────────────────────────

@Composable
internal fun DeepMetadataInspectorSheet(
    allTags: List<DeepExifTag>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    val categories = remember(allTags) {
        allTags.map { it.category }.distinct()
    }

    val filteredTags = remember(searchQuery, selectedCategory, allTags) {
        allTags.filter { item ->
            (selectedCategory == null || item.category.equals(selectedCategory, ignoreCase = true)) &&
                (
                    searchQuery.isBlank() ||
                        item.tag.contains(searchQuery, ignoreCase = true) ||
                        item.value.contains(searchQuery, ignoreCase = true) ||
                        item.category.contains(searchQuery, ignoreCase = true)
                    )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = ShapeEdgeTop,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            // Header with Copy All
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = stringResource(R.string.exif_deep_metadata_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    val hasSensitiveTags = remember(allTags) { allTags.any { isSensitiveMetadataCategory(it.category) } }
                    Text(
                        text = stringResource(
                            if (hasSensitiveTags) R.string.exif_tags_available else R.string.exif_tags_clean_only,
                            filteredTags.size
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val formattedDump = filteredTags.joinToString("\n") { "[${it.category}] ${it.tag} = ${it.value}" }
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("EXIF Dump", formattedDump))
                        Toast.makeText(context, resources.getString(R.string.exif_all_copied), Toast.LENGTH_SHORT).show()
                    },
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_content_copy),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.exif_copy_all),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Borderless tonal search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                placeholder = { Text(stringResource(R.string.exif_filter_tags), style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_search),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                contentDescription = stringResource(R.string.cd_clear_search),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = ShapeFull,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                )
            )

            // Borderless tonal category chips
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    val isAll = selectedCategory == null
                    Surface(
                        onClick = { selectedCategory = null },
                        shape = ShapeFull,
                        color = if (isAll) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (isAll) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Text(
                            text = stringResource(R.string.exif_chip_all, allTags.size),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isAll) FontWeight.SemiBold else FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
                items(categories) { category ->
                    val count = remember(category, allTags) {
                        allTags.count { it.category.equals(category, ignoreCase = true) }
                    }
                    val displayCat = localizeExifCategory(category)
                    val isSelected = selectedCategory == category
                    Surface(
                        onClick = { selectedCategory = if (isSelected) null else category },
                        shape = ShapeFull,
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Text(
                            text = "$displayCat ($count)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Densely packed 2-column tabular view inside a unified Surface
            if (filteredTags.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            stringResource(R.string.exif_empty_search, searchQuery)
                        } else {
                            stringResource(R.string.exif_empty_category)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Surface(
                    shape = ShapeLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        itemsIndexed(filteredTags, key = { index, tag -> "${tag.category}_${tag.tag}_$index" }) { index, tagItem ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText(tagItem.tag, tagItem.value))
                                            Toast.makeText(context, resources.getString(R.string.toast_tag_copied, tagItem.tag), Toast.LENGTH_SHORT).show()
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText(tagItem.tag, "[${tagItem.category}] ${tagItem.tag} = ${tagItem.value}"))
                                            Toast.makeText(context, resources.getString(R.string.toast_tag_entry_copied, tagItem.tag), Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = tagItem.tag,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.width(135.dp),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = tagItem.value,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            lineHeight = 16.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (index < filteredTags.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

// ── Reusable Component Helpers ────────────────────────────────────────────────

@Composable
fun DetailKeyValueRowTight(
    label: String,
    value: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    labelWidth: Dp = 100.dp
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.5.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier
                    .size(16.dp)
                    .padding(top = 2.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(labelWidth),
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

internal fun formatFullTimestamp(timestamp: Long): String {
    return SimpleDateFormat("dd MMMM yyyy, hh:mm:ss a", Locale.getDefault()).format(Date(timestamp))
}

internal fun formatFileSize(sizeBytes: Long): String {
    return when {
        sizeBytes < 1024 -> "$sizeBytes B"
        sizeBytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", sizeBytes / 1024.0)
        sizeBytes < 1024 * 1024 * 1024 -> String.format(Locale.US, "%.2f MB", sizeBytes / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", sizeBytes / (1024.0 * 1024.0 * 1024.0))
    }
}

@Composable
internal fun localizeExifCategory(category: String): String = when {
    category == "Exif SubIFD (Optics & Shot)" -> stringResource(R.string.exif_cat_subifd)

    category == "Exif IFD0 (Device & Hardware)" -> stringResource(R.string.exif_cat_ifd0)

    category == "GPS & Location" -> stringResource(R.string.exif_cat_gps)

    category == "MakerNote" -> stringResource(R.string.exif_cat_makernote)

    category.startsWith("MakerNote (") && category.endsWith(")") ->
        stringResource(R.string.exif_cat_makernote_brand, category.removePrefix("MakerNote (").removeSuffix(")"))

    category == "XMP & Computational Photo" -> stringResource(R.string.exif_cat_xmp)

    category == "Color & ICC Profile" -> stringResource(R.string.exif_cat_icc)

    category == "IPTC & Editorial" -> stringResource(R.string.exif_cat_iptc)

    category == "Photoshop & Adjustments" -> stringResource(R.string.exif_cat_photoshop)

    category == "Video & Audio Tracks" -> stringResource(R.string.exif_cat_video_audio)

    category == "Thumbnail Metadata" -> stringResource(R.string.exif_cat_thumbnail)

    category == "File & Format" -> stringResource(R.string.exif_cat_file_format)

    else -> category
}
