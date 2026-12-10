package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.AnnotationsPicture
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.paper
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.PixelSize

/** Every page of the book as a small picture, drawn as it scrolls into view. Choosing a picture calls [onPick]. */
@Composable
fun PagePreviews(pages: PageSource, pageCount: PageCount, look: PreviewLook, onPick: (PageIndex) -> Unit) {
    val showing = look.showing
    val cropMargins = look.cropMargins
    val paper = LocalPaper.current
    val box = with(LocalDensity.current) { PixelSize(PREVIEW_WIDTH.dp.roundToPx(), PREVIEW_HEIGHT.dp.roundToPx()) }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = (PREVIEW_WIDTH + SPACING).dp),
        contentPadding = PaddingValues(SPACING.dp),
        horizontalArrangement = Arrangement.spacedBy(SPACING.dp),
        verticalArrangement = Arrangement.spacedBy(SPACING.dp),
    ) {
        items((0 until pageCount.value).map(::PageIndex), key = { it.value }) { page ->
            val isShowing = page in showing
            val frame = if (isShowing) MaterialTheme.colorScheme.primary else Color.Transparent
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(page) }
                    .semantics { selected = isShowing }
                    .testTag(BookTags.pagePreview(page)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.height(PREVIEW_HEIGHT.dp).border(FRAME.dp, frame), contentAlignment = Alignment.Center) {
                    Box(Modifier.paper(paper)) {
                        PageImage(pages, PageRequest(page, cropMargins, zoomScale = 1f), box)
                        DrawnOnPreview(pages, page to cropMargins, look.drawnOn(page))
                    }
                }
                Text(page.pageNumber.toString(), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** The reader's annotations laid over a page's small picture, placed as on the page itself. */
@Composable
private fun BoxScope.DrawnOnPreview(pages: PageSource, shown: Pair<PageIndex, Boolean>, drawn: List<PageAnnotation>) {
    if (drawn.isEmpty()) return
    val part by produceState(ContentBounds.WHOLE_PAGE, pages, shown) {
        value = pages.partShown(shown.first, shown.second)
    }
    AnnotationsPicture(drawn, part, Modifier.matchParentSize().testTag(BookTags.previewInk(shown.first)))
}

private const val PREVIEW_WIDTH = 120
private const val PREVIEW_HEIGHT = 170
private const val SPACING = 12
private const val FRAME = 2
