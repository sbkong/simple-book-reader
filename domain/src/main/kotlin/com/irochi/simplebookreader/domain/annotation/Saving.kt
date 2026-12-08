package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import kotlin.math.abs

/** What the reader has drawn that has not reached the book's file yet. It survives the app being killed. */
interface AnnotationJournal {
    suspend fun waiting(book: BookId): List<PageAnnotation>

    suspend fun replace(book: BookId, waiting: List<PageAnnotation>)
}

/** The annotations kept inside one book's file. */
interface AnnotationFile {
    suspend fun on(page: PageIndex): List<SavedAnnotation>

    /** Puts the annotations into the file. True only when all of them are safely in it. */
    suspend fun write(annotations: List<PageAnnotation>): Boolean

    suspend fun erase(saved: SavedAnnotation): Boolean
}

/** Everything in the file, from the first page to the last. */
suspend fun AnnotationFile.throughout(pageCount: PageCount): List<SavedAnnotation> =
    (0 until pageCount.value).flatMap { on(PageIndex(it)) }

/**
 * Writes what is waiting into the file and then clears the waiting list. Safe to run again after
 * being cut off at any point: what already reached the file is recognised and not written twice.
 */
suspend fun saveWaiting(book: BookId, journal: AnnotationJournal, file: AnnotationFile): Boolean {
    val waiting = journal.waiting(book)
    if (waiting.isEmpty()) return true
    val inFile = waiting.map { it.page }.distinct().associateWith { page -> file.on(page).map { it.annotation } }
    val fresh = waiting.filterNot { drawn -> inFile[drawn.page].orEmpty().any(drawn::isSameAs) }
    val written = fresh.isEmpty() || file.write(fresh)
    if (written) journal.replace(book, emptyList())
    return written
}

/** True when the two are the same annotation give or take what a file's rounding can change. */
fun PageAnnotation.isSameAs(other: PageAnnotation): Boolean =
    page == other.page && identity() == other.identity() && near(numbers(), other.numbers())

/** What must match exactly: the kind of annotation and everything about it that is not a position. */
private fun PageAnnotation.identity(): List<Any> = when (this) {
    is PageAnnotation.Ink -> listOf(INK, stroke.color, stroke.kind)
    is PageAnnotation.Highlight -> listOf(HIGHLIGHT, color)
    is PageAnnotation.Note -> listOf(NOTE, text)
}

/** Where the annotation is, as plain numbers that may differ slightly after a round trip through a file. */
private fun PageAnnotation.numbers(): List<Float> = when (this) {
    is PageAnnotation.Ink -> stroke.points.flatMap { listOf(it.x, it.y) }
    is PageAnnotation.Highlight -> boxes.flatMap { listOf(it.left, it.top, it.right, it.bottom) }
    is PageAnnotation.Note -> listOf(at.x, at.y)
}

private fun near(first: List<Float>, second: List<Float>): Boolean =
    first.size == second.size && first.zip(second).all { (a, b) -> abs(a - b) <= SAME_WITHIN }

private const val INK = "I"
private const val HIGHLIGHT = "H"
private const val NOTE = "N"
private const val SAME_WITHIN = 0.003f
