package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.LocalFloatTop
import com.irochi.simplebookreader.app.epub.EpubInkViewModel
import com.irochi.simplebookreader.app.epub.EpubMarksViewModel
import com.irochi.simplebookreader.app.epub.EpubReaderScreen
import com.irochi.simplebookreader.app.epub.EpubReaderViewModel
import com.irochi.simplebookreader.app.epub.EpubStorage
import com.irochi.simplebookreader.app.epub.EpubTags
import com.irochi.simplebookreader.app.epub.EpubTools
import com.irochi.simplebookreader.app.epub.InkTool
import com.irochi.simplebookreader.app.epub.MarkStamp
import com.irochi.simplebookreader.app.epub.pageWidthOf
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.Side
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Drawing by hand on the pages of an EPUB. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp")
class EpubInkScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val inks = InMemoryEpubInks()
    private val pens = InMemoryPens()
    private val book = Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(80), 1L)
    private val session = FakeEpubSession()
    private var made = 0

    private fun show() {
        runBlocking { library.add(book) }
        val storage = EpubStorage(library, InMemoryEpubLocations(), InMemoryTypography(), InMemoryBookmarks())
        val marks = EpubMarksViewModel(book.id, InMemoryEpubHighlights())
        val ink = EpubInkViewModel(book.id, inks, pens, MarkStamp(newId = { "i${++made}" }, now = { 9L }))
        val tools = EpubTools({ _, _ -> session }, marks, ink) { }
        val reader = EpubReaderViewModel(book.id, storage)
        compose.setContent {
            CompositionLocalProvider(LocalFloatTop provides floatTop.dp) {
                EpubReaderScreen(reader, tools, onClose = {})
            }
        }
        compose.waitForIdle()
    }

    /** How tall the row of open books is that floats over the top of the book; nothing while none does. */
    private var floatTop = 0

    @Test
    fun whereTheRowOfOpenBooksFloatsOverTheBookTheToolsComeUnderItAndNotBehindIt() {
        floatTop = ROW_OF_OPEN_BOOKS
        show()

        compose.onNodeWithTag(EpubTags.INK).performClick()
        compose.waitForIdle()

        val bar = compose.onNodeWithTag(EpubTags.INK_BAR).fetchSemanticsNode().boundsInRoot
        val under = with(compose.density) { ROW_OF_OPEN_BOOKS.dp.toPx() }
        assertTrue("the tools begin at ${bar.top}, the row ends at $under", bar.top >= under)
        // In a row with the plates of the book's own buttons, and as tall as they are.
        val buttons = compose.onNodeWithTag(BookTags.TOP_BAR).fetchSemanticsNode().boundsInRoot
        val plate = compose.onNodeWithTag(AnnotateTags.TOOL_BOX).fetchSemanticsNode().boundsInRoot
        assertEquals(buttons.top to buttons.bottom, plate.top to plate.bottom)
    }

    private fun area() = compose.onNodeWithTag(EpubTags.INK_AREA)

    private fun drawAcross() {
        area().performTouchInput {
            down(Offset(100f, 200f))
            moveTo(Offset(140f, 190f))
            moveTo(Offset(180f, 200f))
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun theToolsAndTheAreaToDrawOnAppearWhenTheReaderBeginsAndGoWhenTheyAreDone() {
        show()
        compose.onNodeWithTag(EpubTags.INK_BAR).assertDoesNotExist()

        compose.onNodeWithTag(EpubTags.INK).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(EpubTags.INK_BAR).assertIsDisplayed()
        area().assertIsDisplayed()
        compose.onNodeWithTag(EpubTags.INK_UNDO).assertIsNotEnabled()

        compose.onNodeWithTag(EpubTags.INK_DONE).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(EpubTags.INK_BAR).assertDoesNotExist()
        area().assertDoesNotExist()
    }

    @Test
    fun aLineDrawnOnThePagesIsKeptTiedToItsLetterAndThePagesAreToldToDrawIt() {
        show()
        compose.onNodeWithTag(EpubTags.INK).performClick()

        drawAcross()

        val kept = inks.kept(book.id).single()
        assertEquals("the line starts on its letter's corner", 0f, kept.spots.first().x, 0.001f)
        assertEquals(3, kept.spots.size)
        assertEquals(listOf(kept), session.ink.shown)
        assertEquals(listOf(140f to 195f), session.ink.lettersAsked)
    }

    @Test
    fun theLastLineIsTakenBackAndTheEraserRubsOutWhatLiesUnderIt() {
        show()
        compose.onNodeWithTag(EpubTags.INK).performClick()
        drawAcross()
        drawAcross()

        compose.onNodeWithTag(EpubTags.INK_UNDO).performClick()
        compose.waitForIdle()
        assertEquals(listOf("i1"), inks.kept(book.id).map { it.id })

        session.ink.under = setOf("i1")
        compose.onNodeWithTag(EpubTags.inkTool(InkTool.ERASER)).performClick()
        drawAcross()

        assertTrue(inks.kept(book.id).isEmpty())
        assertTrue(session.ink.shown.isEmpty())
    }

    private fun drawingWithOnlyThePen() {
        runBlocking { pens.save(pens.kept.value.copy(penOnly = true)) }
        show()
        compose.onNodeWithTag(EpubTags.INK).performClick()
        compose.waitForIdle()
    }

    @Test
    fun withOnlyThePenAskedForAFingerDrawsNothing() {
        drawingWithOnlyThePen()

        drawAcross()

        assertTrue(inks.kept(book.id).isEmpty())
    }

    @Test
    fun withOnlyThePenAskedForAFingerReadsOnAndASwipeTurnsThePages() {
        drawingWithOnlyThePen()

        area().performTouchInput { swipe(Offset(600f, 400f), Offset(300f, 410f), durationMillis = 150) }
        area().performTouchInput { swipe(Offset(300f, 400f), Offset(600f, 390f), durationMillis = 150) }
        compose.waitForIdle()

        assertEquals("pulling the pages to the left brings in what lies to the right", Side.RIGHT, session.turned[0])
        assertEquals(listOf(Side.RIGHT, Side.LEFT), session.turned)
        assertTrue("and nothing is drawn", inks.kept(book.id).isEmpty())
    }

    @Test
    fun withOnlyThePenAskedForAQuickTapAtASideTurnsThePagesAndOneInTheMiddleDoesNot() {
        drawingWithOnlyThePen()

        area().performTouchInput { click(Offset(width - 20f, 400f)) }
        area().performTouchInput { click(Offset(20f, 400f)) }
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
        compose.onNodeWithTag(EpubTags.INK).performClick()
        compose.waitForIdle()

        area().performTouchInput { swipe(Offset(600f, 400f), Offset(300f, 410f), durationMillis = 150) }
        compose.waitForIdle()

        assertTrue(session.turned.isEmpty())
        assertEquals(1, inks.kept(book.id).size)
    }

    @Test
    fun theToolsAreThePlateAndThePicturesABookWithPagesHasAndTheOneInHandIsMarked() {
        show()
        compose.onNodeWithTag(EpubTags.INK).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(AnnotateTags.TOOL_BOX).assertIsDisplayed()
        compose.onNodeWithTag(EpubTags.inkTool(InkTool.PEN)).assertIsSelected()
        compose.onNodeWithTag(EpubTags.inkTool(InkTool.MARKER)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(EpubTags.inkTool(InkTool.MARKER)).assertIsSelected()
        compose.onNodeWithTag(EpubTags.inkTool(InkTool.PEN)).assertIsNotSelected()
    }

    @Test
    fun whileDrawingThePagesAreTurnedFromTheToolsAndTheBarsStayUp() {
        show()
        compose.onNodeWithTag(EpubTags.INK).performClick()
        compose.waitForIdle()

        compose.onNodeWithContentDescription(context.getString(R.string.epub_ink_turn_right)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.epub_ink_turn_left)).performClick()

        assertEquals(listOf(Side.RIGHT, Side.LEFT), session.turned)
        compose.onNodeWithTag(BookTags.CONTENTS).assertIsDisplayed()
    }

    @Test
    fun aPageIsHalfTheAreaWhereTwoColumnsStandSideBySide() {
        assertEquals(500f, pageWidthOf(IntSize(1000, 600)))
        assertEquals(600f, pageWidthOf(IntSize(600, 1000)))
    }

    private companion object {
        const val ROW_OF_OPEN_BOOKS = 48
    }
}
