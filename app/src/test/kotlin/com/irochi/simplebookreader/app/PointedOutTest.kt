package com.irochi.simplebookreader.app

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.InkWork
import com.irochi.simplebookreader.app.annotate.LocalInkWork
import com.irochi.simplebookreader.app.annotate.LocalPointedOut
import com.irochi.simplebookreader.app.annotate.PointedOut
import com.irochi.simplebookreader.app.annotate.PointedOutOn
import com.irochi.simplebookreader.app.annotate.PointingOut
import com.irochi.simplebookreader.app.annotate.StillInk
import com.irochi.simplebookreader.app.annotate.pointedOutTag
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Drafts
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * What the reader chooses in the list of what is drawn in a book is pointed out on its page: it
 * blinks, going out and coming back a few times, and then the page is as it was. What was in the
 * book's file all along cannot go out, and has a frame blink around it instead.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class PointedOutTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val pointed = PointedOut()
    private val red = InkColor(0xFFD32F2F.toInt())

    private fun line(page: Int, y: Float = 0.5f) = PageAnnotation.Ink(
        PageIndex(page),
        Stroke(listOf(PagePoint(0.3f, y), PagePoint(0.7f, y)), red, 0.02f, PenKind.BALLPOINT),
    )

    private val first = line(0)
    private val other = line(0, y = 0.8f)
    private val second = line(1)

    /** Two white pages 200 x 200 side by side, the first and the second of a book, with three red lines drawn. */
    private fun showPages() {
        val state = DeskState(drafts = Drafts.waiting(listOf(first, other, second)))
        val work = InkWork(Dispatchers.Unconfined, afterMillis = 0)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalPointedOut provides pointed, LocalInkWork provides work) {
                    PointingOut(pointed)
                    Row {
                        listOf(0, 1).forEach { page ->
                            Box(Modifier.size(200.dp).background(Color.White).testTag("paper$page")) {
                                StillInk(PageIndex(page), ContentBounds.WHOLE_PAGE, state, Modifier.size(200.dp))
                                PointedOutOn(PageIndex(page), ContentBounds.WHOLE_PAGE, Modifier.size(200.dp))
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The picture of what is on screen just now: what waits to be drawn is drawn first, the clock standing still. */
    private fun picture(tag: String): Bitmap {
        compose.waitForIdle()
        return compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
    }

    private fun count(picture: Bitmap, among: IntRange = 0 until picture.height, isSo: (Int) -> Boolean): Int =
        among.sumOf { y -> (0 until picture.width).count { x -> isSo(picture.getPixel(x, y)) } }

    /** How many spots of [picture] are of the theme's own colour, which a frame is drawn in. */
    private fun framed(picture: Bitmap): Int = count(picture, isSo = ::isOfTheTheme)

    /** How many red spots are in the upper part of [picture], where the line across the middle lies, or the lower. */
    private fun inked(picture: Bitmap, lower: Boolean = false): Int {
        val rows = if (lower) LOWER_FROM until picture.height else 0 until LOWER_FROM
        return count(picture, rows, ::isRed)
    }

    private fun isRed(colour: Int) =
        android.graphics.Color.red(colour) > 180 && android.graphics.Color.green(colour) < 90

    private fun isOfTheTheme(colour: Int): Boolean =
        abs(android.graphics.Color.red(colour) - THEME_RED) < NEAR &&
            abs(android.graphics.Color.green(colour) - THEME_GREEN) < NEAR &&
            abs(android.graphics.Color.blue(colour) - THEME_BLUE) < NEAR

    /** Asks for [lines] to be pointed out, as choosing them in the list does, and lets the screen hear of it. */
    private fun pointAt(vararg lines: PageAnnotation, ofFile: Boolean = false) {
        pointed.at(lines.toList(), ofFile)
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeByFrame()
    }

    /** Lets [millis] pass and says whether a blink is on. */
    private fun blinkedAfter(millis: Long): Boolean {
        compose.mainClock.advanceTimeBy(millis)
        return pointed.blinked
    }

    @Test
    fun itBlinksThreeTimesAndThenNothingIsPointedOutAnyMore() {
        showPages()
        compose.mainClock.autoAdvance = false

        pointAt(first)

        // A moment for the page to come up, then out and back three times over.
        val seen = listOf(420L, 330L, 270L, 330L, 270L, 600L).map(::blinkedAfter)
        assertEquals(listOf(true, false, true, false, true, false), seen)
        assertTrue("and it is over", pointed.marks.isEmpty())
    }

    @Test
    fun whatTheReaderDrewGoesOutItselfAndComesBackAndNothingElseOnThePageDoes() {
        showPages()
        compose.mainClock.autoAdvance = false
        val before = picture("paper0")
        assertTrue(inked(before) > LINE_AT_LEAST && inked(before, lower = true) > LINE_AT_LEAST)

        val nextBefore = inked(picture("paper1"))
        pointAt(first)
        assertTrue(blinkedAfter(420))

        val out = picture("paper0")
        assertEquals("the line pointed out is gone", 0, inked(out))
        assertEquals("the other line on the page stays", inked(before, lower = true), inked(out, lower = true))
        assertEquals("no frame is drawn around it", 0, framed(out))
        assertEquals("the next page is as it was", nextBefore, inked(picture("paper1")))

        assertFalse(blinkedAfter(330))
        assertEquals("and it is back", inked(before), inked(picture("paper0")))
    }

    @Test
    fun aStretchOnTheNextPageGoesOutAtTheSameTime() {
        showPages()
        compose.mainClock.autoAdvance = false

        pointAt(first, second)
        assertTrue(blinkedAfter(420))

        assertEquals(0, inked(picture("paper0")))
        assertEquals(0, inked(picture("paper1")))
    }

    @Test
    fun whatWasInTheBooksFileAllAlongHasAFrameBlinkAroundItOnItsOwnPage() {
        showPages()
        compose.mainClock.autoAdvance = false
        assertEquals(0, framed(picture("paper0")))

        pointAt(first, ofFile = true)
        assertTrue(blinkedAfter(420))

        val page = picture("paper0")
        assertTrue("a frame is drawn: ${framed(page)}", framed(page) > FRAME_AT_LEAST)
        // Around the line, a little way out from it: above its middle, and not out by the page's corner.
        assertTrue(isOfTheTheme(page.getPixel(page.width / 2, page.height / 2 - MARK_ABOVE)))
        assertFalse(isOfTheTheme(page.getPixel(CORNER, CORNER)))
        assertTrue("what is drawn over the page is not put out for it", inked(page) > LINE_AT_LEAST)
        assertEquals("the other page has no frame", 0, framed(picture("paper1")))

        assertFalse(blinkedAfter(330))
        assertEquals("between blinks the page is as it was", 0, framed(picture("paper0")))
    }

    @Test
    fun askedForSomethingElseMeanwhileTheBlinkingBeginsAnewForThat() {
        showPages()
        compose.mainClock.autoAdvance = false
        pointAt(first)
        assertTrue(blinkedAfter(420))

        pointAt(second)
        compose.mainClock.advanceTimeByFrame()

        assertFalse("the first is back at once", pointed.blinked)
        assertEquals(listOf(second), pointed.marks)
        assertTrue(blinkedAfter(420))
        assertTrue(inked(picture("paper0")) > LINE_AT_LEAST)
        assertEquals(0, inked(picture("paper1")))
    }

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b10"), "Ten", BookFormat.PDF, PageCount(10), 2L)
    private var desk: AnnotationDesk? = null

    private fun showBook(pages: FakePages) {
        runBlocking { library.add(book) }
        val storage = ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
        val unconfined = CoroutineScope(Dispatchers.Unconfined)
        val tools = ReaderTools(
            openPages = { pages },
            onExport = {},
            deskFor = { book, file ->
                AnnotationDesk(book.id, InMemoryJournal(), file, unconfined, InMemoryPens()).also { desk = it }
            },
        )
        val reader = ReaderViewModel(book.id, storage)
        compose.setContent { MaterialTheme { ReaderScreen(reader, tools, onClose = {}) } }
        compose.waitForIdle()
    }

    private fun openTheListOfWhatIsDrawn() {
        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_annotations)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun choosingSomethingOfTheFileInTheListGoesToItsPageAndBlinksAFrameAroundItThere() {
        val pages = FakePages()
        val sixth = PageIndex.ofPageNumber(6)
        pages.annotations.inFile += PageAnnotation.Note(sixth, PagePoint(0.5f, 0.5f), "look again")
        showBook(pages)
        openTheListOfWhatIsDrawn()
        compose.mainClock.autoAdvance = false

        compose.onNodeWithText("look again", substring = true).assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(420)

        compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertTextEquals("6 / 10")
        val on = framed(picture(pointedOutTag(sixth)))
        compose.mainClock.advanceTimeBy(330)
        val off = framed(picture(pointedOutTag(sixth)))
        assertTrue("for a blink a frame is drawn on the page: $on against $off", on > off + FRAME_AT_LEAST)
    }

    @Test
    fun choosingSomethingTheReaderDrewInTheListGoesToItsPageAndItBlinksThereItself() {
        val fourth = PageIndex.ofPageNumber(4)
        showBook(FakePages())
        checkNotNull(desk).drew(line(fourth.value))
        compose.waitForIdle()
        openTheListOfWhatIsDrawn()
        compose.mainClock.autoAdvance = false

        compose.onNodeWithText(context.getString(R.string.book_page, 4), substring = true).performClick()
        compose.mainClock.advanceTimeBy(420)

        compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertTextEquals("4 / 10")
        val out = picture(pointedOutTag(fourth))
        compose.mainClock.advanceTimeBy(330)
        val back = picture(pointedOutTag(fourth))
        assertEquals("for a blink the line is gone", 0, count(out, isSo = ::isRed))
        assertTrue("and then it is back: ${count(back, isSo = ::isRed)}", count(back, isSo = ::isRed) > LINE_AT_LEAST)
        assertEquals("with no frame at any time", 0, framed(out) + framed(back))
    }

    private companion object {
        // The theme's own colour where no look is chosen.
        const val THEME_RED = 0x67
        const val THEME_GREEN = 0x50
        const val THEME_BLUE = 0xA4
        const val NEAR = 12
        const val FRAME_AT_LEAST = 40
        const val LINE_AT_LEAST = 100

        // One line lies across the middle of a page 200 tall and another well below it.
        const val LOWER_FROM = 130

        // The line is 4 thick on a page 200 across; the frame runs 8 out from it.
        const val MARK_ABOVE = 10
        const val CORNER = 5
    }
}
