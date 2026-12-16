package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageBox
import com.irochi.simplebookreader.domain.annotation.boxAsDrawn
import com.irochi.simplebookreader.domain.annotation.moved
import com.irochi.simplebookreader.domain.annotation.scaled
import java.util.UUID

/**
 * What a drag has made of what is picked so far: the [lines] as they would be kept if the finger
 * lifted now, on whatever pages they have come to lie, and the [box] around them in the pixels of
 * the page [from]. Every page shows its share of it while the finger is down.
 */
internal class Reshaped(
    val from: PageOnScreen,
    val lines: List<PageAnnotation>,
    val box: Rect,
    val resizes: Boolean,
    /** The frame shown around them, as thick as they are drawn; see [Held.frame]. */
    val frame: Rect = box,
) {
    /** The frame in the pixels of [page]; null while either page is not laid out. */
    fun boxSeenFrom(page: PageOnScreen): Rect? {
        val here = page.placed
        val there = from.placed
        return if (here == null || there == null) {
            null
        } else {
            Rect(here.localPositionOf(there, frame.topLeft), here.localPositionOf(there, frame.bottomRight))
        }
    }
}

private fun aNewName(): String = UUID.randomUUID().toString()

/** The rectangle with its corners put where [place] says. */
private fun Rect.placed(place: (Offset) -> Offset): Rect = Rect(place(topLeft), place(bottomRight))

/** What is picked, as a finger on one page can take hold of it. */
internal interface Held {
    /** The box around the middles of its lines, in that page's pixels: what it is moved and resized by. */
    val box: Rect

    /**
     * The frame shown around it and taken hold of: round the lines as thick as they are drawn, so
     * that a broad tape is seen to be picked whole.
     */
    val frame: Rect

    /** Whether the box has corners to make it larger or smaller by. */
    val resizes: Boolean

    /** What it is once carried [by] so many pixels, or as far that way as it can go. */
    fun moved(by: Offset): Reshaped

    /** What it is once [factor] times as large, or as near that as it can be, the spot [anchor] staying put. */
    fun sized(factor: Float, anchor: Offset): Reshaped
}

/**
 * What is picked, on the ground: every stroke of it whole, whatever pages it lies on. Carried, it
 * goes over the edge of a page onto the page beside; resized, it grows over both. Each page then
 * keeps what has come to lie on it.
 */
internal class HeldOnGround private constructor(
    private val ground: Ground,
    private val picked: Selection,
    override val box: Rect,
    private val named: () -> String,
) : Held {
    override val resizes: Boolean get() = true

    override val frame: Rect by lazy { ground.frameAround(picked.all) ?: box }

    private val strokes by lazy { ground.strokesOf(picked.all).orEmpty() }

    override fun moved(by: Offset): Reshaped {
        val within = ground.shiftWithin(box, by)
        return made(Rect(box.topLeft, box.bottomRight), grown = 1f) { it + within }
    }

    override fun sized(factor: Float, anchor: Offset): Reshaped {
        val grown = ground.scaleWithin(box, anchor, factor)
        fun place(spot: Offset) = anchor + (spot - anchor) * grown
        return made(box, grown, ::place)
    }

    /** What is picked with every spot of it put where [place] says, and its box and frame with it. */
    private fun made(was: Rect, grown: Float, place: (Offset) -> Offset): Reshaped {
        val lines = strokes.flatMap { ground.cut(it.changed(grown, place), named) }
        val others = picked.all.filter { it !is PageAnnotation.Ink }
        return Reshaped(ground.from, lines + others, was.placed(place), resizes, frame.placed(place))
    }

    companion object {
        /** Null when the ground cannot hold all of what is picked: see [Ground.boxAround]. */
        fun of(ground: Ground, picked: Selection, named: () -> String = ::aNewName): HeldOnGround? =
            ground.boxAround(picked.all)?.let { HeldOnGround(ground, picked, it, named) }
    }
}

/**
 * What is picked, held on the page it was picked on, where the ground cannot hold all of it: a
 * stroke of it runs on over a page that is not on the screen, or over a part of its page that is
 * not shown. Every line then stays on its own page: all move as far as each can go there, and
 * nothing is resized unless all of it is on this page.
 */
internal class HeldOnPage private constructor(
    private val seat: PageOnScreen,
    private val picked: Selection,
    private val around: PageBox,
    private val picture: IntSize,
) : Held {
    private val room = Size(picture.width.toFloat(), picture.height.toFloat())

    override val box: Rect get() = seat.place.onPicture(around, room)

    override val frame: Rect
        get() = boxAsDrawn(picked.here, seat.place.aspect(picture))?.let { seat.place.onPicture(it, room) } ?: box

    override val resizes: Boolean get() = picked.resizes

    override fun moved(by: Offset): Reshaped {
        val asked = seat.place.moveOnPage(by, picture)
        val shift = picked.shiftWithin(asked.dx, asked.dy)
        val lines = picked.all.map { it.moved(shift) }
        val moved = seat.place.moveOnPicture(shift, room)
        return Reshaped(seat, lines, box.translate(moved), resizes, frame.translate(moved))
    }

    override fun sized(factor: Float, anchor: Offset): Reshaped {
        val fixed = seat.place.onPage(anchor, picture)
        val grown = around.scaleWithin(fixed, factor)
        fun place(spot: Offset) = anchor + (spot - anchor) * grown
        val lines = picked.all.map { it.scaled(grown, fixed) }
        return Reshaped(seat, lines, box.placed(::place), resizes, frame.placed(::place))
    }

    companion object {
        /** Null on any page but the one picked on, and when no line is picked there. */
        fun of(seat: PageOnScreen, picked: Selection, picture: IntSize): HeldOnPage? =
            picked.box?.takeIf { picked.page == seat.page }?.let { HeldOnPage(seat, picked, it, picture) }
    }
}
