package com.irochi.simplebookreader.engine.pdf

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.ProbeResult
import com.irochi.simplebookreader.domain.library.StoredBookFile
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** A PDF that opens only with a password is unlocked once; a signed PDF is told apart from the rest. */
@RunWith(AndroidJUnit4::class)
class ProtectedAndSignedPdfTest {
    private val unlocker = PdfiumUnlocker()

    private fun line() = PageAnnotation.Ink(
        PageIndex(0),
        Stroke(
            points = listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f)),
            color = InkColor(0xFFFF0000.toInt()),
            widthOfPage = 0.01f,
            kind = PenKind.PEN,
        ),
    )

    private fun pagesWith(file: File, password: String?): Int =
        (PdfiumDocument.open(file.path, password) as PdfOpenResult.Opened).document.use { it.pageCount.value }

    @Test
    fun theRightPasswordLeavesAFileThatOpensWithoutOne() = runTest {
        val file = SamplePdf.passwordProtected()
        val pages = pagesWith(file, SamplePdf.PASSWORD)

        assertTrue(unlocker.unlock(StoredBookFile(file.path), SamplePdf.PASSWORD))

        assertEquals(pages, pagesWith(file, null))
        val probed = PdfiumBookProbe().probe(StoredBookFile(file.path), BookFormat.PDF)
        assertTrue("it is an ordinary book now, was $probed", probed is ProbeResult.Readable)
        assertFalse("nothing is left beside it", File("${file.path}.unlocking").exists())
    }

    @Test
    fun anUnlockedFileTakesAnnotationsLikeAnyOtherBook() = runTest {
        val file = SamplePdf.passwordProtected()
        unlocker.unlock(StoredBookFile(file.path), SamplePdf.PASSWORD)

        val before = PdfBook(file.path).use { it.annotations.on(PageIndex(0)).size }

        PdfBook(file.path).use { assertTrue(it.annotations.write(listOf(line()))) }

        PdfBook(file.path).use { reopened ->
            assertEquals(before + 1, reopened.annotations.on(PageIndex(0)).size)
        }
    }

    @Test
    fun aWrongPasswordLeavesTheFileExactlyAsItWas() = runTest {
        val file = SamplePdf.passwordProtected()
        val before = file.readBytes()

        assertFalse(unlocker.unlock(StoredBookFile(file.path), "not the password"))

        assertArrayEquals(before, file.readBytes())
        assertEquals(PdfOpenResult.PasswordProtected, PdfiumDocument.open(file.path))
        assertFalse(File("${file.path}.unlocking").exists())
    }

    @Test
    fun aProtectedFileIsMeasuredWithItsPasswordAndLeftAsItWas() = runTest {
        val file = SamplePdf.passwordProtected()
        val before = file.readBytes()

        val pages = unlocker.pagesWith(StoredBookFile(file.path), SamplePdf.PASSWORD)

        assertEquals(pagesWith(file, SamplePdf.PASSWORD), pages?.value)
        assertEquals(null, unlocker.pagesWith(StoredBookFile(file.path), "not the password"))
        assertEquals(null, unlocker.pagesWith(StoredBookFile(SamplePdf.garbage().path), SamplePdf.PASSWORD))

        assertArrayEquals(before, file.readBytes())
    }

    @Test
    fun aBookKeptProtectedStaysShutUntilItsPasswordIsGiven() = runTest {
        val file = SamplePdf.passwordProtected()

        PdfBook(file.path).use { book ->
            assertTrue(book.needsPassword())
            assertEquals("nothing is read while it is shut", 0, book.annotations.on(PageIndex(0)).size)
            assertFalse(book.annotations.write(listOf(line())))

            assertFalse(book.unlock("not the password"))
            assertTrue("a wrong password leaves it shut", book.needsPassword())

            assertTrue(book.unlock(SamplePdf.PASSWORD))
            assertFalse(book.needsPassword())
        }
        PdfBook(file.path, password = SamplePdf.PASSWORD).use { assertFalse(it.needsPassword()) }
        PdfBook(SamplePdf.withPages(1).path).use { assertFalse("an ordinary book", it.needsPassword()) }
        PdfBook(SamplePdf.garbage().path).use { assertFalse("a broken file is not a locked one", it.needsPassword()) }
    }

    @Test
    fun notesSavedIntoABookKeptProtectedAreThereNextTimeAndTheFileStillNeedsItsPassword() = runTest {
        val file = SamplePdf.passwordProtected()
        val before = PdfBook(file.path, password = SamplePdf.PASSWORD).use { it.annotations.on(PageIndex(0)).size }

        PdfBook(file.path, password = SamplePdf.PASSWORD).use { assertTrue(it.annotations.write(listOf(line()))) }

        assertEquals(PdfOpenResult.PasswordProtected, PdfiumDocument.open(file.path))
        assertEquals(PdfOpenResult.PasswordProtected, PdfiumDocument.open(file.path, "not the password"))
        PdfBook(file.path, password = SamplePdf.PASSWORD).use { reopened ->
            val saved = reopened.annotations.on(PageIndex(0))
            assertEquals(before + 1, saved.size)
            assertTrue(reopened.annotations.erase(saved.last()))
        }
        PdfBook(file.path, password = SamplePdf.PASSWORD).use {
            assertEquals(before, it.annotations.on(PageIndex(0)).size)
        }
        assertEquals(PdfOpenResult.PasswordProtected, PdfiumDocument.open(file.path))
    }

    @Test
    fun theShapeOfEveryPageIsKnownWithoutDrawingAny() = runTest {
        PdfBook(SamplePdf.withPages(3).path).use { book ->
            assertEquals(listOf(1.5f, 1.5f, 1.5f), book.pageShapes())
        }
        PdfBook(SamplePdf.garbage().path).use { assertEquals(emptyList<Float>(), it.pageShapes()) }
    }

    @Test
    fun withMarginsCroppedAPageKeepsTheShapeOfItsContentWhichIsWhatIsThenDrawn() = runTest {
        // Every page of the sample holds one black square, so cropped it is about square.
        PdfBook(SamplePdf.withPages(3).path).use { book ->
            val shapes = book.pageShapes(cropMargins = true)
            val part = book.pages.partShown(PageIndex(0), cropMargins = true)
            val drawn = 1.5f * part.height / part.width

            assertEquals(3, shapes.size)
            assertEquals("the room kept is the room the drawn page takes", drawn, shapes.first(), 0.01f)
            assertTrue("and it is far from the whole page's shape: ${shapes.first()}", shapes.first() < 1.2f)
        }
    }

    @Test
    fun aFileThatIsNotAPdfIsNotUnlocked() = runTest {
        val file = SamplePdf.garbage()

        assertFalse(unlocker.unlock(StoredBookFile(file.path), SamplePdf.PASSWORD))

        assertEquals("this is not a pdf", file.readText())
    }

    @Test
    fun aSignedPdfIsToldApartFromAnOrdinaryOne() = runTest {
        PdfBook(SamplePdf.signed().path).use { assertTrue(it.annotations.signed()) }
        PdfBook(SamplePdf.withPages(1).path).use { assertFalse(it.annotations.signed()) }
        PdfBook(SamplePdf.garbage().path).use { assertFalse("a file that does not open", it.annotations.signed()) }
    }

    @Test
    fun aSignedPdfStillSaysItIsSignedAfterAnnotationsAreSavedIntoIt() = runTest {
        val file = SamplePdf.signed()

        PdfBook(file.path).use { assertTrue(it.annotations.write(listOf(line()))) }

        // The signature field stays in the file although it no longer matches the content, so the
        // reader is warned again the next time rather than never.
        PdfBook(file.path).use { reopened ->
            assertTrue(reopened.annotations.signed())
            assertEquals(1, reopened.annotations.on(PageIndex(0)).size)
        }
    }
}
