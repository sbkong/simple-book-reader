package com.irochi.simplebookreader.engine.epub

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.Side
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** What the screen itself shows of an EPUB's pages, which is not always what the pages have come to. */
@RunWith(AndroidJUnit4::class)
class EpubScreenTest {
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

    private fun show() {
        scenario.onActivity { reading.show(it.supportFragmentManager, it.containerId, EpubTypography.DEFAULT) }
        runBlocking { withTimeout(TIMEOUT_MILLIS) { reading.location.first() } }
        Thread.sleep(SETTLES_MILLIS)
    }

    /** The pages drawn into a picture, as a turn's effect has them drawn. */
    private fun pictured(activity: Activity): Bitmap {
        val pages = activity.findViewById<View>((activity as EpubTestActivity).containerId)
        val picture = Bitmap.createBitmap(pages.width, pages.height, Bitmap.Config.ARGB_8888)
        pages.draw(Canvas(picture))
        return picture
    }

    /** What the screen shows: the window as it has been put on the display. */
    private fun onScreen(): Bitmap {
        lateinit var seen: Bitmap
        val copied = CountDownLatch(1)
        scenario.onActivity { activity ->
            val window = activity.window
            seen = Bitmap.createBitmap(window.decorView.width, window.decorView.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(window, seen, { result ->
                assertEquals(PixelCopy.SUCCESS, result)
                copied.countDown()
            }, Handler(Looper.getMainLooper()))
        }
        assertTrue("the screen was not copied", copied.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS))
        return seen
    }

    /** Whether two pictures are the same over their middle, away from the bars of the system. */
    private fun Bitmap.showsWhat(other: Bitmap): Boolean {
        val across = width / 2
        val down = height / 2
        val mine = IntArray(across * down).also { getPixels(it, 0, across, width / 4, height / 4, across, down) }
        val theirs = IntArray(across * down).also { other.getPixels(it, 0, across, width / 4, height / 4, across, down) }
        return mine.contentEquals(theirs)
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + WAITS_MILLIS
        while (!condition()) {
            assertTrue("timed out waiting for $what", System.currentTimeMillis() < deadline)
            Thread.sleep(POLL_MILLIS)
        }
    }

    private fun screensOfTheChapter(): Int = runBlocking(Dispatchers.Main) {
        reading.marks.script("Math.round(document.scrollingElement.scrollWidth / innerWidth)")
    }.orEmpty().trim('"').toInt()

    /** Turns the pages as a turn with an effect does: a picture before, and one each frame until they have turned. */
    private fun turnedUnderPictures(turn: Int) {
        val began = runBlocking { reading.location.first() }
        lateinit var left: Bitmap
        scenario.onActivity {
            left = pictured(it)
            assertTrue("there are pages to turn to", reading.turn(Side.RIGHT))
        }
        waitFor("the pages to have turned, turn $turn") {
            lateinit var now: Bitmap
            scenario.onActivity { now = pictured(it) }
            !now.sameAs(left)
        }
        // The engine turns again only once it knows where it has come to.
        runBlocking { withTimeout(TIMEOUT_MILLIS) { reading.location.first { it != began } } }
    }

    @Test
    fun pagesDrawnIntoPicturesWhileTheyTurnAreShownOnScreenAsTheyAreOnceTheScreenIsToldToDrawThemAnew() {
        show()
        var before = onScreen()

        // Page by page to the last of the chapter.
        val screens = screensOfTheChapter()
        assertTrue("a chapter of several screens: $screens", screens >= SCREENS_AT_LEAST)
        repeat(screens - 1) { turn ->
            turnedUnderPictures(turn + 1)
            scenario.onActivity { reading.screen.drawnAnew() }

            waitFor("the screen to show the pages of turn ${turn + 1}") { !onScreen().showsWhat(before) }
            Thread.sleep(SETTLES_MILLIS)
            before = onScreen()
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
        const val WAITS_MILLIS = 3_000L
        const val SETTLES_MILLIS = 800L
        const val POLL_MILLIS = 16L
        const val SCREENS_AT_LEAST = 2
    }
}
