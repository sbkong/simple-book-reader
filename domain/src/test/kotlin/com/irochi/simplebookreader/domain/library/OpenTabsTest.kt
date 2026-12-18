package com.irochi.simplebookreader.domain.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class OpenTabsTest {
    private val a = OpenTab(BookId("a"), BookFormat.PDF, "A")
    private val b = OpenTab(BookId("b"), BookFormat.EPUB, "B")
    private val c = OpenTab(BookId("c"), BookFormat.PDF, "C")

    @Test
    fun `at first no book is open and the library is shown`() {
        assertEquals(emptyList<OpenTab>(), OpenTabs().tabs)
        assertNull(OpenTabs().shown)
    }

    @Test
    fun `opening books adds them in order and shows the newest`() {
        val tabs = OpenTabs().opened(a).opened(b)

        assertEquals(listOf(a, b), tabs.tabs)
        assertEquals(b, tabs.shown)
    }

    @Test
    fun `opening a book that is already open shows it without adding it again`() {
        val tabs = OpenTabs().opened(a).opened(b).opened(a)

        assertEquals(listOf(a, b), tabs.tabs)
        assertEquals(a, tabs.shown)
    }

    @Test
    fun `going to the library keeps the books open`() {
        val tabs = OpenTabs().opened(a).opened(b).library()

        assertEquals(listOf(a, b), tabs.tabs)
        assertNull(tabs.shown)
    }

    @Test
    fun `choosing an open book shows it and choosing one that is not open changes nothing`() {
        val tabs = OpenTabs().opened(a).opened(b)

        assertEquals(a, tabs.selected(a.book).shown)
        assertEquals(tabs, tabs.selected(BookId("missing")))
    }

    @Test
    fun `closing the book being read shows the one after it, or the one before when it was last`() {
        val tabs = OpenTabs().opened(a).opened(b).opened(c)

        assertEquals(c, tabs.selected(b.book).closed(b.book).shown)
        assertEquals(b, tabs.closed(c.book).shown)
        assertEquals(listOf(a, b), tabs.closed(c.book).tabs)
    }

    @Test
    fun `closing the only open book shows the library`() {
        val tabs = OpenTabs().opened(a).closed(a.book)

        assertEquals(emptyList<OpenTab>(), tabs.tabs)
        assertNull(tabs.shown)
    }

    @Test
    fun `closing another book leaves what is shown alone`() {
        val tabs = OpenTabs().opened(a).opened(b).opened(c)

        assertEquals(c, tabs.closed(a.book).shown)
        assertNull(tabs.library().closed(a.book).shown)
        assertEquals(tabs, tabs.closed(BookId("missing")))
    }

    @Test
    fun `the app starts at the library with the books open and the one being read offered`() {
        val last = OpenTabs().opened(a).opened(b).opened(c).selected(b.book)

        val start = last.atHome()

        assertNull(start.tabs.shown, "the library is on screen")
        assertEquals(listOf(a, b, c), start.tabs.tabs)
        assertEquals(b, start.offered)
        assertEquals(last, start.goneOn(), "going on with it shows the book as it was")
    }

    @Test
    fun `where the library was on screen nothing is offered`() {
        val last = OpenTabs().opened(a).opened(b).library()

        val start = last.atHome()

        assertEquals(last, start.tabs)
        assertNull(start.offered)
        assertEquals(last, start.goneOn())
        assertNull(OpenTabs().atHome().offered)
    }
}
