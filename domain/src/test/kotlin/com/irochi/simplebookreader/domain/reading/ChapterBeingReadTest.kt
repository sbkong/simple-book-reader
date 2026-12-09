package com.irochi.simplebookreader.domain.reading

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ChapterBeingReadTest {
    private val contents = listOf(
        TocEntry("Cover", 0, "cover.xhtml"),
        TocEntry("Chapter 1", 0, "text/c1.xhtml"),
        TocEntry("Section 1.1", 1, "text/c1.xhtml#s1"),
        TocEntry("Chapter 2", 0, "text/c2.xhtml#top"),
        TocEntry("Nowhere", 0, null),
    )

    private fun at(href: String) = """{"href":"$href","type":"application/xhtml+xml","locations":{"progression":0.4}}"""

    @Test
    fun `the entry that leads to the file being read is the one`() {
        assertEquals(0, chapterBeingRead(contents, at("cover.xhtml")))
        assertEquals(3, chapterBeingRead(contents, at("text/c2.xhtml")), "a spot inside the file still means that file")
    }

    @Test
    fun `of several entries in one file the first is marked`() {
        assertEquals(1, chapterBeingRead(contents, at("text/c1.xhtml")))
        assertEquals(1, chapterBeingRead(contents, at("text/c1.xhtml#s1")), "the address may name a spot too")
    }

    @Test
    fun `a file no entry leads to marks nothing`() {
        assertNull(chapterBeingRead(contents, at("text/notes.xhtml")))
        assertNull(chapterBeingRead(emptyList(), at("cover.xhtml")))
    }

    @Test
    fun `a place is called by its chapter when the chapter has a name`() {
        assertEquals("Chapter 2", chapterTitleAt(contents, at("text/c2.xhtml")))
        assertNull(chapterTitleAt(contents, at("text/notes.xhtml")), "no entry leads there")
        val unnamed = listOf(TocEntry("  ", 0, "cover.xhtml"))
        assertNull(chapterTitleAt(unnamed, at("cover.xhtml")), "an entry without a name")
    }

    @Test
    fun `an address that cannot be read marks nothing`() {
        assertNull(chapterBeingRead(contents, "not an address"))
        assertNull(chapterBeingRead(contents, """{"type":"application/xhtml+xml"}"""))
        assertNull(chapterBeingRead(contents, """["cover.xhtml"]"""))
    }
}
