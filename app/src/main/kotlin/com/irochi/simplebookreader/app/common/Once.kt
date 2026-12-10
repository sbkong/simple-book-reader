package com.irochi.simplebookreader.app.common

import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A piece of work that is done the first time it is asked for and never again. Whoever asks while
 * it is being done waits for it. Work that fails is tried again by the next one who asks.
 */
class Once(private val work: suspend () -> Unit) {
    private val guard = Mutex()
    private var finished = false

    suspend fun done() {
        guard.withLock {
            if (!finished) {
                work()
                finished = true
            }
        }
    }
}

/**
 * Hides, once and before the first page of a book is drawn, the file's own annotations the reader
 * of that book has erased.
 */
class ErasedHidden(private val file: AnnotationFile, private val journal: AnnotationJournal, private val book: BookId) {
    private val once = Once(::hide)

    suspend fun done() = once.done()

    private suspend fun hide() = file.hide(journal.hidden(book))
}
