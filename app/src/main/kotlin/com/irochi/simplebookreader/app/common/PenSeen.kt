package com.irochi.simplebookreader.app.common

import android.os.SystemClock
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * When a pen was last at the screen, anywhere in the app: touching it, or held just over it. A
 * hand comes down to write a moment before its pen touches, and often rests where no page is, so
 * whoever must tell that hand from a finger that means something asks here, and not only what it
 * has seen itself.
 */
class PenSeen(private val now: () -> Long = SystemClock::uptimeMillis) {
    /** The time the pen was last seen, by the clock that counts since the device started; null if never. */
    var last: Long? = null
        private set

    fun saw() {
        last = now()
    }

    /** Whether the pen was at the screen within the last [millis]. */
    fun within(millis: Long): Boolean = last?.let { now() - it in 0 until millis } ?: false
}

/** The app's one memory of the pen. Where the app's outermost layer does not provide it, no pen was ever seen. */
val LocalPenSeen = staticCompositionLocalOf { PenSeen() }
