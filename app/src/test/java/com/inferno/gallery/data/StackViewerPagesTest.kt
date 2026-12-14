package com.inferno.gallery.data

import org.junit.Assert.assertEquals
import org.junit.Test

class StackViewerPagesTest {

    private fun insert(items: List<String>, extras: List<String>, anchor: String) =
        insertMissingAfter(items, extras, anchor) { it }

    @Test
    fun jpegPartnerIsPlacedNextToItsRawPhoto() {
        assertEquals(listOf("raw1", "raw2", "jpeg2", "raw3"), insert(listOf("raw1", "raw2", "raw3"), listOf("jpeg2", "raw2"), "raw2"))
    }

    @Test
    fun nothingChangesWhenEveryMemberIsListedOrTheAnchorIsGone() {
        val items = listOf("a", "b")
        assertEquals(items, insert(items, listOf("b", "a"), "a"))
        assertEquals(items, insert(items, listOf("c"), "deleted"))
    }
}
