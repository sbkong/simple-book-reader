package com.simplebookreader.app.annotate

import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Hands a copy of a book, with the reader's annotations inside it, to a place the reader chose. */
class BookExporter(private val files: BookFiles, private val scope: CoroutineScope) {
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
