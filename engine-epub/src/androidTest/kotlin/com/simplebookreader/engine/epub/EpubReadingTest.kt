package com.simplebookreader.engine.epub

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.simplebookreader.domain.reading.EpubFont
import com.simplebookreader.domain.reading.EpubLocation
import com.simplebookreader.domain.reading.EpubTypography
import com.simplebookreader.domain.reading.LineSpacing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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

        onScreen { reading.showFound(fourth.target) }

        // The engine reports the start of the screen it shows, so the place is the screen of chapter 4
        // that holds the match, not the match itself.
        val there = runBlocking {
            withTimeout(TIMEOUT_MILLIS) { reading.location.first { it.locator.contains("chapter4.xhtml") } }
        }
        assertTrue("moved from the start: ${there.progress}", there.progress > start.progress)
        assertTrue("the match is in chapter 4: ${fourth.target.locator}", fourth.target.locator.contains("chapter4.xhtml"))
        assertTrue("at or before the match: ${there.progress}", there.progress <= fourth.target.progress)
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
    }
}
