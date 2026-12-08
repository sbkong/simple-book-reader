package com.irochi.simplebookreader.app.reader

import com.irochi.simplebookreader.domain.library.BookId
import java.util.concurrent.ConcurrentHashMap

/**
 * The passwords of the protected books that are open right now. They live in memory only: a book's
 * password is forgotten when the book is closed, and all of them when the app is.
 */
class OpenKeys {
    private val keys = ConcurrentHashMap<BookId, String>()

    fun of(book: BookId): String? = keys[book]

    fun keep(book: BookId, password: String) {
        keys[book] = password
    }

    fun forget(book: BookId) {
        keys.remove(book)
    }
}
