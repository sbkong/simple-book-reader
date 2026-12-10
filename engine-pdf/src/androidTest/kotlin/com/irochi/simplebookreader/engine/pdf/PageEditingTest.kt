package com.irochi.simplebookreader.engine.pdf

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageEdit
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.PageCount
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Putting a blank page into a PDF file, taking a page out and turning one on its side. */
@RunWith(AndroidJUnit4::class)
class PageEditingTest {
    private fun textBook(name: String) =
        SamplePdf.withText(listOf(listOf("first"), listOf("second"), listOf("third")), name)

    private fun <T> opened(file: File, password: String? = null, read: (PdfiumDocument) -> T): T =
        (PdfiumDocument.open(file.path, password) as PdfOpenResult.Opened).document.use(read)

    private fun texts(file: File) = opened(file) { open ->
        (0 until open.pageCount.value).map { open.text(PageIndex(it)).trim() }
    }

    private suspend fun edit(file: File, edit: PageEdit, password: String? = null) =
        PdfBook(file.path, password = password).use { it.pageEdits.rewrite(edit) }

    @Test
    fun aBlankPageOfTheSameSizeIsPutInBeforeAPageOrBehindIt() = runTest {
        val file = textBook("edit-blank.pdf")

        val written = edit(file, PageEdit.AddBlank(PageIndex(1), after = false))

        assertEquals(PageCount(4), written?.pageCount)
        assertEquals(listOf("first", "", "second", "third"), texts(file))
        opened(file) { open ->
            assertNull("nothing is on it", open.contentBounds(PageIndex(1)))
            assertEquals(open.pageSize(PageIndex(2)), open.pageSize(PageIndex(1)))
        }

        assertEquals(PageCount(5), edit(file, PageEdit.AddBlank(PageIndex(3), after = true))?.pageCount)
        assertEquals(listOf("first", "", "second", "third", ""), texts(file))
        assertFalse("nothing unfinished is left beside it", File("${file.path}.editing").exists())
    }

    @Test
    fun aPageIsTakenOutAndThoseAfterItMoveUp() = runTest {
        val file = textBook("edit-remove.pdf")

        val written = edit(file, PageEdit.Remove(PageIndex(0)))

        assertEquals(PageCount(2), written?.pageCount)
        assertEquals(listOf("second", "third"), texts(file))
    }

    @Test
    fun aPageIsTurnedOnItsSideAndBackAndTheShapeItHadIsTold() = runTest {
        val file = textBook("edit-rotate.pdf")
        val upright = opened(file) { it.pageSize(PageIndex(1)) }

        val written = edit(file, PageEdit.Rotate(PageIndex(1), clockwise = true))

        assertEquals(upright.height / upright.width, checkNotNull(written).shape, 0.001f)
        val turned = opened(file) { it.pageSize(PageIndex(1)) }
        assertEquals(upright.height, turned.width, 0.01f)
        assertEquals(upright.width, turned.height, 0.01f)
        assertEquals("the other pages are as they were", upright, opened(file) { it.pageSize(PageIndex(0)) })
        assertEquals(listOf("first", "second", "third"), texts(file))

        val again = edit(file, PageEdit.Rotate(PageIndex(1), clockwise = false))
        assertEquals(upright.width / upright.height, checkNotNull(again).shape, 0.001f)
        assertEquals(upright, opened(file) { it.pageSize(PageIndex(1)) })
    }

    @Test
    fun whatIsWrittenInTheFileStaysOnItsPageWhenPagesMove() = runTest {
        val file = textBook("edit-keeps.pdf")
        val line = PageAnnotation.Ink(
            PageIndex(2),
            Stroke(listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f)), InkColor(0xFFFF0000.toInt()), 0.01f, PenKind.PEN),
        )
        assertTrue(rewritten(file.path, added = listOf(line)))

        assertNotNull(edit(file, PageEdit.Remove(PageIndex(0))))

        PdfBook(file.path).use { book ->
            assertEquals(1, book.annotations.on(PageIndex(1)).size)
            assertTrue(book.annotations.on(PageIndex(0)).isEmpty())
        }
    }

    @Test
    fun theFileIsKeptAsItWasBeforeTheLastChangeAndCanBePutBackOnce() = runTest {
        val file = textBook("edit-back.pdf")
        val before = file.readBytes()
        assertFalse("nothing was changed yet", putBackBeforePageEdit(file.path, Dispatchers.IO))

        assertNotNull(edit(file, PageEdit.Remove(PageIndex(1))))
        assertEquals(listOf("first", "third"), texts(file))

        assertTrue(putBackBeforePageEdit(file.path, Dispatchers.IO))
        assertTrue(before.contentEquals(file.readBytes()))
        assertEquals(listOf("first", "second", "third"), texts(file))
        assertFalse("only once", putBackBeforePageEdit(file.path, Dispatchers.IO))
    }

    @Test
    fun aChangeThatDoesNotFitLeavesTheFileAlone() = runTest {
        val file = SamplePdf.withPages(1, "edit-one.pdf")
        val before = file.readBytes()

        assertNull("the only page stays", edit(file, PageEdit.Remove(PageIndex(0))))
        assertNull("there is no such page", edit(file, PageEdit.Rotate(PageIndex(4), clockwise = true)))

        assertTrue(before.contentEquals(file.readBytes()))
    }

    @Test
    fun aFileKeptUnderAPasswordStillNeedsItAfterItsPagesChange() = runTest {
        val file = SamplePdf.passwordProtected()
        val pages = opened(file, SamplePdf.PASSWORD) { it.pageCount.value }

        val written = edit(file, PageEdit.AddBlank(PageIndex(0), after = true), SamplePdf.PASSWORD)

        assertEquals(PageCount(pages + 1), written?.pageCount)
        assertEquals(PdfOpenResult.PasswordProtected, PdfiumDocument.open(file.path))
        assertEquals(pages + 1, opened(file, SamplePdf.PASSWORD) { it.pageCount.value })
    }
}
