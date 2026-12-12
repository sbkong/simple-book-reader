package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.hex

/**
 * The colours a tool can be given: pages of them, before those the colours the reader picked
 * last, and which one the tool has now. [onOther] opens the picker for any colour at all.
 */
internal class Palette(
    val pages: List<List<InkColor>>,
    val recent: List<InkColor>,
    val chosen: InkColor?,
    val onOther: () -> Unit,
) {
    /** The colours on a page, counting the colours picked last as page 0. */
    fun on(page: Int): List<InkColor> = if (page == 0) recent else pages[page - 1]

    /** Whether [color] is the one the tool has now. */
    fun has(color: InkColor): Boolean = chosen?.hex() == color.hex()
}
