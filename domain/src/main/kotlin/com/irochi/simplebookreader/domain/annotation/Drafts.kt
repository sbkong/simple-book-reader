package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex

/**
 * What the reader has drawn in a book, and the steps taken since the book was opened that can be
 * undone and redone. [pending] is all of it: the app keeps it, and it goes into a PDF only when
 * one is exported.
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

    /**
     * The eraser took [gone] away and left [left] of it. With [joins] this belongs to the same
     * pass of the eraser as the step before, and the two are undone together: however many times
     * the eraser rubbed on its way, one undo brings everything back as it was before the pass.
     */
    fun rubbed(gone: PageAnnotation, left: List<PageAnnotation>, joins: Boolean): Drafts {
        val before = done.lastOrNull() as? Step.Rubbed
        if (!joins || before == null) return did(Step.Rubbed(listOf(gone), left))
        return Drafts(pending - gone + left, done.dropLast(1) + before.then(gone, left), undone = emptyList())
    }

    /**
     * The reader changed several annotations at once, as when a selection is moved or recoloured:
     * [gone] give way to [added] in one step, and one undo brings them back as they were. One of
     * [gone] that is not the reader's but the file's own is the caller's to take out of sight.
     */
    fun changed(gone: List<PageAnnotation>, added: List<PageAnnotation>): Drafts = did(Step.Rubbed(gone, added))

    fun undo(): Drafts {
        val step = done.lastOrNull() ?: return this
        return Drafts(step.undoneOn(pending), done.dropLast(1), undone + step)
    }

    fun redo(): Drafts {
        val step = undone.lastOrNull() ?: return this
        return Drafts(step.doneOn(pending), done + step, undone.dropLast(1))
    }

    private fun did(step: Step) = Drafts(step.doneOn(pending), done + step, undone = emptyList())

    /**
     * Lines just drawn have since been given their final look, as when they are made as thick as
     * the text under them: each of [drawn] is now the one of [made] in the same place. It is no
     * step of its own: the step that drew them now draws them as made. Nothing happens when one
     * of them is no longer there, taken back or rubbed out in the meantime.
     */
    fun settled(drawn: List<PageAnnotation>, made: List<PageAnnotation>): Drafts {
        if (drawn.size != made.size || !pending.containsAll(drawn)) return this
        val now = drawn.zip(made).toMap()
        return Drafts(pending.map { now[it] ?: it }, done.map { it.with(now) }, undone)
    }

    /** One thing the reader did. */
    sealed interface Step {
        fun doneOn(pending: List<PageAnnotation>): List<PageAnnotation>

        fun undoneOn(pending: List<PageAnnotation>): List<PageAnnotation>

        /** The same step with every annotation it brought that [now] has another for given as that other. */
        fun with(now: Map<PageAnnotation, PageAnnotation>): Step = this

        data class Drew(val annotation: PageAnnotation) : Step {
            override fun doneOn(pending: List<PageAnnotation>) = pending + annotation

            override fun undoneOn(pending: List<PageAnnotation>) = pending - annotation

            override fun with(now: Map<PageAnnotation, PageAnnotation>) = Drew(now[annotation] ?: annotation)
        }

        data class Erased(val annotation: PageAnnotation) : Step {
            override fun doneOn(pending: List<PageAnnotation>) = pending - annotation

            override fun undoneOn(pending: List<PageAnnotation>) = pending + annotation
        }

        /** [annotation] took the place of [old]. */
        data class Replaced(val old: PageAnnotation, val annotation: PageAnnotation) : Step {
            override fun doneOn(pending: List<PageAnnotation>) = pending - old + annotation

            override fun undoneOn(pending: List<PageAnnotation>) = pending - annotation + old
        }

        /**
         * Several annotations giving way to others: one pass of the eraser and the pieces it left, or a
         * change to a selection.
         */
        data class Rubbed(val gone: List<PageAnnotation>, val left: List<PageAnnotation>) : Step {
            override fun doneOn(pending: List<PageAnnotation>) = pending - gone.toSet() + left

            override fun undoneOn(pending: List<PageAnnotation>) = pending - left.toSet() + gone

            override fun with(now: Map<PageAnnotation, PageAnnotation>) = Rubbed(gone, left.map { now[it] ?: it })

            /** The pass went on: a piece it had left may go again, and whatever else it meets goes too. */
            fun then(alsoGone: PageAnnotation, alsoLeft: List<PageAnnotation>): Rubbed {
                val aPieceOfThisPass = alsoGone in left
                val goneNow = if (aPieceOfThisPass) gone else gone + alsoGone
                return Rubbed(goneNow, left - alsoGone + alsoLeft)
            }
        }
    }

    companion object {
        val NONE = Drafts(emptyList(), emptyList(), emptyList())

        /** What was left waiting when the book was last open: still waiting, with no steps to undo. */
        fun waiting(annotations: List<PageAnnotation>) = Drafts(annotations, emptyList(), emptyList())
    }
}
