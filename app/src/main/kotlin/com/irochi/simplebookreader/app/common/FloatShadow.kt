package com.irochi.simplebookreader.app.common

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/**
 * The shadow under whatever floats over a page: the same on either side and a little deeper
 * below, wherever on the screen the thing floats. The shadow the system throws comes from a light
 * over the middle of the screen, so that a plate by the left edge throws it to the left and one
 * by the right edge to the right; this one never leans. Something shown at less than its full
 * [strength] throws as much less of a shadow.
 */
fun Modifier.floatShadow(shape: Shape, lift: Lift = Lift.PLATE, strength: Float = 1f): Modifier =
    dropShadow(
        shape,
        Shadow(
            radius = lift.blur.dp,
            color = Color.Black,
            offset = DpOffset(0.dp, lift.drop.dp),
            alpha = lift.depth * strength.coerceIn(0f, 1f),
        ),
    )
