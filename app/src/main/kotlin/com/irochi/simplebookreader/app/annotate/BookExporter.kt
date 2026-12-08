package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A copy of [book] the reader asked for; [saveFirst] writes what is still waiting and is waited for. */
class ExportRequest(val book: Book, val saveFirst: () -> Job)

/** Hands a copy of a book, with the reader's annotations inside it, to a place the reader chose. */
class BookExporter(private val files: BookFiles, private val scope: CoroutineScope) {
    /**
     * The reader has answered where the copy should go. Nothing happens when they backed out
     * ([place] is null) or there was no request.
     */
    fun answered(request: ExportRequest?, place: String?, onDone: (Boolean) -> Unit) {
        if (request != null && place != null) export(request.book, place, request.saveFirst, onDone)
    }

    /**
     * [saveFirst] writes anything still waiting into the book and is waited for, so the copy holds
     * everything. [onDone] is told whether the copy was written.
     */
    fun export(book: Book, target: String, saveFirst: () -> Job, onDone: (Boolean) -> Unit) {
        scope.launch {
            saveFirst().join()
            onDone(files.copyOut(book.id, book.format, target))
        }
    }
}
