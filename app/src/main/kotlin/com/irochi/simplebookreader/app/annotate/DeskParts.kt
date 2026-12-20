package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Drafts
import com.irochi.simplebookreader.domain.annotation.Eraser
import com.irochi.simplebookreader.domain.annotation.Loop
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Shift
import com.irochi.simplebookreader.domain.annotation.asStrokesOfTheirOwn
import com.irochi.simplebookreader.domain.annotation.boxAround
import com.irochi.simplebookreader.domain.annotation.boxesByPage
import com.irochi.simplebookreader.domain.annotation.flipped
import com.irochi.simplebookreader.domain.annotation.isHitBy
import com.irochi.simplebookreader.domain.annotation.isTape
import com.irochi.simplebookreader.domain.annotation.moved
import com.irochi.simplebookreader.domain.annotation.otherStretchesAmong
import com.irochi.simplebookreader.domain.annotation.putDownOn
import com.irochi.simplebookreader.domain.annotation.reach
import com.irochi.simplebookreader.domain.annotation.restyledBy
import com.irochi.simplebookreader.domain.annotation.shiftWithinAll
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Picking lines out on a page and changing them together. Whatever is done to a selection is one
 * step to undo. The file's own lines among those picked become the reader's when they are changed.
 */
class SelectionDesk internal constructor(
    internal val core: DeskCore,
    private val named: () -> String = { UUID.randomUUID().toString() },
) {
    /** Picks the lines on [page] that [loop] goes round; the setting says whether a line partly inside counts. */
    fun select(page: PageIndex, loop: Loop) = selectAcross(listOf(page to loop))

    /**
     * Picks with one loop carried over several pages, given as it runs on each: what it goes round
     * on any of them is picked together. The first page that has something picked is the page the
     * selection is on, and what is picked on the others goes along with it.
     */
    fun selectAcross(loops: List<Pair<PageIndex, Loop>>) = core.inTurn {
        val partly = state.value.pens.more.partly
        val picked = loops.mapNotNull { (page, loop) -> pickedOn(page) { loop.picks(it, partly) } }
        state.update { it.copy(selection = together(picked)) }
    }

    /**
     * Picks every line, pen, highlighter and tape, the reader's and the file's alike, on the first
     * of these pages that has any. With two pages on screen the reader need not say which one
     * they mean when only one has been drawn on.
     */
    fun selectAll(onScreen: List<PageIndex>) = core.inTurn {
        val picked = onScreen.firstNotNullOfOrNull { page -> pickedOn(page) { it is PageAnnotation.Ink } }
        state.update { it.copy(selection = picked) }
    }


    fun clear() = core.state.update { it.copy(selection = null) }

    /** Gives every line picked the shape, place or look [to] makes of it. What is picked stays picked. */
    fun change(to: (PageAnnotation) -> PageAnnotation) = core.inTurn {
        val picked = state.value.selection
        if (picked != null) madeInto(picked, picked.all.map(to))
    }

    /**
     * What is picked has been made into [made], as when it is carried onto the page beside or
     * made larger over two pages: one step to undo, and [made] is what is picked from then on.
     * Nothing happens when what is picked is no longer [was].
     */
    fun becomes(was: Selection, made: List<PageAnnotation>) = core.inTurn { madeInto(was, made) }

    /** Takes what is picked off the page. */
    fun delete() = core.inTurn {
        val picked = state.value.selection
        if (picked != null) changeWithFile(picked.inFile) { it.changed(picked.all, emptyList()) }
    }

    /** Remembers what is picked so that it can be put down again, here or on another page. */
    fun copy() = core.state.update { it.copy(clipboard = it.selection?.all ?: it.clipboard) }

    fun cut() {
        copy()
        delete()
    }

    /**
     * Puts down what was copied, with its middle at [at] on [page] or as near as the pages allow.
     * A stroke copied whole is put down whole, a new stroke of its own: the stretches it had on
     * other pages go as many pages further on, where such a page is among those [onScreen]. What
     * was put down is picked, ready to be moved on.
     */
    fun paste(page: PageIndex, at: PagePoint, onScreen: List<PageIndex> = listOf(page)) = core.inTurn {
        val copied = state.value.clipboard
        val origin = copied.firstOrNull()?.page ?: page
        val laid = copied.putDownOn(page, origin) { there -> onScreen.any { it.value == there } }
        val box = boxAround(laid.filter { it.page == page })
        if (box != null) {
            val middle = Shift(at.x - (box.left + box.right) / 2, at.y - (box.top + box.bottom) / 2)
            val shift = shiftWithinAll(boxesByPage(laid), middle.dx, middle.dy)
            val put = laid.map { it.moved(shift) }.asStrokesOfTheirOwn(named)
            val (here, beside) = put.partition { it.page == page }
            changeWithFile(emptyList(), after = { it.copy(selection = Selection(page, here, beside = beside)) }) {
                it.changed(emptyList(), put)
            }
        }
    }
}

/**
 * Takes away from what is picked whatever a loop goes round, given as the loop runs on each page:
 * the rest stays picked. A stroke is taken away whole, as it is picked whole. Nothing happens
 * while nothing is picked.
 */
internal fun SelectionDesk.unpickAcross(loops: List<Pair<PageIndex, Loop>>) = core.inTurn {
    val was = state.value.selection
    if (was != null) {
        val partly = state.value.pens.more.partly
        val round = loops.mapNotNull { (page, loop) -> pickedOn(page) { loop.picks(it, partly) } }
        state.update { now -> now.copy(selection = was.without(round.flatMap { it.all })) }
    }
}

/**
 * The reader has turned to other pages. What was picked belongs to the pages it was picked on,
 * and is let go of; the steps taken belong to them too, and are forgotten, since taking one back
 * would change a page that is no longer in front of the reader. What is drawn stays as it is,
 * and so does what was copied.
 */
fun SelectionDesk.pagesTurned() =
    core.state.update { it.copy(drafts = Drafts.waiting(it.drafts.pending), selection = null) }

/** Lets go of what was copied: there is nothing to put down any more. */
internal fun SelectionDesk.forget() = core.state.update { it.copy(clipboard = emptyList()) }

/**
 * What was picked on several pages as one selection, held on the first of them; null when nothing
 * was picked. The file's own lines are picked on every one of the pages, as the reader's are.
 */
private fun together(picked: List<Selection>): Selection? {
    val first = picked.firstOrNull() ?: return null
    val others = picked.drop(1)
    val beside = (first.beside + others.flatMap { it.drawn + it.beside }).distinct()
    val inFile = first.inFile + others.flatMap { it.inFile }
    return first.copy(inFile = inFile, beside = beside.filter { it !in first.drawn })
}

/** [was], if it is still what is picked, gives way to [made] in one step, and [made] is picked. */
private suspend fun DeskCore.madeInto(was: Selection, made: List<PageAnnotation>) {
    if (state.value.selection == was) {
        changeWithFile(was.inFile, after = { it.copy(selection = was.of(made)) }) { it.changed(was.all, made) }
    }
}

/**
 * What [picks] takes of the page's lines, the reader's and the file's; null when it takes none. A
 * stroke is taken whole: with one stretch of it come all its others, on this page and on any other.
 */
private suspend fun DeskCore.pickedOn(page: PageIndex, picks: (PageAnnotation) -> Boolean): Selection? {
    val drafts = state.value.drafts
    val taken = drafts.pendingOn(page).filter(picks)
    val others = taken.otherStretchesAmong(drafts.pending)
    val drawn = drafts.pendingOn(page).filter { it in taken || it in others }
    val inFile = file.on(page).filter { picks(it.annotation) }
    return Selection(page, drawn, inFile, others.filter { it.page != page }).takeIf { it.all.isNotEmpty() }
}

/** Touching up what is already on a page. */
class TouchUps internal constructor(private val core: DeskCore) {
    /**
     * Gives the newest line the style tool touches the colour and thickness the tool is set to.
     * Like the eraser's, its touches from one touching down to the next are one step to undo.
     */
    fun restyleAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean = true) = core.inTurn {
        if (starts) passOpen = false
        val pens = state.value.pens
        fun styled(annotation: PageAnnotation) =
            (annotation as? PageAnnotation.Ink)?.let { it.copy(stroke = pens.restyled(it.stroke)) }
        val spot = Eraser(at, pens.reach(DeskCore.REACH), pageAspect, cuts = false)
        val found = newestAt(page, spot) { line -> styled(line).let { it != null && it != line } }
        if (found != null) {
            changeWithFile(found.inFile) { it.restyledBy(found.annotation, joins = passOpen, ::styled) }
            passOpen = true
        }
    }

    /**
     * Turns over the newest tape at the spot: one that covered shows what is under it, one that
     * showed it covers it again. Nothing happens where there is no tape. A style tool's touch and a
     * tape's turning take the whole stroke, on whatever pages it lies.
     */
    fun flipTapeAt(page: PageIndex, at: PagePoint, pageAspect: Float) = core.inTurn {
        val reach = state.value.pens.reach(TAPE_REACH)
        val found = newestAt(page, Eraser(at, reach, pageAspect, cuts = false)) { it.isTape }
        if (found != null) {
            changeWithFile(found.inFile) { drafts ->
                // A tape laid over two pages in one go is one tape: it turns over on both.
                val tape = listOf(found.annotation) + found.annotation.otherStretchesAmong(drafts.pending)
                drafts.changed(tape, tape.map { it.flipped() })
            }
        }
    }

    /** Whether a tape lies at the spot among those the reader laid, so that a tap there is for the tape. */
    fun tapeAt(page: PageIndex, at: PagePoint, pageAspect: Float): Boolean {
        val reach = core.state.value.pens.reach(TAPE_REACH)
        return core.state.value.drafts.pendingOn(page).any { it.isTape && it.isHitBy(at, reach, pageAspect) }
    }

    /** Lifts every tape for now, or lays them back. No tape is turned over by it. */
    /**
     * Lines just drawn have been given their final look, as when they are made as thick as the
     * text under them: each of [drawn] is now the one of [made] in the same place, within the
     * step that drew them.
     */
    fun fitted(drawn: List<PageAnnotation>, made: List<PageAnnotation>) = core.change { it.settled(drawn, made) }

    fun liftTapes(lifted: Boolean) = core.state.update { it.copy(tapesLifted = lifted) }

    /**
     * Takes every line off [pages] in one step: pen, highlighter and tape. Notes and marked text
     * stay. With two pages on the screen both are cleared, and one undo brings both back.
     */
    fun clearLines(pages: List<PageIndex>) = clear(pages) { it is PageAnnotation.Ink }

    fun clearLines(page: PageIndex) = clearLines(listOf(page))

    /** Takes every tape off [pages] in one step. */
    fun clearTapes(pages: List<PageIndex>) = clear(pages) { it.isTape }

    fun clearTapes(page: PageIndex) = clearTapes(listOf(page))

    private fun clear(pages: List<PageIndex>, goes: (PageAnnotation) -> Boolean) = core.inTurn {
        val inFile = pages.flatMap { page -> file.on(page).filter { goes(it.annotation) } }
        val waiting = pages.flatMap { page -> state.value.drafts.pendingOn(page).filter(goes) }
        val gone = waiting + inFile.map { it.annotation }
        if (gone.isNotEmpty()) changeWithFile(inFile) { it.changed(gone, emptyList()) }
    }

    private companion object {
        /** A tape is broad, so a tap need only land on it or close by. */
        const val TAPE_REACH = 0.03f
    }
}
