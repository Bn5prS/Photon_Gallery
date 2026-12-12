package com.inferno.gallery.workers.utils

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelChecksumTest {

    private val helloFile = File.createTempFile("checksum", ".txt").apply {
        writeText("hello")
        deleteOnExit()
    }

    @Test
    fun `blank checksum accepts the file`() {
        assertTrue(ModelChecksum.verify(helloFile, ""))
    }

    @Test
    fun `matching checksum passes regardless of case`() {
        val hash = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"
        assertTrue(ModelChecksum.verify(helloFile, hash))
        assertTrue(ModelChecksum.verify(helloFile, hash.uppercase()))
    }

    @Test
    fun `mismatching checksum fails`() {
        assertFalse(ModelChecksum.verify(helloFile, "00".repeat(32)))
    }

    @Test
    fun `missing file fails instead of throwing`() {
        assertFalse(ModelChecksum.verify(File(helloFile.path + ".missing"), "00".repeat(32)))
    }
}
