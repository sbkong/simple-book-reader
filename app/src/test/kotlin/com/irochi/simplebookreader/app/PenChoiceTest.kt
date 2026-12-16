package com.irochi.simplebookreader.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.LESS
import com.irochi.simplebookreader.app.annotate.MORE
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.WetInk
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.annotation.Erasable
import com.irochi.simplebookreader.domain.annotation.FavoritePen
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.TapePattern
import com.irochi.simplebookreader.domain.annotation.blue
import com.irochi.simplebookreader.domain.annotation.colorOfHex
import com.irochi.simplebookreader.domain.annotation.green
import com.irochi.simplebookreader.domain.annotation.hex
import com.irochi.simplebookreader.domain.annotation.red
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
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

/** What can be set for each tool in the panel that opens when the tool in hand is touched again. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class PenChoiceTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
    private val pens = InMemoryPens()
    private var desk: AnnotationDesk? = null
    private val kept get() = pens.kept.value

    private fun show(wetInk: WetInk? = null) {
        runBlocking { library.add(book) }
        val storage = ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
        val viewModel = ReaderViewModel(book.id, storage)
        val tools = ReaderTools(
            openPages = { FakePages() },
            onExport = { },
            deskFor = { book, file ->
                val scope = CoroutineScope(Dispatchers.Unconfined)
                AnnotationDesk(book.id, InMemoryJournal(), file, scope, pens).also { desk = it }
            },
            wetInk = wetInk,
        )
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()
    }

    /** Takes the tool in hand and touches it once more, which shows what can be set for it. */
    private fun take(tool: Tool) {
        val button = compose.onNodeWithTag(AnnotateTags.tool(tool))
        val inHand = button.fetchSemanticsNode().config.getOrElse(SemanticsProperties.Selected) { false }
        if (!inHand) button.performScrollTo().performClick()
        compose.waitForIdle()
        button.performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitForIdle()
    }

    /**
     * Draws a line across the page. While a panel is open the first touch on the page only shuts
     * it, and is kept from the page; the line is drawn with the next.
     */
    private fun draw() {
        val shuts = compose.onAllNodesWithTag(AnnotateTags.SETTINGS).fetchSemanticsNodes().isNotEmpty()
        repeat(if (shuts) 2 else 1) {
            compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeLeft() }
            compose.waitForIdle()
        }
    }

    private fun lastStroke() = (checkNotNull(desk).state.value.drafts.pending.last() as PageAnnotation.Ink).stroke

    @Test
    fun annotatingBeginsWithThePenInHandAndItsPanelComesOnlyWhenItIsTouchedAgain() {
        show()

        compose.onNodeWithTag(AnnotateTags.tool(Tool.PEN)).assertIsSelected()
        assertEquals(Tool.PEN, checkNotNull(desk).state.value.tool)
        compose.onNodeWithTag(AnnotateTags.SETTINGS).assertDoesNotExist()

        take(Tool.PEN)
        compose.onNodeWithTag(AnnotateTags.SETTINGS).assertIsDisplayed()

        tap(AnnotateTags.SETTINGS_CLOSE)
        compose.onNodeWithTag(AnnotateTags.SETTINGS).assertDoesNotExist()
    }

    @Test
    fun aKindOfPenIsChosenFromThePensStandingInThePanelAndEachKeepsItsOwnColourAndSize() {
        show()
        take(Tool.PEN)
        compose.onNodeWithTag(AnnotateTags.kind(PenKind.PEN)).assertIsSelected()

        tap(AnnotateTags.kind(PenKind.BRUSH))
        assertEquals(PenKind.BRUSH, kept.penType)
        compose.onNodeWithTag(AnnotateTags.kind(PenKind.BRUSH)).assertIsSelected()

        tap(AnnotateTags.color("FF3B30"))
        tap(AnnotateTags.SIZE + MORE)
        assertEquals(Nib(InkColor(0xFFFF3B30.toInt()), 41), kept.nibOf(PenKind.BRUSH))
        assertEquals("the fountain pen is as it was", Pens().nibOf(PenKind.PEN), kept.nibOf(PenKind.PEN))

        draw()
        assertEquals(PenKind.BRUSH, lastStroke().kind)
        assertEquals(InkColor(0xFFFF3B30.toInt()), lastStroke().color)
        assertEquals(41 * 0.00025f, lastStroke().widthOfPage, 0.00001f)
    }

    @Test
    fun theSizeIsSetAStepAtATimeAndNeverPastEitherEnd() {
        pens.kept.value = Pens().with(PenKind.PEN, Nib(InkColor(-16777216), 1))
        show()
        take(Tool.PEN)

        tap(AnnotateTags.SIZE + LESS)
        assertEquals(1, kept.nibOf(PenKind.PEN).size)

        tap(AnnotateTags.SIZE + MORE)
        tap(AnnotateTags.SIZE + MORE)
        assertEquals(3, kept.nibOf(PenKind.PEN).size)
    }

    @Test
    fun aPensLinesAreStraightenedOnlyWhenThatIsSwitchedOnForPens() {
        show()
        take(Tool.PEN)
        compose.onNodeWithTag(AnnotateTags.STRAIGHT).assertIsOff()

        tap(AnnotateTags.STRAIGHT)

        assertEquals(setOf(LineFamily.PEN), kept.more.straight)
        compose.onNodeWithTag(AnnotateTags.STRAIGHT).assertIsOn()
        tap(AnnotateTags.STRAIGHT)
        assertEquals(emptySet<LineFamily>(), kept.more.straight)
    }

    @Test
    fun onlyThePenCanBeMadeToDrawAndTheChoiceIsKeptAndReachesTheDrawingSurface() {
        val asked = mutableListOf<Boolean>()
        show(wetInk = { line, _, _ -> asked += line.penOnly })
        take(Tool.PEN)
        assertEquals(false, asked.last())

        // It is chosen in the settings, with the other ways of the pen, not in the pen's panel.
        pens.kept.value = kept.copy(penOnly = true)
        compose.waitForIdle()

        assertEquals("the surface is told a finger must not draw", true, asked.last())
    }

    @Test
    fun theDrawingSurfaceHeedsPressureOnlyForPensThatAnswerToIt() {
        val pressed = mutableListOf<Boolean>()
        show(wetInk = { line, _, _ -> pressed += line.pressure })
        assertTrue("a fountain pen swells with pressure", pressed.last())

        take(Tool.PEN)
        tap(AnnotateTags.kind(PenKind.BALLPOINT))

        assertFalse("a ballpoint is one thickness", pressed.last())
    }

    @Test
    fun aPenIsKeptAsAFavouriteTakenUpAgainAndLetGo() {
        show()
        take(Tool.PEN)
        tap(AnnotateTags.kind(PenKind.PENCIL))

        tap(AnnotateTags.FAVORITE_ADD)
        assertEquals(listOf(FavoritePen(PenKind.PENCIL, Pens().nibOf(PenKind.PENCIL))), kept.more.favorites)

        tap(AnnotateTags.kind(PenKind.PEN))
        tap(AnnotateTags.FAVORITES)
        compose.onNodeWithTag(AnnotateTags.kind(PenKind.PEN)).assertDoesNotExist()
        tap(AnnotateTags.kind(PenKind.PENCIL))
        assertEquals("the favourite is in use again", PenKind.PENCIL, kept.penType)
    }

    @Test
    fun aHighlighterHasItsKindSizeStrengthAndColourApartFromThePens() {
        show()
        take(Tool.HIGHLIGHTER)
        compose.onNodeWithTag(AnnotateTags.kind(PenKind.HIGHLIGHTER)).assertIsSelected()

        tap(AnnotateTags.kind(PenKind.MARKER))
        tap(AnnotateTags.color("3399FF"))
        tap(AnnotateTags.SIZE + LESS)
        tap(AnnotateTags.STRENGTH + MORE)
        tap(AnnotateTags.FIT_TEXT)
        tap(AnnotateTags.STRAIGHT)

        assertEquals(PenKind.MARKER, kept.markerType)
        assertEquals(Nib(InkColor(0xFF3399FF.toInt()), 49, 36), kept.nibOf(PenKind.MARKER))
        assertEquals(setOf(LineFamily.MARKER), kept.more.fitText)
        assertEquals(setOf(LineFamily.MARKER), kept.more.straight)
        assertEquals(Pens().nibOf(PenKind.PEN), kept.nibOf(PenKind.PEN))
        draw()
        assertEquals(PenKind.MARKER, lastStroke().kind)
    }

    @Test
    fun theEraserTakesWholeStrokesOrAnAreaAndCanBeKeptToHighlightingOrToTapes() {
        show()
        compose.onNodeWithTag(AnnotateTags.ERASER_PART).assertDoesNotExist()

        take(Tool.ERASER)
        compose.onNodeWithTag(AnnotateTags.ERASER_WHOLE).assertIsSelected()

        tap(AnnotateTags.ERASER_PART)
        compose.onNodeWithTag(AnnotateTags.ERASER_PART).assertIsSelected()
        assertEquals(true, kept.eraserCuts)
        tap(AnnotateTags.ERASER_WHOLE)
        assertEquals(false, kept.eraserCuts)

        tap(AnnotateTags.erases(Erasable.HIGHLIGHTER.name))
        assertEquals(Erasable.HIGHLIGHTER, kept.more.erases)
        tap(AnnotateTags.erases(Erasable.TAPE.name))
        assertEquals("one or the other", Erasable.TAPE, kept.more.erases)
        compose.onNodeWithTag(AnnotateTags.erases(Erasable.HIGHLIGHTER.name)).assertIsOff()
        tap(AnnotateTags.erases(Erasable.TAPE.name))
        assertEquals("with neither on it takes everything", Erasable.ALL, kept.more.erases)
    }

    @Test
    fun aTapeIsPlainInAColourOrPrintedWithAPattern() {
        show()
        take(Tool.TAPE)
        compose.onNodeWithTag(AnnotateTags.pattern(TapePattern.CROSSES)).assertIsSelected()

        tap(AnnotateTags.pattern(TapePattern.WAVES))
        assertEquals(TapePattern.WAVES, kept.more.tapePattern)

        tap(AnnotateTags.TAPE_PLAIN)
        assertNull(kept.more.tapePattern)
        compose.onNodeWithTag(AnnotateTags.pattern(TapePattern.WAVES)).assertDoesNotExist()
        tap(AnnotateTags.color("FFE3A3"))
        assertEquals(InkColor(0xFFFFE3A3.toInt()), kept.nibOf(PenKind.TAPE).color)

        tap(AnnotateTags.TAPE_PRINTED)
        assertEquals(TapePattern.CROSSES, kept.more.tapePattern)
        tap(AnnotateTags.FIT_TEXT)
        tap(AnnotateTags.STRAIGHT)
        tap(AnnotateTags.SIZE + MORE)
        assertEquals(setOf(LineFamily.TAPE), kept.more.fitText)
        assertEquals(setOf(LineFamily.TAPE), kept.more.straight)
        assertEquals(51, kept.nibOf(PenKind.TAPE).size)
    }

    @Test
    fun theStyleToolIsGivenASizeAndAColour() {
        show()
        take(Tool.STYLE)

        tap(AnnotateTags.SIZE + MORE)
        tap(AnnotateTags.color("9B30FF"))

        assertEquals(Nib(InkColor(0xFF9B30FF.toInt()), 31), kept.more.style)
    }

    @Test
    fun theColoursComeAPageAtATimeAndAnyOtherColourIsPickedFromThePicker() {
        show()
        take(Tool.PEN)
        compose.onNodeWithTag(AnnotateTags.color("E91E63")).assertDoesNotExist()

        tap(AnnotateTags.palettePage(2))
        tap(AnnotateTags.color("E91E63"))
        assertEquals(InkColor(0xFFE91E63.toInt()), kept.nibOf(PenKind.PEN).color)

        tap(AnnotateTags.ANY_COLOR)
        compose.onNodeWithTag(AnnotateTags.PICKER).assertIsDisplayed()
        compose.onNodeWithTag(AnnotateTags.PICKER_CODE).assertTextEquals("#E91E63")
        compose.onNodeWithTag(AnnotateTags.PICKER_GRID).performTouchInput { down(center); up() }
        compose.waitForIdle()
        compose.onNodeWithTag(AnnotateTags.PICKER_CODE).assertTextEquals("#00FF80")
        assertEquals("nothing changes until done", InkColor(0xFFE91E63.toInt()), kept.nibOf(PenKind.PEN).color)

        compose.onNodeWithTag(AnnotateTags.PICKER_DONE).performClick()
        compose.waitForIdle()
        assertEquals(InkColor(0xFF00FF80.toInt()), kept.nibOf(PenKind.PEN).color)
        assertEquals(listOf(InkColor(0xFF00FF80.toInt())), kept.more.recent)
        compose.onNodeWithTag(AnnotateTags.PICKER).assertDoesNotExist()

        tap(AnnotateTags.palettePage(0))
        compose.onNodeWithTag(AnnotateTags.color("00FF80")).assertIsDisplayed()
    }

    @Test
    fun aBookOpensWithThePensAsTheyWereLastSet() {
        val green = Nib(InkColor(0xFF36D364.toInt()), 8)
        pens.kept.value = Pens(penType = PenKind.BALLPOINT).with(PenKind.BALLPOINT, green)
        show()

        draw()

        assertEquals(PenKind.BALLPOINT, lastStroke().kind)
        assertEquals(InkColor(0xFF36D364.toInt()), lastStroke().color)
        assertEquals(0.002f, lastStroke().widthOfPage, 0.00001f)
    }

    /** The colour the picker shows as picked, read from its code. */
    private fun pickedNow(): InkColor {
        val code = compose.onNodeWithTag(AnnotateTags.PICKER_CODE).fetchSemanticsNode().config[SemanticsProperties.Text]
        return checkNotNull(colorOfHex(code.first().text))
    }

    @Test
    fun anyColourAtAllIsPickedByHueAndPalenessAndMadeDarkerWithTheSlider() {
        show()
        take(Tool.PEN)
        tap(AnnotateTags.ANY_COLOR)

        compose.onNodeWithTag(AnnotateTags.PICKER_FREE).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(AnnotateTags.PICKER_GRID).assertDoesNotExist()
        compose.onNodeWithTag(AnnotateTags.PICKER_FIELD).performTouchInput {
            down(Offset(width / 3f, height - 1f))
            up()
        }
        compose.waitForIdle()
        val green = pickedNow()
        val isGreen = green.green == 255 && green.red < 12 && green.blue < 12
        assertTrue("a third of the way across is green: ${green.hex()}", isGreen)

        compose.onNodeWithTag(AnnotateTags.PICKER_FIELD).performTouchInput {
            down(Offset(width / 3f, height - 1f))
            moveTo(Offset(width * 2 / 3f, height - 1f))
            up()
        }
        val darkness = compose.onNodeWithTag(AnnotateTags.PICKER_DARKNESS)
        darkness.performSemanticsAction(SemanticsActions.SetProgress) { set -> assertTrue(set(0.5f)) }
        compose.waitForIdle()
        val navy = pickedNow()
        val isNavy = navy.blue in 120..135 && navy.red < 12 && navy.green < 12
        assertTrue("two thirds across and half dark is navy: ${navy.hex()}", isNavy)

        compose.onNodeWithTag(AnnotateTags.PICKER_DONE).performClick()
        compose.waitForIdle()
        assertEquals(navy, kept.nibOf(PenKind.PEN).color)
    }
}
