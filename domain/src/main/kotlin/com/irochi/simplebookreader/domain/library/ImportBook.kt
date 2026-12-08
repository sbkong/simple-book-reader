package com.irochi.simplebookreader.domain.library

import kotlinx.coroutines.flow.first

sealed interface ImportResult {
    data class Imported(val book: Book) : ImportResult

    data object Unsupported : ImportResult

    data object Unreadable : ImportResult

    data object PasswordProtected : ImportResult

    data object Corrupted : ImportResult

    /**
     * The same file was added before, as [existing]. Nothing was added; the reader may add it once
     * more under another name, for which [suggestedTitle] is free.
     */
    data class AlreadyInLibrary(val existing: Book, val suggestedTitle: String) : ImportResult
}

/** The first of "Title (2)", "Title (3)" and so on that no book in [taken] has. */
fun nextFreeTitle(title: String, taken: Collection<String>): String =
    generateSequence(2) { it + 1 }.map { "$title ($it)" }.first { it !in taken }

/** Copies a picked file into the library and adds it as a book, unless it cannot be read. */
class ImportBook(
    private val storage: ImportStorage,
    private val probe: BookProbe,
    private val newId: () -> BookId,
    private val now: () -> Long,
    private val supported: Set<BookFormat>,
) {
    /**
     * Adds the picked file as a book named after the file. A file that is already in the library
     * is not added again unless [underTitle] is given: that is the reader saying they want a
     * second copy, and what to call it.
     */
    suspend operator fun invoke(candidate: ImportCandidate, underTitle: String? = null): ImportResult {
        val format = BookFormat.ofFileName(candidate.fileName)?.takeIf { it in supported }
        return if (format == null) ImportResult.Unsupported else importAs(format, Picked(candidate, underTitle))
    }

    /** What the reader picked, and the name they chose for it if they were asked. */
    private class Picked(val candidate: ImportCandidate, val underTitle: String?) {
        val title: String get() = underTitle ?: candidate.fileName.substringBeforeLast('.')
    }

    private suspend fun importAs(format: BookFormat, picked: Picked): ImportResult {
        val id = newId()
        val stored = storage.files.copyIn(picked.candidate, id, format) ?: return ImportResult.Unreadable
        val fingerprint = storage.files.fingerprintOf(stored)
        val twin = fingerprint?.takeIf { picked.underTitle == null }?.let { storage.twinOf(it) }
        val file = NewFile(id, stored, format, fingerprint)
        return if (twin != null) refuse(id, alreadyHere(twin)) else add(file, picked)
    }

    /** A file copied into the library and not yet a book. */
    private class NewFile(val id: BookId, val stored: StoredBookFile, val format: BookFormat, val fingerprint: String?)

    private suspend fun add(file: NewFile, picked: Picked): ImportResult =
        when (val probed = probe.probe(file.stored, file.format)) {
            is ProbeResult.Readable -> {
                storage.covers.create(file.id, file.stored, file.format)
                val book = Book(file.id, picked.title, file.format, probed.pageCount, now())
                storage.library.add(book)
                file.fingerprint?.let { storage.fingerprints.save(file.id, it) }
                ImportResult.Imported(book)
            }
            ProbeResult.PasswordProtected -> refuse(file.id, ImportResult.PasswordProtected)
            ProbeResult.Corrupted -> refuse(file.id, ImportResult.Corrupted)
        }

    private suspend fun alreadyHere(twin: Book): ImportResult {
        val titles = storage.library.books().first().map { it.title }
        return ImportResult.AlreadyInLibrary(twin, nextFreeTitle(twin.title, titles))
    }

    private suspend fun refuse(id: BookId, result: ImportResult): ImportResult {
        storage.files.delete(id)
        return result
    }
}
