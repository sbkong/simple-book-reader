package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount

/**
 * What the reader has drawn in each book. The app keeps it here, apart from the book's file, and
 * it survives the app being killed. It is written into a PDF only when the reader exports one;
 * the book's own file is never changed by annotating.
 *
 * Also kept here: which of the annotations that were inside the file all along the reader has
 * erased. The file still holds those; they are only no longer shown.
 */
interface AnnotationJournal {
    suspend fun waiting(book: BookId): List<PageAnnotation>

    suspend fun replace(book: BookId, waiting: List<PageAnnotation>)

    /** The annotations inside the book's file that the reader has erased. */
    suspend fun hidden(book: BookId): Set<FileMark> = emptySet()

    /** Remembers these as erased, in place of the ones remembered before. */
    suspend fun hide(book: BookId, marks: Set<FileMark>) = Unit
}

/**
 * Where one annotation sits inside a book's file: its page, and its place among that page's
 * annotations. The file is never changed, so this goes on pointing at the same annotation.
 */
data class FileMark(val page: PageIndex, val index: Int)

/** The annotations that were inside one book's file when it was added. The file is only read. */
interface AnnotationFile {
    /** What is on the page, without what has been hidden. */
    suspend fun on(page: PageIndex): List<SavedAnnotation>

    /** Stops showing and listing these, in place of the ones hidden before. Nothing is written. */
    suspend fun hide(marks: Set<FileMark>)
}

/** Everything in the file, from the first page to the last. */
suspend fun AnnotationFile.throughout(pageCount: PageCount): List<SavedAnnotation> =
    (0 until pageCount.value).flatMap { on(PageIndex(it)) }

/**
 * What an exported copy must differ in from the book's file: the file's own annotations the reader
 * erased are [gone] from it, and what the reader drew is [added].
 */
data class NoteChanges(val gone: Set<FileMark>, val added: List<PageAnnotation>) {
    /** Nothing differs, so the file itself is the copy. */
    val none: Boolean get() = gone.isEmpty() && added.isEmpty()
}

/**
 * A book that keeps its password has its annotations kept so that they cannot be read without it.
 * This makes them readable without it, for when the book itself no longer needs a password.
 */
fun interface NoteUnsealer {
    /** Nothing happens when [password] is not the one the annotations were kept with. */
    suspend fun unseal(book: BookId, password: String)
}
