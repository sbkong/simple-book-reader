package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.Palettes

/** The selection tool drags out a rectangle, or draws a free loop. */
internal fun Setting.selectBoxed(boxed: Boolean) = set(pens.more.copy(boxSelect = boxed))

/** Whether the selection tool also picks lines only partly inside its loop. */
internal fun Setting.takePartly(partly: Boolean) = set(pens.more.copy(partly = partly))

/** The size the style tool gives the lines it touches. */
internal fun Setting.styleSize(size: Int) = set(pens.more.copy(style = pens.more.style.copy(size = size)))

/** The colour the style tool gives the lines it touches. */
internal fun Setting.styleColor(color: InkColor) = set(pens.more.copy(style = pens.more.style.copy(color = color)))

internal fun Setting.stylePalette(): Palette =
    palette(pens.more.style.color, Palettes.INK) { set, color ->
        set.copy(more = set.more.copy(style = set.more.style.copy(color = color)))
    }

/** Whether a pen touching a page that is being read begins annotating. */
internal fun Setting.penStarts(starts: Boolean) = desk.set(pens.copy(penStarts = starts))

/** Whether the pen is kept for writing, so that on a page being read it turns nothing. */
internal fun Setting.penKept(kept: Boolean) = desk.set(pens.copy(penTurns = !kept))
