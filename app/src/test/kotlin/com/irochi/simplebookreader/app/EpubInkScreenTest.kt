package com.irochi.simplebookreader.app

import android.content.Context
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import android.graphics.Color as AndroidColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.NothingInTheFile
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.LocalFloatTop
import com.irochi.simplebookreader.app.epub.EpubDrawing
import com.irochi.simplebookreader.app.epub.EpubMarksViewModel
import com.irochi.simplebookreader.app.epub.EpubReaderScreen
import com.irochi.simplebookreader.app.epub.EpubReaderViewModel
import com.irochi.simplebookreader.app.epub.EpubStorage
import com.irochi.simplebookreader.app.epub.EpubTags
import com.irochi.simplebookreader.app.epub.EpubTools
import com.irochi.simplebookreader.app.epub.ScreenPens
import com.irochi.simplebookreader.app.epub.pageShareOn
import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.LettersNow
import com.irochi.simplebookreader.domain.annotation.PageLying
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.ScreenBox
import com.irochi.simplebookreader.domain.annotation.WordsOnScreen
import com.irochi.simplebookreader.domain.annotation.covers
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.Side
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Drawing by hand on the pages of an EPUB, with the tools a book with pages has. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EpubInkScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val strokes = InMemoryTiedStrokes()
    private val highlights = InMemoryEpubHighlights()
    private val pens = InMemoryPens()
    private val book = Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(80), 1L)
    private val session = FakeEpubSession()
    private val place = EpubLocation("{\"href\":\"c1.xhtml\"}", 0.1f)
    private var desk: AnnotationDesk? = null
    private var marksShown: EpubMarksViewModel? = null
    private lateinit var screen: View
    private var clock = 0L

    /** The pages lie [scrolled] pixels along, and every letter asked for stands at one spot of them. */
    private fun lying(scrolled: Float = 0f) {
        session.ink.standing = { places ->
            val lies = PageLying(scrolled, 1280f, 700f, 20f, 5000f)
            LettersNow(places.map { LetterOnScreen(it, 100f - scrolled, 200f, 20f) }, lies)
        }
    }

    private fun show() {
        lying()
        runBlocking { library.add(book) }
        val storage = EpubStorage(library, InMemoryEpubLocations(), InMemoryTypography(), InMemoryBookmarks())
        val marks = EpubMarksViewModel(book.id, highlights).also { marksShown = it }
        val drawing = EpubDrawing(strokes, pens, { id, journal, set ->
            val scope = CoroutineScope(Dispatchers.Unconfined)
            AnnotationDesk(id, journal, NothingInTheFile, scope, set).also { desk = it }
        })
        val tools = EpubTools({ _, _ -> session }, marks, drawing) { }
        val reader = EpubReaderViewModel(book.id, storage)
        compose.setContent {
            screen = LocalView.current
            CompositionLocalProvider(LocalFloatTop provides floatTop.dp) {
                EpubReaderScreen(reader, tools, onClose = {})
            }
        }
        compose.waitForIdle()
        assertTrue(session.moves.tryEmit(place))
        settle()
    }

    /** Lets the pages be asked where letters stand, until they have given the same answer twice. */
    private fun settle() {
        compose.mainClock.advanceTimeBy(SETTLES_MILLIS)
        compose.waitForIdle()
    }

    /** How tall the row of open books is that floats over the top of the book; nothing while none does. */
    private var floatTop = 0

    private fun begin() {
        compose.onNodeWithTag(EpubTags.INK).performClick()
        compose.waitForIdle()
    }

    private fun take(tool: Tool) {
        compose.onNodeWithTag(AnnotateTags.tool(tool)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun area() = compose.onNodeWithTag(EpubTags.INK_AREA)

    private fun drawAcross() {
        area().performTouchInput {
            down(Offset(300f, 400f))
            moveTo(Offset(340f, 390f))
            moveTo(Offset(380f, 400f))
            up()
        }
        compose.waitForIdle()
    }

    private fun kept() = strokes.kept.value

    /** One touch on the pages, at spots given from their top left: it lands, goes along [spots] and lifts. */
    private fun touch(toolType: Int, spots: List<Offset>) {
        val pages = compose.onNodeWithTag(EpubTags.PAGES).fetchSemanticsNode().boundsInRoot.topLeft
        val began = clock
        compose.runOnUiThread {
            spots.forEachIndexed { step, spot ->
                clock += 10
                val action = if (step == 0) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_MOVE
                screen.dispatchTouchEvent(event(began, action, pages + spot, toolType))
            }
            clock += 10
            screen.dispatchTouchEvent(event(began, MotionEvent.ACTION_UP, pages + spots.last(), toolType))
        }
        settle()
    }

    private fun event(began: Long, action: Int, at: Offset, toolType: Int): MotionEvent {
        val pointer = MotionEvent.PointerProperties().apply {
            id = 0
            this.toolType = toolType
        }
        val place = MotionEvent.PointerCoords().apply {
            x = at.x
            y = at.y
            pressure = 0.5f
            size = 0.1f
        }
        val finger = toolType == MotionEvent.TOOL_TYPE_FINGER
        val source = if (finger) InputDevice.SOURCE_TOUCHSCREEN else InputDevice.SOURCE_STYLUS
        val pointers = arrayOf(pointer)
        return MotionEvent.obtain(began, clock, action, 1, pointers, arrayOf(place), 0, 0, 1f, 1f, 0, 0, source, 0)
    }

    private fun penAcross() =
        touch(MotionEvent.TOOL_TYPE_STYLUS, listOf(Offset(300f, 400f), Offset(340f, 390f), Offset(380f, 400f)))

    private fun toolBoxOut() = compose.onAllNodes(androidx.compose.ui.test.hasTestTag(AnnotateTags.TOOL_BOX))
        .fetchSemanticsNodes().isNotEmpty()

    /** Whether a pixel has a colour, as ink has and the bare pages of the test have not. */
    private fun coloured(pixel: Int): Boolean {
        val parts = listOf(AndroidColor.red(pixel), AndroidColor.green(pixel), AndroidColor.blue(pixel))
        return parts.max() - parts.min() > COLOURED
    }

    /** How much of the row through the words of the test is drawn over in a colour. */
    private fun colouredOverTheWords(): Int {
        compose.mainClock.advanceTimeBy(SETTLES_MILLIS)
        compose.waitForIdle()
        val drawnOn = area().captureToImage().asAndroidBitmap()
        return (300 until 420).count { x -> coloured(drawnOn.getPixel(x, 395)) }
    }

    @Test
    fun whereTheRowOfOpenBooksFloatsOverTheBookTheToolBoxComesUnderItInARowWithTheBooksButtons() {
        floatTop = ROW_OF_OPEN_BOOKS
        show()

        begin()

        val under = with(compose.density) { ROW_OF_OPEN_BOOKS.dp.toPx() }
        val buttons = compose.onNodeWithTag(BookTags.TOP_BAR).fetchSemanticsNode().boundsInRoot
        val plate = compose.onNodeWithTag(AnnotateTags.TOOL_BOX).fetchSemanticsNode().boundsInRoot
        assertTrue("the tool box begins at ${plate.top}, the row ends at $under", plate.top >= under)
        assertEquals(buttons.top to buttons.bottom, plate.top to plate.bottom)
    }

    @Test
    fun theToolBoxAndTheAreaToDrawOnAppearWhenTheReaderBeginsAndGoWhenTheyAreDone() {
        show()
        compose.onNodeWithTag(AnnotateTags.TOOL_BOX).assertDoesNotExist()
        area().assertDoesNotExist()

        begin()

        compose.onNodeWithTag(AnnotateTags.TOOL_BOX).assertIsDisplayed()
        area().assertIsDisplayed()
        assertEquals("the pen is in hand", Tool.PEN, desk?.state?.value?.tool)

        compose.onNodeWithTag(AnnotateTags.DONE).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(AnnotateTags.TOOL_BOX).assertDoesNotExist()
        area().assertDoesNotExist()
    }

    @Test
    fun aLineDrawnOnThePagesIsKeptTiedToTheLetterNearestItsMiddleAsThePenInHandDrawsIt() {
        show()
        begin()

        drawAcross()

        val stroke = kept().single()
        assertEquals(place, stroke.location)
        val (across, down) = session.ink.lettersAsked.single()
        assertEquals(340f, across, 1f)
        assertEquals(395f, down, 1f)
        assertEquals(Pens().penType, stroke.stroke.kind)
        // As thick as on a page: a page of the book is half this screen wide, not the three screens the desk's page is.
        val onAPage = Pens().pen(listOf(PagePoint(0f, 0f))).widthOfPage * PAGE_WIDE
        assertEquals(onAPage, stroke.stroke.widthOfPage * stroke.frame.side * TEXT_SIZE, 0.05f)
    }

    @Test
    fun theLastLineIsTakenBackAndTheEraserRubsOutWhatLiesUnderIt() {
        show()
        begin()
        drawAcross()
        assertEquals(1, kept().size)

        compose.onNodeWithTag(AnnotateTags.UNDO).performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(kept().isEmpty())

        compose.onNodeWithTag(AnnotateTags.REDO).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(1, kept().size)

        take(Tool.ERASER)
        area().performTouchInput { swipe(Offset(340f, 350f), Offset(340f, 440f), durationMillis = 150) }
        compose.waitForIdle()
        assertTrue("rubbed out", kept().isEmpty())
    }

    @Test
    fun onceThePagesAreTurnedTheDeskHasTheLinesOfTheNewScreenAndWhatWasDoneBeforeIsNoLongerTakenBack() {
        show()
        begin()
        drawAcross()
        assertEquals(1, desk?.state?.value?.drafts?.pending?.size)
        settle()
        val before = checkNotNull(desk).state.value
        assertTrue("its own line come back from where it is kept is no new page", before.drafts.canUndo)

        // The pages turn: the letter of the line is a screen away.
        lying(scrolled = 1280f)
        assertTrue(session.moves.tryEmit(place.copy(progress = 0.2f)))
        settle()

        val after = checkNotNull(desk).state.value
        assertEquals("the line is on the desk's page still, a screen to the left", 1, after.drafts.pending.size)
        assertTrue("nothing to take back on pages just come to", !after.drafts.canUndo)
        assertEquals("and it is kept as it was", 1, kept().size)
    }

    private fun drawingWithOnlyThePen() {
        runBlocking { pens.save(pens.kept.value.copy(penOnly = true)) }
        show()
        begin()
    }

    @Test
    fun withOnlyThePenAskedForAFingerDrawsNothing() {
        drawingWithOnlyThePen()

        drawAcross()

        assertTrue(kept().isEmpty())
    }

    @Test
    fun withOnlyThePenAskedForAFingerReadsOnAndASwipeTurnsThePages() {
        drawingWithOnlyThePen()

        area().performTouchInput { swipe(Offset(600f, 400f), Offset(300f, 410f), durationMillis = 150) }
        compose.waitForIdle()
        area().performTouchInput { swipe(Offset(300f, 400f), Offset(600f, 390f), durationMillis = 150) }
        compose.waitForIdle()

        assertEquals("pulling the pages to the left brings in what lies to the right", Side.RIGHT, session.turned[0])
        assertEquals(listOf(Side.RIGHT, Side.LEFT), session.turned)
        assertTrue("and nothing is drawn", kept().isEmpty())
    }

    @Test
    fun withOnlyThePenAskedForAQuickTapAtASideTurnsThePagesAndOneInTheMiddleDoesNot() {
        drawingWithOnlyThePen()

        area().performTouchInput { click(Offset(width - 20f, 400f)) }
        compose.waitForIdle()
        area().performTouchInput { click(Offset(20f, 400f)) }
        compose.waitForIdle()
        area().performTouchInput { click(center) }
        compose.waitForIdle()

        assertEquals(listOf(Side.RIGHT, Side.LEFT), session.turned)
    }

    @Test
    fun aHandThatRestsOnThePagesTurnsNothing() {
        drawingWithOnlyThePen()

        area().performTouchInput { longClick(Offset(width - 20f, 400f), durationMillis = 900) }
        area().performTouchInput { swipe(Offset(600f, 400f), Offset(300f, 410f), durationMillis = 900) }
        compose.waitForIdle()

        assertTrue(session.turned.isEmpty())
    }

    @Test
    fun whereAFingerDrawsItsSwipeIsALineAndTurnsNothing() {
        show()
        begin()

        area().performTouchInput { swipe(Offset(600f, 400f), Offset(300f, 410f), durationMillis = 150) }
        compose.waitForIdle()

        assertTrue(session.turned.isEmpty())
        assertEquals(1, kept().size)
    }

    @Test
    fun whileDrawingThePagesAreTurnedFromTheToolBoxAsTheBookGoesAndTheBarsStayUp() {
        show()
        begin()

        compose.onNodeWithContentDescription(context.getString(R.string.annotate_next_page))
            .performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(context.getString(R.string.annotate_previous_page))
            .performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(listOf(Side.RIGHT, Side.LEFT), session.turned)
        compose.onNodeWithTag(BookTags.CONTENTS).assertIsDisplayed()
    }

    @Test
    fun theHighlighterForTextMarksTheWordsBetweenWhereItsLineBeganAndEndedAsAHighlightOfTheBooksOwn() {
        show()
        begin()
        take(Tool.TEXT_HIGHLIGHTER)
        session.ink.words = WordsOnScreen(place, "quick brown fox", listOf(ScreenBox(300f, 380f, 420f, 410f)))

        // While the line is drawn, the words it would mark are shown.
        area().performTouchInput {
            down(Offset(300f, 400f))
            moveTo(Offset(340f, 390f))
            moveTo(Offset(380f, 400f))
        }
        compose.waitUntil { colouredOverTheWords() > 0 }
        area().performTouchInput { up() }
        compose.waitForIdle()

        val (from, to) = session.ink.wordsAsked.last()
        assertEquals(300f, from.first, 1f)
        assertEquals(380f, to.first, 1f)
        val marked = runBlocking { highlights.of(book.id).first() }.single()
        assertEquals("quick brown fox", marked.text)
        assertEquals(place, marked.location)
        assertTrue("no line is kept of it", kept().isEmpty())
        // What showed, while the line was drawn, the words it would mark has gone: the book's own mark is there now.
        compose.waitUntil { marksShown?.state?.value?.highlights?.size == 1 }
        assertEquals("nothing is drawn over the words any more", 0, colouredOverTheWords())
    }

    @Test
    fun theNoteToolMarksTheWordItTouchesAndOpensItForANoteToBeWritten() {
        show()
        begin()
        take(Tool.NOTE)
        val text = "{\"before\":\"The quick br\",\"highlight\":\"o\",\"after\":\"wn fox\"}"
        val there = EpubLocation("{\"href\":\"c1.xhtml\",\"text\":$text}", 0.1f)
        session.ink.letter = LetterOnScreen(there, 300f, 380f, 20f)

        area().performTouchInput { click(Offset(305f, 390f)) }
        compose.waitForIdle()

        val marked = highlights.kept(book.id).single()
        assertEquals("brown", marked.text)
        compose.onNodeWithTag(EpubTags.HIGHLIGHT_NOTE).assertIsDisplayed()
        assertTrue("no line is kept of it", kept().isEmpty())
    }

    @Test
    fun onAScreenPensAreToldHowMuchOfTheDesksPageAPageOfTheBookTakesAndThatIsNotKept() = runBlocking {
        assertEquals(1f / 6, pageShareOn(IntSize(1000, 600)), TINY)
        assertEquals(1f / 3, pageShareOn(IntSize(600, 1000)), TINY)
        val share = MutableStateFlow(0.25f)
        val onScreen = ScreenPens(pens, share)

        assertEquals(0.25f, onScreen.pens().first().pageShare, TINY)
        onScreen.save(onScreen.pens().first().copy(penOnly = true))

        assertEquals(Pens(penOnly = true), pens.kept.value)
    }

    private companion object {
        const val ROW_OF_OPEN_BOOKS = 48
        const val SETTLES_MILLIS = 200L
        const val PAGE_WIDE = 640f
        const val TEXT_SIZE = 20f
        const val TINY = 0.0001f
        const val COLOURED = 60
        const val BARE = 5
        const val BLINKS_AFTER_MILLIS = 400L
        const val BLINK_OVER_MILLIS = 3000L
    }

    @Test
    fun aPenThatTouchesThePagesBeingReadBeginsAnnotatingAndTheLineItDrawsIsKept() {
        show()

        penAcross()

        assertTrue("the tools are out", toolBoxOut())
        assertEquals(Tool.PEN, desk?.state?.value?.tool)
        val line = kept().single().stroke.points
        assertTrue("the line begins where the pen landed and ends where it lifted: $line", line.size >= 3)
        assertTrue(line.first().x < line.last().x)
    }

    @Test
    fun aPenThatTouchesThePagesBeingReadAndLiftsWhereItLandedBeginsNothing() {
        show()

        // A pen held still is told of all the same, as it presses harder or less hard.
        val there = Offset(300f, 400f)
        touch(MotionEvent.TOOL_TYPE_STYLUS, listOf(there, there, Offset(301f, 400f), there))

        assertFalse("the tools stay away", toolBoxOut())
        assertTrue("and no dot is kept", kept().isEmpty())
    }

    @Test
    fun aPenBeginsNothingWhereTheReaderDoesNotHaveItBeginAndAFingerNeverDoes() {
        pens.kept.value = Pens(penStarts = false)
        show()
        penAcross()
        assertFalse(toolBoxOut())
        assertTrue(kept().isEmpty())

        pens.kept.value = Pens()
        compose.waitForIdle()
        touch(MotionEvent.TOOL_TYPE_FINGER, listOf(Offset(300f, 400f), Offset(304f, 400f)))
        assertFalse("a finger begins nothing", toolBoxOut())
        assertTrue(kept().isEmpty())
    }

    @Test
    fun aTapOnATapeWhileReadingTurnsTheTapeOverAndBeginsNothing() {
        show()
        begin()
        take(Tool.TAPE)
        drawAcross()
        settle()
        assertTrue("the tape covers what is under it", kept().single().stroke.covers)
        begin()
        assertFalse(toolBoxOut())

        touch(MotionEvent.TOOL_TYPE_FINGER, listOf(Offset(340f, 395f)))
        assertFalse("a finger's tap shows what is under it", kept().single().stroke.covers)
        assertFalse(toolBoxOut())

        touch(MotionEvent.TOOL_TYPE_STYLUS, listOf(Offset(340f, 395f)))
        assertTrue("a pen's tap on it covers it again, and begins nothing", kept().single().stroke.covers)
        assertFalse(toolBoxOut())
    }

    private fun openTheListOfWhatIsMarked() {
        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_annotations)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    /** How much of where the test draws its line is other than the bare pages are. */
    private fun inkSeen(): Int {
        val seen = compose.onNodeWithTag(EpubTags.KEPT_INK).captureToImage().asAndroidBitmap()
        val bare = seen.getPixel(BARE, BARE)
        return (280 until 400).sumOf { x -> (380 until 410).count { y -> seen.getPixel(x, y) != bare } }
    }

    @Test
    fun whatWasDrawnIsListedAmongWhatIsMarkedAndChoosingItOnScreenHasItBlinkWhereItIs() {
        show()
        begin()
        drawAcross()
        begin()
        settle()
        val drawn = kept().single()
        assertTrue("the line is on the pages", inkSeen() > 0)

        openTheListOfWhatIsMarked()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag(EpubTags.drawnListed(drawn.id)).assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()

        assertTrue("the pages are sent nowhere: they show it already", session.returnedTo.isEmpty())
        assertTrue("and what is drawn on them stays until it blinks", inkSeen() > 0)
        compose.mainClock.advanceTimeBy(BLINKS_AFTER_MILLIS)
        assertEquals("it is out for as long as a blink lasts", 0, inkSeen())
        compose.mainClock.advanceTimeBy(BLINK_OVER_MILLIS)
        assertTrue("and is back as it was", inkSeen() > 0)
    }

    @Test
    fun choosingWhatWasDrawnOnPagesNotOnScreenGoesToThem() {
        show()
        begin()
        drawAcross()
        begin()
        settle()
        val drawn = kept().single()
        // The pages turn: the letter of the line is a screen away.
        lying(scrolled = 1280f)
        assertTrue(session.moves.tryEmit(place.copy(progress = 0.2f)))
        settle()

        openTheListOfWhatIsMarked()
        compose.onNodeWithTag(EpubTags.drawnListed(drawn.id)).assertIsDisplayed().performClick()
        compose.waitForIdle()

        assertEquals(listOf(drawn.location), session.returnedTo)
    }

    @Test
    fun whatWasDrawnCanBeDeletedFromTheList() {
        show()
        begin()
        drawAcross()
        begin()
        settle()

        openTheListOfWhatIsMarked()
        compose.onNodeWithContentDescription(context.getString(R.string.annotation_delete)).performClick()
        settle()

        assertTrue(kept().isEmpty())
        compose.onNodeWithText(context.getString(R.string.annotations_empty)).assertIsDisplayed()
    }
}
