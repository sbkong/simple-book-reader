package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BookmarkTest {
    private val book = BookId("b1")

    private fun onPage(number: Int, at: Long = 0L) =
        Bookmark(book, BookmarkPlace.Page(PageIndex.ofPageNumber(number)), at)

    private fun at(progress: Float, locator: String = "{\"p\":$progress}") =
        Bookmark(book, BookmarkPlace.Epub(EpubLocation(locator, progress)), 0L)

    private fun pages(vararg numbers: Int) = numbers.map { PageIndex.ofPageNumber(it) }

    @Test
    fun `applying a change adds the new bookmark or removes every bookmark it names`() = runTest {
        val kept = mutableListOf(onPage(1), onPage(2), onPage(3))
        val bookmarks = object : Bookmarks {
            override fun of(book: BookId) = flowOf(kept.toList())

            override suspend fun add(bookmark: Bookmark) {
                kept += bookmark
            }

            override suspend fun remove(bookmark: Bookmark) {
                kept -= bookmark
            }
        }

        bookmarks.apply(BookmarkChange.Add(onPage(9)))
        bookmarks.apply(BookmarkChange.Remove(listOf(onPage(1), onPage(3))))

        assertEquals(listOf(onPage(2), onPage(9)), kept)
    }

    @Test
    fun `a page without a bookmark gets one when toggled`() {
        val change = togglePages(listOf(onPage(2)), pages(5), book, now = 77L)

        assertEquals(BookmarkChange.Add(onPage(5, at = 77L)), change)
    }

    @Test
    fun `a bookmarked page loses its bookmark when toggled`() {
        val change = togglePages(listOf(onPage(2), onPage(5)), pages(5), book, now = 77L)

        assertEquals(BookmarkChange.Remove(listOf(onPage(5))), change)
    }

    @Test
    fun `with two pages on screen a new bookmark goes on the first and toggling removes every bookmark shown`() {
        assertEquals(BookmarkChange.Add(onPage(4, at = 9L)), togglePages(emptyList(), pages(4, 5), book, now = 9L))
        assertEquals(
            BookmarkChange.Remove(listOf(onPage(4), onPage(5))),
            togglePages(listOf(onPage(4), onPage(5), onPage(8)), pages(4, 5), book, now = 9L),
        )
        assertEquals(
            BookmarkChange.Remove(listOf(onPage(5))),
            togglePages(listOf(onPage(5)), pages(4, 5), book, now = 9L),
        )
    }

    @Test
    fun `what is on screen is bookmarked when any page shown has a bookmark`() {
        val bookmarks = listOf(onPage(5), at(0.5f))

        assertEquals(listOf(onPage(5)), bookmarksOn(bookmarks, pages(4, 5)))
        assertEquals(emptyList<Bookmark>(), bookmarksOn(bookmarks, pages(6, 7)))
    }

    @Test
    fun `a place in an EPUB without a bookmark gets one when toggled`() {
        val here = EpubLocation("{\"here\":1}", 0.30f)

        val change = toggleLocation(listOf(at(0.10f)), here, book, now = 5L)

        assertEquals(BookmarkChange.Add(Bookmark(book, BookmarkPlace.Epub(here), 5L)), change)
    }

    @Test
    fun `a bookmark within half a percent of the place counts as this place and is removed when toggled`() {
        val near = at(0.302f)
        val bookmarks = listOf(at(0.10f), near, onPage(3))

        assertEquals(listOf(near), bookmarksNear(bookmarks, EpubLocation("{\"here\":1}", 0.30f)))
        assertEquals(
            BookmarkChange.Remove(listOf(near)),
            toggleLocation(bookmarks, EpubLocation("{\"here\":1}", 0.30f), book, now = 5L),
        )
        assertEquals(emptyList<Bookmark>(), bookmarksNear(bookmarks, EpubLocation("{\"here\":1}", 0.31f)))
    }

    @Test
    fun `the same screen reached again is still this place`() {
        val exact = at(0.30f, locator = "{\"here\":1}")

        assertEquals(listOf(exact), bookmarksNear(listOf(exact), EpubLocation("{\"here\":1}", 0.30f)))
    }
}
