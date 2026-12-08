package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

/** Where a bookmark is: a page of a paged book, or a place in an EPUB. */
sealed interface BookmarkPlace {
    data class Page(val page: PageIndex) : BookmarkPlace

    data class Epub(val location: EpubLocation) : BookmarkPlace
}

/** A place the reader marked to come back to. [createdAt] is milliseconds since the epoch. */
data class Bookmark(val book: BookId, val place: BookmarkPlace, val createdAt: Long)

/** Remembers each book's bookmarks. A book has at most one bookmark per place. */
interface Bookmarks {
    /** The book's bookmarks from the front of the book to the back, and every later change. */
    fun of(book: BookId): Flow<List<Bookmark>>

    suspend fun add(bookmark: Bookmark)

    suspend fun remove(bookmark: Bookmark)
}

/** What pressing the bookmark button does, given what is on screen. */
sealed interface BookmarkChange {
    data class Add(val bookmark: Bookmark) : BookmarkChange

    data class Remove(val bookmarks: List<Bookmark>) : BookmarkChange
}

/** Carries out what pressing the bookmark button decided. */
suspend fun Bookmarks.apply(change: BookmarkChange) = when (change) {
    is BookmarkChange.Add -> add(change.bookmark)
    is BookmarkChange.Remove -> change.bookmarks.forEach { remove(it) }
}

/** The bookmarks on any of the pages on screen. */
fun bookmarksOn(existing: List<Bookmark>, visible: List<PageIndex>): List<Bookmark> =
    existing.filter { (it.place as? BookmarkPlace.Page)?.page in visible }

/** Removes every bookmark on screen; when there is none, bookmarks the first page on screen. */
fun togglePages(existing: List<Bookmark>, visible: List<PageIndex>, book: BookId, now: Long): BookmarkChange {
    val shown = bookmarksOn(existing, visible)
    return if (shown.isEmpty()) {
        BookmarkChange.Add(Bookmark(book, BookmarkPlace.Page(visible.first()), now))
    } else {
        BookmarkChange.Remove(shown)
    }
}

/**
 * The EPUB bookmarks that count as being at [location]. An EPUB has no fixed pages, so a bookmark
 * within half a percent of the book counts as this place.
 */
fun bookmarksNear(existing: List<Bookmark>, location: EpubLocation): List<Bookmark> =
    existing.filter { bookmark ->
        val marked = (bookmark.place as? BookmarkPlace.Epub)?.location
        marked != null && abs(marked.progress - location.progress) <= SAME_PLACE
    }

/** Removes the bookmarks at this place; when there is none, bookmarks it. */
fun toggleLocation(existing: List<Bookmark>, location: EpubLocation, book: BookId, now: Long): BookmarkChange {
    val here = bookmarksNear(existing, location)
    return if (here.isEmpty()) {
        BookmarkChange.Add(Bookmark(book, BookmarkPlace.Epub(location), now))
    } else {
        BookmarkChange.Remove(here)
    }
}

private const val SAME_PLACE = 0.005f
