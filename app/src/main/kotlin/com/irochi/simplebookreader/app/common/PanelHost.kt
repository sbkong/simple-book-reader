package com.irochi.simplebookreader.app.common

import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.runtime.staticCompositionLocalOf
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

/**
 * Which of what stands around a book is brought out for the settings to show: where the reader
 * chooses the place of the list or of the tool box, they see the thing they are placing.
 */
class OnShow(val list: Boolean = false, val toolBox: Boolean = false)

/** Nothing is on show anywhere but on the book the settings show, and there only while places are chosen. */
val LocalOnShow = staticCompositionLocalOf { OnShow() }

/**
 * An open book with its panel, which stands at the side of the screen the reader chose for it and
 * is as large as they chose. Brought out, it lies over the book at that side, the book dimmed
 * behind it, and a touch there puts it away. Pinned, it stands where it lay and the book moves
 * aside to the rest of the room; unpinned, the book takes the room back under it. Only the book
 * moves then: the panel is one panel throughout, the tab chosen in it and what was looked for
 * as they were, out of sight too.
 */
@Composable
internal fun BookWithPanel(
    side: SidePanel,
    panel: @Composable (close: () -> Unit) -> Unit,
    book: @Composable BoxScope.() -> Unit,
) {
    val place = LocalPlacesChoice.current?.places?.list ?: PanelPlaces.LIST
    val now = side.now(LocalOnShow.current.list)
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val room = if (place.side.upright) maxWidth else maxHeight
        // Beside the book the panel leaves the book some of the room, however large it was made.
        val wide = minOf(place.size.dp, if (now.pinned) room * MOST else room)
        val across by animateDpAsState(wide, Motion.move(), label = "across")
        val taken by animateDpAsState(if (now.beside) across else 0.dp, Motion.move(), label = "taken")
        val standing = Standing(place.side, across)
        Box(Modifier.fillMaxSize().padding(standing.roomTaken(taken)), content = book)
        Dimmed(now.over, side::shut)
        val out by animateFloatAsState(if (now.out) 1f else 0f, Motion.move(), label = "out")
        val moved = Modifier.offset { standing.awayBy(across.roundToPx(), 1f - out) }
        PanelAt(standing, if (now.beside) BookTags.PANEL_PINNED else BookTags.PANEL_OVER, moved) {
            PanelWithPin(Pinning(now.pinned, onPin = side::togglePin, onClose = side::shut)) { panel(side::passed) }
        }
    }
}

/** The book dims behind a panel lying [over] it, and a touch on it there puts the panel away. */
@Composable
private fun BoxScope.Dimmed(over: Boolean, onAway: () -> Unit) {
    val dim by animateFloatAsState(if (over) 1f else 0f, if (over) Motion.appear else Motion.vanish, label = "dim")
    if (dim > 0f) {
        val dark = Modifier.matchParentSize().background(Color.Black.copy(alpha = DIM * dim))
        Box(dark.pointerInput(onAway) { detectTapGestures { onAway() } }.testTag(BookTags.PANEL_SCRIM))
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

    /** The room at the panel's side that the book leaves it: so much is [taken] from the book there. */
    fun roomTaken(taken: Dp): PaddingValues {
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

/** A panel standing beside the book never takes more than this share of the room. */
private const val MOST = 0.7f
private const val DIM = 0.32f
