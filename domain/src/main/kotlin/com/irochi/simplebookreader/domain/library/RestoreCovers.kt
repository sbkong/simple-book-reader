package com.irochi.simplebookreader.domain.library

import kotlinx.coroutines.flow.first

/**
 * Makes a cover for every book in the library that has none: books added before covers were
 * saved, and books whose cover could not be made at the time. A book that still opens only with
 * its password gets the padlock. A book whose cover cannot be made stays without one.
 */
class RestoreCovers(private val storage: ImportStorage, private val probe: BookProbe) {
    /** Returns how many covers were made. */
    suspend operator fun invoke(): Int =
        storage.library.books().first().count { storage.covers.missing(it.id) && make(it) }

    private suspend fun make(book: Book): Boolean {
        val file = storage.files.locate(book.id, book.format)
        return storage.covers.create(book.id, file, book.format) || lockedCover(book, file)
    }

    private suspend fun lockedCover(book: Book, file: StoredBookFile): Boolean =
        probe.probe(file, book.format) == ProbeResult.PasswordProtected && storage.covers.createLocked(book.id)
}
