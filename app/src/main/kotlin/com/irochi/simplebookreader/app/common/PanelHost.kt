package com.irochi.simplebookreader.app.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.reading.PanelPlaces
import kotlin.math.roundToInt

/** The panel of an open book as it is asked for just now: pinned or not, and lying over the book or not. */
internal class PanelAsked(val side: SidePanel, val over: Boolean, val onAway: () -> Unit)

/**
 * An open book with its panel, which stands at the side of the screen the reader chose for it and
 * is as large as they chose. Pinned, it stands beside the book, which has the rest of the room.
 * Brought out unpinned, it lies over the book at that side, and a touch on what is left of the
 * book puts it away. The book is always the same piece of screen, so pinning never opens it anew.
 */
@Composable
internal fun BookWithPanel(
    asked: PanelAsked,
    panel: @Composable (close: () -> Unit) -> Unit,
    book: @Composable BoxScope.() -> Unit,
) {
    val place = LocalPlacesChoice.current?.places?.list ?: PanelPlaces.LIST
    val side = asked.side
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val room = if (place.side.upright) maxWidth else maxHeight
        val standing = Standing(place.side, minOf(place.size.dp, room))
        // Beside the book the panel leaves the book some of the room, however large it was made.
        val beside = Standing(place.side, minOf(standing.across, room * MOST))
        Box(Modifier.fillMaxSize().padding(beside.roomTaken(side.beside)), content = book)
        if (side.beside) {
            PanelAt(beside, BookTags.PANEL_PINNED) {
                PanelWithPin(Pinning(true, onPin = side::unpin, onClose = side::shut)) { panel {} }
            }
        }
        PanelOver(standing, shown = asked.over && !side.pinned, asked.onAway) {
            val pinning = Pinning(false, onPin = { side.pin(asked.onAway) }, onClose = asked.onAway)
            // While the panel is pinned beside the book, this one, out of sight, holds nothing.
            if (!side.pinned) PanelWithPin(pinning) { panel(asked.onAway) }
        }
    }
}

/** A panel's side of the screen, and how far it reaches in from it. */
internal class Standing(val side: BoxSide, val across: Dp) {
    val alignment: Alignment
        get() = when (side) {
            BoxSide.LEFT -> AbsoluteAlignment.CenterLeft
            BoxSide.RIGHT -> AbsoluteAlignment.CenterRight
            BoxSide.TOP -> Alignment.TopCenter
            BoxSide.BOTTOM -> Alignment.BottomCenter
        }

    /** The room the panel takes from the book while it stands [beside] it; none while it does not. */
    fun roomTaken(beside: Boolean): PaddingValues {
        val taken = if (beside) across else 0.dp
        return when (side) {
            BoxSide.LEFT -> PaddingValues.Absolute(left = taken)
            BoxSide.RIGHT -> PaddingValues.Absolute(right = taken)
            BoxSide.TOP -> PaddingValues.Absolute(top = taken)
            BoxSide.BOTTOM -> PaddingValues.Absolute(bottom = taken)
        }
    }

    /** How far a panel [size] pixels across is moved off its side when so great a [share] of it is out of sight. */
    fun awayBy(size: Int, share: Float): IntOffset {
        val by = (size * share).roundToInt()
        return when (side) {
            BoxSide.LEFT -> IntOffset(-by, 0)
            BoxSide.RIGHT -> IntOffset(by, 0)
            BoxSide.TOP -> IntOffset(0, -by)
            BoxSide.BOTTOM -> IntOffset(0, by)
        }
    }
}

/** A panel at its side of the room, as large as it stands. */
@Composable
private fun BoxScope.PanelAt(
    standing: Standing,
    tag: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val across = standing.across
    val upright = standing.side.upright
    val shape = if (upright) Modifier.width(across).fillMaxHeight() else Modifier.height(across).fillMaxWidth()
    // A panel that reaches the top begins under whatever floats along it, the row of open books for one.
    val under = if (standing.side == BoxSide.BOTTOM) 0.dp else LocalFloatTop.current
    val room = Modifier.align(standing.alignment).then(shape).then(modifier).padding(top = under).testTag(tag)
    Surface(room, color = MaterialTheme.colorScheme.surfaceContainerLow) { Column { content() } }
}

/**
 * The panel lying over the book: it slides in from its side, the book behind it dims, and a touch
 * there puts the panel away. Out of sight it stays as it was left, the tab chosen and what was
 * looked for, to come back the same.
 */
@Composable
private fun BoxScope.PanelOver(
    standing: Standing,
    shown: Boolean,
    onAway: () -> Unit,
    content: @Composable () -> Unit,
) {
    val out by animateFloatAsState(if (shown) 1f else 0f, label = "panel")
    if (out > 0f) {
        val dim = Modifier.matchParentSize().background(Color.Black.copy(alpha = DIM * out))
        Box(dim.pointerInput(onAway) { detectTapGestures { onAway() } }.testTag(BookTags.PANEL_SCRIM))
    }
    val moved = Modifier.offset { standing.awayBy(standing.across.roundToPx(), 1f - out) }
    PanelAt(standing, BookTags.PANEL_OVER, moved, content)
}

/** A panel standing beside the book never takes more than this share of the room. */
private const val MOST = 0.7f
private const val DIM = 0.32f
