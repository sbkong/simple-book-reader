package com.irochi.simplebookreader.app

import android.graphics.Bitmap
import android.view.View
import com.irochi.simplebookreader.app.epub.EpubFinding
import com.irochi.simplebookreader.app.epub.EpubSession
import com.irochi.simplebookreader.app.epub.EpubSharing
import com.irochi.simplebookreader.app.epub.InkPages
import com.irochi.simplebookreader.app.reader.PageSource
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.EpubHighlights
import com.irochi.simplebookreader.domain.annotation.EpubInk
import com.irochi.simplebookreader.domain.annotation.EpubInks
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.LettersNow
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import com.irochi.simplebookreader.domain.annotation.SharedBook
import com.irochi.simplebookreader.domain.annotation.SharedBookmark
import com.irochi.simplebookreader.domain.annotation.SharedHighlight
import com.irochi.simplebookreader.domain.annotation.SharedPassage
import com.irochi.simplebookreader.domain.annotation.TiedStroke
import com.irochi.simplebookreader.domain.annotation.TiedStrokes
import com.irochi.simplebookreader.domain.annotation.WordsOnScreen
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookCovers
import com.irochi.simplebookreader.domain.library.BookFiles
import com.irochi.simplebookreader.domain.library.BookFingerprints
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.Folder
import com.irochi.simplebookreader.domain.library.FolderId
import com.irochi.simplebookreader.domain.library.Folders
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.Library
import com.irochi.simplebookreader.domain.library.OutsideFiles
import com.irochi.simplebookreader.domain.library.ReadingHistory
import com.irochi.simplebookreader.domain.library.Shelving
import com.irochi.simplebookreader.domain.library.StoredBookFile
import com.irochi.simplebookreader.domain.library.StoredCover
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.Bookmarks
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubLocations
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.OpenPages
import com.irochi.simplebookreader.domain.reading.PageAsk
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ReadingLayouts
import com.irochi.simplebookreader.domain.reading.ReadingPositions
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TextRange
import com.irochi.simplebookreader.domain.reading.TocEntry
import com.irochi.simplebookreader.domain.reading.TypographySettings
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class InMemoryLibrary : Library {
    private val all = MutableStateFlow(emptyList<Book>())
    override suspend fun add(book: Book) {
        all.value = (all.value.filterNot { it.id == book.id } + book).sortedByDescending { it.addedAt }
    }

    override suspend fun find(id: BookId): Book? = all.value.firstOrNull { it.id == id }

    override suspend fun remove(id: BookId) {
        all.value = all.value.filterNot { it.id == id }
    }

    override fun books(): Flow<List<Book>> = all
}

class InMemoryReadingPositions : ReadingPositions {
    val pages = mutableMapOf<BookId, PageIndex>()
    override suspend fun pageOf(book: BookId): PageIndex? = pages[book]

    override suspend fun save(book: BookId, page: PageIndex) {
        pages[book] = page
    }
}

class InMemoryBookFiles(private val readable: Boolean = true) : BookFiles {
    override suspend fun copyIn(candidate: ImportCandidate, id: BookId, format: BookFormat): StoredBookFile? =
        (if (readable) locate(id, format) else null).also { remember(candidate, it) }

    /** Where books were copied out to. */
    val copiedOut = mutableListOf<String>()

    override suspend fun copyOut(id: BookId, format: BookFormat, target: String): Boolean {
        copiedOut += target
        return readable
    }

    override suspend fun delete(id: BookId) = Unit

    override fun locate(id: BookId, format: BookFormat) = StoredBookFile("/books/${id.value}.${format.extension}")

    /** What each copy was made from: two copies of the same picked file share a fingerprint. */
    private val madeFrom = mutableMapOf<String, String>()

    override suspend fun fingerprintOf(file: StoredBookFile): String? = madeFrom[file.path]

    fun remember(candidate: ImportCandidate, stored: StoredBookFile?) {
        if (stored != null) madeFrom[stored.path] = candidate.source
    }
}

class InMemoryFolders : Folders {
    val kept = MutableStateFlow(Shelving())

    override fun shelving(): Flow<Shelving> = kept

    override suspend fun save(folder: Folder) {
        val others = kept.value.folders.filterNot { it.id == folder.id }
        kept.value = kept.value.copy(folders = (others + folder).sortedBy { it.createdAt })
    }

    /** The folder goes with every folder inside it, as in the real storage. */
    override suspend fun remove(id: FolderId) {
        val now = kept.value
        val gone = mutableSetOf(id)
        var found = true
        while (found) found = now.folders.any { it.parent in gone && gone.add(it.id) }
        kept.value = Shelving(now.folders.filterNot { it.id in gone }, now.places.filterValues { it !in gone })
    }

    override suspend fun move(books: Set<BookId>, to: FolderId?) {
        val elsewhere = kept.value.places - books
        kept.value = kept.value.copy(places = if (to == null) elsewhere else elsewhere + books.associateWith { to })
    }
}

class InMemoryHistory : ReadingHistory {
    val reads = MutableStateFlow(emptyMap<BookId, Long>())

    override fun lastReads(): Flow<Map<BookId, Long>> = reads

    override suspend fun opened(book: BookId, at: Long) {
        reads.value = reads.value + (book to at)
    }
}

class InMemoryPens : PenSettings {
    val kept = MutableStateFlow(Pens())

    override fun pens(): Flow<Pens> = kept

    override suspend fun save(pens: Pens) {
        kept.value = pens
    }
}

class InMemoryFingerprints : BookFingerprints {
    private val saved = mutableMapOf<BookId, String>()
    override suspend fun of(book: BookId): String? = saved[book]

    override suspend fun save(book: BookId, fingerprint: String) {
        saved[book] = fingerprint
    }
}

class NoCovers : BookCovers {
    override suspend fun create(id: BookId, file: StoredBookFile, format: BookFormat) = false

    override suspend fun delete(id: BookId) = Unit

    override fun locate(id: BookId) = StoredCover("/covers/${id.value}.jpg")
}

/**
 * Pages that draw instantly as blank bitmaps, or not at all when [drawable] is false. A page is as
 * tall as the box it is asked to fit and [widthShare] of the box wide.
 */
class FakePages(
    private val drawable: Boolean = true,
    private val widthShare: Float = 1f,
    private val contents: List<TocEntry<PageIndex>> = emptyList(),
    private val hits: List<SearchHit<PageIndex>> = emptyList(),
) : PageSource {
    var closed = false

    /** Whether the most recent page was asked for with its margins cropped. */
    var lastCropped: Boolean? = null

    /** Every box a page was asked to fit, in order. */
    val boxes = mutableListOf<PixelSize>()
    /** The highlight each page was most recently drawn with. */
    val highlights = mutableMapOf<PageIndex, TextRange?>()

    override suspend fun render(
        page: PageIndex,
        box: PixelSize,
        cropMargins: Boolean,
        highlight: TextRange?,
    ): Bitmap? {
        lastCropped = cropMargins
        highlights[page] = highlight
        boxes += box
        val width = (box.width * widthShare).toInt().coerceAtLeast(1)
        return if (drawable) Bitmap.createBitmap(width, box.height, Bitmap.Config.ARGB_8888) else null
    }

    override val annotations = FakeAnnotationFile()

    /** Whether the book says it is digitally signed. */
    var isSigned = false

    override suspend fun signed() = isSigned

    /** How tall each page says it is for its width; empty when the book cannot tell. */
    var shapes = emptyList<Float>()

    override suspend fun pageShapes(cropMargins: Boolean) = shapes

    /** The password the book is kept shut with; null for an ordinary book. */
    var password: String? = null

    /** Every password that was tried on the book. */
    val tried = mutableListOf<String>()

    override suspend fun needsPassword() = password != null

    /** Whether the password was to be taken off for good, for each try. */
    val forGood = mutableListOf<Boolean>()

    /** When set, a try waits here until the test lets it go on, like a large book would. */
    var unlocking: CompletableDeferred<Unit>? = null

    override suspend fun unlock(password: String, forGood: Boolean): Boolean {
        unlocking?.await()
        tried += password
        this.forGood += forGood
        return (password == this.password).also { if (it) this.password = null }
    }

    /** The part of every page that is on screen; tests change it to act as cropped margins. */
    var part = ContentBounds.WHOLE_PAGE

    /** What a drag between two points finds to highlight. */
    var textBoxes = emptyList<ContentBounds>()

    override suspend fun partShown(page: PageIndex, cropMargins: Boolean) = part

    override suspend fun textBoxesBetween(page: PageIndex, from: PagePoint, to: PagePoint, through: List<PagePoint>) =
        textBoxes.also { askedThrough = through }

    /** The points between that the last asking for text boxes gave. */
    var askedThrough: List<PagePoint> = emptyList()

    override suspend fun outline(): List<TocEntry<PageIndex>> = contents

    /** Finds the prepared hits whose snippet holds the query. */
    override fun search(query: String): Flow<SearchHit<PageIndex>> =
        hits.filter { it.snippet.text.contains(query.trim(), ignoreCase = true) }.asFlow()

    override fun close() {
        closed = true
    }
}

class InMemoryReadingLayouts : ReadingLayouts {
    val layouts = mutableMapOf<BookId, ReadingLayout>()
    override suspend fun layoutOf(book: BookId): ReadingLayout? = layouts[book]

    override suspend fun save(book: BookId, layout: ReadingLayout) {
        layouts[book] = layout
    }
}

class InMemoryEpubLocations : EpubLocations {
    val places = mutableMapOf<BookId, EpubLocation>()
    override suspend fun locationOf(book: BookId): EpubLocation? = places[book]

    override suspend fun save(book: BookId, location: EpubLocation) {
        places[book] = location
    }
}

class InMemoryTypography : TypographySettings {
    val current = MutableStateFlow(EpubTypography.DEFAULT)
    override fun typography(): Flow<EpubTypography> = current

    override suspend fun save(typography: EpubTypography) {
        current.value = typography
    }
}

/** An EPUB that shows nothing; tests move the reader by sending places to [moves]. */
class FakeEpubSession(
    private val contents: List<TocEntry<String>> = emptyList(),
    private val hits: List<SearchHit<EpubLocation>> = emptyList(),
) : EpubSession {
    val shownFound = mutableListOf<EpubLocation>()
    val wentTo = mutableListOf<String>()
    val moves = MutableSharedFlow<EpubLocation>(extraBufferCapacity = 8)
    val applied = mutableListOf<EpubTypography>()
    var shownWith: EpubTypography? = null
    var showing = false
    var closed = false
    override val location: Flow<EpubLocation> = moves

    /** Taps on the middle of the page, sent by the test. */
    val middle = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    override val middleTaps: Flow<Unit> = middle

    /** What the pages answer about drawing by hand, which a test can set, and what they were asked. */
    override val ink = FakeInkPages()

    /** What the reader's hand asks of the pages, sent by the test, and the turns that came of it. */
    val asked = MutableSharedFlow<PageAsk>(extraBufferCapacity = 64)
    override val asks: Flow<PageAsk> = asked
    val turned = mutableListOf<Side>()

    override fun turn(toward: Side): Boolean = turned.add(toward)

    /** How the book is said to lie open. */
    override var openPages = OpenPages()

    override fun show(container: View, typography: EpubTypography) {
        showing = true
        shownWith = typography
    }

    override fun hide() {
        showing = false
    }

    override fun apply(typography: EpubTypography) {
        applied += typography
    }

    /** The look the pages were most recently asked to take. */
    override var paper: Paper = Paper.LIGHT

    override fun tableOfContents(): List<TocEntry<String>> = contents

    override fun goTo(target: String) {
        wentTo += target
    }

    /** How often the mark on found words was taken off. */
    var foundCleared = 0

    override val finding = object : EpubFinding {
        override fun search(query: String): Flow<SearchHit<EpubLocation>> =
            hits.filter { it.snippet.text.contains(query.trim(), ignoreCase = true) }.asFlow()

        override fun showFound(place: EpubLocation) {
            shownFound += place
        }

        override fun clearFound() {
            foundCleared++
        }
    }

    val wentToProgress = mutableListOf<Float>()

    override fun goToProgress(progress: Float) {
        wentToProgress += progress
    }

    val returnedTo = mutableListOf<EpubLocation>()

    override fun returnTo(place: EpubLocation) {
        returnedTo += place
    }

    override fun close() {
        closed = true
    }

    val marks = MutableSharedFlow<MarkedText>(extraBufferCapacity = 8)
    val taps = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Every list of highlights the pages were asked to draw, oldest first. */
    val drawn = mutableListOf<List<EpubHighlight>>()
    override val marked: Flow<MarkedText> = marks
    override val tapped: Flow<String> = taps

    override fun show(highlights: List<EpubHighlight>) {
        drawn += highlights
    }

    override val sharing: EpubSharing = FakeSharing()
}

/**
 * A book made of the files [files]. A highlight's address is simply the name of the file it is in,
 * so one that is shared and received again comes back the same.
 */
class FakeSharing(
    private val files: Set<String> = setOf("c1.xhtml", "c2.xhtml"),
    private val title: String = "",
) : EpubSharing {
    override fun about() = SharedBook(title, "urn:isbn:1")

    override fun shared(highlight: EpubHighlight): SharedHighlight? = highlight.takeIf(::inThisBook)?.let {
        val passage = SharedPassage(it.location.locator, it.text, "", "", it.location.progress)
        SharedHighlight(it.id, passage, it.color, it.note, it.chapter, it.createdAt)
    }

    private fun inThisBook(highlight: EpubHighlight) = highlight.location.locator in files

    override suspend fun shared(bookmark: Bookmark): SharedBookmark? {
        val place = (bookmark.place as? BookmarkPlace.Epub)?.location?.takeIf { it.locator in files }
        val id = "bm-${place?.locator}-${place?.progress}"
        return place?.let { SharedBookmark(id, it.locator, it.progress, null, bookmark.createdAt) }
    }

    override fun placeOf(shared: SharedBookmark): EpubLocation? =
        shared.takeIf { it.source in files }?.let { EpubLocation(it.source, it.progression ?: 0f) }

    override fun received(shared: SharedHighlight): EpubHighlight? = shared.takeIf { it.passage.source in files }?.let {
        val place = EpubLocation(it.passage.source, it.passage.progression ?: 0f)
        EpubHighlight(it.id, place, it.passage.exact, it.color, it.note, it.chapter, it.createdAt)
    }
}

class InMemoryEpubInks : EpubInks {
    val all = MutableStateFlow(emptyMap<BookId, List<EpubInk>>())

    fun kept(book: BookId): List<EpubInk> = all.value[book].orEmpty()

    override fun of(book: BookId): Flow<List<EpubInk>> = all.map { kept -> kept[book].orEmpty() }

    override suspend fun add(book: BookId, ink: EpubInk) {
        all.value = all.value + (book to kept(book) + ink)
    }

    override suspend fun remove(book: BookId, ids: Set<String>) {
        all.value = all.value + (book to kept(book).filterNot { it.id in ids })
    }
}

class InMemoryEpubHighlights : EpubHighlights {
    val all = MutableStateFlow(emptyMap<BookId, List<EpubHighlight>>())

    fun kept(book: BookId): List<EpubHighlight> = all.value[book].orEmpty()

    override fun of(book: BookId): Flow<List<EpubHighlight>> =
        all.map { kept -> kept[book].orEmpty().sortedBy { it.location.progress } }

    override suspend fun add(book: BookId, highlight: EpubHighlight) {
        all.value = all.value + (book to kept(book).filterNot { it.id == highlight.id } + highlight)
    }

    override suspend fun remove(book: BookId, id: String) {
        all.value = all.value + (book to kept(book).filterNot { it.id == id })
    }
}

/** Places the reader picked. [texts] are files that can be read; [written] is what was written where. */
class FakeOutsideFiles(private val writable: Boolean = true) : OutsideFiles {
    val texts = mutableMapOf<String, String>()
    val written = mutableMapOf<String, ByteArray>()

    override suspend fun write(target: String, content: (OutputStream) -> Unit): Boolean {
        if (!writable) return false
        val bytes = ByteArrayOutputStream().also(content).toByteArray()
        written[target] = bytes
        return true
    }

    override suspend fun textOf(source: String): String? = texts[source]
}

class InMemoryBookmarks : Bookmarks {
    val all = MutableStateFlow(emptyList<Bookmark>())
    override fun of(book: BookId): Flow<List<Bookmark>> =
        all.map { list -> list.filter { it.book == book }.sortedBy(::position) }

    override suspend fun add(bookmark: Bookmark) {
        all.value = all.value.filterNot { it.book == bookmark.book && it.place == bookmark.place } + bookmark
    }

    override suspend fun remove(bookmark: Bookmark) {
        all.value = all.value.filterNot { it.book == bookmark.book && it.place == bookmark.place }
    }

    private fun position(bookmark: Bookmark): Float = when (val place = bookmark.place) {
        is BookmarkPlace.Page -> place.page.value.toFloat()
        is BookmarkPlace.Epub -> place.location.progress
    }
}

class InMemoryJournal : AnnotationJournal {
    val kept = mutableMapOf<BookId, List<PageAnnotation>>()

    /** The file's own annotations each book's reader has erased. */
    val erased = mutableMapOf<BookId, Set<FileMark>>()

    override suspend fun waiting(book: BookId): List<PageAnnotation> = kept[book].orEmpty()

    override suspend fun replace(book: BookId, waiting: List<PageAnnotation>) {
        kept[book] = waiting
    }

    override suspend fun hidden(book: BookId): Set<FileMark> = erased[book].orEmpty()

    override suspend fun hide(book: BookId, marks: Set<FileMark>) {
        erased[book] = marks
    }
}

/**
 * A book file with annotations of its own inside it. Nothing can be written into it, as nothing
 * is into a real one; some of what it holds can be hidden.
 */
class FakeAnnotationFile : AnnotationFile {
    /** What the file holds. Tests put annotations here as if another app had made them. */
    val inFile = mutableListOf<PageAnnotation>()
    var hidden: Set<FileMark> = emptySet()

    /** What of the file's own is still shown. */
    val shown: List<PageAnnotation> get() = all().filterNot { it.mark in hidden }.map { it.annotation }

    override suspend fun on(page: PageIndex): List<SavedAnnotation> =
        all().filter { it.annotation.page == page && it.mark !in hidden }

    override suspend fun hide(marks: Set<FileMark>) {
        hidden = marks
    }

    private fun all(): List<SavedAnnotation> =
        inFile.groupBy { it.page }.values.flatMap { onPage -> onPage.mapIndexed(::SavedAnnotation) }
}

/** Pages that say what a test tells them about the letters and lines under a spot. */
class FakeInkPages : InkPages {
    /** The letter the pages say is nearest any spot; null for pages with no text there. */
    var letter: LetterOnScreen? = LetterOnScreen(EpubLocation("{\"href\":\"c1.xhtml\"}", 0.1f), 100f, 200f, 20f)
    val lettersAsked = mutableListOf<Pair<Float, Float>>()

    override suspend fun letterAt(x: Float, y: Float): LetterOnScreen? {
        lettersAsked += x to y
        return letter
    }

    /** The words the pages say lie between any two spots, and the spots they were asked about. */
    var words: WordsOnScreen? = null
    val wordsAsked = mutableListOf<Pair<Pair<Float, Float>, Pair<Float, Float>>>()

    override suspend fun wordsBetween(from: Pair<Float, Float>, to: Pair<Float, Float>): WordsOnScreen? {
        wordsAsked += from to to
        return words
    }

    /** What the pages answer when asked where letters stand; nothing, until a test says otherwise. */
    var standing: (List<EpubLocation>) -> LettersNow? = { null }
    var asksForLetters = 0

    override suspend fun lettersNow(places: List<EpubLocation>): LettersNow? {
        asksForLetters++
        return standing(places)
    }
}

/** Keeps each EPUB's strokes for as long as the test runs, and what was asked of it. */
class InMemoryTiedStrokes : TiedStrokes {
    val kept = MutableStateFlow(emptyList<TiedStroke>())
    val changes = mutableListOf<Pair<Set<String>, List<TiedStroke>>>()

    override fun of(book: BookId): Flow<List<TiedStroke>> = kept

    override suspend fun change(book: BookId, gone: Set<String>, fresh: List<TiedStroke>) {
        changes += gone to fresh
        kept.update { strokes -> strokes.filterNot { it.id in gone } + fresh }
    }
}

