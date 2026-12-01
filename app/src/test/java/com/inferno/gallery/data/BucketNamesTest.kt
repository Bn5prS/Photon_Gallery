package com.inferno.gallery.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BucketNamesTest {

    @Test
    fun supportsAlbumMediaFilter_hidesRedundantBuckets() {
        assertFalse(BucketNames.supportsAlbumMediaFilter(null))
        assertFalse(BucketNames.supportsAlbumMediaFilter(""))
        assertFalse(BucketNames.supportsAlbumMediaFilter("   "))
        assertFalse(BucketNames.supportsAlbumMediaFilter(BucketNames.TRASH))
        assertFalse(BucketNames.supportsAlbumMediaFilter(BucketNames.VIDEOS))
        assertFalse(BucketNames.supportsAlbumMediaFilter(BucketNames.SEARCH_TEXT))
        assertFalse(BucketNames.supportsAlbumMediaFilter(BucketNames.SEARCH_SMART))
        assertFalse(BucketNames.supportsAlbumMediaFilter(BucketNames.SCREENSHOTS))
        assertFalse(BucketNames.supportsAlbumMediaFilter(BucketNames.SCREENSHOT))
        assertFalse(BucketNames.supportsAlbumMediaFilter("screenshots"))

        val mediaTypes = listOf(
            BucketNames.MEDIA_TYPE_RAW,
            BucketNames.MEDIA_TYPE_PANORAMAS,
            BucketNames.MEDIA_TYPE_SLOW_MO,
            BucketNames.MEDIA_TYPE_ANIMATIONS,
            BucketNames.MEDIA_TYPE_NIGHT,
            BucketNames.MEDIA_TYPE_PHOTO_SPHERE,
            BucketNames.MEDIA_TYPE_PORTRAIT,
            BucketNames.MEDIA_TYPE_MACRO,
            BucketNames.MEDIA_TYPE_TIMELAPSE
        )
        mediaTypes.forEach { assertFalse("Expected false for $it", BucketNames.supportsAlbumMediaFilter(it)) }

        val docBuckets = listOf(
            BucketNames.DOC_BOOKS_MAGAZINES,
            BucketNames.DOC_EVENTS,
            BucketNames.DOC_IDS,
            BucketNames.DOC_NOTES,
            BucketNames.DOC_PAYMENTS,
            BucketNames.DOC_RECEIPTS,
            BucketNames.DOC_SOCIAL
        )
        docBuckets.forEach { assertFalse("Expected false for $it", BucketNames.supportsAlbumMediaFilter(it)) }
    }

    @Test
    fun supportsAlbumMediaFilter_keepsMixedMediaBuckets() {
        assertTrue(BucketNames.supportsAlbumMediaFilter(BucketNames.CAMERA))
        assertTrue(BucketNames.supportsAlbumMediaFilter("WhatsApp Images"))
        assertTrue(BucketNames.supportsAlbumMediaFilter(BucketNames.FAVORITES))
        assertTrue(BucketNames.supportsAlbumMediaFilter("place:Tokyo"))
    }

    @Test
    fun isFlatGridBucket_andSupportsFastScroller_matchUtilityBuckets() {
        assertTrue(BucketNames.isFlatGridBucket(BucketNames.TRASH))
        assertTrue(BucketNames.isFlatGridBucket(BucketNames.SEARCH_SMART))
        assertTrue(BucketNames.isFlatGridBucket(BucketNames.SEARCH_TEXT))
        assertTrue(BucketNames.isFlatGridBucket(BucketNames.DOC_RECEIPTS))
        assertTrue(BucketNames.isFlatGridBucket(BucketNames.DOC_PAYMENTS))
        assertTrue(BucketNames.isFlatGridBucket(BucketNames.DOC_IDS))

        assertFalse(BucketNames.supportsFastScroller(BucketNames.TRASH))
        assertFalse(BucketNames.supportsFastScroller(BucketNames.SEARCH_SMART))
        assertFalse(BucketNames.supportsFastScroller(BucketNames.SEARCH_TEXT))
        assertFalse(BucketNames.supportsFastScroller(BucketNames.DOC_NOTES))

        assertFalse(BucketNames.isFlatGridBucket(null))
        assertFalse(BucketNames.isFlatGridBucket(BucketNames.CAMERA))
        assertFalse(BucketNames.isFlatGridBucket(BucketNames.FAVORITES))
        assertFalse(BucketNames.isFlatGridBucket("place:Tokyo"))
        assertFalse(BucketNames.isFlatGridBucket(BucketNames.MEDIA_TYPE_RAW))

        assertTrue(BucketNames.supportsFastScroller(null))
        assertTrue(BucketNames.supportsFastScroller(BucketNames.CAMERA))
        assertTrue(BucketNames.supportsFastScroller(BucketNames.FAVORITES))
        assertTrue(BucketNames.supportsFastScroller("place:Tokyo"))
        assertTrue(BucketNames.supportsFastScroller(BucketNames.MEDIA_TYPE_RAW))
    }

    @Test
    fun isRenameableAlbum_guardsVirtualAndSpecialBuckets() {
        assertFalse(BucketNames.isRenameableAlbum(null))
        assertFalse(BucketNames.isRenameableAlbum(""))
        assertFalse(BucketNames.isRenameableAlbum(BucketNames.ALL))
        assertFalse(BucketNames.isRenameableAlbum(BucketNames.FAVORITES))
        assertFalse(BucketNames.isRenameableAlbum(BucketNames.TRASH))
        assertFalse(BucketNames.isRenameableAlbum(BucketNames.VIDEOS))
        assertFalse(BucketNames.isRenameableAlbum(BucketNames.SCREENSHOTS))
        assertFalse(BucketNames.isRenameableAlbum(BucketNames.SCREENSHOT))
        assertFalse(BucketNames.isRenameableAlbum(BucketNames.SEARCH_TEXT))
        assertFalse(BucketNames.isRenameableAlbum(BucketNames.SEARCH_SMART))
        assertFalse(BucketNames.isRenameableAlbum("place:Paris"))
        assertFalse(BucketNames.isRenameableAlbum(BucketNames.DOC_RECEIPTS))
        assertFalse(BucketNames.isRenameableAlbum(BucketNames.MEDIA_TYPE_NIGHT))

        assertTrue(BucketNames.isRenameableAlbum(BucketNames.CAMERA))
        assertTrue(BucketNames.isRenameableAlbum("WhatsApp Images"))
    }
}
