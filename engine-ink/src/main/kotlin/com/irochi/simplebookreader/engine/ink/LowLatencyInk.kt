package com.irochi.simplebookreader.engine.ink

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushBehavior
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushTip
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.StockBrushes

/**
 * Takes the reader's pen or finger and draws the line under it with as little delay as the device
 * allows. The moment the pen lifts, [onStroke] gets the line, and the caller draws it from then on.
 * Touches [guard] takes for a resting hand draw nothing. Before that, [onGrowing] is told the line
 * as far as it has come whenever it grows, and nothing when the touch was taken back.
 *
 * The line is taken from the touches themselves, not from the drawing surface: the surface hands a
 * line over up to half a second after the pen has lifted, and a line still on its way was lost
 * when the page was turned or the book left in that time.
 */
@Composable
fun LowLatencyInk(
    brush: WetBrush,
    modifier: Modifier,
    guard: PalmGuard,
    onGrowing: (DrawnStroke?) -> Unit = {},
    onStroke: (DrawnStroke) -> Unit,
) {
    val report = rememberUpdatedState(onStroke)
    val growing = rememberUpdatedState(onGrowing)
    val wanted = Wanted(brush.pressure, brush.penOnly)
    val pointers = remember(guard, wanted) {
        Pointers(guard, wanted, Told({ growing.value(it) }) { report.value(it) })
    }
    Box(modifier.watchedBy(pointers)) { Surface(brush, pointers) }
}

/** Touches are seen here before the drawing surface sees them: one consumed here is one the surface leaves alone. */
private fun Modifier.watchedBy(pointers: Pointers): Modifier = pointerInput(pointers) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach(pointers::seen)
    }
}

/** The drawing surface itself: it only shows the line under the pen. What it finishes later is not needed. */
@Composable
private fun Surface(brush: WetBrush, pointers: Pointers) {
    val brushes = remember(brush) { Brushes(brush) }
    InProgressStrokes(
        defaultBrush = brushes.plain,
        nextBrush = { brushes.forPointer(pointers.latestDown) },
        onStrokesFinished = {},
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
            // A pen that keeps one width however it is pressed draws as a marker does.
            pressure && brush.swell.swells -> swelling(brush.swell)
            else -> StockBrushes.marker()
        }
        return Brush.createWithColorIntArgb(family, brush.argb, brush.widthPx.coerceAtLeast(FINEST), FINEST)
    }
}

/**
 * A round pen whose line is as many times its set width as [swell] says: thinnest under the
 * lightest touch, widest under the hardest press, and evenly in between. That is the rule the
 * finished line is kept by, so the line under the pen is the line that stays.
 */
private fun swelling(swell: WetSwell): BrushFamily {
    val pressure = SourceNode(SourceNode.Source.NORMALIZED_PRESSURE, 0f, 1f)
    val size = TargetNode(TargetNode.Target.SIZE_MULTIPLIER, swell.lightest, swell.hardest, pressure)
    return BrushFamily(tip = BrushTip(behaviors = listOf(BrushBehavior(size))))
}

/**
 * Watches the touches on the surface: which kind landed last, which belong to a resting hand, and
 * the line each of the others draws, reported when it lifts.
 */
private class Pointers(
    private val guard: PalmGuard,
    private val wanted: Wanted,
    private val told: Told,
) {
    private val resting = mutableSetOf<Long>()
    private val lines = mutableMapOf<Long, Line>()
    private val fingers = mutableSetOf<Long>()
    var latestDown: PointerType = PointerType.Touch
        private set

    fun seen(change: PointerInputChange) {
        val pen = change.type == PointerType.Stylus || change.type == PointerType.Eraser
        if (change.changedToDown()) landed(change, pen) else if (pen) guard.penMoved()
        if (!change.pressed) fingers -= change.id.value
        if (change.id.value in resting) {
            change.consume()
            if (!change.pressed) resting -= change.id.value
        } else {
            follow(change)
        }
    }

    /** A touch has come down: a hand to rest, or something to draw with. */
    private fun landed(change: PointerInputChange, pen: Boolean) {
        latestDown = change.type
        // Asked first either way, so the guard knows the pen is on the screen.
        val hand = guard.takesForAHand(pen)
        if (hand || (wanted.penOnly && !pen)) resting += change.id.value
        if (pen) handWasHereFirst() else fingers += change.id.value
    }

    /**
     * The pen has come down. Whatever fingers were drawing were the hand that holds it, landed
     * before it: their lines come to nothing, and they rest from here on.
     */
    private fun handWasHereFirst() {
        val drawing = lines.keys.filter { it in fingers }
        if (drawing.isEmpty()) return
        lines -= drawing.toSet()
        resting += drawing
        told.onGrowing(null)
    }

    /** Adds where the touch is now to its line, and hands the line over when the touch lifts. */
    private fun follow(change: PointerInputChange) {
        val id = change.id.value
        // A finger also reports a pressure, but it is the size of the touch, not how hard it presses.
        val pressed = wanted.pressure && change.type == PointerType.Stylus
        if (change.changedToDown()) lines[id] = Line(pressed)
        val line = lines[id] ?: return
        change.historical.forEach { line.add(it.position, change.pressure) }
        line.add(change.position, change.pressure)
        if (!change.pressed) {
            lines -= id
            // A touch the system took back, as it does with a palm, comes as a lift already consumed.
            if (change.isConsumed) told.onGrowing(null) else told.onStroke(line.drawn())
        } else {
            told.onGrowing(line.drawn())
        }
    }
}

/** Who hears of a line: as it grows, with nothing when it came to nothing, and when it is finished. */
private class Told(val onGrowing: (DrawnStroke?) -> Unit, val onStroke: (DrawnStroke) -> Unit)

/** What the brush asks of the touches: how hard a pen presses, and whether only a pen may draw. */
private data class Wanted(val pressure: Boolean, val penOnly: Boolean)

/** The line one touch draws: where it went, and how hard it pressed there when that is wanted. */
private class Line(private val withPressure: Boolean) {
    private val spots = mutableListOf<Offset>()
    private val pressures = mutableListOf<Float>()

    fun add(spot: Offset, pressure: Float) {
        // Lifting reports the last spot once more.
        if (spots.lastOrNull() == spot) return
        spots += spot
        if (withPressure) pressures += pressure.coerceIn(0f, 1f)
    }

    fun drawn() = DrawnStroke(spots.toList(), pressures.toList())
}

/** The smallest distance, in pixels, the line treats as different. */
private const val FINEST = 0.1f
