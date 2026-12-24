package com.inferno.gallery.data

/**
 * Centralized bucket name constants used throughout the app.
 * Eliminates magic strings and prevents typo-related bugs.
 */
object BucketNames {
    const val ALL = "All"
    const val CAMERA = "Camera"
    const val VIDEOS = "Videos"
    const val FAVORITES = "Favorites"
    const val TRASH = "Trash"
    const val SCREENSHOTS = "Screenshots"
    const val SCREENRECORDINGS = "Screenrecordings"
    const val SCREEN_RECORDS = "Screen records"
    const val SCREEN_RECORDS_NO_SPACE = "Screenrecords"
    const val SCREEN_RECORD = "ScreenRecord"
    const val SCREENSHOT = "Screenshot"

    // Virtual buckets (not actual MediaStore bucket names)
    const val SEARCH_TEXT = "search_text"
    const val SEARCH_SMART = "search_smart"

    // Smart Media Types
    const val MEDIA_TYPE_RAW = "mediatype:raw"
    const val MEDIA_TYPE_PANORAMAS = "mediatype:panoramas"
    const val MEDIA_TYPE_SLOW_MO = "mediatype:slow_mo"
    const val MEDIA_TYPE_ANIMATIONS = "mediatype:animations"
    const val MEDIA_TYPE_NIGHT = "mediatype:night"
    const val MEDIA_TYPE_PHOTO_SPHERE = "mediatype:photo_sphere"
    const val MEDIA_TYPE_PORTRAIT = "mediatype:portrait"
    const val MEDIA_TYPE_MACRO = "mediatype:macro"
    const val MEDIA_TYPE_TIMELAPSE = "mediatype:timelapse"
    const val MEDIA_TYPE_MOTION_PHOTOS = "mediatype:motion_photos"
    const val MEDIA_TYPE_BURSTS = "mediatype:bursts"
    const val MEDIA_TYPE_ULTRA_HDR = "mediatype:ultra_hdr"
    const val MEDIA_TYPE_SELFIES = "mediatype:selfies"
    const val MEDIA_TYPE_STICKERS = "mediatype:stickers"

    // Smart Document Buckets
    const val DOC_BOOKS_MAGAZINES = "doc:books_magazines"
    const val DOC_EVENTS = "doc:events"
    const val DOC_IDS = "doc:ids"
    const val DOC_NOTES = "doc:notes"
    const val DOC_PAYMENTS = "doc:payments"
    const val DOC_RECEIPTS = "doc:receipts"
    const val DOC_SOCIAL = "doc:social"

    fun isRenameableAlbum(bucketName: String?): Boolean {
        if (bucketName.isNullOrBlank()) return false
        if (bucketName == ALL || bucketName == FAVORITES || bucketName == TRASH || bucketName == VIDEOS) return false
        if (bucketName.equals(SCREENSHOTS, ignoreCase = true) || bucketName.equals(SCREENSHOT, ignoreCase = true)) return false
        if (bucketName == SEARCH_TEXT || bucketName == SEARCH_SMART) return false
        if (bucketName.startsWith("place:") || bucketName.startsWith("doc:") || bucketName.startsWith("mediatype:") || bucketName.startsWith("dir:")) return false
        return true
    }

    fun supportsAlbumMediaFilter(bucketName: String?): Boolean {
        if (bucketName.isNullOrBlank()) return false
        if (bucketName == TRASH || bucketName == VIDEOS) return false
        if (bucketName == SEARCH_TEXT || bucketName == SEARCH_SMART) return false
        if (bucketName.startsWith("mediatype:") || bucketName.startsWith("doc:")) return false
        if (bucketName.equals(SCREENSHOTS, ignoreCase = true) || bucketName.equals(SCREENSHOT, ignoreCase = true)) return false
        return true
    }

    fun isFlatGridBucket(bucketName: String?): Boolean {
        if (bucketName.isNullOrBlank()) return false
        return bucketName == TRASH ||
            bucketName == SEARCH_SMART ||
            bucketName == SEARCH_TEXT ||
            bucketName.startsWith("doc:")
    }

    fun supportsFastScroller(bucketName: String?): Boolean = !isFlatGridBucket(bucketName)
}
