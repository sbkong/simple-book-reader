package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/**
 * A stroke drawn on an EPUB is the same stroke a book with pages has, kept tied to a letter. The
 * screen is the page it is drawn on: three screens wide and three tall, the screen in its middle.
 */
class TiedStrokeTest {
    private val place = EpubLocation("{\"href\":\"c1.xhtml\"}", 0.25f)
    private val blue = InkColor(0xFF1447FF.toInt())
    private val screen = InkScreen(width = 1000f, height = 600f)
    private val asSet = EpubTypography(120, EpubFont.PUBLISHER, LineSpacing.PUBLISHER)

    /** A line on the screen's page through these pixels of the screen, [wide] pixels thick. */
    private fun drawn(
        vararg pixels: Pair<Float, Float>,
        wide: Float = 6f,
        kind: PenKind = PenKind.PEN,
    ): PageAnnotation.Ink {
        val stroke = Stroke(
            points = pixels.map { (x, y) -> checkNotNull(screen.onPage(x, y)) },
            color = blue,
            widthOfPage = screen.widthOfPage(wide),
            kind = kind,
            pressures = pixels.indices.map { it / 10f },
        )
        return PageAnnotation.Ink(InkScreen.PAGE, stroke)
    }

    /** A letter 20 pixels high standing at 100, 200. */
    private val letter = LetterOnScreen(place, left = 100f, top = 200f, textSize = 20f)

    /** A level line a hundred pixels long, forty pixels right of the letter and ten above it, tied to the letter. */
    private fun keptLine(id: String = "s1"): TiedStroke =
        drawn(140f to 190f, 240f to 190f).tiedTo(letter, screen, InkStamp(id, at = 7))

    private fun assertPixels(expected: List<Pair<Float, Float>>, actual: PageAnnotation.Ink?) {
        val pixels = checkNotNull(actual).stroke.points.map(screen::pixelOf)
        assertEquals(expected.size, pixels.size)
        expected.zip(pixels).forEach { (wanted, got) ->
            assertEquals(wanted.first, got.first, 0.05f, "across")
            assertEquals(wanted.second, got.second, 0.05f, "down")
        }
    }

    @Test
    fun `the screen is the middle of a page three screens wide and three tall`() {
        assertEquals(ContentBounds(1f / 3f, 1f / 3f, 2f / 3f, 2f / 3f), screen.shown)
        assertEquals(PageIndex(0), InkScreen.PAGE)
        assertEquals(PagePoint(1f / 3f, 1f / 3f), screen.onPage(0f, 0f))
        assertEquals(PagePoint(0.5f, 0.5f), screen.onPage(500f, 300f))
        assertEquals(PagePoint(0f, 1f), screen.onPage(-1000f, 1200f))
    }

    @Test
    fun `a pixel more than a screen away from the screen lies on no page`() {
        assertNull(screen.onPage(-1000.5f, 0f))
        assertNull(screen.onPage(2000.5f, 0f))
        assertNull(screen.onPage(0f, -600.5f))
        assertNull(screen.onPage(0f, 1200.5f))
        assertNotNull(screen.onPage(2000f, 1200f))
    }

    @Test
    fun `a point of the page is a pixel of the screen, or one beside it`() {
        val (x, y) = screen.pixelOf(PagePoint(0.25f, 0.75f))

        assertEquals(-250f, x, 0.01f)
        assertEquals(750f, y, 0.01f)
    }

    @Test
    fun `a thickness is so much of the page's width as it is pixels of three screens`() {
        assertEquals(0.002f, screen.widthOfPage(6f), 0.00001f)
        assertEquals(6f, screen.pixelsWide(0.002f), 0.001f)
    }

    @Test
    fun `a screen has a size`() {
        assertThrows(IllegalArgumentException::class.java) { InkScreen(0f, 600f) }
        assertThrows(IllegalArgumentException::class.java) { InkScreen(1000f, 0f) }
    }

    @Test
    fun `a line drawn on screen is kept in a square measured from its letter in sizes of the text`() {
        val line = drawn(140f to 190f, 240f to 190f, 240f to 240f)

        val kept = line.tiedTo(letter, screen, InkStamp("s1", at = 7), asSet)

        assertEquals("s1", kept.id)
        assertEquals(place, kept.location)
        assertEquals(7, kept.createdAt)
        assertEquals(asSet, kept.setAs)
        // The square begins 40 pixels right of the letter and 10 above it, and is 100 pixels a side.
        assertEquals(2f, kept.frame.left, 0.001f)
        assertEquals(-0.5f, kept.frame.top, 0.001f)
        assertEquals(5f, kept.frame.side, 0.001f)
        val within = kept.stroke.points
        assertEquals(listOf(0f, 1f, 1f), within.map { it.x }.map { Math.round(it * 1000) / 1000f })
        assertEquals(listOf(0f, 0f, 0.5f), within.map { it.y }.map { Math.round(it * 1000) / 1000f })
        assertEquals(0.06f, kept.stroke.widthOfPage, 0.0001f, "six pixels of the square's hundred")
    }

    @Test
    fun `everything else about the stroke is kept as it is`() {
        val line = drawn(140f to 190f, 240f to 190f, kind = PenKind.BRUSH)

        val kept = line.tiedTo(letter, screen, InkStamp("s1", 1)).stroke

        assertEquals(PenKind.BRUSH, kept.kind)
        assertEquals(blue, kept.color)
        assertEquals(listOf(0f, 0.1f), kept.pressures)
        assertNull(line.tiedTo(letter, screen, InkStamp("s1", 1)).setAs)
    }

    @Test
    fun `a stroke that was a stretch of a longer one is a stroke of its own once tied`() {
        val stretch = drawn(140f to 190f, 240f to 190f).let { it.copy(stroke = it.stroke.copy(whole = "w1")) }

        val kept = stretch.tiedTo(letter, screen, InkStamp("s1", 1))

        assertNull(kept.stroke.whole)
        assertNull(checkNotNull(kept.shownOn(screen, letter)).stroke.whole)
    }

    @Test
    fun `a dot is kept in a square as large as the dot is thick`() {

        val kept = drawn(300f to 300f, wide = 8f).tiedTo(letter, screen, InkStamp("d", 1))

        assertEquals(0.4f, kept.frame.side, 0.001f)
        assertEquals(1f, kept.stroke.widthOfPage, 0.001f)
        assertEquals(PagePoint(0f, 0f), kept.stroke.points.single())
    }

    @Test
    fun `a line taller than it is wide is kept in a square as large as it is tall`() {
        val letter = LetterOnScreen(place, 0f, 0f, 10f)

        val kept = drawn(50f to 100f, 60f to 300f).tiedTo(letter, screen, InkStamp("t", 1))

        assertEquals(20f, kept.frame.side, 0.001f)
        assertEquals(0.05f, kept.stroke.points.last().x, 0.001f)
        assertEquals(1f, kept.stroke.points.last().y, 0.001f)
    }

    @Test
    fun `shown again with its letter where it was, the line lies where it was drawn`() {
        val line = drawn(140f to 190f, 240f to 190f, 240f to 240f)

        val shown = line.tiedTo(letter, screen, InkStamp("s1", 7)).shownOn(screen, letter)

        assertPixels(listOf(140f to 190f, 240f to 190f, 240f to 240f), shown)
        assertEquals(InkScreen.PAGE, checkNotNull(shown).page)
        assertEquals(6f, screen.pixelsWide(shown.stroke.widthOfPage), 0.01f)
        assertEquals(line.stroke.pressures, shown.stroke.pressures)
    }

    @Test
    fun `when its letter stands elsewhere and the text is twice as large the line goes with it, twice as large`() {
        val shown = keptLine().shownOn(screen, LetterOnScreen(place, left = 500f, top = 300f, textSize = 40f))

        // Forty pixels right of the letter and ten above it became eighty and twenty.
        assertPixels(listOf(580f to 280f, 780f to 280f), shown)
        assertEquals(12f, screen.pixelsWide(checkNotNull(shown).stroke.widthOfPage), 0.01f)
    }

    @Test
    fun `a line whose letter stands on the screen beside this one is shown where it reaches over`() {
        val shown = keptLine().shownOn(screen, LetterOnScreen(place, left = -90f, top = 200f, textSize = 20f))

        assertPixels(listOf(-50f to 190f, 50f to 190f), shown)
    }

    @Test
    fun `a line that does not all lie on the screen's page is not shown at all`() {
        val farRight = LetterOnScreen(place, left = 1900f, top = 200f, textSize = 20f)
        val farUp = LetterOnScreen(place, left = 100f, top = -700f, textSize = 20f)

        assertNull(keptLine().shownOn(screen, farRight), "its end is too far right")
        assertNull(keptLine().shownOn(screen, farUp), "all of it is too far up")
    }

    @Test
    fun `the letter a line is tied to is the one nearest the middle of what the line covers`() {
        val (x, y) = drawn(10f to 40f, 50f to 20f, 90f to 40f, 50f to 80f).middleOn(screen)

        assertEquals(50f, x, 0.05f)
        assertEquals(50f, y, 0.05f)
    }

    @Test
    fun `a letter is of some size`() {
        val line = drawn(140f to 190f, 240f to 190f)

        assertThrows(IllegalArgumentException::class.java) {
            line.tiedTo(LetterOnScreen(place, 100f, 200f, textSize = 0f), screen, InkStamp("s1", 7))
        }
        assertThrows(IllegalArgumentException::class.java) { InkFrame(0f, 0f, side = 0f) }
    }

    @Test
    fun `what is left as it was shown is left alone, what is gone goes, and what is new or changed is to be tied`() {
        val begun = listOf("a" to (140f to 190f), "b" to (300f to 300f), "c" to (400f to 100f))
        val shown = begun.map { (id, from) ->
            val kept = drawn(from, from.first + 100f to from.second).tiedTo(letter, screen, InkStamp(id, 1))
            ShownStroke(kept, checkNotNull(kept.shownOn(screen, letter)))
        }
        val moved = shown[1].shown.moved(Shift(0.01f, 0f))
        val added = drawn(600f to 400f, 700f to 400f)
        val note = PageAnnotation.Note(InkScreen.PAGE, PagePoint(0.5f, 0.5f), "n")

        val changes = changesSince(shown, listOf(shown[0].shown, moved, added, note))

        assertEquals(setOf("b", "c"), changes.gone)
        assertEquals(listOf(moved, added), changes.fresh, "anything that is no drawn line is not for tying")
    }

    @Test
    fun `strokes are put on screen where their letters stand, and one with no place or off the page is left out`() {
        val here = keptLine("here")
        val elsewhere = keptLine("in another chapter")
        val far = keptLine("too far")
        val lying = PageLying(scrolled = 0f, width = 1000f, height = 600f, textSize = 20f, wholeWidth = 3000f)
        val farLetter = LetterOnScreen(place, left = 5000f, top = 200f, textSize = 20f)

        val now = LettersNow(listOf(letter, null, farLetter), lying)

        val shown = strokesShownOn(screen, listOf(here, elsewhere, far), now)

        assertEquals(listOf(here), shown.map { it.kept })
        assertEquals(here.shownOn(screen, letter), shown.single().shown)
        assertEquals(emptyList<ShownStroke>(), strokesShownOn(screen, emptyList(), LettersNow(emptyList(), lying)))
    }

    @Test
    fun `nothing changed is nothing to do`() {
        val kept = drawn(140f to 190f, 240f to 190f).tiedTo(letter, screen, InkStamp("a", 1))
        val shown = listOf(ShownStroke(kept, checkNotNull(kept.shownOn(screen, letter))))

        val changes = changesSince(shown, shown.map { it.shown })

        assertEquals(InkChanges(emptySet(), emptyList()), changes)
        assertEquals(true, changes.none)
        assertEquals(false, changesSince(shown, emptyList()).none)
    }

    @Test
    fun `two lines exactly alike are two lines`() {
        val one = drawn(140f to 190f, 240f to 190f).tiedTo(letter, screen, InkStamp("a", 1))
        val twin = one.copy(id = "b")
        val shown = listOf(one, twin).map { ShownStroke(it, checkNotNull(it.shownOn(screen, letter))) }

        assertEquals(setOf("b"), changesSince(shown, listOf(shown[0].shown)).gone, "one of the two was rubbed out")
        val copied = changesSince(shown, List(3) { shown[0].shown })
        assertEquals(emptySet<String>(), copied.gone)
        assertEquals(1, copied.fresh.size, "and a third just like them was put down")
    }

    @Test
    fun `a stroke is written down as a line of text and read back as it was`() {
        val line = drawn(140f to 190f, 240f to 190f, 240f to 240f, kind = PenKind.PENCIL)
        val kept = line.tiedTo(letter, screen, InkStamp("s", 1))

        val read = strokeRead(kept.strokeKept())

        assertEquals(kept.stroke, read)
        assertNull(strokeRead("not a stroke"))
        assertNull(strokeRead(encodeAnnotation(PageAnnotation.Note(InkScreen.PAGE, PagePoint(0f, 0f), "n"))))
    }

    @Test
    fun `a line drawn before strokes were kept whole becomes a ballpoint line of one thickness where it was`() {
        val spots = listOf(InkSpot(2f, -0.5f), InkSpot(7f, -0.5f), InkSpot(7f, 2f))
        val old = EpubInk("i1", place, spots, blue, 0.3f, false, 9)

        val kept = old.asTiedStroke()

        assertEquals("i1", kept.id)
        assertEquals(place, kept.location)
        assertEquals(9, kept.createdAt)
        assertNull(kept.setAs)
        assertEquals(PenKind.BALLPOINT, kept.stroke.kind)
        assertEquals(blue, kept.stroke.color)
        assertEquals(emptyList<Float>(), kept.stroke.pressures)
        assertEquals(InkFrame(2f, -0.5f, 5f), kept.frame)
        assertPixels(listOf(140f to 190f, 240f to 190f, 240f to 240f), kept.shownOn(screen, letter))
        assertEquals(6f, screen.pixelsWide(checkNotNull(kept.shownOn(screen, letter)).stroke.widthOfPage), 0.01f)
    }

    @Test
    fun `a see-through line of before becomes a marker's line, and a dot of before a dot`() {
        val yellow = InkColor(0x59FFEB3B)
        val marker = EpubInk("m", place, listOf(InkSpot(0f, 0f), InkSpot(0f, 3f)), yellow, 1f, true, 1)
        val dot = EpubInk("d", place, listOf(InkSpot(1f, 1f)), blue, 0.25f, false, 1)

        assertEquals(PenKind.MARKER, marker.asTiedStroke().stroke.kind)
        assertEquals(InkFrame(0f, 0f, 3f), marker.asTiedStroke().frame)
        assertEquals(InkFrame(1f, 1f, 0.25f), dot.asTiedStroke().frame)
        assertEquals(1f, dot.asTiedStroke().stroke.widthOfPage, 0.0001f)
    }
}
