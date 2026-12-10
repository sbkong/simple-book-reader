package com.irochi.simplebookreader.engine.epub

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.domain.annotation.DrawnOnScreen
import com.irochi.simplebookreader.domain.annotation.EpubInk
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.InkStamp
import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import com.irochi.simplebookreader.domain.reading.Paper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Lines drawn by hand on an EPUB page: tied to a letter, drawn beside it, and found again under a finger. */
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

    private fun linesAt(x: Float, y: Float, reach: Float = 12f): Set<String> =
        runBlocking(Dispatchers.Main) { reading.ink.linesAt(x, y, reach) }

    /** The box around the one drawn line as the page lays it out, in screen pixels: left, top, width, height. */
    private fun drawnBox(): List<Float>? {
        val box = inPage(
            "(function(){var p=document.querySelector('path[data-ink]');if(!p)return '';" +
                "var b=p.getBoundingClientRect(),d=devicePixelRatio;return [b.left*d,b.top*d,b.width*d,b.height*d].join(',')})()",
        )
        return box.takeIf { it.isNotEmpty() }?.split(",")?.map(String::toFloat)
    }

    /** A level line 200 pixels long through the middle of the pages, tied to the letter nearest its own middle. */
    private fun lineThroughTheMiddle(): EpubInk {
        val (x, y) = middle()
        val drawn = DrawnOnScreen(listOf(x - 100f to y, x to y, x + 100f to y), InkColor(0xFF1447FF.toInt()), 6f, false)
        val letter = checkNotNull(letterAt(drawn.middle.first, drawn.middle.second)) { "no letter in the middle of the page" }
        return letter.tied(drawn, InkStamp("line-1", at = 1))
    }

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

    @Test
    fun aLineIsDrawnInThePageWhereItWasDrawnOnScreenAndFoundUnderAFingerThere() {
        show()
        val (x, y) = middle()
        val line = lineThroughTheMiddle()

        scenario.onActivity { reading.ink.show(listOf(line)) }
        waitFor("the line to be drawn") { drawnBox() != null }

        val (left, top, width, height) = checkNotNull(drawnBox())
        assertEquals("where it starts", x - 100f, left, 8f)
        assertEquals("how long it is", 200f, width, 12f)
        assertEquals("level with where it was drawn", y, top + height / 2f, 8f)
        assertEquals(setOf("line-1"), linesAt(x + 50f, y))
        assertEquals(setOf("line-1"), linesAt(x + 50f, y + 9f))
        assertTrue("nothing far from it", linesAt(x + 50f, y + 80f).isEmpty())

        scenario.onActivity { reading.ink.show(emptyList()) }
        waitFor("the line to go") { drawnBox() == null }
    }

    @Test
    fun aLineIsTiedToItsOwnLetterEvenWhereTheSameWordsStandManyTimesInAParagraph() {
        show()
        val (x, y) = middle()
        // Every paragraph of the sample says the same sentence over and over; lines are drawn at several of them.
        val drawn = listOf(-120f, 0f, 120f).mapIndexed { index, down ->
            val at = y + down
            val line = DrawnOnScreen(listOf(x - 260f to at, x - 160f to at), InkColor(0xFF000000.toInt()), 4f, false)
            checkNotNull(letterAt(line.middle.first, line.middle.second)).tied(line, InkStamp("line-$index", at = index.toLong()))
        }

        scenario.onActivity { reading.ink.show(drawn) }
        waitFor("the lines to be drawn") { inPage("document.querySelectorAll('path[data-ink]').length") == "3" }

        listOf(-120f, 0f, 120f).forEachIndexed { index, down ->
            assertEquals("each line is found where it was drawn", setOf("line-$index"), linesAt(x - 210f, y + down, reach = 6f))
        }
    }

    @Test
    fun withLargerTextTheLineIsLargerAndStillBesideItsLetter() {
        show()
        val line = lineThroughTheMiddle()
        scenario.onActivity { reading.ink.show(listOf(line)) }
        waitFor("the line to be drawn") { drawnBox() != null }
        val before = checkNotNull(drawnBox())

        scenario.onActivity { reading.apply(EpubTypography(200, EpubFont.PUBLISHER, LineSpacing.PUBLISHER)) }

        waitFor("the line to grow with the text") { drawnBox()?.let { it[2] > before[2] * 1.6f } == true }
        val after = checkNotNull(drawnBox())
        assertEquals("twice as long as the text is twice as large", before[2] * 2f, after[2], before[2] * 0.25f)
    }

    @Test
    fun onDarkPagesALineIsShownAsOnDarkPaperAndAHighlighterLineLetsTheLettersThrough() {
        show()
        val line = lineThroughTheMiddle()
        scenario.onActivity {
            reading.paper = Paper.DARK
            reading.ink.show(listOf(line, line.copy(id = "line-2", seeThrough = true)))
        }
        waitFor("both lines to be drawn") { inPage("document.querySelectorAll('path[data-ink]').length") == "2" }

        val looks = inPage(
            "Array.from(document.querySelectorAll('path[data-ink]')).map(p => p.parentElement.getAttribute('style')).join('|')",
        )
        assertTrue(looks, looks.contains("invert(1)"))
        assertTrue(looks, looks.contains("mix-blend-mode:screen") || looks.contains("mix-blend-mode: screen"))
        assertNotNull(drawnBox())
    }

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
        const val POLL_MILLIS = 100L
    }
}
