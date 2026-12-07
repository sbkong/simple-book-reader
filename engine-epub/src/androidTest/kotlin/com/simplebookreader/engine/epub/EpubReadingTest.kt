package com.simplebookreader.engine.epub

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.simplebookreader.domain.reading.EpubFont
import com.simplebookreader.domain.reading.EpubLocation
import com.simplebookreader.domain.reading.EpubTypography
import com.simplebookreader.domain.reading.LineSpacing
import kotlinx.coroutines.flow.first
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
    fun aFileThatIsNotAnEpubCannotBeRead() = runBlocking {
        assertNull(books.read(SampleEpub.garbage().path, null))
    }

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
    }
}
