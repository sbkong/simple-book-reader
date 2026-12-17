package com.irochi.simplebookreader.app.common

import androidx.annotation.StringRes
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.reading.BarStrengths
import com.irochi.simplebookreader.domain.reading.PanelPlaces
import com.irochi.simplebookreader.domain.reading.QuickItem
import com.irochi.simplebookreader.domain.reading.QuickSettings
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.TurnEffect

/** The look the reader chose for the app, and how to choose another. */
class ThemeChoice(val theme: ReaderTheme, val onChoose: (ReaderTheme) -> Unit)

/**
 * Whether the bars around an open book are on screen, and what a tap on the middle of the page
 * does about it; and how strongly they show over the page, with how to choose that.
 */
class BarsChoice(
    val shown: Boolean,
    val strengths: BarStrengths = BarStrengths(),
    val onStrengths: (BarStrengths) -> Unit = {},
    val onToggle: () -> Unit,
)

/** Whether the app has the whole screen, the device's own bars put away, and how to change that. */
class FullScreenChoice(val on: Boolean, val onChoose: (Boolean) -> Unit)

/**
 * The ways of the pen the reader has chosen, how to take one up or drop it, the ways the pen has
 * as it [comes], and how to have those again.
 */
class PenChoice(
    val chosen: Set<PenHabit>,
    val comes: Set<PenHabit> = chosen,
    val onReset: () -> Unit = {},
    val onChoose: (PenHabit, Boolean) -> Unit,
)

/** A way of the pen that the reader may choose, named in the settings by [label]. */
enum class PenHabit(@StringRes val label: Int) {
    /** Only the pen draws; a finger or a resting hand leaves no mark. */
    ONLY_THE_PEN_DRAWS(R.string.annotate_pen_only),

    /** A pen touching a page that is being read begins annotating. */
    TOUCH_BEGINS(R.string.annotate_pen_starts),

    /** The pen turns no page of a book being read. */
    KEPT_FOR_WRITING(R.string.pen_kept),

    /** The pen's swipe in from the side of the screen does not go back. */
    KEPT_FROM_GOING_BACK(R.string.pen_kept_from_back),
}

/**
 * What the reader put in the menu of quick settings, how to put a setting in or take it out, and
 * how to have the menu as it comes again.
 */
class QuickChoice(
    val settings: QuickSettings,
    val onReset: () -> Unit = {},
    val onChoose: (QuickItem, Boolean) -> Unit,
)

/** Where the panels stand and how large they are, and how to arrange them otherwise. */
class PlacesChoice(val places: PanelPlaces, val onChoose: (PanelPlaces) -> Unit)

/** The side the tool box is kept at, the side it is at as it [comes], and how to keep it at another. */
class BoxSideChoice(val side: BoxSide, val comes: BoxSide = side, val onChoose: (BoxSide) -> Unit)

/** The page-turn effect the reader chose for every book, and how to choose another. */
class TurnChoice(val effect: TurnEffect, val onChoose: (TurnEffect) -> Unit)
