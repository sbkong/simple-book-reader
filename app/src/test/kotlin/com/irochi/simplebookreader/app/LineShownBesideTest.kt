package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.engine.ink.DrawnStroke
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.DrawnLine
import com.irochi.simplebookreader.app.annotate.WetInk
import com.irochi.simplebookreader.app.annotate.growingLine
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** With two pages side by side, a line carried onto the other page shows there while it is still being drawn. */
@Config(qualifiers = "w1280dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class LineShownBesideTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val layouts = InMemoryReadingLayouts()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(4), 1L)
    private var desk: AnnotationDesk? = null
    private lateinit var screen: View
    private var clock = 0L
    private val left = PageIndex(0)
    private val right = PageIndex(1)

    /** Stands in for the low-latency surfaces: where each lies, how wide it is, and how it reports a line. */
    private class Surface(val left: Float, val width: Int, val report: (DrawnLine) -> Unit)

    private val pages = FakePages()
    private val pens = InMemoryPens()
    private val surfaces = mutableMapOf<Int, Surface>()
    private var wetInk: WetInk? = null
    private var made = 0

    private fun useLowLatencySurfaces() {
        wetInk = { _, modifier, onStroke ->
            val id = remember { made++ }
            val placed = modifier.onGloballyPositioned {
                surfaces[id] = Surface(it.positionInRoot().x, it.size.width, onStroke)
            }
            Box(placed)
        }
    }

    private fun show() {
        runBlocking { library.add(book) }
        layouts.layouts[book.id] = ReadingLayout(ViewMode.Spread(coverAlone = false), PageTurnDirection.LEFT_TO_RIGHT)
        val storage = ReaderStorage(library, InMemoryReadingPositions(), layouts, InMemoryBookmarks())
        val viewModel = ReaderViewModel(book.id, storage)
        val tools = ReaderTools(
            openPages = { pages },
            onExport = { },
            deskFor = { opened, file ->
                val scope = CoroutineScope(Dispatchers.Unconfined)
                AnnotationDesk(opened.id, InMemoryJournal(), file, scope, pens).also { desk = it }
            },
            wetInk = wetInk,
        )
        compose.setContent {
            screen = LocalView.current
            ReaderScreen(viewModel, tools, onClose = {})
        }
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()
    }

    private fun kept() = checkNotNull(desk).state.value.drafts.pending.size

    /** A spot on a page, given as fractions of the page's picture, in the screen's pixels. */
    private fun on(page: PageIndex, x: Float, y: Float): Offset {
        val bounds = compose.onNodeWithTag(ReaderTags.pageImage(page)).fetchSemanticsNode().boundsInRoot
        return Offset(bounds.left + bounds.width * x, bounds.top + bounds.height * y)
    }

    private fun send(action: Int, at: Offset) {
        clock += 10
        val event = MotionEvent.obtain(0L, clock, action, at.x, at.y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        compose.runOnUiThread { screen.dispatchTouchEvent(event) }
    }

    /** A finger lands on the left page and is carried over the fold onto the right page, where it stays down. */
    private fun carryOntoTheRightPage() {
        send(MotionEvent.ACTION_DOWN, on(left, 0.5f, 0.4f))
        send(MotionEvent.ACTION_MOVE, on(left, 0.8f, 0.4f))
        send(MotionEvent.ACTION_MOVE, on(right, 0.3f, 0.4f))
        send(MotionEvent.ACTION_MOVE, on(right, 0.6f, 0.4f))
        compose.waitForIdle()
    }

    /** The dots of the right page in a band about the height the line runs at, row after row. */
    private fun bandOfTheRightPage(): List<Int> {
        val picture = compose.onNodeWithTag(ReaderTags.pageImage(right)).captureToImage().asAndroidBitmap()
        val y = (picture.height * 0.4f).toInt()
        return (-2..2).flatMap { row -> (0 until picture.width).map { x -> picture.getPixel(x, y + row) } }
    }

    /** How many columns of the band between two fractions of the page's width are not as they are in [clean]. */
    private fun changed(clean: List<Int>, now: List<Int>, fromX: Float, toX: Float): Int {
        val width = clean.size / ROWS
        val across = (width * fromX).toInt() until (width * toX).toInt()
        return across.count { x -> (0 until ROWS).any { row -> clean[row * width + x] != now[row * width + x] } }
    }

    @Test
    fun theLineShowsOnTheOtherPageBeforeTheFingerLifts() {
        show()
        val clean = bandOfTheRightPage()

        carryOntoTheRightPage()

        assertEquals("nothing is kept yet", 0, kept())
        val drawn = bandOfTheRightPage()
        val shown = changed(clean, drawn, 0.05f, 0.55f)
        assertTrue("the line runs from the fold to the finger: $shown dots", shown > 20)
        assertEquals("and no further than the finger", 0, changed(clean, drawn, 0.7f, 0.95f))
    }

    @Test
    fun onceTheFingerLiftsTheLineIsKeptAndStillShown() {
        show()
        val clean = bandOfTheRightPage()
        carryOntoTheRightPage()

        send(MotionEvent.ACTION_UP, on(right, 0.6f, 0.4f))
        compose.waitForIdle()

        assertEquals("one line on each page", 2, kept())
        val after = changed(clean, bandOfTheRightPage(), 0.05f, 0.55f)
        assertTrue("it is still there: $after dots", after > 20)
    }

    @Test
    fun aHighlighterStrokeFittedToTheTextIsOneThicknessOnBothPagesAndOneUndoTakesItBackWhole() {
        pens.kept.value = Pens(more = MoreTools(fitText = setOf(LineFamily.MARKER)))
        // Text lies under the stroke on the first page only, whose shape alone is known.
        pages.textBoxes = listOf(ContentBounds(0.1f, 0.38f, 0.9f, 0.42f))
        pages.shapes = listOf(1.4f)
        show()
        compose.runOnIdle { checkNotNull(desk).pick(Tool.HIGHLIGHTER) }
        compose.waitForIdle()

        carryOntoTheRightPage()
        send(MotionEvent.ACTION_UP, on(right, 0.6f, 0.4f))
        compose.waitForIdle()

        val drawn = checkNotNull(desk).state.value.drafts.pending.filterIsInstance<PageAnnotation.Ink>()
        assertEquals("a stretch on each page", listOf(left, right), drawn.map { it.page })
        val widths = drawn.map { it.stroke.widthOfPage }
        assertEquals("as thick as the text makes it", 0.04f * 1.4f * 1.15f, widths.first(), 0.0001f)
        assertEquals("and the same on the page where no text was found", widths.first(), widths.last(), 0.0001f)

        compose.runOnIdle { checkNotNull(desk).undo() }
        compose.waitForIdle()
        assertEquals("one undo takes the whole stroke back", 0, kept())
    }

    @Test
    fun theEraserTakesAStrokeWholeOnBothPagesAndOneUndoBringsItBackWhole() {
        show()
        carryOntoTheRightPage()
        send(MotionEvent.ACTION_UP, on(right, 0.6f, 0.4f))
        compose.waitForIdle()
        val drawn = checkNotNull(desk).state.value.drafts.pending.filterIsInstance<PageAnnotation.Ink>()
        assertEquals(2, drawn.size)
        assertTrue("both stretches bear the stroke's name", drawn.first().stroke.whole != null)
        assertEquals(drawn.first().stroke.whole, drawn.last().stroke.whole)

        val onTheLeftStretch = drawn.first().stroke.points.first()
        compose.runOnIdle { checkNotNull(desk).eraseAt(left, onTheLeftStretch, pageAspect = 0.7f) }
        compose.waitForIdle()
        assertEquals("the stretch on the other page went with it", 0, kept())

        compose.runOnIdle { checkNotNull(desk).undo() }
        compose.waitForIdle()
        assertEquals("one undo brings the whole stroke back", 2, kept())
    }

    @Test
    fun aLineCalledOffLeavesNothingOnTheOtherPage() {
        show()
        val clean = bandOfTheRightPage()
        carryOntoTheRightPage()

        send(MotionEvent.ACTION_CANCEL, on(right, 0.6f, 0.4f))
        compose.waitForIdle()

        assertEquals(0, kept())
        assertEquals("the other page is clean again", 0, changed(clean, bandOfTheRightPage(), 0.05f, 0.95f))
    }

    @Test
    fun aLineTheLowLatencySurfaceSaysIsGrowingShowsOnTheOtherPageUntilItIsKeptOrComesToNothing() {
        useLowLatencySurfaces()
        show()
        val clean = bandOfTheRightPage()
        val surface = surfaces.values.minBy { it.left }
        val height = bandHeight()
        // From the middle of the left page to the middle of the right one, in the left surface's own pixels.
        val spots = listOf(Offset(surface.width * 0.5f, height), Offset(surface.width * 1.5f, height))

        compose.runOnIdle { surface.report(DrawnLine(spots, lifted = false)) }
        compose.waitForIdle()
        assertEquals("nothing is kept yet", 0, kept())
        val growing = changed(clean, bandOfTheRightPage(), 0.05f, 0.45f)
        assertTrue("the line shows on the right page while it grows: $growing dots", growing > 20)

        compose.runOnIdle { surface.report(DrawnLine(emptyList(), lifted = false)) }
        compose.waitForIdle()
        assertEquals("a line that came to nothing is gone", 0, changed(clean, bandOfTheRightPage(), 0.05f, 0.95f))

        compose.runOnIdle {
            surface.report(DrawnLine(spots, lifted = false))
            surface.report(DrawnLine(spots))
        }
        compose.waitForIdle()
        assertEquals("the finished line is kept on both pages", 2, kept())
    }

    @Test
    fun aGrowingLineIsAsThickOnTheOtherPageAsTheLineThatIsKeptThere() {
        useLowLatencySurfaces()
        show()
        val clean = bandOfTheRightPage()
        val surface = surfaces.values.minBy { it.left }
        val height = bandHeight()
        val spots = listOf(Offset(surface.width * 0.5f, height), Offset(surface.width * 1.5f, height))
        val light = listOf(0.1f, 0.1f)

        compose.runOnIdle { surface.report(DrawnLine(spots, light, lifted = false)) }
        compose.waitForIdle()
        val growing = changed(clean, bandOfTheRightPage(), 0.05f, 0.45f)

        compose.runOnIdle { surface.report(DrawnLine(spots, light)) }
        compose.waitForIdle()
        val kept = changed(clean, bandOfTheRightPage(), 0.05f, 0.45f)

        assertTrue("growing $growing dots, kept $kept", growing > 0 && kept > 0)
        assertTrue("as thick while it grows ($growing dots) as once kept ($kept)", growing <= kept * 1.2f)
    }

    @Test
    fun whatASurfaceTellsOfALineStillBeingDrawnIsNotALineThatHasLifted() {
        val spots = listOf(Offset(1f, 2f), Offset(3f, 4f))
        assertEquals(spots, growingLine(spots).spots)
        assertTrue(!growingLine(spots).lifted)
        val pressed = listOf(0.3f, 0.7f)
        val told = growingOf(DrawnStroke(spots, pressed))
        assertEquals(spots, told.spots)
        assertEquals(pressed, told.pressures)
        assertTrue(!told.lifted && growingOf(null).spots.isEmpty())
        assertEquals("how hard the pen pressed goes with it", pressed, growingLine(spots, pressed).pressures)
        assertTrue("a line that came to nothing has no spots", growingLine(null).spots.isEmpty())
        assertTrue(DrawnLine(spots).lifted)
    }

    /** The height the band is taken at, in a page's own pixels. */
    private fun bandHeight(): Float =
        compose.onNodeWithTag(ReaderTags.pageImage(right)).fetchSemanticsNode().boundsInRoot.height * 0.4f

    private companion object {
        const val ROWS = 5
    }
}
