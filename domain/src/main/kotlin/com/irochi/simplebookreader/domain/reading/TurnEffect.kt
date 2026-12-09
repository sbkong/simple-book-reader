package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import kotlinx.coroutines.flow.Flow

/** What the reader sees while one page gives way to the next. */
enum class TurnEffect {
    /** The next page is simply there. */
    NONE,

    /** The page slides away and the next one slides in after it. */
    SLIDE,

    /** The page fades into the next one. */
    FADE,
    ;

    companion object {
        /** What the app uses until the reader chooses. */
        val DEFAULT = SLIDE

        /** The effect saved under [name]; a name not known, or none, gives the default. */
        fun named(name: String?): TurnEffect = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** One page-turn effect shared by every book. */
interface TurnEffectSettings {
    /** The current choice, and every later change. */
    fun effect(): Flow<TurnEffect>

    suspend fun save(effect: TurnEffect)
}

/**
 * The side of the screen the page being turned to comes in from. Going on in the book it comes
 * from where the next page lies, which depends on which way the book reads; going back, from the
 * other side.
 */
fun sideEnteredFrom(from: PageIndex, to: PageIndex, direction: PageTurnDirection): Side {
    val forward = direction.forwardSide
    return if (to.value >= from.value) forward else forward.other
}

private val Side.other: Side get() = if (this == Side.LEFT) Side.RIGHT else Side.LEFT
