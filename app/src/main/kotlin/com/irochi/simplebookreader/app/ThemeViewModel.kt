package com.irochi.simplebookreader.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.ThemeSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The look the reader chose for the whole app. It is read here and not while the screen is being
 * put together, so the app can wait for it before it shows its first picture.
 */
@HiltViewModel
class ThemeViewModel(private val settings: ThemeSettings) : ViewModel() {
    /** How the app makes it: from the long-lived objects Hilt built. */
    @Inject
    constructor(container: AppContainer) : this(container.storage.theme)

    /** Null for the moment it takes to read the saved choice. */
    var theme: ReaderTheme? by mutableStateOf(null)
        private set

    init {
        viewModelScope.launch { settings.theme().collect { theme = it } }
    }

    fun choose(theme: ReaderTheme) {
        viewModelScope.launch { settings.save(theme) }
    }
}
