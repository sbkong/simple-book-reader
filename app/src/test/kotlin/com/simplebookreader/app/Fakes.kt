package com.simplebookreader.app

import com.simplebookreader.domain.PageIndex
import android.graphics.Bitmap
import com.simplebookreader.app.reader.PageSource
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookCovers
import com.simplebookreader.domain.library.StoredCover
import com.simplebookreader.domain.reading.PixelSize
import com.simplebookreader.domain.reading.ReadingLayout
import com.simplebookreader.domain.reading.ReadingLayouts
import com.simplebookreader.domain.library.BookFiles
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.ImportCandidate
import com.simplebookreader.domain.library.Library
import com.simplebookreader.domain.library.StoredBookFile
import com.simplebookreader.domain.reading.ReadingPositions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class InMemoryLibrary : Library {
    private val all = MutableStateFlow(emptyList<Book>())
    override suspend fun add(book: Book) {
        all.value = (all.value.filterNot { it.id == book.id } + book).sortedByDescending { it.addedAt }
    }

    override suspend fun find(id: BookId): Book? = all.value.firstOrNull { it.id == id }

    override fun books(): Flow<List<Book>> = all
}

class InMemoryReadingPositions : ReadingPositions {
    val pages = mutableMapOf<BookId, PageIndex>()
    override suspend fun pageOf(book: BookId): PageIndex? = pages[book]

    override suspend fun save(book: BookId, page: PageIndex) {
        pages[book] = page
    }
}

class InMemoryBookFiles(private val readable: Boolean = true) : BookFiles {
    override suspend fun copyIn(candidate: ImportCandidate, id: BookId, format: BookFormat): StoredBookFile? =
        if (readable) locate(id, format) else null

    override suspend fun delete(id: BookId) = Unit

    override fun locate(id: BookId, format: BookFormat) = StoredBookFile("/books/${id.value}.${format.extension}")
}

class NoCovers : BookCovers {
    override suspend fun create(id: BookId, file: StoredBookFile, format: BookFormat) = false

    override suspend fun delete(id: BookId) = Unit

    override fun locate(id: BookId) = StoredCover("/covers/${id.value}.jpg")
}

/** Pages that draw instantly as blank bitmaps, or not at all when [drawable] is false. */
class FakePages(private val drawable: Boolean = true) : PageSource {
    var closed = false

    /** Whether the most recent page was asked for with its margins cropped. */
    var lastCropped: Boolean? = null
    override suspend fun render(page: PageIndex, box: PixelSize, cropMargins: Boolean): Bitmap? {
        lastCropped = cropMargins
        return if (drawable) Bitmap.createBitmap(box.width, box.height, Bitmap.Config.ARGB_8888) else null
    }

    override fun close() {
        closed = true
    }
}

class InMemoryReadingLayouts : ReadingLayouts {
    val layouts = mutableMapOf<BookId, ReadingLayout>()
    override suspend fun layoutOf(book: BookId): ReadingLayout? = layouts[book]

    override suspend fun save(book: BookId, layout: ReadingLayout) {
        layouts[book] = layout
    }
}
