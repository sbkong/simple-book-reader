package com.irochi.simplebookreader.domain.reading

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class QuickSettingsTest {
    @Test
    fun `until the reader chooses the menu holds how a book is laid out, kind by kind`() {
        val menu = QuickSettings().menu

        assertEquals(
            listOf(
                listOf(QuickItem.VIEW_MODE),
                listOf(QuickItem.COVER_ALONE, QuickItem.RIGHT_TO_LEFT, QuickItem.CROP_MARGINS),
                listOf(QuickItem.FIT),
            ),
            menu,
        )
    }

    @Test
    fun `what is put in takes its own place in the menu and what is taken out leaves it`() {
        val chosen = QuickSettings()
            .with(QuickItem.PEN_ONLY, taken = true)
            .with(QuickItem.THEME, taken = true)
            .with(QuickItem.PEN_BEGINS, taken = true)
            .with(QuickItem.FIT, taken = false)
            .with(QuickItem.COVER_ALONE, taken = false)

        assertEquals(
            listOf(
                listOf(QuickItem.VIEW_MODE),
                listOf(QuickItem.RIGHT_TO_LEFT, QuickItem.CROP_MARGINS),
                listOf(QuickItem.THEME),
                listOf(QuickItem.PEN_ONLY, QuickItem.PEN_BEGINS),
            ),
            chosen.menu,
            "the theme before the pen, though the pen was chosen first",
        )
        assertEquals(chosen, chosen.with(QuickItem.THEME, taken = true), "putting in what is there changes nothing")
        assertEquals(chosen, chosen.with(QuickItem.FIT, taken = false))
    }

    @Test
    fun `every setting can be put in the menu, each of a kind with its like`() {
        val all = QuickItem.entries.fold(QuickSettings(emptySet())) { menu, item -> menu.with(item, taken = true) }

        assertEquals(QuickItem.entries, all.menu.flatten())
        assertEquals(QuickItem.Kind.entries, all.menu.map { kind -> kind.first().kind })
        assertEquals(listOf(1, 3, 1, 1, 1, 1, 4), all.menu.map { it.size })
    }

    @Test
    fun `what is chosen is kept by name and read back the same`() {
        val chosen = QuickSettings(setOf(QuickItem.TURN_EFFECT, QuickItem.VIEW_MODE, QuickItem.FULL_SCREEN))

        assertEquals("VIEW_MODE,TURN_EFFECT,FULL_SCREEN", chosen.kept())
        assertEquals(chosen, QuickSettings.of(chosen.kept()))
        assertEquals(QuickSettings(), QuickSettings.of(QuickSettings().kept()))
    }

    @Test
    fun `nothing kept is the menu as it comes, an empty text a menu emptied, a name not known passed over`() {
        assertEquals(QuickSettings(), QuickSettings.of(null))
        assertEquals(QuickSettings.LAYOUT, QuickSettings.of(null).chosen)
        assertEquals(QuickSettings(emptySet()), QuickSettings.of(""))
        assertEquals(emptyList<List<QuickItem>>(), QuickSettings.of("").menu)
        assertEquals("", QuickSettings(emptySet()).kept())
        assertEquals(QuickSettings(setOf(QuickItem.THEME)), QuickSettings.of("THEME,SOMETHING_GONE"))
        assertEquals(setOf(QuickItem.THEME), QuickSettings.of("THEMES,THEME").chosen, "a name is the whole of it")
    }
}
