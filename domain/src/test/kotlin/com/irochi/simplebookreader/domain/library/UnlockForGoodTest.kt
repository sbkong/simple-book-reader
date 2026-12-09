package com.irochi.simplebookreader.domain.library

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UnlockForGoodTest {
    private val book = Book(BookId("kept"), "Kept", BookFormat.PDF, PageCount(4), 1L)
    private val covers = Covers(without = emptySet(), drawable = setOf(book.id))
    private val tried = mutableListOf<Pair<StoredBookFile, String>>()
    private val unlocker = object : BookUnlocker {
        override suspend fun unlock(file: StoredBookFile, password: String): Boolean {
            tried += file to password
            return password == "right"
        }

        override suspend fun pagesWith(file: StoredBookFile, password: String): PageCount? = null
    }
    private val unlock = UnlockForGood(unlocker, Copies, covers)

    @Test
    fun `the right password takes the protection off the library's copy and the book gets its real cover`() = runTest {
        assertTrue(unlock(book, "right"))

        assertEquals(listOf(StoredBookFile("/books/kept.PDF") to "right"), tried)
        assertEquals(StoredBookFile("/books/kept.PDF"), covers.made[book.id])
    }

    @Test
    fun `a wrong password changes nothing and the padlock stays`() = runTest {
        assertFalse(unlock(book, "wrong"))

        assertTrue(covers.asked.isEmpty())
    }

    @Test
    fun `it can be handed out for one book`() = runTest {
        val forThisBook = unlock.of(book)

        assertFalse(forThisBook("wrong"))
        assertTrue(forThisBook("right"))
        assertEquals(listOf(book.id), covers.asked)
    }
}
