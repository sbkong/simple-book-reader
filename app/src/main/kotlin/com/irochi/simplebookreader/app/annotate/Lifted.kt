package com.irochi.simplebookreader.app.annotate

/** What a finger or pen that has lifted comes to. */
internal enum class Lifted { TAPE_TURNED, TEXT_MARKED, LINE }

/**
 * What is known of a touch that has lifted: whether it was a [mere] touch that drew no line, and,
 * asked only for a mere touch, whether it was [onTape].
 */
internal class Touched(val mere: Boolean, val onTape: () -> Boolean)

/**
 * What a touch that has lifted with [tool] in hand comes to. A mere touch on a tape turns the
 * tape over, whatever is in hand; with the tape in hand a mere touch lays nothing, so it turns a
 * tape or does nothing at all. Anything else is a line, which the text highlighter makes into
 * marked text.
 */
internal fun liftedAs(tool: Tool, touch: Touched): Lifted = when {
    touch.mere && (tool == Tool.TAPE || touch.onTape()) -> Lifted.TAPE_TURNED
    tool == Tool.TEXT_HIGHLIGHTER -> Lifted.TEXT_MARKED
    else -> Lifted.LINE
}
