package com.simplebookreader.engine.pdf

import android.graphics.Bitmap
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.BookCovers
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.StoredBookFile
import com.simplebookreader.domain.library.StoredCover
import com.simplebookreader.domain.reading.PixelSize
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Saves the first page of a PDF as a small JPEG in [folder], once, so the library can show it quickly. */
class PdfiumBookCovers(
    private val folder: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BookCovers {
    override suspend fun create(id: BookId, file: StoredBookFile, format: BookFormat): Boolean {
        require(format == BookFormat.PDF) { "These covers are only made from PDF files, not $format" }
        val firstPage = PdfPageRenderer(file.path, dispatcher).use { it.render(PageIndex(0), COVER_BOX) }
            ?: return false
        withContext(dispatcher) { save(firstPage, fileOf(id)) }
        return true
    }

    override suspend fun delete(id: BookId) {
        withContext(dispatcher) { fileOf(id).delete() }
    }

    override fun locate(id: BookId) = StoredCover(fileOf(id).path)

    /** Writes to a temporary file first so a cover that exists is always complete. */
    private fun save(image: Bitmap, target: File) {
        folder.mkdirs()
        val temporary = File(folder, "${target.name}.tmp")
        temporary.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        check(temporary.renameTo(target)) { "Could not save the cover to $target" }
    }

    private fun fileOf(id: BookId) = File(folder, "${id.value}.jpg")

    private companion object {
        val COVER_BOX = PixelSize(360, 540)
        const val JPEG_QUALITY = 85
    }
}
