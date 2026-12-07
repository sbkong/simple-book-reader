package com.simplebookreader.engine.pdf

import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.StoredBookFile
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PdfiumBookCoversTest {
    private val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "covers-test")
    private val covers = PdfiumBookCovers(folder)
    private val id = BookId("book-1")

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    @Test
    fun theCoverIsTheFirstPageSavedAsASmallImage() = runTest {
        val made = covers.create(id, StoredBookFile(SamplePdf.withPages(3).path), BookFormat.PDF)

        assertTrue(made)
        val image = checkNotNull(BitmapFactory.decodeFile(covers.locate(id).path))
        assertEquals("keeps the page's 2:3 shape", image.width * 3, image.height * 2)
        assertTrue("small enough for a grid: ${image.width}", image.width in 200..400)
        val insideSquare = image.getPixel(image.width * 150 / 400, image.height * 150 / 600)
        assertTrue("the square is dark", Color.red(insideSquare) < 60)
        val outsideSquare = image.getPixel(image.width * 300 / 400, image.height * 400 / 600)
        assertTrue("the paper is light", Color.red(outsideSquare) > 200)
    }

    @Test
    fun aFileThatCannotBeOpenedGetsNoCover() = runTest {
        val made = covers.create(id, StoredBookFile(SamplePdf.garbage().path), BookFormat.PDF)

        assertFalse(made)
        assertFalse(File(covers.locate(id).path).exists())
    }

    @Test
    fun deletingACoverRemovesItAndDeletingAgainIsHarmless() = runTest {
        covers.create(id, StoredBookFile(SamplePdf.withPages(1).path), BookFormat.PDF)

        covers.delete(id)
        covers.delete(id)

        assertFalse(File(covers.locate(id).path).exists())
    }
}
