package com.irochi.simplebookreader.domain.reading

import kotlinx.coroutines.flow.Flow

/**
 * The layout the reader chose for books that have none of their own: a book keeps a layout only
 * once it is changed for that book, and until then it is laid out as this says.
 */
interface LayoutDefault {
    /** The layout chosen, and every later change; null until the reader chooses one. */
    fun layout(): Flow<ReadingLayout?>

    suspend fun save(layout: ReadingLayout)
}

/** Where no layout was ever chosen for all books, and none can be. */
object NoLayoutDefault : LayoutDefault {
    override fun layout(): Flow<ReadingLayout?> = kotlinx.coroutines.flow.flowOf(null)

    override suspend fun save(layout: ReadingLayout) = Unit
}

/**
 * The layout as it is kept for all books: how many pages are on screen, which way they turn,
 * whether margins are left out and how a page is fitted. A zoom locked is a book's own and is not
 * kept with it.
 */
fun ReadingLayout.kept(): String =
    listOf(nameOf(mode), direction.name, if (cropMargins) CROPPED else WHOLE, fit.name).joinToString(BETWEEN)

/** The layout that was [kept]; null when nothing was kept, or what was kept cannot be read. */
fun layoutKept(kept: String?): ReadingLayout? {
    val parts = kept?.split(BETWEEN).orEmpty()
    val mode = MODES[parts.getOrNull(0)]
    val direction = PageTurnDirection.entries.firstOrNull { it.name == parts.getOrNull(1) }
    val fit = PageFit.entries.firstOrNull { it.name == parts.getOrNull(FIT_AT) }
    val read = mode != null && direction != null && fit != null
    return if (read) ReadingLayout(mode, direction, parts[CROP_AT] == CROPPED, fit) else null
}

private val MODES: Map<String, ViewMode> = mapOf(
    "SINGLE_PAGE" to ViewMode.SinglePage,
    "SPREAD" to ViewMode.Spread(coverAlone = false),
    "SPREAD_COVER_ALONE" to ViewMode.Spread(coverAlone = true),
    "SLIDING_SPREAD" to ViewMode.SlidingSpread,
    "CONTINUOUS" to ViewMode.Continuous,
)

private fun nameOf(mode: ViewMode): String = MODES.entries.first { it.value == mode }.key

private const val BETWEEN = ","
private const val CROPPED = "CROPPED"
private const val WHOLE = "WHOLE"
private const val CROP_AT = 2
private const val FIT_AT = 3
