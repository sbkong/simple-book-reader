package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.PenKind

@Composable
internal fun MarkerTop(setting: Setting) {
    PanelTitle(null, setting.onClose)
    KindRow(Kinds(PenKind.of(LineFamily.MARKER), setting.pens.markerType, setting)) {
        setting.desk.set(setting.pens.copy(markerType = it))
    }
}

@Composable
internal fun MarkerSize(setting: Setting) {
    val kind = setting.pens.markerType
    SizeSlider(setting.pens.nibOf(kind).size, Sliding(R.string.slider_size, AnnotateTags.SIZE)) {
        setting.resize(kind, it)
    }
}

@Composable
internal fun MarkerStrength(setting: Setting) {
    val kind = setting.pens.markerType
    SizeSlider(setting.pens.nibOf(kind).strength, Sliding(R.string.slider_strength, AnnotateTags.STRENGTH)) {
        setting.strengthen(kind, it)
    }
}

@Composable
internal fun MarkerSwitches(setting: Setting) {
    Choice(R.string.tool_straight, AnnotateTags.STRAIGHT, LineFamily.MARKER in setting.pens.more.straight) {
        setting.straighten(LineFamily.MARKER, it)
    }
    Choice(R.string.tool_fit_text, AnnotateTags.FIT_TEXT, LineFamily.MARKER in setting.pens.more.fitText) {
        setting.fitText(LineFamily.MARKER, it)
    }
}

@Composable
internal fun MarkerColors(setting: Setting) {
    val kind = setting.pens.markerType
    PalettePages(setting.paletteOf(kind)) { setting.recolor(kind, it) }
}
