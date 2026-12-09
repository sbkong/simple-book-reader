package com.irochi.simplebookreader.domain.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ImportBookTest {
    private val library = FakeLibrary()
    private val files = FakeBookFiles()
    private val probe = FakeProbe()
    private val covers = FakeCovers()
    private val fingerprints = FakeFingerprints()
    private val importBook = ImportBook(
        storage = ImportStorage(library, files, covers, fingerprints),
        probe = probe,
        newId = { BookId("book-${library.books.size + 1}") },
        now = { 1_000L },
        supported = setOf(BookFormat.PDF),
        unlocker = object : BookUnlocker {
            override suspend fun unlock(file: StoredBookFile, password: String): Boolean {
                unlockTries += file to password
                return (password == RIGHT_PASSWORD).also { if (it) probe.result = behindThePassword }
            }

            override suspend fun pagesWith(file: StoredBookFile, password: String): PageCount? {
                looks += file to password
                return PageCount(12).takeIf { password == RIGHT_PASSWORD }
            }
        },
    )
    private val looks = mutableListOf<Pair<StoredBookFile, String>>()
    private val unlockTries = mutableListOf<Pair<StoredBookFile, String>>()
    private var behindThePassword: ProbeResult = ProbeResult.Readable(PageCount(12))

    @Test
    fun `importing a readable PDF puts it in the library under its file name`() = runTest {
        probe.result = ProbeResult.Readable(PageCount(373))

        val result = importBook(ImportCandidate("밑바닥부터 시작하는 딥러닝4.pdf", "content://picked/1"))

        val expected = Book(BookId("book-1"), "밑바닥부터 시작하는 딥러닝4", BookFormat.PDF, PageCount(373), addedAt = 1_000L)
        assertEquals(ImportResult.Imported(expected), result)
        assertEquals(listOf(expected), library.books)
        assertEquals(listOf(BookId("book-1")), files.stored)
        assertEquals("/books/book-1", probe.probedFile?.path)
        assertEquals("content://picked/1", files.lastSource)
        assertEquals(listOf(BookId("book-1") to StoredBookFile("/books/book-1")), covers.made)
    }

    @Test
    fun `picking a file that is already in the library adds nothing and offers a free name`() = runTest {
        probe.result = ProbeResult.Readable(PageCount(10))
        files.contents["content://picked/1"] = "the same bytes"
        files.contents["content://elsewhere/copy"] = "the same bytes"
        val first = (importBook(ImportCandidate("Novel.pdf", "content://picked/1")) as ImportResult.Imported).book

        val again = importBook(ImportCandidate("renamed by the reader.pdf", "content://elsewhere/copy"))

        assertEquals(ImportResult.AlreadyInLibrary(first, "Novel (2)"), again)
        assertEquals(listOf(first), library.books)
        assertEquals(listOf(first.id), files.stored, "the second copy is removed again")
        assertEquals(1, covers.made.size)
    }

    @Test
    fun `the reader can add the same file once more under another name`() = runTest {
        probe.result = ProbeResult.Readable(PageCount(10))
        files.contents["content://picked/1"] = "the same bytes"
        importBook(ImportCandidate("Novel.pdf", "content://picked/1"))

        val second = importBook(ImportCandidate("Novel.pdf", "content://picked/1"), underTitle = "Novel (2)")

        assertTrue(second is ImportResult.Imported)
        assertEquals(listOf("Novel", "Novel (2)"), library.books.map { it.title })
        assertEquals(2, files.stored.size)
    }

    @Test
    fun `a third copy is offered the next free name`() = runTest {
        probe.result = ProbeResult.Readable(PageCount(10))
        files.contents["content://picked/1"] = "the same bytes"
        importBook(ImportCandidate("Novel.pdf", "content://picked/1"))
        importBook(ImportCandidate("Novel.pdf", "content://picked/1"), underTitle = "Novel (2)")

        val third = importBook(ImportCandidate("Novel.pdf", "content://picked/1")) as ImportResult.AlreadyInLibrary

        assertEquals("Novel (3)", third.suggestedTitle)
        assertEquals("Novel (2)", nextFreeTitle("Novel", listOf("Novel")))
        assertEquals("Novel (4)", nextFreeTitle("Novel", listOf("Novel", "Novel (2)", "Novel (3)")))
    }

    @Test
    fun `two different files with the same name are two books`() = runTest {
        probe.result = ProbeResult.Readable(PageCount(10))
        files.contents["content://picked/1"] = "first edition"
        files.contents["content://picked/2"] = "second edition"

        importBook(ImportCandidate("Novel.pdf", "content://picked/1"))
        val other = importBook(ImportCandidate("Novel.pdf", "content://picked/2"))

        assertTrue(other is ImportResult.Imported)
        assertEquals(2, library.books.size)
    }

    @Test
    fun `a book added before fingerprints were kept is recognised from its copy and remembered`() = runTest {
        probe.result = ProbeResult.Readable(PageCount(10))
        val old = Book(BookId("old"), "Old Book", BookFormat.PDF, PageCount(10), addedAt = 1L)
        library.books += old
        files.kept["/books/old"] = "old bytes"
        files.contents["content://picked/1"] = "old bytes"

        val again = importBook(ImportCandidate("Old Book.pdf", "content://picked/1"))

        assertEquals(ImportResult.AlreadyInLibrary(old, "Old Book (2)"), again)
        assertEquals("print:old bytes", fingerprints.saved[BookId("old")])
    }

    @Test
    fun `a book whose own copy has changed since it was added is still recognised by what it was`() = runTest {
        probe.result = ProbeResult.Readable(PageCount(10))
        files.contents["content://picked/1"] = "original bytes"
        val first = (importBook(ImportCandidate("Novel.pdf", "content://picked/1")) as ImportResult.Imported).book
        files.kept["/books/${first.id.value}"] = "original bytes with annotations written in"

        val again = importBook(ImportCandidate("Novel.pdf", "content://picked/1"))

        assertTrue(again is ImportResult.AlreadyInLibrary)
    }

    @Test
    fun `when a file cannot be fingerprinted it is simply added`() = runTest {
        probe.result = ProbeResult.Readable(PageCount(10))
        files.fingerprintable = false

        importBook(ImportCandidate("Novel.pdf", "content://picked/1"))
        val again = importBook(ImportCandidate("Novel.pdf", "content://picked/1"))

        assertTrue(again is ImportResult.Imported)
        assertTrue(fingerprints.saved.isEmpty())
    }

    @Test
    fun `deleting a book removes its record, its copy and its cover and leaves other books alone`() = runTest {
        probe.result = ProbeResult.Readable(PageCount(10))
        files.contents["content://picked/1"] = "one"
        files.contents["content://picked/2"] = "two"
        val gone = (importBook(ImportCandidate("Gone.pdf", "content://picked/1")) as ImportResult.Imported).book
        val kept = (importBook(ImportCandidate("Kept.pdf", "content://picked/2")) as ImportResult.Imported).book

        DeleteBook(ImportStorage(library, files, covers, fingerprints))(gone)

        assertEquals(listOf(kept), library.books)
        assertEquals(listOf(kept.id), files.stored)
        assertEquals(listOf(gone.id), covers.deleted)
    }

    @Test
    fun `a deleted book can be added again as if for the first time`() = runTest {
        probe.result = ProbeResult.Readable(PageCount(10))
        files.contents["content://picked/1"] = "one"
        val first = (importBook(ImportCandidate("Novel.pdf", "content://picked/1")) as ImportResult.Imported).book
        DeleteBook(ImportStorage(library, files, covers, fingerprints))(first)

        val again = importBook(ImportCandidate("Novel.pdf", "content://picked/1"))

        assertTrue(again is ImportResult.Imported, "the fingerprint of a book that is gone does not count")
        assertEquals(1, library.books.size)
    }

    @Test
    fun `a book locked by its seller is refused as such and leaves nothing behind`() = runTest {
        probe.result = ProbeResult.RightsProtected

        val result = importBook(ImportCandidate("bought.pdf", "content://picked/2"))

        assertEquals(ImportResult.RightsProtected, result)
        assertTrue(library.books.isEmpty())
        assertTrue(files.stored.isEmpty())
    }

    @Test
    fun `a corrupted file is refused and leaves nothing behind`() = runTest {
        probe.result = ProbeResult.Corrupted

        val result = importBook(ImportCandidate("broken.pdf", "content://picked/2"))

        assertEquals(ImportResult.Corrupted, result)
        assertTrue(covers.made.isEmpty())
        assertTrue(library.books.isEmpty())
        assertTrue(files.stored.isEmpty())
    }

    @Test
    fun `a book whose cover cannot be made is still imported`() = runTest {
        probe.result = ProbeResult.Readable(PageCount(2))
        covers.succeeds = false

        val result = importBook(ImportCandidate("plain.pdf", "content://picked/7"))

        assertTrue(result is ImportResult.Imported)
        assertEquals(1, library.books.size)
    }

    @Test
    fun `a password protected file picked without a password is not added and leaves nothing behind`() = runTest {
        probe.result = ProbeResult.PasswordProtected

        val result = importBook(ImportCandidate("secret.pdf", "content://picked/3"))

        assertEquals(ImportResult.PasswordProtected, result)
        assertTrue(library.books.isEmpty())
        assertTrue(files.stored.isEmpty())
        assertTrue(unlockTries.isEmpty(), "no password was given, so none is tried")
    }

    @Test
    fun `the right password takes the protection off the copy and the book is added`() = runTest {
        probe.result = ProbeResult.PasswordProtected

        val result = importBook(ImportCandidate("secret.pdf", "content://picked/3"), key = OPEN_IT)

        val expected = Book(BookId("book-1"), "secret", BookFormat.PDF, PageCount(12), addedAt = 1_000L)
        assertEquals(ImportResult.Imported(expected), result)
        assertEquals(listOf(expected), library.books)
        assertEquals(listOf(StoredBookFile("/books/book-1") to RIGHT_PASSWORD), unlockTries)
        assertEquals(listOf(BookId("book-1") to StoredBookFile("/books/book-1")), covers.made)
    }

    @Test
    fun `a protected file the reader keeps protected is added as it is and without a cover`() = runTest {
        probe.result = ProbeResult.PasswordProtected

        val result = importBook(ImportCandidate("secret.pdf", "content://picked/3"), key = KEEP_IT)

        val expected = Book(BookId("book-1"), "secret", BookFormat.PDF, PageCount(12), addedAt = 1_000L)
        assertEquals(ImportResult.Imported(expected), result)
        assertEquals(listOf(expected), library.books)
        assertEquals(listOf(BookId("book-1")), files.stored)
        assertEquals(listOf(StoredBookFile("/books/book-1") to RIGHT_PASSWORD), looks)
        assertTrue(unlockTries.isEmpty(), "the copy is not rewritten")
        assertTrue(covers.made.isEmpty(), "a picture of the first page would show what the password hides")
        assertEquals(listOf(BookId("book-1")), covers.locked, "so the cover shows a padlock")
    }

    @Test
    fun `a wrong password for a file kept protected adds nothing and leaves nothing behind`() = runTest {
        probe.result = ProbeResult.PasswordProtected

        val wrong = BookKey("a guess", removeProtection = false)
        val result = importBook(ImportCandidate("secret.pdf", "content://picked/3"), key = wrong)

        assertEquals(ImportResult.WrongPassword, result)
        assertTrue(library.books.isEmpty())
        assertTrue(files.stored.isEmpty())
        assertTrue(covers.locked.isEmpty(), "no cover is made for a book that was not added")
    }

    @Test
    fun `a book kept protected is recognised when its file is picked again`() = runTest {
        probe.result = ProbeResult.PasswordProtected
        files.contents["content://picked/3"] = "locked bytes"
        val candidate = ImportCandidate("secret.pdf", "content://picked/3")
        val first = (importBook(candidate, key = KEEP_IT) as ImportResult.Imported).book

        assertEquals(ImportResult.AlreadyInLibrary(first, "secret (2)"), importBook(candidate))
    }

    @Test
    fun `where no book can be protected a file kept protected is refused too`() = runTest {
        probe.result = ProbeResult.PasswordProtected
        val plain = ImportBook(
            ImportStorage(library, files, covers, fingerprints),
            probe,
            { BookId("book-9") },
            { 1L },
            setOf(BookFormat.PDF),
        )

        val result = plain(ImportCandidate("secret.pdf", "content://x"), key = KEEP_IT)

        assertEquals(ImportResult.WrongPassword, result)
        assertTrue(files.stored.isEmpty())
    }

    @Test
    fun `a wrong password adds nothing and leaves nothing behind`() = runTest {
        probe.result = ProbeResult.PasswordProtected

        val guess = BookKey("a guess", removeProtection = true)
        val result = importBook(ImportCandidate("secret.pdf", "content://picked/3"), key = guess)

        assertEquals(ImportResult.WrongPassword, result)
        assertTrue(library.books.isEmpty())
        assertTrue(files.stored.isEmpty())
        assertTrue(covers.made.isEmpty())
    }

    @Test
    fun `a copy that still asks for a password after unlocking is not added`() = runTest {
        probe.result = ProbeResult.PasswordProtected
        behindThePassword = ProbeResult.PasswordProtected

        val result = importBook(ImportCandidate("secret.pdf", "content://picked/3"), key = OPEN_IT)

        assertEquals(ImportResult.PasswordProtected, result)
        assertEquals(1, unlockTries.size, "the password is tried once, not again and again")
        assertTrue(files.stored.isEmpty())
    }

    @Test
    fun `an unlocked book is recognised when its protected file is picked again`() = runTest {
        probe.result = ProbeResult.PasswordProtected
        files.contents["content://picked/3"] = "locked bytes"
        val candidate = ImportCandidate("secret.pdf", "content://picked/3")
        val first = (importBook(candidate, key = OPEN_IT) as ImportResult.Imported).book
        probe.result = ProbeResult.PasswordProtected

        val again = importBook(candidate)

        assertEquals(ImportResult.AlreadyInLibrary(first, "secret (2)"), again)
        assertEquals(1, unlockTries.size)
    }

    @Test
    fun `a second copy of a protected file takes both the new name and the password`() = runTest {
        probe.result = ProbeResult.PasswordProtected
        files.contents["content://picked/3"] = "locked bytes"
        val candidate = ImportCandidate("secret.pdf", "content://picked/3")
        importBook(candidate, key = OPEN_IT)
        probe.result = ProbeResult.PasswordProtected

        val second = importBook(candidate, underTitle = "secret (2)", key = OPEN_IT)

        assertEquals("secret (2)", (second as ImportResult.Imported).book.title)
        assertEquals(2, library.books.size)
    }

    @Test
    fun `without an unlocker no password opens a protected file`() = runTest {
        probe.result = ProbeResult.PasswordProtected
        val plain = ImportBook(
            ImportStorage(library, files, covers, fingerprints),
            probe,
            { BookId("book-9") },
            { 1L },
            setOf(BookFormat.PDF),
        )

        val guess = BookKey("any", removeProtection = true)

        val result = plain(ImportCandidate("secret.pdf", "content://x"), key = guess)

        assertEquals(ImportResult.WrongPassword, result)
        assertTrue(files.stored.isEmpty())
    }

    @Test
    fun `a book format the app cannot read yet is refused without being copied`() = runTest {
        val result = importBook(ImportCandidate("novel.epub", "content://picked/5"))

        assertEquals(ImportResult.Unsupported, result)
        assertEquals(0, files.copies)
    }

    @Test
    fun `a picked file that cannot be read is refused`() = runTest {
        files.readable = false

        val result = importBook(ImportCandidate("gone.pdf", "content://picked/6"))

        assertEquals(ImportResult.Unreadable, result)
        assertTrue(library.books.isEmpty())
    }

    @Test
    fun `a file that is not a book is refused without being copied`() = runTest {
        val result = importBook(ImportCandidate("photo.jpg", "content://picked/4"))

        assertEquals(ImportResult.Unsupported, result)
        assertEquals(0, files.copies)
        assertTrue(library.books.isEmpty())
    }
}

private class FakeLibrary : Library {
    val books = mutableListOf<Book>()
    override suspend fun add(book: Book) {
        yield()
        books += book
    }

    override suspend fun find(id: BookId): Book? = books.firstOrNull { it.id == id }

    override suspend fun remove(id: BookId) {
        yield()
        books.removeAll { it.id == id }
    }

    override fun books(): Flow<List<Book>> = flowOf(books.toList())
}

private class FakeBookFiles : BookFiles {
    val stored = mutableListOf<BookId>()
    var copies = 0
    var lastSource: String? = null
    var readable = true
    override suspend fun copyIn(candidate: ImportCandidate, id: BookId, format: BookFormat): StoredBookFile? {
        yield()
        if (!readable) return null
        copies++
        stored += id
        lastSource = candidate.source
        kept["/books/${id.value}"] = contents[candidate.source] ?: candidate.source
        return StoredBookFile("/books/${id.value}")
    }

    /** What each picked file holds, and what each library copy holds now. */
    val contents = mutableMapOf<String, String>()
    val kept = mutableMapOf<String, String>()
    var fingerprintable = true

    override suspend fun fingerprintOf(file: StoredBookFile): String? =
        kept[file.path]?.takeIf { fingerprintable }?.let { "print:$it" }

    override suspend fun delete(id: BookId) {
        yield()
        stored -= id
    }

    override suspend fun copyOut(id: BookId, format: BookFormat, target: String) = true

    override fun locate(id: BookId, format: BookFormat) = StoredBookFile("/books/${id.value}")
}

private class FakeFingerprints : BookFingerprints {
    val saved = mutableMapOf<BookId, String>()
    override suspend fun of(book: BookId): String? = saved[book]

    override suspend fun save(book: BookId, fingerprint: String) {
        saved[book] = fingerprint
    }
}

private class FakeCovers : BookCovers {
    val made = mutableListOf<Pair<BookId, StoredBookFile>>()
    var succeeds = true
    override suspend fun create(id: BookId, file: StoredBookFile, format: BookFormat): Boolean {
        yield()
        if (succeeds) made += id to file
        return succeeds
    }

    val locked = mutableListOf<BookId>()

    override suspend fun createLocked(id: BookId): Boolean {
        locked += id
        return true
    }

    val deleted = mutableListOf<BookId>()

    override suspend fun delete(id: BookId) {
        deleted += id
    }

    override fun locate(id: BookId) = StoredCover("/covers/${id.value}")
}

private const val RIGHT_PASSWORD = "reader"
private val OPEN_IT = BookKey(RIGHT_PASSWORD, removeProtection = true)
private val KEEP_IT = BookKey(RIGHT_PASSWORD, removeProtection = false)

private class FakeProbe : BookProbe {
    var result: ProbeResult = ProbeResult.Corrupted
    var probedFile: StoredBookFile? = null
    override suspend fun probe(file: StoredBookFile, format: BookFormat): ProbeResult {
        yield()
        probedFile = file
        return result
    }
}
