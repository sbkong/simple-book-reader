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
