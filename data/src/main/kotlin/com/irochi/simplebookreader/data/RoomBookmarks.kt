package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.Bookmarks
import com.irochi.simplebookreader.domain.reading.EpubLocation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomBookmarks(private val dao: BookmarkDao) : Bookmarks {
    override fun of(book: BookId): Flow<List<Bookmark>> =
        dao.of(book.value).map { rows -> rows.map { it.toBookmark() } }

    override suspend fun add(bookmark: Bookmark) = dao.upsert(bookmark.toRow())

    override suspend fun remove(bookmark: Bookmark) = dao.delete(bookmark.book.value, bookmark.toRow().place)
}

private const val PAGE = "p:"
private const val EPUB = "e:"

private fun Bookmark.toRow(): BookmarkRow = when (val where = place) {
    is BookmarkPlace.Page ->
        BookmarkRow(book.value, PAGE + where.page.value, where.page.value.toFloat(), locator = null, createdAt)
    is BookmarkPlace.Epub -> BookmarkRow(
        bookId = book.value,
        place = EPUB + where.location.locator,
        position = where.location.progress,
        locator = where.location.locator,
        createdAt = createdAt,
    )
}

private fun BookmarkRow.toBookmark(): Bookmark {
    val where = if (locator == null) {
        BookmarkPlace.Page(PageIndex(position.toInt()))
    } else {
        BookmarkPlace.Epub(EpubLocation(locator, position))
    }
    return Bookmark(BookId(bookId), where, createdAt)
}
