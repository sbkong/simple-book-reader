package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import com.irochi.simplebookreader.domain.annotation.PenKind
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The short line shown at the tip of the pen in use, as that pen would draw it. [path] is where it
 * runs, as an SVG path in the pen's own space, starting at the tip. [widthAt] gives its thickness
 * at each step from how far along the line the step is, from 0 to 1, and how nearly it runs down
 * to the right, from 0, up to the right, to 1. The line is [moved] to where the pen's tip is.
 */
internal class PenSample(
    private val path: String,
    val alpha: Float = 1f,
    val cap: StrokeCap = StrokeCap.Round,
    val moved: Offset = TIP,
    val widthAt: (Float, Float) -> Float,
) {
    val measured: PathMeasure by lazy {
        PathMeasure().apply { setPath(PathParser().parsePathString(path).toPath(), forceClosed = false) }
    }
}

/**
 * Draws as much of [sample] as is [shown], from 0, none of it, to 1, all of it, in [color]. The
 * line is drawn a short step at a time, so that it can be thicker in some places than in others.
 */
internal fun DrawScope.drawSample(sample: PenSample, color: Color, shown: Float) {
    val line = sample.measured
    val ink = color.copy(alpha = sample.alpha)
    scale(size.width / PEN_ACROSS, pivot = Offset.Zero) {
        repeat((STEPS * shown).toInt()) { step ->
            val from = line.getPosition(line.length * step / STEPS) + sample.moved
            val to = line.getPosition(line.length * (step + 1) / STEPS) + sample.moved
            drawLine(ink, from, to, sample.widthAt(step.toFloat() / STEPS, slantOf(from, to)), sample.cap)
        }
    }
}

/** How nearly a step from [from] to [to] runs down to the right: 1 when it does, 0 when it runs up to the right. */
internal fun slantOf(from: Offset, to: Offset): Float {
    val long = hypot(to.x - from.x, to.y - from.y)
    return if (long == 0f) HALF else abs((to.x - from.x) + (to.y - from.y)) / (long * DIAGONAL)
}

internal val PenKind.sample: PenSample
    get() = when (this) {
        PenKind.CALLIGRAPHY -> BROAD_NIB
        PenKind.BALLPOINT -> BALL
        PenKind.PENCIL -> LEAD
        PenKind.BRUSH -> BRISTLE
        PenKind.HIGHLIGHTER -> CHISEL
        PenKind.MARKER -> FELT
        PenKind.PEN, PenKind.TAPE -> FINE_NIB
    }

/** A wave from the tip up to the right and over. */
private const val WAVE = "M42 -6 C56 -24 80 -34 89 -24 C95 -16 80 -12 85 -4 C89 2 103 -4 110 -9"

/** A line that rises from the tip and turns a small loop. */
private const val CURL = "M44 -6 C54 -20 80 -32 86 -20 C90 -10 72 -6 75 -16 C78 -26 98 -22 108 -24"

/** The pens' tips lie this far below the top of their pictures, and the brush's to the right of the middle. */
private const val TIP_DOWN = 4f
private const val BRUSH_ASIDE = 4.5f
private val TIP = Offset(0f, TIP_DOWN)
private val BRUSH_TIP = Offset(BRUSH_ASIDE, TIP_DOWN)

private val FINE_NIB = PenSample("M50 2 H101") { _, _ -> FINE }
private val BROAD_NIB = PenSample(WAVE) { _, slant -> FINE + (BROAD - FINE) * slant }
private val BALL = PenSample(CURL) { _, _ -> EVEN }
private val LEAD = PenSample(CURL, alpha = SOFT) { _, _ -> EVEN }
private val BRISTLE = PenSample(WAVE, moved = BRUSH_TIP) { along, _ -> BROAD - (BROAD - FINE) * along }
private val CHISEL = PenSample(WAVE, alpha = MARKING, cap = StrokeCap.Butt) { _, _ -> BROAD }
private val FELT = PenSample(WAVE, alpha = MARKING) { _, _ -> BROAD }

private const val STEPS = 48
private const val HALF = 0.5f
private const val DIAGONAL = 1.41421356f
private const val FINE = 2.2f
private const val EVEN = 3f
private const val BROAD = 10f
private const val SOFT = 0.7f
private const val MARKING = 0.6f
