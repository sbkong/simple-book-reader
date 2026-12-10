package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.decodeAnnotation
import com.irochi.simplebookreader.domain.annotation.encodeAnnotation
import com.irochi.simplebookreader.domain.library.BookId
import java.util.IdentityHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The tables the journals write to, and what all journals share: only one of them works at a
 * time, and the rows of the book last worked on are remembered so they are not read for each change.
 */
internal class JournalRows(
    val notes: PendingAnnotationDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val guard = Mutex()

    /** What the notes table holds for one book, as one journal last read or wrote it. */
    var mirror: Mirror? = null

    /** Reading and writing down annotations is work, and a book can hold thousands: never on the main thread. */
    suspend fun <T> work(block: suspend () -> T): T = withContext(dispatcher) { guard.withLock { block() } }
}

/**
 * Keeps what the reader drew. With a [seal], which a book that keeps its password has, every
 * annotation is written so that it cannot be read without that password; such a journal is for
 * that one book.
 */
internal class RoomAnnotationJournal(private val rows: JournalRows, private val seal: NoteSeal? = null) :
    AnnotationJournal {
    /** A row that no longer reads as an annotation is left out rather than stopping the book from opening. */
    override suspend fun waiting(book: BookId): List<PageAnnotation> = rows.work {
        rows.mirror = null
        mirrorOf(book).annotations
    }

    /**
     * Only what differs is written: a book may hold thousands of annotations, and each new line
     * must not write them all again. A row that cannot be read is left as it is.
     */
    override suspend fun replace(book: BookId, waiting: List<PageAnnotation>) = rows.work {
        val mirror = mirrorOf(book)
        val wanted = waiting.map { mirror.texts[it] ?: Written(it.page.value, encodeAnnotation(it)) }
        val change = changeFrom(mirror.kept, wanted)
        val added = rows.notes.change(change.gone, change.fresh.map { rowOf(book, it, seal) })
        val gone = change.gone.toSet()
        val kept = mirror.kept.filterNot { it.row in gone } + change.fresh.zip(added) { text, row -> Kept(row, text) }
        rows.mirror = Mirror(MirrorOf(book, seal), kept, waiting, wanted)
    }

    override suspend fun hidden(book: BookId): Set<FileMark> = rows.work {
        rows.notes.hiddenOf(book.value).map { FileMark(PageIndex(it.page), it.position) }.toSet()
    }

    override suspend fun hide(book: BookId, marks: Set<FileMark>) = rows.work {
        rows.notes.replaceHidden(book.value, marks.map { HiddenFileAnnotationRow(book.value, it.page.value, it.index) })
    }

    /**
     * Writes the book's annotations again the way [to] stores them, openly when it is null. Only
     * those this journal can read are touched, so with the wrong password nothing happens.
     */
    suspend fun moveTo(book: BookId, to: NoteSeal?) = rows.work {
        rewrite(book, readable(book), to)
        rows.mirror = null
    }

    /** The book's rows, from memory when this journal was the last to work on the book. */
    private suspend fun mirrorOf(book: BookId): Mirror {
        val whose = MirrorOf(book, seal)
        return rows.mirror?.takeIf { it.whose == whose } ?: read(book, whose).also { rows.mirror = it }
    }

    /**
     * Rows stored the other way, openly in a protected book or the reverse, are first written
     * again this journal's way: that happens when the app was cut short while a book's protection
     * was being taken off.
     */
    private suspend fun read(book: BookId, whose: MirrorOf): Mirror {
        rewrite(book, readable(book), seal)
        val read = readable(book)
        return Mirror(whose, read.map { it.kept }, read.map { it.annotation }, read.map { it.kept.written })
    }

    private suspend fun readable(book: BookId): List<ReadRow> = rows.notes.of(book.value).mapNotNull { row ->
        val text = if (NoteSeal.isSealed(row.payload)) seal?.open(row.payload) else row.payload
        val annotation = text?.let { decodeAnnotation(PageIndex(row.page), it) }
        annotation?.let { ReadRow(Kept(row.id, Written(row.page, checkNotNull(text))), it, row.payload) }
    }

    /** All of them are written again, in their order, when any is stored another way than [to] stores. */
    private suspend fun rewrite(book: BookId, read: List<ReadRow>, to: NoteSeal?) {
        if (read.none { NoteSeal.isSealed(it.stored) != (to != null) }) return
        rows.notes.change(read.map { it.kept.row }, read.map { rowOf(book, it.kept.written, to) })
    }
}

private const val NEW_ROW = 0L

private fun rowOf(book: BookId, text: Written, seal: NoteSeal?) =
    PendingAnnotationRow(NEW_ROW, book.value, text.page, seal?.seal(text.payload) ?: text.payload)

/** A row that reads as an annotation, and the text it is [stored] as. */
private class ReadRow(val kept: Kept, val annotation: PageAnnotation, val stored: String)

/** Whose rows a mirror shows: one book's, as the journal with this seal reads them. */
internal class MirrorOf(private val book: BookId, private val seal: NoteSeal?) {
    override fun equals(other: Any?) = other is MirrorOf && other.book == book && other.seal === seal

    override fun hashCode() = book.hashCode()
}

/**
 * The rows of one book as they are in the table, and the annotations they were read from or
 * written for, each with its text, so that an annotation already written down is not put into
 * words again.
 */
internal class Mirror(
    val whose: MirrorOf,
    val kept: List<Kept>,
    val annotations: List<PageAnnotation>,
    texts: List<Written>,
) {
    val texts: Map<PageAnnotation, Written> = IdentityHashMap<PageAnnotation, Written>().apply {
        annotations.zip(texts).forEach { (annotation, text) -> put(annotation, text) }
    }
}

/** An annotation as it is written down: its page and its text. */
internal data class Written(val page: Int, val payload: String)

/** One that is already written down, with the number of its row. */
internal class Kept(val row: Long, val written: Written)

/** The rows to take out and the annotations to add, to get from what is kept to what is wanted. */
internal class JournalChange(val gone: List<Long>, val fresh: List<Written>)

/**
 * What has to change so that the journal holds [wanted], in that order. Rows are read back in the
 * order they were added, and new ones come last: so the rows that stay are those that, in their
 * order, begin [wanted]; every other row goes, and the rest of [wanted] is added.
 */
internal fun changeFrom(kept: List<Kept>, wanted: List<Written>): JournalChange {
    var answered = 0
    val gone = kept.filterNot { row ->
        val answers = wanted.getOrNull(answered) == row.written
        if (answers) answered++
        answers
    }
    return JournalChange(gone.map { it.row }, wanted.drop(answered))
}
