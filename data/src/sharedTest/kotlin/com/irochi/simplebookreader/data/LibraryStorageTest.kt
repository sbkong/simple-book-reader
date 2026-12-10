package com.irochi.simplebookreader.data

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.HighlightColor
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.MarkerColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenColor
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.PenWidth
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.Folder
import com.irochi.simplebookreader.domain.library.FolderId
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.RememberedTabs
import com.irochi.simplebookreader.domain.library.Shelf
import com.irochi.simplebookreader.domain.library.StoredBookFile
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.ViewMode
import com.irochi.simplebookreader.domain.reading.Zoom
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val storage = LibraryStorage.inMemory(context)
    private val older = Book(BookId("a"), "Older", BookFormat.PDF, PageCount(10), addedAt = 100L)
    private val newer = Book(BookId("b"), "새 책", BookFormat.EPUB, PageCount(1), addedAt = 200L)

    @After
    fun tearDown() {
        storage.close()
        File(context.filesDir, "books").deleteRecursively()
    }

    @Test
    fun booksAreListedMostRecentlyAddedFirst() = runTest {
        storage.library.add(older)
        storage.library.add(newer)

        assertEquals(listOf(newer, older), storage.library.books().first())
    }

    @Test
    fun aBookIsFoundByItsIdAndAnUnknownIdFindsNothing() = runTest {
        storage.library.add(older)

        assertEquals(older, storage.library.find(BookId("a")))
        assertNull(storage.library.find(BookId("missing")))
    }

    @Test
    fun addingTheSameBookTwiceKeepsOneBook() = runTest {
        storage.library.add(older)
        storage.library.add(older.copy(title = "Renamed"))

        assertEquals(listOf(older.copy(title = "Renamed")), storage.library.books().first())
    }

    @Test
    fun theLastPageIsRememberedPerBookAndTheLatestWins() = runTest {
        storage.library.add(older)
        storage.library.add(newer)

        assertNull(storage.readingPositions.pageOf(older.id))
        storage.readingPositions.save(older.id, PageIndex(3))
        storage.readingPositions.save(older.id, PageIndex(7))

        assertEquals(PageIndex(7), storage.readingPositions.pageOf(older.id))
        assertNull(storage.readingPositions.pageOf(newer.id))
    }

    @Test
    fun everyLayoutIsRememberedPerBookAndTheLatestWins() = runTest {
        storage.library.add(older)
        storage.library.add(newer)
        val layouts = listOf(
            ReadingLayout(ViewMode.SinglePage, PageTurnDirection.LEFT_TO_RIGHT),
            ReadingLayout(ViewMode.Spread(coverAlone = true), PageTurnDirection.RIGHT_TO_LEFT),
            ReadingLayout(ViewMode.Spread(coverAlone = false), PageTurnDirection.LEFT_TO_RIGHT),
            ReadingLayout(ViewMode.SlidingSpread, PageTurnDirection.RIGHT_TO_LEFT),
            ReadingLayout(ViewMode.Continuous, PageTurnDirection.LEFT_TO_RIGHT),
            ReadingLayout(ViewMode.SinglePage, PageTurnDirection.LEFT_TO_RIGHT, cropMargins = true),
            ReadingLayout(ViewMode.SinglePage, PageTurnDirection.LEFT_TO_RIGHT, fit = PageFit.WIDTH),
            ReadingLayout(ViewMode.SinglePage, PageTurnDirection.LEFT_TO_RIGHT, lockedZoom = Zoom(2.5f, 120f, -40f)),
            ReadingLayout(ViewMode.SinglePage, PageTurnDirection.LEFT_TO_RIGHT, lockedZoom = null),
        )

        assertNull(storage.readingLayouts.layoutOf(older.id))
        layouts.forEach { layout ->
            storage.readingLayouts.save(older.id, layout)
            assertEquals(layout, storage.readingLayouts.layoutOf(older.id))
        }
        assertNull(storage.readingLayouts.layoutOf(newer.id))
    }

    @Test
    fun thePlaceInAnEpubIsRememberedPerBookAndTheLatestWins() = runTest {
        storage.library.add(older)
        storage.library.add(newer)

        assertNull(storage.epubLocations.locationOf(newer.id))
        storage.epubLocations.save(newer.id, EpubLocation("{\"href\":\"c1.xhtml\"}", 0.25f))
        storage.epubLocations.save(newer.id, EpubLocation("{\"href\":\"c2.xhtml\"}", 0.5f))

        assertEquals(EpubLocation("{\"href\":\"c2.xhtml\"}", 0.5f), storage.epubLocations.locationOf(newer.id))
        assertNull(storage.epubLocations.locationOf(older.id))
    }

    @Test
    fun theTextSettingStartsAtTheBooksOwnAndEveryChangeIsAnnounced() = runTest {
        assertEquals(EpubTypography.DEFAULT, storage.typography.typography().first())

        val chosen = EpubTypography(140, EpubFont.SERIF, LineSpacing.WIDE)
        storage.typography.save(chosen)
        assertEquals(chosen, storage.typography.typography().first())

        storage.typography.save(chosen.smaller())
        assertEquals(130, storage.typography.typography().first().fontSizePercent)
    }

    private fun onPage(number: Int, at: Long = 1L) =
        Bookmark(older.id, BookmarkPlace.Page(PageIndex.ofPageNumber(number)), at)

    @Test
    fun bookmarksAreKeptPerBookFromTheFrontOfTheBookToTheBack() = runTest {
        storage.library.add(older)
        storage.library.add(newer)
        val early = Bookmark(newer.id, BookmarkPlace.Epub(EpubLocation("{\"a\":1}", 0.2f)), 5L)
        val late = Bookmark(newer.id, BookmarkPlace.Epub(EpubLocation("{\"a\":2}", 0.8f)), 3L)

        storage.bookmarks.add(onPage(9))
        storage.bookmarks.add(onPage(2))
        storage.bookmarks.add(late)
        storage.bookmarks.add(early)

        assertEquals(listOf(onPage(2), onPage(9)), storage.bookmarks.of(older.id).first())
        assertEquals(listOf(early, late), storage.bookmarks.of(newer.id).first())
    }

    @Test
    fun aPlaceHasOneBookmarkAndRemovingItTwiceIsHarmless() = runTest {
        storage.library.add(older)

        storage.bookmarks.add(onPage(4, at = 1L))
        storage.bookmarks.add(onPage(4, at = 2L))
        assertEquals(listOf(onPage(4, at = 2L)), storage.bookmarks.of(older.id).first())

        storage.bookmarks.remove(onPage(4, at = 2L))
        storage.bookmarks.remove(onPage(4, at = 2L))
        assertEquals(emptyList<Bookmark>(), storage.bookmarks.of(older.id).first())
    }

    @Test
    fun annotationsWaitingToBeSavedAreKeptPerBookInTheOrderDrawnAndReplacedTogether() = runTest {
        storage.library.add(older)
        storage.library.add(newer)
        val line = PageAnnotation.Ink(
            PageIndex(3),
            Stroke(listOf(PagePoint(0.1f, 0.2f), PagePoint(0.4f, 0.2f)), InkColor(-65536), 0.004f, PenKind.PEN),
        )
        val note = PageAnnotation.Note(PageIndex(0), PagePoint(0.5f, 0.5f), "메모 | note")

        assertEquals(emptyList<PageAnnotation>(), storage.annotationJournal.waiting(older.id))
        storage.annotationJournal.replace(older.id, listOf(line, note))
        assertEquals(listOf(line, note), storage.annotationJournal.waiting(older.id))
        assertEquals(emptyList<PageAnnotation>(), storage.annotationJournal.waiting(newer.id))

        storage.annotationJournal.replace(older.id, listOf(note))
        assertEquals(listOf(note), storage.annotationJournal.waiting(older.id))
        storage.annotationJournal.replace(older.id, emptyList())
        assertEquals(emptyList<PageAnnotation>(), storage.annotationJournal.waiting(older.id))
    }

    @Test
    fun aPickedFileIsCopiedIntoTheLibraryAndTheOriginalIsLeftAlone() = runTest {
        val original = File(context.cacheDir, "picked.pdf").apply { writeText("original bytes") }
        val candidate = ImportCandidate("picked.pdf", Uri.fromFile(original).toString())

        val stored = storage.files.copyIn(candidate, BookId("a"), BookFormat.PDF)

        assertEquals("original bytes", File(checkNotNull(stored).path).readText())
        assertEquals(stored, storage.files.locate(BookId("a"), BookFormat.PDF))
        assertTrue(stored.path.endsWith(".pdf"))
        assertEquals("original bytes", original.readText())
    }

    @Test
    fun deletingACopyRemovesItAndDeletingAgainIsHarmless() = runTest {
        val original = File(context.cacheDir, "picked.pdf").apply { writeText("x") }
        val stored = storage.files.copyIn(
            ImportCandidate("picked.pdf", Uri.fromFile(original).toString()), BookId("a"), BookFormat.PDF,
        )

        storage.files.delete(BookId("a"))
        storage.files.delete(BookId("a"))

        assertFalse(File(checkNotNull(stored).path).exists())
    }

    @Test
    fun aBookIsCopiedOutToWhereTheReaderChoseAndAPlaceThatCannotBeWrittenIsReported() = runTest {
        val original = File(context.cacheDir, "picked.pdf").apply { writeText("the book") }
        storage.files.copyIn(ImportCandidate("picked.pdf", Uri.fromFile(original).toString()), BookId("a"), BookFormat.PDF)
        val chosen = File(context.cacheDir, "exported.pdf")

        assertTrue(storage.files.copyOut(BookId("a"), BookFormat.PDF, Uri.fromFile(chosen).toString()))
        assertEquals("the book", chosen.readText())

        val nowhere = Uri.fromFile(File(context.cacheDir, "no-such-folder/exported.pdf")).toString()
        assertFalse(storage.files.copyOut(BookId("a"), BookFormat.PDF, nowhere))
        assertFalse(storage.files.copyOut(BookId("missing"), BookFormat.PDF, Uri.fromFile(chosen).toString()))
    }

    @Test
    fun epubHighlightsAreKeptFrontToBackAndChangedOrRemovedById() = runTest {
        storage.library.add(newer)
        val late = EpubHighlight("late", EpubLocation("{\"l\":2}", 0.8f), "끝 무렵", HighlightColor.BLUE, "메모", "2장", 3L)
        val early = EpubHighlight("early", EpubLocation("{\"l\":1}", 0.1f), "first words", HighlightColor.PINK, null, null, 4L)

        storage.epubHighlights.add(newer.id, late)
        storage.epubHighlights.add(newer.id, early)
        assertEquals(listOf(early, late), storage.epubHighlights.of(newer.id).first())

        storage.epubHighlights.add(newer.id, early.copy(note = "added later", color = HighlightColor.GREEN))
        assertEquals("added later", storage.epubHighlights.of(newer.id).first().first().note)
        assertEquals(HighlightColor.GREEN, storage.epubHighlights.of(newer.id).first().first().color)

        storage.epubHighlights.remove(newer.id, "early")
        assertEquals(listOf(late), storage.epubHighlights.of(newer.id).first())
        assertTrue(storage.epubHighlights.of(older.id).first().isEmpty())
    }

    @Test
    fun aFileIsWrittenWhereTheReaderChoseAndReadBack() = runTest {
        val chosen = Uri.fromFile(File(context.cacheDir, "notes.annotation")).toString()

        assertTrue(storage.outside.write(chosen) { it.write("형광펜 notes".toByteArray()) })
        assertEquals("형광펜 notes", storage.outside.textOf(chosen))

        val nowhere = Uri.fromFile(File(context.cacheDir, "no-such-folder/notes.annotation")).toString()
        assertFalse(storage.outside.write(nowhere) { it.write(1) })
        assertNull(storage.outside.textOf(nowhere))
    }

    @Test
    fun theLookFollowsTheDeviceUntilTheReaderChoosesOneAndTheChoiceIsKept() = runTest {
        assertEquals(ReaderTheme.SYSTEM, storage.theme.theme().first())

        storage.theme.save(ReaderTheme.SEPIA)
        assertEquals(ReaderTheme.SEPIA, storage.theme.theme().first())

        storage.theme.save(ReaderTheme.DARK)
        assertEquals(ReaderTheme.DARK, storage.theme.theme().first())
    }

    @Test
    fun filesWithTheSameContentsShareAFingerprintAndItIsKeptPerBook() = runTest {
        val one = File(context.cacheDir, "one.pdf").apply { writeText("the same book") }
        val two = File(context.cacheDir, "two.pdf").apply { writeText("the same book") }
        val other = File(context.cacheDir, "other.pdf").apply { writeText("another book") }

        val print = storage.files.fingerprintOf(StoredBookFile(one.path))
        assertEquals(64, checkNotNull(print).length)
        assertEquals(print, storage.files.fingerprintOf(StoredBookFile(two.path)))
        assertFalse(print == storage.files.fingerprintOf(StoredBookFile(other.path)))
        assertNull(storage.files.fingerprintOf(StoredBookFile(File(context.cacheDir, "missing.pdf").path)))

        storage.library.add(older)
        assertNull(storage.fingerprints.of(older.id))
        storage.fingerprints.save(older.id, print)
        assertEquals(print, storage.fingerprints.of(older.id))
        assertNull(storage.fingerprints.of(newer.id))
    }

    @Test
    fun removingABookTakesEverythingKeptAboutItAndNothingOfAnotherBook() = runTest {
        storage.library.add(older)
        storage.library.add(newer)
        storage.readingPositions.save(older.id, PageIndex(4))
        storage.bookmarks.add(Bookmark(older.id, BookmarkPlace.Page(PageIndex(2)), 1L))
        storage.fingerprints.save(older.id, "print-of-older")
        storage.readingLayouts.save(older.id, ReadingLayout(ViewMode.Continuous, PageTurnDirection.LEFT_TO_RIGHT))
        storage.epubLocations.save(newer.id, EpubLocation("{}", 0.4f))
        storage.fingerprints.save(newer.id, "print-of-newer")

        storage.library.remove(older.id)
        storage.library.remove(BookId("never-there"))

        assertEquals(listOf(newer), storage.library.books().first())
        assertNull(storage.library.find(older.id))
        assertNull(storage.readingPositions.pageOf(older.id))
        assertNull(storage.readingLayouts.layoutOf(older.id))
        assertNull(storage.fingerprints.of(older.id))
        assertTrue(storage.bookmarks.of(older.id).first().isEmpty())
        assertEquals("print-of-newer", storage.fingerprints.of(newer.id))
        assertEquals(0.4f, checkNotNull(storage.epubLocations.locationOf(newer.id)).progress)
    }

    @Test
    fun foldersAreKeptOldestFirstAndBooksMoveBetweenThemAndOut() = runTest {
        storage.library.add(older)
        storage.library.add(newer)
        val study = Folder(FolderId("f1"), "공부", 1L)
        val novels = Folder(FolderId("f2"), "Novels", 2L)
        storage.folders.save(novels)
        storage.folders.save(study)
        assertEquals(listOf(study, novels), storage.folders.shelving().first().folders)

        storage.folders.move(setOf(older.id, newer.id), study.id)
        assertEquals(mapOf(older.id to study.id, newer.id to study.id), storage.folders.shelving().first().places)

        storage.folders.move(setOf(newer.id), novels.id)
        storage.folders.save(study.copy(name = "Study"))
        val arranged = storage.folders.shelving().first()
        assertEquals(mapOf(older.id to study.id, newer.id to novels.id), arranged.places)
        assertEquals("Study", arranged.folders.first().name)

        storage.folders.move(setOf(older.id), null)
        assertEquals(mapOf(newer.id to novels.id), storage.folders.shelving().first().places)
    }

    @Test
    fun removingAFolderKeepsItsBooksAndRemovingABookTakesItOutOfItsFolder() = runTest {
        storage.library.add(older)
        storage.library.add(newer)
        val study = Folder(FolderId("f1"), "Study", 1L)
        val novels = Folder(FolderId("f2"), "Novels", 2L)
        storage.folders.save(study)
        storage.folders.save(novels)
        storage.folders.move(setOf(older.id), study.id)
        storage.folders.move(setOf(newer.id), novels.id)

        storage.folders.remove(study.id)
        assertEquals(listOf(novels), storage.folders.shelving().first().folders)
        assertEquals(mapOf(newer.id to novels.id), storage.folders.shelving().first().places)
        assertEquals(2, storage.library.books().first().size)

        storage.library.remove(newer.id)
        assertTrue(storage.folders.shelving().first().places.isEmpty())
        assertEquals(listOf(novels), storage.folders.shelving().first().folders)
    }

    @Test
    fun aFolderInsideAnotherIsKeptWithItsParentAndGoesWhenTheParentDoesWhileBooksStay() = runTest {
        storage.library.add(older)
        storage.library.add(newer)
        val study = Folder(FolderId("f1"), "Study", 1L)
        val maths = Folder(FolderId("f2"), "Maths", 2L, parent = study.id)
        val algebra = Folder(FolderId("f3"), "Algebra", 3L, parent = maths.id)
        val novels = Folder(FolderId("f4"), "Novels", 4L)
        listOf(study, maths, algebra, novels).forEach { storage.folders.save(it) }
        storage.folders.move(setOf(older.id), algebra.id)
        storage.folders.move(setOf(newer.id), novels.id)

        assertEquals(listOf(study, maths, algebra, novels), storage.folders.shelving().first().folders)

        // A folder moved somewhere else keeps its books and the folders inside it.
        storage.folders.save(maths.copy(parent = novels.id))
        val moved = storage.folders.shelving().first()
        assertEquals(novels.id, moved.folders.first { it.id == maths.id }.parent)
        assertEquals(maths.id, moved.folders.first { it.id == algebra.id }.parent)
        assertEquals(algebra.id, moved.places[older.id])
        storage.folders.save(maths)

        storage.folders.remove(study.id)

        val left = storage.folders.shelving().first()
        assertEquals(listOf(novels), left.folders)
        assertEquals(mapOf(newer.id to novels.id), left.places)
        assertEquals(2, storage.library.books().first().size)
    }

    @Test
    fun whenEachBookWasLastOpenedIsKeptAndForgottenWithTheBook() = runTest {
        storage.library.add(older)
        storage.library.add(newer)
        assertTrue(storage.history.lastReads().first().isEmpty())

        storage.history.opened(older.id, 100L)
        storage.history.opened(newer.id, 200L)
        storage.history.opened(older.id, 300L)
        assertEquals(mapOf(older.id to 300L, newer.id to 200L), storage.history.lastReads().first())

        storage.library.remove(older.id)
        assertEquals(mapOf(newer.id to 200L), storage.history.lastReads().first())
    }

    @Test
    fun thePensAreAsAtFirstUntilTheReaderSetsThemAndTheChoiceIsKeptApartFromTheTheme() = runTest {
        assertEquals(Pens(), storage.pens.pens().first())

        val chosen = Pens(PenColor.RED, PenWidth.THICK, MarkerColor.GREEN, PenWidth.THIN)
        storage.pens.save(chosen)
        storage.theme.save(ReaderTheme.DARK)

        assertEquals(chosen, storage.pens.pens().first())
        assertEquals(ReaderTheme.DARK, storage.theme.theme().first())
    }

    @Test
    fun theToolLastInHandIsRememberedForTheBookItWasUsedInAndForNoOther() = runTest {
        assertNull(storage.lastTool.lastIn(BookId("b1")))

        storage.lastTool.keep(BookId("b1"), "HIGHLIGHTER")
        assertEquals("HIGHLIGHTER", storage.lastTool.lastIn(BookId("b1")))
        assertNull("another book starts afresh", storage.lastTool.lastIn(BookId("b2")))

        storage.lastTool.keep(BookId("b2"), "ERASER")
        assertNull("only the last book annotated is remembered", storage.lastTool.lastIn(BookId("b1")))
        assertEquals("ERASER", storage.lastTool.lastIn(BookId("b2")))
    }

    @Test
    fun theBarsAreShownUntilTheyArePutAwayAndThatIsKept() = runTest {
        assertEquals(true, storage.bars.shown().first())

        storage.bars.save(false)
        assertEquals(false, storage.bars.shown().first())

        storage.bars.save(true)
        assertEquals(true, storage.bars.shown().first())
    }

    @Test
    fun thePageTurnEffectIsKeptAndItIsTheDefaultAtFirst() = runTest {
        assertEquals(TurnEffect.DEFAULT, storage.turnEffect.effect().first())

        storage.turnEffect.save(TurnEffect.NONE)

        assertEquals(TurnEffect.NONE, storage.turnEffect.effect().first())
    }

    @Test
    fun aLibraryMadeForTestsKeepsItsFilesApartFromTheAppsOwnAndStartsEmptyEachTime() = runTest {
        val own = context.filesDir
        val book = storage.files.locate(BookId("b1"), BookFormat.PDF).path

        assertFalse("not among the app's own files: $book", book.startsWith(own.path))
        assertFalse(storage.coversFolder.path.startsWith(own.path))

        File(book).apply { parentFile?.mkdirs() }.writeText("left by a test")
        LibraryStorage.inMemory(context).close()
        assertFalse("the next library made for tests starts empty", File(book).exists())
    }

    @Test
    fun theShelfLookedAtIsRememberedAndItIsEveryBookAtFirst() = runTest {
        assertEquals(Shelf.Everything, storage.shelf.remembered())

        storage.shelf.remember(Shelf.InFolder(FolderId("study")))
        assertEquals(Shelf.InFolder(FolderId("study")), storage.shelf.remembered())

        storage.shelf.remember(Shelf.Everything)
        assertEquals(Shelf.Everything, storage.shelf.remembered())
    }

    @Test
    fun theOpenBooksAreRememberedAndNothingIsRememberedAtFirst() = runTest {
        assertEquals(RememberedTabs(), storage.tabs.remembered())

        val open = RememberedTabs(listOf(BookId("b1"), BookId("e1")), current = BookId("e1"))
        storage.tabs.remember(open)
        storage.theme.save(ReaderTheme.DARK)

        assertEquals(open, storage.tabs.remembered())

        storage.tabs.remember(RememberedTabs())
        assertEquals(RememberedTabs(), storage.tabs.remembered())
        assertEquals(ReaderTheme.DARK, storage.theme.theme().first())
    }

    @Test
    fun aPickedFileThatCannotBeReadIsNotCopied() = runTest {
        val missing = Uri.fromFile(File(context.cacheDir, "never-existed.pdf")).toString()

        assertNull(storage.files.copyIn(ImportCandidate("never-existed.pdf", missing), BookId("a"), BookFormat.PDF))
        assertFalse(File(storage.files.locate(BookId("a"), BookFormat.PDF).path).exists())
    }
}
