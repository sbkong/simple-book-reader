package com.simplebookreader.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "books")
internal data class BookRow(
    @PrimaryKey val id: String,
    val title: String,
    val format: String,
    val pageCount: Int,
    val addedAt: Long,
)

@Entity(
    tableName = "reading_positions",
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class ReadingPositionRow(
    @PrimaryKey val bookId: String,
    val page: Int,
)

@Entity(
    tableName = "reading_layouts",
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class ReadingLayoutRow(
    @PrimaryKey val bookId: String,
    val mode: String,
    val direction: String,
    @ColumnInfo(defaultValue = "0") val cropMargins: Boolean = false,
    @ColumnInfo(defaultValue = "WHOLE_PAGE") val fit: String = "WHOLE_PAGE",
)

@Entity(
    tableName = "epub_locations",
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class EpubLocationRow(
    @PrimaryKey val bookId: String,
    val locator: String,
    val progress: Float,
)

/** A single row: the text setting shared by every EPUB. */
@Entity(tableName = "epub_typography")
internal data class EpubTypographyRow(
    @PrimaryKey val id: Int,
    val fontSizePercent: Int,
    val font: String,
    val lineSpacing: String,
)

/**
 * One bookmark. [place] identifies it within the book; [position] orders the book's bookmarks from
 * front to back (a page index, or the progress through an EPUB); [locator] is set for EPUBs only.
 */
@Entity(
    tableName = "bookmarks",
    primaryKeys = ["bookId", "place"],
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class BookmarkRow(
    val bookId: String,
    val place: String,
    val position: Float,
    val locator: String?,
    val createdAt: Long,
)

@Dao
internal interface BookDao {
    @Upsert
    suspend fun upsert(book: BookRow)

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun find(id: String): BookRow?

    @Query("SELECT * FROM books ORDER BY addedAt DESC")
    fun all(): Flow<List<BookRow>>
}

@Dao
internal interface ReadingPositionDao {
    @Upsert
    suspend fun upsert(position: ReadingPositionRow)

    @Query("SELECT page FROM reading_positions WHERE bookId = :bookId")
    suspend fun pageOf(bookId: String): Int?
}

@Dao
internal interface ReadingLayoutDao {
    @Upsert
    suspend fun upsert(layout: ReadingLayoutRow)

    @Query("SELECT * FROM reading_layouts WHERE bookId = :bookId")
    suspend fun find(bookId: String): ReadingLayoutRow?
}

@Dao
internal interface BookmarkDao {
    @Upsert
    suspend fun upsert(bookmark: BookmarkRow)

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId AND place = :place")
    suspend fun delete(bookId: String, place: String)

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY position")
    fun of(bookId: String): Flow<List<BookmarkRow>>
}

@Dao
internal interface EpubDao {
    @Upsert
    suspend fun upsert(location: EpubLocationRow)

    @Query("SELECT * FROM epub_locations WHERE bookId = :bookId")
    suspend fun locationOf(bookId: String): EpubLocationRow?

    @Upsert
    suspend fun upsert(typography: EpubTypographyRow)

    @Query("SELECT * FROM epub_typography WHERE id = 0")
    fun typography(): Flow<EpubTypographyRow?>
}

@Database(
    entities = [
        BookRow::class,
        ReadingPositionRow::class,
        ReadingLayoutRow::class,
        EpubLocationRow::class,
        EpubTypographyRow::class,
        BookmarkRow::class,
    ],
    version = 6,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
    ],
)
internal abstract class ReaderDatabase : RoomDatabase() {
    abstract fun books(): BookDao

    abstract fun readingPositions(): ReadingPositionDao

    abstract fun readingLayouts(): ReadingLayoutDao

    abstract fun epub(): EpubDao

    abstract fun bookmarks(): BookmarkDao
}
