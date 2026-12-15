package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Eraser
import com.irochi.simplebookreader.domain.annotation.Loop
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Shift
import com.irochi.simplebookreader.domain.annotation.boxAround
import com.irochi.simplebookreader.domain.annotation.flipped
import com.irochi.simplebookreader.domain.annotation.isHitBy
import com.irochi.simplebookreader.domain.annotation.isTape
import com.irochi.simplebookreader.domain.annotation.moved
import kotlinx.coroutines.flow.update

/**
 * Picking lines out on a page and changing them together. Whatever is done to a selection is one
 * step to undo. The file's own lines among those picked become the reader's when they are changed.
 */
class SelectionDesk internal constructor(private val core: DeskCore) {
    /** Picks the lines on [page] that [loop] goes round; the setting says whether a line partly inside counts. */
    fun select(page: PageIndex, loop: Loop) = pickOn(page) { loop.picks(it, core.state.value.pens.more.partly) }

    /**
     * Picks every line, pen, highlighter and tape, the reader's and the file's alike, on the first
     * of these pages that has any. With two pages on screen the reader need not say which one
     * they mean when only one has been drawn on.
     */
    fun selectAll(onScreen: List<PageIndex>) = core.inTurn {
        val picked = onScreen.firstNotNullOfOrNull { page -> pickedOn(page) { it is PageAnnotation.Ink } }
        state.update { it.copy(selection = picked) }
    }

    private fun pickOn(page: PageIndex, picks: (PageAnnotation) -> Boolean) = core.inTurn {
        val picked = pickedOn(page, picks)
        state.update { it.copy(selection = picked) }
    }


    fun clear() = core.state.update { it.copy(selection = null) }

    /** Gives every line picked the shape, place or look [to] makes of it. What is picked stays picked. */
    fun change(to: (PageAnnotation) -> PageAnnotation) = core.inTurn {
        val picked = state.value.selection
        if (picked != null) {
            val changed = picked.all.map(to)
            changeWithFile(picked.inFile, after = { it.copy(selection = Selection(picked.page, changed)) }) {
                it.changed(picked.all, changed)
            }
        }
    }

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
     * Puts down what was copied, with its middle at [at] on [page] or as near as the page allows.
     * What was put down is picked, ready to be moved on.
     */
    fun paste(page: PageIndex, at: PagePoint) = core.inTurn {
        val copied = state.value.clipboard
        val box = boxAround(copied)
        if (box != null) {
            val shift = box.shiftWithin(at.x - (box.left + box.right) / 2, at.y - (box.top + box.bottom) / 2)
            val put = copied.map { it.on(page).moved(Shift(shift.dx, shift.dy)) }
            changeWithFile(emptyList(), after = { it.copy(selection = Selection(page, put)) }) {
                it.changed(emptyList(), put)
            }
        }
    }
}

/** What [picks] takes of the page's lines, the reader's and the file's; null when it takes none. */
private suspend fun DeskCore.pickedOn(page: PageIndex, picks: (PageAnnotation) -> Boolean): Selection? {
    val drawn = state.value.drafts.pendingOn(page).filter(picks)
    val inFile = file.on(page).filter { picks(it.annotation) }
    return Selection(page, drawn, inFile).takeIf { it.all.isNotEmpty() }
}

private fun PageAnnotation.on(page: PageIndex): PageAnnotation = when (this) {
    is PageAnnotation.Ink -> copy(page = page)
    is PageAnnotation.Highlight -> copy(page = page)
    is PageAnnotation.Note -> copy(page = page)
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
        val spot = Eraser(at, DeskCore.REACH, pageAspect, cuts = false)
        val found = newestAt(page, spot) { line -> styled(line).let { it != null && it != line } }
        if (found != null) {
            val restyled = listOfNotNull(styled(found.annotation))
            changeWithFile(found.inFile) { it.rubbed(found.annotation, restyled, joins = passOpen) }
            passOpen = true
        }
    }

    /**
     * Turns over the newest tape at the spot: one that covered shows what is under it, one that
     * showed it covers it again. Nothing happens where there is no tape.
     */
    fun flipTapeAt(page: PageIndex, at: PagePoint, pageAspect: Float) = core.inTurn {
        val found = newestAt(page, Eraser(at, TAPE_REACH, pageAspect, cuts = false)) { it.isTape }
        if (found != null) changeWithFile(found.inFile) { it.replaced(found.annotation, found.annotation.flipped()) }
    }

    /** Whether a tape lies at the spot among those the reader laid, so that a tap there is for the tape. */
    fun tapeAt(page: PageIndex, at: PagePoint, pageAspect: Float): Boolean =
        core.state.value.drafts.pendingOn(page).any { it.isTape && it.isHitBy(at, TAPE_REACH, pageAspect) }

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
