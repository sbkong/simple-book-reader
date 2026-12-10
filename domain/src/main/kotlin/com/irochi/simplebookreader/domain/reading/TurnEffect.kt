package com.irochi.simplebookreader.domain.reading

import kotlinx.coroutines.flow.Flow

/** What the reader sees while one page gives way to the next. */
enum class TurnEffect {
    /** The next page is simply there. */
    NONE,

    /** The page slides away and the next one slides in after it. */
    SLIDE,

    /** The page fades into the next one. */
    FADE,

    /** The page lifts and turns over as a page of a book does. */
    FLIP,
    ;

    companion object {
        /** What the app uses until the reader chooses. */
        val DEFAULT = FLIP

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
