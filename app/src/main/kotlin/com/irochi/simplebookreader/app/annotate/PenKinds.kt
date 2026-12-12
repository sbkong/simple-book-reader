package com.irochi.simplebookreader.app.annotate

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.FavoritePen
import com.irochi.simplebookreader.domain.annotation.PenKind

/** The kinds to choose among, the one in use, and the setting, which says how each is coloured. */
internal class Kinds(val all: List<PenKind>, val inUse: PenKind, val setting: Setting)

/**
 * A row of pens standing side by side, cut off at a line under them. A pen at rest stands low,
 * with its colour only in a band; the one in use stands up in its colour, and at its tip is a
 * short line as it would draw one. Choosing a pen lets the old one sink and the new one rise.
 */
@Composable
internal fun KindRow(kinds: Kinds, onChoose: (PenKind) -> Unit) {
    val few = kinds.all.size <= 2
    Row(
        Modifier.fillMaxWidth().height((HEAD + PEN_HEIGHT).dp).clipToBounds().padding(horizontal = PEN_EDGE.dp),
        horizontalArrangement = if (few) Arrangement.SpaceEvenly else Arrangement.SpaceBetween,
    ) {
        kinds.all.forEach { kind ->
            val color = Color(kinds.setting.pens.nibOf(kind).color.argb)
            PenPicture(PenShown(kind, color, kind == kinds.inUse)) { onChoose(kind) }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(panelLook().faint))
}

/** A pen to show: its kind, its colour, and whether it is the one in use. */
internal class PenShown(val kind: PenKind, val color: Color, val inUse: Boolean)

@Composable
internal fun PenPicture(pen: PenShown, onChoose: () -> Unit) {
    val name = stringResource(KIND_NAMES.getValue(pen.kind))
    val risen by animateFloatAsState(if (pen.inUse) 1f else 0f, tween(RISE), label = "pen")
    val drawn = sampleDrawn(pen.inUse)
    Canvas(
        Modifier
            .size(PEN_WIDTH.dp, (HEAD + PEN_HEIGHT).dp)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onChoose)
            .testTag(AnnotateTags.kind(pen.kind))
            .semantics {
                contentDescription = name
                selected = pen.inUse
            },
    ) {
        translate(top = (HEAD + SUNK * (1f - risen)).dp.toPx()) {
            drawPen(pen.kind.art, pen.color, risen)
            drawSample(pen.kind.sample, pen.color, drawn)
        }
    }
}

/**
 * How much of the sample line at a pen's tip is drawn, from 0 to 1. A pen found in use has all of
 * it; one just chosen draws it once it has risen; one put down has none.
 */
@Composable
private fun sampleDrawn(inUse: Boolean): Float {
    val drawn = remember { Animatable(if (inUse) 1f else 0f) }
    LaunchedEffect(inUse) {
        if (inUse) drawn.animateTo(1f, tween(DRAW, delayMillis = RISE)) else drawn.snapTo(0f)
    }
    return drawn.value
}

/** The pens the reader kept. Touching one takes it up; the small cross under it lets it go. */
@Composable
internal fun FavoritePens(setting: Setting) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = PANEL_EDGE.dp)) {
        if (setting.pens.more.favorites.isEmpty()) {
            Text(stringResource(R.string.pen_no_favorites), Modifier.padding(vertical = 24.dp), panelLook().ink)
        }
        setting.pens.more.favorites.forEach { pen -> FavoritePenItem(pen, setting) }
    }
}

@Composable
private fun FavoritePenItem(pen: FavoritePen, setting: Setting) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PenPicture(PenShown(pen.kind, Color(pen.nib.color.argb), inUse = true)) { setting.takeUp(pen) }
        RoundButton(Glyph.CLOSE, R.string.pen_favorite_drop, AnnotateTags.favoriteDrop(pen), panelLook().track) {
            setting.set(setting.pens.more.dropping(pen))
        }
    }
}

internal val KIND_NAMES = mapOf(
    PenKind.PEN to R.string.kind_fountain,
    PenKind.CALLIGRAPHY to R.string.kind_calligraphy,
    PenKind.BALLPOINT to R.string.kind_ballpoint,
    PenKind.PENCIL to R.string.kind_pencil,
    PenKind.BRUSH to R.string.kind_brush,
    PenKind.HIGHLIGHTER to R.string.kind_highlighter,
    PenKind.MARKER to R.string.kind_marker,
    PenKind.TAPE to R.string.tool_tape,
)

/** A pen's picture is as wide and as tall as this, with room over it for the line at its tip. */
internal const val PEN_WIDTH = 36
internal const val PEN_HEIGHT = 79
private const val HEAD = 26

/** How far a pen at rest stands below the one in use. */
private const val SUNK = 12
private const val PEN_EDGE = 33

/** How long a pen takes to rise or sink, and then to draw the line at its tip, in milliseconds. */
internal const val RISE = 250
internal const val DRAW = 300
