package com.irochi.simplebookreader.app.epub

import android.content.res.Resources
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.EpubHighlights
import com.irochi.simplebookreader.domain.annotation.SetStamp
import com.irochi.simplebookreader.domain.annotation.SharedBook
import com.irochi.simplebookreader.domain.annotation.SharedBookmark
import com.irochi.simplebookreader.domain.annotation.TiedStroke
import com.irochi.simplebookreader.domain.annotation.TiedStrokes
import com.irochi.simplebookreader.domain.annotation.decodeBookmarks
import com.irochi.simplebookreader.domain.annotation.decodeAnnotationSet
import com.irochi.simplebookreader.domain.annotation.decodeStrokes
import com.irochi.simplebookreader.domain.annotation.encodeAnnotationSet
import com.irochi.simplebookreader.domain.annotation.file
import com.irochi.simplebookreader.domain.annotation.notesAsHtml
import com.irochi.simplebookreader.domain.annotation.notesAsMarkdown
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFiles
import com.irochi.simplebookreader.domain.library.OutsideFiles
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.Bookmarks
import com.irochi.simplebookreader.domain.reading.bookmarksNear
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** The forms an EPUB's highlights and notes can leave the app in. */
enum class NotesExport(val extension: String) {
    /** The file other EPUB readers, such as Thorium Reader, open over the same book. */
    ANNOTATION_FILE(".annotation"),

    /** A copy of the book with that file placed inside it. */
    EPUB_WITH_NOTES(".epub"),

    /** Everything marked, to read in a browser. */
    WEB_PAGE(".html"),

    /** Everything marked, as plain text with light markup. */
    MARKDOWN(".md"),
}

/** The open book as far as its notes are concerned: its highlights and its bookmarks. */
class NotesShelf(
    val book: Book,
    val highlights: List<EpubHighlight>,
    val sharing: EpubSharing,
    val bookmarks: List<Bookmark> = emptyList(),
    /** What the reader drew by hand in the book. */
    val strokes: List<TiedStroke> = emptyList(),
)

/** Something the reader asked to do with a book's notes that needs them to pick a place first. */
sealed interface NotesRequest {
    val shelf: NotesShelf

    class Export(val kind: NotesExport, override val shelf: NotesShelf) : NotesRequest {
        /** The name suggested for the new file. */
        val fileName: String get() = shelf.book.title + kind.extension
    }

    class Import(override val shelf: NotesShelf) : NotesRequest
}

/** How a request ended. */
sealed interface NotesResult {
    data class Exported(val written: Boolean) : NotesResult

    /** [count] highlights were added, or null when the file is not an annotation file. */
    data class Imported(val count: Int?) : NotesResult
}

/** What to tell the reader about how a request ended. */
fun NotesResult.message(resources: Resources): String = when (this) {
    is NotesResult.Exported -> resources.getString(if (written) R.string.export_done else R.string.export_failed)
    is NotesResult.Imported -> importMessage(count, resources)
}

private fun importMessage(count: Int?, resources: Resources): String = when (count) {
    null -> resources.getString(R.string.notes_import_unreadable)
    0 -> resources.getString(R.string.notes_import_none)
    else -> resources.getQuantityString(R.plurals.notes_imported, count, count)
}

/** Where notes are written to, read from and kept. */
class NotesPlaces(
    val outside: OutsideFiles,
    val books: BookFiles,
    val kept: EpubHighlights,
    val marks: Bookmarks,
    /** Where strokes drawn by hand are kept. */
    val drawn: TiedStrokes,
)

/** Takes an EPUB's highlights and notes out of the app, and brings in ones made elsewhere. */
class EpubNotes(
    private val places: NotesPlaces,
    private val scope: CoroutineScope,
    private val stamp: () -> SetStamp = { SetStamp(UUID.randomUUID().toString(), System.currentTimeMillis()) },
) {
    /**
     * The reader has answered where the file is or should go. Nothing happens when they backed out
     * ([place] is null) or there was no request.
     */
    fun answered(request: NotesRequest?, place: String?, onDone: (NotesResult) -> Unit) {
        if (request == null || place == null) return
        scope.launch { onDone(carriedOut(request, place)) }
    }

    private suspend fun carriedOut(request: NotesRequest, place: String): NotesResult = when (request) {
        is NotesRequest.Export -> NotesResult.Exported(export(request, place))
        is NotesRequest.Import -> NotesResult.Imported(import(request.shelf, place))
    }

    private suspend fun export(request: NotesRequest.Export, target: String): Boolean {
        val shelf = request.shelf
        val book = shelf.book
        return when (request.kind) {
            NotesExport.ANNOTATION_FILE -> writeText(target, annotationSet(shelf))
            NotesExport.WEB_PAGE -> writeText(target, notesAsHtml(book.title, shelf.highlights))
            NotesExport.MARKDOWN -> writeText(target, notesAsMarkdown(book.title, shelf.highlights))
            NotesExport.EPUB_WITH_NOTES -> writeBook(target, shelf)
        }
    }

    /**
     * Highlights and bookmarks from the file that belong to this book are added; the count says how
     * many did. A bookmark at a place that already has one is not added again.
     */
    private suspend fun import(shelf: NotesShelf, source: String): Int? {
        val file = places.outside.textOf(source)
        val received = file?.let(::decodeAnnotationSet) ?: return null
        val placed = received.mapNotNull(shelf.sharing::received)
        placed.forEach { places.kept.add(shelf.book.id, it) }
        return placed.size + importBookmarks(shelf, decodeBookmarks(file).orEmpty()) + importStrokes(shelf, file)
    }

    /**
     * The strokes drawn by hand that the file carries, those in a file this book has: they are
     * kept as they were drawn. One this book has already, by its name, is not counted again.
     */
    private suspend fun importStrokes(shelf: NotesShelf, file: String): Int {
        val known = shelf.strokes.map { it.id }.toSet()
        val fresh = decodeStrokes(file).filter { it.id !in known && shelf.sharing.has(it.file) }
        if (fresh.isNotEmpty()) places.drawn.change(shelf.book.id, gone = emptySet(), fresh)
        return fresh.size
    }

    private suspend fun importBookmarks(shelf: NotesShelf, received: List<SharedBookmark>): Int {
        var known = places.marks.of(shelf.book.id).first()
        var added = 0
        received.forEach { shared ->
            val place = shelf.sharing.placeOf(shared)
            if (place != null && bookmarksNear(known, place).isEmpty()) {
                val bookmark = Bookmark(shelf.book.id, BookmarkPlace.Epub(place), shared.createdAt)
                places.marks.add(bookmark)
                known = known + bookmark
                added++
            }
        }
        return added
    }

    private suspend fun annotationSet(shelf: NotesShelf): String {
        val about = shelf.sharing.about()
        val described = SharedBook(about.title.ifBlank { shelf.book.title }, about.identifier)
        val highlights = shelf.highlights.mapNotNull(shelf.sharing::shared)
        val bookmarks = shelf.bookmarks.mapNotNull { shelf.sharing.shared(it) }
        val strokes = shelf.strokes.filter { shelf.sharing.has(it.file) }
        return encodeAnnotationSet(described, highlights, stamp(), bookmarks, strokes)
    }

    private suspend fun writeText(target: String, text: String): Boolean =
        places.outside.write(target) { it.write(text.toByteArray()) }

    private suspend fun writeBook(target: String, shelf: NotesShelf): Boolean {
        val source = File(places.books.locate(shelf.book.id, shelf.book.format).path)
        val annotations = annotationSet(shelf)
        return source.exists() && places.outside.write(target) { writeEpubWith(source, annotations, it) }
    }
}

/** Whether the book has the file named [file]: a bookmark from elsewhere has a place in such a file only. */
private fun EpubSharing.has(file: String?): Boolean =
    file != null && placeOf(SharedBookmark(id = "", file, progression = null, chapter = null, createdAt = 0)) != null

/**
 * Writes a copy of the EPUB at [source] with [annotations] inside it, where the EPUB annotations
 * format says they go. Entries stored without compression (the first one must be) stay that way.
 */
internal fun writeEpubWith(source: File, annotations: String, out: OutputStream) {
    ZipFile(source).use { book ->
        ZipOutputStream(out).use { copy ->
            book.entries().asSequence().filter { it.name != EMBEDDED_ANNOTATIONS }.forEach { copy.add(it, book) }
            copy.putNextEntry(ZipEntry(EMBEDDED_ANNOTATIONS))
            copy.write(annotations.toByteArray())
            copy.closeEntry()
        }
    }
}

private fun ZipOutputStream.add(entry: ZipEntry, from: ZipFile) {
    putNextEntry(sameAs(entry))
    from.getInputStream(entry).use { it.copyTo(this) }
    closeEntry()
}

private fun sameAs(entry: ZipEntry) = ZipEntry(entry.name).apply {
    if (entry.method == ZipEntry.STORED) {
        method = ZipEntry.STORED
        size = entry.size
        compressedSize = entry.size
        crc = entry.crc
    }
}

internal const val EMBEDDED_ANNOTATIONS = "META-INF/annotations.annotation"
