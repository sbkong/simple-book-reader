package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageBox
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.boxAround
import com.irochi.simplebookreader.domain.annotation.boxAsDrawn

/**
 * One page as it lies on the ground: the pixels of one page on the screen carried on past its
 * edges, in which every page on the screen has its place. [corner] is where the page's picture
 * begins there, and [scale] how many of the ground's pixels one of the picture's own is, across
 * and down.
 */
internal class Lot(val seat: PageOnScreen, val size: IntSize, private val corner: Offset, private val scale: Offset) {
    val page: PageIndex get() = seat.page

    /** The page's picture on the ground. */
    val picture: Rect get() = Rect(corner, Size(size.width * scale.x, size.height * scale.y))

    /** How wide the whole page is on the ground. */
    val pageWidth: Float get() = seat.place.pageWidth(size) * scale.x

    /** Where a point of the page lies on the ground. */
    fun onGround(point: PagePoint): Offset {
        val own = seat.place.onPicture(point, Size(size.width.toFloat(), size.height.toFloat()))
        return Offset(corner.x + own.x * scale.x, corner.y + own.y * scale.y)
    }

    /** A spot of the ground in the picture's own pixels. */
    fun inPicture(spot: Offset): Offset = Offset((spot.x - corner.x) / scale.x, (spot.y - corner.y) / scale.y)

    /** The point of the page under a spot of its picture. */
    fun onPage(own: Offset): PagePoint = seat.place.onPage(own, size)

    /**
     * The box around the lines among [lines], which are this page's, on the ground; null when
     * there is no line among them, or one of them runs over a part of the page the picture does
     * not show. It goes round the middles of the lines: what they are moved and resized by.
     */
    fun boxOf(lines: List<PageAnnotation>): Rect? {
        val box = boxAround(lines)?.let(::onGround) ?: return null
        return box.takeIf { picture.inflate(NEAR).let { shown -> shown.around(box) == shown } }
    }

    /**
     * The frame shown around the lines among [lines]: round them as thick as they are drawn, so a
     * broad tape lies inside it whole, and no further than the picture goes. Null when there is
     * no line among them.
     */
    fun frameOf(lines: List<PageAnnotation>): Rect? =
        boxAsDrawn(lines, seat.place.aspect(size))?.let(::onGround)?.intersect(picture)

    private fun onGround(box: PageBox): Rect =
        Rect(onGround(PagePoint(box.left, box.top)), onGround(PagePoint(box.right, box.bottom)))

    private companion object {
        /** A line that ends on the picture's very edge may be found a hair outside it. */
        const val NEAR = 0.5f
    }
}

/**
 * The pages on the screen as they lie together, measured in the pixels of the page [from]: what
 * is picked on several of them is one thing there, to be moved or resized whole and then given
 * back to the pages it has come to lie on. [lots] are the pages in their order in the book.
 */
internal class Ground(val from: PageOnScreen, val lots: List<Lot>) {
    fun lotOf(page: PageIndex): Lot? = lots.firstOrNull { it.page == page }

    /** The room the pages take up together: nothing is carried out of it. */
    val room: Rect get() = lots.map { it.picture }.reduceOrNull(Rect::around) ?: Rect.Zero

    /**
     * The one box around [lines], on whatever pages they lie; null when there is no line among
     * them, or one of them lies where the ground cannot hold it: on a page that is not on the
     * screen, or on a part of its page that is not shown.
     */
    fun boxAround(lines: List<PageAnnotation>): Rect? {
        val pages = lines.groupBy { it.page }
        val boxes = pages.mapNotNull { (page, onIt) -> lotOf(page)?.boxOf(onIt) }
        return boxes.reduceOrNull(Rect::around)?.takeIf { boxes.size == pages.size }
    }

    /** The one frame shown around [lines], on whatever pages among those here they lie: see [Lot.frameOf]. */
    fun frameAround(lines: List<PageAnnotation>): Rect? =
        lines.groupBy { it.page }.mapNotNull { (page, onIt) -> lotOf(page)?.frameOf(onIt) }.reduceOrNull(Rect::around)

    /** How far [box] can go when asked to go [by] so much, without any of it leaving the room. */
    fun shiftWithin(box: Rect, by: Offset): Offset {
        val room = room
        val shift = sharesOf(box, room).shiftWithin(by.x / room.width, by.y / room.height)
        return Offset(shift.dx * room.width, shift.dy * room.height)
    }

    /** How much [box] can grow or shrink about [anchor] when asked for [factor], without leaving the room. */
    fun scaleWithin(box: Rect, anchor: Offset, factor: Float): Float {
        val room = room
        val fixed = PagePoint(share(anchor.x - room.left, room.width), share(anchor.y - room.top, room.height))
        return sharesOf(box, room).scaleWithin(fixed, factor)
    }
}

/** [box] as shares of [room], so that the rules for a box on a page hold for a box on the ground. */
private fun sharesOf(box: Rect, room: Rect) = PageBox(
    share(box.left - room.left, room.width),
    share(box.top - room.top, room.height),
    share(box.right - room.left, room.width),
    share(box.bottom - room.top, room.height),
)

private fun share(part: Float, whole: Float): Float = if (whole > 0f) (part / whole).coerceIn(0f, 1f) else 0f

/** The smallest rectangle around this one and [other]. */
internal fun Rect.around(other: Rect): Rect =
    Rect(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))
