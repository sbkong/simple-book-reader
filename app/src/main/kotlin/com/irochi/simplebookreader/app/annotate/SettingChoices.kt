package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.Erasable
import com.irochi.simplebookreader.domain.annotation.FavoritePen
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.Palettes
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.TapePattern

// What each choice in a panel does to the settings. Kept apart from the panels so that the panels only lay things out.

/** A new size for one kind of pen, highlighter or the tape. */
internal fun Setting.resize(kind: PenKind, size: Int) = setNib(kind, pens.nibOf(kind).copy(size = size))

/** How strongly a highlighter marks. */
internal fun Setting.strengthen(kind: PenKind, strength: Int) = setNib(kind, pens.nibOf(kind).copy(strength = strength))

/** A new colour for one kind. A plain colour chosen for the tape also takes its pattern off. */
internal fun Setting.recolor(kind: PenKind, color: InkColor) =
    desk.set(pens.with(kind, pens.nibOf(kind).copy(color = color)))

/** The colours to offer for one kind of pen, highlighter or the tape. */
internal fun Setting.paletteOf(kind: PenKind, pages: List<List<InkColor>> = Palettes.INK): Palette =
    palette(pens.nibOf(kind).color, pages) { set, color -> set.with(kind, set.nibOf(kind).copy(color = color)) }

internal fun Setting.penOnly(only: Boolean) = desk.set(pens.copy(penOnly = only))

/** Keeps the pen or the highlighter in use, as it is set now, among the favourite pens. */
internal fun Setting.keepPen(family: LineFamily = LineFamily.PEN) =
    set(pens.more.keeping(FavoritePen(kindOf(family), pens.nibOf(kindOf(family)))))

/** Takes up a favourite pen: its kind comes into use, set as it was kept, and its tool comes into hand. */
internal fun Setting.takeUp(pen: FavoritePen) {
    val marker = pen.kind.family == LineFamily.MARKER
    val set = pens.with(pen.kind, pen.nib)
    desk.set(if (marker) set.copy(markerType = pen.kind) else set.copy(penType = pen.kind))
    desk.pick(if (marker) Tool.HIGHLIGHTER else Tool.PEN)
}

/** The eraser takes whole lines, or with [cuts] only the part under it. */
internal fun Setting.cut(cuts: Boolean) = desk.set(pens.copy(eraserCuts = cuts))

/** Keeps the eraser to [what] when [on]; switched off, it takes everything again. */
internal fun Setting.eraseOnly(what: Erasable, on: Boolean) =
    set(pens.more.copy(erases = if (on) what else Erasable.ALL))

/** The tape printed with [pattern], or plain when there is none. */
internal fun Setting.printTape(pattern: TapePattern?) = set(pens.more.copy(tapePattern = pattern))
