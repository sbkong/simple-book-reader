package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.annotation.BoxSide
import kotlinx.coroutines.flow.Flow

/**
 * Where a panel stands on the screen and how much of the screen it takes: along the left or the
 * right it is so wide, along the top or the bottom so tall. [size] is in the screen's own units
 * (dp), and is always one a panel can be used at.
 */
data class PanelPlace(val side: BoxSide, val size: Int) {
    init {
        require(size in SMALLEST..LARGEST) { "A panel is $SMALLEST to $LARGEST across: $size" }
    }

    /** The same place, as large as asked or as near that as a panel can be. */
    fun sized(size: Int): PanelPlace = copy(size = size.coerceIn(SMALLEST, LARGEST))

    fun at(side: BoxSide): PanelPlace = copy(side = side)

    /** As it is kept. */
    fun kept(): String = side.name + WITHIN + size

    companion object {
        const val SMALLEST = 240
        const val LARGEST = 640

        /** The place that was [kept]; [otherwise] when nothing was kept, and for whatever of it cannot be read. */
        fun of(kept: String?, otherwise: PanelPlace): PanelPlace {
            val parts = kept?.split(WITHIN).orEmpty()
            val side = BoxSide.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: otherwise.side
            return otherwise.at(side).sized(parts.getOrNull(1)?.toIntOrNull() ?: otherwise.size)
        }

        private const val WITHIN = ":"
    }
}

/**
 * How the reader arranged the screen: where the list of a book's places stands when it is
 * brought out, and where the choices stand in the settings, each with its size. The tabs of the
 * list are named, or with [tabsAsIcons] each is a picture, which need less room.
 */
data class PanelPlaces(
    val list: PanelPlace = LIST,
    val settings: PanelPlace = SETTINGS,
    val tabsAsIcons: Boolean = false,
) {
    /** As it is kept: the two places, and after them a word only where the tabs are pictures. */
    fun kept(): String = list.kept() + BETWEEN + settings.kept() + if (tabsAsIcons) BETWEEN + ICONS else ""

    companion object {
        /** As a book's list has always stood: along the left. */
        val LIST = PanelPlace(BoxSide.LEFT, size = 360)

        /** As the settings have always stood: their choices along the left. */
        val SETTINGS = PanelPlace(BoxSide.LEFT, size = 400)

        /** The arrangement that was [kept]; as it comes when nothing was kept, and for whatever cannot be read. */
        fun of(kept: String?): PanelPlaces {
            val parts = kept?.split(BETWEEN).orEmpty()
            val list = PanelPlace.of(parts.getOrNull(0), LIST)
            return PanelPlaces(list, PanelPlace.of(parts.getOrNull(1), SETTINGS), parts.getOrNull(2) == ICONS)
        }

        private const val BETWEEN = ";"
        private const val ICONS = "ICONS"
    }
}

/** The one arrangement of the screen, shared by every book. */
interface PanelPlacesKept {
    /** The current arrangement, and every later change. */
    fun places(): Flow<PanelPlaces>

    suspend fun save(places: PanelPlaces)
}
