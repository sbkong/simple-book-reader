package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.Nib
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What a slider is for and how it is found: its name for screen readers and its tag for tests.
 * With a [tint] it sets how strongly that colour marks, and shows the colour growing along its
 * track. [upright] it stands on end, with more at the top. It runs [through] numbers of its own
 * where they are not a pen's sizes.
 */
internal class Sliding(
    val name: Int,
    val tag: String,
    val tint: Color? = null,
    val upright: Boolean = false,
    val through: Numbers = Numbers(),
) {
    val numbers: IntRange get() = through.range
    val live: Boolean get() = through.live
}

/**
 * The numbers a slider runs through: from the least of [range] to the most, a sign at either end
 * taking it one [step]. A [live] one tells every move of its thumb at once. Where the slider
 * [comes] at one of them, that place is marked on its track, and a thumb slid close settles there.
 */
internal class Numbers(
    val range: IntRange = Nib.SIZES,
    val step: Int = 1,
    val live: Boolean = false,
    val comes: Int? = null,
)

/**
 * The app's one slider: a number set by sliding, or a step at a time with the signs at its ends.
 * The number rides on the thumb, and the thumb is taken hold of anywhere along a band well wider
 * than it looks. A pen's size or strength is told to [onChange] once the finger lets go, or at
 * each step, so that one change of setting is made of one slide; a [Sliding.live] slider, as the
 * settings have, tells every move, so that what it sets is seen following the finger. The finger
 * on it is the slider's alone: nothing the slider lies in scrolls with it.
 */
@Composable
internal fun SizeSlider(value: Int, sliding: Sliding, onChange: (Int) -> Unit) {
    var held by remember(value) { mutableStateOf<Int?>(null) }
    val whenLetGo = Slide(held ?: value, { held = it }) { held?.let(onChange) }
    val slide = if (sliding.live) Slide(value, onChange) {} else whenLetGo
    val less = @Composable {
        StepSign(Glyph.MINUS, R.string.slider_less, sliding.tag + LESS) { onChange(sliding.stepped(value, -1)) }
    }
    val more = @Composable {
        StepSign(Glyph.PLUS, R.string.slider_more, sliding.tag + MORE) { onChange(sliding.stepped(value, 1)) }
    }
    if (sliding.upright) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            more()
            Track(slide, sliding, Modifier.size(HOLD.dp, UPRIGHT.dp), onChange)
            less()
        }
    } else {
        Row(
            Modifier.fillMaxWidth().height(LYING_ROW.dp).padding(horizontal = SIDE.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            less()
            Track(slide, sliding, Modifier.weight(1f).height(HOLD.dp), onChange)
            more()
        }
    }
}

/** One step of this slider up or down from [value], never past either end. */
private fun Sliding.stepped(value: Int, steps: Int): Int = stepped(value, steps * through.step, numbers)

/** A slide under way: the number its thumb shows, and what moving the thumb and letting it go do. */
private class Slide(val shown: Int, val onMove: (Int) -> Unit, val onLetGo: () -> Unit)

@Composable
private fun StepSign(glyph: Glyph, name: Int, tag: String, onStep: () -> Unit) {
    val says = stringResource(name)
    Box(
        Modifier
            .size(STEP.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onStep)
            .testTag(tag)
            .semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { ToolGlyph(glyph, tint = panelLook().ink, modifier = Modifier.size(SIGN.dp)) }
}

/** The track and the thumb on it. Touching the track brings the thumb there; dragging takes it along. */
@Composable
private fun Track(slide: Slide, sliding: Sliding, modifier: Modifier, onChange: (Int) -> Unit) {
    var room by remember { mutableStateOf(IntSize.Zero) }
    val thumb = with(LocalDensity.current) { THUMB.dp.toPx() }
    val long = if (sliding.upright) room.height.toFloat() else room.width.toFloat()
    val run = Run(long, thumb, sliding.upright, sliding.numbers)
    // The band a finger takes hold of is wider than the thumb, which rides along its middle.
    val middle = (((if (sliding.upright) room.width else room.height) - thumb) / 2).roundToInt()
    val inBand = if (sliding.upright) IntOffset(middle, 0) else IntOffset(0, middle)
    val comes = sliding.through.comes
    val now by rememberUpdatedState(Slid(run, slide, comes))
    val name = stringResource(sliding.name)
    val look = panelLook()
    Box(
        modifier
            .onSizeChanged { room = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    now.moveTo(down.position)
                    drag(down.id) {
                        it.consume()
                        now.moveTo(it.position)
                    }
                    now.slide.onLetGo()
                }
            }
            .testTag(sliding.tag)
            .semantics {
                contentDescription = name
                val numbers = sliding.numbers
                val all = numbers.first.toFloat()..numbers.last.toFloat()
                progressBarRangeInfo = ProgressBarRangeInfo(slide.shown.toFloat(), all)
                setProgress { asked -> true.also { onChange(asked.roundToInt().coerceIn(numbers)) } }
            },
    ) {
        Canvas(Modifier.matchParentSize()) { drawTrack(TrackLook(look, sliding.tint, sliding.upright)) }
        if (comes != null && comes != slide.shown) WhereItComes(comes, sliding.tag) { run.placeOf(comes) + inBand }
        Thumb(slide.shown, sliding.tint) { run.placeOf(slide.shown) + inBand }
    }
}

/** The thumb, where [place] says: a round knob with the number on it, in the tint when there is one. */
@Composable
private fun Thumb(value: Int, tint: Color?, place: () -> IntOffset) {
    val look = panelLook()
    val back = tint?.copy(alpha = 1f) ?: look.knob
    val written = if (back.luminance() > BRIGHT) Color(DARK_INK) else Color.White
    Box(
        Modifier
            .offset { place() }
            .size(THUMB.dp)
            .shadow(2.dp, CircleShape)
            .background(back, CircleShape)
            .border(0.5.dp, look.faint, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(value.toString(), color = written, fontSize = 12.sp) }
}

/** The thumb being slid: its run, what the slide does, and the number the slider comes at, if any. */
private class Slid(val run: Run, val slide: Slide, val comes: Int?) {
    /** The thumb goes to [spot], or settles where the slider comes when that is close by. */
    fun moveTo(spot: Offset) = slide.onMove(run.settled(run.valueAt(spot), comes))
}

/**
 * The mark of where the slider comes: a faint round the size of the thumb with that number in
 * it, lying on the track where the thumb would stand. The thumb hides it when it is there.
 */
@Composable
private fun WhereItComes(value: Int, tag: String, place: () -> IntOffset) {
    val look = panelLook()
    Box(
        Modifier
            .offset { place() }
            .size(THUMB.dp)
            .background(look.knob.copy(alpha = GHOST), CircleShape)
            .border(1.dp, look.ink.copy(alpha = GHOST), CircleShape)
            .testTag(tag + COMES),
        contentAlignment = Alignment.Center,
    ) { Text(value.toString(), color = look.ink.copy(alpha = GHOST_INK), fontSize = 12.sp) }
}

/**
 * The run of a slider's thumb: a track [length] long with a thumb [thumb] wide on it, both in
 * pixels. The thumb stays whole on the track, so the first of its [numbers] is half a thumb in
 * from one end and the last half a thumb in from the other. An [upright] track has the last
 * number at the top.
 */
internal class Run(
    private val length: Float,
    private val thumb: Float,
    private val upright: Boolean,
    numbers: IntRange = Nib.SIZES,
) {
    private val free: Float get() = (length - thumb).coerceAtLeast(1f)
    private val first = numbers.first.toFloat()
    private val last = numbers.last.toFloat()

    /** The number under a touch at [spot]. */
    fun valueAt(spot: Offset): Int {
        val along = if (upright) length - spot.y else spot.x
        val share = ((along - thumb / 2) / free).coerceIn(0f, 1f)
        return (first + share * (last - first)).roundToInt()
    }

    /**
     * [value], or the number the slider comes [on] when the thumb would stand within a quarter
     * of itself from there: a finger cannot be asked to find one number among hundreds.
     */
    fun settled(value: Int, on: Int?): Int {
        val apart = on?.let { abs(value - it) / (last - first) * free } ?: return value
        return if (apart <= thumb / NEAR) on else value
    }

    /** Where the thumb's corner is when it shows [value]. */
    fun placeOf(value: Int): IntOffset {
        val along = ((value - first) / (last - first) * free).roundToInt()
        return if (upright) IntOffset(0, free.roundToInt() - along) else IntOffset(along, 0)
    }
}

/** [value] taken [by] so much up or down, never past either end of the numbers it is [within]. */
internal fun stepped(value: Int, by: Int, within: IntRange = Nib.SIZES): Int = (value + by).coerceIn(within)

internal const val LESS = "-less"
internal const val MORE = "-more"
internal const val COMES = "-comes"
internal const val THUMB = 29

/** How wide the band is that a finger takes hold of the thumb in. */
private const val HOLD = 44
private const val STEP = 36
private const val SIGN = 22
private const val SIDE = 14
private const val LYING_ROW = 52
private const val UPRIGHT = 130
private const val BRIGHT = 0.6f
private const val GHOST = 0.35f
private const val GHOST_INK = 0.55f
private const val NEAR = 4
private const val DARK_INK = 0xFF252525
