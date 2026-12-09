package com.irochi.simplebookreader.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.domain.library.OpenTabs
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.ThemeSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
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

    @Test
    fun theLookIsUnknownUntilTheSavedChoiceHasArrivedAndThenItIsApplied() {
        val look = ThemeViewModel(settings)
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
        val look = ThemeViewModel(settings)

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
