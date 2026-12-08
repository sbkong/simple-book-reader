package com.irochi.simplebookreader.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** People already have libraries on their devices; updating the app must not lose them. */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), ReaderDatabase::class.java)

    @Test
    fun aLibraryFromTheFirstVersionKeepsItsBooksAndPagesAndGainsLayouts() {
        helper.createDatabase(NAME, 1).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO reading_positions (bookId, page) VALUES ('b1', 7)")
        }

        helper.runMigrationsAndValidate(NAME, 2, true).use { migrated ->
            migrated.query("SELECT title, page FROM books JOIN reading_positions ON bookId = id").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("Kept", rows.getString(0))
                assertEquals(7, rows.getInt(1))
            }
            migrated.query("SELECT COUNT(*) FROM reading_layouts").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun layoutsChosenBeforeMarginCroppingExistedAreKeptWithCroppingOff() {
        helper.createDatabase(NAME, 2).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO reading_layouts (bookId, mode, direction) VALUES ('b1', 'SPREAD', 'RIGHT_TO_LEFT')")
        }

        helper.runMigrationsAndValidate(NAME, 3, true).use { migrated ->
            migrated.query("SELECT mode, direction, cropMargins FROM reading_layouts").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("SPREAD", rows.getString(0))
                assertEquals("RIGHT_TO_LEFT", rows.getString(1))
                assertEquals(0, rows.getInt(2))
            }
        }
    }

    @Test
    fun layoutsChosenBeforeWidthFittingExistedAreKeptFittingTheWholePage() {
        helper.createDatabase(NAME, 3).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL(
                "INSERT INTO reading_layouts (bookId, mode, direction, cropMargins) VALUES ('b1', 'SPREAD', 'LEFT_TO_RIGHT', 1)",
            )
        }

        helper.runMigrationsAndValidate(NAME, 4, true).use { migrated ->
            migrated.query("SELECT mode, cropMargins, fit FROM reading_layouts").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("SPREAD", rows.getString(0))
                assertEquals(1, rows.getInt(1))
                assertEquals("WHOLE_PAGE", rows.getString(2))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeEpubKeepsEverythingAndGainsEpubTables() {
        helper.createDatabase(NAME, 4).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO reading_positions (bookId, page) VALUES ('b1', 7)")
        }

        helper.runMigrationsAndValidate(NAME, 5, true).use { migrated ->
            migrated.query("SELECT page FROM reading_positions WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals(7, rows.getInt(0))
            }
            migrated.query("SELECT (SELECT COUNT(*) FROM epub_locations) + (SELECT COUNT(*) FROM epub_typography)").use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeBookmarksKeepsEverythingAndGainsTheBookmarkTable() {
        helper.createDatabase(NAME, 5).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'EPUB', 10, 5)")
            old.execSQL("INSERT INTO epub_locations (bookId, locator, progress) VALUES ('b1', '{}', 0.5)")
        }

        helper.runMigrationsAndValidate(NAME, 6, true).use { migrated ->
            migrated.query("SELECT progress FROM epub_locations WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals(0.5f, rows.getFloat(0), 0.001f)
            }
            migrated.query("SELECT COUNT(*) FROM bookmarks").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeAnnotationsKeepsItsBookmarksAndGainsTheWaitingList() {
        helper.createDatabase(NAME, 6).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL(
                "INSERT INTO bookmarks (bookId, place, position, locator, createdAt) VALUES ('b1', 'p:3', 3, NULL, 9)",
            )
        }

        helper.runMigrationsAndValidate(NAME, 7, true).use { migrated ->
            migrated.query("SELECT place FROM bookmarks WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("p:3", rows.getString(0))
            }
            migrated.query("SELECT COUNT(*) FROM pending_annotations").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeEpubHighlightsKeepsItsBooksAndGainsTheHighlightTable() {
        helper.createDatabase(NAME, 7).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'EPUB', 1, 5)")
        }

        helper.runMigrationsAndValidate(NAME, 8, true).use { migrated ->
            migrated.query("SELECT title FROM books WHERE id = 'b1'").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("Kept", rows.getString(0))
            }
            migrated.query("SELECT COUNT(*) FROM epub_highlights").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeThemesKeepsItsHighlightsAndGainsTheSettingsTable() {
        helper.createDatabase(NAME, 8).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'EPUB', 1, 5)")
            old.execSQL(
                "INSERT INTO epub_highlights (bookId, id, locator, progress, text, color, note, chapter, createdAt) " +
                    "VALUES ('b1', 'h1', '{}', 0.5, 'kept words', 'yellow', NULL, NULL, 9)",
            )
        }

        helper.runMigrationsAndValidate(NAME, 9, true).use { migrated ->
            migrated.query("SELECT text FROM epub_highlights WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("kept words", rows.getString(0))
            }
            migrated.query("SELECT COUNT(*) FROM settings").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeFingerprintsKeepsItsBooksAndGainsTheFingerprintTable() {
        helper.createDatabase(NAME, 9).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO settings (name, value) VALUES ('theme', 'SEPIA')")
        }

        helper.runMigrationsAndValidate(NAME, 10, true).use { migrated ->
            migrated.query("SELECT value FROM settings WHERE name = 'theme'").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("SEPIA", rows.getString(0))
            }
            migrated.query("SELECT COUNT(*) FROM book_fingerprints").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeFoldersKeepsItsBooksAndFingerprintsAndGainsTheFolderTables() {
        helper.createDatabase(NAME, 10).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO book_fingerprints (bookId, fingerprint) VALUES ('b1', 'print')")
        }

        helper.runMigrationsAndValidate(NAME, 11, true).use { migrated ->
            migrated.query("SELECT fingerprint FROM book_fingerprints WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("print", rows.getString(0))
            }
            migrated.query("SELECT (SELECT COUNT(*) FROM folders) + (SELECT COUNT(*) FROM book_folders)").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun foldersMadeBeforeFoldersCouldNestStayAtTheTopWithTheirBooks() {
        helper.createDatabase(NAME, 11).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO folders (id, name, createdAt) VALUES ('f1', 'Study', 7)")
            old.execSQL("INSERT INTO book_folders (bookId, folderId) VALUES ('b1', 'f1')")
        }

        helper.runMigrationsAndValidate(NAME, 12, true).use { migrated ->
            migrated.query("SELECT name, parentId FROM folders WHERE id = 'f1'").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("Study", rows.getString(0))
                assertTrue(rows.isNull(1))
            }
            migrated.query("SELECT folderId FROM book_folders WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("f1", rows.getString(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeReadingHistoryKeepsItsFoldersAndStartsWithNoHistory() {
        helper.createDatabase(NAME, 12).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO folders (id, name, createdAt, parentId) VALUES ('f1', 'Study', 7, NULL)")
            old.execSQL("INSERT INTO folders (id, name, createdAt, parentId) VALUES ('f2', 'Maths', 8, 'f1')")
        }

        helper.runMigrationsAndValidate(NAME, 13, true).use { migrated ->
            migrated.query("SELECT parentId FROM folders WHERE id = 'f2'").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("f1", rows.getString(0))
            }
            migrated.query("SELECT COUNT(*) FROM book_reads").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    private companion object {
        const val NAME = "migration-test.db"
    }
}
