package com.irochi.simplebookreader.app.common

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import com.irochi.simplebookreader.domain.reading.Sheet
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Shows what it is put on as [sheet] has it just now: lifted about its hinge, slid or moved aside,
 * faint or in shade.
 */
fun Modifier.sheet(screenWidth: Int, sheet: () -> Sheet): Modifier =
    graphicsLayer {
        val now = sheet()
        alpha = now.strength
        translationX = now.slid * screenWidth + now.moved * size.width
        // Seen from in front, a page hinged at its left lifts its right edge toward the reader.
        rotationY = if (now.hingedLeft) -now.lifted else now.lifted
        transformOrigin = TransformOrigin(now.hinge, HALF)
        // Far enough away that the lifted edge never comes up to the eye.
        val reach = max(abs(now.hinge), abs(1f - now.hinge)) * size.width
        cameraDistance = max(reach * EYE_DISTANCE / CAMERA_UNIT, NEAREST_EYE)
    }.drawWithContent {
        drawContent()
        val now = sheet()
        if (now.shade > 0f) drawRect(Color.Black, alpha = now.shade)
        if (now.lifted > 0f) drawShadowBeside(now)
    }.graphicsLayer {
        // While it moves, what is on the sheet is kept as one picture: a page with hundreds of lines
        // drawn on it is then not drawn anew for every step of the turn. At rest it is drawn as it
        // is, which stays sharp however much the page is enlarged.
        compositingStrategy = if (sheet().moves) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }

private val Sheet.hingedLeft: Boolean get() = hinge < HALF

/** Whether the sheet is anything but lying flat in its place, in full strength and in no shade. */
private val Sheet.moves: Boolean
    get() = lifted != 0f || slid != 0f || moved != 0f || strength < 1f || shade > 0f

/**
 * The shadow a lifted page throws just past its free edge, on whatever lies under it. It is drawn
 * as part of the page, so it draws in as the page stands up, and is deepest half-way.
 */
private fun DrawScope.drawShadowBeside(sheet: Sheet) {
    val turn = Math.toRadians(sheet.lifted.toDouble())
    val depth = (sin(turn) * cos(turn)).toFloat() * DEEPEST_EDGE_SHADOW
    val width = size.width * EDGE_SHADOW_WIDTH
    val edge = if (sheet.hingedLeft) size.width else 0f
    val far = if (sheet.hingedLeft) edge + width else edge - width
    val fading = Brush.horizontalGradient(listOf(Color.Black.copy(alpha = depth), Color.Transparent), edge, far)
    drawRect(fading, Offset(minOf(edge, far), 0f), Size(width, size.height))
}

private const val HALF = 0.5f

/** The eye is this many times the page's reach away from it. */
private const val EYE_DISTANCE = 6f

/** A camera distance of one is this many pixels. */
private const val CAMERA_UNIT = 72f
private const val NEAREST_EYE = 8f
private const val DEEPEST_EDGE_SHADOW = 0.7f
private const val EDGE_SHADOW_WIDTH = 0.08f
