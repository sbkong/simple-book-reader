package com.irochi.simplebookreader.app.epub

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.zIndex
import com.irochi.simplebookreader.app.common.glideTurn
import com.irochi.simplebookreader.app.common.sheet
import com.irochi.simplebookreader.domain.reading.OpenPages
import com.irochi.simplebookreader.domain.reading.PageAsk
import com.irochi.simplebookreader.domain.reading.PagesTurned
import com.irochi.simplebookreader.domain.reading.Sheet
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.TurnLook
import com.irochi.simplebookreader.domain.reading.Turning
import com.irochi.simplebookreader.domain.reading.lookOf
import com.irochi.simplebookreader.domain.reading.other
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.onEach

/**
 * What a turn of an EPUB's pages works with. The engine turns its pages at once, so the effect is
 * made here, between two pictures: one of the pages being left, taken before the engine is told
 * to [go], and one of the pages arriving, taken once they have come.
 */
internal class TurnStage(
    val effect: () -> TurnEffect,
    /** How wide the pages are on screen, in pixels. */
    val width: () -> Int,
    /** The pages as they are drawn just now; null when no picture of them can be taken. */
    val picture: () -> ImageBitmap?,
    /** Turns toward a side; false when no pages lie that way. */
    val go: (Side) -> Boolean,
    /** How the book lies open: one page or two side by side, and the side it goes on toward. */
    val open: () -> OpenPages = { OpenPages() },
    /** What is drawn over the pages just now, as a picture to lay over theirs; null when nothing is. */
    val ink: () -> InkOver? = { null },
    /** Waits until what is drawn over the pages lies where the pages, just turned, have it. */
    val settle: suspend () -> Unit = {},
) {
    /** Turns toward a side when pages lie that way; whether they do is not asked. */
    fun turnTo(side: Side) {
        if (!go(side)) return
    }

    /** Turns toward a side with no picture held, and has what is drawn over the pages follow at once. */
    suspend fun turnedTo(side: Side) {
        if (go(side)) settle()
    }
}

/** The turn of an EPUB's pages under way: the two pictures it goes between, and how far it has gone. */
@Stable
internal class EpubTurn {
    /** The pages being left; held over the pages themselves for as long as a turn lasts. */
    var leaving by mutableStateOf<ImageBitmap?>(null)
        private set

    /** The pages arriving, once they have come. Until then the picture of those being left lies still. */
    var arriving by mutableStateOf<ImageBitmap?>(null)
        private set

    /** What was drawn over the pages being left, and over those arriving: it turns with them. */
    var leavingInk by mutableStateOf<InkOver?>(null)
        private set
    var arrivingInk by mutableStateOf<InkOver?>(null)
        private set

    /** How the book lay open when the turn began. */
    var open by mutableStateOf(OpenPages())
        private set
    private var toward by mutableStateOf(Side.RIGHT)
    private var effect by mutableStateOf(TurnEffect.NONE)
    private var progress by mutableFloatStateOf(0f)

    /** Whether the finger now on the pages has been answered, with pictures or without. */
    private var answered = false

    /** How many turns the reader has asked for that have not begun: the one under way is hurried for them. */
    private var waiting = 0

    /** How both pictures look just now, page by page; null when no turn is under way. */
    fun look(): TurnLook? {
        if (leaving == null) return null
        val across = PagesTurned(open.across, open.across)
        return lookOf(Turning(effect, toward, if (arriving == null) 0f else progress, across, open.forward))
    }

    /**
     * Does what the reader's hand asks, one thing after another, for as long as it is collected.
     * Turns asked for while one is under way wait their turn, and are counted so it can hurry.
     */
    suspend fun follow(asks: Flow<PageAsk>, stage: TurnStage) = asks
        .onEach { if (it is PageAsk.Turn) waiting++ }
        .buffer(Channel.UNLIMITED)
        .collect { ask ->
            when (ask) {
                is PageAsk.Turn -> {
                    waiting--
                    turn(ask.toward, stage)
                }
                is PageAsk.Pulled -> pulled(ask.by, stage)
                is PageAsk.Released -> released(ask.by, stage)
            }
        }

    /**
     * Turns toward [side] with a picture of the pages left held over them, and waits for the
     * pages arriving to take theirs. False when no turn with pictures is under way afterwards:
     * without an effect, at the end of the book, or when no picture can be taken, the pages are
     * simply turned, if there are any to turn to.
     */
    private suspend fun raise(side: Side, stage: TurnStage): Boolean {
        val chosen = stage.effect()
        val old = stage.picture().takeIf { chosen != TurnEffect.NONE }
        if (old != null) hold(Held(old, stage.ink(), stage.open()), Turning(chosen, side, 0f, ONE_PAGE, Side.RIGHT))
        val went = stage.go(side)
        val next = old.takeIf { went }?.let { pictureOnce(stage) { now -> !now.sameAs(it) } }
        // What is drawn over the pages is put where the new pages have it before they are shown.
        if (went) stage.settle()
        if (next == null) leaving = null
        arrivingInk = stage.ink().takeIf { next != null }
        arriving = next
        return next != null
    }

    /** The pages being left as they are held over the turn: their picture, what was drawn over them, how they lay. */
    private class Held(val pages: ImageBitmap, val ink: InkOver?, val lying: OpenPages)

    private fun hold(held: Held, turn: Turning) = Snapshot.withMutableSnapshot {
        leaving = held.pages
        leavingInk = held.ink
        arriving = null
        arrivingInk = null
        toward = turn.toward
        effect = turn.effect
        open = held.lying
        progress = 0f
    }

    /**
     * The pages as they are drawn once [settled] says they have come to where they were sent, a
     * frame at a time; null when they have not after a fifth of a second.
     */
    private suspend fun pictureOnce(stage: TurnStage, settled: (ImageBitmap) -> Boolean): ImageBitmap? {
        repeat(FRAMES_TO_WAIT) {
            withFrameNanos { }
            stage.picture()?.takeIf(settled)?.let { return it }
        }
        return null
    }

    private fun drop() {
        leaving = null
        arriving = null
        leavingInk = null
        arrivingInk = null
        answered = false
    }

    private suspend fun turn(side: Side, stage: TurnStage) {
        if (raise(side, stage)) glideTo(1f)
        drop()
    }

    /** The pages follow the finger; they are turned under their picture as soon as the finger has chosen a way. */
    private suspend fun pulled(by: Float, stage: TurnStage) {
        if (stage.effect() == TurnEffect.NONE || by == 0f) return
        val side = if (by < 0f) Side.RIGHT else Side.LEFT
        if (!answered) {
            answered = true
            raise(side, stage)
        }
        if (leaving != null) progress = if (side == toward) abs(by) / stage.width().coerceAtLeast(1) else 0f
    }

    /** The finger lifted: far enough the turn is finished; otherwise the pages go back to where they were. */
    private suspend fun released(by: Float, stage: TurnStage) {
        val side = PageAsk.sidePulled(by)
        val old = leaving
        when {
            old == null -> if (!answered && side != null) stage.turnedTo(side)
            side == toward -> glideTo(1f)
            else -> {
                glideTo(0f)
                stage.turnTo(toward.other)
                pictureOnce(stage) { now -> now.sameAs(old) }
                stage.settle()
            }
        }
        drop()
    }

    private suspend fun glideTo(end: Float) = glideTurn(progress, end, waiting = { waiting }) { progress = it }

    private companion object {
        /** About a fifth of a second: longer than pages take to turn, shorter than a reader waits gladly. */
        const val FRAMES_TO_WAIT = 12
        val ONE_PAGE = PagesTurned(leaving = 1, arriving = 1)
    }
}

private fun ImageBitmap.sameAs(other: ImageBitmap): Boolean = asAndroidBitmap().sameAs(other.asAndroidBitmap())

/**
 * The two pictures a turn goes between, over the pages themselves for as long as it lasts, each
 * page of them looking as the turn has it at that moment. Where the book lies open at two pages,
 * each half of a picture is a page.
 */
@Composable
internal fun BoxScope.TurnCurtain(turn: EpubTurn, width: Int) {
    val leaving = turn.leaving ?: return
    val arrivingOnTop by remember(turn) { derivedStateOf { turn.look()?.arrivingOnTop == true } }
    Box(Modifier.matchParentSize().testTag(EpubTags.TURNING)) {
        Arriving(turn, width, arrivingOnTop)
        val pictured = Pictured(leaving, turn.leavingInk, turn.open.across)
        PagesOf(pictured, Modifier.zIndex(if (arrivingOnTop) BELOW else ABOVE)) { index ->
            Modifier.sheet(width) { turn.look()?.leaving?.getOrNull(index) ?: Sheet() }
        }
    }
}

/** The picture of the pages arriving, once there is one. */
@Composable
private fun Arriving(turn: EpubTurn, width: Int, onTop: Boolean) {
    val arriving = turn.arriving ?: return
    val pictured = Pictured(arriving, turn.arrivingInk, turn.open.across)
    PagesOf(pictured, Modifier.zIndex(if (onTop) ABOVE else BELOW)) { index ->
        Modifier.sheet(width) { turn.look()?.arriving?.getOrNull(index) ?: Sheet() }
    }
}

/** A picture of the pages, what was drawn over them when it was taken, and how many pages lie [across] it. */
private class Pictured(val pages: ImageBitmap, val ink: InkOver?, val across: Int)

/** A picture cut into as many pages as lie across it, side by side, each shown as [sheet] has it. */
@Composable
private fun PagesOf(pictured: Pictured, modifier: Modifier, sheet: (Int) -> Modifier) {
    val picture = pictured.pages
    Row(modifier.fillMaxSize()) {
        repeat(pictured.across) { index ->
            val part = IntSize(picture.width / pictured.across, picture.height)
            val from = IntOffset(index * part.width, 0)
            Box(
                Modifier.weight(1f).fillMaxHeight().then(sheet(index)).drawBehind {
                    val whole = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    drawImage(picture, from, part, dstSize = whole)
                    // What was drawn over the pages lies on their picture as it lay on them, and turns with it.
                    pictured.ink?.let { drawInk(it, Cut(from, part, whole)) }
                },
            )
        }
    }
}

/** The part of a picture one page is cut from, and how large it is shown. */
private class Cut(val from: IntOffset, val part: IntSize, val shown: IntSize)

private fun DrawScope.drawInk(ink: InkOver, cut: Cut) {
    ink.picture.marking?.let { drawImage(it, cut.from, cut.part, dstSize = cut.shown, blendMode = ink.marks) }
    ink.picture.solid?.let { drawImage(it, cut.from, cut.part, dstSize = cut.shown) }
}

/**
 * What [view] shows just now, drawn into a picture; null when it has no size, or when it could
 * not be drawn this way and left every spot of the picture the same.
 */
internal fun pictureOf(view: View): ImageBitmap? {
    if (view.width == 0 || view.height == 0) return null
    val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(picture))
    return picture.asImageBitmap().takeUnless { blank(picture) }
}

/** Whether a picture is one colour all over, going by a spot every few pixels along its diagonals. */
private fun blank(picture: Bitmap): Boolean {
    val first = picture.getPixel(0, 0)
    return (0 until SPOTS_LOOKED_AT).all { step ->
        val x = step * (picture.width - 1) / (SPOTS_LOOKED_AT - 1)
        val y = step * (picture.height - 1) / (SPOTS_LOOKED_AT - 1)
        picture.getPixel(x, y) == first && picture.getPixel(picture.width - 1 - x, y) == first
    }
}

private const val ABOVE = 1f
private const val BELOW = 0f
private const val SPOTS_LOOKED_AT = 400
