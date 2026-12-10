package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.NoteChanges
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFiles
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.OutsideFiles
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A copy of [book] the reader asked for. [settle] ends when everything drawn has been written
 * down, and is waited for. [signed] says the book is digitally signed.
 */
class ExportRequest(val book: Book, val signed: Boolean, val settle: () -> Job)

/** How an export went: not at all, as a copy of the untouched file, or as a copy with the reader's notes in it. */
enum class ExportOutcome { FAILED, AS_IT_WAS, WITH_NOTES }

/** What exporting works with. */
class ExportParts(
    val files: BookFiles,
    val outside: OutsideFiles,
    /** Where one book's annotations are kept. */
    val journalOf: (BookId) -> AnnotationJournal,
    /**
     * Writes a copy of the book, changed as told, to the path. False when it could not. The PDF
     * engine does this; the book's own file is only read.
     */
    val writeCopy: suspend (Book, String, NoteChanges) -> Boolean,
    /** The folder where a copy is put together before it is handed over. */
    val workshop: File,
)

/**
 * Hands a copy of a book, with the reader's annotations inside it, to a place the reader chose.
 * This is the only moment annotations are written into a PDF, and it is a copy they go into.
 */
class BookExporter(private val parts: ExportParts, private val scope: CoroutineScope) {
    /**
     * The reader has answered where the copy should go. Nothing happens, and false is returned,
     * when they backed out ([place] is null) or there was no request.
     */
    fun answered(request: ExportRequest?, place: String?, onDone: (ExportOutcome) -> Unit): Boolean {
        val asked = request != null && place != null
        if (request != null && place != null) export(request, place, onDone)
        return asked
    }

    /** [onDone] is told how it went, once the copy is where the reader wanted it or could not be put there. */
    fun export(request: ExportRequest, target: String, onDone: (ExportOutcome) -> Unit) {
        scope.launch {
            request.settle().join()
            onDone(exported(request.book, target))
        }
    }

    /** A book with nothing drawn in it and nothing erased goes out exactly as it is, byte for byte. */
    private suspend fun exported(book: Book, target: String): ExportOutcome {
        val journal = parts.journalOf(book.id)
        val changes = NoteChanges(journal.hidden(book.id), journal.waiting(book.id))
        val untouched = changes.none
        val written =
            if (untouched) parts.files.copyOut(book.id, book.format, target) else withNotes(book, changes, target)
        return outcomeOf(written, untouched)
    }

    private suspend fun withNotes(book: Book, changes: NoteChanges, target: String): Boolean {
        parts.workshop.mkdirs()
        val copy = parts.workshop.resolve(book.id.value + COPY_ENDING)
        return try {
            parts.writeCopy(book, copy.path, changes) &&
                parts.outside.write(target) { out -> copy.inputStream().use { it.copyTo(out) } }
        } finally {
            copy.delete()
        }
    }

    private companion object {
        const val COPY_ENDING = ".pdf"
    }
}

internal fun outcomeOf(written: Boolean, untouched: Boolean): ExportOutcome = when {
    !written -> ExportOutcome.FAILED
    untouched -> ExportOutcome.AS_IT_WAS
    else -> ExportOutcome.WITH_NOTES
}

/**
 * Tells the reader how an export is going: that the copy is being made, which takes a while for a
 * large book, and then how it went. [say] shows a short message.
 */
class ExportTelling(private val exporter: BookExporter, private val say: (ExportMessage) -> Unit) {
    /** The reader has answered where the copy of [request] should go; see [BookExporter.answered]. */
    fun answered(request: ExportRequest?, place: String?) {
        val signed = request?.signed == true
        val begun = exporter.answered(request, place) { say(ExportMessage.after(it, signed)) }
        if (begun) say(ExportMessage.WORKING)
    }
}

/** What the reader is told about an export. */
enum class ExportMessage {
    WORKING, DONE, FAILED,

    /** It went out with notes written into it, and it was signed: the copy is no longer validly signed. */
    DONE_UNSIGNED;

    companion object {
        fun after(outcome: ExportOutcome, signed: Boolean): ExportMessage = when {
            outcome == ExportOutcome.FAILED -> FAILED
            outcome == ExportOutcome.WITH_NOTES && signed -> DONE_UNSIGNED
            else -> DONE
        }
    }
}
