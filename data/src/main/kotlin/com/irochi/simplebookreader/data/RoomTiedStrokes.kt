package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.annotation.InkFrame
import com.irochi.simplebookreader.domain.annotation.TiedStroke
import com.irochi.simplebookreader.domain.annotation.TiedStrokes
import com.irochi.simplebookreader.domain.annotation.strokeRead
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomTiedStrokes(private val dao: EpubHighlightDao) : TiedStrokes {
    /** A stroke that can no longer be read is left out; the rest of the book's strokes are unharmed. */
    override fun of(book: BookId): Flow<List<TiedStroke>> =
        dao.strokesOf(book.value).map { rows -> rows.mapNotNull { it.toStroke() } }

    override suspend fun change(book: BookId, gone: Set<String>, fresh: List<TiedStroke>) =
        dao.changeStrokes(book.value, gone, fresh.map { it.toRow(book) })
}

internal fun TiedStroke.toRow(book: BookId) = EpubStrokeRow(
    bookId = book.value,
    id = id,
    createdAt = createdAt,
    locator = location.locator,
    progress = location.progress,
    frameLeft = frame.left,
    frameTop = frame.top,
    frameSide = frame.side,
    stroke = strokeKept(),
    setSize = setAs?.fontSizePercent,
    setFont = setAs?.font?.name,
    setSpacing = setAs?.lineSpacing?.name,
)

private fun EpubStrokeRow.toStroke(): TiedStroke? {
    val read = strokeRead(stroke)
    if (read == null || frameSide <= 0f) return null
    val frame = InkFrame(frameLeft, frameTop, frameSide)
    return TiedStroke(id, EpubLocation(locator, progress), frame, read, setAs(), createdAt)
}

/** How the text was set when the stroke was drawn; nothing when any part of it was not kept or cannot be read. */
private fun EpubStrokeRow.setAs(): EpubTypography? {
    val font = EpubFont.entries.firstOrNull { it.name == setFont }
    val spacing = LineSpacing.entries.firstOrNull { it.name == setSpacing }
    val size = setSize?.takeIf { it in EpubTypography.MIN_PERCENT..EpubTypography.MAX_PERCENT }
    return if (size == null || font == null || spacing == null) null else EpubTypography(size, font, spacing)
}
