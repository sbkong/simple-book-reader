package com.irochi.simplebookreader.domain.library

import kotlinx.coroutines.flow.first

sealed interface ImportResult {
    data class Imported(val book: Book) : ImportResult

    data object Unsupported : ImportResult

    data object Unreadable : ImportResult

    /** The file opens only with a password, and none was given. Nothing was added. */
    data object PasswordProtected : ImportResult

    /** The password given does not open the file. Nothing was added; the reader may try another. */
    data object WrongPassword : ImportResult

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
    private val unlocker: BookUnlocker = BookUnlocker { _, _ -> false },
) {
    /**
     * Adds the picked file as a book named after the file. A file that is already in the library
     * is not added again unless [underTitle] is given: that is the reader saying they want a
     * second copy, and what to call it. A file that opens only with a password is added when
     * [password] opens it; the library's copy is then kept without the protection.
     */
    suspend operator fun invoke(
        candidate: ImportCandidate,
        underTitle: String? = null,
        password: String? = null,
    ): ImportResult {
        val format = BookFormat.ofFileName(candidate.fileName)?.takeIf { it in supported }
        val picked = Picked(candidate, underTitle, password)
        return if (format == null) ImportResult.Unsupported else importAs(format, picked)
    }

    /** What the reader picked, and what they answered if they were asked for a name or a password. */
    private class Picked(val candidate: ImportCandidate, val underTitle: String?, val password: String?) {
        val title: String get() = underTitle ?: candidate.fileName.substringBeforeLast('.')

        /** The same pick once its password has been used. */
        fun unlocked() = Picked(candidate, underTitle, null)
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
            ProbeResult.PasswordProtected -> unlock(file, picked)
            ProbeResult.Corrupted -> refuse(file.id, ImportResult.Corrupted)
        }

    /** Takes the protection off the copy with the reader's password and adds what is left. */
    private suspend fun unlock(file: NewFile, picked: Picked): ImportResult {
        val password = picked.password ?: return refuse(file.id, ImportResult.PasswordProtected)
        val opened = unlocker.unlock(file.stored, password)
        return if (opened) add(file, picked.unlocked()) else refuse(file.id, ImportResult.WrongPassword)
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
