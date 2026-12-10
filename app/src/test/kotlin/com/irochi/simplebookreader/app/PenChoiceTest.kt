package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.WetInk
import com.irochi.simplebookreader.app.annotate.penOptions
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.MarkerColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PenColor
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.PenWidth
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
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

/** Choosing the pen's and the highlighter's colour and thickness from the toolbar. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class PenChoiceTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
    private val pens = InMemoryPens()
    private var desk: AnnotationDesk? = null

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
        val chip = compose.onNodeWithTag(AnnotateTags.tool(tool))
        val inHand = chip.fetchSemanticsNode().config.getOrElse(SemanticsProperties.Selected) { false }
        if (!inHand) chip.performScrollTo().performClick()
        compose.waitForIdle()
        chip.performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun draw() {
        compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeLeft() }
        compose.waitForIdle()
    }

    private fun lastStroke() = (checkNotNull(desk).state.value.drafts.pending.last() as PageAnnotation.Ink).stroke

    private fun text(id: Int) = context.getString(id)

    @Test
    fun colourAndThicknessAreOfferedOnlyWhileThePenOrTheHighlighterIsInHand() {
        show()

        // Annotating begins with the pen in hand; its colours come up when it is touched again.
        compose.onNodeWithTag(AnnotateTags.color(PenColor.BLACK.name)).assertDoesNotExist()
        take(Tool.PEN)
        compose.onNodeWithTag(AnnotateTags.color(PenColor.BLACK.name)).assertIsSelected()
        compose.onNodeWithTag(AnnotateTags.width(PenWidth.MEDIUM.name)).assertIsSelected()
        compose.onNodeWithContentDescription(text(R.string.color_red)).assertIsNotSelected()

        take(Tool.ERASER)
        compose.onNodeWithTag(AnnotateTags.color(PenColor.RED.name)).assertDoesNotExist()
    }

    @Test
    fun thePenDrawsInTheColourAndThicknessChosenAndTheChoiceIsKept() {
        show()
        take(Tool.PEN)

        tap(AnnotateTags.color(PenColor.RED.name))
        tap(AnnotateTags.width(PenWidth.THICK.name))
        draw()

        assertEquals(InkColor(PenColor.RED.argb), lastStroke().color)
        assertEquals(0.008f, lastStroke().widthOfPage)
        assertEquals(PenKind.PEN, lastStroke().kind)
        assertEquals(Pens(penWidth = PenWidth.THICK).withPenColor(PenColor.RED), pens.kept.value)
        compose.onNodeWithTag(AnnotateTags.color(PenColor.RED.name)).assertIsSelected()
    }

    @Test
    fun theHighlighterHasItsOwnColourAndThicknessApartFromThePens() {
        show()
        take(Tool.PEN)
        tap(AnnotateTags.color(PenColor.BLUE.name))

        take(Tool.HIGHLIGHTER)
        compose.onNodeWithTag(AnnotateTags.color(MarkerColor.YELLOW.name)).assertIsSelected()
        tap(AnnotateTags.color(MarkerColor.PINK.name))
        tap(AnnotateTags.width(PenWidth.THIN.name))
        draw()

        assertEquals(InkColor(MarkerColor.PINK.argb), lastStroke().color)
        assertEquals(0.02f, lastStroke().widthOfPage)
        assertEquals(PenKind.HIGHLIGHTER, lastStroke().kind)
        assertEquals(PenColor.BLUE, pens.kept.value.penColor)
    }

    @Test
    fun onlyThePenCanBeMadeToDrawAndTheChoiceIsKeptAndReachesTheDrawingSurface() {
        val asked = mutableListOf<Boolean>()
        show(wetInk = { line, _, _ -> asked += line.penOnly })
        take(Tool.PEN)
        compose.onNodeWithTag(AnnotateTags.PEN_ONLY).assertIsOff()
        assertEquals(false, asked.last())

        tap(AnnotateTags.PEN_ONLY)

        compose.onNodeWithTag(AnnotateTags.PEN_ONLY).assertIsOn()
        assertEquals(true, pens.kept.value.penOnly)
        assertEquals("the surface is told a finger must not draw", true, asked.last())

        take(Tool.ERASER)
        compose.onNodeWithTag(AnnotateTags.PEN_ONLY).assertDoesNotExist()
    }

    @Test
    fun annotatingBeginsWithThePenInHand() {
        show()

        compose.onNodeWithTag(AnnotateTags.tool(Tool.PEN)).assertIsSelected()
        assertEquals(Tool.PEN, checkNotNull(desk).state.value.tool)
    }

    @Test
    fun howTheEraserWorksIsChosenWhileItIsInHandAndTheChoiceIsKept() {
        show()
        compose.onNodeWithTag(AnnotateTags.ERASER_PART).assertDoesNotExist()

        take(Tool.ERASER)
        compose.onNodeWithTag(AnnotateTags.ERASER_WHOLE).assertIsSelected()
        compose.onNodeWithText(text(R.string.eraser_part)).assertIsNotSelected()

        tap(AnnotateTags.ERASER_PART)

        compose.onNodeWithTag(AnnotateTags.ERASER_PART).assertIsSelected()
        assertEquals(true, pens.kept.value.eraserCuts)

        tap(AnnotateTags.ERASER_WHOLE)
        assertEquals(false, pens.kept.value.eraserCuts)
    }

    @Test
    fun aBookOpensWithThePensAsTheyWereLastSet() {
        pens.kept.value = Pens(penColor = PenColor.GREEN, penWidth = PenWidth.THIN)
        show()

        take(Tool.PEN)
        compose.onNodeWithTag(AnnotateTags.color(PenColor.GREEN.name)).assertIsSelected()
        draw()

        assertEquals(InkColor(PenColor.GREEN.argb), lastStroke().color)
        assertEquals(0.002f, lastStroke().widthOfPage)
    }

    @Test
    fun eachOptionSaysWhatThePensBecomeAndOnlyToolsWithAColourHaveOptions() {
        val set = Pens(penColor = PenColor.RED)

        val forPen = penOptions(Tool.PEN, set)
        assertEquals(PenColor.entries.size + PenWidth.entries.size, forPen.size)
        val chosen = forPen.filter { it.chosen }.map { it.tag }
        assertEquals(listOf(AnnotateTags.color("RED"), AnnotateTags.width("MEDIUM")), chosen)
        assertEquals(set.copy(penWidth = PenWidth.THICK), forPen.last().pick())
        assertEquals(set.withPenColor(PenColor.BLACK), forPen.first().pick())

        val forMarker = penOptions(Tool.HIGHLIGHTER, set)
        assertEquals(set.copy(markerColor = MarkerColor.PURPLE), forMarker[MarkerColor.PURPLE.ordinal].pick())
        assertEquals(set.copy(markerWidth = PenWidth.THIN), forMarker[MarkerColor.entries.size].pick())
        assertTrue("shown at full strength", forMarker.first().look.argb!! ushr ALPHA_SHIFT == OPAQUE)
        val dots = forMarker.takeLast(PenWidth.entries.size).map { it.look.dotDp }
        assertTrue(dots.zipWithNext().all { (a, b) -> a < b })

        val forTape = penOptions(Tool.TAPE, set)
        val tapeChosen = forTape.filter { it.chosen }.map { it.tag }
        assertEquals(listOf(AnnotateTags.color("ORANGE"), AnnotateTags.width("MEDIUM")), tapeChosen)
        assertEquals(PenColor.BLACK, forTape.first().pick().more.tapeColor)
        assertEquals(PenWidth.THICK, forTape.last().pick().more.tapeWidth)
        assertEquals(PenColor.RED, forTape.last().pick().penColor)

        val forStyle = penOptions(Tool.STYLE, set)
        val styleChosen = forStyle.filter { it.chosen }.map { it.tag }
        assertEquals(listOf(AnnotateTags.color("RED"), AnnotateTags.width("MEDIUM")), styleChosen)
        assertEquals(PenColor.BLACK, forStyle.first().pick().more.styleColor)
        assertEquals(PenWidth.THICK, forStyle.last().pick().more.styleWidth)
        assertEquals(PenColor.ORANGE, forStyle.last().pick().more.tapeColor)

        listOf(Tool.NONE, Tool.ERASER, Tool.NOTE, Tool.TEXT_HIGHLIGHTER, Tool.SELECT).forEach {
            assertTrue(penOptions(it, set).isEmpty())
        }
    }

    private companion object {
        const val ALPHA_SHIFT = 24
        const val OPAQUE = 0xFF
    }
}
