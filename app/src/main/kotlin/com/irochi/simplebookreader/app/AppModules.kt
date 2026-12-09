package com.irochi.simplebookreader.app

import android.content.Context
import com.irochi.simplebookreader.app.annotate.DrawnLine
import com.irochi.simplebookreader.data.CoverFiles
import com.irochi.simplebookreader.data.CoverImageSource
import com.irochi.simplebookreader.app.reader.OpenKeys
import com.irochi.simplebookreader.data.LibraryStorage
import com.irochi.simplebookreader.domain.library.BookCovers
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.ProbeByFormat
import com.irochi.simplebookreader.engine.epub.EpubBooks
import com.irochi.simplebookreader.engine.ink.LowLatencyInk
import com.irochi.simplebookreader.engine.ink.PalmGuard
import com.irochi.simplebookreader.engine.ink.WetBrush
import com.irochi.simplebookreader.engine.pdf.PdfiumBookProbe
import com.irochi.simplebookreader.engine.pdf.PdfiumUnlocker
import com.irochi.simplebookreader.engine.pdf.pdfCoverImage
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Where the library is kept. Tests replace this with storage that is forgotten afterwards. */
@Module
@InstallIn(SingletonComponent::class)
object StorageModule {
    @Provides
    @Singleton
    fun storage(@ApplicationContext context: Context): LibraryStorage = LibraryStorage.onDevice(context)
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
    fun covers(@ApplicationContext context: Context, epubs: EpubBooks): BookCovers = CoverFiles(
        folder = context.filesDir.resolve("covers"),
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
        val unlocker = PdfiumUnlocker()
        return Engines(
            openPages = { book ->
                val file = storage.files.locate(book.id, book.format)
                PdfPages(file.path, book.id, keys) { password ->
                    // Unlocked for good, the book may show its first page in the library like any other.
                    unlocker.unlock(file, password).also { if (it) covers.create(book.id, file, book.format) }
                }
            },
            openEpub = { book, from ->
                epubs.read(storage.files.locate(book.id, book.format).path, from)?.let(::ReadiumSession)
            },
            wetInk = { line, modifier, onStroke ->
                val brush = WetBrush(line.argb, line.widthPx, line.seeThrough, line.pressure, line.penOnly)
                LowLatencyInk(brush, modifier, hands) { onStroke(DrawnLine(it.spots, it.pressures)) }
            },
        )
    }
}
