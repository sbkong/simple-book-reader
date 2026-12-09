package com.irochi.simplebookreader.domain.library

/**
 * Takes the password off a book that was added with it kept. From then on the book opens like any
 * other, so it also gets a cover that shows its first page in place of the padlock.
 */
class UnlockForGood(private val unlocker: BookUnlocker, private val files: BookFiles, private val covers: BookCovers) {
    /** False when the password is wrong; the book is then as it was. */
    suspend operator fun invoke(book: Book, password: String): Boolean {
        val file = files.locate(book.id, book.format)
        val unlocked = unlocker.unlock(file, password)
        if (unlocked) covers.create(book.id, file, book.format)
        return unlocked
    }

    /** The same for one book, for where only the password is known. */
    fun of(book: Book): suspend (String) -> Boolean = { password -> invoke(book, password) }
}
