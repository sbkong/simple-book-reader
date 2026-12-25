package com.irochi.simplebookreader.domain.reading

import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.flowOf

/**
 * Whether the bars around an open book are on screen. The reader puts them away to see more of
 * the page, and they stay away, in every book and the next time the app is opened, until the
 * reader brings them back.
 */
interface BarSettings {
    /** The current choice, and every later change. They are shown until the reader chooses. */
    fun shown(): Flow<Boolean>

    suspend fun save(shown: Boolean)

    /**
     * Whether the device's own bars are put away too: the clock and notices along the top and the
     * buttons along the bottom, so that the app has the whole screen. Off until the reader chooses.
     */
    fun fullScreen(): Flow<Boolean>

    suspend fun saveFullScreen(on: Boolean)

    /**
     * Whether the row of open books, with the button for the library before them, is over an
     * open book. Shown until the reader puts it away, to have the room for the page.
     */
    fun openBooks(): Flow<Boolean> = flowOf(true)

    suspend fun saveOpenBooks(shown: Boolean) = Unit

    /**
     * How strongly what floats over the page shows, above and below. In full strength until the
     * reader chooses.
     */
    fun strengths(): Flow<BarStrengths> = flowOf(BarStrengths())

    suspend fun saveStrengths(strengths: BarStrengths) = Unit
}

/**
 * How strongly the bars floating over an open book show, as so many [percent] of full: fainter
 * bars let more of the page through. They are never so faint that they cannot be found again.
 */
data class BarStrength(val percent: Int) {
    init {
        require(percent in FAINTEST..WHOLE) { "A strength is from $FAINTEST to $WHOLE percent, not $percent" }
    }

    /** As a share of full strength, up to 1. */
    val share: Float get() = percent / WHOLE.toFloat()

    companion object {
        /** The faintest the bars can be made, in percent. */
        const val FAINTEST = 20
        private const val WHOLE = 100
        val FULL = BarStrength(WHOLE)

        /**
         * The strength written down as [percent], brought within what is allowed; full for
         * anything that is no number.
         */
        fun of(percent: String?): BarStrength = percent?.toIntOrNull()?.let(::within) ?: FULL

        /** The strength nearest to [share] of full, as a slider gives it. */
        fun ofShare(share: Float): BarStrength = within((share * WHOLE).roundToInt())

        private fun within(percent: Int) = BarStrength(percent.coerceIn(FAINTEST, WHOLE))
    }
}

/**
 * How strongly what floats over an open book shows: [above], the buttons along the top and the
 * tool box among them, and [below], the bar for moving through the book with its label. Each is
 * set by itself.
 */
data class BarStrengths(val above: BarStrength = BarStrength.FULL, val below: BarStrength = BarStrength.FULL) {
    /** As it is written down: the two percents, the upper first. */
    fun written(): String = "${above.percent}$BETWEEN${below.percent}"

    companion object {
        private const val BETWEEN = ","

        /**
         * The strengths written down as [text]. One number alone, as was written when the two
         * were set together, is the strength of both.
         */
        fun of(text: String?): BarStrengths {
            val parts = text?.split(BETWEEN).orEmpty()
            val above = BarStrength.of(parts.firstOrNull())
            return BarStrengths(above, if (parts.size > 1) BarStrength.of(parts[1]) else above)
        }
    }
}
