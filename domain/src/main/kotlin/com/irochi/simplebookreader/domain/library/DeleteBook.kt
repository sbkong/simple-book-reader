package com.irochi.simplebookreader.domain.library

/**
 * Removes a book from the library: its record and everything kept about it, the library's copy of
 * its file (with the annotations written into it) and its cover. Files the reader exported, and
 * the file the book was first picked from, are not the library's and are left alone.
 */
class DeleteBook(private val storage: ImportStorage) {
    suspend operator fun invoke(book: Book) {
        // The record goes first: if the rest were interrupted, stray files are harmless, while a
        // book left in the library without its file would open as missing.
        storage.library.remove(book.id)
        storage.files.delete(book.id)
        storage.covers.delete(book.id)
    }
}
