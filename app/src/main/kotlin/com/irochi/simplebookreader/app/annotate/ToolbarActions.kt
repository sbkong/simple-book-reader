package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.PageIndex

/**
 * What the tool box does that is not the desk's: turning pages and finishing, which the reader
 * does from the tool box while a tool has the finger. [page] is the page on screen, which "select
 * everything" and "clear the page" are about; with two pages on screen it is the first.
 */
class ToolbarActions(
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onDone: () -> Unit,
    val page: () -> PageIndex = { PageIndex(0) },
    /** Every page on screen, from the first; "select everything" takes the first of them that has lines. */
    val pages: () -> List<PageIndex> = { listOf(page()) },
)
