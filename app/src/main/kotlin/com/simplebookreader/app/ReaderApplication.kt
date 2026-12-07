package com.simplebookreader.app

import android.app.Application
import com.simplebookreader.data.LibraryStorage
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.ImportBook
import com.simplebookreader.engine.pdf.PdfiumBookProbe
import java.util.UUID

/** The app's long-lived objects, built once and handed to the screens. */
class AppContainer(val storage: LibraryStorage) {
    val importBook = ImportBook(
        library = storage.library,
        files = storage.files,
        probe = PdfiumBookProbe(),
        newId = { BookId(UUID.randomUUID().toString()) },
        now = System::currentTimeMillis,
        // EPUB joins this set when its engine arrives.
        supported = setOf(BookFormat.PDF),
    )
}

class ReaderApplication : Application() {
    private val onDevice by lazy { AppContainer(LibraryStorage.onDevice(this)) }
    private var replacement: AppContainer? = null

    val container: AppContainer get() = replacement ?: onDevice

    /** Tests swap in a container backed by throwaway storage before any screen starts. */
    fun replaceContainer(container: AppContainer) {
        replacement = container
    }
}
