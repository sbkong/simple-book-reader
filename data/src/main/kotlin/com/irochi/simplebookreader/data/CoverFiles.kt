package com.irochi.simplebookreader.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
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
import java.nio.file.Files
import java.nio.file.StandardCopyOption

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

    override suspend fun createLocked(id: BookId): Boolean {
        withContext(dispatcher) { save(padlock(), fileOf(id)) }
        return true
    }

    override suspend fun missing(id: BookId): Boolean = withContext(dispatcher) { !fileOf(id).exists() }

    override suspend fun delete(id: BookId) {
        withContext(dispatcher) { fileOf(id).delete() }
    }

    override fun locate(id: BookId) = StoredCover(fileOf(id).path)

    /** Writes to a temporary file first so a cover that exists is always complete. */
    private fun save(picture: Bitmap, target: File) {
        folder.mkdirs()
        val temporary = File(folder, "${target.name}.tmp")
        temporary.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        // Moved over the old cover if there is one: a locked book's padlock gives way to its real cover.
        Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun fileOf(id: BookId) = File(folder, "${id.value}.jpg")

    private companion object {
        val COVER_BOX = PixelSize(360, 540)
        const val JPEG_QUALITY = 85
    }
}

/** A plain grey cover with a padlock in its middle, drawn here so it needs no picture file. */
private fun padlock(): Bitmap {
    val cover = Bitmap.createBitmap(COVER_WIDTH, COVER_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(cover)
    canvas.drawColor(LOCK_PAPER)
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LOCK_INK }
    val middle = COVER_WIDTH / 2f
    val bodyTop = COVER_HEIGHT / 2f
    // The shackle: a thick half ring standing on the body.
    val ring = Paint(ink).apply {
        style = Paint.Style.STROKE
        strokeWidth = SHACKLE_THICKNESS
    }
    canvas.drawArc(
        RectF(middle - SHACKLE_RADIUS, bodyTop - SHACKLE_RADIUS, middle + SHACKLE_RADIUS, bodyTop + SHACKLE_RADIUS),
        HALF_TURN,
        HALF_TURN,
        false,
        ring,
    )
    canvas.drawRoundRect(
        RectF(middle - BODY_HALF_WIDTH, bodyTop, middle + BODY_HALF_WIDTH, bodyTop + BODY_HEIGHT),
        BODY_CORNER,
        BODY_CORNER,
        ink,
    )
    return cover
}

private const val COVER_WIDTH = 360
private const val COVER_HEIGHT = 540
private const val LOCK_PAPER = 0xFFE0E0E0.toInt()
private const val LOCK_INK = 0xFF616161.toInt()
private const val SHACKLE_RADIUS = 50f
private const val SHACKLE_THICKNESS = 18f
private const val HALF_TURN = 180f
private const val BODY_HALF_WIDTH = 75f
private const val BODY_HEIGHT = 110f
private const val BODY_CORNER = 14f
