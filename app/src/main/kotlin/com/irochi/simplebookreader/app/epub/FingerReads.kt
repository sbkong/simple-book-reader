package com.irochi.simplebookreader.app.epub

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import com.irochi.simplebookreader.app.reader.HandBesideThePen
import com.irochi.simplebookreader.app.reader.Lifted
import com.irochi.simplebookreader.app.reader.PenOnPage
import com.irochi.simplebookreader.app.reader.ReaderGestureHandler
import com.irochi.simplebookreader.app.reader.Touch
import com.irochi.simplebookreader.app.reader.taken
import com.irochi.simplebookreader.domain.reading.Pinch
import com.irochi.simplebookreader.domain.reading.Side

/**
 * Around what the reader draws on: a touch the tools did not take, as a finger's is while only
 * the pen draws, reads on as it does on pages being read while the pen writes. A quick swipe or a
 * quick tap at a side turns the pages. The hand resting beside the pen turns nothing: that is a
 * finger come down while the pen was just here, or one that stays.
 */
@Composable
internal fun Modifier.fingerReads(onTurn: (Side) -> Unit): Modifier {
    val turn by rememberUpdatedState(onTurn)
    val beside = remember { HandBesideThePen() }
    return pointerInput(Unit) {
        awaitEachGesture { readOn(awaitFirstDown(requireUnconsumed = false), beside) { turn(it) } }
    }
}

/**
 * Follows one touch until every finger is up. It turns the pages only when the tools took none of
 * it: a tool may leave the touch alone as it lands and take it once it moves.
 */
private suspend fun AwaitPointerEventScope.readOn(
    down: PointerInputChange,
    beside: HandBesideThePen,
    onTurn: (Side) -> Unit,
) {
    val rests = beside.keepsOff(down.type, PenOnPage.WRITES)
    val touch = Touch(viewConfiguration.touchSlop)
    var byTools = down.isConsumed
    do {
        val event = awaitPointerEvent()
        beside.seen(event.changes.first().type)
        byTools = byTools || event.changes.any { it.isConsumed }
        val _ = touch.follow(event)
    } while (event.changes.any { it.pressed })
    val lasted = currentEvent.changes.first().uptimeMillis - down.uptimeMillis
    val taken = rests || taken(down, lasted, PenOnPage.WRITES)
    if (!byTools) touch.report(Lifted(down.position, size, swipesTurnPages = true, taken), Turns(onTurn))
}

/** Of everything a finger can ask of pages, an EPUB being drawn on answers one thing: a turn. */
private class Turns(private val onTurn: (Side) -> Unit) : ReaderGestureHandler {
    override fun transform(pinch: Pinch) = Unit

    override fun turnToward(side: Side) = onTurn(side)

    override fun pageIsWiderThanScreen() = false
}
