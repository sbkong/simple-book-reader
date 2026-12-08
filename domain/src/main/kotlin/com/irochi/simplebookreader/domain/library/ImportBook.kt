package com.irochi.simplebookreader.domain.library

sealed interface ImportResult {
    data class Imported(val book: Book) : ImportResult

    data object Unsupported : ImportResult

    data object Unreadable : ImportResult

    data object PasswordProtected : ImportResult

    data object Corrupted : ImportResult
}

/** Copies a picked file into the library and adds it as a book, unless it cannot be read. */
class ImportBook(
    private val storage: ImportStorage,
    private val probe: BookProbe,
    private val newId: () -> BookId,
    private val now: () -> Long,
    private val supported: Set<BookFormat>,
) {
    suspend operator fun invoke(candidate: ImportCandidate): ImportResult {
        val format = BookFormat.ofFileName(candidate.fileName)?.takeIf { it in supported }
        return if (format == null) ImportResult.Unsupported else importAs(format, candidate)
    }

    private suspend fun importAs(format: BookFormat, candidate: ImportCandidate): ImportResult {
        val id = newId()
        val stored = storage.files.copyIn(candidate, id, format) ?: return ImportResult.Unreadable
        return when (val probed = probe.probe(stored, format)) {
            is ProbeResult.Readable -> {
                storage.covers.create(id, stored, format)
                val book = Book(id, candidate.fileName.substringBeforeLast('.'), format, probed.pageCount, now())
                storage.library.add(book)
                ImportResult.Imported(book)
            }
            ProbeResult.PasswordProtected -> refuse(id, ImportResult.PasswordProtected)
            ProbeResult.Corrupted -> refuse(id, ImportResult.Corrupted)
        }
    }

    private suspend fun refuse(id: BookId, result: ImportResult): ImportResult {
        storage.files.delete(id)
        return result
    }
}
