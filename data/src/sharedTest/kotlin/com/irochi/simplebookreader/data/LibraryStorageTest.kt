package com.irochi.simplebookreader.data

import com.irochi.simplebookreader.domain.reading.BarStrengths
import com.irochi.simplebookreader.domain.reading.BarStrength
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.EpubInk
import com.irochi.simplebookreader.domain.annotation.InkFrame
import com.irochi.simplebookreader.domain.annotation.TiedStroke
import com.irochi.simplebookreader.domain.annotation.asTiedStroke
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.HighlightColor
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.InkSpot
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.Arrangement
import com.irochi.simplebookreader.domain.library.BEFORE_PAGE_EDIT
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.BookOrder
import com.irochi.simplebookreader.domain.library.Folder
import com.irochi.simplebookreader.domain.library.FolderId
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.RememberedTabs
import com.irochi.simplebookreader.domain.library.Shelf
import com.irochi.simplebookreader.domain.library.ShelfLook
import com.irochi.simplebookreader.domain.library.StoredBookFile
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.reading.PanelPlaces
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.PanelPlace
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.QuickItem
import com.irochi.simplebookreader.domain.reading.QuickSettings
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

    private val line = PageAnnotation.Ink(
        PageIndex(3),
        Stroke(listOf(PagePoint(0.1f, 0.2f), PagePoint(0.4f, 0.2f)), InkColor(-65536), 0.004f, PenKind.PEN),
    )
    private val note = PageAnnotation.Note(PageIndex(0), PagePoint(0.5f, 0.5f), "메모 | note")
    private val other = PageAnnotation.Note(PageIndex(1), PagePoint(0.2f, 0.2f), "other")

    @Test
    fun whatTheReaderDrewIsKeptPerBookInTheOrderDrawnAndReplacedTogether() = runTest {
        storage.library.add(older)
        storage.library.add(newer)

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
    fun manyChangesOneAfterAnotherLeaveExactlyWhatWasLastAskedFor() = runTest {
        storage.library.add(older)
        storage.library.add(newer)
        val journal = storage.annotationJournal

        journal.replace(older.id, listOf(line))
        journal.replace(older.id, listOf(line, note))
        journal.replace(newer.id, listOf(other))
        journal.replace(older.id, listOf(line, note, line))
        assertEquals("the same line drawn twice is kept twice", listOf(line, note, line), journal.waiting(older.id))

        journal.replace(older.id, listOf(note, line))
        journal.replace(older.id, listOf(note, line, other))
        assertEquals(listOf(note, line, other), journal.waiting(older.id))
        assertEquals(listOf(other), journal.waiting(newer.id))
    }

    @Test
    fun whatWasReadBackCanBeChangedFurtherWithoutLosingAnything() = runTest {
        storage.library.add(older)
        storage.annotationJournal.replace(older.id, listOf(line, note))

        val read = storage.annotationJournal.waiting(older.id)
        storage.annotationJournal.replace(older.id, read + other)
        storage.annotationJournal.replace(older.id, read.drop(1) + other)

        assertEquals(listOf(note, other), storage.annotationJournal.waiting(older.id))
    }

    @Test
    fun theFilesOwnAnnotationsTheReaderErasedAreRememberedPerBookAndGoWithTheBook() = runTest {
        storage.library.add(older)
        storage.library.add(newer)
        val marks = setOf(FileMark(PageIndex(0), 2), FileMark(PageIndex(4), 0))

        assertEquals(emptySet<FileMark>(), storage.annotationJournal.hidden(older.id))
        storage.annotationJournal.hide(older.id, marks)
        assertEquals(marks, storage.annotationJournal.hidden(older.id))
        assertEquals(emptySet<FileMark>(), storage.annotationJournal.hidden(newer.id))

        storage.annotationJournal.hide(older.id, marks + FileMark(PageIndex(4), 1))
        assertEquals(3, storage.annotationJournal.hidden(older.id).size)

        storage.library.remove(older.id)
        assertEquals(emptySet<FileMark>(), storage.annotationJournal.hidden(older.id))
        assertEquals(emptyList<PageAnnotation>(), storage.annotationJournal.waiting(older.id))
    }

    @Test
    fun aProtectedBooksAnnotationsCannotBeReadWithoutItsPassword() = runTest {
        storage.library.add(older)
        storage.journalOf(older.id, "secret").replace(older.id, listOf(line, note))

        assertEquals(listOf(line, note), storage.journalOf(older.id, "secret").waiting(older.id))
        assertEquals(emptyList<PageAnnotation>(), storage.journalOf(older.id, "guess").waiting(older.id))
        assertEquals(emptyList<PageAnnotation>(), storage.journalOf(older.id, null).waiting(older.id))
    }

    @Test
    fun whoeverCannotReadAProtectedBooksAnnotationsDoesNotDestroyThemEither() = runTest {
        storage.library.add(older)
        storage.journalOf(older.id, "secret").replace(older.id, listOf(line, note))

        storage.noteUnsealer.unseal(older.id, "guess")
        storage.journalOf(older.id, null).replace(older.id, emptyList())
        storage.journalOf(older.id, "guess").replace(older.id, emptyList())

        assertEquals(emptyList<PageAnnotation>(), storage.annotationJournal.waiting(older.id))
        assertEquals(listOf(line, note), storage.journalOf(older.id, "secret").waiting(older.id))
    }

    @Test
    fun whenABooksProtectionIsTakenOffItsAnnotationsAreReadWithoutThePasswordInTheSameOrder() = runTest {
        storage.library.add(older)
        storage.journalOf(older.id, "secret").replace(older.id, listOf(line, note, other))

        storage.noteUnsealer.unseal(older.id, "secret")

        assertEquals(listOf(line, note, other), storage.journalOf(older.id, null).waiting(older.id))
        storage.noteUnsealer.unseal(older.id, "secret")
        val again = storage.annotationJournal.waiting(older.id)
        assertEquals("doing it again changes nothing", listOf(line, note, other), again)
    }

    @Test
    fun annotationsLeftOpenInAProtectedBookAreSealedWhenItIsNextOpened() = runTest {
        // The app was cut short after the annotations were freed and before the file was.
        storage.library.add(older)
        storage.annotationJournal.replace(older.id, listOf(line, note))

        val sealed = storage.journalOf(older.id, "secret")
        assertEquals(listOf(line, note), sealed.waiting(older.id))
        sealed.replace(older.id, listOf(line, note, other))

        assertEquals(emptyList<PageAnnotation>(), storage.annotationJournal.waiting(older.id))
        assertEquals(listOf(line, note, other), storage.journalOf(older.id, "secret").waiting(older.id))
    }

    @Test
    fun sealedTextShowsNothingOfWhatItHoldsAndOpensOnlyWithTheSamePasswordForTheSameBook() {
        val seal = NoteSeal("secret", "notes:a", rounds = 1_000)
        val sealed = seal.seal("N|0.5,0.5|메모 words")

        assertTrue(NoteSeal.isSealed(sealed))
        assertFalse(NoteSeal.isSealed("N|0.5,0.5|메모 words"))
        assertFalse(sealed.contains("words"))
        assertEquals("N|0.5,0.5|메모 words", seal.open(sealed))
        assertTrue("sealed anew each time", sealed != seal.seal("N|0.5,0.5|메모 words"))
        assertNull(NoteSeal("other", "notes:a", rounds = 1_000).open(sealed))
        assertNull(NoteSeal("secret", "notes:b", rounds = 1_000).open(sealed))
        assertNull(NoteSeal("secret", "notes:a", rounds = 999).open(sealed))
        assertNull("damaged", seal.open(sealed.dropLast(6) + "AAAAAA"))
        assertNull("cut short", seal.open("S|AAAA"))
        assertNull("not sealed text at all", seal.open("S|not base64 !!"))
    }

    @Test
    fun aSealIsMadeOnceForTheBookInHandAndAnewForAnotherBookOrPassword() {
        val seals = NoteSeals(rounds = 1_000)
        val first = seals.of("a", "secret")

        assertTrue(first === seals.of("a", "secret"))
        assertTrue(first !== seals.of("a", "other"))
        assertTrue(first !== seals.of("b", "secret"))
        assertNull(seals.of("b", "secret").open(first.seal("text")))
        assertEquals("text", seals.of("a", "secret").open(first.seal("text")))
    }

    @Test
    fun onlyWhatDiffersIsWrittenWhenTheJournalChanges() {
        fun text(name: String) = Written(0, name)
        val kept = listOf(Kept(1, text("a")), Kept(2, text("b")), Kept(3, text("a")))

        val same = changeFrom(kept, listOf(text("a"), text("b"), text("a")))
        assertEquals(emptyList<Long>(), same.gone)
        assertEquals(emptyList<Written>(), same.fresh)

        val oneMore = changeFrom(kept, listOf(text("a"), text("b"), text("a"), text("c"), text("a")))
        assertEquals(emptyList<Long>(), oneMore.gone)
        assertEquals(listOf(text("c"), text("a")), oneMore.fresh)

        val oneLess = changeFrom(kept, listOf(text("b"), text("a")))
        assertEquals("the rows that stay read in the order asked for", listOf(1L), oneLess.gone)
        assertEquals(emptyList<Written>(), oneLess.fresh)

        val moved = changeFrom(kept, listOf(text("a"), text("a"), text("b")))
        assertEquals(listOf(2L), moved.gone)
        assertEquals(listOf(text("b")), moved.fresh)

        val swapped = changeFrom(kept, listOf(text("d")))
        assertEquals(listOf(1L, 2L, 3L), swapped.gone)
        assertEquals(listOf(text("d")), swapped.fresh)

        assertEquals(listOf(Written(1, "a")), changeFrom(kept, listOf(Written(1, "a"))).fresh)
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
    fun theCopyKeptFromBeforeAPageEditGoesWithTheBook() = runTest {
        val original = File(context.cacheDir, "edited.pdf").apply { writeText("pages") }
        val picked = ImportCandidate("edited.pdf", Uri.fromFile(original).toString())
        val stored = checkNotNull(storage.files.copyIn(picked, BookId("edited"), BookFormat.PDF))
        val before = File(stored.path + BEFORE_PAGE_EDIT).apply { writeText("as it was") }

        storage.files.delete(BookId("edited"))

        assertFalse(File(stored.path).exists())
        assertFalse(before.exists())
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

        val chosen = Pens(penType = PenKind.BRUSH, penOnly = true).with(PenKind.BRUSH, Nib(InkColor(-65536), 70))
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
    fun whatFloatsOverThePageShowsInFullUntilStrengthsAreChosenAndEachIsKeptByItself() = runTest {
        assertEquals(BarStrengths(), storage.bars.strengths().first())

        storage.bars.saveStrengths(BarStrengths(above = BarStrength(25), below = BarStrength(60)))
        assertEquals(BarStrengths(BarStrength(25), BarStrength(60)), storage.bars.strengths().first())
        assertEquals("whether they are shown is another matter", true, storage.bars.shown().first())
    }

    @Test
    fun theAppLeavesTheDevicesOwnBarsAloneUntilFullScreenIsChosenAndThatIsKept() = runTest {
        assertEquals(false, storage.bars.fullScreen().first())

        storage.bars.saveFullScreen(true)
        assertEquals(true, storage.bars.fullScreen().first())
        assertEquals("the app's own bars are another matter", true, storage.bars.shown().first())

        storage.bars.saveFullScreen(false)
        assertEquals(false, storage.bars.fullScreen().first())
    }

    @Test
    fun thePageTurnEffectIsKeptAndItIsTheDefaultAtFirst() = runTest {
        assertEquals(TurnEffect.DEFAULT, storage.turnEffect.effect().first())

        storage.turnEffect.save(TurnEffect.NONE)

        assertEquals(TurnEffect.NONE, storage.turnEffect.effect().first())
    }

    @Test
    fun theMenuOfQuickSettingsIsKeptAndHoldsTheBooksLayoutAtFirst() = runTest {
        assertEquals(QuickSettings.LAYOUT, storage.quick.quick().first().chosen)

        val chosen = QuickSettings(setOf(QuickItem.THEME, QuickItem.PEN_ONLY))
        storage.quick.save(chosen)
        assertEquals(chosen, storage.quick.quick().first())

        storage.quick.save(QuickSettings(emptySet()))
        assertEquals("a menu emptied stays empty", emptySet<QuickItem>(), storage.quick.quick().first().chosen)
    }

    @Test
    fun whereThePanelsStandIsKeptAndIsAsItComesAtFirst() = runTest {
        assertEquals(PanelPlaces(), storage.panelPlaces.places().first())

        val arranged = PanelPlaces(PanelPlace(BoxSide.RIGHT, 300), PanelPlace(BoxSide.BOTTOM, 520))
        storage.panelPlaces.save(arranged)

        assertEquals(arranged, storage.panelPlaces.places().first())
    }

    @Test
    fun theLayoutForBooksWithNoneOfTheirOwnIsKeptAndThereIsNoneAtFirst() = runTest {
        assertNull(storage.layoutDefault.layout().first())

        val facing = ReadingLayout(ViewMode.Spread(coverAlone = true), PageTurnDirection.RIGHT_TO_LEFT, true, PageFit.WIDTH)
        storage.layoutDefault.save(facing)

        assertEquals(facing, storage.layoutDefault.layout().first())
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
    fun howTheLibraryIsArrangedIsRememberedAndItStartsWithTheNewestBookAsCovers() = runTest {
        assertEquals(Arrangement(BookOrder.ADDED, ShelfLook.GRID), storage.shelf.arrangement())

        storage.shelf.remember(Arrangement(BookOrder.TITLE, ShelfLook.LIST))
        assertEquals(Arrangement(BookOrder.TITLE, ShelfLook.LIST), storage.shelf.arrangement())
        assertEquals("the shelf looked at is another matter", Shelf.Everything, storage.shelf.remembered())
    }

    @Test
    fun linesDrawnInAnEpubAreKeptInTheOrderDrawnRemovedByIdAndGoWithTheirBook() = runTest {
        val novel = Book(BookId("ink-novel"), "Novel", BookFormat.EPUB, PageCount(1), 1L)
        storage.library.add(novel)
        fun line(id: String, at: Long) = EpubInk(
            id,
            EpubLocation("{\"href\":\"c1.xhtml\"}", 0.5f),
            listOf(InkSpot(0f, 0f), InkSpot(1.5f, -0.25f)),
            InkColor(0xFF1447FF.toInt()),
            width = 0.2f,
            seeThrough = id == "marker",
            createdAt = at,
        )

        storage.epubInks.add(novel.id, line("second", 20))
        storage.epubInks.add(novel.id, line("marker", 30))
        storage.epubInks.add(novel.id, line("first", 10))
        assertEquals(listOf(line("first", 10), line("second", 20), line("marker", 30)), storage.epubInks.of(novel.id).first())

        storage.epubInks.remove(novel.id, setOf("second", "never-there"))
        assertEquals(listOf("first", "marker"), storage.epubInks.of(novel.id).first().map { it.id })

        storage.library.remove(novel.id)
        assertEquals(emptyList<EpubInk>(), storage.epubInks.of(novel.id).first())
    }

    private val inNovel = EpubLocation("{\"href\":\"c1.xhtml\"}", 0.5f)

    /** A brush's stroke tied to a letter, pressed harder along the way, drawn with the text at 120%. */
    private fun tied(id: String, at: Long): TiedStroke {
        val points = listOf(PagePoint(0f, 0f), PagePoint(1f, 0.25f), PagePoint(0.5f, 1f))
        val stroke = Stroke(points, InkColor(0xFF1447FF.toInt()), 0.06f, PenKind.BRUSH, listOf(0.1f, 0.5f, 0.9f))
        val setAs = EpubTypography(120, EpubFont.SERIF, LineSpacing.WIDE)
        return TiedStroke(id, inNovel, InkFrame(2f, -0.5f, 5f), stroke, setAs, at)
    }

    @Test
    fun strokesDrawnInAnEpubAreKeptWholeInTheOrderDrawnChangedInOneStepAndGoWithTheirBook() = runTest {
        val novel = Book(BookId("stroke-novel"), "Novel", BookFormat.EPUB, PageCount(1), 1L)
        storage.library.add(novel)
        assertEquals(emptyList<TiedStroke>(), storage.tiedStrokes.of(novel.id).first())

        storage.tiedStrokes.change(novel.id, gone = emptySet(), fresh = listOf(tied("second", 20), tied("first", 10)))
        assertEquals(listOf(tied("first", 10), tied("second", 20)), storage.tiedStrokes.of(novel.id).first())

        // A stroke moved is one gone and one new, in the same step; one never there is not missed.
        val moved = tied("third", 30).copy(frame = InkFrame(4f, 1f, 5f), setAs = null)
        storage.tiedStrokes.change(novel.id, gone = setOf("first", "never-there"), fresh = listOf(moved))
        assertEquals(listOf(tied("second", 20), moved), storage.tiedStrokes.of(novel.id).first())

        storage.library.remove(novel.id)
        assertEquals(emptyList<TiedStroke>(), storage.tiedStrokes.of(novel.id).first())
    }

    @Test
    fun linesDrawnBeforeStrokesWereKeptWholeAreTakenOverAsStrokesAndAreLinesNoMore() = runTest {
        val novel = Book(BookId("old-ink-novel"), "Novel", BookFormat.EPUB, PageCount(1), 1L)
        storage.library.add(novel)
        val spots = listOf(InkSpot(2f, -0.5f), InkSpot(7f, -0.5f))
        val pen = EpubInk("pen", inNovel, spots, InkColor(0xFF1447FF.toInt()), 0.3f, seeThrough = false, createdAt = 10)
        val marker = pen.copy(id = "marker", seeThrough = true, createdAt = 20)
        storage.epubInks.add(novel.id, pen)
        storage.epubInks.add(novel.id, marker)
        storage.tiedStrokes.change(novel.id, emptySet(), listOf(tied("new", 30)))

        val strokes = storage.tiedStrokes.of(novel.id).first { it.size == 3 }

        assertEquals(listOf(pen.asTiedStroke(), marker.asTiedStroke(), tied("new", 30)), strokes)
        assertEquals(listOf(PenKind.BALLPOINT, PenKind.MARKER, PenKind.BRUSH), strokes.map { it.stroke.kind })
        assertEquals("they are kept in one place only", emptyList<EpubInk>(), storage.epubInks.of(novel.id).first())

        // A line drawn the old way while the strokes are being watched is taken over as well.
        val watched = storage.tiedStrokes.of(novel.id)
        storage.epubInks.add(novel.id, pen.copy(id = "late", createdAt = 40))
        assertEquals(listOf("pen", "marker", "new", "late"), watched.first { it.size == 4 }.map { it.id })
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
