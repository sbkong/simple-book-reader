package com.irochi.simplebookreader.app.annotate

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.Palettes
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.with

/** How the panel of the pens is shown: with the favourite pens or the kinds of pen, and at its full size or small. */
internal class PensShown(
    val favorites: MutableState<Boolean> = mutableStateOf(false),
    val small: MutableState<Small?> = mutableStateOf(null),
)

/**
 * What a panel of settings works with: the desk, the page-wide actions, [onClose] that puts the
 * panel away, and [ask] that opens the picker for any colour and tells the answer.
 */
internal class Setting(
    val state: DeskState,
    val desk: AnnotationDesk,
    val actions: ToolbarActions,
    val onClose: () -> Unit,
    val ask: (ColorAsked) -> Unit = {},
    private val shown: PensShown = PensShown(),
) {
    val pens: Pens get() = state.pens

    /** Whether the pen panel shows the favourite pens in place of the kinds of pen. */
    val favorites: MutableState<Boolean> get() = shown.favorites

    /** What the panel of the pens shows when it has been made small; null while it is its full size. */
    val small: MutableState<Small?> get() = shown.small

    /** The pen in use, or the highlighter in use. */
    fun kindOf(family: LineFamily): PenKind = if (family == LineFamily.MARKER) pens.markerType else pens.penType

    /** Takes [kind] into use among the pens or the highlighters, whichever it is one of. */
    fun use(kind: PenKind) =
        desk.set(if (kind.family == LineFamily.MARKER) pens.copy(markerType = kind) else pens.copy(penType = kind))

    fun set(tools: MoreTools) = desk.set(pens.copy(more = tools))

    /** Sets one kind of pen, highlighter or the tape. */
    fun setNib(kind: PenKind, nib: Nib) = desk.set(pens.with(kind, nib))

    /** Whether lines of [family] drawn nearly straight are made straight. */
    fun straighten(family: LineFamily, on: Boolean) =
        set(pens.more.copy(straight = pens.more.straight.with(family, on)))

    /** Whether lines of [family] are made as thick as the text under them is tall. */
    fun fitText(family: LineFamily, on: Boolean) = set(pens.more.copy(fitText = pens.more.fitText.with(family, on)))

    /** The pens after [color] was picked from the picker: given to what asked, and remembered. */
    fun remembering(color: InkColor, give: (Pens, InkColor) -> Pens): Pens =
        give(pens, color).let { it.copy(more = it.more.chose(color)) }

    /**
     * The colours to offer for something coloured [now]; [give] takes the colour chosen. A colour
     * picked from the picker for any colour is also remembered among those picked last.
     */
    fun palette(now: InkColor, pages: List<List<InkColor>>, give: (Pens, InkColor) -> Pens): Palette =
        Palette(pages, pens.more.recent, now) {
            ask(ColorAsked(now, pens.more.recent) { picked -> desk.set(remembering(picked, give)) })
        }

    /** Picks every line on the page on screen, and the panel is done with. */
    fun selectEverything() {
        desk.selecting.selectAll(actions.pages())
        onClose()
    }
}
