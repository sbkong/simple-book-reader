package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.Drafts
import com.irochi.simplebookreader.domain.annotation.Eraser
import com.irochi.simplebookreader.domain.annotation.NoToolMemory
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenSettings
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import com.irochi.simplebookreader.domain.annotation.ToolMemory
import com.irochi.simplebookreader.domain.annotation.isHitBy
import com.irochi.simplebookreader.domain.annotation.leftBy
import com.irochi.simplebookreader.domain.annotation.saveWaiting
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
enum class Tool { NONE, PEN, HIGHLIGHTER, TEXT_HIGHLIGHTER, ERASER, NOTE }

/**
 * [fileRevision] goes up every time the book's file changes, so pages drawn from it are drawn
 * again. [saveFailed] is true after a save that could not write the file; the work is still waiting.
 */
data class DeskState(
    val tool: Tool = Tool.NONE,
    val drafts: Drafts = Drafts.NONE,
    val fileRevision: Int = 0,
    val saveFailed: Boolean = false,
    /** The pen and the highlighter as the reader set them. */
    val pens: Pens = Pens(),
    /**
     * The tool annotating begins with: the one last in hand in this book, also before the app was
     * closed, and the pen when the last book annotated was another one.
     */
    val startingTool: Tool = Tool.PEN,
)

/**
 * Where annotating one book happens: the tool in hand, what has been drawn and not yet saved, and
 * saving it into the file. Everything drawn is written to the journal at once, so nothing is lost
 * if the app is killed. [scope] must outlive the screen so a save started on leaving can finish.
 */
class AnnotationDesk(
    private val book: BookId,
    private val journal: AnnotationJournal,
    private val file: AnnotationFile,
    private val scope: CoroutineScope,
    private val penSettings: PenSettings,
    private val tools: ToolMemory = NoToolMemory,
) {
    private val mutableState = MutableStateFlow(DeskState())
    val state: StateFlow<DeskState> = mutableState.asStateFlow()

    /** One thing at a time touches the journal and the file, in the order it was asked for. */
    private val storage = Mutex()

    init {
        scope.launch {
            val waiting = storage.withLock { journal.waiting(book) }
            mutableState.update { it.copy(drafts = Drafts.waiting(waiting)) }
        }
        scope.launch { penSettings.pens().collect { kept -> mutableState.update { it.copy(pens = kept) } } }
        scope.launch {
            val last = toolNamed(tools.lastIn(book)) ?: Tool.PEN
            mutableState.update { it.copy(startingTool = last) }
        }
    }

    /** Takes a tool in hand, or puts the one in hand down. A tool taken is the one to begin with next time. */
    fun pick(tool: Tool) {
        mutableState.update { it.picked(tool) }
        if (tool != Tool.NONE) scope.launch { tools.keep(book, tool.name) }
    }

    /** Whether the eraser's rubs so far belong to one pass, so that they are undone together. */
    private var passOpen = false

    /** Sets the pen or the highlighter. The choice is kept for every book. */
    fun set(pens: Pens) {
        mutableState.update { it.copy(pens = pens) }
        scope.launch { penSettings.save(pens) }
    }

    fun drew(annotation: PageAnnotation) = change { it.drew(annotation) }

    fun undo() = change { it.undo() }

    fun redo() = change { it.redo() }

    /**
     * Rubs the newest annotation the eraser touches: one still waiting if there is one, else one
     * in the file. The whole of it goes, or with an eraser that cuts only the part under it.
     * [starts] says the eraser has just touched down: everything until it touches down again is
     * one pass, undone at once.
     */
    fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean = true) {
        scope.launch {
            storage.withLock {
                if (starts) passOpen = false
                val eraser = Eraser(at, REACH, pageAspect, mutableState.value.pens.eraserCuts)
                val waiting = mutableState.value.drafts.pendingOn(page).lastOrNull { it.isHitBy(at, REACH, pageAspect) }
                val saved = if (waiting == null) {
                    file.on(page).lastOrNull { it.annotation.isHitBy(at, REACH, pageAspect) }
                } else {
                    null
                }
                val rubbed = waiting ?: saved?.takeIf { file.erase(it) }?.annotation
                if (rubbed != null) {
                    mutableState.update { it.rubbed(rubbed, eraser, Rub(joins = passOpen, fromFile = waiting == null)) }
                    passOpen = true
                    journal.replace(book, mutableState.value.drafts.pending)
                }
            }
        }
    }

    /**
     * Takes one annotation out of the book's file. Undo draws it again. With [replacement] that
     * one takes its place, waiting to be saved, and one undo takes the whole change back.
     */
    fun erase(saved: SavedAnnotation, replacement: PageAnnotation? = null) {
        scope.launch {
            storage.withLock {
                if (file.erase(saved)) {
                    mutableState.update {
                        val drafts = it.drafts.without(saved.annotation, replacement)
                        it.copy(drafts = drafts, fileRevision = it.fileRevision + 1)
                    }
                    journal.replace(book, mutableState.value.drafts.pending)
                }
            }
        }
    }

    /** Drops one annotation still waiting to be saved, or puts [replacement] in its place. Undo brings it back. */
    fun discard(waiting: PageAnnotation, replacement: PageAnnotation? = null) =
        change { it.without(waiting, replacement) }

    /** Writes what is waiting into the book's file. The returned job ends when the file is written or has refused. */
    fun save(): Job =
        scope.launch {
            storage.withLock {
                val hadWork = mutableState.value.drafts.pending.isNotEmpty()
                val saved = saveWaiting(book, journal, file)
                mutableState.update {
                    when {
                        !saved -> it.copy(saveFailed = true)
                        hadWork ->
                            it.copy(drafts = it.drafts.saved(), fileRevision = it.fileRevision + 1, saveFailed = false)
                        else -> it.copy(saveFailed = false)
                    }
                }
            }
        }

    private fun change(step: (Drafts) -> Drafts) {
        mutableState.update { it.copy(drafts = step(it.drafts)) }
        scope.launch { storage.withLock { journal.replace(book, mutableState.value.drafts.pending) } }
    }

    private companion object {
        /** How close the eraser must come, as a fraction of the page's width. */
        const val REACH = 0.015f
    }
}

/** [gone] is erased, or changed into [replacement] when there is one. */
private fun Drafts.without(gone: PageAnnotation, replacement: PageAnnotation?): Drafts =
    if (replacement == null) erased(gone) else replaced(gone, replacement)

/** How one rub of the eraser is recorded: as part of the pass before it or not, and whether the file changed. */
private class Rub(val joins: Boolean, val fromFile: Boolean)

private fun DeskState.rubbed(gone: PageAnnotation, eraser: Eraser, rub: Rub): DeskState =
    copy(
        drafts = drafts.rubbed(gone, gone.leftBy(eraser), rub.joins),
        fileRevision = if (rub.fromFile) fileRevision + 1 else fileRevision,
    )

private fun DeskState.picked(tool: Tool): DeskState =
    copy(tool = tool, startingTool = if (tool == Tool.NONE) startingTool else tool)

/** The tool kept under [name], when it is one annotating can begin with. */
private fun toolNamed(name: String?): Tool? = Tool.entries.firstOrNull { it.name == name && it != Tool.NONE }
