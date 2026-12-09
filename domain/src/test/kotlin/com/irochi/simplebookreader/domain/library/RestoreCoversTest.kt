package com.irochi.simplebookreader.domain.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RestoreCoversTest {
    private val plain = Book(BookId("plain"), "Plain", BookFormat.PDF, PageCount(3), 1L)
    private val covered = Book(BookId("covered"), "Covered", BookFormat.EPUB, PageCount(1), 2L)
    private val locked = Book(BookId("locked"), "Locked", BookFormat.PDF, PageCount(5), 3L)
    private val broken = Book(BookId("broken"), "Broken", BookFormat.PDF, PageCount(2), 4L)
    private val covers = Covers(without = setOf(plain.id, locked.id, broken.id), drawable = setOf(plain.id))
    private val storage = ImportStorage(BooksOnHand(listOf(plain, covered, locked, broken)), Copies, covers, NoPrints)
    private val probe = BookProbe { file, _ ->
        if (file.path.contains("locked")) ProbeResult.PasswordProtected else ProbeResult.Corrupted
    }

    @Test
    fun `a book without a cover gets one from its own file and a book with a cover is left alone`() = runTest {
        RestoreCovers(storage, probe)()

        assertEquals(StoredBookFile("/books/plain.PDF"), covers.made[plain.id])
        assertEquals(false, covered.id in covers.asked, "its cover is there already")
    }

    @Test
    fun `a book still protected gets the padlock and a book that cannot be drawn gets nothing`() = runTest {
        val made = RestoreCovers(storage, probe)()

        assertEquals(listOf(locked.id), covers.padlocks)
        assertEquals(2, made, "the plain one and the locked one; the broken one stays without")
    }

    @Test
    fun `nothing is made when every book has its cover`() = runTest {
        val all = Covers(without = emptySet(), drawable = setOf(plain.id))

        val made = RestoreCovers(ImportStorage(BooksOnHand(listOf(plain, locked)), Copies, all, NoPrints), probe)()

        assertEquals(0, made)
        assertEquals(emptyList<BookId>(), all.asked + all.padlocks)
    }
}

private class BooksOnHand(private val all: List<Book>) : Library {
    override suspend fun add(book: Book) = Unit
    override suspend fun find(id: BookId): Book? = all.firstOrNull { it.id == id }
    override suspend fun remove(id: BookId) = Unit
    override fun books(): Flow<List<Book>> = flowOf(all)
}

internal object Copies : BookFiles {
    override suspend fun copyIn(candidate: ImportCandidate, id: BookId, format: BookFormat): StoredBookFile? = null
    override suspend fun delete(id: BookId) = Unit
    override suspend fun copyOut(id: BookId, format: BookFormat, target: String) = false
    override fun locate(id: BookId, format: BookFormat) = StoredBookFile("/books/${id.value}.$format")
    override suspend fun fingerprintOf(file: StoredBookFile): String? = null
}

private object NoPrints : BookFingerprints {
    override suspend fun of(book: BookId): String? = null
    override suspend fun save(book: BookId, fingerprint: String) = Unit
}

internal class Covers(private val without: Set<BookId>, private val drawable: Set<BookId>) : BookCovers {
    val asked = mutableListOf<BookId>()
    val made = mutableMapOf<BookId, StoredBookFile>()
    val padlocks = mutableListOf<BookId>()

    override suspend fun create(id: BookId, file: StoredBookFile, format: BookFormat): Boolean {
        asked += id
        if (id in drawable) made[id] = file
        return id in drawable
    }

    override suspend fun createLocked(id: BookId): Boolean {
        padlocks += id
        return true
    }

    override suspend fun missing(id: BookId) = id in without
    override suspend fun delete(id: BookId) = Unit
    override fun locate(id: BookId) = StoredCover("/covers/${id.value}.jpg")
}
