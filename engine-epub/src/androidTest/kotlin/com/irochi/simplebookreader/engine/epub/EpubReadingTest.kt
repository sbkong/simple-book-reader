package com.irochi.simplebookreader.engine.epub

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.HighlightColor
import com.irochi.simplebookreader.domain.annotation.SharedBookmark
import com.irochi.simplebookreader.domain.annotation.SharedHighlight
import com.irochi.simplebookreader.domain.annotation.SharedPassage
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.Side
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EpubReadingTest {
    private val books = EpubBooks(InstrumentationRegistry.getInstrumentation().targetContext)
    private val book = SampleEpub.withChapters(6)
    private val scenario = ActivityScenario.launch(EpubTestActivity::class.java)
    private val opened = mutableListOf<EpubReading>()

    @After
    fun tearDown() {
        scenario.onActivity { activity -> opened.forEach { it.hide(activity.supportFragmentManager) } }
        opened.forEach { it.close() }
        scenario.close()
    }

    private fun read(from: EpubLocation? = null, typography: EpubTypography = EpubTypography.DEFAULT): EpubReading {
        val reading = runBlocking { checkNotNull(books.read(book.path, from)) }
        opened += reading
        scenario.onActivity { reading.show(it.supportFragmentManager, it.containerId, typography) }
        return reading
    }

    private fun EpubReading.place(): EpubLocation = runBlocking { withTimeout(TIMEOUT_MILLIS) { location.first() } }

    private fun EpubReading.placeAfter(progress: Float): EpubLocation =
        runBlocking { withTimeout(TIMEOUT_MILLIS) { location.first { it.progress > progress } } }

    private fun onScreen(action: () -> Unit) = scenario.onActivity { action() }

    @Test
    fun aBookNeverReadStartsAtTheBeginningAndTurningForwardAdvancesThroughIt() {
        val reading = read()
        val start = reading.place()
        assertTrue("starts near the beginning: ${start.progress}", start.progress < 0.1f)

        onScreen { repeat(3) { reading.next() } }
        val later = reading.placeAfter(start.progress)

        onScreen { reading.previous() }
        assertTrue("moved forward: ${later.progress}", later.progress > start.progress)
    }

    @Test
    fun aBookReopensAtThePlaceItWasLeft() {
        val first = read()
        val start = first.place()
        onScreen { repeat(4) { first.next() } }
        val left = first.placeAfter(start.progress)
        scenario.onActivity { first.hide(it.supportFragmentManager) }

        val again = read(from = left)

        assertEquals(left.progress, again.place().progress, 0.05f)
    }

    @Test
    fun pagesTakenOffTheScreenComeBackAtTheSamePlace() {
        val reading = read()
        val start = reading.place()
        onScreen { repeat(4) { reading.next() } }
        val left = reading.placeAfter(start.progress)

        scenario.onActivity {
            reading.hide(it.supportFragmentManager)
            reading.show(it.supportFragmentManager, it.containerId, EpubTypography.DEFAULT)
        }

        assertEquals(left.progress, reading.place().progress, 0.05f)
    }

    @Test
    fun theTextSettingIsAppliedWhenTheBookOpensAndWheneverItChanges() {
        val reading = read(typography = EpubTypography(150, EpubFont.SERIF, LineSpacing.WIDE))
        reading.place()
        assertEquals(1.5, checkNotNull(reading.shownFontScale()), 0.001)

        onScreen { reading.apply(EpubTypography(200, EpubFont.PUBLISHER, LineSpacing.PUBLISHER)) }

        runBlocking { withTimeout(TIMEOUT_MILLIS) { while (reading.shownFontScale() != 2.0) kotlinx.coroutines.delay(50) } }
    }

    @Test
    fun theContentsListEveryChapterAndChoosingOneGoesThere() {
        val reading = read()
        val start = reading.place()

        val contents = reading.content.tableOfContents()
        assertEquals((1..6).map { "Chapter $it" }, contents.map { it.title })
        assertTrue("all at the top level", contents.all { it.depth == 0 })

        onScreen { reading.goTo(checkNotNull(contents[3].target)) }

        val there = reading.placeAfter(start.progress)
        assertTrue("chapter 4 of 6 is about halfway: ${there.progress}", there.progress in 0.4f..0.7f)
    }

    @Test
    fun aPlaceVisitedBeforeCanBeReturnedTo() {
        val reading = read()
        val start = reading.place()
        onScreen { repeat(5) { reading.next() } }
        val marked = reading.placeAfter(start.progress)
        onScreen { reading.goTo(checkNotNull(reading.content.tableOfContents().first().target)) }
        runBlocking { withTimeout(TIMEOUT_MILLIS) { reading.location.first { it.progress < marked.progress } } }

        onScreen { reading.goTo(marked) }

        val back = runBlocking {
            withTimeout(TIMEOUT_MILLIS) { reading.location.first { it.progress >= marked.progress - 0.01f } }
        }
        assertEquals(marked.progress, back.progress, 0.02f)
    }

    @Test
    fun searchingFindsEveryMatchFromFrontToBackWithItsSurroundingText() {
        val reading = read()
        reading.place()

        val hits = runBlocking { withTimeout(TIMEOUT_MILLIS) { reading.content.search("paragraph 5").toList() } }

        assertEquals("one in each of the six chapters", 6, hits.size)
        assertEquals(hits.map { it.target.progress }.sorted(), hits.map { it.target.progress })
        val snippet = hits.first().snippet
        assertEquals("paragraph 5", snippet.text.substring(snippet.match.start, snippet.match.end))
        assertTrue("with text around it: ${snippet.text}", snippet.text.contains("Chapter 1, paragraph 5. The quick"))
    }

    @Test
    fun searchingIgnoresLetterCaseAndFindsNothingForWordsThatAreNotThere() {
        val reading = read()
        reading.place()

        assertEquals(6, runBlocking { reading.content.search("PARAGRAPH 12").toList() }.size)
        assertEquals(0, runBlocking { reading.content.search("wolf").toList() }.size)
        assertEquals(0, runBlocking { reading.content.search("   ").toList() }.size)
    }

    @Test
    fun aFoundPlaceCanBeShown() {
        val reading = read()
        val start = reading.place()
        val fourth = runBlocking { reading.content.search("Chapter 4, paragraph 9").toList() }.single()

        onScreen { reading.found.show(fourth.target) }

        // The engine reports the start of the screen it shows, so the place is the screen of chapter 4
        // that holds the match, not the match itself.
        val there = runBlocking {
            withTimeout(TIMEOUT_MILLIS) { reading.location.first { it.locator.contains("chapter4.xhtml") } }
        }
        assertTrue("moved from the start: ${there.progress}", there.progress > start.progress)
        assertTrue("the match is in chapter 4: ${fourth.target.locator}", fourth.target.locator.contains("chapter4.xhtml"))
        assertTrue("at or before the match: ${there.progress}", there.progress <= fourth.target.progress)
    }

    private fun fromAnotherReader(file: String, progression: Float? = 0f) = SharedHighlight(
        "h1",
        SharedPassage(file, "quick brown fox", "The ", " jumps", progression),
        HighlightColor.GREEN,
        "a note",
        null,
        5L,
    )

    private fun EpubReading.inPage(javascript: String): String =
        runBlocking(Dispatchers.Main) { marks.script(javascript) }.orEmpty().trim('"')

    private fun EpubReading.drawnMarks(): String = inPage(
        "Array.from(document.querySelectorAll('[data-group=marks] [class^=r2-highlight]'))" +
            ".map(d => d.style.backgroundColor).join(';')",
    )

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + TIMEOUT_MILLIS
        while (!condition()) {
            assertTrue("timed out waiting for $what", System.currentTimeMillis() < deadline)
            Thread.sleep(POLL_MILLIS)
        }
    }

    @Test
    fun aHighlightFromAnotherReaderIsPlacedInTheFileItNamesAndGoesBackOutTheSame() {
        val reading = read()

        val third = checkNotNull(reading.content.exchange.received(fromAnotherReader("OEBPS/chapter3.xhtml", 0.5f)))

        assertEquals("quick brown fox", third.text)
        assertEquals("Chapter 3", third.chapter)
        assertEquals("a note", third.note)
        assertEquals("half way through the third of six files", 2.5f / 6, third.location.progress, 0.001f)
        // The book's own contents supplied the chapter title the other reader left out.
        assertEquals(fromAnotherReader("OEBPS/chapter3.xhtml", 0.5f).copy(chapter = "Chapter 3"), reading.content.exchange.shared(third))
        val first = checkNotNull(reading.content.exchange.received(fromAnotherReader("OEBPS/chapter1.xhtml", null)))
        assertEquals(0f, first.location.progress)
        assertNull(reading.content.exchange.received(fromAnotherReader("OEBPS/no-such-file.xhtml")))
        assertNull(reading.content.exchange.shared(third.copy(location = EpubLocation("not an address", 0f))))
        assertEquals(SampleEpub.TITLE, reading.content.exchange.about().title)
        assertEquals("urn:uuid:11111111-2222-3333-4444-555555555555", reading.content.exchange.about().identifier)
    }

    @Test
    fun aBookmarkGoesOutWithItsFileAndChapterAndABookmarkFromAnotherReaderIsPlacedInThisBook() {
        val reading = read()
        val theirs = SharedBookmark("bm", "OEBPS/chapter4.xhtml", 0.5f, null, 7L)

        val place = checkNotNull(reading.content.exchange.placeOf(theirs))
        assertEquals("half way through the fourth of six files", 3.5f / 6, place.progress, 0.001f)

        val ours = Bookmark(BookId("b"), BookmarkPlace.Epub(place), 9L)
        val shared = checkNotNull(runBlocking { reading.content.exchange.shared(ours) })
        assertEquals("OEBPS/chapter4.xhtml", shared.source)
        val quote = checkNotNull(shared.quote) { "the words at the place go with it" }
        assertTrue("some words, not a whole chapter: '$quote'", quote.isNotBlank() && quote.length <= 80)
        assertEquals(0.5f, checkNotNull(shared.progression), 0.001f)
        assertEquals("Chapter 4", shared.chapter)
        assertEquals(9L, shared.createdAt)
        val again = runBlocking { reading.content.exchange.shared(ours) }
        assertEquals("the same bookmark always gets the same id and words", shared, again)
        assertEquals(36, shared.id.length)

        assertNull(reading.content.exchange.placeOf(theirs.copy(source = "OEBPS/no-such-file.xhtml")))
        val onAPage = Bookmark(BookId("b"), BookmarkPlace.Page(PageIndex(3)), 9L)
        val nowhere = Bookmark(BookId("b"), BookmarkPlace.Epub(EpubLocation("not an address", 0f)), 9L)
        assertNull(runBlocking { reading.content.exchange.shared(onAPage) })
        assertNull(runBlocking { reading.content.exchange.shared(nowhere) })
    }

    @Test
    fun highlightsAreDrawnOverTheirWordsInTheirColourAndReplacedWhenTheListChanges() {
        val reading = read()
        reading.place()
        val green = checkNotNull(reading.content.exchange.received(fromAnotherReader("OEBPS/chapter1.xhtml")))

        onScreen { reading.marks.show(listOf(green)) }
        waitFor("the highlight to be drawn") { reading.drawnMarks().isNotEmpty() }
        assertTrue(reading.drawnMarks(), reading.drawnMarks().contains("174, 213, 129"))

        onScreen { reading.marks.show(listOf(green.copy(color = HighlightColor.BLUE))) }
        waitFor("the highlight to turn blue") { reading.drawnMarks().contains("100, 181, 246") }

        onScreen { reading.marks.show(emptyList()) }
        waitFor("the highlight to go") { reading.drawnMarks().isEmpty() }
    }

    @Test
    fun selectedWordsBecomeAMarkWithTheirChapterAndCopyingMarksNothing() {
        val reading = read()
        reading.place()
        val select = "(function(){var t=document.querySelector('p').firstChild;var r=document.createRange();" +
            "r.setStart(t,0);r.setEnd(t,9);var s=window.getSelection();s.removeAllRanges();s.addRange(r);" +
            "return s.toString();})()"

        assertTrue(reading.inPage(select).contains("Chapter 1"))
        onScreen { reading.marks.selectionChosen(SelectionChoice.NOTE) }
        val marked = runBlocking { withTimeout(TIMEOUT_MILLIS) { reading.marks.marked.first() } }

        assertEquals("Chapter 1", marked.text)
        assertEquals("Chapter 1", marked.chapter)
        assertTrue(marked.wantsNote)
        assertTrue(marked.location.locator, marked.location.locator.contains("chapter1.xhtml"))
        waitFor("the selection to be cleared") { reading.inPage("window.getSelection().toString()").isEmpty() }

        reading.inPage(select)
        onScreen { reading.marks.selectionChosen(SelectionChoice.COPY) }
        val afterCopy = runBlocking { withTimeoutOrNull(SHORT_MILLIS) { reading.marks.marked.first() } }
        assertNull("copying marks nothing", afterCopy)
    }

    @Test
    fun theBookSaysWhetherItLiesOpenAtOnePageOrTwoAsItsTextIsSet() {
        val reading = read()
        reading.place()
        waitFor("the text to be set in columns") { reading.inPage(COLUMNS).toIntOrNull() != null }
        val columns = reading.inPage(COLUMNS).toInt()

        waitFor("the book to have asked its page") { reading.openPages.across == if (columns == 2) 2 else 1 }

        assertEquals(Side.RIGHT, reading.openPages.forward)
    }

    private fun EpubReading.pageBackground(): String =
        inPage("getComputedStyle(document.documentElement).backgroundColor")

    @Test
    fun thePagesTakeTheLookChosenBeforeTheyOpenAndChangeWithIt() {
        val reading = runBlocking { checkNotNull(books.read(book.path, null)) }
        opened += reading
        reading.paper = Paper.DARK
        scenario.onActivity { reading.show(it.supportFragmentManager, it.containerId, EpubTypography.DEFAULT) }
        reading.place()

        waitFor("dark pages") { reading.pageBackground() == "rgb(0, 0, 0)" }

        onScreen { reading.paper = Paper.SEPIA }
        waitFor("sepia pages") { reading.pageBackground() !in setOf("rgb(0, 0, 0)", "rgb(255, 255, 255)", "") }

        onScreen { reading.paper = Paper.LIGHT }
        waitFor("light pages") { reading.pageBackground() == "rgb(255, 255, 255)" }
    }

    @Test
    fun theBarAlongTheBottomGoesToAPlaceByHowFarThroughTheBookItIs() {
        val reading = read()
        val start = reading.place()

        // The engine reports where the screen it shows begins, which lies at or before the place asked for.
        onScreen { reading.goToProgress(0.7f) }
        val later = reading.placeAfter(0.4f)
        assertTrue("some way before seven tenths: ${later.progress}", later.progress <= 0.71f)

        onScreen { reading.goToProgress(0f) }
        val back = runBlocking { withTimeout(TIMEOUT_MILLIS) { reading.location.first { it.progress < 0.1f } } }
        assertTrue(back.progress <= start.progress + 0.05f)
    }

    @Test
    fun theMarkOnFoundWordsCanBeTakenOff() {
        val reading = read()
        reading.place()
        val hit = runBlocking { reading.content.search("Chapter 4, paragraph 9").toList() }.single()
        onScreen { reading.found.show(hit.target) }
        runBlocking { withTimeout(TIMEOUT_MILLIS) { reading.location.first { it.locator.contains("chapter4.xhtml") } } }

        // Taking the mark off must not disturb the pages; where the reader is stays as it was.
        onScreen { reading.found.clear() }
        onScreen { reading.found.clear() }

        assertTrue(reading.place().locator.contains("chapter4.xhtml"))
    }

    @Test
    fun anUnknownTargetIsIgnored() {
        val reading = read()
        val start = reading.place()

        onScreen { reading.goTo("no-such-chapter.xhtml") }

        assertEquals(start.progress, reading.place().progress, 0.001f)
    }

    @Test
    fun aFileThatIsNotAnEpubCannotBeRead() = runBlocking {
        assertNull(books.read(SampleEpub.garbage().path, null))
    }

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
        const val COLUMNS = "parseInt(getComputedStyle(document.documentElement).getPropertyValue('column-count'))"
        const val POLL_MILLIS = 100L
        const val SHORT_MILLIS = 1_500L
    }
}

/** Turns on in a book read from left to right, or stays at its end. */
private fun EpubReading.next() {
    if (!turn(Side.RIGHT)) return
}

private fun EpubReading.previous() {
    if (!turn(Side.LEFT)) return
}
