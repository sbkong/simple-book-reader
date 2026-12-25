package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How far down from the top of a book's screen its floating buttons begin: nothing, unless
 * something else floats there first, as the row of open books does when the app has the whole
 * screen.
 */
val LocalFloatTop = compositionLocalOf { 0.dp }

/**
 * How far down from the top of a book's screen the page is clear of everything that floats at
 * the top: below the book's own buttons while those are out. What else floats there, such as the
 * bar that steps through what a search found, begins here.
 */
val LocalClearTop = compositionLocalOf { 0.dp }

/**
 * The room in the row of floating buttons at the top of a book between the plate with the way
 * back and the plate of buttons, where something else may float beside them. The row tells where
 * its plates end while it is out; [room] is that stretch in the screen's pixels, and nothing
 * while the row is away or not yet laid out.
 */
class TopGap {
    private var row by mutableStateOf<Rect?>(null)
    private var backEnds by mutableStateOf<Float?>(null)
    private var buttonsBegin by mutableStateOf<Float?>(null)

    val room: Rect?
        get() {
            val row = row
            val from = backEnds
            val to = buttonsBegin
            return if (row == null || from == null || to == null) null else Rect(from, row.top, to, row.bottom)
        }

    /** The modifier for the row itself. */
    fun ofRow(): Modifier = Modifier.onGloballyPositioned { row = it.boundsInRoot() }

    /** The modifier for the plate with the way back, at the row's beginning. */
    fun ofBack(): Modifier = Modifier.onGloballyPositioned { backEnds = it.boundsInRoot().right }

    /** The modifier for the plate of buttons, at the row's end. */
    fun ofButtons(): Modifier = Modifier.onGloballyPositioned { buttonsBegin = it.boundsInRoot().left }

    /** The row has gone. */
    fun away() {
        row = null
    }
}

/** Null where no row of floating buttons has a gap to tell of, as on a screen shown on its own in a test. */
val LocalTopGap = compositionLocalOf<TopGap?> { null }

/** How tall the row of floating buttons at the top of a book is, with the room around it. */
const val FLOATING_ROW = 52

/**
 * A few buttons floating over the page on a round-ended plate of their own. Nothing lies behind
 * or between such plates, so the page shows around them and keeps its place and size whether
 * they are there or not.
 */
@Composable
fun FloatingButtons(modifier: Modifier = Modifier, buttons: @Composable RowScope.() -> Unit) {
    val strength = barStrength()
    Surface(
        modifier = modifier.floatShadow(CircleShape, strength = strength).alpha(strength),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) { Row(Modifier.height(PLATE.dp), verticalAlignment = Alignment.CenterVertically, content = buttons) }
}

/**
 * What floats along the bottom of an open book: the label that says where the reader is, and
 * under it the bar for moving through the book.
 */
@Composable
fun BoxScope.BottomFloat(label: String, tag: String, seen: Float = 1f, bar: @Composable () -> Unit) {
    val place = Modifier.align(Alignment.BottomCenter).fillMaxWidth().alpha(barStrength(below = true) * seen)
    Column(place, horizontalAlignment = Alignment.CenterHorizontally) {
        val round = MaterialTheme.shapes.small
        Surface(Modifier.floatShadow(round), round, tonalElevation = 4.dp) {
            Text(
                text = label,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).testTag(tag),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        bar()
    }
}

/**
 * How strongly what floats over a book shows, as the reader chose: what floats along the top, or
 * with [below] along the bottom. In full where no choice is offered.
 */
@Composable
fun barStrength(below: Boolean = false): Float {
    val strengths = LocalBarsChoice.current?.strengths ?: return 1f
    return if (below) strengths.below.share else strengths.above.share
}

/** The handle of a bar that floats over the page: a round-ended plate with two short strokes to hold it by. */
@Composable
fun FloatingHandle() {
    val ink = MaterialTheme.colorScheme.outline
    Box(
        Modifier
            .size(HANDLE_WIDE.dp, HANDLE_TALL.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .border(1.dp, ink, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(GRIP_WIDE.dp, GRIP_TALL.dp)) {
            listOf(0f, size.width).forEach { across ->
                drawLine(ink, Offset(across, 0f), Offset(across, size.height), GRIP_LINE.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

/** The line a floating bar's handle runs along: thin, so that the page shows above and below it. */
@Composable
fun FloatingLine() {
    Box(Modifier.fillMaxWidth().height(LINE.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
}

/** The room a floating bar takes: its handle, and a little to touch it by. */
val FLOATING_BAR: Dp = 36.dp
private const val PLATE = 40
private const val HANDLE_WIDE = 44
private const val HANDLE_TALL = 20
private const val GRIP_WIDE = 4
private const val GRIP_TALL = 7
private const val GRIP_LINE = 1.2f
private const val LINE = 1.5f
