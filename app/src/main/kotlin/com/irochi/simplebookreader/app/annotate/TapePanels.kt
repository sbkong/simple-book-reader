package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.Palettes
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.TapePattern

/** The top of the tape's panel: lifting every tape for a while, closing, and what the tape looks like now. */
@Composable
internal fun TapeTop(setting: Setting) {
    PanelTitle(R.string.tool_tape, setting.onClose) {
        FilterChip(
            selected = setting.state.tapesLifted,
            onClick = { setting.desk.touchUps.liftTapes(!setting.state.tapesLifted) },
            label = { Text(stringResource(R.string.tape_lift)) },
            modifier = Modifier.padding(start = 12.dp).testTag(AnnotateTags.TAPES_LIFTED),
        )
    }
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = !printed,
            onClick = { setting.printTape(null) },
            label = { Text(stringResource(R.string.tape_color)) },
            modifier = Modifier.testTag(AnnotateTags.TAPE_PLAIN),
        )
        FilterChip(
            selected = printed,
            onClick = { setting.printTape(TapePattern.CROSSES) },
            label = { Text(stringResource(R.string.tape_pattern)) },
            modifier = Modifier.testTag(AnnotateTags.TAPE_PRINTED),
        )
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
    Deed(R.string.tape_clear, AnnotateTags.TAPES_CLEAR) { setting.desk.touchUps.clearTapes(setting.actions.page()) }
}

/** The patterns, three to a row. The one on the tape has a dark frame. */
@Composable
private fun PatternGrid(inUse: TapePattern?, onChoose: (TapePattern) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TapePattern.entries.chunked(PATTERNS_IN_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { pattern -> PatternSwatch(pattern, pattern == inUse) { onChoose(pattern) } }
            }
        }
    }
}

private const val PATTERNS_IN_ROW = 3
