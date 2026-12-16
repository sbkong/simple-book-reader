package com.irochi.simplebookreader.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.IntOffset
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.MORE
import com.irochi.simplebookreader.app.annotate.Run
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.dotsAround
import com.irochi.simplebookreader.app.annotate.fades
import com.irochi.simplebookreader.app.annotate.sizeSpot
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.annotation.FavoritePen
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.PenLine
import com.irochi.simplebookreader.domain.annotation.Pens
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

/** What each pen's panel offers, which differs from pen to pen, and the panel made small. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class PenMenusTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
    private val pens = InMemoryPens()
    private var desk: AnnotationDesk? = null
    private val kept get() = pens.kept.value

    private fun show() {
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
        )
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()
    }

    /**
     * Takes the tool in hand and touches it once more, which shows what can be set for it. A touch
     * that shuts another panel, being outside it, shows nothing; then the tool is touched again.
     */
    private fun take(tool: Tool) {
        val button = compose.onNodeWithTag(AnnotateTags.tool(tool))
        repeat(3) {
            val inHand = button.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) ?: false
            val open = compose.onAllNodesWithTag(AnnotateTags.SETTINGS).fetchSemanticsNodes().isNotEmpty()
            if (!(inHand && open)) button.performScrollTo().performClick()
            compose.waitForIdle()
        }
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun shows(tag: String) = compose.onNodeWithTag(tag).assertIsDisplayed()

    private fun lacks(tag: String) = compose.onNodeWithTag(tag).assertDoesNotExist()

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
    fun theFountainPenTheCalligraphyPenAndTheBrushAreSetOnlyInSizeAndColour() {
        show()
        take(Tool.PEN)

        listOf(PenKind.PEN, PenKind.CALLIGRAPHY, PenKind.BRUSH).forEach { kind ->
            tap(AnnotateTags.kind(kind))
            shows(AnnotateTags.SIZE)
            shows(AnnotateTags.STRAIGHT)
            lacks(AnnotateTags.STRENGTH)
            lacks(AnnotateTags.line(PenLine.FIXED))
        }
    }

    @Test
    fun theBallpointAlsoChoosesAmongFourKindsOfLineAndDrawsTheOneChosen() {
        show()
        take(Tool.PEN)
        tap(AnnotateTags.kind(PenKind.BALLPOINT))

        PenLine.entries.forEach { shows(AnnotateTags.line(it)) }
        lacks(AnnotateTags.STRENGTH)
        compose.onNodeWithTag(AnnotateTags.line(PenLine.FIXED)).assertIsSelected()

        tap(AnnotateTags.line(PenLine.DASHED))
        compose.onNodeWithTag(AnnotateTags.line(PenLine.DASHED)).assertIsSelected()
        compose.onNodeWithTag(AnnotateTags.line(PenLine.FIXED)).assertIsNotSelected()
        assertEquals(PenLine.DASHED, kept.lineOf(PenKind.BALLPOINT))
        assertEquals("the pencil is as it was", PenLine.VARIABLE, kept.lineOf(PenKind.PENCIL))

        draw()
        assertEquals(PenLine.DASHED, lastStroke().dash)

        take(Tool.PEN)
        tap(AnnotateTags.line(PenLine.DOTTED))
        assertEquals(PenLine.DOTTED, kept.lineOf(PenKind.BALLPOINT))
        draw()
        assertEquals("the next line is drawn as the pen is set now", PenLine.DOTTED, lastStroke().dash)

        take(Tool.PEN)
        tap(AnnotateTags.line(PenLine.VARIABLE))
        draw()
        assertNull(lastStroke().dash)
    }

    @Test
    fun thePencilAlsoSetsHowStronglyItMarks() {
        show()
        take(Tool.PEN)
        tap(AnnotateTags.kind(PenKind.PENCIL))

        PenLine.entries.forEach { shows(AnnotateTags.line(it)) }
        shows(AnnotateTags.STRENGTH)

        tap(AnnotateTags.STRENGTH + MORE)
        assertEquals(76, kept.nibOf(PenKind.PENCIL).strength)

        draw()
        assertEquals("76 in a hundred of 255", 0xC1, lastStroke().color.argb ushr 24)
    }

    @Test
    fun onlyThePencilAndTheHighlightersCanBeMadeFaint() {
        assertEquals(
            listOf(PenKind.PENCIL, PenKind.HIGHLIGHTER, PenKind.MARKER),
            PenKind.entries.filter { it.fades },
        )
    }

    @Test
    fun aSliderIsSetByTouchingItsTrackByDraggingAndByAScreenReader() {
        show()
        take(Tool.PEN)
        val track = compose.onNodeWithTag(AnnotateTags.SIZE)

        track.performTouchInput { down(Offset(width * 0.5f, height / 2f)); up() }
        compose.waitForIdle()
        val touched = kept.nibOf(PenKind.PEN).size
        assertTrue("the middle of the track is about half: $touched", touched in 45..56)

        track.performTouchInput {
            down(Offset(width * 0.5f, height / 2f))
            moveTo(Offset(width * 0.9f, height / 2f))
            assertEquals("nothing is set until the finger lets go", touched, kept.nibOf(PenKind.PEN).size)
            up()
        }
        compose.waitForIdle()
        assertTrue("${kept.nibOf(PenKind.PEN).size}", kept.nibOf(PenKind.PEN).size in 88..100)

        track.performSemanticsAction(SemanticsActions.SetProgress) { set -> assertTrue(set(30f)) }
        compose.waitForIdle()
        assertEquals(30, kept.nibOf(PenKind.PEN).size)
    }

    @Test
    fun aThumbRunsFromHalfItsWidthInAtOneEndToHalfItsWidthInAtTheOther() {
        val lying = Run(length = 229f, thumb = 29f, upright = false)

        assertEquals(1, lying.valueAt(Offset(0f, 10f)))
        assertEquals(1, lying.valueAt(Offset(14.5f, 10f)))
        assertEquals(100, lying.valueAt(Offset(214.5f, 10f)))
        assertEquals(100, lying.valueAt(Offset(500f, 10f)))
        assertEquals(51, lying.valueAt(Offset(114.5f, 10f)))
        assertEquals(IntOffset(0, 0), lying.placeOf(1))
        assertEquals(IntOffset(200, 0), lying.placeOf(100))

        val standing = Run(length = 229f, thumb = 29f, upright = true)
        assertEquals("the top is the most", 100, standing.valueAt(Offset(10f, 14.5f)))
        assertEquals(1, standing.valueAt(Offset(10f, 214.5f)))
        assertEquals(IntOffset(0, 0), standing.placeOf(100))
        assertEquals(IntOffset(0, 200), standing.placeOf(1))

        assertEquals("a track not yet laid out gives no nonsense", 1, Run(0f, 29f, false).valueAt(Offset(0f, 0f)))
    }

    @Test
    fun thePanelOfThePensIsMadeSmallAndFromItsBarThePenTheColourAndTheSizeAreStillSet() {
        show()
        take(Tool.PEN)

        tap(AnnotateTags.SETTINGS_SMALL)
        shows(AnnotateTags.SETTINGS_BAR)
        lacks(AnnotateTags.STRAIGHT)
        lacks(AnnotateTags.kind(PenKind.BRUSH))

        tap(AnnotateTags.SMALL_PEN)
        compose.onNodeWithTag(AnnotateTags.kind(PenKind.PEN)).assertIsSelected()
        tap(AnnotateTags.kind(PenKind.PENCIL))
        assertEquals(PenKind.PENCIL, kept.penType)
        tap(AnnotateTags.SMALL_FOLD)
        lacks(AnnotateTags.kind(PenKind.BRUSH))

        tap(AnnotateTags.SMALL_COLOR)
        tap(AnnotateTags.color("FF3B30"))
        assertEquals(InkColor(0xFFFF3B30.toInt()), kept.nibOf(PenKind.PENCIL).color)
        lacks(AnnotateTags.palettePage(4))
        tap(AnnotateTags.palettePage(2))
        tap(AnnotateTags.color("E91E63"))
        assertEquals(InkColor(0xFFE91E63.toInt()), kept.nibOf(PenKind.PENCIL).color)
        tap(AnnotateTags.SMALL_FOLD)

        tap(AnnotateTags.SMALL_SIZE)
        tap(AnnotateTags.SIZE + MORE)
        assertEquals(13, kept.nibOf(PenKind.PENCIL).size)
        compose.onNodeWithTag(AnnotateTags.SMALL_OF_SIZE).assertIsSelected()
        tap(AnnotateTags.SMALL_OF_STRENGTH)
        lacks(AnnotateTags.SIZE)
        tap(AnnotateTags.STRENGTH + MORE)
        assertEquals(76, kept.nibOf(PenKind.PENCIL).strength)
        tap(AnnotateTags.SMALL_OF_SIZE)
        shows(AnnotateTags.SIZE)
        tap(AnnotateTags.SMALL_FOLD)

        tap(AnnotateTags.SETTINGS_CLOSE)
        lacks(AnnotateTags.SETTINGS)
        take(Tool.PEN)
        shows(AnnotateTags.STRAIGHT)
        lacks(AnnotateTags.SETTINGS_BAR)
    }

    @Test
    fun aPenThatCannotBeMadeFaintOffersOnlyItsSizeOnTheSmallBar() {
        show()
        take(Tool.PEN)
        tap(AnnotateTags.SETTINGS_SMALL)

        tap(AnnotateTags.SMALL_SIZE)

        shows(AnnotateTags.SMALL_OF_SIZE)
        lacks(AnnotateTags.SMALL_OF_STRENGTH)
    }

    @Test
    fun theSmallBarsFavouritesButtonBringsBackTheWholePanelShowingTheFavouritePens() {
        val brush = FavoritePen(PenKind.BRUSH, Pens().nibOf(PenKind.BRUSH))
        pens.kept.value = Pens().let { it.copy(more = it.more.keeping(brush)) }
        show()
        take(Tool.PEN)
        tap(AnnotateTags.SETTINGS_SMALL)

        tap(AnnotateTags.FAVORITES)

        lacks(AnnotateTags.SETTINGS_BAR)
        tap(AnnotateTags.kind(PenKind.BRUSH))
        assertEquals(PenKind.BRUSH, kept.penType)
    }

    @Test
    fun theHighlightersPanelIsMadeSmallTooAndChoosesBetweenTheTwoHighlighters() {
        show()
        take(Tool.HIGHLIGHTER)

        tap(AnnotateTags.SETTINGS_SMALL)
        tap(AnnotateTags.SMALL_PEN)
        lacks(AnnotateTags.kind(PenKind.BRUSH))
        tap(AnnotateTags.kind(PenKind.MARKER))

        assertEquals(PenKind.MARKER, kept.markerType)
        assertEquals("the pen in use is as it was", PenKind.PEN, kept.penType)
    }

    @Test
    fun aHighlighterIsKeptAsAFavouriteAndTakingItUpTakesTheHighlighterInHand() {
        show()
        take(Tool.HIGHLIGHTER)
        tap(AnnotateTags.kind(PenKind.MARKER))
        tap(AnnotateTags.FAVORITE_ADD)
        val marker = FavoritePen(PenKind.MARKER, Pens().nibOf(PenKind.MARKER))
        assertEquals(listOf(marker), kept.more.favorites)

        tap(AnnotateTags.kind(PenKind.HIGHLIGHTER))
        take(Tool.PEN)
        tap(AnnotateTags.FAVORITES)
        tap(AnnotateTags.kind(PenKind.MARKER))

        assertEquals(PenKind.MARKER, kept.markerType)
        assertEquals(Tool.HIGHLIGHTER, checkNotNull(desk).state.value.tool)
        assertEquals("the pen in use is as it was", PenKind.PEN, kept.penType)

        take(Tool.HIGHLIGHTER)
        tap(AnnotateTags.favoriteDrop(marker))
        assertEquals(emptyList<FavoritePen>(), kept.more.favorites)
    }

    @Test
    fun aPanelIsShutByATouchOutsideItAndThatTouchDrawsNothingWhileTheNextDrawsItsLine() {
        show()
        take(Tool.PEN)
        shows(AnnotateTags.SETTINGS)

        compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeLeft() }
        compose.waitForIdle()

        lacks(AnnotateTags.SETTINGS)
        val left = checkNotNull(desk).state.value.drafts.pending
        assertTrue("the touch that shut the panel left nothing: $left", left.isEmpty())

        draw()
        assertEquals(PenKind.PEN, lastStroke().kind)
    }

    @Test
    fun touchingTheToolInHandWhileItsPanelIsOpenOnlyShutsThePanelAndTheNextTouchOpensIt() {
        show()
        take(Tool.PEN)

        tap(AnnotateTags.tool(Tool.PEN))
        lacks(AnnotateTags.SETTINGS)
        assertEquals(Tool.PEN, checkNotNull(desk).state.value.tool)

        tap(AnnotateTags.tool(Tool.PEN))
        shows(AnnotateTags.SETTINGS)
    }

    @Test
    fun anotherToolTouchedWhileAPanelIsOpenIsTakenAndThePanelShut() {
        show()
        take(Tool.PEN)

        tap(AnnotateTags.tool(Tool.ERASER))

        lacks(AnnotateTags.SETTINGS)
        assertEquals(Tool.ERASER, checkNotNull(desk).state.value.tool)
    }

    @Test
    fun thePanelMadeSmallStaysBesideThePageWhileItIsDrawnOn() {
        show()
        take(Tool.PEN)
        tap(AnnotateTags.SETTINGS_SMALL)

        draw()

        shows(AnnotateTags.SETTINGS_BAR)
        assertEquals(PenKind.PEN, lastStroke().kind)
    }

    @Test
    fun theSliderOfTheQuickSizeIsShutByATouchOutsideToo() {
        pens.kept.value = Pens().let { it.with(PenKind.PEN, it.nibOf(PenKind.PEN).copy(size = it.more.quickSize)) }
        show()
        tap(AnnotateTags.QUICK_SIZE)
        shows(AnnotateTags.SETTINGS)

        tap(AnnotateTags.QUICK_SIZE)
        lacks(AnnotateTags.SETTINGS)

        tap(AnnotateTags.QUICK_SIZE)
        shows(AnnotateTags.SETTINGS)
        draw()
        lacks(AnnotateTags.SETTINGS)
    }

    @Test
    fun theSpotThatStandsForASizeGrowsWithTheSizeAndStaysInsideItsRing() {
        assertTrue(sizeSpot(1, 60f) < sizeSpot(50, 60f))
        assertTrue(sizeSpot(50, 60f) < sizeSpot(100, 60f))
        assertTrue("a radius under half the ring", sizeSpot(100, 60f) < 30f)
        assertTrue("even the smallest can be seen", sizeSpot(1, 60f) > 3f)
    }

    @Test
    fun aNarrowPlaceShowsTheDotOfThePageShownAndOneOnEachSide() {
        assertEquals(0..2, dotsAround(shown = 0, pages = 5))
        assertEquals(0..2, dotsAround(shown = 1, pages = 5))
        assertEquals(1..3, dotsAround(shown = 2, pages = 5))
        assertEquals(2..4, dotsAround(shown = 4, pages = 5))
        assertEquals(0..1, dotsAround(shown = 1, pages = 2))
        assertFalse(5 in dotsAround(shown = 4, pages = 5))
    }
}
