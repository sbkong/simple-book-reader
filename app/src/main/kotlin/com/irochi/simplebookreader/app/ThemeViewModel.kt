package com.irochi.simplebookreader.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
class ThemeViewModel(private val settings: ThemeSettings, private val turns: TurnEffectSettings) : ViewModel() {
    /** How the app makes it: from the long-lived objects Hilt built. */
    @Inject
    constructor(container: AppContainer) : this(container.storage.theme, container.storage.turnEffect)

    var turnEffect: TurnEffect by mutableStateOf(TurnEffect.DEFAULT)
        private set

    /** Null for the moment it takes to read the saved choice. */
    var theme: ReaderTheme? by mutableStateOf(null)
        private set

    init {
        viewModelScope.launch { settings.theme().collect { theme = it } }
        viewModelScope.launch { turns.effect().collect { turnEffect = it } }
    }

    fun chooseTurn(effect: TurnEffect) {
        viewModelScope.launch { turns.save(effect) }
    }

    fun choose(theme: ReaderTheme) {
        viewModelScope.launch { settings.save(theme) }
    }
}
