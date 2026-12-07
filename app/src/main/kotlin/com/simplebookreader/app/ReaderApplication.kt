package com.simplebookreader.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import com.simplebookreader.app.reader.PageSource
import com.simplebookreader.data.CoverFiles
import com.simplebookreader.data.CoverImageSource
import com.simplebookreader.data.LibraryStorage
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookCovers
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.ProbeByFormat
import com.simplebookreader.domain.library.ImportBook
import com.simplebookreader.domain.library.ImportStorage
import com.simplebookreader.domain.reading.PixelSize
import com.simplebookreader.engine.pdf.PdfPageRenderer
import com.simplebookreader.engine.pdf.PdfiumBookProbe
import com.simplebookreader.engine.pdf.pdfCoverImage
import java.util.UUID

/** The app's long-lived objects, built once and handed to the screens. Tests pass fakes for the engine parts. */
class AppContainer(
    val storage: LibraryStorage,
    val covers: BookCovers,
    probe: ProbeByFormat,
    val openPages: (Book) -> PageSource,
) {
    val importBook = ImportBook(
        storage = ImportStorage(storage.library, storage.files, covers),
        probe = probe,
        newId = { BookId(UUID.randomUUID().toString()) },
        now = System::currentTimeMillis,
        supported = probe.formats,
    )

    companion object {
        /** The real thing: PDFium reads and draws the books kept in [storage]. */
        fun withPdfEngine(context: Context, storage: LibraryStorage) = AppContainer(
            storage = storage,
            covers = CoverFiles(
                folder = context.filesDir.resolve("covers"),
                sources = mapOf(BookFormat.PDF to CoverImageSource { file, box -> pdfCoverImage(file.path, box) }),
            ),
            probe = ProbeByFormat(mapOf(BookFormat.PDF to PdfiumBookProbe())),
            openPages = { book -> PdfPages(storage.files.locate(book.id, book.format).path) },
        )
    }
}

private class PdfPages(path: String) : PageSource {
    private val renderer = PdfPageRenderer(path)

    override suspend fun render(page: PageIndex, box: PixelSize, cropMargins: Boolean): Bitmap? =
        renderer.render(page, box, cropMargins)

    override fun close() = renderer.close()
}

class ReaderApplication : Application() {
    private val onDevice by lazy { AppContainer.withPdfEngine(this, LibraryStorage.onDevice(this)) }
    private var replacement: AppContainer? = null

    val container: AppContainer get() = replacement ?: onDevice

    /** Tests swap in a container backed by throwaway storage before any screen starts. */
    fun replaceContainer(container: AppContainer) {
        replacement = container
    }
}
