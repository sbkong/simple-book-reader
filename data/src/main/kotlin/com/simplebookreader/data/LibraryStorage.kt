package com.simplebookreader.data

import android.content.Context
import androidx.room.Room
import com.simplebookreader.domain.annotation.AnnotationJournal
import com.simplebookreader.domain.annotation.EpubHighlights
import com.simplebookreader.domain.library.BookFiles
import com.simplebookreader.domain.library.Library
import com.simplebookreader.domain.library.OutsideFiles
import com.simplebookreader.domain.reading.Bookmarks
import com.simplebookreader.domain.reading.EpubLocations
import com.simplebookreader.domain.reading.ReadingLayouts
import com.simplebookreader.domain.reading.ReadingPositions
import com.simplebookreader.domain.reading.ThemeSettings
import com.simplebookreader.domain.reading.TypographySettings
import kotlinx.coroutines.Dispatchers
import java.io.Closeable

/** Everything the app keeps on the device: the library, reading positions and the book files. */
class LibraryStorage private constructor(
    private val database: ReaderDatabase,
    context: Context,
) : Closeable {
    val library: Library = RoomLibrary(database.books())
    val readingPositions: ReadingPositions = RoomReadingPositions(database.readingPositions())
    val readingLayouts: ReadingLayouts = RoomReadingLayouts(database.readingLayouts())
    val epubLocations: EpubLocations = RoomEpubLocations(database.epub())
    val typography: TypographySettings = RoomTypographySettings(database.epub())
    val bookmarks: Bookmarks = RoomBookmarks(database.bookmarks())
    val annotationJournal: AnnotationJournal = RoomAnnotationJournal(database.pendingAnnotations())
    val epubHighlights: EpubHighlights = RoomEpubHighlights(database.epubHighlights())
    val outside: OutsideFiles = AppOutsideFiles(context.contentResolver, Dispatchers.IO)
    val theme: ThemeSettings = RoomThemeSettings(database.settings())
    val files: BookFiles = AppBookFiles(context.filesDir.resolve("books"), context.contentResolver, Dispatchers.IO)

    override fun close() = database.close()

    companion object {
        fun onDevice(context: Context): LibraryStorage {
            val appContext = context.applicationContext
            val database = Room.databaseBuilder(appContext, ReaderDatabase::class.java, "reader.db").build()
            return LibraryStorage(database, appContext)
        }

        /** For tests: the library is forgotten when closed. Book files still go to real storage. */
        fun inMemory(context: Context): LibraryStorage {
            val appContext = context.applicationContext
            val database = Room.inMemoryDatabaseBuilder(appContext, ReaderDatabase::class.java).build()
            return LibraryStorage(database, appContext)
        }
    }
}
