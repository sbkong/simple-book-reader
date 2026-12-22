package com.irochi.simplebookreader.engine.epub

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.HighlightColor
import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.LettersNow
import com.irochi.simplebookreader.domain.annotation.WordsOnScreen
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import com.irochi.simplebookreader.domain.reading.Side
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** What the pages of an EPUB tell of their letters, for the lines drawn by hand over them. */
@RunWith(AndroidJUnit4::class)
class EpubInkLayerTest {
    private val books = EpubBooks(InstrumentationRegistry.getInstrumentation().targetContext)
    private val book = SampleEpub.withChapters(3)
    private val scenario = ActivityScenario.launch(EpubTestActivity::class.java)
    private val reading: EpubReading = runBlocking { checkNotNull(books.read(book.path, null)) }

    @After
    fun tearDown() {
        scenario.onActivity { reading.hide(it.supportFragmentManager) }
        reading.close()
        scenario.close()
    }

    private fun show(typography: EpubTypography = EpubTypography.DEFAULT) {
        scenario.onActivity { reading.show(it.supportFragmentManager, it.containerId, typography) }
        runBlocking { withTimeout(TIMEOUT_MILLIS) { reading.location.first() } }
        waitFor("the text to be laid out") { inPage("document.body.innerText.length").toIntOrNull()?.let { it > 100 } == true }
    }

    private fun inPage(javascript: String): String =
        runBlocking(Dispatchers.Main) { reading.marks.script(javascript) }.orEmpty().trim('"')

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + TIMEOUT_MILLIS
        while (!condition()) {
            assertTrue("timed out waiting for $what", System.currentTimeMillis() < deadline)
            Thread.sleep(POLL_MILLIS)
        }
    }

    /** The middle of the pages, in screen pixels. */
    private fun middle(): Pair<Float, Float> {
        val size = JSONObject(
            inPage("JSON.stringify({w: innerWidth * devicePixelRatio, h: innerHeight * devicePixelRatio})").replace("\\", ""),
        )
        return Pair(size.getDouble("w").toFloat() / 2f, size.getDouble("h").toFloat() / 2f)
    }

    private fun letterAt(x: Float, y: Float): LetterOnScreen? = runBlocking(Dispatchers.Main) { reading.ink.letterAt(x, y) }

    @Test
    fun theLetterNearestASpotIsFoundWithItsPlaceItsBoxAndTheSizeOfTheText() {
        show()
        val (x, y) = middle()

        val letter = checkNotNull(letterAt(x, y))

        val place = JSONObject(letter.location.locator)
        assertTrue(place.getString("href").contains("chapter1"))
        assertEquals(1, place.getJSONObject("text").getString("highlight").length)
        assertTrue(place.getJSONObject("locations").getString("cssSelector").startsWith("body > "))
        // The middle of the pages may lie between two columns of text; the nearest letter is still on screen.
        assertTrue("on the pages: $letter", letter.left in 0f..(x * 2f) && letter.top in 0f..(y * 2f))
        assertTrue("a readable size of text: ${letter.textSize}", letter.textSize in 12f..120f)
    }

    private fun lettersNow(places: List<EpubLocation>): LettersNow =
        checkNotNull(runBlocking(Dispatchers.Main) { reading.ink.lettersNow(places) }) { "the pages are not on screen" }

    private fun wordsBetween(from: Pair<Float, Float>, to: Pair<Float, Float>): WordsOnScreen? =
        runBlocking(Dispatchers.Main) { reading.ink.wordsBetween(from, to) }

    /** Letters at a few spots around the middle of the pages, as a line drawn there would keep them. */
    private fun keptLetters(): List<LetterOnScreen> {
        val (x, y) = middle()
        return listOf(-300f to -200f, -260f to 0f, 200f to 150f, 320f to -120f).map { (across, down) ->
            checkNotNull(letterAt(x + across, y + down)) { "no letter there" }
        }
    }

    @Test
    fun keptLettersAreFoundWhereTheyStandWithTheSizeOfTheTextAndHowThePageLies() {
        show()
        val kept = keptLetters()

        val now = lettersNow(kept.map { it.location })

        assertEquals(kept.size, now.letters.size)
        kept.zip(now.letters).forEach { (was, found) ->
            assertEquals("the very place it was kept at", was.location, checkNotNull(found).location)
            assertEquals(was.left, found.left, 0.5f)
            assertEquals(was.top, found.top, 0.5f)
            assertEquals(was.textSize, found.textSize, 0.01f)
        }
        val (x, y) = middle()
        assertEquals("the page as wide as the screen", x * 2f, now.lying.width, 1f)
        assertEquals(y * 2f, now.lying.height, 1f)
        assertEquals(0f, now.lying.scrolled, 0.5f)
        assertEquals(kept.first().textSize, now.lying.textSize, 0.01f)
        assertTrue("several screens of text: ${now.lying.wholeWidth}", now.lying.wholeWidth > now.lying.width * 1.5f)
    }

    @Test
    fun withLargerTextTheLettersStandElsewhereAndEachIsStillTheLetterItWas() {
        show()
        val kept = keptLetters()
        val before = lettersNow(kept.map { it.location })

        scenario.onActivity { reading.apply(EpubTypography(200, EpubFont.PUBLISHER, LineSpacing.PUBLISHER)) }
        waitFor("the text to be twice as large") {
            lettersNow(kept.map { it.location }).lying.textSize > before.lying.textSize * 1.9f
        }

        val now = lettersNow(kept.map { it.location })
        assertTrue("the page lies otherwise", now.lying != before.lying)
        assertTrue("every letter is still found", now.letters.all { it != null })
        val onScreen = now.letters.filterNotNull().filter {
            it.left in 0f..(now.lying.width - it.textSize) && it.top in 0f..(now.lying.height - it.textSize)
        }
        assertTrue("some are still on screen: ${onScreen.size}", onScreen.isNotEmpty())
        onScreen.forEach { found ->
            // Just inside its left edge and half-way down it is a touch on that letter and no other.
            val touched = checkNotNull(letterAt(found.left + 2f, found.top + found.textSize * 0.6f))
            assertEquals(found.left, touched.left, 1f)
            assertEquals(found.top, touched.top, 1f)
            assertEquals(JSONObject(found.location.locator).getJSONObject("text").getString("highlight"),
                JSONObject(touched.location.locator).getJSONObject("text").getString("highlight"))
        }
    }

    @Test
    fun whenThePagesTurnTheLettersGoAScreenAcrossAndComeBackWhenTheyTurnBack() {
        show()
        val kept = keptLetters()
        val before = lettersNow(kept.map { it.location })
        val began = runBlocking { reading.location.first() }

        scenario.onActivity { reading.turn(Side.RIGHT) }
        waitFor("the pages to turn") { lettersNow(kept.map { it.location }).lying.scrolled > before.lying.width / 2f }
        val turned = lettersNow(kept.map { it.location })
        // The engine takes a moment to know where it is; asked to turn back before that, it stays.
        runBlocking { withTimeout(TIMEOUT_MILLIS) { reading.location.first { it != began } } }

        val screen = turned.lying.scrolled - before.lying.scrolled
        before.letters.zip(turned.letters).forEach { (was, found) ->
            assertEquals(checkNotNull(was).left - screen, checkNotNull(found).left, 1f)
            assertEquals(was.top, found.top, 1f)
        }

        var back = false
        scenario.onActivity { back = reading.turn(Side.LEFT) }
        assertTrue("there are pages to turn back to", back)
        waitFor("the pages to turn back") { lettersNow(kept.map { it.location }).lying.scrolled < before.lying.width / 2f }
        assertEquals(before, lettersNow(kept.map { it.location }))
    }

    @Test
    fun aLetterOfAnotherChapterOrOneWhoseWordsAreGoneHasNoPlaceOnThesePages() {
        show()
        val kept = keptLetters().first()
        val elsewhere = kept.location.copy(locator = kept.location.locator.replace("chapter1", "chapter2"))
        val words = JSONObject(kept.location.locator)
        words.getJSONObject("text").put("before", "words that are nowhere in this book")
        val gone = kept.location.copy(locator = words.toString())
        val damaged = kept.location.copy(locator = "not a place at all")

        val now = lettersNow(listOf(elsewhere, kept.location, gone, damaged))

        assertEquals(listOf(false, true, false, false), now.letters.map { it != null })
        assertTrue("with nothing asked for, how the page lies is still told", lettersNow(emptyList()).lying == now.lying)
    }

    @Test
    fun theWordsBetweenTwoSpotsAreFoundWithTheirBoxesWhicheverSpotComesFirst() {
        show()
        val (x, y) = middle()
        val from = checkNotNull(letterAt(x - 420f, y)) { "no letter there" }
        val begins = from.left + 2f to from.top + from.textSize * 0.6f
        val ends = begins.first + 240f to begins.second

        val words = checkNotNull(wordsBetween(begins, ends))

        assertTrue("some words: '${words.text}'", words.text.trim().length > 3)
        assertTrue(words.boxes.isNotEmpty())
        assertEquals("they begin where the first spot is", from.left, words.boxes.minOf { it.left }, 2f)
        assertTrue("and end by the second", words.boxes.maxOf { it.right } in (ends.first - 60f)..(ends.first + 60f))
        assertTrue("on the one line", words.boxes.all { begins.second in it.top..it.bottom })
        assertEquals("the same words from the other end", words, wordsBetween(ends, begins))
        val place = JSONObject(words.location.locator)
        assertEquals(words.text, place.getJSONObject("text").getString("highlight"))
        assertTrue(place.getJSONObject("locations").getString("cssSelector").startsWith("body > "))
    }

    @Test
    fun wordsOverSeveralLinesHaveABoxForEveryLineAndNoWordsAreNoWords() {
        show()
        val (x, y) = middle()
        val from = checkNotNull(letterAt(x - 420f, y - 100f)) { "no letter there" }
        val begins = from.left + 2f to from.top + from.textSize * 0.6f
        val ends = begins.first + 200f to begins.second + from.textSize * 3f

        val words = checkNotNull(wordsBetween(begins, ends))

        assertTrue("on more than one line: ${words.boxes.map { it.top }.distinct()}", words.boxes.map { it.top.toInt() }.distinct().size > 1)
        assertNull(wordsBetween(begins, begins))
    }

    @Test
    fun wordsFoundBetweenTwoSpotsCanBeHighlightedWhereTheyAre() {
        show()
        val (x, y) = middle()
        val from = checkNotNull(letterAt(x - 420f, y)) { "no letter there" }
        val begins = from.left + 2f to from.top + from.textSize * 0.6f
        val words = checkNotNull(wordsBetween(begins, begins.first + 240f to begins.second))
        val marked = EpubHighlight("m1", words.location, words.text, HighlightColor.YELLOW, null, null, 1L)

        scenario.onActivity { reading.marks.show(listOf(marked)) }

        val drawn = "Array.from(document.querySelectorAll('[data-group=marks] [class^=r2-highlight]'))" +
            ".map(d => { var b = d.getBoundingClientRect(), r = devicePixelRatio; return [b.left * r, b.top * r, b.right * r].join(',') }).join(';')"
        waitFor("the highlight to be drawn") { inPage(drawn).isNotEmpty() }
        val (left, top, right) = inPage(drawn).split(";").first().split(",").map(String::toFloat)
        assertEquals("the highlight begins where the words do", words.boxes.minOf { it.left }, left, 3f)
        assertEquals(words.boxes.maxOf { it.right }, right, 3f)
        assertEquals(words.boxes.minOf { it.top }, top, from.textSize)
    }

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
        const val POLL_MILLIS = 100L
    }
}
