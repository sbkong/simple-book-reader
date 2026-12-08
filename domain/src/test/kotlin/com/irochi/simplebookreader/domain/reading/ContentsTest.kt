package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ContentsTest {
    private fun entry(title: String, pageNumber: Int?, depth: Int = 0) =
        TocEntry(title, depth, pageNumber?.let(PageIndex::ofPageNumber))

    private val contents = listOf(
        entry("Chapter 1", 1),
        entry("Section 1.1", 2, depth = 1),
        entry("Appendix without a page", null),
        entry("Chapter 2", 4),
        entry("Chapter 3", 5),
    )

    @Test
    fun `an entry cannot be nested above the top level`() {
        assertThrows(IllegalArgumentException::class.java) { TocEntry("Bad", -1, PageIndex(0)) }
    }

    @Test
    fun `the entry being read is the last one that starts at or before the page`() {
        assertEquals(0, entryBeingRead(contents, PageIndex.ofPageNumber(1)))
        assertEquals(1, entryBeingRead(contents, PageIndex.ofPageNumber(2)))
        assertEquals(1, entryBeingRead(contents, PageIndex.ofPageNumber(3)))
        assertEquals(3, entryBeingRead(contents, PageIndex.ofPageNumber(4)))
        assertEquals(4, entryBeingRead(contents, PageIndex.ofPageNumber(99)))
    }

    @Test
    fun `before the first entry and in a book without contents nothing is being read`() {
        val startsLate = listOf(entry("Chapter 1", 5))

        assertNull(entryBeingRead(startsLate, PageIndex.ofPageNumber(4)))
        assertNull(entryBeingRead(emptyList(), PageIndex.ofPageNumber(1)))
        assertNull(entryBeingRead(listOf(entry("Nowhere", null)), PageIndex.ofPageNumber(1)))
    }

    @Test
    fun `when a chapter and its first section start on the same page the section is being read`() {
        val samePage = listOf(entry("Chapter 1", 1), entry("Section 1.1", 1, depth = 1), entry("Chapter 2", 6))

        assertEquals(1, entryBeingRead(samePage, PageIndex.ofPageNumber(3)))
    }

    @Test
    fun `entries out of page order are still matched by where they start`() {
        val unordered = listOf(entry("Index", 9), entry("Chapter 1", 1), entry("Chapter 2", 4))

        assertEquals(1, entryBeingRead(unordered, PageIndex.ofPageNumber(2)))
        assertEquals(2, entryBeingRead(unordered, PageIndex.ofPageNumber(8)))
        assertEquals(0, entryBeingRead(unordered, PageIndex.ofPageNumber(9)))
    }
}
