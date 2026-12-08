package com.irochi.simplebookreader.data

import android.graphics.Bitmap
import com.irochi.simplebookreader.domain.library.BookCovers
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.StoredBookFile
import com.irochi.simplebookreader.domain.library.StoredCover
import com.irochi.simplebookreader.domain.reading.PixelSize
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Draws the picture that stands for a book, fitted inside [PixelSize], or returns null when it cannot. */
fun interface CoverImageSource {
    suspend fun image(file: StoredBookFile, box: PixelSize): Bitmap?
}

/**
 * Keeps one small JPEG per book in [folder]. The picture comes from the engine that reads that kind
 * of book and is saved once, so the library never has to open a book to show it.
 */
class CoverFiles(
    private val folder: File,
    private val sources: Map<BookFormat, CoverImageSource>,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BookCovers {
    override suspend fun create(id: BookId, file: StoredBookFile, format: BookFormat): Boolean {
        val picture = sources[format]?.image(file, COVER_BOX) ?: return false
        withContext(dispatcher) { save(picture, fileOf(id)) }
        return true
    }

    override suspend fun delete(id: BookId) {
        withContext(dispatcher) { fileOf(id).delete() }
    }

    override fun locate(id: BookId) = StoredCover(fileOf(id).path)

    /** Writes to a temporary file first so a cover that exists is always complete. */
    private fun save(picture: Bitmap, target: File) {
        folder.mkdirs()
        val temporary = File(folder, "${target.name}.tmp")
        temporary.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        check(temporary.renameTo(target)) { "Could not save the cover to $target" }
    }

    private fun fileOf(id: BookId) = File(folder, "${id.value}.jpg")

    private companion object {
        val COVER_BOX = PixelSize(360, 540)
        const val JPEG_QUALITY = 85
    }
}
