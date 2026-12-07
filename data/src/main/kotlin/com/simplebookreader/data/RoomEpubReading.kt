package com.simplebookreader.data

import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.reading.EpubFont
import com.simplebookreader.domain.reading.EpubLocation
import com.simplebookreader.domain.reading.EpubLocations
import com.simplebookreader.domain.reading.EpubTypography
import com.simplebookreader.domain.reading.LineSpacing
import com.simplebookreader.domain.reading.TypographySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomEpubLocations(private val dao: EpubDao) : EpubLocations {
    override suspend fun locationOf(book: BookId): EpubLocation? =
        dao.locationOf(book.value)?.let { EpubLocation(it.locator, it.progress) }

    override suspend fun save(book: BookId, location: EpubLocation) =
        dao.upsert(EpubLocationRow(book.value, location.locator, location.progress))
}

internal class RoomTypographySettings(private val dao: EpubDao) : TypographySettings {
    override fun typography(): Flow<EpubTypography> = dao.typography().map { row ->
        // Names are written only by save, so one that does not map back means the database is damaged.
        row?.let { EpubTypography(it.fontSizePercent, EpubFont.valueOf(it.font), LineSpacing.valueOf(it.lineSpacing)) }
            ?: EpubTypography.DEFAULT
    }

    override suspend fun save(typography: EpubTypography) = dao.upsert(
        EpubTypographyRow(ONLY_ROW, typography.fontSizePercent, typography.font.name, typography.lineSpacing.name),
    )

    private companion object {
        const val ONLY_ROW = 0
    }
}
