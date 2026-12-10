package com.inferno.gallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExcludedFolderMatcherTest {

    @Test
    fun `matchesFilePath respects includeSubfolders true and false`() {
        val rulesWithSub = listOf(ExcludedPathRule("/storage/emulated/0/Music", includeSubfolders = true))
        assertTrue(ExcludedFolderMatcher.matchesFilePath("/storage/emulated/0/Music/cover.jpg", rulesWithSub))
        assertTrue(ExcludedFolderMatcher.matchesFilePath("/storage/emulated/0/Music/Artist/Album/cover.jpg", rulesWithSub))
        assertFalse(ExcludedFolderMatcher.matchesFilePath("/storage/emulated/0/Music2/cover.jpg", rulesWithSub))

        val rulesDirectOnly = listOf(ExcludedPathRule("/storage/emulated/0/Music", includeSubfolders = false))
        assertTrue(ExcludedFolderMatcher.matchesFilePath("/storage/emulated/0/Music/cover.jpg", rulesDirectOnly))
        assertFalse(ExcludedFolderMatcher.matchesFilePath("/storage/emulated/0/Music/Artist/cover.jpg", rulesDirectOnly))
    }

    @Test
    fun `appendExcludedPathSql generates escaped LIKE clauses for subfolders and direct only`() {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<Any>()
        ExcludedFolderMatcher.appendExcludedPathSql(
            clauses = clauses,
            args = args,
            columnName = "cm.filePath",
            rules = listOf(
                ExcludedPathRule("/storage/emulated/0/My_Music%", includeSubfolders = true),
                ExcludedPathRule("/storage/emulated/0/Downloads", includeSubfolders = false)
            )
        )
        assertEquals(2, clauses.size)
        assertEquals("cm.filePath NOT LIKE ? ESCAPE '\\'", clauses[0])
        assertEquals("/storage/emulated/0/My\\_Music\\%/%", args[0])
        assertEquals("NOT (cm.filePath LIKE ? ESCAPE '\\' AND cm.filePath NOT LIKE ? ESCAPE '\\')", clauses[1])
        assertEquals("/storage/emulated/0/Downloads/%", args[1])
        assertEquals("/storage/emulated/0/Downloads/%/%", args[2])
    }

    @Test
    fun `serialize and deserialize round-trip preserves path rules`() {
        val input = listOf(
            ExcludedPathRule("/storage/emulated/0/Music/", true),
            ExcludedPathRule("/storage/emulated/0/Downloads", false)
        )
        val raw = ExcludedFolderMatcher.serializeRules(input)
        val output = ExcludedFolderMatcher.deserializeRules(raw)
        assertEquals(
            listOf(
                ExcludedPathRule("/storage/emulated/0/Music", true),
                ExcludedPathRule("/storage/emulated/0/Downloads", false)
            ),
            output
        )
    }

    @Test
    fun `treeDocumentIdToPath maps primary and external volumes`() {
        assertEquals("/storage/emulated/0/Music", ExcludedFolderMatcher.treeDocumentIdToPath("primary:Music"))
        assertEquals("/storage/emulated/0", ExcludedFolderMatcher.treeDocumentIdToPath("primary:"))
        assertEquals("/storage/1234-5678/Audio/Covers", ExcludedFolderMatcher.treeDocumentIdToPath("1234-5678:Audio/Covers"))
    }
}
