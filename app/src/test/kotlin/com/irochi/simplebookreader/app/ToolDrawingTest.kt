package com.irochi.simplebookreader.app

import androidx.compose.ui.unit.Density
import com.irochi.simplebookreader.app.annotate.pointerPicture
import androidx.compose.ui.graphics.luminance
import com.irochi.simplebookreader.app.annotate.glyphOf
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Glyph
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.ToolGlyph
import com.irochi.simplebookreader.app.annotate.art
import com.irochi.simplebookreader.app.annotate.drawPen
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.TapePattern
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The tool box's pictures and what the selection tool shows are really drawn, and their pixels looked at. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class ToolDrawingTest {
    @get:Rule
    val compose = createComposeRule()

    private val page = PageIndex(0)
    private val pens = InMemoryPens()
    private val desk = AnnotationDesk(
        BookId("b1"), InMemoryJournal(), FakeAnnotationFile(), CoroutineScope(Dispatchers.Unconfined), pens,
    )
    private val nothing = object : InkActions {
        override fun drew(annotation: PageAnnotation) = Unit

        override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) = Unit

        override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) = Unit

        override fun askNote(page: PageIndex, at: PagePoint) = Unit
    }

    private fun line(y: Float) = PageAnnotation.Ink(
        page,
        Stroke(listOf(PagePoint(0.3f, y), PagePoint(0.5f, y)), InkColor(0xFFD32F2F.toInt()), 0.02f, PenKind.PEN),
    )

    /** Where in the picture the colour is one that is [wanted]: across and down, in pixels. */
    private fun pixels(picture: Bitmap, wanted: (Int) -> Boolean): List<Pair<Int, Int>> =
        (0 until picture.height).flatMap { y ->
            (0 until picture.width).filter { x -> wanted(picture.getPixel(x, y)) }.map { it to y }
        }

    private fun red(color: Int) = android.graphics.Color.red(color)

    private fun green(color: Int) = android.graphics.Color.green(color)

    private fun blue(color: Int) = android.graphics.Color.blue(color)

    private fun isRed(color: Int) = red(color) > 180 && green(color) < 90 && blue(color) < 90

    private fun isBoxBlue(color: Int) = blue(color) > 170 && red(color) < 90 && green(color) in 80..170

    private fun isInk(color: Int) = red(color) < 120 && green(color) < 120

    private fun isOrange(color: Int) = red(color) > 200 && green(color) in 90..160 && blue(color) < 60

    @Test
    fun everyPictureOnTheToolBoxDrawsSomethingAndATapeShowsItsColour() {
        val onButtons = Glyph.entries
        compose.setContent {
            Column {
                // A few to a row, so that every one of them is on the screen.
                onButtons.chunked(8).forEach { some ->
                    Row {
                        some.forEach { glyph ->
                            Box(Modifier.size(26.dp).background(Color.White).testTag("glyph-$glyph")) {
                                ToolGlyph(glyph, Color(0xFFF57C00))
                            }
                        }
                    }
                }
            }
        }

        onButtons.forEach { glyph ->
            val picture = compose.onNodeWithTag("glyph-$glyph").captureToImage().asAndroidBitmap()

            val marked = pixels(picture) { isInk(it) || isOrange(it) }
            assertTrue("$glyph draws something", marked.size > 8)
            assertTrue("$glyph stays in its 24 dp square", marked.all { (x, y) -> x <= 24 && y <= 24 })
        }
    }

    @Test
    fun theTapesPictureIsAnOutlineLikeTheOtherToolsAndNotFilled() {
        compose.setContent {
            Box(Modifier.size(48.dp).background(Color.White).testTag("tape")) {
                ToolGlyph(Glyph.TAPE, Color(0xFFF57C00), tint = Color.Black)
            }
        }

        val picture = compose.onNodeWithTag("tape").captureToImage().asAndroidBitmap()

        assertEquals("nothing is filled with the tape's colour", 0, pixels(picture, ::isOrange).size)
        val dark = pixels(picture) { Color(it).luminance() < 0.3f }
        assertTrue("its outline is drawn: ${dark.size} dots", dark.size > 40)
    }

    @Test
    fun thePointerUnderAHoveringPenIsTheToolsOwnPictureDrawnSmallInGrey() {
        val density = Density(2f)
        val eraser = pointerPicture(Glyph.ERASER, density).asAndroidBitmap()
        val loop = pointerPicture(Glyph.SELECT, density).asAndroidBitmap()

        assertEquals("22 dp across", 44, eraser.width)
        assertEquals(44, eraser.height)
        val grey = pixels(eraser) { Color(it).alpha > 0.5f }
        assertTrue("the eraser is drawn: ${grey.size} dots", grey.size > 60)
        assertEquals("on nothing: its corner is clear", 0f, Color(eraser.getPixel(0, 0)).alpha)
        assertTrue("the loop is another picture", pixels(loop) { Color(it).alpha > 0.5f } != grey)
    }

    @Test
    fun theToolBoxShowsEachToolAsItIsSetInItsPanel() {
        assertEquals(Glyph.FOUNTAIN, glyphOf(Tool.PEN, Pens()))
        assertEquals(Glyph.PEN, glyphOf(Tool.PEN, Pens(penType = PenKind.BALLPOINT)))
        assertEquals(Glyph.PENCIL, glyphOf(Tool.PEN, Pens(penType = PenKind.PENCIL)))
        assertEquals(Glyph.BRUSH, glyphOf(Tool.PEN, Pens(penType = PenKind.BRUSH)))
        assertEquals(Glyph.CALLIGRAPHY, glyphOf(Tool.PEN, Pens(penType = PenKind.CALLIGRAPHY)))
        assertEquals(Glyph.HIGHLIGHTER, glyphOf(Tool.HIGHLIGHTER, Pens()))
        assertEquals(Glyph.MARKER, glyphOf(Tool.HIGHLIGHTER, Pens(markerType = PenKind.MARKER)))
        assertEquals(Glyph.ERASER, glyphOf(Tool.ERASER, Pens()))
        assertEquals("the eraser has one picture", Glyph.ERASER, glyphOf(Tool.ERASER, Pens(eraserCuts = true)))
        assertEquals("a free loop", Glyph.SELECT, glyphOf(Tool.SELECT, Pens()))
        assertEquals("a frame", Glyph.SELECT_BOX, glyphOf(Tool.SELECT, Pens(more = MoreTools(boxSelect = true))))
        assertEquals(Glyph.NOTE, glyphOf(Tool.NOTE, Pens()))
        assertEquals(Glyph.TAPE, glyphOf(Tool.TAPE, Pens()))
    }

    /** Shows one page 300 x 300 with the selection tool in hand; the desk decides what is picked. */
    private fun showPage() {
        desk.pick(Tool.SELECT)
        compose.setContent {
            val state by desk.state.collectAsState()
            Box(Modifier.size(SIDE.dp).background(Color.White).testTag("paper")) {
                val ink = InkLayer(state, nothing, selecting = desk.selecting, touchUps = desk.touchUps)
                PageInk(page, ContentBounds.WHOLE_PAGE, ink, Modifier.matchParentSize())
            }
        }
    }

    private fun paper() = compose.onNodeWithTag("paper").captureToImage().asAndroidBitmap()

    @Test
    fun whatIsPickedIsDrawnWithABoxAroundItAndWhatIsNotPickedIsDrawnAsEver() {
        desk.drew(line(0.3f))
        desk.drew(line(0.7f))
        showPage()
        assertEquals("nothing is picked yet", 0, pixels(paper(), ::isBoxBlue).size)

        desk.selecting.selectAll(listOf(page))
        compose.waitForIdle()

        val picture = paper()
        val red = pixels(picture, ::isRed)
        assertTrue("both lines are still drawn", red.any { it.second < 110 } && red.any { it.second > 190 })
        val box = pixels(picture, ::isBoxBlue)
        assertTrue("a box is drawn round them", box.size > 30)
        val across = box.minOf { it.first } to box.maxOf { it.first }
        assertTrue("the box runs from the lines' left ends to their right ends: $across", across.first in 75..95)
        assertTrue("$across", across.second in 145..165)
    }

    @Test
    fun whatIsPickedFollowsTheFingerWhileItIsDraggedAndTheFilesOwnLinesFollowToo() {
        desk.drew(line(0.4f))
        desk.drew(line(0.6f))
        showPage()
        desk.selecting.selectAll(listOf(page))
        compose.waitForIdle()

        // Taken hold of in the middle of the box, well away from its corners.
        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput {
            down(Offset(120f, 150f))
            moveTo(Offset(120f, 200f))
            moveTo(Offset(120f, 250f))
        }
        compose.waitForIdle()

        val heights = pixels(paper(), ::isRed).map { it.second }.distinct()
        assertTrue("the lines are drawn where the finger has taken them: $heights", heights.all { it > 205 })
        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput { up() }
    }

    @Test
    fun whatIsPickedGrowsUnderTheFingerWhileACornerIsDragged() {
        desk.drew(line(0.4f))
        desk.drew(line(0.5f))
        showPage()
        desk.selecting.selectAll(listOf(page))
        compose.waitForIdle()
        val before = pixels(paper(), ::isRed).maxOf { it.first }

        // The lines run from 90 to 150 across, at 120 and 150 down: the corner taken is the lower right one.
        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput {
            down(Offset(150f, 150f))
            moveTo(Offset(200f, 175f))
            moveTo(Offset(240f, 195f))
        }
        compose.waitForIdle()

        val during = pixels(paper(), ::isRed).maxOf { it.first }
        assertTrue("it reaches further right while it is being made larger: $before then $during", during > before + 60)
        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput { up() }
    }

    @Test
    fun theLoopBeingDrawnIsShownAsARectangleWhenThatIsHowTheReaderSelects() {
        pens.kept.value = Pens(more = MoreTools(boxSelect = true))
        showPage()

        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput {
            down(Offset(60f, 60f))
            moveTo(Offset(150f, 135f))
            moveTo(Offset(225f, 210f))
        }
        compose.waitForIdle()

        val loop = pixels(paper(), ::isBoxBlue)
        assertTrue(loop.size > 30)
        val across = loop.minOf { it.first } to loop.maxOf { it.first }
        assertTrue("$across", across.first in 52..68 && across.second in 217..233)
        assertTrue("its sides are straight: there is blue along the top", loop.count { it.second in 56..64 } > 20)
        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput { up() }
    }

    @Test
    fun everyKindOfPenHasAPictureThatShowsItsColour() {
        compose.setContent {
            Row {
                PenKind.entries.forEach { kind ->
                    Box(Modifier.size(36.dp, 79.dp).background(Color.White).testTag("pen-$kind")) {
                        Canvas(Modifier.matchParentSize()) { drawPen(kind.art, Color(0xFFF57C00), filled = 1f) }
                    }
                }
            }
        }

        PenKind.entries.forEach { kind ->
            val picture = compose.onNodeWithTag("pen-$kind").captureToImage().asAndroidBitmap()
            assertTrue("$kind shows the colour it is set to", pixels(picture, ::isOrange).size > 10)
        }
    }

    /** Shows a page 300 x 300 with these lines on it, as the page shows them while reading. */
    private fun pageWith(vararg lines: Stroke): Bitmap {
        lines.forEach { desk.drew(PageAnnotation.Ink(page, it)) }
        compose.setContent {
            val state by desk.state.collectAsState()
            Box(Modifier.size(SIDE.dp).background(Color.White).testTag("paper")) {
                PageInk(page, ContentBounds.WHOLE_PAGE, InkLayer(state, nothing), Modifier.matchParentSize())
            }
        }
        return paper()
    }

    private fun across(y: Float, kind: PenKind, pattern: TapePattern? = null, color: Int = 0xFFD32F2F.toInt()) =
        Stroke(listOf(PagePoint(0.1f, y), PagePoint(0.9f, y)), InkColor(color), 0.1f, kind, pattern = pattern)

    @Test
    fun everyTapePatternIsPrintedOnItsGround() {
        val tapes = TapePattern.entries.mapIndexed { row, pattern ->
            Stroke(
                listOf(PagePoint(0.05f, 0.06f + row * 0.105f), PagePoint(0.95f, 0.06f + row * 0.105f)),
                InkColor(pattern.ground),
                0.09f,
                PenKind.TAPE,
                pattern = pattern,
            )
        }

        val picture = pageWith(*tapes.toTypedArray())

        fun near(color: Int, wanted: Int) =
            kotlin.math.abs(red(color) - red(wanted)) < 30 && kotlin.math.abs(green(color) - green(wanted)) < 30 &&
                kotlin.math.abs(blue(color) - blue(wanted)) < 30
        TapePattern.entries.forEachIndexed { row, pattern ->
            val band = pixels(picture) { true }.filter { it.second in (row * 31 + 8)..(row * 31 + 28) }
            val colors = band.map { picture.getPixel(it.first, it.second) }
            assertTrue("$pattern has its ground", colors.count { near(it, pattern.ground) } > 300)
            assertTrue("$pattern has its marks", colors.count { near(it, pattern.marks) } > 15)
        }
    }

    @Test
    fun aTapeTurnedOverLetsThePaperShowAndAPlainTapeCoversInItsColour() {
        val covering = pageWith(across(0.3f, PenKind.TAPE))
        assertTrue(pixels(covering, ::isRed).size > 2000)

        desk.touchUps.flipTapeAt(page, PagePoint(0.5f, 0.3f), pageAspect = 1f)
        compose.waitForIdle()

        val shown = paper()
        assertEquals("no solid red is left", 0, pixels(shown, ::isRed).size)
        val pale = pixels(shown) { red(it) > 200 && green(it) in 150..245 }
        assertTrue("a pale trace and an edge remain", pale.size > 500)
    }

    @Test
    fun aHighlighterWithAFlatTipEndsSquarelyAndAMarkerEndsRound() {
        val picture = pageWith(across(0.3f, PenKind.HIGHLIGHTER), across(0.7f, PenKind.MARKER))

        val flat = pixels(picture, ::isRed).filter { it.second < 150 }
        val round = pixels(picture, ::isRed).filter { it.second > 150 }
        assertTrue("the flat tip stops where the line stops: ${flat.minOf { it.first }}", flat.minOf { it.first } >= 29)
        val roundFrom = round.minOf { it.first }
        assertTrue("the round one runs on by half its width: $roundFrom", roundFrom < 22)
    }

    @Test
    fun aCalligraphyLineIsBroadGoingDownToTheRightAndFineGoingUp() {
        val red = InkColor(0xFFD32F2F.toInt())
        val down = Stroke(listOf(PagePoint(0.1f, 0.1f), PagePoint(0.4f, 0.4f)), red, 0.06f, PenKind.CALLIGRAPHY)
        val up = Stroke(listOf(PagePoint(0.6f, 0.4f), PagePoint(0.9f, 0.1f)), red, 0.06f, PenKind.CALLIGRAPHY)

        val picture = pageWith(down, up)

        val broad = pixels(picture, ::isRed).count { it.first < 150 }
        val fine = pixels(picture, ::isRed).count { it.first > 150 }
        assertTrue("$broad against $fine", broad > fine * 3)
    }

    private companion object {
        const val SIDE = 300
    }
}
