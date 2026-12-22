package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.SvgArt
import com.irochi.simplebookreader.app.common.drawArt
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.PenLine

/**
 * The kinds of line the pen in use can draw, for the pens that have a choice: one thickness,
 * swelling, dashes, dots. Each is a button showing a short line of its kind.
 */
@Composable
internal fun LineKinds(kind: PenKind, setting: Setting) {
    val inUse = setting.pens.lineOf(kind) ?: return
    Row(
        Modifier.fillMaxWidth().height(PANEL_ROW.dp).padding(horizontal = PANEL_EDGE.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PenLine.entries.forEach { line ->
            LineButton(line, line == inUse, Modifier.weight(1f)) { setting.desk.set(setting.pens.with(kind, line)) }
        }
    }
}

@Composable
private fun LineButton(line: PenLine, chosen: Boolean, modifier: Modifier, onChoose: () -> Unit) {
    val look = panelLook()
    val name = stringResource(LINE_NAMES.getValue(line))
    Box(
        modifier
            .height(BUTTON_TALL.dp)
            .clip(CircleShape)
            .background(if (chosen) look.chosen else look.track)
            .selectable(chosen, role = Role.RadioButton, onClick = onChoose)
            .testTag(AnnotateTags.line(line))
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { Canvas(Modifier.size(LINE_LONG.dp, LINE_ROOM.dp)) { drawLineOf(line, look.ink) } }
}

/** A short line of each kind, from its picture. */
internal fun DrawScope.drawLineOf(line: PenLine, ink: Color) =
    drawArt(SvgArt.named(LINE_ART.getValue(line))) { ink }

private val LINE_ART = mapOf(
    PenLine.FIXED to "36a-line-fixed",
    PenLine.VARIABLE to "36b-line-variable",
    PenLine.DASHED to "36c-line-dashed",
    PenLine.DOTTED to "36d-line-dotted",
)

private val LINE_NAMES = mapOf(
    PenLine.FIXED to R.string.line_fixed,
    PenLine.VARIABLE to R.string.line_variable,
    PenLine.DASHED to R.string.line_dashed,
    PenLine.DOTTED to R.string.line_dotted,
)

private const val BUTTON_TALL = 32
private const val LINE_LONG = 30
private const val LINE_ROOM = 12
