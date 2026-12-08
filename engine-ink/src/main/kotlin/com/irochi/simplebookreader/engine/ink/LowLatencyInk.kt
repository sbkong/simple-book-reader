package com.irochi.simplebookreader.engine.ink

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.ink.authoring.compose.InProgressStrokes
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.strokes.Stroke

/**
 * Takes the reader's pen or finger and draws the line under it with as little delay as the device
 * allows. When the pen lifts, [onStroke] gets the spots it passed through, measured from this
 * surface's top left corner; the line then disappears from here, so the caller draws it from then on.
 */
@Composable
fun LowLatencyInk(brush: WetBrush, modifier: Modifier = Modifier, onStroke: (List<Offset>) -> Unit) {
    val inkBrush = remember(brush) {
        val family = if (brush.seeThrough) StockBrushes.highlighter() else StockBrushes.marker()
        Brush.createWithColorIntArgb(family, brush.argb, brush.widthPx.coerceAtLeast(FINEST), FINEST)
    }
    Box(modifier) {
        InProgressStrokes(
            defaultBrush = inkBrush,
            onStrokesFinished = { finished -> finished.forEach { onStroke(spotsOf(it)) } },
        )
    }
}

private fun spotsOf(stroke: Stroke): List<Offset> {
    val inputs = stroke.inputs
    return (0 until inputs.size).map { index -> inputs[index].let { Offset(it.x, it.y) } }
}

/** The smallest distance, in pixels, the line treats as different. */
private const val FINEST = 0.1f
