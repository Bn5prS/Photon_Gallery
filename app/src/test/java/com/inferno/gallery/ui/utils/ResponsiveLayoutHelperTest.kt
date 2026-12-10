package com.inferno.gallery.ui.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class ResponsiveLayoutHelperTest {

    @Test
    fun `screenSizeClass maps compact medium and expanded breakpoints`() {
        assertEquals(ScreenSizeClass.COMPACT, ResponsiveLayoutHelper.screenSizeClass(360))
        assertEquals(ScreenSizeClass.COMPACT, ResponsiveLayoutHelper.screenSizeClass(599))
        assertEquals(ScreenSizeClass.MEDIUM, ResponsiveLayoutHelper.screenSizeClass(600))
        assertEquals(ScreenSizeClass.MEDIUM, ResponsiveLayoutHelper.screenSizeClass(839))
        assertEquals(ScreenSizeClass.EXPANDED, ResponsiveLayoutHelper.screenSizeClass(840))
        assertEquals(ScreenSizeClass.EXPANDED, ResponsiveLayoutHelper.screenSizeClass(1200))
    }

    @Test
    fun `adaptiveMediaGridColumns preserves phone count and boosts tablets within 8`() {
        assertEquals(3, ResponsiveLayoutHelper.adaptiveMediaGridColumns(3, 411))
        assertEquals(4, ResponsiveLayoutHelper.adaptiveMediaGridColumns(4, 411))
        assertEquals(5, ResponsiveLayoutHelper.adaptiveMediaGridColumns(3, 720))
        assertEquals(6, ResponsiveLayoutHelper.adaptiveMediaGridColumns(3, 1024))
        assertEquals(8, ResponsiveLayoutHelper.adaptiveMediaGridColumns(7, 1024))
    }

    @Test
    fun `adaptiveAlbumGridColumns prevents oversized album cards on tablets`() {
        assertEquals(2, ResponsiveLayoutHelper.adaptiveAlbumGridColumns(2, 411))
        assertEquals(4, ResponsiveLayoutHelper.adaptiveAlbumGridColumns(3, 720))
        assertEquals(5, ResponsiveLayoutHelper.adaptiveAlbumGridColumns(3, 1024))
        assertEquals(6, ResponsiveLayoutHelper.adaptiveAlbumGridColumns(4, 1200))
    }

    @Test
    fun `adaptivePeopleGridColumns scales cleanly across breakpoints`() {
        assertEquals(3, ResponsiveLayoutHelper.adaptivePeopleGridColumns(3, 411))
        assertEquals(4, ResponsiveLayoutHelper.adaptivePeopleGridColumns(3, 720))
        assertEquals(5, ResponsiveLayoutHelper.adaptivePeopleGridColumns(3, 1024))
        assertEquals(7, ResponsiveLayoutHelper.adaptivePeopleGridColumns(5, 1200))
    }

    @Test
    fun `adaptiveSectionColumns returns 1 2 or 3 columns by width`() {
        assertEquals(1, ResponsiveLayoutHelper.adaptiveSectionColumns(411))
        assertEquals(2, ResponsiveLayoutHelper.adaptiveSectionColumns(720))
        assertEquals(3, ResponsiveLayoutHelper.adaptiveSectionColumns(1024))
    }
}
