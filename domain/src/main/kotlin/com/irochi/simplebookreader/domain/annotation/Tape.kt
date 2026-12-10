package com.irochi.simplebookreader.domain.annotation

/** Whether the line is a tape that hides what is under it. */
val Stroke.covers: Boolean get() = kind == PenKind.TAPE && color.argb ushr ALPHA_SHIFT == SOLID

/**
 * The tape turned over: one that covered lets what is under it show through, and one that showed
 * it covers it again. A line that is not a tape stays as it is.
 */
fun Stroke.flipped(): Stroke {
    val alpha = if (covers) FAINT else SOLID
    return if (kind == PenKind.TAPE) copy(color = InkColor((alpha shl ALPHA_SHIFT) or (color.argb and RGB))) else this
}

/** The line in another colour, as strong or as see-through as it was. */
fun Stroke.recoloured(to: InkColor): Stroke = copy(color = InkColor((color.argb and RGB.inv()) or (to.argb and RGB)))

/** The annotation with its tape turned over, if it is a tape. */
fun PageAnnotation.flipped(): PageAnnotation = if (this is PageAnnotation.Ink) copy(stroke = stroke.flipped()) else this

/** True when the annotation is a tape, whichever way up. */
val PageAnnotation.isTape: Boolean get() = (this as? PageAnnotation.Ink)?.stroke?.kind == PenKind.TAPE

private const val ALPHA_SHIFT = 24
private const val SOLID = 0xFF
private const val FAINT = 0x40
private const val RGB = 0x00FFFFFF
