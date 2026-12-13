package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Tells whoever has a panel open that the screen was touched somewhere else. A panel floats in a
 * window of its own, so a touch on it never comes this way; every touch that does is outside it.
 * The touch is only watched, not taken: it goes on to do what it would have done.
 */
internal class TouchesOutside {
    /** What a touch outside shuts, while there is something to shut. */
    var onTouch: (() -> Unit)? = null

    /** Whether the touch now on the screen shut a panel, so that it does not open the same panel again. */
    var shutSomething = false
        private set

    fun touched() {
        val shut = onTouch
        shutSomething = shut != null
        shut?.invoke()
    }
}

internal val LocalTouchesOutside = staticCompositionLocalOf { TouchesOutside() }

/** Watches every touch that lands on what this is put on, before anything in it has the touch, and tells [outside]. */
internal fun Modifier.tellingTouchesTo(outside: TouchesOutside): Modifier = pointerInput(outside) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        outside.touched()
    }
}
