package com.irochi.simplebookreader.domain.reading

import kotlinx.coroutines.flow.Flow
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

    /** How strongly the bars that float over the page show. In full strength until the reader chooses. */
    fun strength(): Flow<BarStrength> = flowOf(BarStrength.FULL)

    suspend fun saveStrength(strength: BarStrength) = Unit
}

/**
 * How strongly the bars floating over an open book show, as so many [percent] of full: fainter
 * bars let more of the page through.
 */
enum class BarStrength(val percent: Int) {
    FULL(WHOLE),
    STRONG(THREE_QUARTERS),
    HALF(ONE_HALF),
    FAINT(ONE_QUARTER),
    ;

    /** As a share of full strength, from 0 to 1. */
    val share: Float get() = percent / WHOLE.toFloat()

    companion object {
        /** The strength written down as [percent]; full for anything that is not one of the choices. */
        fun of(percent: String?): BarStrength = entries.firstOrNull { it.percent.toString() == percent } ?: FULL
    }
}

private const val WHOLE = 100
private const val THREE_QUARTERS = 75
private const val ONE_HALF = 50
private const val ONE_QUARTER = 25
