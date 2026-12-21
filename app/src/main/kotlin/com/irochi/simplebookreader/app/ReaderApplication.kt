package com.irochi.simplebookreader.app

import android.app.Application
import android.graphics.Bitmap
import android.view.View
import androidx.fragment.app.FragmentManager
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.BookExporter
import com.irochi.simplebookreader.app.annotate.ExportParts
import com.irochi.simplebookreader.app.annotate.NothingInTheFile
import com.irochi.simplebookreader.app.annotate.WetInk
import com.irochi.simplebookreader.app.common.ErasedHidden
import com.irochi.simplebookreader.app.epub.EpubDrawing
import com.irochi.simplebookreader.app.epub.EpubFinding
import com.irochi.simplebookreader.app.epub.EpubNotes
import com.irochi.simplebookreader.app.epub.EpubSession
import com.irochi.simplebookreader.app.epub.EpubSharing
import com.irochi.simplebookreader.app.epub.InkPages
import com.irochi.simplebookreader.app.epub.NotesPlaces
import com.irochi.simplebookreader.app.reader.Doors
import com.irochi.simplebookreader.app.reader.OpenKeys
import com.irochi.simplebookreader.app.reader.PageChanges
import com.irochi.simplebookreader.app.reader.PageSource
import com.irochi.simplebookreader.app.reader.unlock
import com.irochi.simplebookreader.data.LibraryStorage
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.annotation.NoteChanges
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageEdit
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.SharedBookmark
import com.irochi.simplebookreader.domain.annotation.SharedHighlight
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookCovers
import com.irochi.simplebookreader.domain.library.BookFiles
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.BookUnlocker
import com.irochi.simplebookreader.domain.library.EditPages
import com.irochi.simplebookreader.domain.library.ImportBook
import com.irochi.simplebookreader.domain.library.NoUnlocker
import com.irochi.simplebookreader.domain.library.PageKeepers
import com.irochi.simplebookreader.domain.library.PageWriter
import com.irochi.simplebookreader.domain.library.PagesWritten
import com.irochi.simplebookreader.domain.library.ProbeByFormat
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.OpenPages
import com.irochi.simplebookreader.domain.reading.PageAsk
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TextRange
import com.irochi.simplebookreader.domain.reading.TocEntry
import com.irochi.simplebookreader.engine.epub.EpubReading
import com.irochi.simplebookreader.engine.pdf.PdfBook
import com.irochi.simplebookreader.engine.pdf.putBackBeforePageEdit
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow

/** What a picked file is checked with before it becomes a book, and what takes a password off it. */
class BookChecks(
    val probe: ProbeByFormat,
    val unlocker: BookUnlocker = NoUnlocker,
    /** The passwords of protected books while they are open. */
    val keys: OpenKeys = OpenKeys(),
)

/** What reads the books: tests pass fakes, since the PDF engine only runs on a device. */
class Engines(
    val openPages: (Book) -> PageSource,
    val openEpub: suspend (Book, EpubLocation?) -> EpubSession?,
    /** Draws pen lines with little delay. Null where the ink engine is not there, as in PC tests. */
    val wetInk: WetInk? = null,
    /** Whether a touch that lands is the hand resting beside a pen in use. Never, where there is no ink engine. */
    val restingHand: (pen: Boolean) -> Boolean = { false },
    /** Writes a changed copy of a PDF book to a path; see [ExportParts.writeCopy]. */
    val writeCopy: suspend (Book, String, NoteChanges) -> Boolean = { _, _, _ -> false },
    /** Changes the pages in a PDF book's own file. */
    val writePages: PageWriter = PageWriter { _, _ -> null },
)

/** A journal for a book nothing was ever erased from. */
private object NoErasing : AnnotationJournal {
    override suspend fun waiting(book: BookId): List<PageAnnotation> = emptyList()

    override suspend fun replace(book: BookId, waiting: List<PageAnnotation>) = Unit
}

/** Writes copies of the library's PDF books with changes made in them, each with the password it is open with. */
internal class PdfCopies(private val files: BookFiles, private val keys: OpenKeys) {
    suspend fun write(book: Book, target: String, changes: NoteChanges): Boolean =
        writePdfCopy(files.locate(book.id, book.format).path, keys.of(book.id), target, changes)
}

/**
 * Changes the pages in the library's copy of a PDF book. The file is opened for it apart from the
 * one being read, with the password the book is open with.
 */
internal class PdfPageWriter(private val files: BookFiles, private val keys: OpenKeys) : PageWriter {
    override suspend fun write(book: Book, edit: PageEdit): PagesWritten? {
        val path = files.locate(book.id, book.format).path
        return PdfBook(path, Dispatchers.IO, keys.of(book.id)).use { it.pageEdits.rewrite(edit) }
    }

    override suspend fun putBack(book: Book): Boolean =
        putBackBeforePageEdit(files.locate(book.id, book.format).path, Dispatchers.IO)
}

/**
 * What the screens are handed that is not a view model's business: the engines that draw books,
 * and the long-lived helpers that write files. Hilt builds it once. The view models do not take
 * it; each is given the parts it uses.
 */
@Singleton
class AppContainer @Inject constructor(
    val storage: LibraryStorage,
    val covers: BookCovers,
    val importBook: ImportBook,
    checks: BookChecks,
    engines: Engines,
) {
    val openPages: (Book) -> PageSource = engines.openPages
    val openEpub: suspend (Book, EpubLocation?) -> EpubSession? = engines.openEpub
    val wetInk: WetInk? = engines.wetInk
    val restingHand: (pen: Boolean) -> Boolean = engines.restingHand

    /** The passwords of the protected books that are open; a closed book's is to be forgotten. */
    val keys: OpenKeys = checks.keys

    /** What is being written down as a screen closes must still get there, so desks do their work in this scope. */
    private val longLived = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Copies books out of the library for the reader, with their annotations written into the copy. */
    val exporter = BookExporter(
        ExportParts(storage.files, storage.outside, ::journalOf, engines.writeCopy, storage.exportsFolder),
        longLived,
    )

    /** Takes EPUB highlights and notes out of the app and brings others in. */
    val epubNotes = EpubNotes(
        NotesPlaces(storage.outside, storage.files, storage.epubHighlights, storage.bookmarks, storage.tiedStrokes),
        longLived,
    )

    private val pageEditing = EditPages(
        engines.writePages,
        PageKeepers(storage.library, storage.files, covers, storage.bookmarks, storage.readingPositions),
    )

    /**
     * Puts a blank page into a book, takes a page out or turns one, and has everything kept by page
     * number follow; and takes the last such change back.
     */
    val pageChanges = PageChanges(
        make = { book, edit -> pageEditing(book, edit, journalOf(book.id)) },
        takeBack = { book -> pageEditing.takeBack(book.id, journalOf(book.id)) },
        canTakeBack = { book -> pageEditing.canTakeBack(book.id) },
    )

    /** Drawing on an EPUB with the tools of a book with pages: its lines are kept tied to its letters. */
    val epubDrawing = EpubDrawing(storage.tiedStrokes, storage.pens, ::epubDeskFor, wetInk, restingHand)

    private fun epubDeskFor(book: BookId, journal: AnnotationJournal, pens: PenSettings) =
        AnnotationDesk(book, journal, NothingInTheFile, longLived, pens, storage.lastTool)

    /** The place where one book is annotated; [file] is that book's open file. */
    fun deskFor(book: Book, file: AnnotationFile) =
        AnnotationDesk(book.id, journalOf(book.id), file, longLived, storage.pens, storage.lastTool)

    /** A protected book that is open keeps its annotations under the password it was opened with. */
    private fun journalOf(book: BookId) = storage.journalOf(book, keys.of(book))
}

internal class PdfPages(
    path: String,
    private val id: BookId,
    private val keys: OpenKeys,
    /** Takes the protection off the library's copy with its password; false when the password is wrong. */
    private val removeProtection: suspend (String) -> Boolean = { false },
    /** Where it is kept which of the file's own annotations the reader has erased. */
    journal: AnnotationJournal = NoErasing,
) : PageSource {
    private val book = PdfBook(path, password = keys.of(id))

    override suspend fun needsPassword(): Boolean = book.needsPassword()

    override suspend fun pageShapes(cropMargins: Boolean): List<Float> = book.pageShapes(cropMargins)

    private val doors = Doors(book::unlock, removeProtection) { keys.keep(id, it) }

    override suspend fun unlock(password: String, forGood: Boolean): Boolean = doors.unlock(password, forGood)

    override val annotations: AnnotationFile = book.annotations

    private val erasedHidden = ErasedHidden(book.annotations, journal, id)

    override suspend fun signed(): Boolean = book.annotations.signed()

    override suspend fun render(
        page: PageIndex,
        box: PixelSize,
        cropMargins: Boolean,
        highlight: TextRange?,
    ): Bitmap? {
        erasedHidden.done()
        return book.pages.render(page, box, cropMargins, highlight)
    }

    override suspend fun partShown(page: PageIndex, cropMargins: Boolean) = book.pages.partShown(page, cropMargins)

    override suspend fun textBoxesBetween(page: PageIndex, from: PagePoint, to: PagePoint, through: List<PagePoint>) =
        book.pages.textBoxesBetween(page, from, to, through)

    override fun search(query: String): Flow<SearchHit<PageIndex>> = book.pages.search(query)

    override suspend fun outline(): List<TocEntry<PageIndex>> = book.pages.outline()

    override fun close() = book.close()
}

/**
 * Writes a copy of the PDF at [original] to [target] with [changes] made in it. The original is
 * opened a second time for this, apart from the one being read, and is itself left as it is.
 */
internal suspend fun writePdfCopy(original: String, password: String?, target: String, changes: NoteChanges): Boolean =
    PdfBook(original, Dispatchers.IO, password).use { it.annotations.copyTo(target, changes.gone, changes.added) }

/** Shows a Readium EPUB in whatever screen the container view belongs to. */
internal class ReadiumSession(private val reading: EpubReading) : EpubSession {
    private var shownIn: FragmentManager? = null

    override val location: Flow<EpubLocation> = reading.location

    override fun show(container: View, typography: EpubTypography) {
        val fragments = FragmentManager.findFragmentManager(container)
        reading.show(fragments, container.id, typography)
        shownIn = fragments
    }

    override fun hide() {
        shownIn?.let(reading::hide)
        shownIn = null
    }

    override fun apply(typography: EpubTypography) = reading.apply(typography)

    override var paper: Paper by reading::paper

    override fun tableOfContents(): List<TocEntry<String>> = reading.content.tableOfContents()

    override val finding = object : EpubFinding {
        override fun search(query: String): Flow<SearchHit<EpubLocation>> = reading.content.search(query)

        override fun showFound(place: EpubLocation) = reading.found.show(place)

        override fun clearFound() = reading.found.clear()
    }

    override fun goToProgress(progress: Float) = reading.goToProgress(progress)

    override fun goTo(target: String) = reading.goTo(target)

    override fun returnTo(place: EpubLocation) = reading.goTo(place)

    override val marked: Flow<MarkedText> = reading.marks.marked
    override val tapped: Flow<String> = reading.marks.tapped
    override val middleTaps: Flow<Unit> = reading.middleTaps
    override val asks: Flow<PageAsk> = reading.asks

    override fun turn(toward: Side): Boolean = reading.turn(toward)

    override val shownAnew: () -> Unit = reading.screen::drawnAnew

    override val openPages: OpenPages get() = reading.openPages

    override fun show(highlights: List<EpubHighlight>) = reading.marks.show(highlights)

    override val ink = object : InkPages {
        override suspend fun letterAt(x: Float, y: Float): LetterOnScreen? = reading.ink.letterAt(x, y)

        override suspend fun lettersNow(places: List<EpubLocation>) = reading.ink.lettersNow(places)

        override suspend fun wordsBetween(from: Pair<Float, Float>, to: Pair<Float, Float>) =
            reading.ink.wordsBetween(from, to)
    }

    override val sharing = object : EpubSharing {
        override fun about() = reading.content.exchange.about()

        override fun shared(highlight: EpubHighlight) = reading.content.exchange.shared(highlight)

        override fun received(shared: SharedHighlight) = reading.content.exchange.received(shared)

        override suspend fun shared(bookmark: Bookmark) = reading.content.exchange.shared(bookmark)

        override fun placeOf(shared: SharedBookmark) = reading.content.exchange.placeOf(shared)
    }

    override fun close() = reading.close()
}

/** Hilt builds the app's objects from here; see [StorageModule] and [EnginesModule]. */
@HiltAndroidApp
class ReaderApplication : Application()
