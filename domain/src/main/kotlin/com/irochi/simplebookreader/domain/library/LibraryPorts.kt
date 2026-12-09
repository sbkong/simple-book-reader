package com.irochi.simplebookreader.domain.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.OutputStream

/** A file the reader picked, not yet in the library. [source] is an opaque address the file layer understands. */
data class ImportCandidate(val fileName: String, val source: String)

/** The library's own copy of a book file. Annotations are written to this copy, never to the original. */
@JvmInline
value class StoredBookFile(val path: String)

interface Library {
    /** Adds the book, or replaces the one with the same id. */
    suspend fun add(book: Book)

    suspend fun find(id: BookId): Book?

    /**
     * Takes the book out of the library together with everything kept about it: the place reached,
     * layout, bookmarks, highlights and notes. Removing a book that is not there is not an error.
     */
    suspend fun remove(id: BookId)

    /** Every book, most recently added first. Emits again whenever the library changes. */
    fun books(): Flow<List<Book>>
}

interface BookFiles {
    /** Copies the picked file into the library, or returns null when it cannot be read. */
    suspend fun copyIn(candidate: ImportCandidate, id: BookId, format: BookFormat): StoredBookFile?

    /** Removes the copy. Deleting a copy that does not exist is not an error. */
    suspend fun delete(id: BookId)

    /**
     * Copies the library's copy of the book, annotations and all, to a place the reader chose.
     * False when it cannot be written.
     */
    suspend fun copyOut(id: BookId, format: BookFormat, target: String): Boolean

    /** Where the library keeps (or would keep) the copy of this book. */
    fun locate(id: BookId, format: BookFormat): StoredBookFile

    /**
     * A short text that is the same for two files exactly when their contents are the same.
     * Null when the file cannot be read.
     */
    suspend fun fingerprintOf(file: StoredBookFile): String?
}

/**
 * Remembers what each book's file was when it was added. A book's own copy changes once it is
 * annotated, so this is how the same file is recognised when it is picked again.
 */
interface BookFingerprints {
    suspend fun of(book: BookId): String?

    suspend fun save(book: BookId, fingerprint: String)
}

/** Files outside the library, at places the reader chose with the system's file picker. */
interface OutsideFiles {
    /** Lets [content] write the file at [target]. False when the place cannot be written. */
    suspend fun write(target: String, content: (OutputStream) -> Unit): Boolean

    /** The text of the file at [source], or null when it cannot be read. */
    suspend fun textOf(source: String): String?
}

/** The image file shown for a book in the library. It may not exist. */
@JvmInline
value class StoredCover(val path: String)

/** Makes each book's cover once, when the book is added, so the library never has to open the book to show it. */
interface BookCovers {
    /** Saves a cover image for the stored book. Returns false when no cover could be made. */
    suspend fun create(id: BookId, file: StoredBookFile, format: BookFormat): Boolean

    /**
     * Saves a cover that shows only that the book is locked, for a book kept protected: its own
     * first page is what the password hides. False when none could be made.
     */
    suspend fun createLocked(id: BookId): Boolean = false

    /** Whether the book has no saved cover, as when it was added before covers were made. */
    suspend fun missing(id: BookId): Boolean = false

    suspend fun delete(id: BookId)

    fun locate(id: BookId): StoredCover
}

/** Where an import puts what it produces: the book record, the file copy, the cover and the file's fingerprint. */
class ImportStorage(
    val library: Library,
    val files: BookFiles,
    val covers: BookCovers,
    val fingerprints: BookFingerprints,
) {
    /**
     * The book already in the library that was made from a file with this fingerprint, if any.
     * A book added before fingerprints were kept gets one now, from its copy as it is today.
     */
    suspend fun twinOf(fingerprint: String): Book? =
        library.books().first().firstOrNull { fingerprintOf(it) == fingerprint }

    private suspend fun fingerprintOf(book: Book): String? = fingerprints.of(book.id)
        ?: files.fingerprintOf(files.locate(book.id, book.format))?.also { fingerprints.save(book.id, it) }
}

sealed interface ProbeResult {
    data class Readable(val pageCount: PageCount) : ProbeResult

    data object PasswordProtected : ProbeResult

    /** The seller locked the book to its own app (DRM). No password the reader has opens it. */
    data object RightsProtected : ProbeResult

    data object Corrupted : ProbeResult
}

fun interface BookProbe {
    suspend fun probe(file: StoredBookFile, format: BookFormat): ProbeResult
}

/** Deals with the library's copy of a book that opens only with a password. The picked file is never touched. */
interface BookUnlocker {
    /**
     * Takes the protection off the copy, so it opens like any other book from then on. False when
     * the password is wrong or the copy cannot be rewritten; the copy is then as it was.
     */
    suspend fun unlock(file: StoredBookFile, password: String): Boolean

    /** How long the protected copy is, read with its password and left protected. Null when the password is wrong. */
    suspend fun pagesWith(file: StoredBookFile, password: String): PageCount?
}

/** For where no book can be protected: no password opens anything. */
object NoUnlocker : BookUnlocker {
    override suspend fun unlock(file: StoredBookFile, password: String) = false

    override suspend fun pagesWith(file: StoredBookFile, password: String): PageCount? = null
}

/**
 * The reader's answer for a protected file: its password, and whether the library's copy should
 * lose the protection. If it keeps it, the password is asked for every time the book is opened.
 */
data class BookKey(val password: String, val removeProtection: Boolean)
