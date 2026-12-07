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

@Database(
    entities = [BookRow::class, ReadingPositionRow::class, ReadingLayoutRow::class],
    version = 4,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
    ],
)
internal abstract class ReaderDatabase : RoomDatabase() {
    abstract fun books(): BookDao

    abstract fun readingPositions(): ReadingPositionDao

    abstract fun readingLayouts(): ReadingLayoutDao
}
