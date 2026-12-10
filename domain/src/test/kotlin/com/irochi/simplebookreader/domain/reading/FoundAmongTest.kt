package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class FoundAmongTest {
    private fun hitOn(page: Int) = SearchHit(PageIndex(page), TextRange(0, 3), Snippet("fox", TextRange(0, 3)))

    private val hits = listOf(hitOn(2), hitOn(2), hitOn(9))

    @Test
    fun `the reader steps from a match to the one after and the one before`() {
        val middle = FoundAmong(hits, at = 1)

        assertEquals(2, middle.number)
        assertEquals(hits[1], middle.hit)
        assertEquals(FoundAmong(hits, 2), middle.next)
        assertEquals(FoundAmong(hits, 0), middle.previous)
    }

    @Test
    fun `there is nothing before the first match and nothing after the last`() {
        assertNull(FoundAmong(hits, 0).previous)
        assertEquals(FoundAmong(hits, 1), FoundAmong(hits, 0).next)
        assertNull(FoundAmong(hits, 2).next)
        assertEquals(FoundAmong(hits, 1), FoundAmong(hits, 2).previous)
        assertNull(FoundAmong(hits.take(1), 0).next)
    }

    @Test
    fun `a match must be one of those found`() {
        assertThrows(IllegalArgumentException::class.java) { FoundAmong(hits, 3) }
        assertThrows(IllegalArgumentException::class.java) { FoundAmong(hits, -1) }
        assertThrows(IllegalArgumentException::class.java) { FoundAmong(emptyList<SearchHit<PageIndex>>(), 0) }
    }
}
