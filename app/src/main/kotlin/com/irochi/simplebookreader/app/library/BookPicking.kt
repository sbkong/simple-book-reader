package com.irochi.simplebookreader.app.library

import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.DeleteBook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The books the reader has ticked in the library, and whether they are being asked to confirm
 * deleting them. Picking lasts for as long as at least one book is ticked.
 */
data class Picked(val ids: Set<BookId> = emptySet(), val confirming: Boolean = false) {
    val picking: Boolean get() = ids.isNotEmpty()
}

/** The question put to the reader before deleting: which books, and what each answer does. */
class DeleteAsked(val books: List<Book>, val onDelete: () -> Unit, val onCancel: () -> Unit)

/** Ticking books in the library and deleting the ticked ones. */
class BookPicking(private val scope: CoroutineScope, private val deleteBook: DeleteBook) {
    private val mutableState = MutableStateFlow(Picked())
    val state: StateFlow<Picked> = mutableState.asStateFlow()

    /** Ticks the book, or unticks it. Ticking the first book starts picking; unticking the last one ends it. */
    fun toggle(book: Book) = mutableState.update {
        Picked(if (book.id in it.ids) it.ids - book.id else it.ids + book.id)
    }

    /** Ticks every one of [books]: the ones on the shelf being shown. */
    fun pickAll(books: List<Book>) = mutableState.update { Picked(it.ids + books.map(Book::id)) }

    /** Stops picking; nothing is deleted. */
    fun clear() {
        mutableState.value = Picked()
    }

    /** Asks the reader to confirm deleting what is ticked. With nothing ticked there is nothing to ask. */
    fun askToDelete() = mutableState.update { it.copy(confirming = it.picking) }

    /** The reader backed out of deleting. What was ticked stays ticked. */
    fun cancelDelete() = mutableState.update { it.copy(confirming = false) }

    /** What the reader is being asked to confirm, if anything: the ticked books among [books]. */
    fun asked(books: List<Book>, onDeleted: (Book) -> Unit): DeleteAsked? {
        val now = mutableState.value
        if (!now.confirming) return null
        return DeleteAsked(books.filter { it.id in now.ids }, { confirmDelete(books, onDeleted) }, ::cancelDelete)
    }

    /**
     * Deletes the ticked books among [books] once the reader has confirmed, and tells [onDeleted]
     * about each so its open tab can be closed.
     */
    fun confirmDelete(books: List<Book>, onDeleted: (Book) -> Unit) {
        val asked = mutableState.value
        if (!asked.confirming) return
        mutableState.value = Picked()
        scope.launch {
            books.filter { it.id in asked.ids }.forEach { book ->
                deleteBook(book)
                onDeleted(book)
            }
        }
    }
}
