package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ReadingLayouts
import com.irochi.simplebookreader.domain.reading.ViewMode
import com.irochi.simplebookreader.domain.reading.Zoom

internal class RoomReadingLayouts(private val dao: ReadingLayoutDao) : ReadingLayouts {
    override suspend fun layoutOf(book: BookId): ReadingLayout? =
        dao.find(book.value)?.let {
            ReadingLayout(
                mode = viewModeOf(it.mode),
                direction = PageTurnDirection.valueOf(it.direction),
                cropMargins = it.cropMargins,
                fit = PageFit.valueOf(it.fit),
                lockedZoom = lockedIn(it),
            )
        }

    override suspend fun save(book: BookId, layout: ReadingLayout) =
        dao.upsert(
            ReadingLayoutRow(
                bookId = book.value,
                mode = nameOf(layout.mode),
                direction = layout.direction.name,
                cropMargins = layout.cropMargins,
                fit = layout.fit.name,
                lockedScale = layout.lockedZoom?.scale,
                lockedPanX = layout.lockedZoom?.panX,
                lockedPanY = layout.lockedZoom?.panY,
            ),
        )
}

/** The locked zoom a row holds, when all of it is there. */
private fun lockedIn(row: ReadingLayoutRow): Zoom? {
    val scale = row.lockedScale ?: return null
    return Zoom(scale, row.lockedPanX ?: 0f, row.lockedPanY ?: 0f)
}

private const val SINGLE_PAGE = "SINGLE_PAGE"
private const val SPREAD = "SPREAD"
private const val SPREAD_COVER_ALONE = "SPREAD_COVER_ALONE"
private const val SLIDING_SPREAD = "SLIDING_SPREAD"
private const val CONTINUOUS = "CONTINUOUS"

private fun nameOf(mode: ViewMode): String = when (mode) {
    ViewMode.SinglePage -> SINGLE_PAGE
    is ViewMode.Spread -> if (mode.coverAlone) SPREAD_COVER_ALONE else SPREAD
    ViewMode.SlidingSpread -> SLIDING_SPREAD
    ViewMode.Continuous -> CONTINUOUS
}

// Names are written only by nameOf, so an unknown name means the database is damaged.
private fun viewModeOf(name: String): ViewMode = when (name) {
    SINGLE_PAGE -> ViewMode.SinglePage
    SPREAD -> ViewMode.Spread(coverAlone = false)
    SPREAD_COVER_ALONE -> ViewMode.Spread(coverAlone = true)
    SLIDING_SPREAD -> ViewMode.SlidingSpread
    CONTINUOUS -> ViewMode.Continuous
    else -> error("Unknown view mode in the database: $name")
}
