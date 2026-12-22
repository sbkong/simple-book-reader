package com.irochi.simplebookreader.app.epub

import androidx.compose.ui.geometry.Offset
import com.irochi.simplebookreader.app.annotate.BegunElsewhere
import com.irochi.simplebookreader.app.annotate.PagePlacement
import com.irochi.simplebookreader.domain.annotation.InkScreen
import com.irochi.simplebookreader.domain.annotation.PagePoint

/**
 * What drawing takes of the touches that land on pages being read, which take their touches as a
 * view of their own: a touch on a tape turns the tape over when it lifts, and the tip of a pen
 * begins annotating and draws its line, where the reader has a pen begin. Everything else is left
 * to the pages.
 */
internal class TakenWhileRead(private val drawn: EpubDrawn) {
    /** The line of the pen that began annotating, which the page drawn on then shows and keeps. */
    val begun = BegunElsewhere()

    fun takes(landed: Landed): TakenTouch? {
        val screen = drawn.inked.screen
        val at = screen?.onPage(landed.x, landed.y)
        return when {
            drawn.annotating.on || screen == null || at == null -> null
            onTape(at, screen) -> TapeTouched(at, screen)
            landed.penTip && drawn.desk.state.value.pens.penStarts -> PenBeginning(landed)
            else -> null
        }
    }

    private fun aspectOf(screen: InkScreen): Float = PagePlacement(screen.shown).aspect(drawn.inked.size)

    private fun onTape(at: PagePoint, screen: InkScreen): Boolean =
        drawn.desk.touchUps.tapeAt(InkScreen.PAGE, at, aspectOf(screen))

    /** A touch on a tape: lifted, it turns the tape over. */
    private inner class TapeTouched(private val at: PagePoint, private val screen: InkScreen) : TakenTouch {
        override fun moved(x: Float, y: Float) = Unit

        override fun ended(lifted: Boolean) {
            if (lifted) check(!drawn.desk.touchUps.flipTapeAt(InkScreen.PAGE, at, aspectOf(screen)).isCancelled)
        }
    }

    /**
     * A pen that [landed]: once it leaves the spot it landed on, annotating begins and its line is
     * drawn from that spot. A pen held still is told of as moving too, as it presses harder or
     * less hard: one that only touches and lifts begins nothing.
     */
    private inner class PenBeginning(private val landed: Landed) : TakenTouch {
        private val from = Offset(landed.x, landed.y)

        override fun moved(x: Float, y: Float) {
            val now = Offset(x, y)
            val drawing = begun.line.isNotEmpty()
            if (drawing || (now - from).getDistance() > landed.slop) {
                if (!drawing) {
                    drawn.annotating.start()
                    begun.cameTo(from)
                }
                begun.cameTo(now)
            }
        }

        override fun ended(lifted: Boolean) = begun.ended(lifted)
    }
}
