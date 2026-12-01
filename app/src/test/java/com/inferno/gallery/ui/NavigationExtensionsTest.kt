package com.inferno.gallery.ui

import androidx.lifecycle.Lifecycle
import com.inferno.gallery.ui.utils.decodeNavUriList
import com.inferno.gallery.ui.utils.encodeNavUriList
import com.inferno.gallery.ui.utils.isEntrySafeToPop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationExtensionsTest {

    @Test
    fun testIsEntrySafeToPop_onlyPermitsResumedState() {
        assertFalse("DESTROYED entry must not be popped", isEntrySafeToPop(Lifecycle.State.DESTROYED))
        assertFalse("INITIALIZED entry must not be popped", isEntrySafeToPop(Lifecycle.State.INITIALIZED))
        assertFalse("CREATED entry must not be popped", isEntrySafeToPop(Lifecycle.State.CREATED))
        assertFalse("STARTED entry must not be popped (transition in progress)", isEntrySafeToPop(Lifecycle.State.STARTED))
        assertTrue("RESUMED entry is safe to pop", isEntrySafeToPop(Lifecycle.State.RESUMED))
    }

    @Test
    fun testEncodeAndDecodeNavUriList_roundTripsMultipleUris() {
        val uris = listOf(
            "content://media/external/images/media/101",
            "content://media/external/images/media/202?foo=bar&baz=1",
            "file:///storage/emulated/0/Pictures/vacation photo.jpg"
        )
        val encoded = encodeNavUriList(uris)
        assertFalse("Encoded route argument must not contain slashes", encoded.contains("/"))
        assertFalse("Encoded route argument must not contain commas", encoded.contains(","))
        assertFalse("Encoded route argument must not contain padding '='", encoded.contains("="))
        assertEquals(uris, decodeNavUriList(encoded))
    }

    @Test
    fun testEncodeAndDecodeNavUriList_handlesEmptyAndMalformedInput() {
        assertEquals("", encodeNavUriList(emptyList()))
        assertEquals("", encodeNavUriList(listOf("", "   ")))
        assertEquals(emptyList<String>(), decodeNavUriList(null))
        assertEquals(emptyList<String>(), decodeNavUriList(""))
        assertEquals(emptyList<String>(), decodeNavUriList("not_valid_base64%%%"))
    }
}
