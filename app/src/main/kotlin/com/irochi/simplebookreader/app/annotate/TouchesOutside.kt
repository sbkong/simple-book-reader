package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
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
    /** What a touch outside shuts, while there is something to shut. Whoever shows the pages sees it change. */
    var onTouch: (() -> Unit)? by mutableStateOf(null)

    /** Whether a panel is open that the next touch outside it would shut. */
    val shuts: Boolean get() = onTouch != null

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

/**
 * Lies over a page for as long as a panel is open that a touch on the page would shut. The touch
 * that shuts the panel lands on this and goes no further: from where it comes down until it lifts
 * it reaches nothing under this, neither the pen nor the eraser nor the surface the pen draws
 * on. So shutting a panel by touching the page never leaves a mark on the page, whether the
 * touch stays still or moves. Whoever watches for touches outside the panel sees it all the same,
 * being told before this is.
 */
@Composable
internal fun BoxScope.KeptFromThePage(outside: TouchesOutside) {
    if (!outside.shuts) return
    Box(
        Modifier.matchParentSize().testTag(AnnotateTags.KEPT_FROM_PAGE).pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false).consume()
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        },
    )
}
