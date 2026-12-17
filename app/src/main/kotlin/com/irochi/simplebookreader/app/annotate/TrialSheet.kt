package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.paper
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlin.math.roundToInt
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role

/**
 * A sheet in the panel of the pens to try the pen on before writing in the book: a piece of the
 * page's paper, on which a line comes out as thick, as dark and in the colour it would in the
 * book, by the pen as it is set just now. Changing the pen shows what was tried anew with the
 * pen as changed. Nothing tried here is kept; the word at its corner clears the sheet, and so does
 * shutting the panel.
 */
@Composable
internal fun TrialSheet(family: LineFamily, setting: Setting) {
    var tried by remember { mutableStateOf(emptyList<TrialLine>()) }
    var live by remember { mutableStateOf<TrialLine?>(null) }
    val paper = LocalPaper.current
    val page = LocalPagesOnScreen.current.pageSize
    val pens = setting.pens
    val room = Modifier.padding(horizontal = PANEL_EDGE.dp, vertical = 6.dp).fillMaxWidth().height(SHEET.dp)
    Box(room.clip(RoundedCornerShape(ROUND.dp))) {
        // White paper shown as the book's paper is, so that a colour looks here as it will there.
        val sheet = Modifier.matchParentSize().paper(paper).background(Color.White).testTag(AnnotateTags.TRIAL_SHEET)
        Canvas(
            sheet.pointerInput(Unit) {
                awaitEachGesture {
                    val line = followTrial { live = it }
                    tried = tried + line
                    live = null
                }
            },
        ) {
            val lines = (tried + listOfNotNull(live)).mapNotNull { strokeOf(it, family, pens, page) }
            val shown = asMarkedOn(paper, lines.map { it.first })
            shown.forEachIndexed { at, line -> draw(line, lines[at].second) }
        }
        if (tried.isEmpty() && live == null) TrialHint(Modifier.align(Alignment.Center))
        if (tried.isNotEmpty()) TrialClear(Modifier.align(Alignment.TopEnd)) { tried = emptyList() }
    }
}

@Composable
private fun TrialHint(modifier: Modifier) {
    Text(stringResource(R.string.trial_sheet), modifier, color = HINT, fontSize = 13.sp)
}

@Composable
private fun TrialClear(modifier: Modifier, onClear: () -> Unit) {
    // A word that says what it does: a cross here was taken for shutting the panel.
    val look = panelLook()
    val plate = modifier.padding(6.dp).clip(RoundedCornerShape(PLATE_ROUND.dp)).background(look.track)
    Text(
        stringResource(R.string.trial_clear),
        plate.clickable(role = Role.Button, onClick = onClear).padding(horizontal = 12.dp, vertical = 5.dp)
            .testTag(AnnotateTags.TRIAL_CLEAR),
        color = look.ink,
        fontSize = 13.sp,
    )
}

/** Follows one finger or pen over the sheet until it lifts, telling [onGrown] of the line as it grows. */
private suspend fun AwaitPointerEventScope.followTrial(onGrown: (TrialLine) -> Unit): TrialLine {
    val down = awaitFirstDown()
    down.consume()
    var line = TrialLine(emptyList(), emptyList()).through(down)
    onGrown(line)
    while (true) {
        val touch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        if (touch?.pressed != true) return line
        touch.consume()
        line = line.through(touch)
        onGrown(line)
    }
}

/**
 * The line as the pen of [family] would leave it in the book, and where the sheet lies on a page
 * to draw it by. The sheet is taken for the top left corner of a page as large as the pages on
 * the screen are just now, [page], so the line is as thick here as there; with no page laid out
 * it is taken for a page some sheets wide. Null for less than a line.
 */
internal fun DrawScope.strokeOf(
    line: TrialLine,
    family: LineFamily,
    pens: Pens,
    page: Size?,
): Pair<PageAnnotation, PagePlacement>? {
    if (line.spots.size < 2) return null
    val whole = page ?: Size(size.width * SHEETS_ACROSS, size.width * SHEETS_ACROSS * TALLER)
    val across = (size.width / whole.width).coerceAtMost(1f)
    val place = PagePlacement(ContentBounds(0f, 0f, across, (size.height / whole.height).coerceAtMost(1f)))
    val sheet = IntSize(size.width.roundToInt(), size.height.roundToInt())
    val points = line.spots.map { place.onPage(it, sheet) }
    val stroke = if (family == LineFamily.MARKER) pens.highlighter(points) else pens.pen(points, line.pressures)
    return PageAnnotation.Ink(PageIndex(0), stroke) to place
}

private const val SHEET = 150
private const val ROUND = 12
private const val SHEETS_ACROSS = 3f
private const val TALLER = 1.4f
private const val HINT_ARGB = 0xFF9A9A9A
private val HINT = Color(HINT_ARGB)
private const val PLATE_ROUND = 50
