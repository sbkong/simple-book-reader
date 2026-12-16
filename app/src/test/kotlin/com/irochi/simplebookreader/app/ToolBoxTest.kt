package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.BoxClearance
import com.irochi.simplebookreader.app.annotate.Around
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.Glyph
import com.irochi.simplebookreader.app.annotate.MORE
import com.irochi.simplebookreader.app.annotate.PagePlacement
import com.irochi.simplebookreader.app.annotate.Selection
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.accentOf
import com.irochi.simplebookreader.app.annotate.art
import com.irochi.simplebookreader.app.annotate.colorAt
import com.irochi.simplebookreader.app.annotate.glyph
import com.irochi.simplebookreader.app.annotate.glyphStrokes
import com.irochi.simplebookreader.app.annotate.penHas
import com.irochi.simplebookreader.app.annotate.placeBeside
import com.irochi.simplebookreader.app.annotate.placesFor
import com.irochi.simplebookreader.app.annotate.quickChanged
import com.irochi.simplebookreader.app.annotate.quickSized
import com.irochi.simplebookreader.app.annotate.shownOn
import com.irochi.simplebookreader.app.annotate.sideAfterDrop
import com.irochi.simplebookreader.app.annotate.stepped
import com.irochi.simplebookreader.app.annotate.swatchAt
import com.irochi.simplebookreader.app.annotate.toolAfterTouch
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.app.reader.fitsText
import com.irochi.simplebookreader.app.reader.fittedToText
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.annotation.Drafts
import com.irochi.simplebookreader.domain.annotation.Erasable
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Palettes
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.TapePattern
import com.irochi.simplebookreader.domain.annotation.covers
import com.irochi.simplebookreader.domain.annotation.solid
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The tool box: taking tools, setting them, moving the box, and the tools that came with it. */
@RunWith(RobolectricTestRunner::class)
class ToolBoxTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
    private val storage =
        ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
    private val pens = InMemoryPens()
    private val page = PageIndex(0)
    private var made: AnnotationDesk? = null
    private val desk get() = checkNotNull(made)
    private val tools = ReaderTools(
        openPages = { FakePages() },
        onExport = { },
        deskFor = { book, file ->
            val scope = CoroutineScope(Dispatchers.Unconfined)
            AnnotationDesk(book.id, InMemoryJournal(), file, scope, pens).also { made = it }
        },
    )

    private fun show(annotating: Boolean = true) {
        runBlocking { library.add(book) }
        val viewModel = ReaderViewModel(book.id, storage)
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.waitForIdle()
        if (annotating) touch(AnnotateTags.TOGGLE, scroll = false)
    }

    private fun touch(tag: String, scroll: Boolean = true) {
        val node = compose.onNodeWithTag(tag)
        if (scroll) node.performScrollTo()
        node.performClick()
        compose.waitForIdle()
    }

    private fun state() = desk.state.value

    private fun drawn() = state().drafts.pending

    private fun strokeOf(annotation: PageAnnotation) = (annotation as PageAnnotation.Ink).stroke

    private fun line(y: Float, from: Float = 0.2f, to: Float = 0.4f) =
        PageAnnotation.Ink(
            page,
            Stroke(listOf(PagePoint(from, y), PagePoint(to, y)), InkColor(-16777216), 0.004f, PenKind.PEN),
        )

    private fun firstPage() = compose.onNodeWithTag(ReaderTags.pageImage(page))

    /** Drags a finger across the first page's picture; positions are fractions of the picture. */
    private fun drag(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        firstPage().performTouchInput {
            swipe(Offset(width * fromX, height * fromY), Offset(width * toX, height * toY))
        }
        compose.waitForIdle()
    }

    private fun tapPage(x: Float, y: Float) {
        firstPage().performTouchInput { click(Offset(width * x, height * y)) }
        compose.waitForIdle()
    }

    @Test
    fun theModeButtonShowsAnOpenBookWhileReadingAndAPencilWhileAnnotating() {
        show(annotating = false)
        val reading = context.getString(R.string.mode_reading)
        val annotating = context.getString(R.string.mode_annotating)
        compose.onNodeWithContentDescription(reading).assertIsDisplayed()
        compose.onNodeWithContentDescription(annotating).assertDoesNotExist()

        touch(AnnotateTags.TOGGLE, scroll = false)
        compose.onNodeWithContentDescription(annotating).assertIsDisplayed()
        compose.onNodeWithContentDescription(reading).assertDoesNotExist()
        compose.onNodeWithTag(AnnotateTags.TOOL_BOX).assertIsDisplayed()

        touch(AnnotateTags.TOGGLE, scroll = false)
        compose.onNodeWithContentDescription(reading).assertIsDisplayed()
        compose.onNodeWithTag(AnnotateTags.TOOL_BOX).assertDoesNotExist()
    }

    @Test
    fun touchingAToolTakesItAndTouchingItAgainShowsWhatCanBeSetForIt() {
        show()
        assertEquals(Tool.PEN, state().tool)

        touch(AnnotateTags.tool(Tool.HIGHLIGHTER))
        assertEquals(Tool.HIGHLIGHTER, state().tool)
        compose.onNodeWithTag(AnnotateTags.STRAIGHT).assertDoesNotExist()

        touch(AnnotateTags.tool(Tool.HIGHLIGHTER))
        assertEquals("the tool stays in hand", Tool.HIGHLIGHTER, state().tool)
        compose.onNodeWithTag(AnnotateTags.STRAIGHT).assertIsDisplayed()

        touch(AnnotateTags.STRAIGHT)
        assertEquals(setOf(LineFamily.MARKER), pens.kept.value.more.straight)
    }

    /** On a screen with room for the whole picker, so that its grid can be touched. */
    @Config(qualifiers = "w800dp-h1200dp")
    @Test
    fun aQuickColourTakesThePenInThatColourAndTouchedAgainCanItselfBeChanged() {
        show()
        touch(AnnotateTags.tool(Tool.ERASER))
        val quick = pens.kept.value.more.quick

        touch(AnnotateTags.quick(1))
        assertEquals(Tool.PEN, state().tool)
        assertEquals(quick[1], pens.kept.value.nibOf(PenKind.PEN).color)
        compose.onNodeWithTag(AnnotateTags.PICKER).assertDoesNotExist()

        touch(AnnotateTags.quick(1))
        compose.onNodeWithTag(AnnotateTags.PICKER).assertIsDisplayed()
        compose.onNodeWithTag(AnnotateTags.PICKER_GRID).performTouchInput {
            down(center)
            up()
        }
        compose.onNodeWithTag(AnnotateTags.PICKER_DONE).performClick()
        compose.waitForIdle()

        val picked = InkColor(0xFF00FF80.toInt())
        assertEquals(listOf(quick[0], picked, quick[2]), pens.kept.value.more.quick)
        assertEquals("the pen takes the new colour too", picked, pens.kept.value.nibOf(PenKind.PEN).color)
        assertEquals(listOf(picked), pens.kept.value.more.recent)
    }

    @Test
    fun theQuickSizeTakesThePenAtThatSizeAndTouchedAgainCanItselfBeChanged() {
        show()
        touch(AnnotateTags.tool(Tool.ERASER))

        touch(AnnotateTags.QUICK_SIZE)
        assertEquals(Tool.PEN, state().tool)
        assertEquals(12, pens.kept.value.nibOf(PenKind.PEN).size)
        compose.onNodeWithTag(AnnotateTags.SIZE).assertDoesNotExist()

        touch(AnnotateTags.QUICK_SIZE)
        touch(AnnotateTags.SIZE + MORE)
        assertEquals(13, pens.kept.value.more.quickSize)
        assertEquals(13, pens.kept.value.nibOf(PenKind.PEN).size)
    }

    @Test
    fun theShapeButtonTurnsNeatShapesOnAndOff() {
        show()

        touch(AnnotateTags.SHAPES)
        assertTrue(pens.kept.value.more.shapes)

        touch(AnnotateTags.SHAPES)
        assertFalse(pens.kept.value.more.shapes)
    }

    @Test
    fun withNeatShapesOnALineDrawnNearlyStraightIsKeptAsAStraightLine() {
        pens.kept.value = Pens(more = MoreTools(shapes = true))
        show()

        drag(0.2f, 0.3f, 0.8f, 0.5f)

        assertEquals(2, strokeOf(drawn().single()).points.size)
    }

    @Test
    fun theBarForWhatIsPickedStandsJustAboveItAndNotOverTheTopOfThePage() {
        show()
        desk.drew(line(0.8f))
        desk.drew(line(0.9f))
        touch(AnnotateTags.tool(Tool.SELECT))
        touch(AnnotateTags.tool(Tool.SELECT))
        touch(AnnotateTags.SELECT_ALL)
        compose.waitForIdle()

        val bar = compose.onNodeWithTag(AnnotateTags.SELECTION_BAR).fetchSemanticsNode().boundsInRoot
        val paper = firstPage().fetchSemanticsNode().boundsInRoot
        val topOfPicked = paper.top + paper.height * 0.8f
        assertTrue("above what is picked: $bar, picked from $topOfPicked", bar.bottom <= topOfPicked + 1f)
        assertTrue("and close to it: $bar", bar.bottom > topOfPicked - paper.height * 0.2f)
    }

    @Test
    fun everyLineOnThePageIsPickedAtOnceAndRecolouredOrRemovedTogether() {
        show()
        desk.drew(line(0.2f))
        desk.drew(line(0.4f))
        touch(AnnotateTags.tool(Tool.SELECT))
        compose.onNodeWithTag(AnnotateTags.SELECTION_BAR).assertDoesNotExist()

        touch(AnnotateTags.tool(Tool.SELECT))
        touch(AnnotateTags.SELECT_ALL)

        assertEquals(2, state().selection?.all?.size)
        compose.onNodeWithTag(AnnotateTags.SELECTION_BAR).assertIsDisplayed()
        compose.onNodeWithTag(AnnotateTags.SELECT_ALL).assertDoesNotExist()

        compose.onNodeWithTag(AnnotateTags.color("FF3B30")).assertDoesNotExist()
        touch(AnnotateTags.STYLE_SELECTION, scroll = false)
        touch(AnnotateTags.color("FF3B30"), scroll = false)
        assertTrue(drawn().all { strokeOf(it).color == InkColor(0xFFFF3B30.toInt()) })
        touch(AnnotateTags.SIZE + MORE, scroll = false)
        assertTrue(drawn().all { strokeOf(it).widthOfPage == 31 * 0.00025f })
        assertEquals("still picked", 2, state().selection?.all?.size)

        touch(AnnotateTags.DELETE, scroll = false)
        assertTrue(drawn().isEmpty())
        compose.onNodeWithTag(AnnotateTags.SELECTION_BAR).assertDoesNotExist()

        touch(AnnotateTags.UNDO)
        assertEquals(2, drawn().size)
    }

    @Test
    fun whatWasCopiedCanBePutDownAgainWhileTheSelectionToolIsInHand() {
        show()
        desk.drew(line(0.2f))
        touch(AnnotateTags.tool(Tool.SELECT))
        desk.selecting.selectAll(listOf(page))
        compose.waitForIdle()

        touch(AnnotateTags.COPY, scroll = false)
        touch(AnnotateTags.PASTE, scroll = false)

        assertEquals(2, drawn().size)
        assertEquals(0.5f, strokeOf(drawn().last()).points.first().y, 0.001f)
    }

    @Test
    fun whatWasCopiedIsOfferedUntilTheReaderLetsGoOfIt() {
        show()
        desk.drew(line(0.2f))
        touch(AnnotateTags.tool(Tool.SELECT))
        desk.selecting.selectAll(listOf(page))
        compose.waitForIdle()
        touch(AnnotateTags.COPY, scroll = false)
        desk.selecting.clear()
        compose.waitForIdle()
        compose.onNodeWithTag(AnnotateTags.PASTE).assertIsDisplayed()

        touch(AnnotateTags.PASTE_AWAY, scroll = false)

        assertTrue(state().clipboard.isEmpty())
        compose.onNodeWithTag(AnnotateTags.PASTE).assertDoesNotExist()
        compose.onNodeWithTag(AnnotateTags.SELECTION_BAR).assertDoesNotExist()
        assertEquals("nothing was put down", 1, drawn().size)
    }

    @Test
    fun withOnlyThePenDrawingAFingerPicksNothingWithTheSelectionTool() {
        pens.kept.value = Pens(penOnly = true, more = MoreTools(boxSelect = true))
        show()
        desk.drew(line(0.5f))
        touch(AnnotateTags.tool(Tool.SELECT))

        drag(0.15f, 0.4f, 0.45f, 0.6f)
        assertNull("a finger is left to read with", state().selection)

        desk.set(pens.kept.value.copy(penOnly = false))
        compose.waitForIdle()
        drag(0.15f, 0.4f, 0.45f, 0.6f)
        assertEquals(1, state().selection?.all?.size)
    }

    @Test
    fun withOnlyThePenDrawingAFingerPinsNoNote() {
        pens.kept.value = Pens(penOnly = true)
        show()
        touch(AnnotateTags.tool(Tool.NOTE))

        tapPage(0.5f, 0.5f)

        compose.onNodeWithTag(AnnotateTags.NOTE_FIELD).assertDoesNotExist()
    }

    @Test
    fun draggingARectangleWithTheSelectionToolPicksTheLinesInsideAndDraggingThemMovesThem() {
        pens.kept.value = Pens(more = MoreTools(boxSelect = true))
        show()
        // Low on the page, clear of the bar that comes up over its top once something is picked.
        desk.drew(line(0.3f))
        desk.drew(line(0.5f))
        desk.drew(line(0.7f))
        touch(AnnotateTags.tool(Tool.SELECT))

        drag(0.1f, 0.45f, 0.6f, 0.8f)
        assertEquals(2, state().selection?.all?.size)

        drag(0.3f, 0.6f, 0.5f, 0.8f)
        val moved = checkNotNull(state().selection).all.map(::strokeOf)
        assertEquals(0.4f, moved[0].points.first().x, 0.03f)
        assertEquals(0.7f, moved[0].points.first().y, 0.03f)
        assertEquals(0.9f, moved[1].points.first().y, 0.03f)
        assertEquals("the line outside stayed", 0.3f, strokeOf(drawn().first()).points.first().y, 0.001f)
    }

    @Test
    fun draggingACornerOfWhatIsPickedMakesItLargerFromTheOppositeCorner() {
        pens.kept.value = Pens(more = MoreTools(boxSelect = true))
        show()
        desk.drew(line(0.5f))
        desk.drew(line(0.7f))
        touch(AnnotateTags.tool(Tool.SELECT))
        drag(0.1f, 0.45f, 0.6f, 0.8f)

        drag(0.4f, 0.7f, 0.6f, 0.9f)

        val grown = checkNotNull(state().selection).all.map(::strokeOf)
        assertEquals(0.2f, grown[0].points.first().x, 0.02f)
        assertEquals(0.5f, grown[0].points.first().y, 0.02f)
        assertEquals(0.6f, grown[1].points.last().x, 0.04f)
        assertEquals(0.9f, grown[1].points.last().y, 0.04f)
        assertEquals(0.008f, grown[0].widthOfPage, 0.001f)
    }

    @Test
    fun aFreeLoopPicksWhatItGoesRoundAndTouchingEmptyPaperLetsGo() {
        show()
        desk.drew(line(0.5f))
        touch(AnnotateTags.tool(Tool.SELECT))

        // Round the line in the middle of the page, clear of the tool box that floats over its top.
        firstPage().performTouchInput {
            down(Offset(width * 0.1f, height * 0.4f))
            moveTo(Offset(width * 0.6f, height * 0.4f))
            moveTo(Offset(width * 0.6f, height * 0.6f))
            moveTo(Offset(width * 0.1f, height * 0.6f))
            up()
        }
        compose.waitForIdle()
        assertEquals(1, state().selection?.all?.size)

        drag(0.7f, 0.7f, 0.9f, 0.8f)
        assertNull(state().selection)
    }

    @Test
    fun theEraserIsSetToTakeOnlyTapesAndCanClearThePageAtOnce() {
        show()
        desk.drew(line(0.2f))
        touch(AnnotateTags.tool(Tool.ERASER))
        touch(AnnotateTags.tool(Tool.ERASER))

        touch(AnnotateTags.erases(Erasable.TAPE.name))
        assertEquals(Erasable.TAPE, pens.kept.value.more.erases)
        touch(AnnotateTags.ERASER_PART)
        assertTrue(pens.kept.value.eraserCuts)

        touch(AnnotateTags.ERASE_PAGE)
        assertTrue(drawn().isEmpty())
    }

    @Test
    fun theTapeToolLaysABandAndATouchWithItTurnsTheBandOver() {
        show()
        touch(AnnotateTags.tool(Tool.TAPE))

        drag(0.2f, 0.5f, 0.8f, 0.5f)
        val band = strokeOf(drawn().single())
        assertEquals(PenKind.TAPE, band.kind)
        assertTrue(band.covers)

        tapPage(0.5f, 0.5f)
        assertFalse(strokeOf(drawn().single()).covers)
        assertEquals("no second band was laid", 1, drawn().size)

        touch(AnnotateTags.tool(Tool.PEN))
        tapPage(0.5f, 0.5f)
        assertTrue("with the pen in hand a touch on the tape turns it over too", strokeOf(drawn().single()).covers)
        assertEquals("and draws no dot", 1, drawn().size)
        tapPage(0.5f, 0.8f)
        assertEquals("away from any tape the pen makes its dot", 2, drawn().size)
    }

    @Test
    fun theTapesCanBeLiftedAndClearedFromTheTapeSettings() {
        show()
        desk.drew(PageAnnotation.Ink(page, Pens().tape(listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f)))))
        touch(AnnotateTags.tool(Tool.TAPE))
        touch(AnnotateTags.tool(Tool.TAPE))

        touch(AnnotateTags.TAPES_LIFTED)
        assertTrue(state().tapesLifted)

        touch(AnnotateTags.TAPES_CLEAR)
        assertTrue(drawn().isEmpty())
    }

    @Test
    fun whileReadingATapOnATapeTurnsItOverAndTheBarsStayAsTheyWere() {
        show(annotating = false)
        desk.drew(PageAnnotation.Ink(page, Pens().tape(listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f)))))
        compose.waitForIdle()

        tapPage(0.5f, 0.5f)

        assertFalse(strokeOf(drawn().single()).covers)
        compose.onNodeWithTag(BookTags.CONTENTS).assertIsDisplayed()

        tapPage(0.5f, 0.5f)
        assertTrue("tapped again it covers again", strokeOf(drawn().single()).covers)
    }

    @Test
    fun theStyleToolGivesTheLineItIsDraggedOverItsColour() {
        pens.kept.value = Pens(more = MoreTools(style = Nib(InkColor(0xFF1447FF.toInt()), 30)))
        show()
        desk.drew(line(0.5f, from = 0.2f, to = 0.8f))
        touch(AnnotateTags.tool(Tool.STYLE))

        drag(0.3f, 0.5f, 0.7f, 0.5f)

        assertEquals(InkColor(0xFF1447FF.toInt()), strokeOf(drawn().single()).color)
    }

    @Test
    fun theToolBoxHeldAndCarriedToTheLeftSettlesThereAndIsRemembered() {
        show()

        compose.onNodeWithTag(AnnotateTags.TOOL_BOX).performTouchInput {
            down(Offset(60f, height / 2f))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 200)
            moveTo(Offset(30f, height / 2f + 150f))
            moveTo(Offset(4f, height / 2f + 300f))
            up()
        }
        compose.waitForIdle()

        assertEquals(BoxSide.LEFT, pens.kept.value.more.side)
        compose.onNodeWithTag(AnnotateTags.TOOL_BOX).assertIsDisplayed()
        assertEquals("no tool was pressed by it", Tool.PEN, state().tool)
    }

    @Test
    fun aMereTouchOfTheToolBoxDoesNotMoveIt() {
        show()

        compose.onNodeWithTag(AnnotateTags.TOOL_BOX).performTouchInput {
            down(Offset(4f, height / 2f))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 200)
            up()
        }
        compose.waitForIdle()

        assertEquals(BoxSide.TOP, pens.kept.value.more.side)
    }

    @Test
    fun theBoxFloatsAlongItsSideOfTheRoomAndThePagesKeepTheWholeRoom() {
        val room = IntSize(1000, 800)

        assertEquals(IntOffset(0, 0), placesFor(BoxSide.TOP, IntSize(1000, 60), room).box)
        assertEquals(IntOffset(0, 740), placesFor(BoxSide.BOTTOM, IntSize(1000, 60), room).box)
        assertEquals(IntOffset(0, 0), placesFor(BoxSide.LEFT, IntSize(50, 800), room).box)
        assertEquals(IntOffset(950, 0), placesFor(BoxSide.RIGHT, IntSize(50, 800), room).box)
        assertEquals("it may stand as tall as the room", 800, placesFor(BoxSide.LEFT, IntSize(50, 800), room).tallest)
    }

    @Test
    fun aBoxShorterThanItsSideLiesInTheMiddleOfIt() {
        val room = IntSize(1000, 800)
        val clear = BoxClearance(top = 100, bottom = 70)

        val lying = IntSize(600, 60)
        assertEquals(IntOffset(200, 100), placesFor(BoxSide.TOP, lying, room, clear).box)
        assertEquals(IntOffset(200, 670), placesFor(BoxSide.BOTTOM, IntSize(600, 60), room, clear).box)
        val standing = IntSize(50, 400)
        assertEquals("midway down", IntOffset(0, 215), placesFor(BoxSide.LEFT, standing, room, clear).box)
        assertEquals(IntOffset(950, 215), placesFor(BoxSide.RIGHT, standing, room, clear).box)
        assertEquals("what it leaves free is the same", 160, placesFor(BoxSide.TOP, lying, room, clear).free.top)
    }

    @Test
    fun aBoxAtTheTopThatFitsBetweenTheBooksButtonsLiesInTheirRowAndLeavesAllUnderItFree() {
        val room = IntSize(1000, 800)
        val row = BoxClearance(top = 100, bottom = 70, gap = IntRect(120, 40, 720, 100))
        val box = IntSize(500, 60)

        placesFor(BoxSide.TOP, box, room, row).let {
            assertEquals("in the middle of the gap", IntOffset(170, 40), it.box)
            assertEquals("nothing under the row is taken", IntRect(0, 100, 1000, 730), it.free)
        }
        val long = IntSize(700, 60)
        assertEquals("too long, it lies under", IntOffset(150, 100), placesFor(BoxSide.TOP, long, room, row).box)
        assertEquals("along another side the gap is nothing", 670, placesFor(BoxSide.BOTTOM, box, room, row).box.y)
        assertEquals("a box not yet measured is not in it", 100, placesFor(BoxSide.TOP, IntSize.Zero, room, row).box.y)

        val seen = row.seenFrom(IntOffset(20, 30))
        assertEquals("measured from the room's own corner", IntRect(100, 10, 700, 70), seen.gap)
        assertEquals(100, seen.top)
        assertEquals(null, BoxClearance(1, 2).seenFrom(IntOffset(5, 5)).gap)
    }

    @Test
    fun theBoxKeepsClearOfWhatFloatsAtTheTopAndTheBottom() {
        val room = IntSize(1000, 800)
        val clear = BoxClearance(top = 100, bottom = 70)

        assertEquals("under the buttons", IntOffset(0, 100), placesFor(BoxSide.TOP, IntSize(1000, 60), room, clear).box)
        assertEquals("over the bar", IntOffset(0, 670), placesFor(BoxSide.BOTTOM, IntSize(1000, 60), room, clear).box)
        placesFor(BoxSide.LEFT, IntSize(50, 630), room, clear).let {
            assertEquals(IntOffset(0, 100), it.box)
            assertEquals(630, it.tallest)
        }
        assertEquals(IntOffset(950, 100), placesFor(BoxSide.RIGHT, IntSize(50, 630), room, clear).box)
        assertEquals("never less than nothing", 0, placesFor(BoxSide.TOP, IntSize.Zero, IntSize(10, 50), clear).tallest)
    }

    @Test
    fun aBoxLetGoSettlesAtTheNearestSideOfItsRoomUnlessItWasHardlyCarried() {
        val room = Rect(100f, 200f, 1100f, 1000f)

        assertEquals(BoxSide.RIGHT, sideAfterDrop(BoxSide.TOP, 300f, 96f, Offset(1080f, 600f), room))
        assertEquals(BoxSide.LEFT, sideAfterDrop(BoxSide.TOP, 300f, 96f, Offset(130f, 600f), room))
        assertEquals(BoxSide.BOTTOM, sideAfterDrop(BoxSide.TOP, 300f, 96f, Offset(600f, 990f), room))
        val nearTheRoomsTop = sideAfterDrop(BoxSide.LEFT, 300f, 96f, Offset(600f, 230f), room)
        assertEquals("measured from the room, not the screen", BoxSide.TOP, nearTheRoomsTop)
        assertEquals(BoxSide.TOP, sideAfterDrop(BoxSide.TOP, 95f, 96f, Offset(1080f, 600f), room))
        assertEquals(BoxSide.RIGHT, sideAfterDrop(BoxSide.TOP, 96f, 96f, Offset(1080f, 600f), room))
    }

    @Test
    fun touchingTheToolInHandAsksForItsSettingsOnlyWhenItHasSome() {
        val taken = mutableListOf<Tool>()

        assertNull(toolAfterTouch(Tool.ERASER, inHand = Tool.PEN, taken::add))
        assertEquals(listOf(Tool.ERASER), taken)
        assertEquals(Tool.ERASER, toolAfterTouch(Tool.ERASER, inHand = Tool.ERASER, taken::add))
        assertNull("a note has nothing to set", toolAfterTouch(Tool.NOTE, inHand = Tool.NOTE, taken::add))
        assertEquals("the tool in hand is not taken again", listOf(Tool.ERASER), taken)
    }

    @Test
    fun aToolsButtonShowsTheColourTheToolIsSetTo() {
        val red = InkColor(0xFFD32F2F.toInt())
        val green = InkColor(0xFF388E3C.toInt())
        val set = Pens(penType = PenKind.BRUSH, more = MoreTools(tapePattern = null, style = Nib(green, 30)))
            .with(PenKind.BRUSH, Nib(red, 40))
            .with(PenKind.TAPE, Nib(green, 50))

        assertEquals(Color(red.argb), accentOf(Tool.PEN, set))
        assertEquals(Color(0xFFFFEB3B), accentOf(Tool.HIGHLIGHTER, set))
        assertEquals(Color(0xFFFFEB3B), accentOf(Tool.TEXT_HIGHLIGHTER, set))
        assertEquals(Color(green.argb), accentOf(Tool.TAPE, set))
        val dotted = set.copy(more = MoreTools(tapePattern = TapePattern.DOTS))
        assertEquals(Color(TapePattern.DOTS.ground), accentOf(Tool.TAPE, dotted))
        assertEquals(Color(green.argb), accentOf(Tool.STYLE, set))
        assertNull(accentOf(Tool.ERASER, set))
    }

    @Test
    fun touchingAQuickColourAgainAsksToChangeItOnlyWhileThePenHasThatColour() {
        val coral = MoreTools().quick[0]
        val withCoral = Pens().with(PenKind.PEN, Nib(coral, 16))

        assertTrue(penHas(DeskState(tool = Tool.PEN, pens = withCoral), coral))
        assertFalse("another tool is in hand", penHas(DeskState(tool = Tool.ERASER, pens = withCoral), coral))
        assertFalse("the pen has another colour", penHas(DeskState(tool = Tool.PEN, pens = Pens()), coral))

        val changed = quickChanged(withCoral, 2, InkColor(0xFF00FF00.toInt()))
        assertEquals(InkColor(0xFF00FF00.toInt()), changed.more.quick[2])
        assertEquals(coral, changed.more.quick[0])
        assertEquals(InkColor(0xFF00FF00.toInt()), changed.nibOf(PenKind.PEN).color)
        assertEquals(16, changed.nibOf(PenKind.PEN).size)
        assertEquals(listOf(InkColor(0xFF00FF00.toInt())), changed.more.recent)

        val sized = quickSized(Pens(penType = PenKind.BRUSH), 70)
        assertEquals(70, sized.more.quickSize)
        assertEquals(70, sized.nibOf(PenKind.BRUSH).size)
        assertEquals(Pens().nibOf(PenKind.BRUSH).color, sized.nibOf(PenKind.BRUSH).color)
        assertEquals(Pens().nibOf(PenKind.PEN), sized.nibOf(PenKind.PEN))
    }

    @Test
    fun aPanelOpensOnTheSideOfItsToolThatFacesThePageAndStaysInTheWindow() {
        val window = IntSize(1000, 800)
        val panel = IntSize(300, 400)
        fun around(tool: IntRect) = Around(tool, window, gap = 10)

        assertEquals(IntOffset(100, 70), placeBeside(BoxSide.TOP, around(IntRect(100, 0, 160, 60)), panel))
        assertEquals(IntOffset(100, 330), placeBeside(BoxSide.BOTTOM, around(IntRect(100, 740, 160, 800)), panel))
        assertEquals(IntOffset(70, 200), placeBeside(BoxSide.LEFT, around(IntRect(0, 200, 60, 260)), panel))
        assertEquals(IntOffset(630, 200), placeBeside(BoxSide.RIGHT, around(IntRect(940, 200, 1000, 260)), panel))
        val farRight = placeBeside(BoxSide.TOP, around(IntRect(900, 0, 960, 60)), panel)
        assertEquals("kept from running off the right", IntOffset(700, 70), farRight)
        val farDown = placeBeside(BoxSide.LEFT, around(IntRect(0, 700, 60, 760)), panel)
        assertEquals("and off the bottom", IntOffset(70, 400), farDown)
        val tooLarge = placeBeside(BoxSide.BOTTOM, around(IntRect(0, 100, 60, 160)), IntSize(2000, 2000))
        assertEquals(IntOffset(0, 0), tooLarge)
    }

    @Test
    fun aColourIsPickedFromTheGridByWhereItIsTouchedAndFromTheFieldByHueAndPaleness() {
        val grid = Palettes.swatches()
        val picture = IntSize(130, 130)

        assertEquals(grid[0][0], swatchAt(grid, Offset(1f, 1f), picture))
        assertEquals(grid[12][12], swatchAt(grid, Offset(129f, 129f), picture))
        assertEquals(grid[6][1], swatchAt(grid, Offset(15f, 65f), picture))
        val pastTheEdge = swatchAt(grid, Offset(500f, 500f), picture)
        assertEquals("a touch past the edge is the nearest colour", grid[12][12], pastTheEdge)
        assertEquals(grid[0][0], swatchAt(grid, Offset(-5f, -5f), picture))

        val field = IntSize(360, 100)
        assertEquals(solid(255, 0, 0), colorAt(Offset(0f, 100f), field, value = 1f))
        assertEquals(solid(0, 255, 0), colorAt(Offset(120f, 100f), field, value = 1f))
        assertEquals(solid(255, 255, 255), colorAt(Offset(120f, 0f), field, value = 1f))
        assertEquals(solid(0, 128, 0), colorAt(Offset(120f, 100f), field, value = 0.5f))
        assertEquals(solid(0, 51, 0), colorAt(Offset(120f, 100f), field, value = 0.2f))
        val fromBlack = colorAt(Offset(120f, 100f), field, value = 0.19f)
        assertEquals("from nearly black the colour is taken bright", solid(0, 255, 0), fromBlack)
        assertEquals(colorAt(Offset(360f, 100f), field, 1f), colorAt(Offset(900f, 400f), field, 1f))
        assertEquals(5, stepped(4, 1))
        assertEquals(1, stepped(1, -1))
        assertEquals(100, stepped(100, 1))
    }

    @Test
    fun aHighlighterOrTapeLineIsFittedToTheTextItIsDrawnOverWhenThatIsAskedFor() = runBlocking<Unit> {
        val marker = PageAnnotation.Ink(page, Pens().highlighter(listOf(PagePoint(0.1f, 0.2f), PagePoint(0.6f, 0.2f))))
        val text = FakePages().apply {
            textBoxes = listOf(ContentBounds(0.1f, 0.18f, 0.6f, 0.2f))
            shapes = listOf(1.5f)
        }
        val fits = MoreTools(fitText = setOf(LineFamily.MARKER))

        assertTrue(fitsText(marker, fits))
        assertFalse(fitsText(marker, MoreTools()))
        val tape = PageAnnotation.Ink(page, Pens().tape(marker.stroke.points))
        assertFalse("only highlighters were asked for", fitsText(tape, fits))
        assertFalse(fitsText(PageAnnotation.Note(page, PagePoint(0.1f, 0.1f), "note"), fits))

        val fitted = fittedToText(marker, text) as PageAnnotation.Ink
        val asTallAsTheText = 0.02f * 1.5f * 1.15f
        assertEquals("the text's height across the page, and more", asTallAsTheText, fitted.stroke.widthOfPage, 0.0001f)
        assertEquals(marker.stroke.points, fitted.stroke.points)
        assertEquals("over no text the line stays as drawn", marker, fittedToText(marker, FakePages()))
        val shapeless = FakePages().apply { textBoxes = text.textBoxes }
        assertEquals("the page's shape is not known", marker, fittedToText(marker, shapeless))
    }

    @Test
    fun thePageShowsTheReadersLinesButNotThosePickedAndLiftedTapesAsSeeThrough() {
        val kept = line(0.2f)
        val picked = line(0.4f)
        val tape = PageAnnotation.Ink(page, Pens().tape(listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f))))
        val elsewhere = PageAnnotation.Ink(PageIndex(1), kept.stroke)
        val drafts = Drafts.waiting(listOf(kept, picked, tape, elsewhere))

        assertEquals(listOf(kept, picked, tape), shownOn(page, DeskState(drafts = drafts)))
        val withOnePicked = DeskState(drafts = drafts, selection = Selection(page, listOf(picked)))
        assertEquals(listOf(kept, tape), shownOn(page, withOnePicked))
        assertEquals(
            "what is picked on another page does not matter here",
            listOf(kept, picked, tape),
            shownOn(page, DeskState(drafts = drafts, selection = Selection(PageIndex(1), listOf(elsewhere)))),
        )
        val lifted = shownOn(page, DeskState(drafts = drafts, tapesLifted = true))
        assertFalse(strokeOf(lifted[2]).covers)
        assertEquals(listOf(kept, picked), lifted.take(2))
    }

    @Test
    fun everyPictureOnTheBoxIsWrittenInStrokesThatCanBeDrawn() {
        val needed = mapOf('L' to 5, 'A' to 5, 'R' to 4, 'F' to 4, 'C' to 3, 'O' to 4, 'B' to 8)
        val shapes = setOf('P', 'G', 'S')

        Glyph.entries.forEach { glyph ->
            glyphStrokes(glyph).forEach { stroke ->
                val wanted = needed[stroke.kind]
                val shaped = stroke.kind in shapes && stroke.numbers.size >= 4
                // A stroke written as a path must be a path that can be read, with something in it.
                val written = stroke.path?.let { PathParser().parsePathString(it).toNodes().size > 1 } ?: false
                val complete = wanted?.let { it == stroke.numbers.size } ?: (shaped || written)
                assertTrue("$glyph ${stroke.kind}", complete)
                assertEquals("$glyph: a path or numbers, not both", stroke.path == null, stroke.kind !in "VWDU")
                assertTrue("$glyph stays inside its room", stroke.numbers.all { it in 0f..2f })
            }
        }
        assertEquals(Glyph.PEN, Tool.PEN.glyph)
        assertEquals(Tool.entries.size - 1, Tool.entries.map { it.glyph }.distinct().size)
        assertEquals(7, PenKind.entries.map { it.art }.distinct().size)
    }

    @Test
    fun redoIsUndosArrowTurnedTheOtherWay() {
        val undo = glyphStrokes(Glyph.UNDO)
        val redo = glyphStrokes(Glyph.REDO)

        assertEquals("the same strokes", undo.map { it.path }, redo.map { it.path })
        assertTrue("seen from behind", Glyph.REDO.mirrored && !Glyph.UNDO.mirrored)
        assertTrue(glyphStrokes(Glyph.BOX).first().closed)
        assertFalse(glyphStrokes(Glyph.CHECK).first().closed)
    }

    @Test
    fun whatTheReaderDrewIsShownOnThePagesSmallPictureToo() {
        show(annotating = false)
        desk.drew(line(0.5f))
        compose.waitForIdle()

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_pages_tab)).performScrollTo().performClick()
        compose.waitForIdle()

        // Each small picture is one thing to touch, so what is laid over it is looked for inside it.
        compose.onNodeWithTag(BookTags.previewInk(page), useUnmergedTree = true).assertExists()
        compose.onNodeWithTag(BookTags.previewInk(PageIndex(1)), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun aTouchOnAPageThatHasNoPictureYetIsStillASpotOnThePage() {
        val place = PagePlacement(ContentBounds(0.1f, 0.2f, 0.9f, 0.8f))

        val spot = place.onPage(Offset(12f, 300f), IntSize.Zero)

        assertTrue("a page still being drawn must not make a touch crash: $spot", spot.x in 0f..1f && spot.y in 0f..1f)
        val middle = place.onPage(Offset(100f, 150f), IntSize(200, 300))
        assertEquals(0.5f, middle.x, 0.0001f)
        assertEquals(0.5f, middle.y, 0.0001f)
        assertEquals(0f, place.moveOnPage(Offset(0f, 0f), IntSize.Zero).dx, 0f)
        assertEquals(0.4f, place.moveOnPage(Offset(100f, 150f), IntSize(200, 300)).dx, 0.0001f)
        assertEquals(0.3f, place.moveOnPage(Offset(100f, 150f), IntSize(200, 300)).dy, 0.0001f)
    }
}
