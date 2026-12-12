package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.PenKind

/** What the panel of the pens shows once it has been made small: its bar, or one of the three lists the bar opens. */
internal enum class Small { BAR, PENS, COLORS, SIZE }

/**
 * The panel of the pens or of the highlighters, made small: a narrow bar standing on end with the
 * favourite pens, the pen in use, its colour and its size, and the button that closes it.
 * Touching the pen, the colour or the size turns the bar into a list of those, which folds back.
 */
@Composable
internal fun SmallPanel(family: LineFamily, setting: Setting) {
    val kind = setting.kindOf(family)
    Column(
        Modifier.width(BAR.dp).padding(vertical = 10.dp).testTag(AnnotateTags.SETTINGS_BAR),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when (setting.small.value) {
            Small.PENS -> SmallPens(family, setting)
            Small.COLORS -> SmallColors(kind, setting)
            Small.SIZE -> SmallSize(kind, setting)
            else -> SmallBar(kind, setting)
        }
    }
}

@Composable
private fun SmallBar(kind: PenKind, setting: Setting) {
    val nib = setting.pens.nibOf(kind)
    RoundButton(Glyph.KEPT_PENS, R.string.pen_favorites, AnnotateTags.FAVORITES) {
        setting.favorites.value = true
        setting.small.value = null
    }
    LyingPen(PenShown(kind, Color(nib.color.argb), inUse = true), AnnotateTags.SMALL_PEN) {
        setting.small.value = Small.PENS
    }
    NibSpots(nib, setting)
    Box(Modifier.size(LINE.dp, 1.dp).background(panelLook().faint))
    RoundButton(Glyph.CLOSE, R.string.settings_close, AnnotateTags.SETTINGS_CLOSE, onClick = setting.onClose)
}

/** The colour and the size of the pen in use, each to touch: a spot of the colour, and a dot as big as the size. */
@Composable
private fun NibSpots(nib: Nib, setting: Setting) {
    val color = Color(nib.color.argb).copy(alpha = 1f)
    val look = panelLook()
    SmallSpot(R.string.small_color, AnnotateTags.SMALL_COLOR, { setting.small.value = Small.COLORS }) {
        Canvas(Modifier.size(COLOR_DOT.dp)) { drawCircle(color) }
    }
    SmallSpot(R.string.quick_size, AnnotateTags.SMALL_SIZE, { setting.small.value = Small.SIZE }) {
        Canvas(Modifier.size(SIZE_RING.dp)) {
            drawCircle(look.faint, style = Stroke(1.dp.toPx()))
            drawCircle(color, sizeSpot(nib.size, size.minDimension))
        }
    }
}

/**
 * How big the spot that stands for a pen's size is, in a ring [across] wide: a small dot for 1,
 * most of the ring for 100.
 */
internal fun sizeSpot(size: Int, across: Float): Float = across * (SMALLEST + (LARGEST - SMALLEST) * size / FULL)

/** Something on the bar to touch, with a picture of what it is now. */
@Composable
private fun SmallSpot(name: Int, tag: String, onTouch: () -> Unit, picture: @Composable () -> Unit) {
    val says = stringResource(name)
    Box(
        Modifier
            .size(SMALL_SPOT.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onTouch)
            .testTag(tag)
            .semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { picture() }
}

internal const val BAR = 52
internal const val SMALL_SPOT = 40
private const val LINE = 20
private const val SIZE_RING = 30
private const val SMALLEST = 0.06f
private const val LARGEST = 0.42f
private const val FULL = 100f
