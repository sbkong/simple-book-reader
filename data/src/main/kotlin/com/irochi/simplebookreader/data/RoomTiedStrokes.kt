package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.annotation.InkFrame
import com.irochi.simplebookreader.domain.annotation.TiedStroke
import com.irochi.simplebookreader.domain.annotation.TiedStrokes
import com.irochi.simplebookreader.domain.annotation.asTiedStroke
import com.irochi.simplebookreader.domain.annotation.strokeRead
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch

internal class RoomTiedStrokes(private val dao: EpubHighlightDao) : TiedStrokes {
    /**
     * A stroke that can no longer be read is left out; the rest of the book's strokes are unharmed.
     * Lines drawn before strokes were kept whole are taken over as strokes whenever any are found,
     * at first and for as long as the book's strokes are watched.
     */
    override fun of(book: BookId): Flow<List<TiedStroke>> = channelFlow {
        launch { dao.inkOf(book.value).collect { lines -> takeOver(book, lines) } }
        dao.strokesOf(book.value).collect { rows -> send(rows.mapNotNull { it.toStroke() }) }
    }

    override suspend fun change(book: BookId, gone: Set<String>, fresh: List<TiedStroke>) =
        dao.changeStrokes(book.value, gone, fresh.map { it.toRow(book) }, takenOver = emptySet())

    /** A line that cannot be read was never shown either: it goes without becoming a stroke. */
    private suspend fun takeOver(book: BookId, lines: List<EpubInkRow>) {
        if (lines.isEmpty()) return
        val strokes = lines.mapNotNull { it.toInk() }.map { it.asTiedStroke().toRow(book) }
        dao.changeStrokes(book.value, gone = emptySet(), strokes, takenOver = lines.map { it.id }.toSet())
    }
}

private fun TiedStroke.toRow(book: BookId) = EpubStrokeRow(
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
