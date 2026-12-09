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

/** What can be done with a protected book once its password is typed. */
internal class Doors(
    /** Opens the book as it is. False when the password is wrong. */
    val open: suspend (String) -> Boolean,
    /** Takes the protection off the library's copy. False when the password is wrong. */
    val removeProtection: suspend (String) -> Boolean,
    /** Keeps the password while the book stays open, so turning the screen does not ask again. */
    val keep: (String) -> Unit,
)

/**
 * Opens the book with [password]. [forGood] takes the protection off first, and then there is
 * nothing to keep; otherwise the password that opened the book is kept.
 */
internal suspend fun Doors.unlock(password: String, forGood: Boolean): Boolean =
    if (forGood) removeProtection(password) && open(password) else open(password).also { if (it) keep(password) }
