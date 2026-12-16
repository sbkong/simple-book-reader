package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R

/**
 * A page to try the ways of the pen on. With only the pen drawing, a finger leaves nothing here
 * and a pen draws, as in a book; otherwise both draw. What is drawn is gone when the settings
 * are left or that way of the pen is changed.
 */
@Composable
internal fun BoxScope.HabitSample(chosen: Set<PenHabit>) {
    val penOnly = PenHabit.ONLY_THE_PEN_DRAWS in chosen
    var lines by remember(penOnly) { mutableStateOf(emptyList<List<Offset>>()) }
    // What may draw just now is said over the page, not on it: the page is left clear to draw on.
    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
        val says = if (penOnly) R.string.sample_pen_only else R.string.sample_pen_and_finger
        Text(stringResource(says), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.labelMedium)
        Box(Modifier.weight(1f).aspectRatio(PAGE_SHAPE, matchHeightConstraintsFirst = true).clipToBounds()) {
            SamplePage(1)
            val sheet = Modifier.fillMaxSize().paper(LocalPaper.current).testTag(BookTags.SAMPLE_PEN)
            Canvas(
                sheet.pointerInput(penOnly) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (drawsHere(down.type, penOnly)) follow(down) { lines = it(lines) }
                    }
                },
            ) { lines.forEach { drawTried(it) } }
        }
    }
}

/** Whether a touch of this kind draws on the sample: a pen always, a finger unless only the pen may. */
internal fun drawsHere(touch: PointerType, penOnly: Boolean): Boolean =
    touch == PointerType.Stylus || touch == PointerType.Eraser || !penOnly

/**
 * Follows the touch that came [down] until it lifts. [onLines] is given, for its beginning and
 * for every step, what is to be made of the lines so far: a new line begun, or the last one grown.
 */
private suspend fun AwaitPointerEventScope.follow(
    down: PointerInputChange,
    onLines: ((List<List<Offset>>) -> List<List<Offset>>) -> Unit,
) {
    down.consume()
    onLines { it + listOf(listOf(down.position)) }
    do {
        val touch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        val pressed = touch?.pressed == true
        if (touch != null && pressed) {
            touch.consume()
            onLines { it.dropLast(1) + listOf(it.last() + touch.position) }
        }
    } while (pressed)
}

private fun DrawScope.drawTried(line: List<Offset>) {
    if (line.size < 2) return
    val path = Path().apply {
        moveTo(line.first().x, line.first().y)
        line.drop(1).forEach { lineTo(it.x, it.y) }
    }
    drawPath(path, SAMPLE_INK, style = Stroke(SAMPLE_PEN_WIDTH.dp.toPx(), cap = StrokeCap.Round))
}

private const val SAMPLE_PEN_WIDTH = 2
private const val SAMPLE_INK_ARGB = 0xFF1447FF
private val SAMPLE_INK = Color(SAMPLE_INK_ARGB)
