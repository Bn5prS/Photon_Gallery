package com.inferno.gallery.ui

import com.inferno.gallery.data.db.PersonEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRecentFacesTest {

    private val alex = PersonEntity(id = 1L, name = "Alex", isPromoted = true, faceCount = 42)
    private val maya = PersonEntity(id = 2L, name = "Maya", isPromoted = true, faceCount = 30)
    private val sun = PersonEntity(id = 3L, name = "Sun", isPromoted = true, faceCount = 25)
    private val unnamed = PersonEntity(id = 4L, name = null, isPromoted = true, faceCount = 50)
    private val hiddenAlex = PersonEntity(id = 5L, name = "Alex Hidden", isHidden = true, isPromoted = true)

    @Test
    fun emptyQuery_withNoRecentSearches_returnsNoRandomFaces() {
        val result = filterMatchingSearchPeople(
            query = "",
            allPersons = listOf(alex, maya, sun, unnamed, hiddenAlex),
            recentSearches = emptyList()
        )
        assertTrue("Unsearched faces must not be shown on empty search screen", result.isEmpty())
    }

    @Test
    fun emptyQuery_withRecentSearches_returnsOnlyMatchedFacesInRecencyOrder() {
        val result = filterMatchingSearchPeople(
            query = "",
            allPersons = listOf(alex, maya, sun, unnamed, hiddenAlex),
            recentSearches = listOf("Maya", "sunset", "Alex beach")
        )
        assertEquals(listOf(maya, alex), result)
    }

    @Test
    fun nonEmptyQuery_returnsMatchingVisiblePeopleWithRecentFirst() {
        val john = PersonEntity(id = 6L, name = "Alex John", isPromoted = false, faceCount = 5)
        val result = filterMatchingSearchPeople(
            query = "Alex",
            allPersons = listOf(alex, john, hiddenAlex, maya),
            recentSearches = listOf("Alex John")
        )
        assertEquals(listOf(john, alex), result)
    }
}
