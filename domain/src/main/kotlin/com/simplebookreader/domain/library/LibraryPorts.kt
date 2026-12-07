package com.simplebookreader.domain.library

/** A file the reader picked, not yet in the library. [source] is an opaque address the file layer understands. */
data class ImportCandidate(val fileName: String, val source: String)

/** The library's own copy of a book file. Annotations are written to this copy, never to the original. */
@JvmInline
value class StoredBookFile(val path: String)

interface Library {
    suspend fun add(book: Book)
}

interface BookFiles {
    suspend fun copyIn(candidate: ImportCandidate, id: BookId, format: BookFormat): StoredBookFile

    suspend fun delete(id: BookId)
}

sealed interface ProbeResult {
    data class Readable(val pageCount: PageCount) : ProbeResult

    data object PasswordProtected : ProbeResult

    data object Corrupted : ProbeResult
}

fun interface BookProbe {
    suspend fun probe(file: StoredBookFile, format: BookFormat): ProbeResult
}
