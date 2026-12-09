package com.irochi.simplebookreader.app.common

import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.TurnEffect

/** The look the reader chose for the app, and how to choose another. */
class ThemeChoice(val theme: ReaderTheme, val onChoose: (ReaderTheme) -> Unit)

/** The page-turn effect the reader chose for every book, and how to choose another. */
class TurnChoice(val effect: TurnEffect, val onChoose: (TurnEffect) -> Unit)
