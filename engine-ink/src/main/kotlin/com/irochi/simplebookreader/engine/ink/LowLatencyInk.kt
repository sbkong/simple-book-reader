package com.irochi.simplebookreader.engine.ink

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.strokes.Stroke

/**
 * Takes the reader's pen or finger and draws the line under it with as little delay as the device
 * allows. When the pen lifts, [onStroke] gets the line; it then disappears from here, so the caller
 * draws it from then on. Touches [guard] takes for a resting hand draw nothing.
 */
@Composable
fun LowLatencyInk(
    brush: WetBrush,
    modifier: Modifier,
    guard: PalmGuard,
    onStroke: (DrawnStroke) -> Unit,
) {
    val pointers = remember(guard) { Pointers(guard) }
    Box(modifier.watchedBy(pointers)) { Surface(brush, pointers, onStroke) }
}

/** Touches are seen here before the drawing surface sees them: one consumed here is one the surface leaves alone. */
private fun Modifier.watchedBy(pointers: Pointers): Modifier = pointerInput(pointers) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach(pointers::seen)
    }
}

/** The drawing surface itself: it draws under the pen and hands over each line as it ends. */
@Composable
private fun Surface(brush: WetBrush, pointers: Pointers, onStroke: (DrawnStroke) -> Unit) {
    val brushes = remember(brush) { Brushes(brush) }
    InProgressStrokes(
        defaultBrush = brushes.plain,
        nextBrush = { brushes.forPointer(pointers.latestDown) },
        onStrokesFinished = { finished -> finished.forEach { onStroke(drawn(it, brush.pressure)) } },
    )
}

/** The brush for a finger, and the one for a pen that tells how hard it presses. */
private class Brushes(private val brush: WetBrush) {
    val plain: Brush = make(pressure = false)
    private val pressed: Brush? = if (brush.pressure) make(pressure = true) else null

    fun forPointer(type: PointerType): Brush = pressed.takeIf { type == PointerType.Stylus } ?: plain

    private fun make(pressure: Boolean): Brush {
        val family = when {
            brush.seeThrough -> StockBrushes.highlighter()
            pressure -> StockBrushes.pressurePen()
            else -> StockBrushes.marker()
        }
        // A pressure pen is at its widest under the hardest press, which the caller draws 1.6 times as wide.
        val width = brush.widthPx * (if (pressure) HARDEST else 1f)
        return Brush.createWithColorIntArgb(family, brush.argb, width.coerceAtLeast(FINEST), FINEST)
    }
}

/** Watches the touches on the surface: which kind landed last, and which belong to a resting hand. */
private class Pointers(private val guard: PalmGuard) {
    private val resting = mutableSetOf<Long>()
    var latestDown: PointerType = PointerType.Touch
        private set

    fun seen(change: PointerInputChange) {
        val pen = change.type == PointerType.Stylus || change.type == PointerType.Eraser
        if (change.changedToDown()) {
            latestDown = change.type
            if (guard.takesForAHand(pen)) resting += change.id.value
        } else if (pen) {
            guard.penMoved()
        }
        if (change.id.value in resting) {
            change.consume()
            if (!change.pressed) resting -= change.id.value
        }
    }
}

private fun drawn(stroke: Stroke, wantsPressure: Boolean): DrawnStroke {
    val inputs = stroke.inputs
    val spots = (0 until inputs.size).map { index -> inputs[index].let { Offset(it.x, it.y) } }
    // A finger also reports a pressure, but it is the size of the touch, not how hard it presses.
    val fromPen = wantsPressure && inputs.hasPressure() && inputs.getToolType() == InputToolType.STYLUS
    val pressures = if (fromPen) (0 until inputs.size).map { inputs[it].pressure.coerceIn(0f, 1f) } else emptyList()
    return DrawnStroke(spots, pressures)
}

/** The smallest distance, in pixels, the line treats as different. */
private const val FINEST = 0.1f
private const val HARDEST = 1.6f
