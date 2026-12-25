package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.domain.reading.BarStrengths
import com.irochi.simplebookreader.domain.reading.BarStrength
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.irochi.simplebookreader.app.common.LocalBarsChoice
import com.irochi.simplebookreader.app.common.LocalFullScreenChoice
import com.irochi.simplebookreader.app.common.LocalOpenBooksChoice
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.LocalTurnChoice
import com.irochi.simplebookreader.domain.library.OpenTabs
import com.irochi.simplebookreader.domain.reading.BarSettings
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.ThemeSettings
import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.TurnEffectSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The app waits for the saved look before it shows itself, so it never opens in the wrong colours. */
@RunWith(RobolectricTestRunner::class)
class ThemedAppTest {
    @get:Rule
    val compose = createComposeRule()

    /** Storage that answers only when the test says so, as real storage answers a moment after the app starts. */
    private class SlowTheme : ThemeSettings {
        val answer = MutableSharedFlow<ReaderTheme>(replay = 1)
        val saved = mutableListOf<ReaderTheme>()

        override fun theme(): Flow<ReaderTheme> = answer

        override suspend fun save(theme: ReaderTheme) {
            saved += theme
        }
    }

    private val settings = SlowTheme()

    /** Keeps the page-turn effect as storage does. */
    private class Turns : TurnEffectSettings {
        val kept = MutableStateFlow(TurnEffect.DEFAULT)

        override fun effect(): Flow<TurnEffect> = kept

        override suspend fun save(effect: TurnEffect) {
            kept.value = effect
        }
    }

    private val turns = Turns()

    /** Keeps whether the bars are shown, and answers only when the test says so. */
    private class Bars : BarSettings {
        val answer = MutableSharedFlow<Boolean>(replay = 1)
        val saved = mutableListOf<Boolean>()

        override fun shown(): Flow<Boolean> = answer

        override suspend fun save(shown: Boolean) {
            saved += shown
        }

        val savedStrengths = mutableListOf<BarStrengths>()

        override suspend fun saveStrengths(strengths: BarStrengths) {
            savedStrengths += strengths
        }

        val row = MutableSharedFlow<Boolean>(replay = 1)
        val savedRow = mutableListOf<Boolean>()

        override fun openBooks(): Flow<Boolean> = row

        override suspend fun saveOpenBooks(shown: Boolean) {
            savedRow += shown
        }

        val wholeScreen = MutableSharedFlow<Boolean>(replay = 1)
        val savedWholeScreen = mutableListOf<Boolean>()

        override fun fullScreen(): Flow<Boolean> = wholeScreen

        override suspend fun saveFullScreen(on: Boolean) {
            savedWholeScreen += on
        }
    }

    private val bars = Bars()

    @Test
    fun theBarsStayAwayOnceTheyArePutAwayAndTheChoiceIsOfferedToTheScreens() {
        val look = ThemeViewModel(settings, turns, bars)
        var offered: Boolean? = null
        compose.setContent { ThemedApp(look) { offered = LocalBarsChoice.current?.shown } }
        compose.waitForIdle()
        assertNull("not read yet", look.barsShown)
        assertEquals("shown meanwhile", true, offered)

        bars.answer.tryEmit(true)
        compose.waitForIdle()
        look.toggleBars()
        compose.waitForIdle()

        assertEquals(false, look.barsShown)
        assertEquals(false, offered)
        assertEquals(listOf(false), bars.saved)

        look.toggleBars()
        compose.waitForIdle()
        assertEquals(listOf(false, true), bars.saved)
        assertEquals(true, offered)
    }

    @Test
    fun theStrengthOfTheFloatingBarsIsOfferedToTheScreensAndKeptWhenChosen() {
        val look = ThemeViewModel(settings, turns, bars)
        assertEquals(BarStrengths(), look.barsChoice().strengths)

        look.barsChoice().onStrengths(BarStrengths(below = BarStrength(25)))
        compose.waitForIdle()

        assertEquals(BarStrength(25), look.barsChoice().strengths.below)
        assertEquals(listOf(BarStrengths(below = BarStrength(25))), bars.savedStrengths)
    }

    @Test
    fun fullScreenIsOffUntilChosenIsOfferedToTheScreensAndIsKept() {
        val look = ThemeViewModel(settings, turns, bars)
        var offered: Boolean? = null
        compose.setContent { ThemedApp(look) { offered = LocalFullScreenChoice.current?.on } }
        compose.waitForIdle()
        assertEquals(false, offered)

        bars.wholeScreen.tryEmit(true)
        compose.waitForIdle()
        assertEquals("as it was left last time", true, offered)

        look.fullScreenChoice().onChoose(false)
        compose.waitForIdle()
        assertEquals(false, offered)
        assertEquals(listOf(false), bars.savedWholeScreen)
    }

    @Test
    fun theRowOfOpenBooksIsShownUntilTheReaderPutsItAwayIsOfferedToTheScreensAndIsKept() {
        val look = ThemeViewModel(settings, turns, bars)
        var offered: Boolean? = null
        compose.setContent { ThemedApp(look) { offered = LocalOpenBooksChoice.current?.shown } }
        compose.waitForIdle()
        assertEquals(true, offered)

        bars.row.tryEmit(false)
        compose.waitForIdle()
        assertEquals("as it was left last time", false, offered)

        look.openBooksChoice().onChoose(true)
        compose.waitForIdle()
        assertEquals(true, offered)
        assertEquals(listOf(true), bars.savedRow)
    }

    @Test
    fun aRowOfOpenBooksPutAwayIsGoneOverABookAndInTheLibraryAndLeavesTheTopOfTheScreenToWhatIsShown() {
        assertFalse(Reading(book = true, bars = true, fullScreen = false, row = false).showsOpenBooks)
        assertFalse(Reading(book = true, bars = true, fullScreen = true, row = false).showsOpenBooks)
        assertFalse(Reading(book = true, bars = true, fullScreen = true, row = false).floatingRow(any = true))
        val library = Reading(book = false, bars = true, fullScreen = false, row = false)
        assertFalse("the library goes by the choice too", library.showsOpenBooks)
        assertFalse("nothing stands above the library then", library.rowAbove(any = true))
        val shown = Reading(book = false, bars = true, fullScreen = false)
        assertTrue("shown, it stands above and has the room under the device's bar", shown.rowAbove(any = true))
        assertFalse("with no book open there is no row", shown.rowAbove(any = false))
        val floating = Reading(book = true, bars = true, fullScreen = true)
        assertFalse("floating, it stands above nothing", floating.rowAbove(any = true))
        val wanted = Reading(book = true, bars = true, fullScreen = false)
        assertTrue("wanted, it is as it always was", wanted.showsOpenBooks)
    }

    @Test
    fun theRowOfOpenBooksGoesOnlyWhenTheWholeScreenIsGivenToABookWhoseBarsAreAway() {
        assertFalse(Reading(book = true, bars = false, fullScreen = true).showsOpenBooks)

        assertTrue(Reading(book = true, bars = true, fullScreen = true).showsOpenBooks)
        assertTrue(Reading(book = true, bars = false, fullScreen = false).showsOpenBooks)
        assertTrue("the library always has it", Reading(book = false, bars = false, fullScreen = true).showsOpenBooks)
        // Where it comes and goes with the bars it floats over the book, so that the book keeps its place.
        assertTrue(Reading(book = true, bars = true, fullScreen = true).floatingRow(any = true))
        val away = Reading(book = true, bars = false, fullScreen = true)
        assertFalse("put away with the bars", away.floatingRow(any = true))
        assertFalse("no books, no row", Reading(book = true, bars = true, fullScreen = true).floatingRow(any = false))
        val windowed = Reading(book = true, bars = true, fullScreen = false)
        assertFalse("always there, it has a row of its own", windowed.openBooksFloat)
        assertFalse(Reading(book = false, bars = true, fullScreen = true).openBooksFloat)
    }

    @Test
    fun theLookCountsAsReadOnlyOnceBothTheThemeAndTheBarsAreKnown() {
        val look = ThemeViewModel(settings, turns, bars)
        assertFalse(look.read)

        settings.answer.tryEmit(ReaderTheme.SEPIA)
        compose.waitForIdle()
        assertFalse("the bars are not known yet", look.read)

        bars.answer.tryEmit(false)
        compose.waitForIdle()
        assertTrue(look.read)
    }

    @Test
    fun thePageTurnEffectIsTheSavedOneAndAChoiceIsKeptAndOfferedToThePages() {
        turns.kept.value = TurnEffect.FADE
        val look = ThemeViewModel(settings, turns, bars)
        var offered: TurnEffect? = null
        compose.setContent { ThemedApp(look) { offered = LocalTurnChoice.current?.effect } }
        compose.waitForIdle()
        assertEquals(TurnEffect.FADE, look.turnEffect)
        assertEquals(TurnEffect.FADE, offered)

        look.chooseTurn(TurnEffect.NONE)
        compose.waitForIdle()

        assertEquals(TurnEffect.NONE, turns.kept.value)
        assertEquals(TurnEffect.NONE, offered)
    }

    @Test
    fun theLookIsUnknownUntilTheSavedChoiceHasArrivedAndThenItIsApplied() {
        val look = ThemeViewModel(settings, turns, bars)
        var paper: Paper? = null
        compose.setContent { ThemedApp(look) { paper = LocalPaper.current } }
        compose.waitForIdle()

        assertNull("nothing has been read yet", look.theme)
        assertEquals("the device's own look meanwhile", Paper.LIGHT, paper)

        settings.answer.tryEmit(ReaderTheme.DARK)
        compose.waitForIdle()

        assertEquals(ReaderTheme.DARK, look.theme)
        assertEquals(Paper.DARK, paper)
    }

    @Test
    fun aChoiceMadeInTheAppIsSaved() {
        val look = ThemeViewModel(settings, turns, bars)

        look.choose(ReaderTheme.LIGHT)
        compose.waitForIdle()

        assertEquals(listOf(ReaderTheme.LIGHT), settings.saved)
    }

    @Test
    fun theAppShowsItselfOnlyOnceItKnowsTheOpenBooksAndTheLook() {
        assertFalse(readyToShow(tabs = null, lookRead = false))
        assertFalse(readyToShow(tabs = OpenTabs(), lookRead = false))
        assertFalse(readyToShow(tabs = null, lookRead = true))
        assertTrue(readyToShow(tabs = OpenTabs(), lookRead = true))
    }
}
