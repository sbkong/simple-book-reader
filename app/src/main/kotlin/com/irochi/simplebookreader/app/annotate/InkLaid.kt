package com.irochi.simplebookreader.app.annotate

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.BlendMode
import com.irochi.simplebookreader.app.common.onDarkPaper
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.reading.Paper

/**
 * How what is drawn lies on its page. A page of a book with pages is a picture of dark ink on
 * white paper, and it and what is drawn on it are given the look of the paper together. The pages
 * of an EPUB come in that look already, drawn by the engine: what is drawn lies over them as it
 * is to be seen, with nothing between it and the page.
 */
enum class InkLaid {
    WITH_ITS_PAGE,
    OVER_A_PAGE_IN_ITS_LOOK,
    ;

    /**
     * The annotations as they are to be drawn on [paper]. Over a page that is dark already, a
     * line that covers takes the colour it is seen in on dark paper; what marks stays as it is.
     */
    internal fun asDrawnOn(paper: Paper, annotations: List<PageAnnotation>): List<PageAnnotation> = when {
        this == WITH_ITS_PAGE -> asMarkedOn(paper, annotations)
        paper == Paper.DARK -> annotations.map(::asSeenOnDarkPaper)
        else -> annotations
    }

    /**
     * How what marks is laid on what is under it, so that letters stay as they were: multiplied,
     * which leaves dark letters dark; over a page that is dark already screened, which leaves
     * light letters light.
     */
    internal fun marks(paper: Paper): BlendMode =
        if (this == OVER_A_PAGE_IN_ITS_LOOK && paper == Paper.DARK) BlendMode.Screen else BlendMode.Multiply
}

private fun asSeenOnDarkPaper(annotation: PageAnnotation): PageAnnotation =
    if (annotation is PageAnnotation.Ink && !annotation.seeThrough) {
        annotation.copy(stroke = annotation.stroke.copy(color = InkColor(onDarkPaper(annotation.stroke.color.argb))))
    } else {
        annotation
    }

/** With its page, unless told otherwise: so it is in every book with pages. */
val LocalInkLaid = compositionLocalOf { InkLaid.WITH_ITS_PAGE }
