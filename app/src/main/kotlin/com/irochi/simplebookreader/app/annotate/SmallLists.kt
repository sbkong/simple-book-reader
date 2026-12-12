package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.PenKind

/** The pens to choose from, each lying on its side with its tip to the right; the one in use lies further out. */
@Composable
internal fun SmallPens(family: LineFamily, setting: Setting) {
    PenKind.of(family).forEach { kind ->
        val shown = PenShown(kind, Color(setting.pens.nibOf(kind).color.argb), kind == setting.kindOf(family))
        LyingPen(shown, AnnotateTags.kind(kind)) { setting.use(kind) }
    }
    Fold(setting)
}

/** A pen on its side, coming in from the left edge of the bar. */
@Composable
internal fun LyingPen(pen: PenShown, tag: String, onTouch: () -> Unit) {
    val name = stringResource(KIND_NAMES.getValue(pen.kind))
    Canvas(
        Modifier
            .size(BAR.dp, LYING.dp)
            .clipToBounds()
            .clickable(role = Role.Button, onClick = onTouch)
            .testTag(tag)
            .semantics {
                contentDescription = name
                selected = pen.inUse
            },
    ) {
        val tip = size.width * if (pen.inUse) FAR_OUT else OUT
        // The pen is drawn as wide as the bar's row is tall, so lying down it fills the row.
        val across = size.height
        withTransform({
            translate(tip, across / 2)
            rotate(QUARTER_TURN, Offset.Zero)
            translate(-across / 2, 0f)
            scale(across / size.width, across / size.width, Offset.Zero)
        }) { drawPen(pen.kind.art, pen.color, if (pen.inUse) 1f else 0f) }
    }
}

/** The colours to choose from, one under another, a page at a time. */
@Composable
internal fun SmallColors(kind: PenKind, setting: Setting) {
    val palette = setting.paletteOf(kind)
    var page by remember { mutableIntStateOf(1) }
    PaletteDots(palette, page) { setting.recolor(kind, it) }
    PageDots(dotsAround(page, palette.pages.size + 1), page) { page = it }
    Fold(setting)
}

/** The size on a slider standing on end; for a pen that can mark faintly, how strongly it marks can be set instead. */
@Composable
internal fun SmallSize(kind: PenKind, setting: Setting) {
    var strength by remember { mutableStateOf(false) }
    val nib = setting.pens.nibOf(kind)
    if (strength && kind.fades) {
        StrengthSlider(kind, setting, upright = true)
    } else {
        SizeSlider(nib.size, Sliding(R.string.slider_size, AnnotateTags.SIZE, upright = true)) {
            setting.resize(kind, it)
        }
    }
    Which(R.string.slider_size, nib.size.toString(), AnnotateTags.SMALL_OF_SIZE, !strength) { strength = false }
    if (kind.fades) {
        val percent = "${nib.strength}%"
        Which(R.string.slider_strength, percent, AnnotateTags.SMALL_OF_STRENGTH, strength) { strength = true }
    }
    Fold(setting)
}

/** One of the two things the slider can be setting, with its number now. */
@Composable
private fun Which(name: Int, number: String, tag: String, chosen: Boolean, onChoose: () -> Unit) {
    val look = panelLook()
    val says = stringResource(name)
    Box(
        Modifier
            .size(SMALL_SPOT.dp, WHICH.dp)
            .clip(CircleShape)
            .background(if (chosen) look.chosen else Color.Transparent)
            .clickable(role = Role.Button, onClick = onChoose)
            .testTag(tag)
            .semantics {
                contentDescription = says
                selected = chosen
            },
        contentAlignment = Alignment.Center,
    ) { Text(number, color = look.ink, fontSize = 12.sp) }
}

/** Folds a list back into the bar. */
@Composable
private fun Fold(setting: Setting) {
    Box(Modifier.height(2.dp))
    RoundButton(Glyph.FOLD, R.string.small_fold, AnnotateTags.SMALL_FOLD) { setting.small.value = Small.BAR }
}

private const val LYING = 22
private const val WHICH = 26
private const val OUT = 0.62f
private const val FAR_OUT = 0.92f
private const val QUARTER_TURN = 90f
