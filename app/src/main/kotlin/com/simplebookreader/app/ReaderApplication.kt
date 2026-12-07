package com.simplebookreader.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import androidx.fragment.app.FragmentManager
import com.simplebookreader.app.annotate.AnnotationDesk
import com.simplebookreader.app.annotate.BookExporter
import com.simplebookreader.app.epub.EpubNotes
import com.simplebookreader.app.epub.EpubSession
import com.simplebookreader.app.epub.EpubSharing
import com.simplebookreader.app.epub.NotesPlaces
import com.simplebookreader.app.reader.PageSource
import com.simplebookreader.data.CoverFiles
import com.simplebookreader.data.CoverImageSource
import com.simplebookreader.data.LibraryStorage
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.annotation.AnnotationFile
import com.simplebookreader.domain.annotation.EpubHighlight
import com.simplebookreader.domain.annotation.MarkedText
import com.simplebookreader.domain.annotation.PagePoint
import com.simplebookreader.domain.annotation.SharedHighlight
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookCovers
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.ProbeByFormat
import com.simplebookreader.domain.library.ImportBook
import com.simplebookreader.domain.library.ImportStorage
import com.simplebookreader.domain.reading.EpubLocation
import com.simplebookreader.domain.reading.EpubTypography
import com.simplebookreader.domain.reading.Paper
import com.simplebookreader.domain.reading.PixelSize
import com.simplebookreader.domain.reading.SearchHit
import com.simplebookreader.domain.reading.TextRange
import com.simplebookreader.domain.reading.TocEntry
import com.simplebookreader.engine.epub.EpubBooks
import com.simplebookreader.engine.epub.EpubReading
import com.simplebookreader.engine.pdf.PdfBook
import com.simplebookreader.engine.pdf.PdfiumBookProbe
import com.simplebookreader.engine.pdf.pdfCoverImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** The app's long-lived objects, built once and handed to the screens. Tests pass fakes for the engine parts. */
class AppContainer(
    val storage: LibraryStorage,
    val covers: BookCovers,
    probe: ProbeByFormat,
    val openPages: (Book) -> PageSource,
    val openEpub: suspend (Book, EpubLocation?) -> EpubSession?,
) {
    /** Saves started as a screen closes must be able to finish, so desks do their work in this scope. */
    private val longLived = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Copies books out of the library for the reader. */
    val exporter = BookExporter(storage.files, longLived)

    /** Takes EPUB highlights and notes out of the app and brings others in. */
    val epubNotes = EpubNotes(NotesPlaces(storage.outside, storage.files, storage.epubHighlights), longLived)

    /** The place where one book is annotated; [file] is that book's open file. */
    fun deskFor(book: Book, file: AnnotationFile) =
        AnnotationDesk(book.id, storage.annotationJournal, file, longLived)

    val importBook = ImportBook(
        storage = ImportStorage(storage.library, storage.files, covers),
        probe = probe,
        newId = { BookId(UUID.randomUUID().toString()) },
        now = System::currentTimeMillis,
        supported = probe.formats,
    )

    companion object {
        /** The real thing: PDFium and Readium read the books kept in [storage]. */
        fun withEngines(context: Context, storage: LibraryStorage): AppContainer {
            val epubs = EpubBooks(context)
            return AppContainer(
                storage = storage,
                covers = CoverFiles(
                    folder = context.filesDir.resolve("covers"),
                    sources = mapOf(
                        BookFormat.PDF to CoverImageSource { file, box -> pdfCoverImage(file.path, box) },
                        BookFormat.EPUB to CoverImageSource(epubs::coverImage),
                    ),
                ),
                probe = ProbeByFormat(mapOf(BookFormat.PDF to PdfiumBookProbe(), BookFormat.EPUB to epubs)),
                openPages = { book -> PdfPages(storage.files.locate(book.id, book.format).path) },
                openEpub = { book, from ->
                    epubs.read(storage.files.locate(book.id, book.format).path, from)?.let(::ReadiumSession)
                },
            )
        }
    }
}

private class PdfPages(path: String) : PageSource {
    private val book = PdfBook(path)
    override val annotations: AnnotationFile = book.annotations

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
        override fun about() = reading.content.about()

        override fun shared(highlight: EpubHighlight) = reading.content.shared(highlight)

        override fun received(shared: SharedHighlight) = reading.content.received(shared)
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
