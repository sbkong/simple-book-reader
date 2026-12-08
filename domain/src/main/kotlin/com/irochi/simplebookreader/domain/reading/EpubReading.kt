package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt

enum class EpubFont { PUBLISHER, SERIF, SANS_SERIF }

enum class LineSpacing { PUBLISHER, NARROW, NORMAL, WIDE }

/**
 * How the text of every EPUB is set. PUBLISHER leaves the font or spacing as the book was made;
 * the size is a percentage of the book's own size.
 */
data class EpubTypography(val fontSizePercent: Int, val font: EpubFont, val lineSpacing: LineSpacing) {
    init {
        require(fontSizePercent in MIN_PERCENT..MAX_PERCENT) {
            "Text size must be $MIN_PERCENT-$MAX_PERCENT%: $fontSizePercent"
        }
    }

    fun larger() = copy(fontSizePercent = (fontSizePercent + STEP_PERCENT).coerceAtMost(MAX_PERCENT))

    fun smaller() = copy(fontSizePercent = (fontSizePercent - STEP_PERCENT).coerceAtLeast(MIN_PERCENT))

    companion object {
        const val MIN_PERCENT = 50
        const val MAX_PERCENT = 300
        private const val STEP_PERCENT = 10
        private const val OWN_SIZE = 100

        val DEFAULT = EpubTypography(OWN_SIZE, EpubFont.PUBLISHER, LineSpacing.PUBLISHER)
    }
}

/** One setting shared by every EPUB. */
interface TypographySettings {
    /** The current setting, and every later change. */
    fun typography(): Flow<EpubTypography>

    suspend fun save(typography: EpubTypography)
}

/**
 * A place in an EPUB. [locator] is the engine's own address for it, kept as text; [progress] is
 * how far through the whole book it is, from 0 to 1.
 */
data class EpubLocation(val locator: String, val progress: Float) {
    init {
        require(locator.isNotBlank()) { "A location needs a locator" }
        require(progress in 0f..1f) { "Progress runs from 0 to 1: $progress" }
    }

    val percent: Int get() = (progress * PERCENT).roundToInt()

    private companion object {
        const val PERCENT = 100
    }
}

/** Remembers where each EPUB was last left. */
interface EpubLocations {
    suspend fun locationOf(book: BookId): EpubLocation?

    suspend fun save(book: BookId, location: EpubLocation)
}
