package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.reach
import com.irochi.simplebookreader.domain.annotation.rubbedBy
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.Drafts
import com.irochi.simplebookreader.domain.annotation.Eraser
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.NoToolMemory
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import com.irochi.simplebookreader.domain.annotation.ToolMemory
import com.irochi.simplebookreader.domain.annotation.Shift
import com.irochi.simplebookreader.domain.annotation.boxAround
import com.irochi.simplebookreader.domain.annotation.boxesByPage
import com.irochi.simplebookreader.domain.annotation.shiftWithinAll
import com.irochi.simplebookreader.domain.annotation.isHitBy
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the reader's hand is holding. */
enum class Tool { NONE, PEN, HIGHLIGHTER, TEXT_HIGHLIGHTER, ERASER, NOTE, SELECT, TAPE, STYLE }

/**
 * The lines the reader has picked out to move, resize, recolour or remove together. [drawn] are
 * the reader's own on [page], the page the selection is held on, and [beside] the reader's own on
 * other pages: the stretches there of the strokes picked here, for a stroke is picked whole, and
 * what a loop carried over the edge picked there. [inFile] are the file's own, on whatever page,
 * which become the reader's as soon as they are changed. Whatever is done to what is picked is
 * done to all of it.
 */
data class Selection(
    val page: PageIndex,
    val drawn: List<PageAnnotation>,
    val inFile: List<SavedAnnotation> = emptyList(),
    val beside: List<PageAnnotation> = emptyList(),
) {
    /** What is picked on the page itself. */
    val here: List<PageAnnotation> get() = drawn + inFile.map { it.annotation }.filter { it.page == page }

    val all: List<PageAnnotation> get() = drawn + inFile.map { it.annotation } + beside

    /** The box around what is picked on the page. */
    val box get() = boxAround(here)

    /**
     * Whether what is picked can be made larger or smaller on its page alone: not while some of
     * it lies on another page, where there is no saying from here how far that page lies.
     */
    val resizes: Boolean get() = all.all { it.page == page }

    /** As far towards [dx] and [dy] as everything picked can go, each stretch staying on its own page. */
    fun shiftWithin(dx: Float, dy: Float): Shift = shiftWithinAll(boxesByPage(all), dx, dy)

    /**
     * What is picked once [gone] have been taken away from it: held on the page it was held on
     * while anything is left there, else on the first page that has any; null when nothing is left.
     */
    fun without(gone: List<PageAnnotation>): Selection? {
        val away = gone.toSet()
        val own = (drawn + beside).filter { it !in away }
        val file = inFile.filter { it.annotation !in away }
        val pages = own.map { it.page } + file.map { it.annotation.page }
        val held = page.takeIf { it in pages } ?: pages.minByOrNull { it.value }
        return held?.let { on -> Selection(on, own.filter { it.page == on }, file, own.filter { it.page != on }) }
    }

    /** The stretches on [other], a page beside the one picked on. */
    fun besideOn(other: PageIndex): List<PageAnnotation> = beside.filter { it.page == other }

    /**
     * The reader's own lines picked on [shown], which the selection draws there itself. The
     * file's own are part of the page's picture.
     */
    fun drawnOn(shown: PageIndex): List<PageAnnotation> = if (shown == page) drawn else besideOn(shown)

    /**
     * What is picked once it has been made into [made], all the reader's own now: held on the
     * page it was held on while any of it is still there, else on the first page that has any;
     * null when nothing is left of it.
     */
    fun of(made: List<PageAnnotation>): Selection? {
        val held = if (made.any { it.page == page }) page else made.minOfOrNull { it.page.value }?.let(::PageIndex)
        return held?.let { on -> Selection(on, made.filter { it.page == on }, beside = made.filter { it.page != on }) }
    }
}

data class DeskState(
    val tool: Tool = Tool.NONE,
    /** Everything the reader has drawn in the book, and the steps that can be undone. */
    val drafts: Drafts = Drafts.NONE,
    /**
     * Goes up every time one of the annotations inside the book's file is hidden, so pages drawn
     * from the file are drawn again without it.
     */
    val fileRevision: Int = 0,
    /** The pen and the highlighter as the reader set them. */
    val pens: Pens = Pens(),
    /**
     * The tool annotating begins with: the one last in hand in this book, also before the app was
     * closed, and the pen when the last book annotated was another one.
     */
    val startingTool: Tool = Tool.PEN,
    val selection: Selection? = null,
    /** What was last copied or cut, to be put down again on any page. */
    val clipboard: List<PageAnnotation> = emptyList(),
    /** Every tape shows what is under it for now, without being turned over. */
    val tapesLifted: Boolean = false,
)

/**
 * What the parts of a desk share: the book, where its annotations are kept, and the one order in
 * which everything touches them.
 */
internal class DeskCore(
    val book: BookId,
    private val journal: AnnotationJournal,
    val file: AnnotationFile,
    private val scope: CoroutineScope,
) {
    val state = MutableStateFlow(DeskState())

    /** One thing at a time touches the journal and the file, in the order it was asked for. */
    private val storage = Mutex()

    /** The file's own annotations the reader has erased. Only touched while [storage] is held. */
    private var hidden: Set<FileMark> = emptySet()

    /** Whether the eraser's or the style tool's touches so far belong to one pass, so that they are undone together. */
    var passOpen = false

    /** Does [work] after everything asked for before it, and before anything asked for after. */
    fun inTurn(work: suspend DeskCore.() -> Unit): Job = scope.launch { storage.withLock { work() } }

    suspend fun open() {
        hidden = journal.hidden(book)
        file.hide(hidden)
        val waiting = journal.waiting(book)
        val redraw = if (hidden.isEmpty()) 0 else 1
        state.update { it.copy(drafts = Drafts.waiting(waiting), fileRevision = it.fileRevision + redraw) }
    }

    /**
     * One step that may take some of the file's own annotations out of sight as well. The page is
     * drawn again in the same moment the step shows, so nothing appears both hidden and not. What
     * the reader drew is written down before the hiding is: cut short in between, nothing is lost.
     * [after] says what else is different once the step is done; by default nothing stays selected.
     */
    suspend fun changeWithFile(
        inFile: List<SavedAnnotation>,
        after: (DeskState) -> DeskState = { it.copy(selection = null) },
        step: (Drafts) -> Drafts,
    ) {
        val redraw = if (inFile.isEmpty()) 0 else 1
        if (inFile.isNotEmpty()) {
            hidden = hidden + inFile.map { it.mark }
            file.hide(hidden)
        }
        state.update { after(it.copy(drafts = step(it.drafts), fileRevision = it.fileRevision + redraw)) }
        journal.replace(book, state.value.drafts.pending)
        if (inFile.isNotEmpty()) journal.hide(book, hidden)
    }

    /** A step among the reader's own annotations. It shows at once and is written down in its turn. */
    fun change(step: (Drafts) -> Drafts) {
        state.update { it.copy(drafts = step(it.drafts), selection = null) }
        inTurn { journal.replace(book, state.value.drafts.pending) }
    }

    /**
     * The newest annotation at [spot] that [wanted] accepts: one the reader drew if there is one,
     * else one of the file's own.
     */
    suspend fun newestAt(page: PageIndex, spot: Eraser, wanted: (PageAnnotation) -> Boolean): Found? {
        fun touched(annotation: PageAnnotation) =
            wanted(annotation) && annotation.isHitBy(spot.at, spot.reach, spot.pageAspect)
        val drawn = state.value.drafts.pendingOn(page).lastOrNull(::touched)
        val inFile = if (drawn == null) file.on(page).lastOrNull { touched(it.annotation) } else null
        return (drawn ?: inFile?.annotation)?.let { Found(it, listOfNotNull(inFile)) }
    }

    /** An annotation found on a page, and the file's own annotation it is, if it is one. */
    class Found(val annotation: PageAnnotation, val inFile: List<SavedAnnotation>)

    companion object {
        /** How close the eraser must come, as a fraction of the page's width. */
        const val REACH = 0.015f
    }
}

/**
 * Where annotating one book happens: the tool in hand and what has been drawn. Everything drawn
 * is written to the journal at once and stays there; the book's file is never written to. An
 * annotation that was inside the file all along is erased by hiding it. [scope] must outlive the
 * screen so that what is being written down as the screen closes still gets there.
 */
class AnnotationDesk(
    private val book: BookId,
    journal: AnnotationJournal,
    file: AnnotationFile,
    private val scope: CoroutineScope,
    private val penSettings: PenSettings,
    private val tools: ToolMemory = NoToolMemory,
) {
    private val core = DeskCore(book, journal, file, scope)
    val state: StateFlow<DeskState> = core.state.asStateFlow()

    /** Picking lines out and changing them together. */
    val selecting = SelectionDesk(core)

    /** Touching up what is on a page: restyling lines, turning tapes over, clearing the page. */
    val touchUps = TouchUps(core)

    /** The pages under the desk, where they are not the same pages for as long as the book is open. */
    val pages = DeskPages(core)

    init {
        core.inTurn { open() }
        scope.launch { penSettings.pens().collect { kept -> core.state.update { it.copy(pens = kept) } } }
        // In its turn, so that whoever waits for the desk to have settled knows the tool to begin with.
        core.inTurn {
            val last = toolNamed(tools.lastIn(book)) ?: Tool.PEN
            state.update { it.copy(startingTool = last) }
        }
    }

    /**
     * Takes a tool in hand, or puts the one in hand down. A tool taken is the one to begin with
     * next time. Nothing stays selected unless it is the selection tool that is taken.
     */
    fun pick(tool: Tool) {
        core.state.update { it.picked(tool) }
        if (tool != Tool.NONE) scope.launch { tools.keep(book, tool.name) }
    }

    /** Sets the pen, the highlighter or another tool. The choice is kept for every book. */
    fun set(pens: Pens) {
        core.state.update { it.copy(pens = pens) }
        scope.launch { penSettings.save(pens) }
    }

    fun drew(annotation: PageAnnotation) = core.change { it.drew(annotation) }

    /** Several annotations drawn in one go, which one undo takes back together. */
    fun drewTogether(annotations: List<PageAnnotation>) = core.change { it.changed(emptyList(), annotations) }

    fun undo() = core.change { it.undo() }

    fun redo() = core.change { it.redo() }

    /**
     * Rubs the newest annotation the eraser touches, of the kind it is set to take: one the reader
     * drew if there is one, else one of the file's own. The whole of it goes, or with an eraser
     * that cuts only the part under it. [starts] says the eraser has just touched down: everything
     * until it touches down again is one pass, undone at once.
     */
    fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean = true) {
        core.inTurn {
            if (starts) passOpen = false
            val pens = state.value.pens
            val eraser = Eraser(at, pens.reach(DeskCore.REACH), pageAspect, pens.eraserCuts)
            val found = newestAt(page, eraser, pens.more.erases::takes)
            if (found != null) {
                val rubbed = found.annotation
                changeWithFile(found.inFile) { it.rubbedBy(eraser, rubbed, joins = passOpen) }
                passOpen = true
            }
        }
    }

    /**
     * Erases one of the file's own annotations: it is hidden from then on. Undo draws it again, as
     * one of the reader's. With [replacement] that one takes its place, and one undo takes the
     * whole change back.
     */
    fun erase(saved: SavedAnnotation, replacement: PageAnnotation? = null) {
        core.inTurn { changeWithFile(listOf(saved)) { it.without(saved.annotation, replacement) } }
    }

    /** Drops one annotation the reader drew, or puts [replacement] in its place. Undo brings it back. */
    fun discard(waiting: PageAnnotation, replacement: PageAnnotation? = null) =
        core.change { it.without(waiting, replacement) }

    /**
     * Ends when everything drawn up to now has been written down, so whoever reads the journal
     * afterwards, as exporting does, finds all of it.
     */
    fun settled(): Job = core.inTurn { }
}

/**
 * The pages a desk works on, where they can come to be other pages under it: an EPUB's screen is
 * its page, and holds other lines once the pages are turned or their text is set anew.
 */
class DeskPages internal constructor(private val core: DeskCore) {
    /**
     * The pages lie anew. What waits on them is read again from where it is kept, in its turn
     * after everything asked for before; nothing stays picked, and no step from before can be
     * undone, for those were taken on other pages.
     */
    fun laidAnew(): Job = core.inTurn {
        open()
        state.update { it.copy(selection = null) }
    }
}

/** A book whose file holds no annotations of its own, as no EPUB's does. */
object NothingInTheFile : AnnotationFile {
    override suspend fun on(page: PageIndex): List<SavedAnnotation> = emptyList()

    override suspend fun hide(marks: Set<FileMark>) = Unit
}

/** [gone] is erased, or changed into [replacement] when there is one. */
private fun Drafts.without(gone: PageAnnotation, replacement: PageAnnotation?): Drafts =
    if (replacement == null) erased(gone) else replaced(gone, replacement)

private fun DeskState.picked(tool: Tool): DeskState = copy(
    tool = tool,
    startingTool = if (tool == Tool.NONE) startingTool else tool,
    selection = if (tool == Tool.SELECT) selection else null,
)

/** The tool kept under [name], when it is one annotating can begin with. */
private fun toolNamed(name: String?): Tool? = Tool.entries.firstOrNull { it.name == name && it != Tool.NONE }
