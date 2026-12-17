package com.irochi.simplebookreader.app.settings

import android.content.res.Resources
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.common.BarsChoice
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.LocalBarsChoice
import com.irochi.simplebookreader.app.common.LocalFloatTop
import com.irochi.simplebookreader.app.common.LocalLeavingSettings
import com.irochi.simplebookreader.app.reader.BookBeingRead
import com.irochi.simplebookreader.app.reader.LayoutChoice
import com.irochi.simplebookreader.app.reader.LocalBookBeingRead
import com.irochi.simplebookreader.app.reader.PageSource
import com.irochi.simplebookreader.app.reader.LocalLayoutChoice
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderState
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.app.reader.ViewChoices
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.BarStrengths
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ScreenShape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel

/**
 * The pens as the reader set them, for the sample book to be drawn on with: a pen changed there
 * is the reader's pen changed. Null where they are not at hand, as on a screen shown by itself in
 * a test; the sample then has pens of its own.
 */
val LocalPenSettings = staticCompositionLocalOf<PenSettings?> { null }

/**
 * What tells the hand resting beside a pen from a finger, as the app's books are told: the sample
 * book is drawn on with the same judgement. Null where there is none, and every touch is a finger's.
 */
val LocalRestingHand = staticCompositionLocalOf<((pen: Boolean) -> Boolean)?> { null }

/**
 * The book the settings show what is chosen on, open in the reader itself: it is turned, enlarged
 * and drawn on exactly as a book is, because it is one. Opened from a paged book, it is that
 * book, at the page being read and with what was drawn on it; anywhere else it is the app's own
 * sample book. Either way nothing done to it is kept: leaving the settings, the reader finds
 * their book on the page they left it and with nothing tried on it. Only its layout is the book's
 * own, each following the other. [turns] goes up when the reader would see a page turn: the book
 * then turns one.
 */
@Composable
internal fun SampleBook(turns: Int, onClose: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().testTag(BookTags.SETTINGS_SAMPLE)) {
        val layout = LocalLayoutChoice.current
        val room = ScreenShape(maxWidth.value.toInt(), maxHeight.value.toInt())
        val reader = bookShown(layout?.layout ?: ReadingLayout.startingOn(room))
        LaidOutAsTheBook(reader, layout)
        LaunchedEffect(turns) { if (turns > 0) reader.turnOnce() }
        var bars by remember { mutableStateOf(true) }
        val strengths = LocalBarsChoice.current?.strengths ?: BarStrengths()
        CompositionLocalProvider(
            // The bars come and go here without those of the book being read doing so.
            LocalBarsChoice provides BarsChoice(bars, strengths) { bars = !bars },
            LocalFloatTop provides 0.dp,
            // The button for the settings is on this book too: here it leaves them.
            LocalLeavingSettings provides onClose,
        ) {
            // The book lies in the middle of the screen: the device's own bars are not beside it.
            Box(Modifier.fillMaxSize().consumeWindowInsets(PaddingValues(ALL_INSETS.dp))) {
                ReaderScreen(reader.viewModel, reader.tools, onClose)
            }
        }
    }
}

/** The reader of the book the settings show: what turns it, and what it is read and drawn on with. */
internal class SampleReader(val viewModel: ReaderViewModel, val tools: ReaderTools) {
    /** Turns one page on, or back where the book has come to its end. */
    fun turnOnce() {
        val before = (viewModel.state.value as? ReaderState.Reading)?.page
        viewModel.next()
        if ((viewModel.state.value as? ReaderState.Reading)?.page == before) viewModel.previous()
    }
}

/** What a book in the settings is drawn on with: nothing of it is the reader's own to change. */
private class Trying(val scope: CoroutineScope, val pens: PenSettings, val hand: (Boolean) -> Boolean)

/**
 * The book to show, opened once for as long as the settings show it: the book being read, or the
 * sample in the app's language. Its pens are the reader's as they stand, tried and not changed.
 */
@Composable
private fun bookShown(startingLayout: ReadingLayout): SampleReader {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0]
    val scope = rememberCoroutineScope()
    val own = LocalPenSettings.current
    val pens = remember(own) { own?.let(::PensTried) ?: PensForNow() }
    val trying = Trying(scope, pens, LocalRestingHand.current ?: EVERY_TOUCH_A_FINGER)
    val read = LocalBookBeingRead.current
    // The book being read is opened anew only when it is another book, or its file was changed.
    val reader = remember(language, pens, trying.hand, read?.reading?.book?.id, read?.reading?.revision) {
        if (read != null) readerOf(read, trying) else sampleReader(context.resources, startingLayout, trying)
    }
    DisposableEffect(reader) { onDispose { reader.viewModel.viewModelScope.cancel() } }
    return reader
}

/** The app's own sample book, in the language of [resources]. */
private fun sampleReader(resources: Resources, startingLayout: ReadingLayout, trying: Trying): SampleReader {
    val text = resources.openRawResource(R.raw.sample_book).bufferedReader().use { it.readText() }
    val words = sampleWords(text)
    val pages = SamplePages(words)
    val book = Book(SAMPLE, words.title, BookFormat.PDF, pages.pageCount, addedAt = 0L)
    val storage = SampleKept().let { ReaderStorage(SampleLibrary(book), it, it, it, startingLayout) }
    return SampleReader(ReaderViewModel(book.id, storage), toolsFor(pages, NothingWrittenDown, trying))
}

/**
 * The book being read, shown apart from itself: on the page it is at, laid out as it is, with
 * what was drawn on it. Its pages are borrowed from the open book and given back unclosed.
 */
private fun readerOf(read: BookBeingRead, trying: Trying): SampleReader {
    val reading = read.reading
    val kept = SampleKept(reading.page, reading.layout)
    val storage = ReaderStorage(SampleLibrary(reading.book), kept, kept, kept, reading.layout)
    val tools = toolsFor(BorrowedPages(read.pages), DrawnBefore(read.drawn()), trying)
    return SampleReader(ReaderViewModel(reading.book.id, storage), tools)
}

/** A book that is no file to change or copy, drawn on with [trying] and written down in [journal]. */
private fun toolsFor(pages: PageSource, journal: AnnotationJournal, trying: Trying) = ReaderTools(
    openPages = { pages },
    deskFor = { opened, file -> AnnotationDesk(opened.id, journal, file, trying.scope, trying.pens) },
    onExport = null,
    restingHand = trying.hand,
)

/**
 * Keeps the book shown laid out as the layout the settings change, and that layout as the book
 * shown: whichever is changed, by the settings or by the book's own menu, the other follows.
 */
@Composable
private fun LaidOutAsTheBook(reader: SampleReader, beingRead: LayoutChoice?) {
    val state by reader.viewModel.state.collectAsStateWithLifecycle()
    val two = TwoBooks(reader.viewModel, beingRead, state)
    LaunchedEffect(two.book) { two.sampleFollows() }
    LaunchedEffect(two.sample) { two.bookFollows() }
}

/** The sample book and the book being read, if one is, each with how it is laid out just now. */
private class TwoBooks(private val reader: ViewChoices, private val beingRead: LayoutChoice?, state: ReaderState) {
    val book: ReadingLayout? = beingRead?.layout
    val sample: ReadingLayout? = (state as? ReaderState.Reading)?.layout

    fun sampleFollows() = follow(book, reader)

    fun bookFollows() = follow(sample, beingRead?.choices)

    /** [follower] is laid out as [layout] is, where there are both. */
    private fun follow(layout: ReadingLayout?, follower: ViewChoices?) {
        if (layout != null && follower != null) follower.lookLike(layout)
    }
}

private val SAMPLE = BookId("sample-book")

/** One and the same each time it is asked for, so that the sample book is not opened anew for it. */
private val EVERY_TOUCH_A_FINGER: (Boolean) -> Boolean = { false }

/** More than any device keeps for its own bars. */
private const val ALL_INSETS = 400
