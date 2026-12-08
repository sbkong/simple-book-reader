package com.irochi.simplebookreader.engine.pdf

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.ProbeResult
import com.irochi.simplebookreader.domain.library.StoredBookFile
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PdfiumDocumentTest {
    @Test
    fun aReadablePdfOpensWithItsPageCountAndPageSize() {
        open(SamplePdf.withPages(3)).use { document ->
            assertEquals(PageCount(3), document.pageCount)
            assertEquals(PageSize(400f, 600f), document.pageSize(PageIndex(2)))
        }
    }

    @Test
    fun aPageRendersItsContentOntoTheBitmap() {
        val bitmap = Bitmap.createBitmap(SamplePdf.PAGE_WIDTH, SamplePdf.PAGE_HEIGHT, Bitmap.Config.ARGB_8888)

        open(SamplePdf.withPages(1)).use { it.render(PageIndex(0), bitmap) }

        assertEquals("inside the square", Color.BLACK, bitmap.getPixel(150, 150))
        assertEquals("outside the square", Color.WHITE, bitmap.getPixel(300, 400))
        assertEquals("page corner", Color.WHITE, bitmap.getPixel(2, 2))
    }

    @Test
    fun aFileThatIsNotAPdfIsReportedAsCorrupted() {
        assertEquals(PdfOpenResult.Corrupted, PdfiumDocument.open(SamplePdf.garbage().path))
    }

    @Test
    fun aMissingFileIsReportedAsCorrupted() {
        assertEquals(PdfOpenResult.Corrupted, PdfiumDocument.open("/does/not/exist.pdf"))
    }

    @Test
    fun aPasswordProtectedPdfAsksForItsPasswordAndOpensWithIt() {
        val file = SamplePdf.passwordProtected()

        assertEquals(PdfOpenResult.PasswordProtected, PdfiumDocument.open(file.path))
        assertEquals(PdfOpenResult.PasswordProtected, PdfiumDocument.open(file.path, "wrong"))
        assertTrue(PdfiumDocument.open(file.path, SamplePdf.PASSWORD) is PdfOpenResult.Opened)
    }

    @Test
    fun aPageBeyondTheEndIsRefused() {
        open(SamplePdf.withPages(1)).use { document ->
            try {
                document.pageSize(PageIndex(1))
                fail("expected the page to be refused")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message.orEmpty().contains("page"))
            }
        }
    }

    @Test
    fun theProbeTellsTheLibraryWhatKindOfFileItIs() = runTest {
        val probe = PdfiumBookProbe()

        assertEquals(ProbeResult.Readable(PageCount(3)), probe.probe(stored(SamplePdf.withPages(3)), BookFormat.PDF))
        assertEquals(ProbeResult.Corrupted, probe.probe(stored(SamplePdf.garbage()), BookFormat.PDF))
        assertEquals(ProbeResult.PasswordProtected, probe.probe(stored(SamplePdf.passwordProtected()), BookFormat.PDF))
    }

    private fun stored(file: File) = StoredBookFile(file.path)

    private fun open(file: File): PdfiumDocument =
        when (val result = PdfiumDocument.open(file.path)) {
            is PdfOpenResult.Opened -> result.document
            else -> throw AssertionError("expected ${file.name} to open but got $result")
        }
}
