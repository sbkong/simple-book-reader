package com.irochi.simplebookreader.app.epub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.domain.annotation.DrawnOnScreen
import com.irochi.simplebookreader.domain.annotation.EpubInk
import com.irochi.simplebookreader.domain.annotation.EpubInks
import com.irochi.simplebookreader.domain.annotation.InkStamp
import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.LettersNow
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.EpubLocation
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the reader draws on an EPUB's pages with: a pen, a highlighter, or an eraser that takes whole lines. */
enum class InkTool { PEN, MARKER, ERASER }

/**
 * The lines drawn by hand in one open EPUB, whether the reader is drawing just now and with what,
 * and how many of the lines drawn this time can still be taken back.
 */
data class InkState(
    val lines: List<EpubInk> = emptyList(),
    val on: Boolean = false,
    val tool: InkTool = InkTool.PEN,
    val pens: Pens = Pens(),
    val undoable: Int = 0,
) {
    /**
     * How a line drawn now looks on a page [pageWidth] pixels wide: the colour and size of the pen
     * or highlighter chosen for PDFs, which are the same pens. Null with the eraser in hand.
     */
    fun lineOn(pageWidth: Float): LineLook? = when (tool) {
        InkTool.PEN -> look(pens.pen(ANYWHERE), pageWidth, seeThrough = false)
        InkTool.MARKER -> look(pens.highlighter(ANYWHERE), pageWidth, seeThrough = true)
        InkTool.ERASER -> null
    }

    /** No line is thinner than a pixel, however small the page. */
    private fun look(stroke: Stroke, pageWidth: Float, seeThrough: Boolean) =
        LineLook(stroke.color.argb, (stroke.widthOfPage * pageWidth).coerceAtLeast(1f), seeThrough)

    private companion object {
        val ANYWHERE = listOf(PagePoint(0f, 0f))
    }
}

/** A line's colour, its thickness in screen pixels, and whether what is under it shows through. */
data class LineLook(val argb: Int, val width: Float, val seeThrough: Boolean)

/**
 * The pages as drawing on them needs them: they draw the lines kept, and say which letter is
 * nearest a spot and which lines pass by one. Spots are in pixels from the pages' top left.
 */
interface InkPages {
    /** Draws these lines on the pages, replacing the ones drawn before. */
    fun show(lines: List<EpubInk>)

    /** Null where the pages have no text. */
    suspend fun letterAt(x: Float, y: Float): LetterOnScreen?

    /** The lines that pass within [reach] pixels of the spot, by their ids. */
    suspend fun inkAt(x: Float, y: Float, reach: Float): Set<String>

    /**
     * Where the letters at [places] stand on the pages just now, and how the page lies: what a
     * layer over the pages draws kept strokes by. Null where the pages cannot tell.
     */
    suspend fun lettersNow(places: List<EpubLocation>): LettersNow? = null
}

/** Pages nothing can be drawn on. */
object NoInkPages : InkPages {
    override fun show(lines: List<EpubInk>) = Unit

    override suspend fun letterAt(x: Float, y: Float): LetterOnScreen? = null

    override suspend fun inkAt(x: Float, y: Float, reach: Float): Set<String> = emptySet()
}

/** Drawing by hand on the pages of one open EPUB. */
@HiltViewModel(assistedFactory = EpubInkViewModel.Factory::class)
class EpubInkViewModel(
    private val bookId: BookId,
    private val store: EpubInks,
    pens: PenSettings,
    private val stamp: MarkStamp = MarkStamp(),
) : ViewModel() {
    /** How the app makes it: the book comes from the screen. */
    @AssistedInject
    constructor(@Assisted bookId: String, inks: EpubInks, pens: PenSettings) : this(BookId(bookId), inks, pens)

    @AssistedFactory
    interface Factory {
        fun create(bookId: String): EpubInkViewModel
    }

    private val mutableState = MutableStateFlow(InkState())
    val state: StateFlow<InkState> = mutableState.asStateFlow()

    /** The lines drawn since drawing began, newest last: these can be taken back. */
    private val drawn = mutableListOf<String>()

    init {
        viewModelScope.launch { store.of(bookId).collect { kept -> mutableState.update { it.copy(lines = kept) } } }
        viewModelScope.launch { pens.pens().collect { chosen -> mutableState.update { it.copy(pens = chosen) } } }
    }

    fun start() = mutableState.update { it.copy(on = true) }

    /** Drawing is over; what was drawn stays, and can no longer be taken back with one touch. */
    fun finish() {
        drawn.clear()
        mutableState.update { it.copy(on = false, undoable = 0) }
    }

    fun pick(tool: InkTool) = mutableState.update { it.copy(tool = tool) }

    /**
     * The reader drew a line on screen. It is tied to the letter nearest its middle and kept;
     * where the pages have no text to tie it to, nothing is kept.
     */
    fun drew(line: DrawnOnScreen, pages: InkPages) {
        viewModelScope.launch {
            val (x, y) = line.middle
            val letter = pages.letterAt(x, y) ?: return@launch
            val ink = letter.tied(line, InkStamp(stamp.newId(), stamp.now()))
            store.add(bookId, ink)
            drawn += ink.id
            mutableState.update { it.copy(undoable = drawn.size) }
        }
    }

    /** The eraser passed over a spot: every line within its reach goes. */
    fun rubbed(x: Float, y: Float, reach: Float, pages: InkPages) {
        viewModelScope.launch {
            val gone = pages.inkAt(x, y, reach)
            if (gone.isNotEmpty()) forget(gone)
        }
    }

    /** Takes back the line drawn last. */
    fun undo() {
        val last = drawn.lastOrNull() ?: return
        viewModelScope.launch { forget(setOf(last)) }
    }

    private suspend fun forget(ids: Set<String>) {
        store.remove(bookId, ids)
        drawn -= ids
        mutableState.update { it.copy(undoable = drawn.size) }
    }
}
