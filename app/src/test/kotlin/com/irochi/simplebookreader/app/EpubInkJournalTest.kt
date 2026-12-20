package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.epub.EpubInkJournal
import com.irochi.simplebookreader.app.epub.MarkStamp
import com.irochi.simplebookreader.app.epub.OnScreen
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.InkScreen
import com.irochi.simplebookreader.domain.annotation.InkStamp
import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageLying
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.ShownStroke
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.tiedTo
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where what a desk has on an EPUB's screen is kept: tied to letters, and only what has changed. */
class EpubInkJournalTest {
    private val book = BookId("e1")
    private val screen = InkScreen(1000f, 600f)
    private val lying = PageLying(0f, 1000f, 600f, 20f, 5000f)
    private val letter = LetterOnScreen(EpubLocation("{\"href\":\"c1.xhtml\"}", 0.1f), 100f, 200f, 20f)
    private val strokes = InMemoryTiedStrokes()
    private val pages = FakeInkPages().apply { letter = this@EpubInkJournalTest.letter }
    private var ids = 0
    private var now = OnScreen(screen, lying, emptyList())
    private val setAs = EpubTypography(120, EpubFont.SERIF, LineSpacing.WIDE)
    private val journal = EpubInkJournal(strokes, pages, MarkStamp(newId = { "s${++ids}" }, now = { 7L })) { now }

    /** A level line on the screen from [x] to 100 pixels further, [y] pixels down. */
    private fun line(x: Float, y: Float): PageAnnotation.Ink {
        val points = listOf(checkNotNull(screen.onPage(x, y)), checkNotNull(screen.onPage(x + 100f, y)))
        val stroke = Stroke(points, InkColor(0xFF1447FF.toInt()), 0.001f, PenKind.BALLPOINT)
        return PageAnnotation.Ink(InkScreen.PAGE, stroke)
    }

    /** A line already kept and put on the screen. */
    private fun shown(id: String, x: Float, y: Float): ShownStroke {
        val there = line(x, y)
        return ShownStroke(there.tiedTo(letter, screen, InkStamp(id, 1L)), there)
    }

    @Test
    fun whatLiesOnTheScreenIsWhatWaitsAndWithNothingChangedNothingIsWritten() = runTest {
        now = OnScreen(screen, lying, listOf(shown("a", 140f, 190f), shown("b", 300f, 400f)))

        val waiting = journal.waiting(book)
        journal.replace(book, waiting)

        assertEquals(now.shown.map { it.shown }, waiting)
        assertTrue(strokes.changes.isEmpty())
        assertTrue(pages.lettersAsked.isEmpty())
    }

    @Test
    fun aLineDrawnIsTiedToTheLetterNearestItsMiddleAndKeptAsTheTextIsSetJustNow() = runTest {
        journal.setAs = setAs
        val drawn = line(140f, 190f)
        assertTrue(journal.waiting(book).isEmpty())

        journal.replace(book, listOf(drawn))

        val (askedAcross, askedDown) = pages.lettersAsked.single()
        assertEquals(190f, askedAcross, 0.01f)
        assertEquals(190f, askedDown, 0.01f)
        val (gone, fresh) = strokes.changes.single()
        assertTrue(gone.isEmpty())
        assertEquals(drawn.tiedTo(letter, screen, InkStamp("s1", 7L), setAs), fresh.single())
        // Written once: the same lines handed over again are nothing new.
        journal.replace(book, listOf(drawn))
        assertEquals(1, strokes.changes.size)
    }

    @Test
    fun aLineTakenAwayIsForgottenAndAMovedOneIsForgottenAndTiedAnewInOneStep() = runTest {
        val first = shown("a", 140f, 190f)
        val second = shown("b", 300f, 400f)
        now = OnScreen(screen, lying, listOf(first, second))
        assertEquals(2, journal.waiting(book).size)
        val moved = line(500f, 300f)

        journal.replace(book, listOf(first.shown, moved))

        val (gone, fresh) = strokes.changes.single()
        assertEquals(setOf("b"), gone)
        assertEquals(listOf("s1"), fresh.map { it.id })

        // Taken back: the moved line goes by the id it was kept under just now.
        journal.replace(book, listOf(first.shown))
        assertEquals(setOf("s1") to emptyList<Any>(), strokes.changes.last())
    }

    @Test
    fun whereThePagesHaveNoLetterNothingIsKeptOfALineAndWhatElseChangedStillIs() = runTest {
        now = OnScreen(screen, lying, listOf(shown("a", 140f, 190f)))
        assertEquals(1, journal.waiting(book).size)
        pages.letter = null

        journal.replace(book, listOf(line(500f, 300f)))

        assertEquals(setOf("a") to emptyList<Any>(), strokes.changes.single())
    }

    @Test
    fun beforeThePagesHaveSaidWhereAnythingStandsNothingWaitsAndNothingIsWritten() = runTest {
        now = OnScreen(null, null, emptyList())

        assertTrue(journal.waiting(book).isEmpty())
        journal.replace(book, listOf(line(140f, 190f)))

        assertTrue(strokes.changes.isEmpty())
    }

    @Test
    fun itKnowsWhetherWhatThePagesShowIsWhatItLastHandedOverOrWrote() = runTest {
        val first = shown("a", 140f, 190f)
        now = OnScreen(screen, lying, listOf(first))
        assertFalse("nothing handed over yet", journal.holds(now))
        assertEquals(1, journal.waiting(book).size)
        assertTrue(journal.holds(now))

        journal.replace(book, listOf(first.shown, line(500f, 300f)))
        val echoed = OnScreen(screen, lying, listOf(first, shown("s1", 501f, 301f)))
        assertTrue("its own writing come back, a little moved, is nothing new", journal.holds(echoed))

        // Written and taken away faster than the pages show it: what they show meanwhile is all known.
        journal.replace(book, listOf(first.shown))
        assertTrue("a stroke taken away since, still shown", journal.holds(echoed))
        assertTrue("and then no longer", journal.holds(OnScreen(screen, lying, listOf(first))))

        val withAnother = OnScreen(screen, lying, listOf(first, shown("x", 1f, 1f)))
        assertFalse("a stroke from elsewhere", journal.holds(withAnother))
        assertFalse("pages lying otherwise", journal.holds(echoed.copy(lying = lying.copy(scrolled = 1000f))))
        assertFalse("pages turned and not yet at rest", journal.holds(OnScreen(screen, null, emptyList())))
    }
}
