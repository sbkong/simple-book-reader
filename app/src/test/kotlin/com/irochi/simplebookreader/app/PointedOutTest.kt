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
import com.irochi.simplebookreader.app.annotate.LocalPointedOut
import com.irochi.simplebookreader.app.annotate.PointedOut
import com.irochi.simplebookreader.app.annotate.PointedOutOn
import com.irochi.simplebookreader.app.annotate.PointingOut
import com.irochi.simplebookreader.app.annotate.pointedOutTag
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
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
 * What the reader chooses in the list of what is drawn in a book is pointed out on its page: a
 * mark around it goes on and off a few times, and then the page is as it was.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class PointedOutTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val pointed = PointedOut()
    private val black = InkColor(-16777216)

    private fun line(page: Int) = PageAnnotation.Ink(
        PageIndex(page),
        Stroke(listOf(PagePoint(0.3f, 0.5f), PagePoint(0.7f, 0.5f)), black, 0.01f, PenKind.BALLPOINT),
    )

    /** Two white pages 200 x 200 side by side, the first and the second of a book. */
    private fun showPages() {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalPointedOut provides pointed) {
                    PointingOut(pointed)
                    Row {
                        listOf(0, 1).forEach { page ->
                            Box(Modifier.size(200.dp).background(Color.White).testTag("paper$page")) {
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

    /** How many spots of [picture] are of the theme's own colour, which the mark is drawn in. */
    private fun marked(picture: Bitmap): Int =
        (0 until picture.height).sumOf { y ->
            (0 until picture.width).count { x -> isOfTheTheme(picture.getPixel(x, y)) }
        }

    private fun isOfTheTheme(colour: Int): Boolean =
        abs(android.graphics.Color.red(colour) - THEME_RED) < NEAR &&
            abs(android.graphics.Color.green(colour) - THEME_GREEN) < NEAR &&
            abs(android.graphics.Color.blue(colour) - THEME_BLUE) < NEAR

    /** Asks for [lines] to be pointed out, as choosing them in the list does, and lets the screen hear of it. */
    private fun pointAt(vararg lines: PageAnnotation) {
        pointed.at(lines.toList())
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeByFrame()
    }

    /** Lets [millis] pass and says whether the mark is on. */
    private fun litAfter(millis: Long): Boolean {
        compose.mainClock.advanceTimeBy(millis)
        return pointed.lit
    }

    @Test
    fun theMarkGoesOnAndOffThreeTimesAndThenNothingIsPointedOutAnyMore() {
        showPages()
        compose.mainClock.autoAdvance = false

        pointAt(line(0))

        // A moment for the page to come up, then on and off three times over.
        val seen = listOf(450L, 350L, 250L, 350L, 300L, 600L).map(::litAfter)
        assertEquals(listOf(true, false, true, false, true, false), seen)
        assertTrue("and it is over", pointed.marks.isEmpty())
    }

    @Test
    fun whileItIsOnTheMarkIsDrawnAroundWhatIsPointedOutOnItsOwnPageOnly() {
        showPages()
        compose.mainClock.autoAdvance = false
        assertEquals(0, marked(picture("paper0")))

        pointAt(line(0))
        assertTrue(litAfter(450))

        val page = picture("paper0")
        assertTrue("a frame is drawn: ${marked(page)}", marked(page) > FRAME_AT_LEAST)
        // Around the line, a little way out from it: above its left end, and not out by the page's corner.
        assertTrue(isOfTheTheme(page.getPixel(page.width / 2, page.height / 2 - MARK_ABOVE)))
        assertFalse(isOfTheTheme(page.getPixel(CORNER, CORNER)))
        assertEquals("the other page has nothing pointed out on it", 0, marked(picture("paper1")))

        assertFalse(litAfter(350))
        assertEquals("off, the page is as it was", 0, marked(picture("paper0")))
    }

    @Test
    fun aStretchOnTheNextPageIsMarkedThereAtTheSameTime() {
        showPages()
        compose.mainClock.autoAdvance = false

        pointAt(line(0), line(1))
        assertTrue(litAfter(450))

        assertTrue(marked(picture("paper0")) > FRAME_AT_LEAST)
        assertTrue(marked(picture("paper1")) > FRAME_AT_LEAST)
    }

    @Test
    fun askedForSomethingElseMeanwhileTheBlinkingBeginsAnewForThat() {
        showPages()
        compose.mainClock.autoAdvance = false
        pointAt(line(0))
        assertTrue(litAfter(450))

        pointAt(line(1))
        compose.mainClock.advanceTimeByFrame()

        assertFalse("the first is put out at once", pointed.lit)
        assertEquals(listOf(line(1)), pointed.marks)
        assertTrue(litAfter(450))
        assertEquals(0, marked(picture("paper0")))
        assertTrue(marked(picture("paper1")) > FRAME_AT_LEAST)
    }

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b10"), "Ten", BookFormat.PDF, PageCount(10), 2L)

    private fun showBook(pages: FakePages) {
        runBlocking { library.add(book) }
        val storage = ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
        val tools = ReaderTools(
            openPages = { pages },
            onExport = {},
            deskFor = { book, file ->
                AnnotationDesk(book.id, InMemoryJournal(), file, CoroutineScope(Dispatchers.Unconfined), InMemoryPens())
            },
        )
        val reader = ReaderViewModel(book.id, storage)
        compose.setContent { MaterialTheme { ReaderScreen(reader, tools, onClose = {}) } }
        compose.waitForIdle()
    }

    @Test
    fun choosingSomethingInTheListOfWhatIsDrawnGoesToItsPageAndBlinksAMarkAroundItThere() {
        val pages = FakePages()
        val sixth = PageIndex.ofPageNumber(6)
        pages.annotations.inFile += PageAnnotation.Note(sixth, PagePoint(0.5f, 0.5f), "look again")
        showBook(pages)
        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_annotations)).performScrollTo().performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        compose.onNodeWithText("look again", substring = true).assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(450)

        compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertTextEquals("6 / 10")
        val lit = marked(picture(pointedOutTag(sixth)))
        compose.mainClock.advanceTimeBy(350)
        val dark = marked(picture(pointedOutTag(sixth)))
        assertTrue("on, a frame is drawn on the page: $lit against $dark", lit > dark + FRAME_AT_LEAST)
    }

    private companion object {
        // The theme's own colour where no look is chosen.
        const val THEME_RED = 0x67
        const val THEME_GREEN = 0x50
        const val THEME_BLUE = 0xA4
        const val NEAR = 12
        const val FRAME_AT_LEAST = 40

        // The line is 2 thick on a page 200 across; the frame runs 8 out from it.
        const val MARK_ABOVE = 9
        const val CORNER = 5
    }
}
