package com.irochi.simplebookreader.app.common

/**
 * The few measures every screen of the app is to be made with, in dp: one height of a row, one
 * edge beside it, and three roundings. A screen that keeps to them looks of a piece with the rest.
 */
object Tokens {
    /** How tall a row is that is touched: a choice, a switch, a button across a panel. */
    const val ROW = 48

    /** How far in from the side of a panel what is written begins. */
    const val EDGE = 16

    /** How far in from the side of a panel the filled ground of a chosen row begins. */
    const val GROUND_EDGE = 8

    /** How far a line that parts groups of rows keeps from the row above it and the row below it. */
    const val LINE_GAP = 4

    /** How wide and how tall the switch at the end of a row is: small beside the words it goes with. */
    const val SWITCH_WIDE = 40
    const val SWITCH_TALL = 24

    /** The rounding of a row's ground, and of other small things. */
    const val ROW_ROUND = 8

    /** The rounding of a plate that floats over a page. */
    const val PLATE_ROUND = 20

    /** The rounding of a window that opens over the screen. */
    const val WINDOW_ROUND = 28
}
