package com.irochi.simplebookreader.app.common

/**
 * How far off the page something floats, which is how soft and how deep its shadow is: [blur]
 * and [drop] in dp, and [depth] how dark the shadow is at its darkest.
 */
enum class Lift(val blur: Int, val drop: Int, val depth: Float) {
    /** The knob of a slider. */
    KNOB(blur = 2, drop = 1, depth = 0.28f),

    /** A plate of buttons, a bar, a label. */
    PLATE(blur = 4, drop = 1, depth = 0.22f),

    /** A window that opens over the screen. */
    WINDOW(blur = 8, drop = 2, depth = 0.24f),
}
