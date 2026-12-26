package com.irochi.simplebookreader.app.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize

/**
 * The one way things move in the app. Nothing bounces; what goes leaves by the way it came, and
 * faster; nothing makes the reader wait; and what opens from something touched grows from there.
 */
object Motion {
    /** A window or menu opening from what was touched, and closing back into it. */
    val unfold: FiniteAnimationSpec<Float> = spring(dampingRatio = 1f, stiffness = 400f)
    val fold: FiniteAnimationSpec<Float> = spring(dampingRatio = 1f, stiffness = 700f)

    /** What floats over a page coming into sight where it stands, and going out of it. */
    val appear: FiniteAnimationSpec<Float> = tween(durationMillis = 200, easing = EaseInOut)
    val vanish: FiniteAnimationSpec<Float> = tween(durationMillis = 150, easing = EaseInOut)

    /** What floats over a page going from the place it had to another, without a bounce. */
    fun <T> move(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 400f)

    /** The ground and colour of what is chosen changing from one to the other, in milliseconds. */
    const val PICK = 150

    /** How small what unfolds is when it begins, against its full size. */
    const val FOLDED = 0.3f

    /** How long what unfolds takes to be seen through no longer, in milliseconds. */
    const val MIST = 120

    /** How long what folds away takes to go out of sight: so long that its folding is seen. */
    const val MIST_AWAY = 200
}

/**
 * How strongly something that floats over a page is seen just now, as it comes into sight or
 * goes out of it; null once it has gone, when it need not be there at all.
 */
@Composable
fun presence(shown: Boolean): Float? {
    val pace = if (shown) Motion.appear else Motion.vanish
    val strength by animateFloatAsState(if (shown) 1f else 0f, pace, label = "presence")
    return strength.takeIf { shown || it > 0f }
}

/** [colour] as it is just now, on its way from what it was: so the ground of what is chosen changes, never at once. */
@Composable
fun picked(colour: Color): Color {
    val now by animateColorAsState(colour, tween(Motion.PICK), label = "picked")
    return now
}

/** Has what it is put on come into sight when it is first shown, as a window that opens over the screen does. */
@Composable
fun Modifier.appearing(): Modifier {
    val seen = remember { Animatable(0f) }
    LaunchedEffect(seen) { seen.animateTo(1f, Motion.appear) }
    return graphicsLayer { alpha = seen.value }
}

/** How far open something that unfolds is just now: how large against its full size, and how clearly seen. */
class Unfolded(private val size: () -> Float, private val clear: () -> Float) {
    /** Where it grows from, a point of itself; the middle of its top edge until it is known. */
    var from: TransformOrigin = TransformOrigin(HALF, 0f)

    /** Scales and fades what it is put on, about the point it grows from. */
    fun on(modifier: Modifier): Modifier = modifier.graphicsLayer {
        scaleX = size()
        scaleY = size()
        alpha = clear()
        transformOrigin = from
    }

    /**
     * It grows from the middle of [source], which was touched, as far as that lies within itself:
     * a window [large] placed [at] a spot of the same room as the source.
     */
    fun growsFrom(source: IntRect, at: IntOffset, large: IntSize) {
        if (large.width == 0 || large.height == 0) return
        val across = (source.center.x - at.x).toFloat() / large.width
        val down = (source.center.y - at.y).toFloat() / large.height
        from = TransformOrigin(across.coerceIn(0f, 1f), down.coerceIn(0f, 1f))
    }

    private companion object {
        const val HALF = 0.5f
    }
}

/**
 * Something that opens from what was touched: while [open] it unfolds, and shut it folds back
 * before it goes. Null once it is shut and gone.
 */
@Composable
fun unfolded(open: Boolean): Unfolded? {
    val state = remember { MutableTransitionState(false) }
    state.targetState = open
    if (!state.currentState && !state.targetState) return null
    val folding = rememberTransition(state, label = "unfolded")
    val size = folding.animateFloat({ if (targetState) Motion.unfold else Motion.fold }, label = "size") {
        if (it) 1f else Motion.FOLDED
    }
    val mist = folding.animateFloat(
        { tween(if (targetState) Motion.MIST else Motion.MIST_AWAY, easing = EaseIn) },
        label = "clear",
    ) { if (it) 1f else 0f }
    return remember(folding) { Unfolded({ size.value }, { mist.value }) }
}
