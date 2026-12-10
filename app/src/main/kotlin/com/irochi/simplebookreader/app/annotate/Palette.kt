package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.InkColor

/**
 * The colours a tool can be given: pages of them, before those the colours the reader picked
 * last, and which one the tool has now. [onOther] opens the picker for any colour at all.
 */
internal class Palette(
    val pages: List<List<InkColor>>,
    val recent: List<InkColor>,
    val chosen: InkColor?,
    val onOther: () -> Unit,
)
