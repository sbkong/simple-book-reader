package com.irochi.simplebookreader.engine.pdf

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.PenLine
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.PixelSize
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Annotations must end up inside the PDF file: written, saved, and there when the file is opened again. */
@RunWith(AndroidJUnit4::class)
class AnnotationWritingTest {
    private val red = InkColor(0xFFFF0000.toInt())
    private val yellow = InkColor(0x80FFEB3B.toInt())
    private val box = PixelSize(SamplePdf.PAGE_WIDTH, SamplePdf.PAGE_HEIGHT)

    private fun freshBook(name: String): File =
        SamplePdf.withText(listOf(listOf("The quick brown fox"), listOf("Second page")), name)

    private fun redLine() = PageAnnotation.Ink(
        PageIndex(0),
        Stroke(
            points = listOf(PagePoint(0.2f, 0.5f), PagePoint(0.5f, 0.5f), PagePoint(0.8f, 0.5f)),
            color = red,
            widthOfPage = 0.01f,
            kind = PenKind.PEN,
        ),
    )

    private companion object {
        /** Darker than this in every colour counts as black ink. */
        const val BLACK = 40
    }

    private fun reddish(bitmap: Bitmap, x: Int, y: Int): Boolean {
        val pixel = bitmap.getPixel(x, y)
        return Color.red(pixel) > 200 && Color.green(pixel) < 90 && Color.blue(pixel) < 90
    }

    @Test
    fun aPenStrokeIsInTheFileWhenItIsOpenedAgain() = runTest {
        val book = freshBook("ink.pdf")
        assertTrue(rewritten(book.path, added = listOf(redLine())))

        PdfBook(book.path).use { reopened ->
            val saved = reopened.annotations.on(PageIndex(0)).single()
            val ink = saved.annotation as PageAnnotation.Ink
            assertEquals(red, ink.stroke.color)
            assertEquals(PenKind.PEN, ink.stroke.kind)
            assertEquals(0.01f, ink.stroke.widthOfPage, 0.001f)
            assertEquals(3, ink.stroke.points.size)
            assertEquals(0.5f, ink.stroke.points[1].x, 0.005f)
            assertEquals(0.5f, ink.stroke.points[1].y, 0.005f)

            val picture = checkNotNull(reopened.pages.render(PageIndex(0), box))
            assertTrue("the line is drawn", reddish(picture, 200, 300))
            assertTrue("only where it was drawn", !reddish(picture, 200, 350))
            assertEquals(0, reopened.annotations.on(PageIndex(1)).size)
        }
    }

    /** How many pixels of the column at [x] the red line covers. */
    private fun thicknessAt(bitmap: Bitmap, x: Int): Int = (0 until bitmap.height).count { reddish(bitmap, x, it) }

    @Test
    fun aLinePressedHarderTowardItsEndIsSavedThickerThereAndReadBackAlongTheSamePath() = runTest {
        val book = freshBook("pressure.pdf")
        val swelling = PageAnnotation.Ink(
            PageIndex(0),
            Stroke(
                points = listOf(PagePoint(0.2f, 0.5f), PagePoint(0.5f, 0.5f), PagePoint(0.8f, 0.5f)),
                color = red,
                widthOfPage = 0.03f,
                kind = PenKind.PEN,
                pressures = listOf(0f, 0.5f, 1f),
            ),
        )
        assertTrue(rewritten(book.path, added = listOf(swelling)))

        PdfBook(book.path).use { reopened ->
            val picture = checkNotNull(reopened.pages.render(PageIndex(0), box))
            val early = thicknessAt(picture, box.width * 3 / 10)
            val late = thicknessAt(picture, box.width * 7 / 10)
            assertTrue("the line is there from the start: $early", early > 2)
            assertTrue("and thicker where the pen pressed harder: $early then $late", late >= early + 4)

            val saved = reopened.annotations.on(PageIndex(0)).single().annotation as PageAnnotation.Ink
            assertEquals(3, saved.stroke.points.size)
            assertTrue("the same line as the one drawn", sameLine(swelling, saved))
        }
    }

    @Test
    fun theSavedFileCarriesHowEachAnnotationLooksSoOtherViewersCanDrawIt() = runTest {
        val book = freshBook("appearance.pdf")
        val marked = PageAnnotation.Highlight(PageIndex(0), listOf(ContentBounds(0.1f, 0.14f, 0.5f, 0.18f)), yellow)
        val note = PageAnnotation.Note(PageIndex(0), PagePoint(0.8f, 0.2f), "메모 note")

        assertTrue(rewritten(book.path, added = listOf(redLine(), marked, note)))

        val bytes = book.readBytes().toString(Charsets.ISO_8859_1)
        assertEquals("one appearance per annotation", 3, bytes.split("/AP").size - 1)
        assertTrue("an ink annotation", bytes.contains("/Subtype/Ink") || bytes.contains("/Subtype /Ink"))
    }

    @Test
    fun highlightedTextStaysReadableAndIsReadBackAsAHighlight() = runTest {
        val book = freshBook("highlight.pdf")
        val overTheText = ContentBounds(0.08f, 0.13f, 0.6f, 0.18f)

        assertTrue(rewritten(book.path, added = listOf(PageAnnotation.Highlight(PageIndex(0), listOf(overTheText), yellow))))

        PdfBook(book.path).use { reopened ->
            val highlight = reopened.annotations.on(PageIndex(0)).single().annotation as PageAnnotation.Highlight
            assertEquals(overTheText.left, highlight.boxes.single().left, 0.005f)
            assertEquals(overTheText.bottom, highlight.boxes.single().bottom, 0.005f)
            assertEquals("its colour and how see-through it is", yellow, highlight.color)

            val picture = checkNotNull(reopened.pages.render(PageIndex(0), box))
            var yellowish = 0
            for (y in 78 until 108) {
                for (x in 32 until 240) {
                    val pixel = picture.getPixel(x, y)
                    if (Color.red(pixel) > 180 && Color.green(pixel) > 170 && Color.blue(pixel) < 190) yellowish++
                }
            }
            assertTrue("the paper under the highlight is tinted: $yellowish", yellowish > 500)
        }
    }

    /** The places inside the letters of the first line: where an untouched page is black. */
    private fun inkOf(picture: Bitmap): List<Pair<Int, Int>> {
        val ink = mutableListOf<Pair<Int, Int>>()
        for (y in 78 until 108) {
            for (x in 32 until 240) {
                val pixel = picture.getPixel(x, y)
                if (maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel)) < BLACK) ink += x to y
            }
        }
        return ink
    }

    /** How many of those places are still black in [picture]. */
    private fun stillBlack(picture: Bitmap, ink: List<Pair<Int, Int>>): Int = ink.count { (x, y) ->
        val pixel = picture.getPixel(x, y)
        maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel)) < BLACK
    }

    @Test
    fun lettersUnderATextHighlightStayAsBlackAsTheyWere() = runTest {
        val book = freshBook("marker-text.pdf")
        val ink = PdfBook(book.path).use { inkOf(checkNotNull(it.pages.render(PageIndex(0), box))) }
        assertTrue("the page has letters to look at: ${ink.size}", ink.size > 50)
        val overTheText = ContentBounds(0.08f, 0.13f, 0.6f, 0.18f)

        assertTrue(rewritten(book.path, added = listOf(PageAnnotation.Highlight(PageIndex(0), listOf(overTheText), yellow))))

        PdfBook(book.path).use { reopened ->
            val black = stillBlack(checkNotNull(reopened.pages.render(PageIndex(0), box)), ink)
            assertEquals("a see-through highlight would have lightened them", ink.size, black)
        }
        assertTrue("the file says the highlight multiplies", book.readText(Charsets.ISO_8859_1).contains("/Multiply"))
        assertTrue("and carries the look for other viewers", book.readText(Charsets.ISO_8859_1).contains("/AP"))
    }

    @Test
    fun lettersUnderAHighlighterLineAtFullStrengthStayBlackTooAndItIsReadBackAsAHighlighters() = runTest {
        val book = freshBook("strong-marker-line.pdf")
        val ink = PdfBook(book.path).use { inkOf(checkNotNull(it.pages.render(PageIndex(0), box))) }
        val strong = InkColor(0xFF76FF03.toInt())
        val line = PageAnnotation.Ink(
            PageIndex(0),
            Stroke(listOf(PagePoint(0.08f, 0.155f), PagePoint(0.6f, 0.155f)), strong, 0.06f, PenKind.MARKER),
        )
        assertEquals("written just short of opaque", 0xFE76FF03.toInt(), argbWritten(line.stroke))
        assertEquals("a pen's line is written as it is", strong.argb, argbWritten(line.stroke.copy(kind = PenKind.PEN)))

        assertTrue(rewritten(book.path, added = listOf(line)))
        assertTrue("the file says the line multiplies", book.readText(Charsets.ISO_8859_1).contains("/Multiply"))

        PdfBook(book.path).use { reopened ->
            val picture = checkNotNull(reopened.pages.render(PageIndex(0), box))
            assertEquals("a line laid over them would have hidden them", ink.size, stillBlack(picture, ink))
            val paper = picture.getPixel(250, 93)
            assertTrue("the paper beside the letters is green", Color.green(paper) > Color.blue(paper) + 100)
            val read = (reopened.annotations.on(PageIndex(0)).single().annotation as PageAnnotation.Ink).stroke
            assertEquals("it is still a highlighter's line", PenKind.HIGHLIGHTER, read.kind)
        }
    }

    @Test
    fun lettersUnderAHighlighterLineStayAsBlackAsTheyWereAndTheLineIsReadBack() = runTest {
        val book = freshBook("marker-line.pdf")
        val ink = PdfBook(book.path).use { inkOf(checkNotNull(it.pages.render(PageIndex(0), box))) }
        val line = PageAnnotation.Ink(
            PageIndex(0),
            Stroke(
                points = listOf(PagePoint(0.08f, 0.155f), PagePoint(0.6f, 0.155f)),
                color = yellow,
                widthOfPage = 0.06f,
                kind = PenKind.HIGHLIGHTER,
            ),
        )

        assertTrue(rewritten(book.path, added = listOf(line)))
        assertTrue("the file says the line multiplies", book.readText(Charsets.ISO_8859_1).contains("/Multiply"))

        PdfBook(book.path).use { reopened ->
            val picture = checkNotNull(reopened.pages.render(PageIndex(0), box))
            assertEquals("a see-through line would have lightened them", ink.size, stillBlack(picture, ink))
            val paper = picture.getPixel(250, 93)
            assertTrue("the paper beside the letters is tinted", Color.blue(paper) < Color.red(paper) - 20)

            val saved = reopened.annotations.on(PageIndex(0)).single()
            val read = (saved.annotation as PageAnnotation.Ink).stroke
            assertEquals(yellow, read.color)
            assertEquals(0.06f, read.widthOfPage, 0.002f)
            assertEquals(0.08f, read.points.first().x, 0.005f)
            assertEquals(0.6f, read.points.last().x, 0.005f)
            assertTrue(rewritten(book.path, gone = setOf(saved.mark)))
        }
        PdfBook(book.path).use { erased ->
            assertEquals(0, erased.annotations.on(PageIndex(0)).size)
            val clean = checkNotNull(erased.pages.render(PageIndex(0), box))
            assertEquals("nothing of the line is left", Color.WHITE, clean.getPixel(250, 93))
        }
    }

    @Test
    fun aNoteKeepsItsTextIncludingKoreanAndItsPlace() = runTest {
        val book = freshBook("note.pdf")
        val note = PageAnnotation.Note(PageIndex(1), PagePoint(0.7f, 0.3f), "다시 볼 것: check this")

        assertTrue(rewritten(book.path, added = listOf(note)))

        PdfBook(book.path).use { reopened ->
            val read = reopened.annotations.on(PageIndex(1)).single().annotation as PageAnnotation.Note
            assertEquals("다시 볼 것: check this", read.text)
            assertEquals(0.7f, read.at.x, 0.02f)
            assertEquals(0.3f, read.at.y, 0.02f)
        }
    }

    @Test
    fun anErasedAnnotationIsGoneFromTheFileAndTheOthersStay() = runTest {
        val book = freshBook("erase.pdf")
        val note = PageAnnotation.Note(PageIndex(0), PagePoint(0.7f, 0.3f), "keep me")
        assertTrue(rewritten(book.path, added = listOf(redLine(), note)))

        PdfBook(book.path).use { opened ->
            val line = opened.annotations.on(PageIndex(0)).first { it.annotation is PageAnnotation.Ink }
            assertTrue(rewritten(book.path, gone = setOf(line.mark)))
        }

        PdfBook(book.path).use { reopened ->
            val left = reopened.annotations.on(PageIndex(0)).map { it.annotation }
            assertEquals(listOf<Class<*>>(PageAnnotation.Note::class.java), left.map { it.javaClass })
        }
    }

    @Test
    fun theTextBetweenTwoPointsIsBoxedForHighlighting() = runTest {
        PdfBook(freshBook("select.pdf").path).use { book ->
            // The line "The quick brown fox" has its baseline at y = 100 of 600 and is 20 high.
            val boxes = book.pages.textBoxesBetween(PageIndex(0), PagePoint(0.2f, 0.155f), PagePoint(0.45f, 0.155f))

            assertTrue("some text is boxed", boxes.isNotEmpty())
            assertTrue("on the line: $boxes", boxes.all { it.top > 0.11f && it.bottom < 0.19f })
            assertTrue("between the points: $boxes", boxes.first().left > 0.1f && boxes.last().right < 0.6f)
            assertEquals(
                "the other way round gives the same text",
                boxes,
                book.pages.textBoxesBetween(PageIndex(0), PagePoint(0.45f, 0.155f), PagePoint(0.2f, 0.155f)),
            )
            assertEquals(
                "nothing where there is no text",
                0,
                book.pages.textBoxesBetween(PageIndex(0), PagePoint(0.2f, 0.8f), PagePoint(0.5f, 0.8f)).size,
            )
        }
    }

    @Test
    fun thePartOfThePageOnScreenIsKnownSoATouchCanBePlacedOnThePage() = runTest {
        PdfBook(freshBook("part.pdf").path).use { book ->
            assertEquals(ContentBounds.WHOLE_PAGE, book.pages.partShown(PageIndex(0), cropMargins = false))

            val cropped = book.pages.partShown(PageIndex(0), cropMargins = true)
            assertTrue("margins are left out: $cropped", cropped.width < 0.8f && cropped.height < 0.3f)
            assertTrue("the text is kept: $cropped", cropped.left < 0.11f && cropped.top < 0.14f)
        }
    }

    @Test
    fun writingToABookThatCannotBeOpenedFailsWithoutCreatingAFile() = runTest {
        val missing = File(SamplePdf.garbage().parentFile, "never-existed.pdf")

        assertEquals(false, rewritten(missing.path, added = listOf(redLine())))

        assertEquals(false, missing.exists())
    }

    /** A line read back from a file runs where it was drawn, give or take what the file's rounding changes. */
    private fun sameLine(drawn: PageAnnotation.Ink, read: PageAnnotation): Boolean {
        val line = (read as? PageAnnotation.Ink)?.stroke ?: return false
        val near = drawn.stroke.points.zip(line.points).all { (a, b) -> abs(a.x - b.x) <= 0.003f && abs(a.y - b.y) <= 0.003f }
        return line.points.size == drawn.stroke.points.size && near && line.color == drawn.stroke.color
    }

    @Test
    fun anAnnotationOfTheFilesIsHiddenWithoutTheFileBeingTouchedAndShownAgainWhenAskedTo() = runTest {
        val book = freshBook("hidden.pdf")
        assertTrue(rewritten(book.path, added = listOf(redLine())))
        val bytes = book.readBytes()
        val box = PixelSize(400, 566)

        PdfBook(book.path).use { open ->
            val line = open.annotations.on(PageIndex(0)).single()
            val before = checkNotNull(open.pages.render(PageIndex(0), box))
            assertTrue("the line is drawn with the page", (0 until before.width).any { x -> thicknessAt(before, x) > 0 })

            open.annotations.hide(setOf(line.mark))

            assertEquals(0, open.annotations.on(PageIndex(0)).size)
            val hidden = checkNotNull(open.pages.render(PageIndex(0), box))
            assertTrue("the page is drawn without it", (0 until hidden.width).none { x -> thicknessAt(hidden, x) > 0 })

            open.annotations.hide(emptySet())
            assertEquals(1, open.annotations.on(PageIndex(0)).size)
            val back = checkNotNull(open.pages.render(PageIndex(0), box))
            assertTrue((0 until back.width).any { x -> thicknessAt(back, x) > 0 })
        }
        assertTrue("the file is as it was, byte for byte", bytes.contentEquals(book.readBytes()))
    }

    @Test
    fun whatIsToBeHiddenCanBeToldBeforeTheFileIsFirstRead() = runTest {
        val book = freshBook("hidden-first.pdf")
        assertTrue(rewritten(book.path, added = listOf(redLine())))

        PdfBook(book.path).use { open ->
            open.annotations.hide(setOf(FileMark(PageIndex(0), 0)))

            assertEquals(0, open.annotations.on(PageIndex(0)).size)
            val drawn = checkNotNull(open.pages.render(PageIndex(0), PixelSize(400, 566)))
            assertTrue((0 until drawn.width).none { x -> thicknessAt(drawn, x) > 0 })
        }
    }

    @Test
    fun aDashedLineIsWrittenAsOneLineForEachDashSoThatAnyViewerShowsItBroken() = runTest {
        val book = freshBook("dashes.pdf")
        val across = listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f))
        val line = Stroke(across, red, 0.01f, PenKind.BALLPOINT, dash = PenLine.DASHED)
        val dashed = PageAnnotation.Ink(PageIndex(0), line)
        val copy = File(book.parentFile, "dashes-out.pdf")

        val written = PdfBook(book.path).use { it.annotations.copyTo(copy.path, emptySet(), listOf(dashed)) }

        assertTrue(written)
        PdfBook(copy.path).use { made ->
            val lines = made.annotations.on(PageIndex(0)).map { it.annotation }
            assertEquals("0.6 of the width, in runs of 0.04 with 0.03 between", 9, lines.size)
            assertTrue(lines.all { it is PageAnnotation.Ink })
        }
    }

    @Test
    fun aCopyIsWrittenWithWhatWasAddedAndWithoutWhatWasErasedAndTheFileItselfStaysAsItWas() = runTest {
        val book = freshBook("original.pdf")
        val note = PageAnnotation.Note(PageIndex(0), PagePoint(0.5f, 0.5f), "added")
        assertTrue(rewritten(book.path, added = listOf(redLine())))
        val bytes = book.readBytes()
        val copy = File(book.parentFile, "copy-out.pdf")

        val written = PdfBook(book.path).use {
            it.annotations.copyTo(copy.path, gone = setOf(FileMark(PageIndex(0), 0)), added = listOf(note))
        }

        assertTrue(written)
        assertTrue("the book's own file is only read", bytes.contentEquals(book.readBytes()))
        PdfBook(copy.path).use { made ->
            assertEquals(listOf<PageAnnotation>(note), made.annotations.on(PageIndex(0)).map { it.annotation })
        }
        PdfBook(book.path).use { assertEquals(1, it.annotations.on(PageIndex(0)).size) }
    }

    @Test
    fun aCopyThatCannotBeWrittenIsReportedAndSoIsOneOfAFileThatDoesNotOpen() = runTest {
        val book = freshBook("unwritable.pdf")

        val nowhere = PdfBook(book.path).use { it.annotations.copyTo("/no-such-folder/copy.pdf", emptySet(), listOf(redLine())) }
        val gone = PdfBook(book.path).use { it.annotations.copyTo(File(book.parentFile, "x.pdf").path, setOf(FileMark(PageIndex(0), 9)), emptyList()) }

        assertEquals(false, nowhere)
        assertEquals("an annotation that is not there cannot be taken out", false, gone)
    }
}
