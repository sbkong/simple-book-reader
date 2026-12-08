package com.irochi.simplebookreader.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import androidx.fragment.app.FragmentManager
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.BookExporter
import com.irochi.simplebookreader.app.annotate.DrawnLine
import com.irochi.simplebookreader.app.annotate.WetInk
import com.irochi.simplebookreader.app.epub.EpubNotes
import com.irochi.simplebookreader.app.epub.EpubSession
import com.irochi.simplebookreader.app.epub.EpubSharing
import com.irochi.simplebookreader.app.epub.NotesPlaces
import com.irochi.simplebookreader.app.reader.OpenKeys
import com.irochi.simplebookreader.app.reader.PageSource
import com.irochi.simplebookreader.data.CoverFiles
import com.irochi.simplebookreader.data.CoverImageSource
import com.irochi.simplebookreader.data.LibraryStorage
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.SharedBookmark
import com.irochi.simplebookreader.domain.annotation.SharedHighlight
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookCovers
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.BookUnlocker
import com.irochi.simplebookreader.domain.library.NoUnlocker
import com.irochi.simplebookreader.domain.library.ProbeByFormat
import com.irochi.simplebookreader.domain.library.DeleteBook
import com.irochi.simplebookreader.domain.library.ImportBook
import com.irochi.simplebookreader.domain.library.ImportStorage
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.TextRange
import com.irochi.simplebookreader.domain.reading.TocEntry
import com.irochi.simplebookreader.engine.epub.EpubBooks
import com.irochi.simplebookreader.engine.epub.EpubReading
import com.irochi.simplebookreader.engine.ink.LowLatencyInk
import com.irochi.simplebookreader.engine.ink.PalmGuard
import com.irochi.simplebookreader.engine.ink.WetBrush
import com.irochi.simplebookreader.engine.pdf.PdfBook
import com.irochi.simplebookreader.engine.pdf.PdfiumBookProbe
import com.irochi.simplebookreader.engine.pdf.PdfiumUnlocker
import com.irochi.simplebookreader.engine.pdf.pdfCoverImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** What a picked file is checked with before it becomes a book, and what takes a password off it. */
class BookChecks(
    val probe: ProbeByFormat,
    val unlocker: BookUnlocker = NoUnlocker,
    /** The passwords of protected books while they are open. */
    val keys: OpenKeys = OpenKeys(),
)

/** The app's long-lived objects, built once and handed to the screens. Tests pass fakes for the engine parts. */
class AppContainer(
    val storage: LibraryStorage,
    val covers: BookCovers,
    checks: BookChecks,
    val openPages: (Book) -> PageSource,
    val openEpub: suspend (Book, EpubLocation?) -> EpubSession?,
    /** Draws pen lines with little delay. Null where the ink engine is not there, as in PC tests. */
    val wetInk: WetInk? = null,
) {
    /** The passwords of the protected books that are open; a closed book's is to be forgotten. */
    val keys: OpenKeys = checks.keys

    /** Saves started as a screen closes must be able to finish, so desks do their work in this scope. */
    private val longLived = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Copies books out of the library for the reader. */
    val exporter = BookExporter(storage.files, longLived)

    /** Takes EPUB highlights and notes out of the app and brings others in. */
    val epubNotes = EpubNotes(
        NotesPlaces(storage.outside, storage.files, storage.epubHighlights, storage.bookmarks),
        longLived,
    )

    /** The place where one book is annotated; [file] is that book's open file. */
    fun deskFor(book: Book, file: AnnotationFile) =
        AnnotationDesk(book.id, storage.annotationJournal, file, longLived, storage.pens)

    private val shelves = ImportStorage(storage.library, storage.files, covers, storage.fingerprints)

    val deleteBook = DeleteBook(shelves)

    val importBook = ImportBook(
        storage = shelves,
        probe = checks.probe,
        newId = { BookId(UUID.randomUUID().toString()) },
        now = System::currentTimeMillis,
        supported = checks.probe.formats,
        unlocker = checks.unlocker,
    )

    companion object {
        /** The real thing: PDFium and Readium read the books kept in [storage]. */
        fun withEngines(context: Context, storage: LibraryStorage): AppContainer {
            val epubs = EpubBooks(context)
            // One for the whole app, so a pen just used on one page is known on the next.
            val hands = PalmGuard()
            val keys = OpenKeys()
            return AppContainer(
                storage = storage,
                covers = CoverFiles(
                    folder = context.filesDir.resolve("covers"),
                    sources = mapOf(
                        BookFormat.PDF to CoverImageSource { file, box -> pdfCoverImage(file.path, box) },
                        BookFormat.EPUB to CoverImageSource(epubs::coverImage),
                    ),
                ),
                checks = BookChecks(
                    ProbeByFormat(mapOf(BookFormat.PDF to PdfiumBookProbe(), BookFormat.EPUB to epubs)),
                    PdfiumUnlocker(),
                    keys,
                ),
                openPages = { book -> PdfPages(storage.files.locate(book.id, book.format).path, book.id, keys) },
                openEpub = { book, from ->
                    epubs.read(storage.files.locate(book.id, book.format).path, from)?.let(::ReadiumSession)
                },
                wetInk = { line, modifier, onStroke ->
                    val brush = WetBrush(line.argb, line.widthPx, line.seeThrough, line.pressure)
                    LowLatencyInk(brush, modifier, hands) { onStroke(DrawnLine(it.spots, it.pressures)) }
                },
            )
        }
    }
}

private class PdfPages(path: String, private val id: BookId, private val keys: OpenKeys) : PageSource {
    private val book = PdfBook(path, password = keys.of(id))

    override suspend fun needsPassword(): Boolean = book.needsPassword()

    /**
     * The password that opened the book is kept while the book stays open, so
     * turning the screen does not ask again.
     */
    override suspend fun unlock(password: String): Boolean =
        book.unlock(password).also { opened -> if (opened) keys.keep(id, password) }
    override val annotations: AnnotationFile = book.annotations

    override suspend fun signed(): Boolean = book.annotations.signed()

    override suspend fun render(
        page: PageIndex,
        box: PixelSize,
        cropMargins: Boolean,
        highlight: TextRange?,
    ): Bitmap? = book.pages.render(page, box, cropMargins, highlight)

    override suspend fun partShown(page: PageIndex, cropMargins: Boolean) = book.pages.partShown(page, cropMargins)

    override suspend fun textBoxesBetween(page: PageIndex, from: PagePoint, to: PagePoint) =
        book.pages.textBoxesBetween(page, from, to)

    override fun search(query: String): Flow<SearchHit<PageIndex>> = book.pages.search(query)

    override suspend fun outline(): List<TocEntry<PageIndex>> = book.pages.outline()

    override fun close() = book.close()
}

/** Shows a Readium EPUB in whatever screen the container view belongs to. */
private class ReadiumSession(private val reading: EpubReading) : EpubSession {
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

    override fun search(query: String): Flow<SearchHit<EpubLocation>> = reading.content.search(query)

    override fun showFound(place: EpubLocation) = reading.showFound(place)

    override fun goTo(target: String) = reading.goTo(target)

    override fun returnTo(place: EpubLocation) = reading.goTo(place)

    override val marked: Flow<MarkedText> = reading.marks.marked
    override val tapped: Flow<String> = reading.marks.tapped

    override fun show(highlights: List<EpubHighlight>) = reading.marks.show(highlights)

    override val sharing = object : EpubSharing {
        override fun about() = reading.content.exchange.about()

        override fun shared(highlight: EpubHighlight) = reading.content.exchange.shared(highlight)

        override fun received(shared: SharedHighlight) = reading.content.exchange.received(shared)

        override fun shared(bookmark: Bookmark) = reading.content.exchange.shared(bookmark)

        override fun placeOf(shared: SharedBookmark) = reading.content.exchange.placeOf(shared)
    }

    override fun close() = reading.close()
}

class ReaderApplication : Application() {
    private val onDevice by lazy { AppContainer.withEngines(this, LibraryStorage.onDevice(this)) }
    private var replacement: AppContainer? = null

    val container: AppContainer get() = replacement ?: onDevice

    /** Tests swap in a container backed by throwaway storage before any screen starts. */
    fun replaceContainer(container: AppContainer) {
        replacement = container
    }
}
