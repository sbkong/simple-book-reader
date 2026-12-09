package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex

/**
 * What the reader has drawn since the book was last saved, and the steps that can be undone.
 * [pending] is waiting to be written into the file.
 */
data class Drafts(
    val pending: List<PageAnnotation>,
    private val done: List<Step>,
    private val undone: List<Step>,
) {
    val canUndo: Boolean get() = done.isNotEmpty()
    val canRedo: Boolean get() = undone.isNotEmpty()

    fun pendingOn(page: PageIndex): List<PageAnnotation> = pending.filter { it.page == page }

    fun drew(annotation: PageAnnotation) = did(Step.Drew(annotation))

    /**
     * The reader erased [annotation]. If it was still pending it stops waiting; if it was already
     * in the file, the caller has removed it there, and undoing this draws it again.
     */
    fun erased(annotation: PageAnnotation) = did(Step.Erased(annotation))

    /**
     * The reader changed [old] into [new], as when a note gets other words. It is one step: undo
     * brings [old] back and takes [new] away together. Where [old] came from is as with [erased].
     */
    fun replaced(old: PageAnnotation, new: PageAnnotation) = did(Step.Replaced(old, new))

    fun undo(): Drafts {
        val step = done.lastOrNull() ?: return this
        return Drafts(step.undoneOn(pending), done.dropLast(1), undone + step)
    }

    fun redo(): Drafts {
        val step = undone.lastOrNull() ?: return this
        return Drafts(step.doneOn(pending), done + step, undone.dropLast(1))
    }

    /** Everything pending has been written into the file: nothing waits and nothing can be undone. */
    fun saved(): Drafts = NONE

    private fun did(step: Step) = Drafts(step.doneOn(pending), done + step, undone = emptyList())

    /** One thing the reader did. */
    sealed interface Step {
        val annotation: PageAnnotation

        fun doneOn(pending: List<PageAnnotation>): List<PageAnnotation>

        fun undoneOn(pending: List<PageAnnotation>): List<PageAnnotation>

        data class Drew(override val annotation: PageAnnotation) : Step {
            override fun doneOn(pending: List<PageAnnotation>) = pending + annotation

            override fun undoneOn(pending: List<PageAnnotation>) = pending - annotation
        }

        data class Erased(override val annotation: PageAnnotation) : Step {
            override fun doneOn(pending: List<PageAnnotation>) = pending - annotation

            override fun undoneOn(pending: List<PageAnnotation>) = pending + annotation
        }

        /** [annotation] took the place of [old]. */
        data class Replaced(val old: PageAnnotation, override val annotation: PageAnnotation) : Step {
            override fun doneOn(pending: List<PageAnnotation>) = pending - old + annotation

            override fun undoneOn(pending: List<PageAnnotation>) = pending - annotation + old
        }
    }

    companion object {
        val NONE = Drafts(emptyList(), emptyList(), emptyList())

        /** What was left waiting when the book was last open: still waiting, with no steps to undo. */
        fun waiting(annotations: List<PageAnnotation>) = Drafts(annotations, emptyList(), emptyList())
    }
}
