package com.irochi.simplebookreader.app.reader

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation

/**
 * How the small pictures are to look: the pages on screen in the reader ([showing]) are framed,
 * margins are cropped or not as in the reader, and what the reader has drawn ([drawnOn] a page) is
 * shown on its picture, as it is on the page itself.
 */
class PreviewLook(
    val showing: List<PageIndex>,
    val cropMargins: Boolean,
    val drawnOn: (PageIndex) -> List<PageAnnotation> = { emptyList() },
)
