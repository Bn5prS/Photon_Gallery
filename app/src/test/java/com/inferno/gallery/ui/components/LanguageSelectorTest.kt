package com.inferno.gallery.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageSelectorTest {

    @Test
    fun `matches simplified Chinese variants including script subtags`() {
        assertTrue(isLanguageSelected("zh-CN", "zh-CN"))
        assertTrue(isLanguageSelected("zh-Hans-CN", "zh-CN"))
        assertTrue(isLanguageSelected("zh-Hans", "zh-CN"))
        assertTrue(isLanguageSelected("zh-SG", "zh-CN"))
        assertTrue(isLanguageSelected("zh", "zh-CN"))

        assertFalse(isLanguageSelected("zh-Hans-CN", "zh-TW"))
        assertFalse(isLanguageSelected("zh-CN", ""))
    }

    @Test
    fun `matches traditional Chinese variants including script and HK MO regions`() {
        assertTrue(isLanguageSelected("zh-TW", "zh-TW"))
        assertTrue(isLanguageSelected("zh-Hant-TW", "zh-TW"))
        assertTrue(isLanguageSelected("zh-Hant-HK", "zh-TW"))
        assertTrue(isLanguageSelected("zh-HK", "zh-TW"))
        assertTrue(isLanguageSelected("zh-MO", "zh-TW"))
        assertTrue(isLanguageSelected("zh-Hant", "zh-TW"))

        assertFalse(isLanguageSelected("zh-Hant-TW", "zh-CN"))
        assertFalse(isLanguageSelected("zh-HK", "zh-CN"))
        assertFalse(isLanguageSelected("zh-TW", ""))
    }

    @Test
    fun `preserves matching for existing non-Chinese locales`() {
        assertTrue(isLanguageSelected("", ""))
        assertTrue(isLanguageSelected("es-ES", "es"))
        assertTrue(isLanguageSelected("pt_BR", "pt-BR"))
        assertFalse(isLanguageSelected("en-US", "zh-CN"))
    }
}
