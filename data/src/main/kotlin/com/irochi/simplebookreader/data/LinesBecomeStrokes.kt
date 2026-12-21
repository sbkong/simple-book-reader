package com.irochi.simplebookreader.data

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.execSQL
import com.irochi.simplebookreader.domain.annotation.EpubInk
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.asTiedStroke
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.EpubLocation

/**
 * From version 17 to 18 the table of lines drawn in EPUBs goes. Lines were taken over as strokes
 * whenever their book was opened; those of books not opened since become strokes here, and a line
 * that cannot be read, which was never shown either, goes without becoming one. A stroke kept
 * already is left as it is.
 */
internal val LinesBecomeStrokes = object : Migration(FROM, TO) {
    override fun migrate(connection: SQLiteConnection) {
        val lines = connection.prepare("SELECT * FROM epub_ink ORDER BY createdAt, id").use { rows ->
            val columns = rows.getColumnNames().withIndex().associate { it.value to it.index }
            buildList { while (rows.step()) add(rows.lineBy(columns)) }
        }
        connection.prepare("INSERT OR IGNORE INTO epub_strokes ($STROKE) VALUES ($PLACES)").use { insert ->
            lines.forEach { (book, line) -> line?.let { insert.keep(it.asTiedStroke().toRow(book)) } }
        }
        connection.execSQL("DROP TABLE epub_ink")
    }
}

/** The line in this row and the book it was drawn in; no line where its spots can no longer be read. */
private fun SQLiteStatement.lineBy(columns: Map<String, Int>): Pair<BookId, EpubInk?> {
    fun text(column: String) = getText(columns.getValue(column))
    fun number(column: String) = getDouble(columns.getValue(column)).toFloat()
    val spots = EpubInk.spotsDecoded(text("spots"))
    val width = number("width")
    val at = EpubLocation(text("locator"), number("progress"))
    val color = InkColor(getInt(columns.getValue("argb")))
    val seeThrough = getInt(columns.getValue("seeThrough")) != 0
    val drawn = getLong(columns.getValue("createdAt"))
    val readable = spots.isNotEmpty() && width > 0f
    val line = if (readable) EpubInk(text("id"), at, spots, color, width, seeThrough, drawn) else null
    return BookId(text("bookId")) to line
}

/** Keeps one stroke. How the text was set when a line of before was drawn is not known, and is left empty. */
private fun SQLiteStatement.keep(stroke: EpubStrokeRow) {
    val texts = listOf(stroke.bookId, stroke.id, stroke.locator, stroke.stroke)
    val numbers = listOf(stroke.progress, stroke.frameLeft, stroke.frameTop, stroke.frameSide)
    texts.forEachIndexed { index, text -> bindText(index + 1, text) }
    numbers.forEachIndexed { index, number -> bindDouble(texts.size + index + 1, number.toDouble()) }
    bindLong(texts.size + numbers.size + 1, stroke.createdAt)
    check(!step())
    reset()
}

private const val FROM = 17
private const val TO = 18
private const val STROKE = "bookId, id, locator, stroke, progress, frameLeft, frameTop, frameSide, createdAt"
private const val PLACES = "?, ?, ?, ?, ?, ?, ?, ?, ?"
