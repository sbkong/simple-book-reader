package com.irochi.simplebookreader.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.app.common.BarsChoice
import com.irochi.simplebookreader.app.common.FullScreenChoice
import com.irochi.simplebookreader.app.common.OpenBooksChoice
import com.irochi.simplebookreader.app.common.ThemeChoice
import com.irochi.simplebookreader.domain.reading.BarSettings
import com.irochi.simplebookreader.domain.reading.BarStrengths
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.ThemeSettings
import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.TurnEffectSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * What the reader chose for the whole app: its look, and how pages are turned. The look is read
 * here and not while the screen is being put together, so the app can wait for it before it
 * shows its first picture.
 */
@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val settings: ThemeSettings,
    private val turns: TurnEffectSettings,
    private val bars: BarSettings,
) : ViewModel() {
    /** Whether the bars around an open book are on screen. Null for the moment it takes to read the choice. */
    var barsShown: Boolean? by mutableStateOf(null)
        private set

    /** True once the look and the bars are known, so the first picture is the right one. */
    val read: Boolean get() = theme != null && barsShown != null

    var turnEffect: TurnEffect by mutableStateOf(TurnEffect.DEFAULT)
        private set

    /** How strongly the bars floating over a book show. */
    var barStrengths: BarStrengths by mutableStateOf(BarStrengths())
        private set

    /** Whether the app has the whole screen, the device's own bars put away. */
    var fullScreen: Boolean by mutableStateOf(false)
        private set

    /** Whether the row of open books is over an open book. */
    var openBooks: Boolean by mutableStateOf(true)
        private set

    /** Null for the moment it takes to read the saved choice. */
    var theme: ReaderTheme? by mutableStateOf(null)
        private set

    init {
        viewModelScope.launch { settings.theme().collect { theme = it } }
        viewModelScope.launch { turns.effect().collect { turnEffect = it } }
        viewModelScope.launch { bars.shown().collect { barsShown = it } }
        viewModelScope.launch { bars.fullScreen().collect { fullScreen = it } }
        viewModelScope.launch { bars.strengths().collect { barStrengths = it } }
        viewModelScope.launch { bars.openBooks().collect { openBooks = it } }
    }

    /** The look as the screens are told it: the device's own for the moment it takes to read the choice. */
    fun themeChoice() = ThemeChoice(theme ?: ReaderTheme.SYSTEM, ::choose)

    /** The bars as the screens are told: shown for the moment it takes to read the choice. */
    fun barsChoice() = BarsChoice(barsShown != false, barStrengths, ::chooseBarStrengths, ::toggleBars)

    /** It is on screen at once and kept for next time. */
    fun chooseBarStrengths(strengths: BarStrengths) {
        barStrengths = strengths
        viewModelScope.launch { bars.saveStrengths(strengths) }
    }

    /** Puts the bars away, or brings them back. It is on screen at once and kept for next time. */
    fun toggleBars() {
        val next = barsShown == false
        barsShown = next
        viewModelScope.launch { bars.save(next) }
    }

    fun fullScreenChoice() = FullScreenChoice(fullScreen, ::chooseFullScreen)

    /** It is on screen at once and kept for next time. */
    fun chooseFullScreen(on: Boolean) {
        fullScreen = on
        viewModelScope.launch { bars.saveFullScreen(on) }
    }

    /** It is on screen at once and kept for next time. */
    fun openBooksChoice() = OpenBooksChoice(openBooks) { shown ->
        openBooks = shown
        viewModelScope.launch { bars.saveOpenBooks(shown) }
    }

    fun chooseTurn(effect: TurnEffect) {
        viewModelScope.launch { turns.save(effect) }
    }

    fun choose(theme: ReaderTheme) {
        viewModelScope.launch { settings.save(theme) }
    }
}
