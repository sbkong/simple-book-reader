package com.irochi.simplebookreader.app.common

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Takes a value from [from] to [to] a frame at a time, telling [onStep] each value on the way.
 * [millis] is how long the whole way is to take; it is asked again every frame, so that a glide
 * under way can be hurried along.
 */
internal suspend fun glide(from: Float, to: Float, easing: Easing, millis: () -> Float, onStep: (Float) -> Unit) {
    if (from == to) return
    var gone = 0f
    var last = withFrameNanos { it }
    while (gone < 1f) {
        val now = withFrameNanos { it }
        gone = min(1f, gone + (now - last) / NANOS_IN_A_MILLI / max(millis(), 1f))
        last = now
        onStep(from + (to - from) * easing.transform(gone))
    }
}

/**
 * The rest of a turn of the page, from where it is, [from], to its end or back to its start.
 * A page a finger has already brought part of the way goes on at once, so it does not stop in the
 * hand; one starting from rest, or falling back, moves off gently. While [waiting] says more turns
 * are asked for, this one is hurried.
 */
internal suspend fun glideTurn(from: Float, to: Float, waiting: () -> Int, onStep: (Float) -> Unit) {
    val easing = if (from != 0f && to != 0f) LinearOutSlowInEasing else FastOutSlowInEasing
    glide(from, to, easing, { turnMillis(waiting()) * abs(to - from) }, onStep)
}

/**
 * How long a whole turn takes while [waiting] more are asked for after it: a reader turning
 * faster than pages do still sees every one turn, each the quicker the further behind they are.
 */
internal fun turnMillis(waiting: Int): Float = max(TURN_MILLIS / (1 + max(waiting, 0)), SHORTEST_TURN_MILLIS)

private const val TURN_MILLIS = 380f
private const val SHORTEST_TURN_MILLIS = 120f
private const val NANOS_IN_A_MILLI = 1_000_000f
