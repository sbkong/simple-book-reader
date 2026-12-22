package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.Palettes
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.TapePattern

/** The top of the tape's panel: lifting every tape for a while, closing, and what the tape looks like now. */
@Composable
internal fun TapeTop(setting: Setting) {
    val lifted = setting.state.tapesLifted
    PanelTitle(
        name = R.string.tool_tape,
        onClose = setting.onClose,
        far = {
            val back = panelLook().chosen.takeIf { lifted }
            RoundButton(Glyph.TAPE_HIDE, R.string.tape_lift, AnnotateTags.TAPES_LIFTED, back) {
                setting.desk.touchUps.liftTapes(!lifted)
            }
            Box(Modifier.width(12.dp))
        },
    )
    TapeSample(setting.pens.more.tapePattern, setting.pens.nibOf(PenKind.TAPE).color)
}

@Composable
internal fun TapeSize(setting: Setting) {
    SizeSlider(setting.pens.nibOf(PenKind.TAPE).size, Sliding(R.string.slider_size, AnnotateTags.SIZE)) {
        setting.resize(PenKind.TAPE, it)
    }
}

@Composable
internal fun TapeSwitches(setting: Setting) {
    Choice(R.string.tool_straight, AnnotateTags.STRAIGHT, LineFamily.TAPE in setting.pens.more.straight) {
        setting.straighten(LineFamily.TAPE, it)
    }
    Choice(R.string.tool_fit_text, AnnotateTags.FIT_TEXT, LineFamily.TAPE in setting.pens.more.fitText) {
        setting.fitText(LineFamily.TAPE, it)
    }
}

/** A tape is of one colour or printed with a pattern. */
@Composable
internal fun TapeFill(setting: Setting) {
    val printed = setting.pens.more.tapePattern != null
    Row(Modifier.fillMaxWidth().padding(horizontal = PANEL_EDGE.dp, vertical = 6.dp).height(HALVES.dp)) {
        Half(R.string.tape_color, AnnotateTags.TAPE_PLAIN, !printed) { setting.printTape(null) }
        Half(R.string.tape_pattern, AnnotateTags.TAPE_PRINTED, printed) { setting.printTape(TapePattern.CROSSES) }
    }
}

/** One of two choices side by side; the one chosen lies on a grey pill and is written heavier. */
@Composable
private fun RowScope.Half(name: Int, tag: String, chosen: Boolean, onChoose: () -> Unit) {
    val look = panelLook()
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(CircleShape)
            .background(if (chosen) look.track else Color.Transparent)
            .selectable(chosen, role = Role.Tab, onClick = onChoose)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        val weight = if (chosen) FontWeight.Bold else FontWeight.Normal
        Text(stringResource(name), color = if (chosen) look.ink else look.off, fontSize = 15.sp, fontWeight = weight)
    }
}

/** The colours of a plain tape, or the patterns of a printed one. */
@Composable
internal fun TapeLooks(setting: Setting) {
    if (setting.pens.more.tapePattern == null) {
        PalettePages(setting.paletteOf(PenKind.TAPE, Palettes.TAPE)) { setting.recolor(PenKind.TAPE, it) }
    } else {
        PatternGrid(setting.pens.more.tapePattern, setting::printTape)
    }
}

@Composable
internal fun TapeAll(setting: Setting) {
    Deed(R.string.tape_clear, AnnotateTags.TAPES_CLEAR) { setting.desk.touchUps.clearTapes(setting.actions.pages()) }
}

/** The patterns, three to a row. The one on the tape has a dark frame. */
@Composable
private fun PatternGrid(inUse: TapePattern?, onChoose: (TapePattern) -> Unit) {
    val rows = Arrangement.spacedBy(8.dp)
    Column(Modifier.padding(horizontal = PANEL_EDGE.dp, vertical = 8.dp), verticalArrangement = rows) {
        TapePattern.entries.chunked(PATTERNS_IN_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { pattern -> PatternSwatch(pattern, pattern == inUse) { onChoose(pattern) } }
            }
        }
    }
}

private const val PATTERNS_IN_ROW = 3
private const val HALVES = 40
