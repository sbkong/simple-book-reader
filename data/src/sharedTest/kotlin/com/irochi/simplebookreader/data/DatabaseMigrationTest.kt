package com.irochi.simplebookreader.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** People already have libraries on their devices; updating the app must not lose them. */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    /** A fresh file each time: one left by an earlier run would be taken for the old library. */
    private val file: File = instrumentation.targetContext.getDatabasePath(NAME).apply {
        parentFile?.mkdirs()
        delete()
    }

    // Opened through the plain driver: Room's other helper compares database paths in a way that
    // fails on Windows, where these tests run too.
    @get:Rule
    val helper = MigrationTestHelper(instrumentation, file, AndroidSQLiteDriver(), ReaderDatabase::class)

    @Test
    fun aLibraryFromTheFirstVersionKeepsItsBooksAndPagesAndGainsLayouts() {
        helper.createDatabase(1).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO reading_positions (bookId, page) VALUES ('b1', 7)")
        }

        helper.runMigrationsAndValidate(2).use { migrated ->
            migrated.prepare("SELECT title, page FROM books JOIN reading_positions ON bookId = id").use { rows ->
                assertTrue(rows.step())
                assertEquals("Kept", rows.getText(0))
                assertEquals(7, rows.getInt(1))
            }
            migrated.prepare("SELECT COUNT(*) FROM reading_layouts").use { rows ->
                assertTrue(rows.step())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun layoutsChosenBeforeMarginCroppingExistedAreKeptWithCroppingOff() {
        helper.createDatabase(2).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO reading_layouts (bookId, mode, direction) VALUES ('b1', 'SPREAD', 'RIGHT_TO_LEFT')")
        }

        helper.runMigrationsAndValidate(3).use { migrated ->
            migrated.prepare("SELECT mode, direction, cropMargins FROM reading_layouts").use { rows ->
                assertTrue(rows.step())
                assertEquals("SPREAD", rows.getText(0))
                assertEquals("RIGHT_TO_LEFT", rows.getText(1))
                assertEquals(0, rows.getInt(2))
            }
        }
    }

    @Test
    fun layoutsChosenBeforeWidthFittingExistedAreKeptFittingTheWholePage() {
        helper.createDatabase(3).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL(
                "INSERT INTO reading_layouts (bookId, mode, direction, cropMargins) VALUES ('b1', 'SPREAD', 'LEFT_TO_RIGHT', 1)",
            )
        }

        helper.runMigrationsAndValidate(4).use { migrated ->
            migrated.prepare("SELECT mode, cropMargins, fit FROM reading_layouts").use { rows ->
                assertTrue(rows.step())
                assertEquals("SPREAD", rows.getText(0))
                assertEquals(1, rows.getInt(1))
                assertEquals("WHOLE_PAGE", rows.getText(2))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeEpubKeepsEverythingAndGainsEpubTables() {
        helper.createDatabase(4).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO reading_positions (bookId, page) VALUES ('b1', 7)")
        }

        helper.runMigrationsAndValidate(5).use { migrated ->
            migrated.prepare("SELECT page FROM reading_positions WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.step())
                assertEquals(7, rows.getInt(0))
            }
            migrated.prepare("SELECT (SELECT COUNT(*) FROM epub_locations) + (SELECT COUNT(*) FROM epub_typography)").use {
                assertTrue(it.step())
                assertEquals(0, it.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeBookmarksKeepsEverythingAndGainsTheBookmarkTable() {
        helper.createDatabase(5).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'EPUB', 10, 5)")
            old.execSQL("INSERT INTO epub_locations (bookId, locator, progress) VALUES ('b1', '{}', 0.5)")
        }

        helper.runMigrationsAndValidate(6).use { migrated ->
            migrated.prepare("SELECT progress FROM epub_locations WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.step())
                assertEquals(0.5f, rows.getFloat(0), 0.001f)
            }
            migrated.prepare("SELECT COUNT(*) FROM bookmarks").use { rows ->
                assertTrue(rows.step())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeAnnotationsKeepsItsBookmarksAndGainsTheWaitingList() {
        helper.createDatabase(6).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL(
                "INSERT INTO bookmarks (bookId, place, position, locator, createdAt) VALUES ('b1', 'p:3', 3, NULL, 9)",
            )
        }

        helper.runMigrationsAndValidate(7).use { migrated ->
            migrated.prepare("SELECT place FROM bookmarks WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.step())
                assertEquals("p:3", rows.getText(0))
            }
            migrated.prepare("SELECT COUNT(*) FROM pending_annotations").use { rows ->
                assertTrue(rows.step())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeEpubHighlightsKeepsItsBooksAndGainsTheHighlightTable() {
        helper.createDatabase(7).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'EPUB', 1, 5)")
        }

        helper.runMigrationsAndValidate(8).use { migrated ->
            migrated.prepare("SELECT title FROM books WHERE id = 'b1'").use { rows ->
                assertTrue(rows.step())
                assertEquals("Kept", rows.getText(0))
            }
            migrated.prepare("SELECT COUNT(*) FROM epub_highlights").use { rows ->
                assertTrue(rows.step())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeThemesKeepsItsHighlightsAndGainsTheSettingsTable() {
        helper.createDatabase(8).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'EPUB', 1, 5)")
            old.execSQL(
                "INSERT INTO epub_highlights (bookId, id, locator, progress, text, color, note, chapter, createdAt) " +
                    "VALUES ('b1', 'h1', '{}', 0.5, 'kept words', 'yellow', NULL, NULL, 9)",
            )
        }

        helper.runMigrationsAndValidate(9).use { migrated ->
            migrated.prepare("SELECT text FROM epub_highlights WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.step())
                assertEquals("kept words", rows.getText(0))
            }
            migrated.prepare("SELECT COUNT(*) FROM settings").use { rows ->
                assertTrue(rows.step())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeFingerprintsKeepsItsBooksAndGainsTheFingerprintTable() {
        helper.createDatabase(9).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO settings (name, value) VALUES ('theme', 'SEPIA')")
        }

        helper.runMigrationsAndValidate(10).use { migrated ->
            migrated.prepare("SELECT value FROM settings WHERE name = 'theme'").use { rows ->
                assertTrue(rows.step())
                assertEquals("SEPIA", rows.getText(0))
            }
            migrated.prepare("SELECT COUNT(*) FROM book_fingerprints").use { rows ->
                assertTrue(rows.step())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeFoldersKeepsItsBooksAndFingerprintsAndGainsTheFolderTables() {
        helper.createDatabase(10).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO book_fingerprints (bookId, fingerprint) VALUES ('b1', 'print')")
        }

        helper.runMigrationsAndValidate(11).use { migrated ->
            migrated.prepare("SELECT fingerprint FROM book_fingerprints WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.step())
                assertEquals("print", rows.getText(0))
            }
            migrated.prepare("SELECT (SELECT COUNT(*) FROM folders) + (SELECT COUNT(*) FROM book_folders)").use { rows ->
                assertTrue(rows.step())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun foldersMadeBeforeFoldersCouldNestStayAtTheTopWithTheirBooks() {
        helper.createDatabase(11).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO folders (id, name, createdAt) VALUES ('f1', 'Study', 7)")
            old.execSQL("INSERT INTO book_folders (bookId, folderId) VALUES ('b1', 'f1')")
        }

        helper.runMigrationsAndValidate(12).use { migrated ->
            migrated.prepare("SELECT name, parentId FROM folders WHERE id = 'f1'").use { rows ->
                assertTrue(rows.step())
                assertEquals("Study", rows.getText(0))
                assertTrue(rows.isNull(1))
            }
            migrated.prepare("SELECT folderId FROM book_folders WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.step())
                assertEquals("f1", rows.getText(0))
            }
        }
    }

    @Test
    fun layoutsChosenBeforeAZoomCouldBeLockedAreKeptWithNothingLocked() {
        helper.createDatabase(13).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL(
                "INSERT INTO reading_layouts (bookId, mode, direction, cropMargins, fit) " +
                    "VALUES ('b1', 'SPREAD', 'RIGHT_TO_LEFT', 1, 'WIDTH')",
            )
        }

        helper.runMigrationsAndValidate(14).use { migrated ->
            migrated.prepare("SELECT mode, cropMargins, fit, lockedScale, lockedPanX FROM reading_layouts").use { rows ->
                assertTrue(rows.step())
                assertEquals("SPREAD", rows.getText(0))
                assertEquals(1, rows.getInt(1))
                assertEquals("WIDTH", rows.getText(2))
                assertTrue("nothing is locked", rows.isNull(3) && rows.isNull(4))
            }
        }
    }

    @Test
    fun aLibraryFromBeforeReadingHistoryKeepsItsFoldersAndStartsWithNoHistory() {
        helper.createDatabase(12).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO folders (id, name, createdAt, parentId) VALUES ('f1', 'Study', 7, NULL)")
            old.execSQL("INSERT INTO folders (id, name, createdAt, parentId) VALUES ('f2', 'Maths', 8, 'f1')")
        }

        helper.runMigrationsAndValidate(13).use { migrated ->
            migrated.prepare("SELECT parentId FROM folders WHERE id = 'f2'").use { rows ->
                assertTrue(rows.step())
                assertEquals("f1", rows.getText(0))
            }
            migrated.prepare("SELECT COUNT(*) FROM book_reads").use { rows ->
                assertTrue(rows.step())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun annotationsFromBeforeTheyStayedInTheAppAreKeptAndNothingIsErasedYet() {
        helper.createDatabase(14).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('b1', 'Kept', 'PDF', 10, 5)")
            old.execSQL("INSERT INTO pending_annotations (bookId, page, payload) VALUES ('b1', 3, 'N|0.5,0.5|kept')")
        }

        helper.runMigrationsAndValidate(15).use { migrated ->
            migrated.prepare("SELECT page, payload FROM pending_annotations WHERE bookId = 'b1'").use { rows ->
                assertTrue(rows.step())
                assertEquals(3, rows.getInt(0))
                assertEquals("N|0.5,0.5|kept", rows.getText(1))
            }
            migrated.prepare("SELECT COUNT(*) FROM hidden_file_annotations").use { rows ->
                assertTrue(rows.step())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    @Test
    fun linesDrawnInAnEpubAreKeptWhereTheyWereWhenATableForWholeStrokesIsAdded() {
        helper.createDatabase(16).use { old ->
            old.execSQL("INSERT INTO books (id, title, format, pageCount, addedAt) VALUES ('e1', 'Kept', 'EPUB', 1, 5)")
            old.execSQL(
                "INSERT INTO epub_ink (id, bookId, spots, argb, width, seeThrough, locator, progress, createdAt) " +
                    "VALUES ('i1', 'e1', '0.00,0.00 1.50,-0.25', -15448065, 0.2, 0, '{}', 0.5, 9)",
            )
        }

        helper.runMigrationsAndValidate(17).use { migrated ->
            migrated.prepare("SELECT spots, createdAt FROM epub_ink WHERE bookId = 'e1'").use { rows ->
                assertTrue(rows.step())
                assertEquals("0.00,0.00 1.50,-0.25", rows.getText(0))
                assertEquals(9, rows.getInt(1))
            }
            migrated.prepare("SELECT COUNT(*) FROM epub_strokes").use { rows ->
                assertTrue(rows.step())
                assertEquals(0, rows.getInt(0))
            }
        }
    }

    private companion object {
        const val NAME = "migration-test.db"
    }
}
