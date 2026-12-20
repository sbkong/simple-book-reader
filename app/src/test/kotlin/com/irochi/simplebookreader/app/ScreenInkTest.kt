package com.irochi.simplebookreader.app

import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.NothingInTheFile
import com.irochi.simplebookreader.app.epub.ScreenInk
import com.irochi.simplebookreader.app.epub.StrokesOnScreen
import com.irochi.simplebookreader.app.epub.Words
import com.irochi.simplebookreader.domain.annotation.InkScreen
import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.ScreenBox
import com.irochi.simplebookreader.domain.annotation.WordsOnScreen
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.EpubLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the tools of a book with pages do on an EPUB's screen with the text under a line. */
@RunWith(RobolectricTestRunner::class)
class ScreenInkTest {
    private val place = EpubLocation("{\"href\":\"c1.xhtml\"}", 0.1f)
    private val pages = FakeInkPages()
    private val inked = StrokesOnScreen(pages, betweenAsks = 0)
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val desk = AnnotationDesk(BookId("e1"), InMemoryJournal(), NothingInTheFile, scope, InMemoryPens())
    private val marked = mutableListOf<MarkedText>()
    private val ink = ScreenInk(desk, Words(inked, scope) { marked += it })
    private val screen = InkScreen(1000f, 600f)

    /** A line on the screen from one spot to another, as the desk has it on its page. */
    private fun along(from: Pair<Float, Float>, to: Pair<Float, Float>): List<PagePoint> =
        listOf(checkNotNull(screen.onPage(from.first, from.second)), checkNotNull(screen.onPage(to.first, to.second)))

    @Test
    fun theTextUnderALineIsAskedOfThePagesBetweenWhereItBeganAndEndedAndBoxedOnTheDesksPage() = runTest {
        inked.size = IntSize(1000, 600)
        inked.settle(sure = true)
        // Two lines of words; a box that is nothing, and one off the desk's page, are left out.
        val boxes = listOf(
            ScreenBox(300f, 380f, 420f, 410f),
            ScreenBox(100f, 410f, 200f, 440f),
            ScreenBox(50f, 50f, 50f, 80f),
            ScreenBox(-5000f, 0f, -4000f, 30f),
        )
        pages.words = WordsOnScreen(place, "quick brown fox", boxes)

        val found = ink.textAlong(InkScreen.PAGE, along(300f to 395f, 200f to 425f))

        val (from, to) = pages.wordsAsked.single()
        assertEquals(300f, from.first, 0.01f)
        assertEquals(425f, to.second, 0.01f)
        val first = checkNotNull(screen.onPage(300f, 380f))
        val last = checkNotNull(screen.onPage(420f, 410f))
        assertEquals(2, found.size)
        assertEquals(ContentBounds(first.x, first.y, last.x, last.y), found.first())
    }

    @Test
    fun whereNoWordsLieUnderALineOrThePagesHaveNotYetSaidHowTheyLieThereIsNothingToMark() = runTest {
        assertTrue("no screen yet", ink.textAlong(InkScreen.PAGE, along(300f to 395f, 380f to 395f)).isEmpty())
        ink.markTextAlong(InkScreen.PAGE, along(300f to 395f, 380f to 395f))
        assertTrue(pages.wordsAsked.isEmpty())

        inked.size = IntSize(1000, 600)
        inked.settle(sure = true)
        pages.words = null
        assertTrue(ink.textAlong(InkScreen.PAGE, along(300f to 395f, 380f to 395f)).isEmpty())
        ink.markText(InkScreen.PAGE, along(1f to 1f, 2f to 2f).first(), along(1f to 1f, 2f to 2f).last())

        assertTrue(marked.isEmpty())
        assertEquals(2, pages.wordsAsked.size)
    }

    @Test
    fun wordsUnderTheHighlightersLineAreHandedOnToBeMarked() = runTest {
        inked.size = IntSize(1000, 600)
        inked.settle(sure = true)
        val words = WordsOnScreen(place, "quick", listOf(ScreenBox(300f, 380f, 420f, 410f)))
        pages.words = words

        ink.markTextAlong(InkScreen.PAGE, along(300f to 395f, 380f to 395f))

        assertEquals(listOf(MarkedText(place, "quick", chapter = null, wantsNote = false)), marked)
    }
    @Test
    fun theNoteToolAsksForANoteAboutTheWordUnderItAndForNoneWhereThePagesHaveNoLetter() = runTest {
        inked.size = IntSize(1000, 600)
        inked.settle(sure = true)
        val text = JSONObject().put("before", "The quick br").put("highlight", "o").put("after", "wn fox")
        val there = EpubLocation(JSONObject().put("href", "c1.xhtml").put("text", text).toString(), 0.1f)
        pages.letter = LetterOnScreen(there, 300f, 380f, 20f)

        ink.askNote(InkScreen.PAGE, checkNotNull(screen.onPage(305f, 390f)))

        val (across, down) = pages.lettersAsked.single()
        assertEquals(305f, across, 0.01f)
        assertEquals(390f, down, 0.01f)
        val noted = marked.single()
        assertEquals("brown", noted.text)
        assertTrue(noted.wantsNote)

        pages.letter = null
        ink.askNote(InkScreen.PAGE, checkNotNull(screen.onPage(305f, 390f)))
        assertEquals(1, marked.size)
    }

}
