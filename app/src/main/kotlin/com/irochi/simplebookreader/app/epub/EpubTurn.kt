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
    /** The pages as pictures are taken of them. */
    val picture: PagesPictured,
    /** Turns toward a side; false when no pages lie that way. */
    val go: (Side) -> Boolean,
    /** How the book lies open: one page or two side by side, and the side it goes on toward. */
    val open: () -> OpenPages = { OpenPages() },
    /** What is drawn over the pages, which turns with them. */
    val ink: InkTurned = InkTurned(),
) {
    /** Turns toward a side when pages lie that way; whether they do is not asked. */
    fun turnTo(side: Side) {
        if (!go(side)) return
    }

    /** Turns toward a side with no picture held, and has what is drawn over the pages follow at once. */
    suspend fun turnedTo(side: Side) {
        if (go(side)) ink.settle()
    }
}

/** The pages as pictures are taken of them for a turn. */
internal class PagesPictured(
    /** The pages as they are drawn just now; null when no picture of them can be taken. */
    val now: () -> ImageBitmap?,
    /**
     * Has the screen show the pages as they are. Pages that are drawn into a picture just after
     * they have turned may leave the screen showing them as they were before.
     */
    val shownAnew: () -> Unit = {},
)

/** What is drawn over the pages, as a turn of them needs it. */
internal class InkTurned(
    /** It just now, as a picture to lay over a picture of the pages; null when nothing is drawn. */
    val over: () -> InkOver? = { null },
    /** Waits until it lies where the pages, just turned, have it. */
    val settle: suspend () -> Unit = {},
)

/** How the pages are laid out for a turn: the effect chosen, and how wide they are on screen. */
internal class PagesLaid(val effect: () -> TurnEffect, val width: () -> Int)

/**
 * The stage for turning [session]'s pages as [view] shows them. Once they have turned, what was
 * drawn over the ones left is no longer where it belongs: it goes, and is put in place anew.
 */
internal fun stageOf(session: EpubSession, view: View, inked: StrokesOnScreen, laid: PagesLaid) = TurnStage(
    effect = laid.effect,
    width = laid.width,
    picture = PagesPictured({ pictureOf(view) }, session.shownAnew),
    go = { side -> session.turn(side).also { went -> if (went) inked.unsettle() } },
    open = { session.openPages },
    ink = InkTurned(inked::inkOver) { inked.settle(sure = true) },
)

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
        val old = held(side, stage)
        val went = stage.go(side)
        val next = old.takeIf { went }?.let { pictureOnce(stage) { now -> !now.sameAs(it) } }
        // What is drawn over the pages is put where the new pages have it before they are shown.
        if (went) stage.ink.settle()
        // Every picture of this turn is taken: now the screen can be given the pages as they are.
        if (old != null) stage.picture.shownAnew()
        return arrived(next, stage)
    }

    /** Holds a picture of the pages being left over them, with what is drawn over them; null when none is to be. */
    private fun held(side: Side, stage: TurnStage): ImageBitmap? {
        val chosen = stage.effect()
        // Without an effect no picture is taken at all: none is needed, and taking one is not without cost.
        val old = stage.picture.takeIf { chosen != TurnEffect.NONE }?.now() ?: return null
        val ink = stage.ink.over()
        val lying = stage.open()
        Snapshot.withMutableSnapshot {
            leaving = old
            leavingInk = ink
            arriving = null
            arrivingInk = null
            toward = side
            effect = chosen
            open = lying
            progress = 0f
        }
        return old
    }

    /** Takes the picture of the pages arriving, with what is drawn over them now; without one the turn is over. */
    private fun arrived(next: ImageBitmap?, stage: TurnStage): Boolean {
        if (next == null) leaving = null
        arrivingInk = stage.ink.over().takeIf { next != null }
        arriving = next
        return next != null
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
                stage.picture.shownAnew()
                stage.ink.settle()
            }
        }
        drop()
    }

    private suspend fun glideTo(end: Float) = glideTurn(progress, end, waiting = { waiting }) { progress = it }
}

/**
 * The pages as they are drawn once [settled] says they have come to where they were sent, a
 * frame at a time; null when they have not after a fifth of a second.
 */
private suspend fun pictureOnce(stage: TurnStage, settled: (ImageBitmap) -> Boolean): ImageBitmap? {
    repeat(FRAMES_TO_WAIT) {
        withFrameNanos { }
        stage.picture.now()?.takeIf(settled)?.let { return it }
    }
    return null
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

/** About a fifth of a second: longer than pages take to turn, shorter than a reader waits gladly. */
private const val FRAMES_TO_WAIT = 12
private const val ABOVE = 1f
private const val BELOW = 0f
private const val SPOTS_LOOKED_AT = 400
