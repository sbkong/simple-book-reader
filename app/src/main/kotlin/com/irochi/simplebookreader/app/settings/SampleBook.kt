package com.irochi.simplebookreader.app.settings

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
import com.irochi.simplebookreader.app.reader.LayoutChoice
import com.irochi.simplebookreader.app.reader.LocalLayoutChoice
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderState
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.app.reader.ViewChoices
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.BarStrengths
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ScreenShape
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
 * The sample book, open in the reader itself: what the settings change is seen on it at once, and
 * it is turned, enlarged and drawn on exactly as a book is, because it is one. It is laid out as
 * the book being read is, where the settings were opened from a book, and a change of its layout
 * is that book's too. [turns] goes up when the reader would see a page turn: the book then turns one.
 */
@Composable
internal fun SampleBook(turns: Int, onClose: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().testTag(BookTags.SETTINGS_SAMPLE)) {
        val beingRead = LocalLayoutChoice.current
        val room = ScreenShape(maxWidth.value.toInt(), maxHeight.value.toInt())
        val reader = sampleReader(beingRead?.layout ?: ReadingLayout.startingOn(room))
        LaidOutAsTheBook(reader, beingRead)
        LaunchedEffect(turns) { if (turns > 0) reader.turnOnce() }
        var bars by remember { mutableStateOf(true) }
        val strengths = LocalBarsChoice.current?.strengths ?: BarStrengths()
        CompositionLocalProvider(
            // The bars come and go here without those of the book being read doing so.
            LocalBarsChoice provides BarsChoice(bars, strengths) { bars = !bars },
            LocalFloatTop provides 0.dp,
        ) {
            // The sample lies in the middle of the screen: the device's own bars are not beside it.
            Box(Modifier.fillMaxSize().consumeWindowInsets(PaddingValues(ALL_INSETS.dp))) {
                ReaderScreen(reader.viewModel, reader.tools, onClose)
            }
        }
    }
}

/** The sample book's reader: what turns it, and what it is read and drawn on with. */
internal class SampleReader(val viewModel: ReaderViewModel, val tools: ReaderTools) {
    /** Turns one page on, or back where the book has come to its end. */
    fun turnOnce() {
        val before = (viewModel.state.value as? ReaderState.Reading)?.page
        viewModel.next()
        if ((viewModel.state.value as? ReaderState.Reading)?.page == before) viewModel.previous()
    }
}

/** The sample book in the app's language, opened once for as long as the settings show it. */
@Composable
private fun sampleReader(startingLayout: ReadingLayout): SampleReader {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0]
    val scope = rememberCoroutineScope()
    val pens = LocalPenSettings.current ?: remember { PensForNow() }
    val hand = LocalRestingHand.current ?: EVERY_TOUCH_A_FINGER
    val reader = remember(language, pens, hand) {
        val text = context.resources.openRawResource(R.raw.sample_book).bufferedReader().use { it.readText() }
        val words = sampleWords(text)
        val pages = SamplePages(words)
        val book = Book(SAMPLE, words.title, BookFormat.PDF, pages.pageCount, addedAt = 0L)
        val kept = SampleKept()
        val storage = ReaderStorage(SampleLibrary(book), kept, kept, kept, startingLayout)
        val tools = ReaderTools(
            openPages = { pages },
            deskFor = { opened, file -> AnnotationDesk(opened.id, NothingWrittenDown, file, scope, pens) },
            onExport = null,
            restingHand = hand,
        )
        SampleReader(ReaderViewModel(SAMPLE, storage), tools)
    }
    DisposableEffect(reader) { onDispose { reader.viewModel.viewModelScope.cancel() } }
    return reader
}

/**
 * Keeps the sample laid out as the book being read is, and that book as the sample: whichever is
 * changed, by the settings or by the sample's own menu, the other follows. Where no book is being
 * read the sample's layout is its own.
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
