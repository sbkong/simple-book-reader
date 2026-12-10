package com.irochi.simplebookreader.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.annotate.SelectionSpot
import com.irochi.simplebookreader.app.annotate.barPlace
import com.irochi.simplebookreader.domain.PageIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Where the bar for what is picked is put: beside the box around it. */
class SelectionSpotTest {
    private val area = IntSize(1000, 800)
    private val bar = IntSize(300, 60)

    private fun place(box: Rect?) = barPlace(box, bar, area, gap = 10)

    @Test
    fun `the bar stands just above the box, centred on it`() {
        assertEquals(IntOffset(350, 230), place(Rect(400f, 300f, 600f, 500f)))
    }

    @Test
    fun `with no room above it stands just below the box`() {
        assertEquals(IntOffset(350, 210), place(Rect(400f, 40f, 600f, 200f)))
    }

    @Test
    fun `it never leaves the area sideways`() {
        assertEquals(IntOffset(0, 230), place(Rect(0f, 300f, 60f, 500f)))
        assertEquals(IntOffset(700, 230), place(Rect(940f, 300f, 1000f, 500f)))
    }

    @Test
    fun `with room neither above nor below, or with nothing picked, it stands at the top in the middle`() {
        assertEquals(IntOffset(350, 10), place(Rect(100f, 30f, 900f, 780f)))
        assertEquals(IntOffset(350, 10), place(null))
    }

    @Test
    fun `a bar wider than its area starts at the area's edge`() {
        assertEquals(IntOffset(0, 10), barPlace(null, IntSize(1200, 60), area, gap = 10))
        assertEquals(0, barPlace(Rect(400f, 300f, 600f, 500f), IntSize(1200, 60), area, gap = 10).x)
    }

    @Test
    fun `the page that has the box says where it is, and a page without one does not take it away`() {
        val spot = SelectionSpot()
        spot.area = Rect(100f, 50f, 1100f, 850f)
        assertNull(spot.boxInArea())

        spot.seen(PageIndex(3), Rect(300f, 250f, 500f, 450f))
        assertEquals(Rect(200f, 200f, 400f, 400f), spot.boxInArea())

        spot.seen(PageIndex(4), null)
        assertEquals(Rect(300f, 250f, 500f, 450f), spot.box, "the page beside it has nothing picked")

        spot.seen(PageIndex(3), null)
        assertNull(spot.box)

        spot.seen(PageIndex(4), Rect(0f, 0f, 10f, 10f))
        spot.seen(PageIndex(3), null)
        assertEquals(Rect(0f, 0f, 10f, 10f), spot.box, "the box has moved to the other page")
    }
}
