package com.irochi.simplebookreader.engine.ink

import android.os.SystemClock

/**
 * Tells a writing hand's resting palm and fingers from touches meant to draw. While a pen is in
 * use, and for a few seconds after it was last on the screen, a finger touch is taken for the hand
 * holding the pen and draws nothing. Someone who writes with a finger and never uses a pen is
 * never refused. One guard is shared by every page so it knows the pen was just used elsewhere.
 */
class PalmGuard(private val now: () -> Long = SystemClock::uptimeMillis) {
    private var penLastSeen: Long? = null

    /**
     * Whether the pen was at the screen within so many milliseconds anywhere else in the app:
     * held over it beside the page, say, where this guard sees nothing of it.
     */
    var seenElsewhere: (Long) -> Boolean = { false }

    /**
     * Called when something touches the screen. A pen is never refused; a finger is while the pen
     * is in use.
     */
    fun takesForAHand(pen: Boolean): Boolean {
        if (pen) penMoved()
        return !pen && penInUse()
    }

    /** The pen is on the screen right now. */
    fun penMoved() {
        penLastSeen = now()
    }

    private fun penInUse(): Boolean =
        (penLastSeen?.let { now() - it < QUIET_MILLIS } ?: false) || seenElsewhere(QUIET_MILLIS)

    private companion object {
        /** A hand usually lifts and comes down again between words well within this long. */
        const val QUIET_MILLIS = 5_000L
    }
}
