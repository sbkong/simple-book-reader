package com.irochi.simplebookreader.app.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * The switch at the end of a row, drawn for this app rather than taken from the theme's parts: a
 * round-ended track, quiet while off and in the theme's accent while on, and a plain round knob
 * that slides from one end to the other. It is small beside the words it goes with; the row is
 * what is touched, not the switch. One that cannot be changed is faint.
 */
@Composable
internal fun RowSwitch(on: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    val colours = MaterialTheme.colorScheme
    val along by animateFloatAsState(if (on) 1f else 0f, tween(SLIDE_MILLIS), label = "row switch")
    val track = lerp(colours.outline.copy(alpha = OFF_TRACK), colours.primary, along)
    // Off, the knob is the lightest thing there is: all but white on a light panel, and on a dark
    // one as light as what is written, never a dark hole in the track.
    val light = colours.surface.luminance() > HALF
    val knob = lerp(if (light) colours.surfaceContainerLowest else colours.onSurface, colours.onPrimary, along)
    val room = modifier.size(Tokens.SWITCH_WIDE.dp, Tokens.SWITCH_TALL.dp)
    Canvas(room.alpha(if (enabled) 1f else CANNOT).testTag(BookTags.ROW_SWITCH)) {
        drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
        drawKnob(knob, along)
    }
}

/** The knob, [along] its way from the track's beginning to its end, with a little shadow under it. */
private fun DrawScope.drawKnob(colour: Color, along: Float) {
    val radius = size.height / 2 - KNOB_IN.dp.toPx()
    val from = size.height / 2
    val at = Offset(from + (size.width - size.height) * along, size.height / 2)
    drawCircle(Color.Black.copy(alpha = KNOB_SHADOW), radius, at + Offset(0f, KNOB_DROP.dp.toPx()))
    drawCircle(colour, radius, at)
}

private const val SLIDE_MILLIS = 140
private const val HALF = 0.5f

/** How much of the colour of a line the track has while off: there, but quiet. */
private const val OFF_TRACK = 0.5f

/** How faint a switch is that cannot be changed, as the theme has it for anything disabled. */
private const val CANNOT = 0.38f

/** How far in from the track's edge the knob keeps, in dp. */
private const val KNOB_IN = 2.5f
private const val KNOB_DROP = 0.75f
private const val KNOB_SHADOW = 0.18f
