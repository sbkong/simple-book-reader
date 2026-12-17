package com.irochi.simplebookreader.app

import android.content.Context
import com.irochi.simplebookreader.app.annotate.DrawnLine
import com.irochi.simplebookreader.app.annotate.growingLine
import com.irochi.simplebookreader.app.epub.EpubStorage
import com.irochi.simplebookreader.app.library.LibraryActions
import com.irochi.simplebookreader.app.reader.OpenKeys
import com.irochi.simplebookreader.data.CoverFiles
import com.irochi.simplebookreader.data.CoverImageSource
import com.irochi.simplebookreader.data.LibraryStorage
import com.irochi.simplebookreader.domain.annotation.EpubHighlights
import com.irochi.simplebookreader.domain.annotation.EpubInks
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.library.BookCovers
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.DeleteBook
import com.irochi.simplebookreader.domain.library.ImportBook
import com.irochi.simplebookreader.domain.library.ImportStorage
import com.irochi.simplebookreader.domain.library.Library
import com.irochi.simplebookreader.domain.library.ProbeByFormat
import com.irochi.simplebookreader.domain.library.RestoreCovers
import com.irochi.simplebookreader.domain.library.TabMemory
import com.irochi.simplebookreader.domain.library.UnlockForGood
import com.irochi.simplebookreader.domain.reading.LayoutDefault
import com.irochi.simplebookreader.domain.reading.BarSettings
import com.irochi.simplebookreader.domain.reading.Bookmarks
import com.irochi.simplebookreader.domain.reading.ReadingLayouts
import com.irochi.simplebookreader.domain.reading.ReadingPositions
import com.irochi.simplebookreader.domain.reading.ThemeSettings
import com.irochi.simplebookreader.domain.reading.TurnEffectSettings
import com.irochi.simplebookreader.engine.epub.EpubBooks
import com.irochi.simplebookreader.engine.ink.DrawnStroke
import com.irochi.simplebookreader.engine.ink.LowLatencyInk
import com.irochi.simplebookreader.engine.ink.PalmGuard
import com.irochi.simplebookreader.engine.ink.WetBrush
import com.irochi.simplebookreader.engine.ink.WetSwell
import com.irochi.simplebookreader.engine.pdf.PdfiumBookProbe
import com.irochi.simplebookreader.engine.pdf.PdfiumUnlocker
import com.irochi.simplebookreader.engine.pdf.pdfCoverImage
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import javax.inject.Singleton

/** Where the library is kept. Tests replace this with storage that is forgotten afterwards. */
@Module
@InstallIn(SingletonComponent::class)
object StorageModule {
    @Provides
    @Singleton
    fun storage(@ApplicationContext context: Context): LibraryStorage = LibraryStorage.onDevice(context)
}

/** What drawing by hand on an EPUB is kept in and done with; it too comes from the one [LibraryStorage]. */
@Module
@InstallIn(SingletonComponent::class)
object DrawingModule {
    @Provides
    fun epubInks(storage: LibraryStorage): EpubInks = storage.epubInks

    @Provides
    fun pens(storage: LibraryStorage): PenSettings = storage.pens
}

/**
 * The parts of the library's storage, one by one, so that each view model is given just the ones
 * it uses. They all come from the one [LibraryStorage], which tests replace.
 */
@Module
@InstallIn(SingletonComponent::class)
object KeptModule {
    @Provides
    fun library(storage: LibraryStorage): Library = storage.library

    @Provides
    fun tabs(storage: LibraryStorage): TabMemory = storage.tabs

    @Provides
    fun layoutDefault(storage: LibraryStorage): LayoutDefault = storage.layoutDefault

    @Provides
    fun theme(storage: LibraryStorage): ThemeSettings = storage.theme

    @Provides
    fun turnEffect(storage: LibraryStorage): TurnEffectSettings = storage.turnEffect

    @Provides
    fun bars(storage: LibraryStorage): BarSettings = storage.bars

    @Provides
    fun readingPositions(storage: LibraryStorage): ReadingPositions = storage.readingPositions

    @Provides
    fun readingLayouts(storage: LibraryStorage): ReadingLayouts = storage.readingLayouts

    @Provides
    fun bookmarks(storage: LibraryStorage): Bookmarks = storage.bookmarks

    @Provides
    fun epubHighlights(storage: LibraryStorage): EpubHighlights = storage.epubHighlights
}

/** What is done to the library, built from its storage and the checks a picked file goes through. */
@Module
@InstallIn(SingletonComponent::class)
object LibraryModule {
    @Provides
    fun shelves(storage: LibraryStorage, covers: BookCovers): ImportStorage =
        ImportStorage(storage.library, storage.files, covers, storage.fingerprints)

    @Provides
    @Singleton
    fun importBook(shelves: ImportStorage, checks: BookChecks): ImportBook = ImportBook(
        storage = shelves,
        probe = checks.probe,
        newId = { BookId(UUID.randomUUID().toString()) },
        now = System::currentTimeMillis,
        supported = checks.probe.formats,
        unlocker = checks.unlocker,
    )

    /** What the library screen does to the library. */
    @Provides
    fun libraryActions(importBook: ImportBook, shelves: ImportStorage, kept: LibraryStorage, checks: BookChecks) =
        LibraryActions(
            importBook,
            DeleteBook(shelves),
            kept.folders,
            kept.history,
            RestoreCovers(shelves, checks.probe)::invoke,
            kept.shelf,
        )

    /** Where an EPUB's place and the text setting are kept. */
    @Provides
    fun epubStorage(kept: LibraryStorage): EpubStorage =
        EpubStorage(kept.library, kept.epubLocations, kept.typography, kept.bookmarks)
}

/** The real engines: PDFium and Readium read the books, androidx.ink draws the pen. */
@Module
@InstallIn(SingletonComponent::class)
object EnginesModule {
    @Provides
    @Singleton
    fun epubs(@ApplicationContext context: Context): EpubBooks = EpubBooks(context)

    /** One for the whole app: the engines keep passwords here and the screens forget them here. */
    @Provides
    @Singleton
    fun keys(): OpenKeys = OpenKeys()

    @Provides
    @Singleton
    fun covers(storage: LibraryStorage, epubs: EpubBooks): BookCovers = CoverFiles(
        folder = storage.coversFolder,
        sources = mapOf(
            BookFormat.PDF to CoverImageSource { file, box -> pdfCoverImage(file.path, box) },
            BookFormat.EPUB to CoverImageSource(epubs::coverImage),
        ),
    )

    @Provides
    @Singleton
    fun checks(epubs: EpubBooks, keys: OpenKeys): BookChecks = BookChecks(
        ProbeByFormat(mapOf(BookFormat.PDF to PdfiumBookProbe(), BookFormat.EPUB to epubs)),
        PdfiumUnlocker(),
        keys,
    )

    @Provides
    @Singleton
    fun engines(storage: LibraryStorage, epubs: EpubBooks, keys: OpenKeys, covers: BookCovers): Engines {
        // One for the whole app, so a pen just used on one page is known on the next.
        val hands = PalmGuard()
        val unlockForGood = UnlockForGood(PdfiumUnlocker(), storage.files, covers, storage.noteUnsealer)
        return Engines(
            openPages = { book ->
                val path = storage.files.locate(book.id, book.format).path
                PdfPages(path, book.id, keys, unlockForGood.of(book), storage.annotationJournal)
            },
            openEpub = { book, from ->
                epubs.read(storage.files.locate(book.id, book.format).path, from)?.let(::ReadiumSession)
            },
            wetInk = { line, modifier, onStroke ->
                val swell = WetSwell(line.swell.lightest, line.swell.hardest)
                val brush = WetBrush(line.argb, line.widthPx, line.seeThrough, line.pressure, line.penOnly, swell)
                LowLatencyInk(brush, modifier, hands, growingTo(onStroke)) {
                    onStroke(DrawnLine(it.spots, it.pressures))
                }
            },
            restingHand = hands::takesForAHand,
            writeCopy = PdfCopies(storage.files, keys)::write,
            writePages = PdfPageWriter(storage.files, keys),
        )
    }
}

/** Tells [onStroke] of a line the surface is still drawing, as a line that has not lifted. */
private fun growingTo(onStroke: (DrawnLine) -> Unit): (DrawnStroke?) -> Unit = { onStroke(growingOf(it)) }

/**
 * What the surface tells of a line it is still drawing, as a line that has not lifted; with
 * nothing, of one that came to nothing.
 */
internal fun growingOf(stroke: DrawnStroke?): DrawnLine = growingLine(stroke?.spots, stroke?.pressures)
