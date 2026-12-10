package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.Pens

/** What a panel of settings works with. [onDone] closes it after a choice that finishes the job. */
internal class Setting(
    val state: DeskState,
    val desk: AnnotationDesk,
    val actions: ToolbarActions,
    val onDone: () -> Unit,
) {
    val pens: Pens get() = state.pens

    fun set(tools: MoreTools) = desk.set(pens.copy(more = tools))

    /** Whether the selection tool also picks lines only partly inside its loop. */
    fun takePartly(partly: Boolean) = set(pens.more.copy(partly = partly))

    /** Picks every line on the page on screen, and the panel is done with. */
    fun selectEverything() {
        desk.selecting.selectAll(actions.page())
        onDone()
    }
}
