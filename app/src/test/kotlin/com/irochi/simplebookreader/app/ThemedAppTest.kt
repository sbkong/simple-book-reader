package com.irochi.simplebookreader.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.LocalTurnChoice
import com.irochi.simplebookreader.domain.library.OpenTabs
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

    @Test
    fun thePageTurnEffectIsTheSavedOneAndAChoiceIsKeptAndOfferedToThePages() {
        turns.kept.value = TurnEffect.FADE
        val look = ThemeViewModel(settings, turns)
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
        val look = ThemeViewModel(settings, turns)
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
        val look = ThemeViewModel(settings, turns)

        look.choose(ReaderTheme.LIGHT)
        compose.waitForIdle()

        assertEquals(listOf(ReaderTheme.LIGHT), settings.saved)
    }

    @Test
    fun theAppShowsItselfOnlyOnceItKnowsTheOpenBooksAndTheLook() {
        assertFalse(readyToShow(tabs = null, theme = null))
        assertFalse(readyToShow(tabs = OpenTabs(), theme = null))
        assertFalse(readyToShow(tabs = null, theme = ReaderTheme.SYSTEM))
        assertTrue(readyToShow(tabs = OpenTabs(), theme = ReaderTheme.SYSTEM))
    }
}
