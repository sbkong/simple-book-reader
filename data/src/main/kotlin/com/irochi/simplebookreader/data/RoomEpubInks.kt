package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.annotation.EpubInk
import com.irochi.simplebookreader.domain.annotation.EpubInks
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.EpubLocation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomEpubInks(private val dao: EpubHighlightDao) : EpubInks {
    /** A line whose spots can no longer be read is left out; the rest of the book's lines are unharmed. */
    override fun of(book: BookId): Flow<List<EpubInk>> =
        dao.inkOf(book.value).map { rows -> rows.mapNotNull { it.toInk() } }

    override suspend fun add(book: BookId, ink: EpubInk) = dao.upsertInk(ink.toRow(book))

    override suspend fun remove(book: BookId, ids: Set<String>) = dao.deleteInk(book.value, ids)
}

private fun EpubInk.toRow(book: BookId) = EpubInkRow(
    bookId = book.value,
    id = id,
    locator = location.locator,
    progress = location.progress,
    spots = spotsEncoded(),
    argb = color.argb,
    width = width,
    seeThrough = seeThrough,
    createdAt = createdAt,
)

internal fun EpubInkRow.toInk(): EpubInk? {
    val read = EpubInk.spotsDecoded(spots)
    if (read.isEmpty() || width <= 0f) return null
    return EpubInk(id, EpubLocation(locator, progress), read, InkColor(argb), width, seeThrough, createdAt)
}
