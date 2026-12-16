package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType

/** A line tried on the sheet: where it ran, in the sheet's pixels, and how hard a pen pressed along it. */
internal class TrialLine(val spots: List<Offset>, val pressures: List<Float>) {
    /** The line gone on through [touch] and every place it was since it was last seen. */
    fun through(touch: PointerInputChange): TrialLine {
        val seen = touch.historical.map { it.position } + touch.position
        val pressed = if (touch.type == PointerType.Stylus) seen.map { touch.pressure } else emptyList()
        return TrialLine(spots + seen, pressures + pressed)
    }
}
