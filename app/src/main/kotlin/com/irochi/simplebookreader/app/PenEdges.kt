package com.irochi.simplebookreader.app

import android.graphics.Rect
import android.os.SystemClock
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import com.irochi.simplebookreader.app.common.LocalPenSeen
import com.irochi.simplebookreader.app.common.PenSeen
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Keeps a pen from going back by a swipe in from the side of the screen, while that is [refused],
 * and leaves fingers as they are. The device takes such a swipe before the app sees it, and tells
 * no app what made it, so two things are done about it. While the pen is at the screen, the
 * stretch of each side beside it is asked to be left to the app, which is as much of a side as a
 * device grants; and a going back that comes all the same while the pen is here is not acted on.
 * A swipe up from the bottom is the device's alone and stays so.
 */
@Composable
internal fun PenKeptFromGoingBack(refused: Boolean, content: @Composable () -> Unit) {
    val seen = remember { PenSeen() }
    val pen = remember { PenNearby(seen = seen) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    // The pen is watched whether or not its going back is refused: the pages ask where it was, to
    // tell the hand that holds it from a finger.
    Box(Modifier.fillMaxSize().onSizeChanged { area = it }.watching(pen)) {
        CompositionLocalProvider(LocalPenSeen provides seen, content = content)
    }
    val here = pen.at.takeIf { refused }
    LaunchedEffect(here != null) { while (pen.stillHere()) delay(ASK_AGAIN_MILLIS) }
    SidesLeftToTheApp(here, area)
    GoingBackNotActedOn(here != null)
}

/** Asks the device to leave the stretch of each side beside the pen to the app, and nothing while no pen is here. */
@Composable
private fun SidesLeftToTheApp(pen: Offset?, area: IntSize) {
    val view = LocalView.current
    val stretch = with(LocalDensity.current) { Stretch(GRANTED.dp.toPx().roundToInt(), SIDE.dp.toPx().roundToInt()) }
    val sides = remember(pen?.let { stretch.stepOf(it.y) }, area, stretch) { stretch.besideThePen(pen?.y, area) }
    DisposableEffect(view, sides) {
        ViewCompat.setSystemGestureExclusionRects(view, sides)
        onDispose { ViewCompat.setSystemGestureExclusionRects(view, emptyList()) }
    }
}

/**
 * While [refused], a going back is taken and nothing is done with it. Whoever was asked last is
 * asked first, so this asks anew each time the pen comes.
 */
@Composable
private fun GoingBackNotActedOn(refused: Boolean) {
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    DisposableEffect(dispatcher, refused) {
        val taken = object : OnBackPressedCallback(refused) {
            override fun handleOnBackPressed() = Unit
        }
        dispatcher?.addCallback(taken)
        onDispose { taken.remove() }
    }
}

/** Every touch and every hover of a pen is told to [pen] before anything else sees it, and left as it is. */
private fun Modifier.watching(pen: PenNearby): Modifier = pointerInput(pen) {
    awaitPointerEventScope {
        while (true) pen.told(awaitPointerEvent(PointerEventPass.Initial))
    }
}

/**
 * Whether a pen is at the screen, touching it or held just over it, and where. A pen that has
 * left is still taken to be here for a moment, since the going back its swipe asked for comes
 * after the swipe; one that says nothing more is forgotten a little later.
 */
internal class PenNearby(
    private val seen: PenSeen? = null,
    private val now: () -> Long = SystemClock::uptimeMillis,
) {
    /** Where the pen was last seen; null while no pen is here. */
    var at: Offset? by mutableStateOf(null)
        private set
    private var lastSign = 0L
    private var left = false

    fun saw(at: Offset, leaving: Boolean) {
        this.at = at
        lastSign = now()
        left = leaving
        seen?.saw()
    }

    /** What [event] tells of a pen, if a pen is part of it: where it is, and whether it is leaving the screen. */
    fun told(event: PointerEvent) {
        val pen = event.changes.firstOrNull { it.type == PointerType.Stylus || it.type == PointerType.Eraser }
        if (pen != null) saw(pen.position, leaving = event.type in LEAVING)
    }

    /** Whether the pen is still taken to be here; one that has been away long enough is forgotten. */
    fun stillHere(): Boolean {
        val stays = if (left) AFTER_LEAVING_MILLIS else AFTER_LAST_SIGN_MILLIS
        if (now() - lastSign >= stays) at = null
        return at != null
    }

    private companion object {
        const val AFTER_LEAVING_MILLIS = 700L
        const val AFTER_LAST_SIGN_MILLIS = 3_000L
        val LEAVING = setOf(PointerEventType.Exit, PointerEventType.Release)
    }
}

/**
 * The stretch of a side of the screen a device leaves to an app: so [tall] at most, and as far
 * [inward] as a swipe from the side begins. It is moved in steps, not with every move of the pen.
 */
internal class Stretch(private val tall: Int, private val inward: Int) {
    private val step = (tall / STEPS).coerceAtLeast(1)

    /** Which step of the screen's height [y] is in. */
    fun stepOf(y: Float): Int = (y / step).toInt()

    /** The stretch of the left side and of the right beside a pen at height [penY]; none while no pen is here. */
    fun besideThePen(penY: Float?, area: IntSize): List<Rect> {
        if (penY == null || area.height <= 0) return emptyList()
        val middle = stepOf(penY) * step + step / 2
        val top = (middle - tall / 2).coerceIn(0, (area.height - tall).coerceAtLeast(0))
        val bottom = minOf(top + tall, area.height)
        return listOf(Rect(0, top, inward, bottom), Rect(area.width - inward, top, area.width, bottom))
    }

    private companion object {
        const val STEPS = 8
    }
}

/** A device leaves an app no more than this much of a side, in dp. */
private const val GRANTED = 200

/** How far in from a side a swipe that goes back may begin, in dp, with some to spare. */
private const val SIDE = 48
private const val ASK_AGAIN_MILLIS = 200L
