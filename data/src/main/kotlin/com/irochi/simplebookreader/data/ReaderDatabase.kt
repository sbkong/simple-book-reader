package com.irochi.simplebookreader.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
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
    /** The zoom the reader locked for the book; all three are null when none is locked. */
    val lockedScale: Float? = null,
    val lockedPanX: Float? = null,
    val lockedPanY: Float? = null,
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

/**
 * An annotation that was inside a book's file all along and that the reader has erased. The file
 * still holds it; this says not to show it, and to leave it out of an exported copy.
 */
@Entity(
    tableName = "hidden_file_annotations",
    primaryKeys = ["bookId", "page", "position"],
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class HiddenFileAnnotationRow(val bookId: String, val page: Int, val position: Int)

/** One annotation the reader made. Rows are read back in the order they were added. */
@Entity(
    tableName = "pending_annotations",
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("bookId")],
)
internal data class PendingAnnotationRow(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val bookId: String,
    val page: Int,
    val payload: String,
)

/** Text the reader marked in an EPUB. [progress] orders a book's highlights from front to back. */
@Entity(
    tableName = "epub_highlights",
    primaryKeys = ["bookId", "id"],
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class EpubHighlightRow(
    val bookId: String,
    val id: String,
    val locator: String,
    val progress: Float,
    val text: String,
    val color: String,
    val note: String?,
    val chapter: String?,
    val createdAt: Long,
)

@Dao
internal interface EpubHighlightDao {
    @Upsert
    suspend fun upsert(highlight: EpubHighlightRow)

    @Query("DELETE FROM epub_highlights WHERE bookId = :bookId AND id = :id")
    suspend fun delete(bookId: String, id: String)

    @Query("SELECT * FROM epub_highlights WHERE bookId = :bookId ORDER BY progress, createdAt")
    fun of(bookId: String): Flow<List<EpubHighlightRow>>

    // The lines drawn by hand in an EPUB are kept beside its highlights.

    @Upsert
    suspend fun upsertInk(ink: EpubInkRow)

    @Query("DELETE FROM epub_ink WHERE bookId = :bookId AND id IN (:ids)")
    suspend fun deleteInk(bookId: String, ids: Set<String>)

    @Query("SELECT * FROM epub_ink WHERE bookId = :bookId ORDER BY createdAt, id")
    fun inkOf(bookId: String): Flow<List<EpubInkRow>>

    // The strokes drawn by hand in an EPUB, kept whole as a book with pages keeps them.

    @Upsert
    suspend fun upsertStrokes(strokes: List<EpubStrokeRow>)

    @Query("DELETE FROM epub_strokes WHERE bookId = :bookId AND id IN (:ids)")
    suspend fun deleteStrokes(bookId: String, ids: Set<String>)

    @Query("SELECT * FROM epub_strokes WHERE bookId = :bookId ORDER BY createdAt, id")
    fun strokesOf(bookId: String): Flow<List<EpubStrokeRow>>

    /**
     * In one step: the strokes [gone] are forgotten and the [fresh] ones kept. The lines of
     * before with the ids in [takenOver] are forgotten as lines, having become strokes.
     */
    @Transaction
    suspend fun changeStrokes(bookId: String, gone: Set<String>, fresh: List<EpubStrokeRow>, takenOver: Set<String>) {
        deleteStrokes(bookId, gone)
        upsertStrokes(fresh)
        deleteInk(bookId, takenOver)
    }
}

/**
 * A stroke the reader drew by hand in an EPUB, tied to a letter of its text: the letter, the
 * square measured from it that the stroke lies in, the stroke as a line of text, and how the text
 * was set when it was drawn, where that is known.
 */
@Entity(
    tableName = "epub_strokes",
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            childColumns = ["bookId"],
            parentColumns = ["id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    primaryKeys = ["bookId", "id"],
)
internal data class EpubStrokeRow(
    val bookId: String,
    val id: String,
    val createdAt: Long,
    val locator: String,
    val progress: Float,
    val frameLeft: Float,
    val frameTop: Float,
    val frameSide: Float,
    val stroke: String,
    val setSize: Int?,
    val setFont: String?,
    val setSpacing: String?,
)

/** A line the reader drew by hand in an EPUB, tied to a letter of its text. */
@Entity(
    tableName = "epub_ink",
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    primaryKeys = ["bookId", "id"],
)
internal data class EpubInkRow(
    val id: String,
    val bookId: String,
    val spots: String,
    val argb: Int,
    val width: Float,
    val seeThrough: Boolean,
    val locator: String,
    val progress: Float,
    val createdAt: Long,
)

/** One app-wide choice, kept as text under a name. */
@Entity(tableName = "settings")
internal data class SettingRow(
    @PrimaryKey val name: String,
    val value: String,
)

@Dao
internal interface SettingDao {
    @Upsert
    suspend fun upsert(setting: SettingRow)

    @Query("SELECT value FROM settings WHERE name = :name")
    fun valueOf(name: String): Flow<String?>
}

/** What a book's file was when it was added, as a short text that identical files share. */
@Entity(
    tableName = "book_fingerprints",
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class BookFingerprintRow(
    @PrimaryKey val bookId: String,
    val fingerprint: String,
)

@Dao
internal interface BookFingerprintDao {
    @Upsert
    suspend fun upsert(row: BookFingerprintRow)

    @Query("SELECT fingerprint FROM book_fingerprints WHERE bookId = :bookId")
    suspend fun of(bookId: String): String?
}

/** A folder. [parentId] is the folder it is inside, or null at the top; it goes when its parent does. */
@Entity(
    tableName = "folders",
    foreignKeys = [
        ForeignKey(
            entity = FolderRow::class,
            parentColumns = ["id"],
            childColumns = ["parentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("parentId")],
)
internal data class FolderRow(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val parentId: String? = null,
)

/** The one folder a book is in. A book in no folder has no row; the row goes when its book or its folder does. */
@Entity(
    tableName = "book_folders",
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = FolderRow::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("folderId")],
)
internal data class BookFolderRow(
    @PrimaryKey val bookId: String,
    val folderId: String,
)

@Dao
internal interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY createdAt, id")
    fun folders(): Flow<List<FolderRow>>

    @Query("SELECT * FROM book_folders")
    fun places(): Flow<List<BookFolderRow>>

    @Upsert
    suspend fun upsert(folder: FolderRow)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun delete(id: String)

    @Upsert
    suspend fun put(places: List<BookFolderRow>)

    @Query("DELETE FROM book_folders WHERE bookId IN (:bookIds)")
    suspend fun takeOut(bookIds: List<String>)
}

/** When a book was last opened. */
@Entity(
    tableName = "book_reads",
    foreignKeys = [
        ForeignKey(
            entity = BookRow::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class BookReadRow(
    @PrimaryKey val bookId: String,
    val lastReadAt: Long,
)

@Dao
internal interface BookDao {
    @Upsert
    suspend fun upsert(book: BookRow)

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun find(id: String): BookRow?

    /** Everything kept about the book is in tables that follow it out. */
    @Query("DELETE FROM books WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM books ORDER BY addedAt DESC")
    fun all(): Flow<List<BookRow>>

    @Upsert
    suspend fun upsert(read: BookReadRow)

    @Query("SELECT * FROM book_reads")
    fun reads(): Flow<List<BookReadRow>>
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
internal interface PendingAnnotationDao {
    @Query("SELECT * FROM pending_annotations WHERE bookId = :bookId ORDER BY id")
    suspend fun of(bookId: String): List<PendingAnnotationRow>

    @Query("DELETE FROM pending_annotations WHERE bookId = :bookId")
    suspend fun clear(bookId: String)

    /** The numbers the new rows were given, in the order of [rows]. */
    @Insert
    suspend fun add(rows: List<PendingAnnotationRow>): List<Long>

    @Query("DELETE FROM pending_annotations WHERE id IN (:ids)")
    suspend fun remove(ids: List<Long>)

    /** Takes some rows out and puts others in, in one step, so the list is never seen half changed. */
    @Transaction
    suspend fun change(removed: List<Long>, added: List<PendingAnnotationRow>): List<Long> {
        removed.chunked(MOST_IDS_AT_ONCE).forEach { remove(it) }
        return add(added)
    }

    /** The file's own annotations the reader of this book has erased. */
    @Query("SELECT * FROM hidden_file_annotations WHERE bookId = :bookId")
    suspend fun hiddenOf(bookId: String): List<HiddenFileAnnotationRow>

    @Query("DELETE FROM hidden_file_annotations WHERE bookId = :bookId")
    suspend fun clearHidden(bookId: String)

    @Insert
    suspend fun addHidden(rows: List<HiddenFileAnnotationRow>)

    @Transaction
    suspend fun replaceHidden(bookId: String, rows: List<HiddenFileAnnotationRow>) {
        clearHidden(bookId)
        addHidden(rows)
    }

    companion object {
        /** A query takes only so many values at once. */
        const val MOST_IDS_AT_ONCE = 500
    }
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
        PendingAnnotationRow::class,
        HiddenFileAnnotationRow::class,
        EpubHighlightRow::class,
        EpubInkRow::class,
        EpubStrokeRow::class,
        SettingRow::class,
        BookFingerprintRow::class,
        FolderRow::class,
        BookFolderRow::class,
        BookReadRow::class,
    ],
    version = 17,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13),
        AutoMigration(from = 13, to = 14),
        AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16),
        AutoMigration(from = 16, to = 17),
    ],
)
internal abstract class ReaderDatabase : RoomDatabase() {
    abstract fun books(): BookDao

    abstract fun readingPositions(): ReadingPositionDao

    abstract fun readingLayouts(): ReadingLayoutDao

    abstract fun epub(): EpubDao

    abstract fun bookmarks(): BookmarkDao

    abstract fun pendingAnnotations(): PendingAnnotationDao

    abstract fun epubHighlights(): EpubHighlightDao

    abstract fun settings(): SettingDao

    abstract fun bookFingerprints(): BookFingerprintDao

    abstract fun folders(): FolderDao
}
