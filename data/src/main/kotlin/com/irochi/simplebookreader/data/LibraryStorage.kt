package com.irochi.simplebookreader.data

import android.content.Context
import androidx.room.Room
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.EpubHighlights
import com.irochi.simplebookreader.domain.annotation.EpubInks
import com.irochi.simplebookreader.domain.annotation.TiedStrokes
import com.irochi.simplebookreader.domain.annotation.NoteUnsealer
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.ToolMemory
import com.irochi.simplebookreader.domain.library.BookFiles
import com.irochi.simplebookreader.domain.library.BookFingerprints
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.Folders
import com.irochi.simplebookreader.domain.library.Library
import com.irochi.simplebookreader.domain.library.OutsideFiles
import com.irochi.simplebookreader.domain.library.ReadingHistory
import com.irochi.simplebookreader.domain.library.ShelfMemory
import com.irochi.simplebookreader.domain.library.TabMemory
import com.irochi.simplebookreader.domain.reading.BarSettings
import com.irochi.simplebookreader.domain.reading.Bookmarks
import com.irochi.simplebookreader.domain.reading.EpubLocations
import com.irochi.simplebookreader.domain.reading.ReadingLayouts
import com.irochi.simplebookreader.domain.reading.ReadingPositions
import com.irochi.simplebookreader.domain.reading.ThemeSettings
import com.irochi.simplebookreader.domain.reading.PanelPlacesKept
import com.irochi.simplebookreader.domain.reading.LayoutDefault
import com.irochi.simplebookreader.domain.reading.QuickSettingsKept
import com.irochi.simplebookreader.domain.reading.TurnEffectSettings
import com.irochi.simplebookreader.domain.reading.TypographySettings
import java.io.Closeable
import java.io.File
import kotlinx.coroutines.Dispatchers

/** Everything the app keeps on the device: the library, reading positions and the book files. */
class LibraryStorage private constructor(
    private val database: ReaderDatabase,
    context: Context,
    /** The folder the library's files are kept under: the book copies and the cover pictures. */
    kept: File,
) : Closeable {
    /** Where the cover pictures are kept, next to the book copies. */
    val coversFolder: File = kept.resolve("covers")

    val library: Library = RoomLibrary(database.books())
    val readingPositions: ReadingPositions = RoomReadingPositions(database.readingPositions())
    val readingLayouts: ReadingLayouts = RoomReadingLayouts(database.readingLayouts())
    val epubLocations: EpubLocations = RoomEpubLocations(database.epub())
    val typography: TypographySettings = RoomTypographySettings(database.epub())
    val bookmarks: Bookmarks = RoomBookmarks(database.bookmarks())
    private val journalRows = JournalRows(database.pendingAnnotations())
    private val seals = NoteSeals()

    /** Where the annotations of the books that open without a password are kept. */
    val annotationJournal: AnnotationJournal = RoomAnnotationJournal(journalRows)

    /**
     * Where one book's annotations are kept. A book that keeps its [password] has them written so
     * that they cannot be read without it; with the wrong password they are not there.
     */
    fun journalOf(book: BookId, password: String?): AnnotationJournal =
        if (password == null) annotationJournal else RoomAnnotationJournal(journalRows, seals.of(book.value, password))

    /** For a book whose protection is being taken off: its annotations no longer need the password either. */
    val noteUnsealer = NoteUnsealer { book, password ->
        RoomAnnotationJournal(journalRows, seals.of(book.value, password)).moveTo(book, to = null)
    }

    /** Where a copy being exported is put together before it is handed over. */
    val exportsFolder: File = context.cacheDir.resolve("exports")
    val epubHighlights: EpubHighlights = RoomEpubHighlights(database.epubHighlights())
    val epubInks: EpubInks = RoomEpubInks(database.epubHighlights())
    val tiedStrokes: TiedStrokes = RoomTiedStrokes(database.epubHighlights())
    val outside: OutsideFiles = AppOutsideFiles(context.contentResolver, Dispatchers.IO)
    val fingerprints: BookFingerprints = RoomBookFingerprints(database.bookFingerprints())
    val folders: Folders = RoomFolders(database.folders())
    val history: ReadingHistory = RoomReadingHistory(database.books())
    val pens: PenSettings = RoomPenSettings(database.settings())
    val lastTool: ToolMemory = RoomToolMemory(database.settings())
    val theme: ThemeSettings = RoomThemeSettings(database.settings())
    val bars: BarSettings = RoomBarSettings(database.settings())
    val turnEffect: TurnEffectSettings = RoomTurnEffectSettings(database.settings())
    val quick: QuickSettingsKept = RoomQuickSettings(database.settings())
    val panelPlaces: PanelPlacesKept = RoomPanelPlaces(database.settings())
    val layoutDefault: LayoutDefault = RoomLayoutDefault(database.settings())
    val tabs: TabMemory = RoomTabMemory(database.settings())
    val shelf: ShelfMemory = RoomShelfMemory(database.settings())
    val files: BookFiles = AppBookFiles(kept.resolve("books"), context.contentResolver, Dispatchers.IO)

    override fun close() = database.close()

    companion object {
        fun onDevice(context: Context): LibraryStorage {
            val appContext = context.applicationContext
            val database = Room.databaseBuilder(appContext, ReaderDatabase::class.java, "reader.db").build()
            return LibraryStorage(database, appContext, appContext.filesDir)
        }

        /**
         * For tests: the library is forgotten when closed. Its files are kept apart from the app's
         * own and cleared each time, so that running tests on a device with a real library leaves
         * nothing behind in it.
         */
        fun inMemory(context: Context): LibraryStorage {
            val appContext = context.applicationContext
            val database = Room.inMemoryDatabaseBuilder(appContext, ReaderDatabase::class.java).build()
            val apart = appContext.cacheDir.resolve("library-for-tests").apply { deleteRecursively() }
            return LibraryStorage(database, appContext, apart)
        }
    }
}
