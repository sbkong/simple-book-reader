package com.irochi.simplebookreader.domain.library

import com.irochi.simplebookreader.domain.annotation.NoteUnsealer

/**
 * Takes the password off a book that was added with it kept. From then on the book opens like any
 * other, so it also gets a cover that shows its first page in place of the padlock, and what the
 * reader drew in it no longer needs the password either.
 */
class UnlockForGood(
    private val unlocker: BookUnlocker,
    private val files: BookFiles,
    private val covers: BookCovers,
    private val notes: NoteUnsealer = NoteUnsealer { _, _ -> },
) {
    /**
     * False when the password is wrong; the book is then as it was. The annotations are freed
     * before the file is: cut short in between, the book still asks for its password and that
     * still opens everything, whereas the other way round they could never be read again.
     */
    suspend operator fun invoke(book: Book, password: String): Boolean {
        val file = files.locate(book.id, book.format)
        notes.unseal(book.id, password)
        val unlocked = unlocker.unlock(file, password)
        if (unlocked) covers.create(book.id, file, book.format)
        return unlocked
    }

    /** The same for one book, for where only the password is known. */
    fun of(book: Book): suspend (String) -> Boolean = { password -> invoke(book, password) }
}
