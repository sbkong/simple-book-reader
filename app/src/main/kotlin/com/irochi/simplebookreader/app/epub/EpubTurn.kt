package com.irochi.simplebookreader.app.epub

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import com.irochi.simplebookreader.app.common.sheet
import com.irochi.simplebookreader.domain.reading.PageAsk
import com.irochi.simplebookreader.domain.reading.Sheet
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.TurnLook
import com.irochi.simplebookreader.domain.reading.curtainLookOf
import com.irochi.simplebookreader.domain.reading.other
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * What a turn of an EPUB's pages works with. The engine turns its pages at once, so the effect is
 * made here: a [picture] of the pages being left is held over the pages while they [go] on under
 * it, and is then taken away as the chosen [effect] has it.
 */
internal class TurnStage(
    val effect: () -> TurnEffect,
    /** How wide the pages are on screen, in pixels. */
    val width: () -> Int,
    /** The pages as they look on screen just now; null when no picture can be taken. */
    val picture: suspend () -> ImageBitmap?,
    /** Turns toward a side; false when no pages lie that way. */
    val go: (Side) -> Boolean,
) {
    /** Turns toward a side when pages lie that way; whether they do is not asked. */
    fun turnTo(side: Side) {
        if (!go(side)) return
    }
}

/** The turn of an EPUB's pages under way: the picture held over them and how far it has gone. */
@Stable
internal class EpubTurn {
    /** The pages being left, while a turn is under way. */
    var picture by mutableStateOf<ImageBitmap?>(null)
        private set
    private var toward by mutableStateOf(Side.RIGHT)
    private var effect by mutableStateOf(TurnEffect.NONE)
    private var progress by mutableFloatStateOf(0f)

    /**
     * True from just before a picture of the pages is taken until the turn is over: whatever lies
     * over the pages, like the label that says how far the reader is, steps aside meanwhile, or
     * it would be in the picture and be carried off with it.
     */
    var bare by mutableStateOf(false)
        private set

    /** Whether the finger now on the pages has been answered, with a picture or without. */
    private var answered = false

    /** How the picture and the pages under it look just now. */
    fun look(): TurnLook = if (picture == null) AT_REST else curtainLookOf(effect, toward, progress)

    /** Does what the reader's hand asks, one thing after another, for as long as it is collected. */
    suspend fun follow(asks: Flow<PageAsk>, stage: TurnStage) = asks.collect { ask ->
        when (ask) {
            is PageAsk.Turn -> turn(ask.toward, stage)
            is PageAsk.Pulled -> pulled(ask.by, stage)
            is PageAsk.Released -> released(ask.by, stage)
        }
    }

    /** Turns toward [side] and holds a picture of the pages left over the new ones. False when nothing is held. */
    private suspend fun raise(side: Side, stage: TurnStage): Boolean {
        val chosen = stage.effect()
        val shot = if (chosen == TurnEffect.NONE) null else pictureOfBarePages(stage)
        if (!stage.go(side) || shot == null) return false
        Snapshot.withMutableSnapshot {
            toward = side
            effect = chosen
            progress = 0f
            picture = shot
        }
        return true
    }

    /** The picture is taken two frames after everything over the pages was asked to step aside: by then it has. */
    private suspend fun pictureOfBarePages(stage: TurnStage): ImageBitmap? {
        bare = true
        repeat(FRAMES_TO_CLEAR) { withFrameNanos { } }
        return stage.picture()
    }

    private fun drop() {
        picture = null
        answered = false
        bare = false
    }

    private suspend fun turn(side: Side, stage: TurnStage) {
        if (raise(side, stage)) glideTo(1f)
        drop()
    }

    /** The picture follows the finger; the pages turn under it as soon as the finger has chosen a way. */
    private suspend fun pulled(by: Float, stage: TurnStage) {
        if (stage.effect() == TurnEffect.NONE || by == 0f) return
        val side = if (by < 0f) Side.RIGHT else Side.LEFT
        if (!answered) {
            answered = true
            raise(side, stage)
        }
        if (picture != null) progress = if (side == toward) abs(by) / stage.width().coerceAtLeast(1) else 0f
    }

    /** The finger lifted: far enough the turn is finished; otherwise the pages go back to where they were. */
    private suspend fun released(by: Float, stage: TurnStage) {
        val side = PageAsk.sidePulled(by)
        when {
            picture == null -> if (!answered && side != null) stage.turnTo(side)
            side == toward -> glideTo(1f)
            else -> {
                glideTo(0f)
                stage.turnTo(toward.other)
                delay(BACK_MILLIS)
            }
        }
        drop()
    }

    private suspend fun glideTo(end: Float) {
        val millis = (TURN_MILLIS * abs(end - progress)).roundToInt()
        val gliding = tween<Float>(millis, easing = FastOutSlowInEasing)
        animate(progress, end, animationSpec = gliding) { value, _ -> progress = value }
    }

    private companion object {
        val AT_REST = TurnLook(listOf(Sheet()), listOf(Sheet()), arrivingOnTop = false)
        const val TURN_MILLIS = 380
        const val FRAMES_TO_CLEAR = 2

        /** Long enough for the pages to be back where they were before the picture over them is taken away. */
        const val BACK_MILLIS = 150L
    }
}

/** The picture of the pages being left, over the pages themselves, for as long as a turn lasts. */
@Composable
internal fun BoxScope.TurnCurtain(turn: EpubTurn, width: Int) {
    val picture = turn.picture ?: return
    Image(
        picture,
        contentDescription = null,
        modifier = Modifier.matchParentSize().testTag(EpubTags.TURNING).sheet(width) { turn.look().leaving.single() },
        contentScale = ContentScale.FillBounds,
    )
}

/** What [view] shows on screen just now, copied from the window it is in; null when that cannot be done. */
internal suspend fun pictureOf(view: View): ImageBitmap? {
    val window = activityOf(view.context)?.window
    if (window == null || view.width == 0 || view.height == 0) return null
    val at = IntArray(2).also(view::getLocationInWindow)
    val area = Rect(at[0], at[1], at[0] + view.width, at[1] + view.height)
    val copy = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { waiting ->
        val done = PixelCopy.OnPixelCopyFinishedListener { result ->
            waiting.resume(copy.asImageBitmap().takeIf { result == PixelCopy.SUCCESS })
        }
        copyOrNot(waiting) { PixelCopy.request(window, area, copy, done, Handler(Looper.getMainLooper())) }
    }
}

/** A window with nothing drawn yet refuses to be copied from: then there is no picture, and the pages simply turn. */
private fun copyOrNot(waiting: CancellableContinuation<ImageBitmap?>, copy: () -> Unit) = try {
    copy()
} catch (expectedWithoutASurface: IllegalArgumentException) {
    android.util.Log.w("EpubTurn", "No picture of the pages could be taken", expectedWithoutASurface)
    waiting.resume(null)
}

private tailrec fun activityOf(context: Context): Activity? = when (context) {
    is Activity -> context
    is ContextWrapper -> activityOf(context.baseContext)
    else -> null
}
