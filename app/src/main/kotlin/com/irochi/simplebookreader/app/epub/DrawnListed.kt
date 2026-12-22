package com.irochi.simplebookreader.app.epub

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.PointingOut
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.TiedStroke
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.EpubLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What the reader drew by hand in the book, as the list of what is marked in it shows it:
 * choosing a stroke goes to it and has it pointed out, and each can be deleted.
 */
class DrawnListed(
    val strokes: List<TiedStroke>,
    val onPick: (TiedStroke) -> Unit,
    val onRemove: (TiedStroke) -> Unit,
) {
    companion object {
        /** Nothing drawn, as in a book drawing is not offered on. */
        val NONE = DrawnListed(emptyList(), {}, {})
    }
}

/** One line of the list of what is marked in a book: a highlight, or a stroke drawn by hand. */
internal sealed interface ListedInBook {
    /** How far through the book it is. */
    val progress: Float

    /** What tells it from every other line. */
    val key: String

    class Marked(val highlight: EpubHighlight) : ListedInBook {
        override val progress get() = highlight.location.progress
        override val key get() = "marked-" + highlight.id
    }

    class Drawn(val stroke: TiedStroke) : ListedInBook {
        override val progress get() = stroke.location.progress
        override val key get() = "drawn-" + stroke.id
    }
}

/** Highlights and strokes in one list from the front of the book to the back; where two are as far in, as given. */
internal fun listedInBook(highlights: List<EpubHighlight>, strokes: List<TiedStroke>): List<ListedInBook> =
    (highlights.map(ListedInBook::Marked) + strokes.map(ListedInBook::Drawn)).sortedBy { it.progress }

/** "37% · Pen", with the line's colour before it. */
@Composable
internal fun DrawnRow(stroke: TiedStroke, drawn: DrawnListed) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { drawn.onPick(stroke) }
            .padding(start = 28.dp, end = 12.dp)
            .testTag(EpubTags.drawnListed(stroke.id)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(DOT.dp).clip(CircleShape).background(Color(stroke.stroke.color.argb)))
        val place = stringResource(R.string.epub_progress, stroke.location.percent)
        val kind = stringResource(LINE_NAMES.getValue(stroke.stroke.kind.family))
        Text("$place · $kind", Modifier.weight(1f).padding(start = 12.dp), maxLines = 1)
        IconButton(onClick = { drawn.onRemove(stroke) }) {
            Icon(LineIcons.Delete, stringResource(R.string.annotation_delete))
        }
    }
}

/** What the screen does when a stroke is chosen in the list: it sends the pages to a place, and puts the list away. */
internal class WhenChosen(val goTo: (EpubLocation) -> Unit, val listAway: () -> Unit)

/**
 * The strokes of [book] for the list: choosing one goes where it is, unless it is on screen
 * already, and has it pointed out once it is, and deleting one forgets it. Nothing where drawing is not offered.
 */
@Composable
internal fun drawnListed(drawn: EpubDrawn?, book: BookId, chosen: WhenChosen): DrawnListed =
    if (drawn == null) DrawnListed.NONE else listedOf(drawn, book, chosen)

@Composable
private fun listedOf(drawn: EpubDrawn, book: BookId, chosen: WhenChosen): DrawnListed {
    val strokes by keptIn(drawn, book)
    val deeds = ListedDeeds(drawn, book, rememberCoroutineScope(), chosen)
    return DrawnListed(strokes, deeds::pick, deeds::remove)
}

/** Every stroke kept in [book], and every later change. */
@Composable
private fun keptIn(drawn: EpubDrawn, book: BookId): State<List<TiedStroke>> =
    remember(drawn, book) { drawn.tools.strokes.of(book) }.collectAsStateWithLifecycle(emptyList())

/** What choosing a stroke in the list does, and deleting one. */
private class ListedDeeds(
    private val drawn: EpubDrawn,
    private val book: BookId,
    private val scope: CoroutineScope,
    private val chosen: WhenChosen,
) {
    /** Pages that show the stroke already are sent nowhere: sent, they would take what is drawn on them off first. */
    fun pick(stroke: TiedStroke) {
        if (!drawn.inked.sees(stroke.id)) chosen.goTo(stroke.location)
        chosen.listAway()
        drawn.askedFor = stroke.id
    }

    fun remove(stroke: TiedStroke) {
        val forgetting = scope.launch { drawn.tools.strokes.change(book, setOf(stroke.id), emptyList()) }
        check(!forgetting.isCancelled)
    }
}

/**
 * Has the stroke the reader chose in the list blink where it lies, once the pages have come to it
 * and it is on screen.
 */
@Composable
internal fun PointingOutDrawn(drawn: EpubDrawn) {
    PointingOut(drawn.pointed)
    LaunchedEffect(drawn.askedFor, drawn.inked.shown) { drawn.pointOutWhatWasAsked() }
}

/** The stroke asked for blinks if it is on screen by now, and is asked for no longer. */
private fun EpubDrawn.pointOutWhatWasAsked() {
    val found = inked.shown.firstOrNull { it.kept.id == askedFor } ?: return
    pointed.at(listOf(found.shown))
    askedFor = null
}

private val LINE_NAMES = mapOf(
    LineFamily.PEN to R.string.tool_pen,
    LineFamily.MARKER to R.string.tool_highlighter,
    LineFamily.TAPE to R.string.tool_tape,
)
