package com.irochi.simplebookreader.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.StoredBookFile
import com.irochi.simplebookreader.domain.reading.PixelSize
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CoverFilesTest {
    private val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "covers-test")
    private val id = BookId("book-1")
    private val file = StoredBookFile("/books/book-1.pdf")
    private val askedFor = mutableListOf<Pair<StoredBookFile, PixelSize>>()
    private val darkPicture = CoverImageSource { book, box ->
        askedFor += book to box
        Bitmap.createBitmap(box.width / 2, box.height / 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
    }

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    @Test
    fun theCoverIsThePictureFromTheBooksOwnEngineSavedAsAnImageFile() = runTest {
        val covers = CoverFiles(folder, mapOf(BookFormat.PDF to darkPicture))

        assertTrue("there is none before", covers.missing(id))
        assertTrue(covers.create(id, file, BookFormat.PDF))
        assertTrue("and one after", !covers.missing(id))

        val saved = checkNotNull(BitmapFactory.decodeFile(covers.locate(id).path))
        assertEquals(askedFor.single().second.width / 2, saved.width)
        assertTrue("dark like the picture", Color.red(saved.getPixel(saved.width / 2, saved.height / 2)) < 40)
        assertEquals(file, askedFor.single().first)
        assertTrue("small enough for a grid", askedFor.single().second.width in 200..400)
    }

    @Test
    fun aBookKeptLockedGetsACoverThatShowsAPadlockAndNothingOfTheBook() = runTest {
        val covers = CoverFiles(folder, mapOf(BookFormat.PDF to darkPicture))

        assertTrue(covers.createLocked(id))

        val saved = checkNotNull(BitmapFactory.decodeFile(covers.locate(id).path))
        assertTrue("the book's own picture is never asked for", askedFor.isEmpty())
        assertEquals(360, saved.width)
        val paper = saved.getPixel(10, 10)
        val lock = saved.getPixel(saved.width / 2, saved.height / 2 + 50)
        assertTrue("light paper: ${Integer.toHexString(paper)}", Color.red(paper) > 200)
        assertTrue("a darker padlock in the middle: ${Integer.toHexString(lock)}", Color.red(lock) < 130)

    }

    @Test
    fun aRealCoverTakesThePlaceOfThePadlockOnceTheBookIsUnlocked() = runTest {
        val covers = CoverFiles(folder, mapOf(BookFormat.PDF to darkPicture))
        covers.createLocked(id)

        assertTrue(covers.create(id, file, BookFormat.PDF))

        val replaced = checkNotNull(BitmapFactory.decodeFile(covers.locate(id).path))
        assertTrue("dark like the book's own picture", Color.red(replaced.getPixel(replaced.width / 2, 10)) < 40)
    }

    @Test
    fun aBookWhosePictureCannotBeDrawnGetsNoCover() = runTest {
        val covers = CoverFiles(folder, mapOf(BookFormat.PDF to CoverImageSource { _, _ -> null }))

        assertFalse(covers.create(id, file, BookFormat.PDF))
        assertFalse(File(covers.locate(id).path).exists())
    }

    @Test
    fun aKindOfBookWithoutAnEngineGetsNoCover() = runTest {
        val covers = CoverFiles(folder, mapOf(BookFormat.PDF to darkPicture))

        assertFalse(covers.create(id, file, BookFormat.EPUB))
        assertTrue(askedFor.isEmpty())
    }

    @Test
    fun deletingACoverRemovesItAndDeletingAgainIsHarmless() = runTest {
        val covers = CoverFiles(folder, mapOf(BookFormat.PDF to darkPicture))
        covers.create(id, file, BookFormat.PDF)

        covers.delete(id)
        covers.delete(id)

        assertFalse(File(covers.locate(id).path).exists())
    }
}
