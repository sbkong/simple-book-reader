package com.irochi.simplebookreader.app.annotate

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * A page's annotations painted once, away from the thread that draws the screen, and then shown
 * as pictures. A page with many lines is then not drawn line by line in the frames in which a
 * turn begins and ends, which is what made such a page stutter as it turned.
 *
 * There are two pictures, because the two kinds of annotation are laid on the page differently:
 * [marking] holds what is see-through, a highlighter's lines and the like, and is multiplied with
 * the page so that letters under it stay dark; [solid] holds what covers, and is laid over that.
 * Either is missing when the page has nothing of its kind. [of] and [room] say what the pictures
 * are of and how large.
 */
internal class InkPicture(
    val of: List<PageAnnotation>,
    val room: IntSize,
    val marking: ImageBitmap?,
    val solid: ImageBitmap?,
)

/**
 * Where and when pictures of annotations are painted: on [on], once the annotations have been
 * left alone for [afterMillis], so that a page being written on is not painted anew for every
 * line. Tests paint at once, so that the pictures are there when a page is looked at.
 */
internal class InkWork(val on: CoroutineDispatcher = Dispatchers.Default, val afterMillis: Long = SETTLED)

internal val LocalInkWork = compositionLocalOf { InkWork() }

/**
 * What pictures are painted of: the annotations, where they lie on the page, and how large the
 * page's picture is. A room of no size asks for no pictures, as does a page with no annotations.
 */
internal class InkWanted(val annotations: List<PageAnnotation>, val place: PagePlacement, val room: IntSize) {
    val nothing: Boolean get() = annotations.isEmpty() || room.width == 0 || room.height == 0

    /**
     * The annotations in the order they lie on the page, drawn one by one: what is see-through
     * first and what covers over it, as the pictures have them. A tape hides a highlighter's line
     * drawn after it as well.
     */
    val asTheyLie: List<PageAnnotation> by lazy { annotations.sortedBy { !it.seeThrough } }
}

/** The pictures of what is [wanted], once they have been painted; until then, none. */
@Composable
internal fun inkPictureOf(wanted: InkWanted, key: Any): State<InkPicture?> {
    val density = LocalDensity.current
    val work = LocalInkWork.current
    return produceState<InkPicture?>(null, wanted.annotations, key, wanted.room) {
        value = null
        if (!wanted.nothing) {
            delay(work.afterMillis)
            value = withContext(work.on) { painted(wanted, density) }
        }
    }
}

/** Paints every annotation once, the see-through ones into one picture and the others into another. */
internal fun painted(wanted: InkWanted, density: Density): InkPicture {
    val (marking, solid) = wanted.annotations.partition { it.seeThrough }
    val painter = Painter(wanted, density)
    return InkPicture(wanted.annotations, wanted.room, painter.imageOf(marking), painter.imageOf(solid))
}

private class Painter(private val wanted: InkWanted, private val density: Density) {
    /** A picture as large as the page's, with [annotations] painted on nothing; none when there are none. */
    fun imageOf(annotations: List<PageAnnotation>): ImageBitmap? {
        if (annotations.isEmpty()) return null
        val room = wanted.room
        val image = Bitmap.createBitmap(room.width, room.height, Bitmap.Config.ARGB_8888).asImageBitmap()
        val whole = Size(room.width.toFloat(), room.height.toFloat())
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), whole) {
            annotations.forEach { draw(it, wanted.place) }
        }
        return image
    }
}

/**
 * Whether the page shows through the annotation: a highlighter's line or marked text, however
 * strongly it marks, as against anything that covers.
 */
internal val PageAnnotation.seeThrough: Boolean
    get() = when (this) {
        is PageAnnotation.Ink -> stroke.kind.family == LineFamily.MARKER
        is PageAnnotation.Highlight -> true
        is PageAnnotation.Note -> false
    }

/** Shows the annotations from their pictures when those are of just these in just this size, and else line by line. */
internal fun DrawScope.drawKept(picture: InkPicture?, wanted: InkWanted) {
    val fits = picture != null && picture.of === wanted.annotations && picture.room == wanted.room
    if (fits) {
        picture.marking?.let { drawImage(it, blendMode = wanted.place.marks) }
        picture.solid?.let { drawImage(it) }
    } else {
        wanted.asTheyLie.forEach { draw(it, wanted.place) }
    }
}

private const val SETTLED = 400L
