package com.irochi.simplebookreader.app.common

import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.TurnEffect

/** The look the reader chose for the app, and how to choose another. */
class ThemeChoice(val theme: ReaderTheme, val onChoose: (ReaderTheme) -> Unit)

/** Whether the bars around an open book are on screen, and what a tap on the middle of the page does about it. */
class BarsChoice(val shown: Boolean, val onToggle: () -> Unit)

/** Whether the app has the whole screen, the device's own bars put away, and how to change that. */
class FullScreenChoice(val on: Boolean, val onChoose: (Boolean) -> Unit)

/**
 * What the pen is kept from, and how to change that: [keptForWriting], it turns no page of a book
 * being read; [keptFromGoingBack], its swipe in from the side of the screen does not go back.
 */
class PenChoice(
    val keptForWriting: Boolean,
    val keptFromGoingBack: Boolean,
    val onKeepForWriting: (Boolean) -> Unit,
    val onKeepFromGoingBack: (Boolean) -> Unit,
)

/** The page-turn effect the reader chose for every book, and how to choose another. */
class TurnChoice(val effect: TurnEffect, val onChoose: (TurnEffect) -> Unit)
