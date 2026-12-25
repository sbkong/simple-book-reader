package com.irochi.simplebookreader.domain.reading

import kotlinx.coroutines.flow.Flow

/**
 * A setting the reader can put in the menu of quick settings over an open book, to change it
 * without going to the settings. Those of one [kind] stand together in the menu.
 */
enum class QuickItem(val kind: Kind) {
    /** How many pages are on screen, and whether they are turned or scrolled. */
    VIEW_MODE(Kind.VIEW),
    COVER_ALONE(Kind.PAGES),
    RIGHT_TO_LEFT(Kind.PAGES),
    CROP_MARGINS(Kind.PAGES),

    /** Whether a page is first shown whole or as wide as the screen. */
    FIT(Kind.FIT),
    THEME(Kind.LOOK),
    TURN_EFFECT(Kind.TURN),
    FULL_SCREEN(Kind.SCREEN),

    /** Whether the row of open books is over an open book. */
    OPEN_BOOKS(Kind.SCREEN),
    PEN_ONLY(Kind.PEN),
    PEN_BEGINS(Kind.PEN),
    PEN_KEPT_FOR_WRITING(Kind.PEN),
    PEN_KEPT_FROM_GOING_BACK(Kind.PEN),
    ;

    /** What a quick setting is about. */
    enum class Kind { VIEW, PAGES, FIT, LOOK, TURN, SCREEN, PEN }
}

/**
 * What the reader has put in the menu of quick settings. Until they choose, it holds what the
 * menu over a book always held: how the book is laid out.
 */
data class QuickSettings(val chosen: Set<QuickItem> = LAYOUT) {
    /** The menu from top to bottom: what is chosen, in the one order the settings are named in, kind by kind. */
    val menu: List<List<QuickItem>>
        get() = QuickItem.entries.filter { it in chosen }.groupBy { it.kind }.values.toList()

    /** The same with [item] put in the menu, or taken out of it. */
    fun with(item: QuickItem, taken: Boolean): QuickSettings =
        copy(chosen = if (taken) chosen + item else chosen - item)

    /** As it is kept: the names of what is chosen. */
    fun kept(): String = QuickItem.entries.filter { it in chosen }.joinToString(BETWEEN) { it.name }

    companion object {
        /** How a book is laid out: what the menu holds until the reader chooses. */
        val LAYOUT: Set<QuickItem> = setOf(
            QuickItem.VIEW_MODE,
            QuickItem.COVER_ALONE,
            QuickItem.RIGHT_TO_LEFT,
            QuickItem.CROP_MARGINS,
            QuickItem.FIT,
        )

        /**
         * What was [kept]: nothing kept means the reader has not chosen yet. A name no longer
         * known is passed over; an empty text is a menu the reader emptied.
         */
        fun of(kept: String?): QuickSettings {
            if (kept == null) return QuickSettings()
            val names = kept.split(BETWEEN)
            return QuickSettings(QuickItem.entries.filter { it.name in names }.toSet())
        }

        private const val BETWEEN = ","
    }
}

/** The one menu of quick settings shared by every book. */
interface QuickSettingsKept {
    /** The current choice, and every later change. */
    fun quick(): Flow<QuickSettings>

    suspend fun save(settings: QuickSettings)
}
