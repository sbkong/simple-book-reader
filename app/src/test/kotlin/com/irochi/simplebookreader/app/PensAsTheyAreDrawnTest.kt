package com.irochi.simplebookreader.app

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.irochi.simplebookreader.app.annotate.PagePlacement
import com.irochi.simplebookreader.app.annotate.Swell
import com.irochi.simplebookreader.app.annotate.asMarkedOn
import com.irochi.simplebookreader.app.annotate.draw
import com.irochi.simplebookreader.app.annotate.drawnAsKeptBySurface
import com.irochi.simplebookreader.app.annotate.onDarkPaperMark
import com.irochi.simplebookreader.app.annotate.swellOf
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.PenLine
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.Paper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * A highlighter never hides what it marks, however strongly it marks; and the line under the pen
 * is told to swell with pressure by the rule the kept line swells by.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class PensAsTheyAreDrawnTest {
    private val page = PageIndex(0)
    private val green = InkColor(0xFF76FF03.toInt())
    private val across = listOf(PagePoint(0.1f, 0.5f), PagePoint(0.9f, 0.5f))

    /** A page 100 dots square, white with a black bar down its middle as letters are, with [annotation] drawn on it. */
    private fun pageWith(annotation: PageAnnotation): Bitmap {
        val picture = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val whole = Size(SIDE.toFloat(), SIDE.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(picture.asImageBitmap()), whole) {
            drawRect(Color.White)
            drawRect(Color.Black, topLeft = Offset(45f, 0f), size = Size(10f, SIDE.toFloat()))
            draw(annotation, PagePlacement(ContentBounds.WHOLE_PAGE))
        }
        return picture
    }

    @Test
    fun aHighlighterAtFullStrengthColoursThePaperAndLeavesTheLettersDark() {
        val marked = pageWith(PageAnnotation.Ink(page, Stroke(across, green, 0.3f, PenKind.MARKER)))

        assertEquals("the paper takes the colour", green.argb, marked.getPixel(20, 50))
        assertEquals("the letters stay as dark as they were", AndroidColor.BLACK, marked.getPixel(50, 50))
    }

    @Test
    fun textMarkedAtFullStrengthKeepsItsLettersToo() {
        val box = ContentBounds(0.1f, 0.3f, 0.9f, 0.7f)
        val marked = pageWith(PageAnnotation.Highlight(page, listOf(box), green))

        assertEquals(green.argb, marked.getPixel(20, 50))
        assertEquals(AndroidColor.BLACK, marked.getPixel(50, 50))
    }

    @Test
    fun aPenStillCoversWhatItIsDrawnOver() {
        val drawn = pageWith(PageAnnotation.Ink(page, Stroke(across, green, 0.3f, PenKind.BALLPOINT)))

        assertEquals(green.argb, drawn.getPixel(50, 50))
    }

    @Test
    fun onDarkPaperWhatMarksIsDrawnMoreStronglyAndNothingElseIsChanged() {
        assertEquals(0xDE76FF03.toInt(), onDarkPaperMark(0x5976FF03))
        assertEquals("no stronger than full", 0xFF76FF03.toInt(), onDarkPaperMark(0xCC76FF03.toInt()))

        val faint = InkColor(0x5976FF03)
        val marker = PageAnnotation.Ink(page, Stroke(across, faint, 0.3f, PenKind.MARKER))
        val pen = PageAnnotation.Ink(page, Stroke(across, faint, 0.3f, PenKind.PEN))
        val text = PageAnnotation.Highlight(page, listOf(ContentBounds(0.1f, 0.3f, 0.9f, 0.7f)), faint)
        val note = PageAnnotation.Note(page, PagePoint(0.5f, 0.5f), "note")
        val all = listOf(marker, pen, text, note)

        assertTrue("light paper shows them as they are", asMarkedOn(Paper.LIGHT, all) === all)
        assertTrue(asMarkedOn(Paper.SEPIA, all) === all)
        val dark = asMarkedOn(Paper.DARK, all)
        assertEquals(0xDE76FF03.toInt(), (dark[0] as PageAnnotation.Ink).stroke.color.argb)
        assertEquals("a pen's line is as it was", pen, dark[1])
        assertEquals(0xDE76FF03.toInt(), (dark[2] as PageAnnotation.Highlight).color.argb)
        assertEquals(note, dark[3])
    }

    @Test
    fun theLineUnderThePenSwellsByTheRuleTheKeptLineSwellsBy() {
        val fountain = swellOf(Pens())
        val kept = Pens().pen(across, listOf(0f, 1f))
        assertEquals(kept.widths[0] / kept.widthOfPage, fountain.lightest, 0.0001f)
        assertEquals(kept.widths[1] / kept.widthOfPage, fountain.hardest, 0.0001f)
        assertTrue("$fountain", fountain.lightest < 1f && fountain.hardest > 1f)

        val ballpoint = Pens(penType = PenKind.BALLPOINT)
        assertEquals("a pen of one width does not swell", Swell.NONE, swellOf(ballpoint))
        val swelling = swellOf(ballpoint.with(PenKind.BALLPOINT, PenLine.VARIABLE))
        assertTrue("a ballpoint set to vary swells: $swelling", swelling.lightest < 1f && swelling.hardest > 1f)
        assertTrue(swelling.hardest < fountain.hardest)
        assertEquals(Swell.NONE, swellOf(Pens(penType = PenKind.CALLIGRAPHY)))
        assertEquals(16, Pens().nibOf(PenKind.PEN).size)
        assertEquals(Nib(InkColor(0xFF1A1A1A.toInt()), 16), Pens().nibOf(PenKind.PEN))
    }

    @Test
    fun theSurfaceDrawsOnlyThePensItCanDrawAsTheyAreKept() {
        assertTrue("a fountain pen", drawnAsKeptBySurface(Pens()))
        assertTrue(drawnAsKeptBySurface(Pens(penType = PenKind.BRUSH)))
        assertTrue(drawnAsKeptBySurface(Pens(penType = PenKind.BALLPOINT)))
        assertFalse("a broad nib is wide by the way it goes", drawnAsKeptBySurface(Pens(penType = PenKind.CALLIGRAPHY)))
        val dashed = Pens(penType = PenKind.BALLPOINT).with(PenKind.BALLPOINT, PenLine.DASHED)
        assertFalse("a line of dashes is broken", drawnAsKeptBySurface(dashed))
        assertFalse(drawnAsKeptBySurface(Pens(penType = PenKind.PENCIL).with(PenKind.PENCIL, PenLine.DOTTED)))
    }

    private companion object {
        const val SIDE = 100
    }
}
