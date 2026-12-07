package com.simplebookreader.data

import com.simplebookreader.domain.annotation.EpubHighlight
import com.simplebookreader.domain.annotation.EpubHighlights
import com.simplebookreader.domain.annotation.HighlightColor
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.reading.EpubLocation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomEpubHighlights(private val dao: EpubHighlightDao) : EpubHighlights {
    override fun of(book: BookId): Flow<List<EpubHighlight>> =
        dao.of(book.value).map { rows -> rows.map { it.toHighlight() } }

    override suspend fun add(book: BookId, highlight: EpubHighlight) = dao.upsert(highlight.toRow(book))

    override suspend fun remove(book: BookId, id: String) = dao.delete(book.value, id)
}

private fun EpubHighlight.toRow(book: BookId) = EpubHighlightRow(
    bookId = book.value,
    id = id,
    locator = location.locator,
    progress = location.progress,
    text = text,
    color = color.standardName,
    note = note,
    chapter = chapter,
    createdAt = createdAt,
)

private fun EpubHighlightRow.toHighlight() = EpubHighlight(
    id = id,
    location = EpubLocation(locator, progress),
    text = text,
    color = HighlightColor.ofStandardName(color),
    note = note,
    chapter = chapter,
    createdAt = createdAt,
)
