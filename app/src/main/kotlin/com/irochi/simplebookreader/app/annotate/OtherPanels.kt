package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.Erasable

@Composable
internal fun EraserTop(setting: Setting) {
    PanelTitle(R.string.eraser_title, setting.onClose)
    Ways(
        listOf(
            Way(R.string.eraser_whole, AnnotateTags.ERASER_WHOLE, !setting.pens.eraserCuts) { setting.cut(false) },
            Way(R.string.eraser_part, AnnotateTags.ERASER_PART, setting.pens.eraserCuts) { setting.cut(true) },
        ),
    )
}

/** The eraser can be kept to highlighting or to tapes; with neither switch on it takes everything. */
@Composable
internal fun EraserKinds(setting: Setting) {
    val erases = setting.pens.more.erases
    val marking = Erasable.HIGHLIGHTER
    Choice(R.string.erases_highlighter, AnnotateTags.erases(marking.name), erases == marking) {
        setting.eraseOnly(Erasable.HIGHLIGHTER, it)
    }
    Choice(R.string.erases_tape, AnnotateTags.erases(Erasable.TAPE.name), erases == Erasable.TAPE) {
        setting.eraseOnly(Erasable.TAPE, it)
    }
}

@Composable
internal fun EraserAll(setting: Setting) {
    Deed(R.string.erase_page, AnnotateTags.ERASE_PAGE) { setting.desk.touchUps.clearLines(setting.actions.pages()) }
}

@Composable
internal fun SelectTop(setting: Setting) {
    val boxed = setting.pens.more.boxSelect
    PanelTitle(R.string.select_title, setting.onClose)
    Ways(
        listOf(
            Way(R.string.select_free, AnnotateTags.SELECT_FREE, !boxed, Glyph.SELECT) { setting.selectBoxed(false) },
            Way(R.string.select_box, AnnotateTags.SELECT_BOX, boxed, Glyph.SELECT_BOX) { setting.selectBoxed(true) },
        ),
    )
}

@Composable
internal fun SelectPartly(setting: Setting) {
    Choice(R.string.select_partly, AnnotateTags.SELECT_PARTLY, setting.pens.more.partly, setting::takePartly)
}

@Composable
internal fun SelectAll(setting: Setting) {
    Deed(R.string.select_all, AnnotateTags.SELECT_ALL, setting::selectEverything)
}

@Composable
internal fun StyleTop(setting: Setting) {
    PanelTitle(R.string.tool_style, setting.onClose)
    SizeSlider(setting.pens.more.style.size, Sliding(R.string.slider_size, AnnotateTags.SIZE), setting::styleSize)
}

@Composable
internal fun StyleColors(setting: Setting) {
    PalettePages(setting.stylePalette(), setting::styleColor)
}
