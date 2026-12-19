package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.boxOnPage
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlinx.coroutines.delay

/**
 * What the reader asked to be shown where it is, by choosing it in the list of what is drawn in
 * the book. It blinks: it goes out and comes back a few times, so that the eye finds it among
 * everything else on its page, and then it is left as it was. What was in the book's file all
 * along is part of the page's picture and cannot go out; a frame around it blinks instead.
 */
@Stable
class PointedOut {
    /** What is being pointed out: the annotation chosen, and every other stretch of its stroke. */
    var marks: List<PageAnnotation> by mutableStateOf(emptyList())
        private set

    /** Whether what is pointed out is of the book's file, and so framed rather than put out. */
    private var ofFile: Boolean by mutableStateOf(false)

    /** Whether a blink is on just now: what blinks is out, or its frame is there. */
    var blinked: Boolean by mutableStateOf(false)
        private set

    /** Counts the times something was asked for, so that asking for the same thing again blinks again. */
    var asked: Int by mutableIntStateOf(0)
        private set

    fun at(annotations: List<PageAnnotation>, ofFile: Boolean = false) {
        marks = annotations
        this.ofFile = ofFile
        asked++
    }

    /** What is out of sight just now: what the reader drew and is pointed out, for as long as a blink lasts. */
    val out: List<PageAnnotation> get() = if (blinked && !ofFile) marks else emptyList()

    /** What has a frame around it just now: what is of the book's file, for as long as a blink lasts. */
    val framed: List<PageAnnotation> get() = if (blinked && ofFile) marks else emptyList()

    /** [shown] without what is out of sight just now; [shown] itself while nothing of it is. */
    fun leftOf(shown: List<PageAnnotation>): List<PageAnnotation> {
        val gone = out
        return if (shown.none { it in gone }) shown else shown.filter { it !in gone }
    }

    /**
     * Blinks, once the page has had a moment to come up. Asked for something else meanwhile,
     * this is cancelled and begun anew for that.
     */
    suspend fun blink() {
        if (marks.isEmpty()) return
        try {
            delay(PAGE_COMES_MILLIS)
            repeat(BLINKS) {
                blinked = true
                delay(OUT_MILLIS)
                blinked = false
                delay(BACK_MILLIS)
            }
            marks = emptyList()
        } finally {
            blinked = false
        }
    }

    private companion object {
        const val BLINKS = 3
        const val PAGE_COMES_MILLIS = 300L
        const val OUT_MILLIS = 250L
        const val BACK_MILLIS = 350L
    }
}

/** Null where nothing is pointed out, as on a page shown on its own in a test. */
val LocalPointedOut = compositionLocalOf<PointedOut?> { null }

/** Blinks what is pointed out, each time something is. */
@Composable
fun PointingOut(pointed: PointedOut) {
    LaunchedEffect(pointed, pointed.asked) { pointed.blink() }
}

/**
 * The frame around what is pointed out on [page] and cannot go out itself, for as long as a blink
 * lasts: laid over the page's picture, of which [part] is shown, in the colour of the theme
 * whatever the paper.
 */
@Composable
fun PointedOutOn(page: PageIndex, part: ContentBounds, modifier: Modifier = Modifier) {
    val pointed = LocalPointedOut.current ?: return
    val colour = MaterialTheme.colorScheme.primary
    val place = PagePlacement(part)
    Canvas(modifier.testTag(pointedOutTag(page))) {
        pointed.framed.filter { it.page == page }.forEach { found ->
            found.boxOnPage(place.aspect(size))?.let { drawMarkAround(place.onPicture(it, size), colour) }
        }
    }
}

/** A round-cornered frame a little way out from [box], lightly filled, so that a thin line is found as well. */
private fun DrawScope.drawMarkAround(box: Rect, colour: Color) {
    val around = box.inflate(MARK_ROOM.dp.toPx())
    val round = CornerRadius(MARK_ROUND.dp.toPx())
    drawRoundRect(colour.copy(alpha = MARK_FILL), around.topLeft, around.size, round)
    drawRoundRect(colour, around.topLeft, around.size, round, style = Stroke(MARK_LINE.dp.toPx()))
}

/** The name UI tests find the mark on a page by. */
fun pointedOutTag(page: PageIndex) = "annotate-pointed-out-${page.pageNumber}"

private const val MARK_ROOM = 8
private const val MARK_ROUND = 8
private const val MARK_LINE = 2.5f
private const val MARK_FILL = 0.18f
