package com.inferno.gallery.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExifFormattingTest {

    @Test
    fun parseExifRationalOrDouble_parsesRationalAndDecimals() {
        assertEquals(4.84, parseExifRationalOrDouble("4840/1000")!!, 0.0001)
        assertEquals(1.79, parseExifRationalOrDouble("179/100")!!, 0.0001)
        assertEquals(24.0, parseExifRationalOrDouble("24")!!, 0.0001)
        assertNull(parseExifRationalOrDouble("10/0"))
        assertNull(parseExifRationalOrDouble(""))
    }

    @Test
    fun formatCleanDecimal_trimsTrailingZerosCleanly() {
        assertEquals("4.8", formatCleanDecimal(4.84, maxDecimals = 1))
        assertEquals("50", formatCleanDecimal(50.0, maxDecimals = 1))
        assertEquals("1.79", formatCleanDecimal(1.79, maxDecimals = 2))
        assertEquals("1.8", formatCleanDecimal(1.80, maxDecimals = 2))
    }

    @Test
    fun formatCameraDisplayName_dedupesMakerAndParentheticalModel() {
        assertEquals("vivo I2214", formatCameraDisplayName("vivo", "I2214 (I2214)"))
        assertEquals("vivo I2214", formatCameraDisplayName("I2214 (I2214)", "vivo"))
        assertEquals("Google Pixel 9 Pro", formatCameraDisplayName("Google", "Google Pixel 9 Pro"))
        assertEquals("Pixel 8", formatCameraDisplayName(null, "Pixel 8 (Pixel 8)"))
        assertEquals("", formatCameraDisplayName(null, "  "))
    }
}
