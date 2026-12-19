package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.annotation.BoxSide
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class PanelPlacesTest {
    @Test
    fun `as it comes the list and the settings stand along the left`() {
        val arrangement = PanelPlaces()

        assertEquals(PanelPlace(BoxSide.LEFT, 360), arrangement.list)
        assertEquals(PanelPlace(BoxSide.LEFT, 400), arrangement.settings)
    }

    @Test
    fun `a panel is put on another side and made as large as a panel can be`() {
        val list = PanelPlaces.LIST

        assertEquals(PanelPlace(BoxSide.BOTTOM, 360), list.at(BoxSide.BOTTOM))
        assertEquals(PanelPlace(BoxSide.LEFT, 500), list.sized(500))
        assertEquals(240, list.sized(10).size, "no smaller than can be used")
        assertEquals(240, list.sized(240).size)
        assertEquals(640, list.sized(9000).size, "no larger than leaves room for the book")
        assertEquals(640, list.sized(640).size)
    }

    @Test
    fun `a panel of a size that cannot be used cannot be made`() {
        assertThrows(IllegalArgumentException::class.java) { PanelPlace(BoxSide.LEFT, 239) }
        assertThrows(IllegalArgumentException::class.java) { PanelPlace(BoxSide.LEFT, 641) }
        assertEquals(240, PanelPlace(BoxSide.LEFT, 240).size)
        assertEquals(640, PanelPlace(BoxSide.TOP, 640).size)
    }

    @Test
    fun `an arrangement is kept in words and read back the same`() {
        val arranged = PanelPlaces(PanelPlace(BoxSide.RIGHT, 300), PanelPlace(BoxSide.BOTTOM, 520))

        assertEquals("RIGHT:300;BOTTOM:520", arranged.kept())
        assertEquals(arranged, PanelPlaces.of(arranged.kept()))
        assertEquals("LEFT:360;LEFT:400", PanelPlaces().kept())
        assertEquals(PanelPlaces(), PanelPlaces.of(PanelPlaces().kept()))
    }

    @Test
    fun `the tabs of the list are named as they come, and kept as icons once the reader has them so`() {
        assertEquals(false, PanelPlaces().tabsAsIcons)
        val pictured = PanelPlaces(tabsAsIcons = true)

        assertEquals("LEFT:360;LEFT:400;ICONS", pictured.kept())
        assertEquals(pictured, PanelPlaces.of(pictured.kept()))
        assertEquals(false, PanelPlaces.of("LEFT:360;LEFT:400").tabsAsIcons, "what was kept before there were icons")
        assertEquals(false, PanelPlaces.of("LEFT:360;LEFT:400;PICTURES").tabsAsIcons, "nor what cannot be read")
        val moved = PanelPlaces(PanelPlace(BoxSide.RIGHT, 300), PanelPlace(BoxSide.BOTTOM, 520), tabsAsIcons = true)
        assertEquals(moved, PanelPlaces.of(moved.kept()))
    }

    @Test
    fun `nothing kept is the arrangement as it comes, and what cannot be read is left as it comes`() {
        assertEquals(PanelPlaces(), PanelPlaces.of(null))
        assertEquals(PanelPlaces(), PanelPlaces.of(""))
        assertEquals(PanelPlaces(list = PanelPlace(BoxSide.TOP, 360)), PanelPlaces.of("TOP"), "a side without a size")
        assertEquals(PanelPlaces(list = PanelPlace(BoxSide.LEFT, 300)), PanelPlaces.of("SIDEWAYS:300"))
        assertEquals(PanelPlaces(list = PanelPlace(BoxSide.RIGHT, 360)), PanelPlaces.of("RIGHT:wide;"))
        assertEquals(PanelPlaces(settings = PanelPlace(BoxSide.RIGHT, 640)), PanelPlaces.of(";RIGHT:99999"))
        assertEquals(PanelPlaces(settings = PanelPlace(BoxSide.LEFT, 240)), PanelPlaces.of("LEFT:360;LEFT:1"))
    }
}
